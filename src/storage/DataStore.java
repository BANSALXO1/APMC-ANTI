package storage;

import models.*;
import utils.FileHandler;
import utils.IdGenerator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central in-memory data store for the APMC mandi system.
 * Uses LinkedHashMap<String, T> for insertion-order preservation and O(1) lookup.
 *
 * Provides save/load methods that use FileHandler for pipe-delimited UTF-8 persistence.
 * On load, resyncs IdGenerator counters to prevent duplicate IDs after restart.
 *
 * This class isolates storage so Phase 2 can swap in JDBC/MySQL cleanly
 * without modifying service layer logic.
 */
public class DataStore {
    /** Farmers indexed by farmer ID (e.g., F101). */
    private final LinkedHashMap<String, Farmer> farmers = new LinkedHashMap<>();

    /** Merchants indexed by merchant ID (e.g., M101). */
    private final LinkedHashMap<String, Merchant> merchants = new LinkedHashMap<>();

    /** Crop lots indexed by lot ID (e.g., LOT1001). */
    private final LinkedHashMap<String, CropLot> cropLots = new LinkedHashMap<>();

    /** Auctions indexed by auction ID (e.g., AUC5001). */
    private final LinkedHashMap<String, Auction> auctions = new LinkedHashMap<>();

    /** All bids indexed by bid ID (e.g., BID10001). */
    private final LinkedHashMap<String, Bid> bids = new LinkedHashMap<>();

    /** Base directory for data files. */
    private String dataDir = "data";

    /** Tracks unsaved mutations for background auto-save daemon thread. */
    private volatile boolean dirty = false;

    public DataStore() {}

    public DataStore(String dataDir) {
        this.dataDir = dataDir;
    }

