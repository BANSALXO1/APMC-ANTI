import enums.AuctionStatus;
import enums.CropLotStatus;
import exceptions.*;
import models.*;
import services.*;
import storage.DataStore;
import storage.DatabaseManager;
import utils.AutoSaveThread;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * APMC Mandi Crop Auction & Farmer Trading Management System
 * Phase 1 + MySQL JDBC Sync - Console UI Controller
 *
 * This is a thin controller: all business logic lives in the service layer.
 * Safe scanner parsing ensures the application never crashes on invalid input.
 */
public class Main {
    private static final int EOF_CHOICE = Integer.MIN_VALUE;

    private static DataStore dataStore;
    private static DatabaseManager databaseManager;
    private static boolean jdbcAutoSync = true;
    private static AutoSaveThread autoSaveThread;
    private static FarmerService farmerService;
    private static MerchantService merchantService;
    private static CropLotService cropLotService;
    private static AuctionService auctionService;
    private static Scanner scanner;

    public static void main(String[] args) {
        // Allow custom data directory (used by tests)
        String dataDir = "data";
        if (args.length > 0 && args[0].startsWith("--data-dir=")) {
            dataDir = args[0].substring("--data-dir=".length());
            jdbcAutoSync = false;
        }

        dataStore = new DataStore(dataDir);
        databaseManager = new DatabaseManager();
        farmerService = new FarmerService(dataStore);
        merchantService = new MerchantService(dataStore);
        cropLotService = new CropLotService(dataStore);
        auctionService = new AuctionService(dataStore);
        scanner = new Scanner(System.in);

        // Load persisted data on startup
        dataStore.loadAll();

        // If MySQL is connected on default data dir, sync initial data if DB is empty
        if (jdbcAutoSync && databaseManager.isConnected()) {
            try {
                Map<String, Integer> counts = databaseManager.getTableCounts();
                if (counts.getOrDefault("farmers", 0) == 0 && !dataStore.getAllFarmers().isEmpty()) {
                    databaseManager.syncToDatabase(dataStore);
                }
            } catch (SQLException ignored) {}
        }

        // Start background auto-save daemon thread (every 15 seconds)
        autoSaveThread = new AutoSaveThread(dataStore, 15_000);
        autoSaveThread.start();

        printBanner();

        boolean running = true;
        while (running) {
            printMainMenu();
            int choice = readInt("Enter your choice: ");
            switch (choice) {
                case 1 -> farmerMenu();
                case 2 -> merchantMenu();
                case 3 -> cropLotMenu();
                case 4 -> auctionMenu();
                case 5 -> viewAuctionResults();
                case 6 -> viewMandiSummary();
                case 7 -> databaseMenu();
                case 8, EOF_CHOICE -> {
                    autoSaveThread.stopGracefully();
                    persistAll();
                    System.out.println("\n  Data saved successfully. Goodbye!");
                    running = false;
                }
                default -> System.out.println("  [!] Invalid choice. Please enter 1-8.");
            }
        }
        scanner.close();
    }

    // ======================================================================
    // BANNER & MENUS
    // ======================================================================

    private static void printBanner() {
        System.out.println();
        System.out.println("+==============================================================+");
        System.out.println("|      APMC MANDI - Crop Auction & Trading System (v1.1)       |");
        System.out.println("|      Agricultural Produce Market Committee                   |");
        System.out.println("+==============================================================+");
        String jdbcStatus = databaseManager.isConnected()
                ? "CONNECTED (apmc_mandi)"
                : (databaseManager.isDriverAvailable() ? "OFFLINE (File Fallback)" : "No Driver (File Mode)");
        System.out.println("  Auto-Save Daemon: " + (autoSaveThread.isRunning() ? "ACTIVE (15s)" : "INACTIVE")
                + " | JDBC: " + jdbcStatus);
    }

