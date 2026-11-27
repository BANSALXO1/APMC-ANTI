package storage;

import models.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central in-memory data store for the APMC mandi system.
 * Uses LinkedHashMap<String, T> for insertion-order preservation and O(1) lookup.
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

    // ── Farmer operations ────────────────────────────────────────────────

    public void addFarmer(Farmer farmer) {
        farmers.put(farmer.getId(), farmer);
    }

    public Map<String, Farmer> getAllFarmers() {
        return farmers;
    }

    // ── Merchant operations ──────────────────────────────────────────────

    public void addMerchant(Merchant merchant) {
        merchants.put(merchant.getId(), merchant);
    }

    public Map<String, Merchant> getAllMerchants() {
        return merchants;
    }

    // ── CropLot operations ───────────────────────────────────────────────

    public void addCropLot(CropLot lot) {
        cropLots.put(lot.getLotId(), lot);
    }

    public Map<String, CropLot> getAllCropLots() {
        return cropLots;
    }

    // ── Auction operations ───────────────────────────────────────────────

    public void addAuction(Auction auction) {
        auctions.put(auction.getAuctionId(), auction);
    }

    public Map<String, Auction> getAllAuctions() {
        return auctions;
    }

    // ── Bid operations ───────────────────────────────────────────────────

    public void addBid(Bid bid) {
        bids.put(bid.getBidId(), bid);
    }

    public Map<String, Bid> getAllBids() {
        return bids;
    }

    // ── Utility ──────────────────────────────────────────────────────────

    /**
     * Clears all in-memory data. Used primarily for testing.
     */
    public void clearAll() {
        farmers.clear();
        merchants.clear();
        cropLots.clear();
        auctions.clear();
        bids.clear();
    }
}
