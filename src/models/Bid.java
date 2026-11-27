package models;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Represents a bid placed by a merchant on an auction in the APMC mandi system.
 * Uses BigDecimal for exact currency arithmetic.
 */
public class Bid {
    private String bidId;
    private String auctionId;
    private String merchantId;
    private BigDecimal amount;      // INR — BigDecimal for exact currency math
    private int sequenceNumber;     // tie-breaker: earlier bids win on equal amounts

    /**
     * Constructs a Bid.
     *
     * @param bidId          unique bid ID (e.g., BID10001)
     * @param auctionId      ID of the auction this bid belongs to
     * @param merchantId     ID of the merchant placing the bid
     * @param amount         bid amount in INR (BigDecimal)
     * @param sequenceNumber sequential order of this bid (for tie-breaking)
     */
    public Bid(String bidId, String auctionId, String merchantId,
               BigDecimal amount, int sequenceNumber) {
        this.bidId = bidId;
        this.auctionId = auctionId;
        this.merchantId = merchantId;
        this.amount = amount;
        this.sequenceNumber = sequenceNumber;
    }

    // ── Getters ──────────────────────────────────────────────────────────

    public String getBidId() { return bidId; }
    public String getAuctionId() { return auctionId; }
    public String getMerchantId() { return merchantId; }
    public BigDecimal getAmount() { return amount; }
    public int getSequenceNumber() { return sequenceNumber; }

    @Override
    public String toString() {
        return String.format("Bid %s | Auction: %s | Merchant: %s | Amount: INR %s | Seq: %d",
                bidId, auctionId, merchantId, amount.toPlainString(), sequenceNumber);
    }

    /**
     * Serializes this Bid to a pipe-delimited string for file persistence.
     */
    public String toFileString() {
        return bidId + "|" + auctionId + "|" + merchantId + "|"
                + amount.toPlainString() + "|" + sequenceNumber;
    }

    /**
     * Deserializes a Bid from a pipe-delimited string.
     */
    public static Bid fromFileString(String line) {
        if (line == null || line.isBlank()) return null;
        String[] parts = line.split("\\|", -1);
        if (parts.length != 5) return null;
        try {
            return new Bid(
                    parts[0].trim(),
                    parts[1].trim(),
                    parts[2].trim(),
                    new BigDecimal(parts[3].trim()).setScale(2, RoundingMode.HALF_UP),
                    Integer.parseInt(parts[4].trim())
            );
        } catch (Exception e) {
            return null;
        }
    }
}