    private static void printMainMenu() {
        System.out.println("\n+---------------- MAIN MENU ----------------+");
        System.out.println("|  1. Farmer Management                     |");
        System.out.println("|  2. Merchant Management                   |");
        System.out.println("|  3. Crop Lot Management                   |");
        System.out.println("|  4. Auction Management                    |");
        System.out.println("|  5. View Auction Results                  |");
        System.out.println("|  6. View Mandi Summary                    |");
        System.out.println("|  7. Database (JDBC) Sync & Status         |");
        System.out.println("|  8. Save & Exit                           |");
        System.out.println("+-------------------------------------------+");
    }

    // ======================================================================
    // 1. FARMER MANAGEMENT
    // ======================================================================

    private static void farmerMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n+------ FARMER MANAGEMENT ------+");
            System.out.println("|  1. Register New Farmer       |");
            System.out.println("|  2. View All Farmers          |");
            System.out.println("|  3. Search Farmer by ID       |");
            System.out.println("|  4. Update Farmer Details     |");
            System.out.println("|  5. Back to Main Menu         |");
            System.out.println("+-------------------------------+");
            int choice = readInt("Enter your choice: ");
            switch (choice) {
                case 1 -> registerFarmer();
                case 2 -> viewAllFarmers();
                case 3 -> searchFarmerById();
                case 4 -> updateFarmer();
                case 5, EOF_CHOICE -> back = true;
                default -> System.out.println("  [!] Invalid choice. Please enter 1-5.");
            }
        }
    }

    private static void registerFarmer() {
        System.out.println("\n  --- Register New Farmer ---");
        String name = readLine("  Name: ");
        String phone = readLine("  Phone (10 digits): ");
        String village = readLine("  Village: ");
        try {
            Farmer farmer = farmerService.registerFarmer(name, phone, village);
            System.out.println("  [OK] Farmer registered: " + farmer.getSummary());
            persistAll();
        } catch (ValidationException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void viewAllFarmers() {
        List<Farmer> all = farmerService.getAllFarmers();
        if (all.isEmpty()) {
            System.out.println("\n  No farmers registered yet.");
            return;
        }
        System.out.println("\n  +----------------------- ALL FARMERS -----------------------+");
        System.out.printf("  | %-8s | %-20s | %-12s | %-15s |%n", "ID", "Name", "Phone", "Village");
        System.out.println("  +----------+----------------------+--------------+-----------------+");
        for (Farmer f : all) {
            System.out.printf("  | %-8s | %-20s | %-12s | %-15s |%n",
                    f.getId(), f.getName(), f.getPhone(), f.getVillage());
        }
        System.out.println("  +----------+----------------------+--------------+-----------------+");
        System.out.println("  Total farmers: " + all.size());
    }

    private static void searchFarmerById() {
        String id = readLine("\n  Enter Farmer ID: ");
        try {
            Farmer farmer = farmerService.getFarmerById(id.trim());
            System.out.println("  " + farmer.getSummary());
        } catch (EntityNotFoundException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void updateFarmer() {
        String id = readLine("\n  Enter Farmer ID to update: ");
        System.out.println("  (Leave blank to keep current value)");
        String name = readLine("  New Name: ");
        String phone = readLine("  New Phone: ");
        String village = readLine("  New Village: ");
        try {
            Farmer updated = farmerService.updateFarmer(id.trim(), name, phone, village);
            System.out.println("  [OK] Updated: " + updated.getSummary());
            persistAll();
        } catch (EntityNotFoundException | ValidationException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    // ======================================================================
    // 2. MERCHANT MANAGEMENT
    // ======================================================================

    private static void merchantMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n+------ MERCHANT MANAGEMENT -----+");
            System.out.println("|  1. Register New Merchant      |");
            System.out.println("|  2. View All Merchants         |");
            System.out.println("|  3. Search Merchant by ID      |");
            System.out.println("|  4. Update Merchant Details    |");
            System.out.println("|  5. Back to Main Menu          |");
            System.out.println("+--------------------------------+");
            int choice = readInt("Enter your choice: ");
            switch (choice) {
                case 1 -> registerMerchant();
                case 2 -> viewAllMerchants();
                case 3 -> searchMerchantById();
                case 4 -> updateMerchant();
                case 5, EOF_CHOICE -> back = true;
                default -> System.out.println("  [!] Invalid choice. Please enter 1-5.");
            }
        }
    }

    private static void registerMerchant() {
        System.out.println("\n  --- Register New Merchant ---");
        String name = readLine("  Name: ");
        String phone = readLine("  Phone (10 digits): ");
        String business = readLine("  Business Name: ");
        try {
            Merchant merchant = merchantService.registerMerchant(name, phone, business);
            System.out.println("  [OK] Merchant registered: " + merchant.getSummary());
            persistAll();
        } catch (ValidationException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void viewAllMerchants() {
        List<Merchant> all = merchantService.getAllMerchants();
        if (all.isEmpty()) {
            System.out.println("\n  No merchants registered yet.");
            return;
        }
        System.out.println("\n  +------------------------ ALL MERCHANTS ------------------------+");
        System.out.printf("  | %-8s | %-20s | %-12s | %-20s |%n", "ID", "Name", "Phone", "Business");
        System.out.println("  +----------+----------------------+--------------+----------------------+");
        for (Merchant m : all) {
            System.out.printf("  | %-8s | %-20s | %-12s | %-20s |%n",
                    m.getId(), m.getName(), m.getPhone(), m.getBusinessName());
        }
        System.out.println("  +----------+----------------------+--------------+----------------------+");
        System.out.println("  Total merchants: " + all.size());
    }

    private static void searchMerchantById() {
        String id = readLine("\n  Enter Merchant ID: ");
        try {
            Merchant merchant = merchantService.getMerchantById(id.trim());
            System.out.println("  " + merchant.getSummary());
        } catch (EntityNotFoundException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void updateMerchant() {
        String id = readLine("\n  Enter Merchant ID to update: ");
        System.out.println("  (Leave blank to keep current value)");
        String name = readLine("  New Name: ");
        String phone = readLine("  New Phone: ");
        String business = readLine("  New Business Name: ");
        try {
            Merchant updated = merchantService.updateMerchant(id.trim(), name, phone, business);
            System.out.println("  [OK] Updated: " + updated.getSummary());
            persistAll();
        } catch (EntityNotFoundException | ValidationException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    // ======================================================================
    // 3. CROP LOT MANAGEMENT
    // ======================================================================

    private static void cropLotMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n+------ CROP LOT MANAGEMENT -----+");
            System.out.println("|  1. Register New Crop Lot      |");
            System.out.println("|  2. View All Crop Lots         |");
            System.out.println("|  3. Search Crop Lot by ID      |");
            System.out.println("|  4. View Lots by Farmer        |");
            System.out.println("|  5. Back to Main Menu          |");
            System.out.println("+--------------------------------+");
            int choice = readInt("Enter your choice: ");
            switch (choice) {
                case 1 -> registerCropLot();
                case 2 -> viewAllCropLots();
                case 3 -> searchCropLotById();
                case 4 -> viewLotsByFarmer();
                case 5, EOF_CHOICE -> back = true;
                default -> System.out.println("  [!] Invalid choice. Please enter 1-5.");
            }
        }
    }

    private static void registerCropLot() {
        System.out.println("\n  --- Register New Crop Lot ---");
        String farmerId = readLine("  Farmer ID: ");
        String cropName = readLine("  Crop Name: ");
        String qtyStr = readLine("  Quantity (quintals): ");
        String grade = readLine("  Quality Grade (A/B/C): ");
        String minBid = readLine("  Minimum Bid (INR): ");
        try {
            double qty = Double.parseDouble(qtyStr.trim());
            CropLot lot = cropLotService.registerCropLot(farmerId.trim(), cropName, qty, grade, minBid);
            System.out.println("  [OK] Crop lot registered: " + lot);
            persistAll();
        } catch (NumberFormatException e) {
            System.out.println("  [ERROR] Quantity must be a valid number.");
        } catch (EntityNotFoundException | ValidationException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void viewAllCropLots() {
        List<CropLot> all = cropLotService.getAllCropLots();
        if (all.isEmpty()) {
            System.out.println("\n  No crop lots registered yet.");
            return;
        }
        System.out.println("\n  +--------------------------------- ALL CROP LOTS ---------------------------------+");
        System.out.printf("  | %-10s | %-8s | %-12s | %-8s | %-5s | %-12s | %-13s |%n",
                "Lot ID", "Farmer", "Crop", "Qty(qtl)", "Grade", "Min Bid(INR)", "Status");
        System.out.println(
                "  +------------+----------+--------------+----------+-------+--------------+---------------+");
        for (CropLot lot : all) {
            System.out.printf("  | %-10s | %-8s | %-12s | %8.2f | %-5s | %12s | %-13s |%n",
                    lot.getLotId(), lot.getFarmerId(), lot.getCropName(),
                    lot.getQuantity(), lot.getQualityGrade(),
                    lot.getMinimumBid().toPlainString(), lot.getStatus());
        }
        System.out.println(
                "  +------------+----------+--------------+----------+-------+--------------+---------------+");
        System.out.println("  Total crop lots: " + all.size());
    }

    private static void searchCropLotById() {
        String id = readLine("\n  Enter Crop Lot ID: ");
        try {
            CropLot lot = cropLotService.getCropLotById(id.trim());
            System.out.println("  " + lot);
        } catch (EntityNotFoundException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void viewLotsByFarmer() {
        String farmerId = readLine("\n  Enter Farmer ID: ");
        List<CropLot> lots = cropLotService.getCropLotsByFarmer(farmerId.trim());
        if (lots.isEmpty()) {
            System.out.println("  No crop lots found for farmer " + farmerId.trim());
        } else {
            System.out.println("  Crop lots for farmer " + farmerId.trim() + ":");
            for (CropLot lot : lots) {
                System.out.println("    " + lot);
            }
        }
    }

    // ======================================================================
    // 4. AUCTION MANAGEMENT
    // ======================================================================

    private static void auctionMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n+----------- AUCTION MANAGEMENT -----------+");
            System.out.println("|  1. Create New Auction                   |");
            System.out.println("|  2. Start Auction                        |");
            System.out.println("|  3. Place Bid                            |");
            System.out.println("|  4. View Highest Bid                     |");
            System.out.println("|  5. Close Auction                        |");
            System.out.println("|  6. View All Auctions                    |");
            System.out.println("|  7. Simulate Concurrent Bidding (Threads)|");
            System.out.println("|  8. Back to Main Menu                    |");
            System.out.println("+------------------------------------------+");
            int choice = readInt("Enter your choice: ");
            switch (choice) {
                case 1 -> createAuction();
                case 2 -> startAuction();
                case 3 -> placeBid();
                case 4 -> viewHighestBid();
                case 5 -> closeAuction();
                case 6 -> viewAllAuctions();
                case 7 -> simulateConcurrentBidding();
                case 8, EOF_CHOICE -> back = true;
                default -> System.out.println("  [!] Invalid choice. Please enter 1-8.");
            }
        }
    }

    private static void simulateConcurrentBidding() {
        System.out.println("\n  === Concurrent Bidding Simulation (ExecutorService + CountDownLatch) ===");
        try {
            ConcurrentBidSimulator.SimulationReport report = ConcurrentBidSimulator.runIsolatedDemo();
            for (String log : report.getLogs()) {
                System.out.println("  " + log);
            }
            Auction closed = report.getClosedAuction();
            System.out.println("  ------------------------------------------------------------------------");
            System.out.println("  Accepted Bids: " + report.getAcceptedBids()
                    + " | Rejected Race Bids: " + report.getRejectedBids());
            if (closed.getWinningBidAmount() != null && closed.getTotalCropValue() != null) {
                System.out.println("  Winning Merchant: " + closed.getWinningMerchantId()
                        + " | Winning Bid: INR " + closed.getWinningBidAmount().toPlainString()
                        + " | Total Value: INR " + closed.getTotalCropValue().toPlainString());
            } else {
                System.out.println("  Result: No winning bid recorded.");
            }
        } catch (Exception e) {
            System.out.println("  [ERROR] Simulation failed: " + e.getMessage());
        }
    }

    private static void createAuction() {
        System.out.println("\n  --- Create New Auction ---");
        // Show available lots
        List<CropLot> available = cropLotService.getCropLotsByStatus(CropLotStatus.AVAILABLE);
        if (available.isEmpty()) {
            System.out.println("  No AVAILABLE crop lots for auction.");
            return;
        }
        System.out.println("  Available lots:");
        for (CropLot lot : available) {
            System.out.println("    " + lot);
        }
        String lotId = readLine("  Enter Crop Lot ID: ");
        try {
            Auction auction = auctionService.createAuction(lotId.trim());
            System.out.println("  [OK] Auction created: " + auction);
            persistAll();
        } catch (EntityNotFoundException | InvalidAuctionStateException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void startAuction() {
        String auctionId = readLine("\n  Enter Auction ID to start: ");
        try {
            Auction auction = auctionService.startAuction(auctionId.trim());
            System.out.println("  [OK] Auction started: " + auction);
            persistAll();
        } catch (EntityNotFoundException | InvalidAuctionStateException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void placeBid() {
        System.out.println("\n  --- Place Bid ---");
        String auctionId = readLine("  Auction ID: ");
        String merchantId = readLine("  Merchant ID: ");
        String amountStr = readLine("  Bid Amount (INR): ");
        try {
            BigDecimal amount = new BigDecimal(amountStr.trim()).setScale(2, RoundingMode.HALF_UP);
            Bid bid = auctionService.placeBid(auctionId.trim(), merchantId.trim(), amount);
            System.out.println("  [OK] Bid placed: " + bid);
            persistAll();
        } catch (NumberFormatException e) {
            System.out.println("  [ERROR] Bid amount must be a valid number.");
        } catch (EntityNotFoundException | InvalidAuctionStateException | InvalidBidException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void viewHighestBid() {
        String auctionId = readLine("\n  Enter Auction ID: ");
        try {
            Auction auction = auctionService.getAuctionById(auctionId.trim());
            Bid highest = auction.peekHighestBid();
            if (highest == null) {
                System.out.println("  No bids placed yet for auction " + auctionId.trim());
            } else {
                System.out.println("  Current highest bid: " + highest);
            }
        } catch (EntityNotFoundException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void closeAuction() {
        String auctionId = readLine("\n  Enter Auction ID to close: ");
        try {
            Auction auction = auctionService.closeAuction(auctionId.trim());
            System.out.println("\n  +================== AUCTION RESULT ==================+");
            System.out.println("  |  Auction ID:  " + auction.getAuctionId());
            System.out.println("  |  Lot ID:      " + auction.getLotId());
            System.out.println("  |  Status:      " + auction.getStatus());
            System.out.println("  |  Total Bids:  " + auction.getBidCount());
            if (auction.getWinningBidAmount() != null) {
                CropLot lot = dataStore.getAllCropLots().get(auction.getLotId());
                System.out.println("  |  ------------------------------------------------");
                System.out.println("  |  WINNER:      Merchant " + auction.getWinningMerchantId());
                System.out.println("  |  Winning Bid: INR " + auction.getWinningBidAmount().toPlainString());
                System.out.println("  |  Lot Status:  SOLD");
                if (lot != null) {
                    System.out.println("  |  Quantity:    " + lot.getQuantity() + " quintals");
                }
                String totalStr = (auction.getTotalCropValue() != null)
                        ? auction.getTotalCropValue().toPlainString()
                        : "0.00";
                System.out.println("  |  Total Value: INR " + totalStr);
            } else {
                System.out.println("  |  ------------------------------------------------");
                System.out.println("  |  RESULT: No bids received - Lot marked UNSOLD");
            }
            System.out.println("  +==================================================+");
            persistAll();
        } catch (EntityNotFoundException | InvalidAuctionStateException e) {
            System.out.println("  [ERROR] " + e.getMessage());
        }
    }

    private static void viewAllAuctions() {
        List<Auction> all = auctionService.getAllAuctions();
        if (all.isEmpty()) {
            System.out.println("\n  No auctions yet.");
            return;
        }
        System.out.println("\n  +-------------------- ALL AUCTIONS --------------------+");
        for (Auction a : all) {
            System.out.println("  | " + a);
        }
        System.out.println("  +-----------------------------------------------------+");
    }

    // ======================================================================
    // 5. VIEW AUCTION RESULTS
    // ======================================================================

    private static void viewAuctionResults() {
        List<Auction> completed = auctionService.getAuctionsByStatus(AuctionStatus.COMPLETED);
        if (completed.isEmpty()) {
            System.out.println("\n  No completed auctions yet.");
            return;
        }
        System.out.println("\n  +================== COMPLETED AUCTION RESULTS ==================+");
        for (Auction a : completed) {
            CropLot lot = dataStore.getAllCropLots().get(a.getLotId());
            System.out.println("  |");
            System.out.println("  |  Auction: " + a.getAuctionId() + " | Lot: " + a.getLotId());
            if (lot != null) {
                System.out.println("  |  Crop: " + lot.getCropName() + " | Qty: " + lot.getQuantity()
                        + " qtl | Grade: " + lot.getQualityGrade());
            }
            System.out.println("  |  Total Bids: " + a.getBidCount());
            if (a.getWinningBidAmount() != null) {
                System.out.println("  |  Winner: Merchant " + a.getWinningMerchantId()
                        + " | Winning Bid: INR " + a.getWinningBidAmount().toPlainString());
                String totalStr = (a.getTotalCropValue() != null)
                        ? a.getTotalCropValue().toPlainString()
                        : "0.00";
                System.out.println("  |  Total Crop Value: INR " + totalStr);
                System.out.println("  |  Lot Status: SOLD");
            } else {
                System.out.println("  |  Result: UNSOLD (no bids received)");
            }
            System.out.println("  |  Bid History:");
            for (Bid b : a.getBidHistory()) {
                Merchant m = dataStore.getAllMerchants().get(b.getMerchantId());
                String mName = (m != null) ? m.getName() : "Unknown";
                System.out.printf("  |    %s | %-15s | INR %s | Seq: %d%n",
                        b.getBidId(), mName, b.getAmount().toPlainString(), b.getSequenceNumber());
            }
        }
        System.out.println("  |");
        System.out.println("  +==============================================================+");
    }

    // ======================================================================
    // 6. MANDI SUMMARY
    // ======================================================================

    private static void viewMandiSummary() {
        System.out.println("\n  +==================== MANDI SUMMARY ====================+");
        System.out.println("  |  Registered Farmers:    " + dataStore.getAllFarmers().size());
        System.out.println("  |  Registered Merchants:  " + dataStore.getAllMerchants().size());
        System.out.println("  |  Total Crop Lots:       " + dataStore.getAllCropLots().size());
        System.out.println("  |  Total Auctions:        " + dataStore.getAllAuctions().size());
        System.out.println("  |  Total Bids:            " + dataStore.getAllBids().size());

        // Lot status breakdown
        int available = 0, underAuction = 0, sold = 0, unsold = 0;
        for (CropLot lot : dataStore.getAllCropLots().values()) {
            switch (lot.getStatus()) {
                case AVAILABLE -> available++;
                case UNDER_AUCTION -> underAuction++;
                case SOLD -> sold++;
                case UNSOLD -> unsold++;
            }
        }
        System.out.println("  |  --------------------------------------------------");
        System.out.println("  |  Lot Status Breakdown:");
        System.out.println("  |    AVAILABLE:     " + available);
        System.out.println("  |    UNDER_AUCTION: " + underAuction);
        System.out.println("  |    SOLD:          " + sold);
        System.out.println("  |    UNSOLD:        " + unsold);

        // Auction status breakdown
        int notStarted = 0, active = 0, completed = 0, cancelled = 0;
        for (Auction a : dataStore.getAllAuctions().values()) {
            switch (a.getStatus()) {
                case NOT_STARTED -> notStarted++;
                case ACTIVE -> active++;
                case COMPLETED -> completed++;
                case CANCELLED -> cancelled++;
            }
        }
        System.out.println("  |  --------------------------------------------------");
        System.out.println("  |  Auction Status Breakdown:");
        System.out.println("  |    NOT_STARTED:   " + notStarted);
        System.out.println("  |    ACTIVE:        " + active);
        System.out.println("  |    COMPLETED:     " + completed);
        System.out.println("  |    CANCELLED:     " + cancelled);

        // Total traded value
        BigDecimal totalValue = auctionService.getTotalTradedValue();
        System.out.println("  |  --------------------------------------------------");
        System.out.println("  |  Total Traded Value: INR " + totalValue.toPlainString());
        System.out.println("  |  Auto-Save Daemon Saves: " + autoSaveThread.getSaveCount());
        System.out.println("  +======================================================+");
    }

    // ======================================================================
    // 7. DATABASE (JDBC) SYNC & STATUS
    // ======================================================================

    private static void databaseMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n+---------- DATABASE (JDBC) SYNC ----------+");
            System.out.println("|  1. Check MySQL JDBC Connection Status   |");
            System.out.println("|  2. Sync In-Memory Data to MySQL         |");
            System.out.println("|  3. Load Data from MySQL                 |");
            System.out.println("|  4. View MySQL Table Row Counts          |");
            System.out.println("|  5. Back to Main Menu                    |");
            System.out.println("+------------------------------------------+");
            int choice = readInt("Enter your choice: ");
            switch (choice) {
                case 1 -> {
                    System.out.println("  URL:  " + databaseManager.getUrl());
                    System.out.println("  User: " + databaseManager.getUser());
                    System.out.println("  " + databaseManager.testConnection());
                }
                case 2 -> {
                    try {
                        System.out.println("  [OK] " + databaseManager.syncToDatabase(dataStore));
                    } catch (SQLException e) {
                        System.out.println("  [JDBC OFFLINE] " + e.getMessage());
                    }
                }
                case 3 -> {
                    try {
                        System.out.println("  [OK] " + databaseManager.loadFromDatabase(dataStore));
                        dataStore.saveAll();
                    } catch (SQLException e) {
                        System.out.println("  [JDBC OFFLINE] " + e.getMessage());
                    }
                }
                case 4 -> {
                    try {
                        Map<String, Integer> counts = databaseManager.getTableCounts();
                        System.out.println("  MySQL Table Row Counts:");
                        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                            System.out.printf("    %-12s : %d%n", entry.getKey(), entry.getValue());
                        }
                    } catch (SQLException e) {
                        System.out.println("  [JDBC OFFLINE] " + e.getMessage());
                    }
                }
                case 5, EOF_CHOICE -> back = true;
                default -> System.out.println("  [!] Invalid choice. Please enter 1-5.");
            }
        }
    }

    /**
     * Persists data to flat files and automatically syncs to MySQL when connected.
     */
    private static void persistAll() {
        dataStore.saveAll();
        if (jdbcAutoSync && databaseManager.isDriverAvailable()) {
            try {
                databaseManager.syncToDatabase(dataStore);
            } catch (SQLException ignored) {
                // Offline fallback: file persistence already succeeded
            }
        }
    }

    // ======================================================================
    // SAFE INPUT HELPERS (never crash on bad input)
    // ======================================================================

    /**
     * Reads an integer from the console. Returns -1 on non-numeric input,
     * or EOF_CHOICE on EOF so main and submenus exit cleanly.
     */
    private static int readInt(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            return EOF_CHOICE;
        }
        String line = scanner.nextLine().trim();
        try {
            return Integer.parseInt(line);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Reads a line of text from the console. Returns empty string on EOF.
     */
    private static String readLine(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            return "";
        }
        return scanner.nextLine();
    }
}
