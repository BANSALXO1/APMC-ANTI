import enums.AuctionStatus;
import enums.CropLotStatus;
import exceptions.*;
import models.*;
import services.*;
import storage.DataStore;
import storage.DatabaseManager;
import utils.AutoSaveThread;
import utils.IdGenerator;
import utils.InputValidator;
import utils.FileHandler;

import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;

/**
 * Zero-dependency automated test suite for the APMC Mandi system.
 * Uses an isolated temp data directory so tests never corrupt live data/.
 *
 * Each test prints [PASS] or [FAIL] with a descriptive name.
 * Final summary: total/passed/failed counts.
 * System.exit(1) if any failure.
 */
public class SystemTest {
    private static int totalTests = 0;
    private static int passedTests = 0;
    private static int failedTests = 0;
    private static String testDataDir;

    public static void main(String[] args) {
        try {
            // Create isolated temp data directory
            testDataDir = Files.createTempDirectory("apmc_test_").toString();
            System.out.println("=== APMC Mandi System Test Suite ===");
            System.out.println("Test data directory: " + testDataDir);
            System.out.println();

            // Run all test groups
            testPolymorphism();
            testIdGenerator();
            testInputValidator();
            testFarmerService();
            testMerchantService();
            testCropLotService();
            testAuctionService();
            testBidGuards();
            testAuctionClose();
            testUnsoldAuction();
            testPersistenceAndReload();
            testIdResyncAfterReload();
            testMalformedFileResilience();
            testBigDecimalPrecision();
            testPriorityQueueTieBreaker();
            testAuditRegressions();
            testMultithreadingAndJdbc();

            // Print summary
            System.out.println();
            System.out.println("==========================================");
            System.out.printf("  TOTAL: %d | PASSED: %d | FAILED: %d%n", totalTests, passedTests, failedTests);
            System.out.println("==========================================");

            if (failedTests > 0) {
                System.out.println("  RESULT: SOME TESTS FAILED!");
                System.exit(1);
            } else {
                System.out.println("  RESULT: ALL TESTS PASSED!");
            }
        } catch (Exception e) {
            System.out.println("[FATAL] Test suite crashed: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        } finally {
            // Cleanup temp directory
            if (testDataDir != null) {
                try (java.util.stream.Stream<Path> walk = Files.walk(Paths.get(testDataDir))) {
                    walk.sorted(java.util.Comparator.reverseOrder())
                            .forEach(p -> {
                                try {
                                    Files.deleteIfExists(p);
                                } catch (IOException ignored) {
                                }
                            });
                } catch (IOException ignored) {
                }
            }
        }
    }

    // ── Test helpers ─────────────────────────────────────────────────────

    private static void pass(String testName) {
        totalTests++;
        passedTests++;
        System.out.println("[PASS] " + testName);
    }

    private static void fail(String testName, String reason) {
        totalTests++;
        failedTests++;
        System.out.println("[FAIL] " + testName + " — " + reason);
    }

    private static void assertEqual(String testName, Object expected, Object actual) {
        if (expected == null && actual == null) {
            pass(testName);
        } else if (expected != null && expected.equals(actual)) {
            pass(testName);
        } else {
            fail(testName, "Expected: " + expected + ", Got: " + actual);
        }
    }

    private static void assertTrue(String testName, boolean condition) {
        if (condition)
            pass(testName);
        else
            fail(testName, "Condition was false");
    }

    private static void assertFalse(String testName, boolean condition) {
        if (!condition)
            pass(testName);
        else
            fail(testName, "Condition was true");
    }

    private static DataStore freshStore() {
        return new DataStore(testDataDir);
    }

    // ══════════════════════════════════════════════════════════════════════
    // POLYMORPHISM TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testPolymorphism() {
        System.out.println("--- Polymorphism Tests ---");
        Farmer farmer = new Farmer("F101", "Ramesh", "9876543210", "Nashik");
        Merchant merchant = new Merchant("M101", "Suresh", "9876543211", "Suresh Traders");

        // Test polymorphic getRole()
        Person p1 = farmer;
        Person p2 = merchant;
        assertEqual("Farmer.getRole() returns 'Farmer'", "Farmer", p1.getRole());
        assertEqual("Merchant.getRole() returns 'Merchant'", "Merchant", p2.getRole());

        // Test polymorphic getSummary()
        assertTrue("Farmer.getSummary() contains village", p1.getSummary().contains("Nashik"));
        assertTrue("Merchant.getSummary() contains business", p2.getSummary().contains("Suresh Traders"));

        // Test toString via Person reference
        assertTrue("Person.toString() includes role", p1.toString().contains("[Farmer]"));
        assertTrue("Person.toString() includes role", p2.toString().contains("[Merchant]"));
    }

