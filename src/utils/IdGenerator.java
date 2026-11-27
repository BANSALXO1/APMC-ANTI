package utils;

/**
 * Generates unique sequential IDs for all entities in the APMC mandi system.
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
    private static int farmerCounter = 101;
    private static int merchantCounter = 101;
    private static int cropLotCounter = 1001;
    private static int auctionCounter = 5001;
    private static int bidCounter = 10001;

    public static String nextFarmerId() {
        return "F" + farmerCounter++;
    }

    public static String nextMerchantId() {
        return "M" + merchantCounter++;
    }

    public static String nextCropLotId() {
        return "LOT" + cropLotCounter++;
    }

    public static String nextAuctionId() {
        return "AUC" + auctionCounter++;
    }

    public static String nextBidId() {
        return "BID" + bidCounter++;
    }

    // ── Resync methods for startup reload ────────────────────────────────

    /**
     * Resyncs the farmer counter to (maxId + 1).
     * Called during startup after loading existing farmers from file.
     *
     * @param maxNumericId the highest numeric portion of existing farmer IDs
     */
    public static void resyncFarmer(int maxNumericId) {
        if (maxNumericId >= farmerCounter) {
            farmerCounter = maxNumericId + 1;
        }
    }

    public static void resyncMerchant(int maxNumericId) {
        if (maxNumericId >= merchantCounter) {
            merchantCounter = maxNumericId + 1;
        }
    }

    public static void resyncCropLot(int maxNumericId) {
        if (maxNumericId >= cropLotCounter) {
            cropLotCounter = maxNumericId + 1;
        }
    }

    public static void resyncAuction(int maxNumericId) {
        if (maxNumericId >= auctionCounter) {
            auctionCounter = maxNumericId + 1;
        }
    }

    public static void resyncBid(int maxNumericId) {
        if (maxNumericId >= bidCounter) {
            bidCounter = maxNumericId + 1;
        }
    }

    /**
     * Extracts the numeric portion from an ID string.
     * E.g., "F103" → 103, "LOT1005" → 1005, "BID10003" → 10003.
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