    public String getDataDir() {
        return dataDir;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void markDirty() {
        this.dirty = true;
    }

    public void clearDirty() {
        this.dirty = false;
    }

    // ── Farmer operations ────────────────────────────────────────────────

    public synchronized void addFarmer(Farmer farmer) {
        farmers.put(farmer.getId(), farmer);
        dirty = true;
    }

    public synchronized Map<String, Farmer> getAllFarmers() {
        return farmers;
    }

    // ── Merchant operations ──────────────────────────────────────────────

    public synchronized void addMerchant(Merchant merchant) {
        merchants.put(merchant.getId(), merchant);
        dirty = true;
    }

    public synchronized Map<String, Merchant> getAllMerchants() {
        return merchants;
    }

    // ── CropLot operations ───────────────────────────────────────────────

    public synchronized void addCropLot(CropLot lot) {
        cropLots.put(lot.getLotId(), lot);
        dirty = true;
    }

    public synchronized Map<String, CropLot> getAllCropLots() {
        return cropLots;
    }

    // ── Auction operations ───────────────────────────────────────────────

    public synchronized void addAuction(Auction auction) {
        auctions.put(auction.getAuctionId(), auction);
        dirty = true;
    }

    public synchronized Map<String, Auction> getAllAuctions() {
        return auctions;
    }

    // ── Bid operations ───────────────────────────────────────────────────

    public synchronized void addBid(Bid bid) {
        bids.put(bid.getBidId(), bid);
        dirty = true;
    }

    public synchronized Map<String, Bid> getAllBids() {
        return bids;
    }

    // ── Save all data to files ───────────────────────────────────────────

    /**
     * Saves all in-memory data to pipe-delimited UTF-8 files in the data directory.
     */
    public synchronized void saveAll() {
        FileHandler.ensureDirectory(dataDir);

        // Save farmers
        List<String> farmerLines = new ArrayList<>();
        for (Farmer f : farmers.values()) {
            farmerLines.add(f.toFileString());
        }
        FileHandler.writeLines(dataDir + "/farmers.txt", farmerLines);

        // Save merchants
        List<String> merchantLines = new ArrayList<>();
        for (Merchant m : merchants.values()) {
            merchantLines.add(m.toFileString());
        }
        FileHandler.writeLines(dataDir + "/merchants.txt", merchantLines);

        // Save crop lots
        List<String> lotLines = new ArrayList<>();
        for (CropLot lot : cropLots.values()) {
            lotLines.add(lot.toFileString());
        }
        FileHandler.writeLines(dataDir + "/cropLots.txt", lotLines);

        // Save auctions
        List<String> auctionLines = new ArrayList<>();
        for (Auction a : auctions.values()) {
            auctionLines.add(a.toFileString());
        }
        FileHandler.writeLines(dataDir + "/auctions.txt", auctionLines);

        // Save bids
        List<String> bidLines = new ArrayList<>();
        for (Bid b : bids.values()) {
            bidLines.add(b.toFileString());
        }
        FileHandler.writeLines(dataDir + "/bids.txt", bidLines);
        dirty = false;
    }

    // ── Load all data from files ─────────────────────────────────────────

    /**
     * Loads all data from pipe-delimited UTF-8 files in the data directory.
     * Handles missing/empty/malformed files gracefully (logs warnings, skips bad lines).
     * After loading, resyncs IdGenerator counters to (max loaded ID + 1).
     * Re-links bids to their auctions (both PriorityQueue and bidHistory).
     */
    public synchronized void loadAll() {
        clearAll();
        FileHandler.ensureDirectory(dataDir);
        int maxFarmerId = 0, maxMerchantId = 0, maxLotId = 0, maxAuctionId = 0, maxBidId = 0;

        // Load farmers
        for (String line : FileHandler.readLines(dataDir + "/farmers.txt")) {
            Farmer f = Farmer.fromFileString(line);
            if (f != null) {
                farmers.put(f.getId(), f);
                int num = IdGenerator.extractNumericId(f.getId(), "F");
                if (num > maxFarmerId) maxFarmerId = num;
            } else {
                System.err.println("[WARNING] Skipping malformed farmer line: " + line);
            }
        }

        // Load merchants
        for (String line : FileHandler.readLines(dataDir + "/merchants.txt")) {
            Merchant m = Merchant.fromFileString(line);
            if (m != null) {
                merchants.put(m.getId(), m);
                int num = IdGenerator.extractNumericId(m.getId(), "M");
                if (num > maxMerchantId) maxMerchantId = num;
            } else {
                System.err.println("[WARNING] Skipping malformed merchant line: " + line);
            }
        }

        // Load crop lots
        for (String line : FileHandler.readLines(dataDir + "/cropLots.txt")) {
            CropLot lot = CropLot.fromFileString(line);
            if (lot != null) {
                cropLots.put(lot.getLotId(), lot);
                int num = IdGenerator.extractNumericId(lot.getLotId(), "LOT");
                if (num > maxLotId) maxLotId = num;
            } else {
                System.err.println("[WARNING] Skipping malformed crop lot line: " + line);
            }
        }

        // Load auctions
        for (String line : FileHandler.readLines(dataDir + "/auctions.txt")) {
            Auction a = Auction.fromFileString(line);
            if (a != null) {
                auctions.put(a.getAuctionId(), a);
                int num = IdGenerator.extractNumericId(a.getAuctionId(), "AUC");
                if (num > maxAuctionId) maxAuctionId = num;
            } else {
                System.err.println("[WARNING] Skipping malformed auction line: " + line);
            }
        }

        // Load bids and re-link to auctions
        for (String line : FileHandler.readLines(dataDir + "/bids.txt")) {
            Bid b = Bid.fromFileString(line);
            if (b != null) {
                bids.put(b.getBidId(), b);
                int num = IdGenerator.extractNumericId(b.getBidId(), "BID");
                if (num > maxBidId) maxBidId = num;

                // Re-link bid to its auction (both PriorityQueue and bidHistory)
                Auction auction = auctions.get(b.getAuctionId());
                if (auction != null) {
                    auction.addBidFromFile(b);
                }
            } else {
                System.err.println("[WARNING] Skipping malformed bid line: " + line);
            }
        }

        // Resync IdGenerator counters
        IdGenerator.resyncFarmer(maxFarmerId);
        IdGenerator.resyncMerchant(maxMerchantId);
        IdGenerator.resyncCropLot(maxLotId);
        IdGenerator.resyncAuction(maxAuctionId);
        IdGenerator.resyncBid(maxBidId);
        dirty = false;
    }

    // ── Utility ──────────────────────────────────────────────────────────

    /**
     * Clears all in-memory data. Used primarily for testing.
     */
    public synchronized void clearAll() {
        farmers.clear();
        merchants.clear();
        cropLots.clear();
        auctions.clear();
        bids.clear();
        dirty = false;
    }
}