    // ══════════════════════════════════════════════════════════════════════
    // ID GENERATOR TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testIdGenerator() {
        System.out.println("--- IdGenerator Tests ---");
        // IDs should be sequential
        String id1 = IdGenerator.nextFarmerId();
        String id2 = IdGenerator.nextFarmerId();
        assertTrue("Farmer IDs are sequential", id1.startsWith("F") && id2.startsWith("F"));
        int num1 = IdGenerator.extractNumericId(id1, "F");
        int num2 = IdGenerator.extractNumericId(id2, "F");
        assertEqual("Sequential farmer IDs differ by 1", 1, num2 - num1);

        // Test extractNumericId
        assertEqual("extractNumericId('LOT1005', 'LOT') = 1005", 1005,
                IdGenerator.extractNumericId("LOT1005", "LOT"));
        assertEqual("extractNumericId(null, 'F') = -1", -1,
                IdGenerator.extractNumericId(null, "F"));
        assertEqual("extractNumericId('INVALID', 'F') = -1", -1,
                IdGenerator.extractNumericId("INVALID", "F"));
    }

    // ══════════════════════════════════════════════════════════════════════
    // INPUT VALIDATOR TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testInputValidator() {
        System.out.println("--- InputValidator Tests ---");

        // Blank rejection
        try {
            InputValidator.validateNotBlank("", "TestField");
            fail("Reject blank input", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject blank input");
        }

        try {
            InputValidator.validateNotBlank(null, "TestField");
            fail("Reject null input", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject null input");
        }

        // Pipe injection
        try {
            InputValidator.validateNotBlank("test|value", "TestField");
            fail("Reject pipe in input", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject pipe in input");
        }

        // Newline injection
        try {
            InputValidator.validateNotBlank("test\nvalue", "TestField");
            fail("Reject newline in input", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject newline in input");
        }

        // Valid phone
        try {
            InputValidator.validatePhone("9876543210");
            pass("Accept valid 10-digit phone");
        } catch (ValidationException e) {
            fail("Accept valid 10-digit phone", e.getMessage());
        }

        // Invalid phone
        try {
            InputValidator.validatePhone("12345");
            fail("Reject short phone", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject short phone");
        }

        // Quality grade
        try {
            InputValidator.validateQualityGrade("A");
            pass("Accept valid grade A");
        } catch (ValidationException e) {
            fail("Accept valid grade A", e.getMessage());
        }

        try {
            InputValidator.validateQualityGrade("D");
            fail("Reject invalid grade D", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject invalid grade D");
        }

        // Positive quantity
        try {
            InputValidator.validatePositiveQuantity(0);
            fail("Reject zero quantity", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject zero quantity");
        }

        try {
            InputValidator.validatePositiveQuantity(-5);
            fail("Reject negative quantity", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject negative quantity");
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // FARMER SERVICE TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testFarmerService() {
        System.out.println("--- FarmerService Tests ---");
        DataStore store = freshStore();
        FarmerService fs = new FarmerService(store);

        // Register farmer
        try {
            Farmer f = fs.registerFarmer("Rajesh Kumar", "9876500001", "Pune");
            assertTrue("Register farmer returns valid ID", f.getId().startsWith("F"));
            assertEqual("Farmer name correct", "Rajesh Kumar", f.getName());
            pass("Register farmer succeeds");
        } catch (Exception e) {
            fail("Register farmer succeeds", e.getMessage());
        }

        // Duplicate phone
        try {
            fs.registerFarmer("Another Farmer", "9876500001", "Mumbai");
            fail("Reject duplicate phone", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject duplicate phone");
        }

        // Search by ID
        try {
            List<Farmer> all = fs.getAllFarmers();
            Farmer found = fs.getFarmerById(all.get(0).getId());
            assertEqual("Search farmer by ID", all.get(0).getName(), found.getName());
        } catch (Exception e) {
            fail("Search farmer by ID", e.getMessage());
        }

        // Search non-existent
        try {
            fs.getFarmerById("F9999");
            fail("Reject non-existent farmer ID", "No exception thrown");
        } catch (EntityNotFoundException e) {
            pass("Reject non-existent farmer ID");
        }

        // Update farmer
        try {
            List<Farmer> all = fs.getAllFarmers();
            Farmer updated = fs.updateFarmer(all.get(0).getId(), "Rajesh Updated", "", "");
            assertEqual("Update farmer name", "Rajesh Updated", updated.getName());
        } catch (Exception e) {
            fail("Update farmer name", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // MERCHANT SERVICE TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testMerchantService() {
        System.out.println("--- MerchantService Tests ---");
        DataStore store = freshStore();
        MerchantService ms = new MerchantService(store);

        // Register merchant
        try {
            Merchant m = ms.registerMerchant("Sunil Shah", "9876500010", "Shah Trading Co");
            assertTrue("Register merchant returns valid ID", m.getId().startsWith("M"));
            pass("Register merchant succeeds");
        } catch (Exception e) {
            fail("Register merchant succeeds", e.getMessage());
        }

        // Duplicate phone
        try {
            ms.registerMerchant("Another Merchant", "9876500010", "Other Co");
            fail("Reject duplicate merchant phone", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject duplicate merchant phone");
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // CROP LOT SERVICE TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testCropLotService() {
        System.out.println("--- CropLotService Tests ---");
        DataStore store = freshStore();
        FarmerService fs = new FarmerService(store);
        CropLotService cls = new CropLotService(store);

        try {
            Farmer farmer = fs.registerFarmer("Test Farmer", "9876500100", "TestVillage");

            // Register lot
            CropLot lot = cls.registerCropLot(farmer.getId(), "Wheat", 10.5, "A", "2500.00");
            assertTrue("Lot ID starts with LOT", lot.getLotId().startsWith("LOT"));
            assertEqual("Lot status is AVAILABLE", CropLotStatus.AVAILABLE, lot.getStatus());
            assertEqual("Lot crop name", "Wheat", lot.getCropName());
            pass("Register crop lot succeeds");

            // Filter by farmer
            List<CropLot> farmerLots = cls.getCropLotsByFarmer(farmer.getId());
            assertEqual("Filter lots by farmer returns 1", 1, farmerLots.size());

        } catch (Exception e) {
            fail("CropLot tests", e.getMessage());
        }

        // Non-existent farmer
        try {
            cls.registerCropLot("F9999", "Rice", 5, "B", "1000");
            fail("Reject lot for non-existent farmer", "No exception thrown");
        } catch (EntityNotFoundException e) {
            pass("Reject lot for non-existent farmer");
        } catch (Exception e) {
            fail("Reject lot for non-existent farmer", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // AUCTION SERVICE TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testAuctionService() {
        System.out.println("--- AuctionService Tests ---");
        DataStore store = freshStore();
        FarmerService fs = new FarmerService(store);
        MerchantService ms = new MerchantService(store);
        CropLotService cls = new CropLotService(store);
        AuctionService as = new AuctionService(store);

        try {
            Farmer farmer = fs.registerFarmer("Auction Farmer", "9876500200", "AucVillage");
            Merchant merchant = ms.registerMerchant("Auction Merchant", "9876500201", "AucBiz");
            CropLot lot = cls.registerCropLot(farmer.getId(), "Rice", 20, "B", "1500.00");

            // Create auction
            Auction auction = as.createAuction(lot.getLotId());
            assertTrue("Auction ID starts with AUC", auction.getAuctionId().startsWith("AUC"));
            assertEqual("Auction status NOT_STARTED", AuctionStatus.NOT_STARTED, auction.getStatus());
            assertEqual("Lot status UNDER_AUCTION", CropLotStatus.UNDER_AUCTION, lot.getStatus());
            pass("Create auction succeeds");

            // Start auction
            as.startAuction(auction.getAuctionId());
            assertEqual("Auction status ACTIVE", AuctionStatus.ACTIVE, auction.getStatus());
            pass("Start auction succeeds");

            // Place valid bid
            Bid bid = as.placeBid(auction.getAuctionId(), merchant.getId(), new BigDecimal("1600.00"));
            assertTrue("Bid ID starts with BID", bid.getBidId().startsWith("BID"));
            assertEqual("Bid amount", new BigDecimal("1600.00"), bid.getAmount());
            pass("Place valid bid succeeds");

            // Peek highest bid
            Bid highest = auction.peekHighestBid();
            assertEqual("Highest bid is the placed bid", bid.getBidId(), highest.getBidId());

        } catch (Exception e) {
            fail("Auction basic tests", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // BID GUARD TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testBidGuards() {
        System.out.println("--- Bid Guard Tests ---");
        DataStore store = freshStore();
        FarmerService fs = new FarmerService(store);
        MerchantService ms = new MerchantService(store);
        CropLotService cls = new CropLotService(store);
        AuctionService as = new AuctionService(store);

        try {
            Farmer farmer = fs.registerFarmer("Guard Farmer", "9876500300", "GuardVillage");
            Merchant m1 = ms.registerMerchant("Guard Merchant1", "9876500301", "GuardBiz1");
            Merchant m2 = ms.registerMerchant("Guard Merchant2", "9876500302", "GuardBiz2");
            CropLot lot = cls.registerCropLot(farmer.getId(), "Cotton", 15, "A", "3000.00");
            Auction auction = as.createAuction(lot.getLotId());
            as.startAuction(auction.getAuctionId());

            // Bid below minimum
            try {
                as.placeBid(auction.getAuctionId(), m1.getId(), new BigDecimal("2000.00"));
                fail("Reject bid below minimumBid", "No exception thrown");
            } catch (InvalidBidException e) {
                pass("Reject bid below minimumBid");
            }

            // Valid bid
            as.placeBid(auction.getAuctionId(), m1.getId(), new BigDecimal("3500.00"));

            // Bid equal to current highest
            try {
                as.placeBid(auction.getAuctionId(), m2.getId(), new BigDecimal("3500.00"));
                fail("Reject bid equal to current highest", "No exception thrown");
            } catch (InvalidBidException e) {
                pass("Reject bid equal to current highest");
            }

            // Bid below current highest
            try {
                as.placeBid(auction.getAuctionId(), m2.getId(), new BigDecimal("3200.00"));
                fail("Reject bid below current highest", "No exception thrown");
            } catch (InvalidBidException e) {
                pass("Reject bid below current highest");
            }

            // Unregistered merchant
            try {
                as.placeBid(auction.getAuctionId(), "M9999", new BigDecimal("5000.00"));
                fail("Reject unregistered merchant bid", "No exception thrown");
            } catch (EntityNotFoundException e) {
                pass("Reject unregistered merchant bid");
            }

        } catch (Exception e) {
            fail("Bid guard tests setup", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // AUCTION CLOSE TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testAuctionClose() {
        System.out.println("--- Auction Close Tests ---");
        DataStore store = freshStore();
        FarmerService fs = new FarmerService(store);
        MerchantService ms = new MerchantService(store);
        CropLotService cls = new CropLotService(store);
        AuctionService as = new AuctionService(store);

        try {
            Farmer farmer = fs.registerFarmer("Close Farmer", "9876500400", "CloseVillage");
            Merchant m1 = ms.registerMerchant("Close Merchant1", "9876500401", "CloseBiz1");
            Merchant m2 = ms.registerMerchant("Close Merchant2", "9876500402", "CloseBiz2");
            CropLot lot = cls.registerCropLot(farmer.getId(), "Soybean", 25, "B", "2000.00");
            Auction auction = as.createAuction(lot.getLotId());
            as.startAuction(auction.getAuctionId());

            as.placeBid(auction.getAuctionId(), m1.getId(), new BigDecimal("2500.00"));
            as.placeBid(auction.getAuctionId(), m2.getId(), new BigDecimal("3000.00"));

            // Close auction
            Auction closed = as.closeAuction(auction.getAuctionId());
            assertEqual("Auction status COMPLETED", AuctionStatus.COMPLETED, closed.getStatus());
            assertEqual("Lot status SOLD", CropLotStatus.SOLD, lot.getStatus());
            assertEqual("Winning bid amount", new BigDecimal("3000.00"), closed.getWinningBidAmount());
            assertEqual("Winning merchant", m2.getId(), closed.getWinningMerchantId());

            // Total crop value = 25 * 3000 = 75000
            BigDecimal expectedValue = new BigDecimal("75000.00");
            assertEqual("Total crop value", expectedValue, closed.getTotalCropValue());
            pass("Close auction with bids succeeds");

            // Post-close bid rejection
            try {
                as.placeBid(auction.getAuctionId(), m1.getId(), new BigDecimal("5000.00"));
                fail("Reject bid after auction close", "No exception thrown");
            } catch (InvalidAuctionStateException e) {
                pass("Reject bid after auction close");
            }

        } catch (Exception e) {
            fail("Auction close tests", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // UNSOLD AUCTION TEST
    // ══════════════════════════════════════════════════════════════════════

    private static void testUnsoldAuction() {
        System.out.println("--- Unsold Auction Test ---");
        DataStore store = freshStore();
        FarmerService fs = new FarmerService(store);
        CropLotService cls = new CropLotService(store);
        AuctionService as = new AuctionService(store);

        try {
            Farmer farmer = fs.registerFarmer("Unsold Farmer", "9876500500", "UnsoldVillage");
            CropLot lot = cls.registerCropLot(farmer.getId(), "Jowar", 10, "C", "1000.00");
            Auction auction = as.createAuction(lot.getLotId());
            as.startAuction(auction.getAuctionId());

            // Close with zero bids
            Auction closed = as.closeAuction(auction.getAuctionId());
            assertEqual("Auction COMPLETED on zero bids", AuctionStatus.COMPLETED, closed.getStatus());
            assertEqual("Lot UNSOLD on zero bids", CropLotStatus.UNSOLD, lot.getStatus());
            assertTrue("No winning bid", closed.getWinningBidAmount() == null);
            assertTrue("No total crop value", closed.getTotalCropValue() == null);
            pass("Unsold auction (zero bids) handled correctly");

        } catch (Exception e) {
            fail("Unsold auction test", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // PERSISTENCE & RELOAD TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testPersistenceAndReload() {
        System.out.println("--- Persistence & Reload Tests ---");
        String persistDir = testDataDir + "/persist_test";

        try {
            // Create and save data
            DataStore store1 = new DataStore(persistDir);
            FarmerService fs1 = new FarmerService(store1);
            MerchantService ms1 = new MerchantService(store1);
            CropLotService cls1 = new CropLotService(store1);
            AuctionService as1 = new AuctionService(store1);

            Farmer f = fs1.registerFarmer("Persist Farmer", "9876500600", "PersistVillage");
            Merchant m = ms1.registerMerchant("Persist Merchant", "9876500601", "PersistBiz");
            CropLot lot = cls1.registerCropLot(f.getId(), "Groundnut", 30, "A", "4000.00");
            Auction auction = as1.createAuction(lot.getLotId());
            as1.startAuction(auction.getAuctionId());
            as1.placeBid(auction.getAuctionId(), m.getId(), new BigDecimal("4500.00"));

            store1.saveAll();

            // Reload into fresh DataStore
            DataStore store2 = new DataStore(persistDir);
            store2.loadAll();

            assertEqual("Reload farmer count", 1, store2.getAllFarmers().size());
            assertEqual("Reload merchant count", 1, store2.getAllMerchants().size());
            assertEqual("Reload crop lot count", 1, store2.getAllCropLots().size());
            assertEqual("Reload auction count", 1, store2.getAllAuctions().size());
            assertEqual("Reload bid count", 1, store2.getAllBids().size());

            // Verify data integrity
            Farmer reloadedFarmer = store2.getAllFarmers().values().iterator().next();
            assertEqual("Reloaded farmer name", "Persist Farmer", reloadedFarmer.getName());
            assertEqual("Reloaded farmer village", "PersistVillage", reloadedFarmer.getVillage());

            // Verify bid is re-linked to auction
            Auction reloadedAuction = store2.getAllAuctions().values().iterator().next();
            assertEqual("Reloaded auction bid count", 1, reloadedAuction.getBidCount());
            Bid reloadedHighest = reloadedAuction.peekHighestBid();
            assertTrue("Reloaded PriorityQueue has bid", reloadedHighest != null);
            assertEqual("Reloaded bid amount", new BigDecimal("4500.00"), reloadedHighest.getAmount());

            pass("Full persistence and reload succeeds");

        } catch (Exception e) {
            fail("Persistence and reload test", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // ID RESYNC AFTER RELOAD
    // ══════════════════════════════════════════════════════════════════════

    private static void testIdResyncAfterReload() {
        System.out.println("--- ID Resync After Reload Tests ---");
        String resyncDir = testDataDir + "/resync_test";

        try {
            // Create data with known IDs
            DataStore store1 = new DataStore(resyncDir);
            FarmerService fs1 = new FarmerService(store1);
            fs1.registerFarmer("Resync F1", "9876500700", "V1");
            Farmer f2 = fs1.registerFarmer("Resync F2", "9876500701", "V2");
            String lastFarmerId = f2.getId();
            store1.saveAll();

            // Reload in fresh DataStore — this should resync the counter
            DataStore store2 = new DataStore(resyncDir);
            store2.loadAll();

            // Register new farmer — should NOT collide with existing IDs
            FarmerService fs2 = new FarmerService(store2);
            Farmer f3 = fs2.registerFarmer("Resync F3", "9876500702", "V3");
            assertFalse("New farmer ID doesn't collide with last loaded ID",
                    f3.getId().equals(lastFarmerId));

            int lastNum = IdGenerator.extractNumericId(lastFarmerId, "F");
            int newNum = IdGenerator.extractNumericId(f3.getId(), "F");
            assertTrue("New farmer ID > last loaded ID", newNum > lastNum);
            pass("ID resync prevents duplicate IDs after reload");

        } catch (Exception e) {
            fail("ID resync test", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // MALFORMED FILE RESILIENCE
    // ══════════════════════════════════════════════════════════════════════

    private static void testMalformedFileResilience() {
        System.out.println("--- Malformed File Resilience Tests ---");
        String malformedDir = testDataDir + "/malformed_test";

        try {
            FileHandler.ensureDirectory(malformedDir);

            // Write malformed farmers file
            List<String> malformedLines = List.of(
                    "F201|Valid Farmer|9876500800|ValidVillage",
                    "MALFORMED_LINE_NO_PIPES",
                    "",
                    "F202|Another|INVALID_PHONE|",
                    "F203|Good Farmer|9876500801|GoodVillage");
            FileHandler.writeLines(malformedDir + "/farmers.txt", malformedLines);

            // Write empty merchants file
            FileHandler.writeLines(malformedDir + "/merchants.txt", List.of());

            DataStore store = new DataStore(malformedDir);
            store.loadAll();

            // Should load valid lines and skip bad ones without crashing
            int farmerCount = store.getAllFarmers().size();
            assertEqual("Malformed file: loaded only 2 valid farmers", 2, farmerCount);
            assertEqual("Malformed file: merchants empty", 0, store.getAllMerchants().size());
            pass("Malformed file resilience — no crash on bad data");

        } catch (Exception e) {
            fail("Malformed file resilience", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // BIGDECIMAL PRECISION TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testBigDecimalPrecision() {
        System.out.println("--- BigDecimal Precision Tests ---");
        DataStore store = freshStore();
        FarmerService fs = new FarmerService(store);
        MerchantService ms = new MerchantService(store);
        CropLotService cls = new CropLotService(store);
        AuctionService as = new AuctionService(store);

        try {
            Farmer farmer = fs.registerFarmer("BD Farmer", "9876500900", "BDVillage");
            Merchant merchant = ms.registerMerchant("BD Merchant", "9876500901", "BDBiz");
            CropLot lot = cls.registerCropLot(farmer.getId(), "Turmeric", 7.33, "A", "1234.56");

            Auction auction = as.createAuction(lot.getLotId());
            as.startAuction(auction.getAuctionId());
            as.placeBid(auction.getAuctionId(), merchant.getId(), new BigDecimal("1500.75"));
            Auction closed = as.closeAuction(auction.getAuctionId());

            // Total value = 7.33 * 1500.75 = 11000.4975 → 11000.50 (HALF_UP)
            BigDecimal expectedValue = new BigDecimal("7.33")
                    .setScale(2, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("1500.75"))
                    .setScale(2, RoundingMode.HALF_UP);
            assertEqual("BigDecimal total crop value precision", expectedValue, closed.getTotalCropValue());
            pass("BigDecimal precision correct for fractional quantities");

        } catch (Exception e) {
            fail("BigDecimal precision test", e.getMessage());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // PRIORITY QUEUE TIE-BREAKER TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testPriorityQueueTieBreaker() {
        System.out.println("--- PriorityQueue Tie-Breaker Tests ---");

        // Direct test of the PriorityQueue comparator
        Auction auction = new Auction("TEST_AUC", "TEST_LOT");
        Bid bid1 = new Bid("BID_T1", "TEST_AUC", "M1", new BigDecimal("5000.00"), 1);
        Bid bid2 = new Bid("BID_T2", "TEST_AUC", "M2", new BigDecimal("5000.00"), 2);
        Bid bid3 = new Bid("BID_T3", "TEST_AUC", "M3", new BigDecimal("6000.00"), 3);

        auction.addBidFromFile(bid1);
        auction.addBidFromFile(bid2);
        auction.addBidFromFile(bid3);

        // Highest amount first
        Bid top = auction.peekHighestBid();
        assertEqual("Highest amount bid wins", "BID_T3", top.getBidId());

        // Remove top — tie should break by earlier sequence
        auction.getBidQueue().poll();
        Bid nextTop = auction.peekHighestBid();
        assertEqual("Tie broken by earliest sequence", "BID_T1", nextTop.getBidId());
        pass("PriorityQueue tie-breaker: earliest bid wins on tie");
    }

    // ══════════════════════════════════════════════════════════════════════
    // AUDIT REGRESSION TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testAuditRegressions() {
        System.out.println("--- Audit Regression Tests ---");

        // 1. Updating farmer & merchant while keeping their own existing phone number
        DataStore store = freshStore();
        FarmerService fs = new FarmerService(store);
        MerchantService ms = new MerchantService(store);
        try {
            Farmer f1 = fs.registerFarmer("Audit Farmer 1", "9876501001", "V1");
            fs.registerFarmer("Audit Farmer 2", "9876501002", "V2");
            Farmer updatedF1 = fs.updateFarmer(f1.getId(), "Audit Farmer 1 Edited", "9876501001", "V1B");
            assertEqual("Farmer update keeping own phone succeeds", "9876501001", updatedF1.getPhone());
            try {
                fs.updateFarmer(f1.getId(), "", "9876501002", "");
                fail("Farmer update to another farmer's phone rejected", "No exception thrown");
            } catch (ValidationException e) {
                pass("Farmer update to another farmer's phone rejected");
            }

            Merchant m1 = ms.registerMerchant("Audit Merchant 1", "9876501011", "B1");
            ms.registerMerchant("Audit Merchant 2", "9876501012", "B2");
            Merchant updatedM1 = ms.updateMerchant(m1.getId(), "Audit Merchant 1 Edited", "9876501011", "B1B");
            assertEqual("Merchant update keeping own phone succeeds", "9876501011", updatedM1.getPhone());
            try {
                ms.updateMerchant(m1.getId(), "", "9876501012", "");
                fail("Merchant update to another merchant's phone rejected", "No exception thrown");
            } catch (ValidationException e) {
                pass("Merchant update to another merchant's phone rejected");
            }
        } catch (Exception e) {
            fail("Audit phone update regression", e.getMessage());
        }

        // 2. DataStore.loadAll() idempotency & BigDecimal scale consistency on reload
        String reloadDir = testDataDir + "/audit_reload";
        try {
            DataStore s1 = new DataStore(reloadDir);
            FarmerService fs1 = new FarmerService(s1);
            MerchantService ms1 = new MerchantService(s1);
            CropLotService cls1 = new CropLotService(s1);
            AuctionService as1 = new AuctionService(s1);

            Farmer f = fs1.registerFarmer("Reload F", "9876501020", "V");
            Merchant m = ms1.registerMerchant("Reload M", "9876501021", "B");
            CropLot lot = cls1.registerCropLot(f.getId(), "Wheat", 10.0, "A", "2500");
            Auction auc = as1.createAuction(lot.getLotId());
            as1.startAuction(auc.getAuctionId());
            as1.placeBid(auc.getAuctionId(), m.getId(), new BigDecimal("2600"));
            s1.saveAll();

            DataStore s2 = new DataStore(reloadDir);
            s2.loadAll();
            s2.loadAll(); // second loadAll() must not duplicate bids or entities

            Auction reloadedAuc = s2.getAllAuctions().get(auc.getAuctionId());
            assertEqual("loadAll() idempotent on bidHistory size", 1, reloadedAuc.getBidHistory().size());
            assertEqual("loadAll() idempotent on bidQueue size", 1, reloadedAuc.getBidQueue().size());

            CropLot reloadedLot = s2.getAllCropLots().get(lot.getLotId());
            assertEqual("Reloaded CropLot minimumBid scale is 2", 2, reloadedLot.getMinimumBid().scale());
            assertEqual("Reloaded Bid amount scale is 2", 2, reloadedAuc.peekHighestBid().getAmount().scale());
        } catch (Exception e) {
            fail("Audit reload/scale regression", e.getMessage());
        }

        // 3. NaN / Infinity quantity & BigDecimal price validation
        try {
            InputValidator.validatePositiveQuantity(Double.NaN);
            fail("Reject NaN quantity", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject NaN quantity");
        }
        try {
            InputValidator.validatePositiveQuantity(Double.POSITIVE_INFINITY);
            fail("Reject Infinity quantity", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject Infinity quantity");
        }
        try {
            InputValidator.validatePositivePrice("2500.75", "Price");
            pass("Accept valid BigDecimal price");
        } catch (ValidationException e) {
            fail("Accept valid BigDecimal price", e.getMessage());
        }
        try {
            InputValidator.validatePositivePrice("-100.50", "Price");
            fail("Reject negative BigDecimal price", "No exception thrown");
        } catch (ValidationException e) {
            pass("Reject negative BigDecimal price");
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // MULTITHREADING & JDBC BRIDGE TESTS
    // ══════════════════════════════════════════════════════════════════════

    private static void testMultithreadingAndJdbc() {
        System.out.println("--- Multithreading & JDBC Bridge Tests ---");

        // 1. Thread-safe IdGenerator across 8 concurrent threads
        try {
            int threads = 8;
            int idsPerThread = 5;
            Set<String> generated = ConcurrentHashMap.newKeySet();
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch latch = new CountDownLatch(threads);
            for (int t = 0; t < threads; t++) {
                pool.submit(() -> {
                    for (int i = 0; i < idsPerThread; i++) {
                        generated.add(IdGenerator.nextBidId());
                    }
                    latch.countDown();
                });
            }
            latch.await(5, TimeUnit.SECONDS);
            pool.shutdownNow();
            assertEqual("Concurrent IdGenerator produces 40 unique IDs", threads * idsPerThread, generated.size());
        } catch (Exception e) {
            fail("Concurrent IdGenerator test", e.getMessage());
        }

        // 2. ConcurrentBidSimulator multi-threaded auction execution
        try {
            ConcurrentBidSimulator.SimulationReport report = ConcurrentBidSimulator.runIsolatedDemo();
            Auction closed = report.getClosedAuction();
            assertEqual("Concurrent simulation auction COMPLETED", AuctionStatus.COMPLETED, closed.getStatus());
            assertEqual("Concurrent simulation highest bid wins",
                    new BigDecimal("2850.00"), closed.getWinningBidAmount());
            assertEqual("Concurrent simulation bidHistory matches bidQueue size",
                    closed.getBidHistory().size(), closed.getBidQueue().size());
            assertTrue("Concurrent simulation had >= 1 accepted bid", report.getAcceptedBids() >= 1);
        } catch (Exception e) {
            fail("ConcurrentBidSimulator test", e.getMessage());
        }

        // 3. AutoSaveThread daemon saves dirty DataStore and stops cleanly
        String autoSaveDir = testDataDir + "/autosave_test";
        try {
            DataStore autoStore = new DataStore(autoSaveDir);
            AutoSaveThread daemon = new AutoSaveThread(autoStore, 50);
            daemon.start();
            assertTrue("AutoSaveThread daemon is running", daemon.isRunning());

            FarmerService fs = new FarmerService(autoStore);
            fs.registerFarmer("AutoSave Farmer", "9876509999", "DaemonVillage");
            Thread.sleep(200);
            daemon.stopGracefully();

            assertTrue("AutoSaveThread performed at least 1 background save", daemon.getSaveCount() >= 1);
            assertTrue("AutoSaveThread created farmers.txt on disk",
                    Files.exists(Paths.get(autoSaveDir + "/farmers.txt")));
        } catch (Exception e) {
            fail("AutoSaveThread daemon test", e.getMessage());
        }

        // 4. DatabaseManager graceful offline handling (unreachable test port so live DB is untouched)
        try {
            DatabaseManager db = new DatabaseManager(
                    "jdbc:mysql://localhost:3399/apmc_mandi?connectTimeout=500", "root", "");
            String status = db.testConnection();
            assertTrue("DatabaseManager.testConnection() returns non-empty status",
                    status != null && !status.isBlank());
            try {
                db.syncToDatabase(new DataStore(testDataDir));
                fail("DatabaseManager throws SQLException when unreachable", "No exception thrown");
            } catch (SQLException expected) {
                pass("DatabaseManager throws clean SQLException when unreachable");
            }
        } catch (Exception e) {
            fail("DatabaseManager offline test", e.getMessage());
        }

        // 5. Concurrent bidding + AutoSaveThread stress test (no deadlock / no ConcurrentModificationException)
        String stressDir = testDataDir + "/stress_test";
        try {
            DataStore stressStore = new DataStore(stressDir);
            FarmerService fs = new FarmerService(stressStore);
            MerchantService ms = new MerchantService(stressStore);
            CropLotService cls = new CropLotService(stressStore);
            AuctionService as = new AuctionService(stressStore);

            Farmer f = fs.registerFarmer("Stress Farmer", "9876590001", "V");
            Merchant m = ms.registerMerchant("Stress Merchant", "9876590002", "B");
            CropLot lot = cls.registerCropLot(f.getId(), "Wheat", 10.0, "A", "1000.00");
            Auction auc = as.createAuction(lot.getLotId());
            as.startAuction(auc.getAuctionId());

            AutoSaveThread daemon = new AutoSaveThread(stressStore, 10);
            daemon.start();

            ExecutorService pool = Executors.newFixedThreadPool(4);
            CountDownLatch done = new CountDownLatch(4);
            for (int t = 0; t < 4; t++) {
                final int offset = t;
                pool.submit(() -> {
                    try {
                        for (int k = 1; k <= 5; k++) {
                            try {
                                as.placeBid(auc.getAuctionId(), m.getId(),
                                        BigDecimal.valueOf(1000L + k * 100L + offset));
                            } catch (InvalidBidException ignored) {}
                            as.getAllAuctions();
                        }
                    } catch (Exception ex) {
                        fail("Concurrent stress test exception", ex.getMessage());
                    } finally {
                        done.countDown();
                    }
                });
            }
            assertTrue("Concurrent stress test finished without deadlock", done.await(5, TimeUnit.SECONDS));
            pool.shutdownNow();
            daemon.stopGracefully();
            pass("No deadlock or ConcurrentModificationException under concurrent save + bid");
        } catch (Exception e) {
            fail("Concurrent stress test", e.getMessage());
        }
    }
}
