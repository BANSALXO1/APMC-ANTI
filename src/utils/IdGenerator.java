package utils;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Generates unique sequential IDs for all entities in the APMC mandi system.
 * Uses AtomicInteger for thread-safe ID generation across concurrent bidding threads.
 * Supports resync on startup to prevent duplicate IDs after application restart.
 *
 * ID Formats:
 *   Farmer:   F101, F102, ...
 *   Merchant: M101, M102, ...
 *   CropLot:  LOT1001, LOT1002, ...
 *   Auction:  AUC5001, AUC5002, ...
 *   Bid:      BID10001, BID10002, ...
 */
public class IdGenerator {
    private static final AtomicInteger farmerCounter = new AtomicInteger(101);
    private static final AtomicInteger merchantCounter = new AtomicInteger(101);
    private static final AtomicInteger cropLotCounter = new AtomicInteger(1001);
    private static final AtomicInteger auctionCounter = new AtomicInteger(5001);
    private static final AtomicInteger bidCounter = new AtomicInteger(10001);

    public static String nextFarmerId() {
        return "F" + farmerCounter.getAndIncrement();
    }

    public static String nextMerchantId() {
        return "M" + merchantCounter.getAndIncrement();
    }

    public static String nextCropLotId() {
        return "LOT" + cropLotCounter.getAndIncrement();
    }

    public static String nextAuctionId() {
        return "AUC" + auctionCounter.getAndIncrement();
    }

    public static String nextBidId() {
        return "BID" + bidCounter.getAndIncrement();
    }

    // ── Resync methods for startup reload ────────────────────────────────

    /**
     * Resyncs the farmer counter to (maxId + 1) atomically.
     * Called during startup after loading existing farmers from file or database.
     *
     * @param maxNumericId the highest numeric portion of existing farmer IDs
     */
    public static void resyncFarmer(int maxNumericId) {
        farmerCounter.accumulateAndGet(maxNumericId + 1, Math::max);
    }

    public static void resyncMerchant(int maxNumericId) {
        merchantCounter.accumulateAndGet(maxNumericId + 1, Math::max);
    }

    public static void resyncCropLot(int maxNumericId) {
        cropLotCounter.accumulateAndGet(maxNumericId + 1, Math::max);
    }

    public static void resyncAuction(int maxNumericId) {
        auctionCounter.accumulateAndGet(maxNumericId + 1, Math::max);
    }

    public static void resyncBid(int maxNumericId) {
        bidCounter.accumulateAndGet(maxNumericId + 1, Math::max);
    }

    /**
     * Extracts the numeric portion from an ID string.
     * E.g., "F103" -> 103, "LOT1005" -> 1005, "BID10003" -> 10003.
     *
     * @param id     the full ID string
     * @param prefix the prefix to strip (e.g., "F", "M", "LOT", "AUC", "BID")
     * @return the numeric portion, or -1 if parsing fails
     */
    public static int extractNumericId(String id, String prefix) {
        if (id == null || !id.startsWith(prefix)) return -1;
        try {
            return Integer.parseInt(id.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
