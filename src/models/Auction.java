package models;

import enums.AuctionStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Represents an auction for a crop lot in the APMC mandi system.
 * Uses PriorityQueue<Bid> with a custom Comparator for deterministic winner selection:
 *   - Highest bid amount first (descending)
 *   - On tie: earliest sequence number first (ascending)
 * Maintains both a PriorityQueue (for efficient highest-bid access)
 * and an ArrayList (for chronological bid history and serialization).
 */
public class Auction {
    private String auctionId;
    private String lotId;
    private AuctionStatus status;
    private String winningBidId;
    private String winningMerchantId;
    private BigDecimal winningBidAmount;
    private BigDecimal totalCropValue;

    /** Chronological bid history — used for display, serialization, and reload. */
    private final List<Bid> bidHistory;

    /**
     * PriorityQueue with custom comparator:
     *   - Primary: highest bid amount (descending)
     *   - Secondary: earliest sequence number (ascending, tie-breaker)
     */
    private final PriorityQueue<Bid> bidQueue;

    /** Tracks the next sequence number for bids in this auction. */
    private int nextSequence;

    /**
     * Comparator for the PriorityQueue:
     * Highest amount first; on tie, lowest sequence number (earliest bid) first.
     */
    public static final Comparator<Bid> BID_COMPARATOR =
            Comparator.comparing(Bid::getAmount).reversed()
                    .thenComparing(Bid::getSequenceNumber);

    /**
     * Constructs a new Auction.
     *
     * @param auctionId unique auction ID (e.g., AUC5001)
     * @param lotId     ID of the crop lot being auctioned
     */
    public Auction(String auctionId, String lotId) {
        this.auctionId = auctionId;
        this.lotId = lotId;
        this.status = AuctionStatus.NOT_STARTED;
        this.bidHistory = new ArrayList<>();
        this.bidQueue = new PriorityQueue<>(BID_COMPARATOR);
        this.nextSequence = 1;
    }

    // ── Getters ──────────────────────────────────────────────────────────

    public String getAuctionId() { return auctionId; }
    public String getLotId() { return lotId; }
    public AuctionStatus getStatus() { return status; }
    public String getWinningBidId() { return winningBidId; }
    public String getWinningMerchantId() { return winningMerchantId; }
    public BigDecimal getWinningBidAmount() { return winningBidAmount; }
    public BigDecimal getTotalCropValue() { return totalCropValue; }
    public List<Bid> getBidHistory() { return bidHistory; }
    public PriorityQueue<Bid> getBidQueue() { return bidQueue; }
    public int getNextSequence() { return nextSequence; }

    // ── Setters ──────────────────────────────────────────────────────────

    public void setStatus(AuctionStatus status) { this.status = status; }
    public void setWinningBidId(String winningBidId) { this.winningBidId = winningBidId; }
    public void setWinningMerchantId(String winningMerchantId) { this.winningMerchantId = winningMerchantId; }
    public void setWinningBidAmount(BigDecimal winningBidAmount) { this.winningBidAmount = winningBidAmount; }
    public void setTotalCropValue(BigDecimal totalCropValue) { this.totalCropValue = totalCropValue; }
    public void setNextSequence(int nextSequence) { this.nextSequence = nextSequence; }

    /**
     * Adds a bid to both the PriorityQueue and the chronological bid history.
     * Synchronized for thread-safe concurrent bidding.
     *
     * @param bid the bid to add
     */
    public synchronized void addBid(Bid bid) {
        bidHistory.add(bid);
        bidQueue.add(bid);
        nextSequence++;
    }

    /**
     * Returns the current highest bid (the head of the PriorityQueue) without removing it.
     *
     * @return the highest bid, or null if no bids have been placed
     */
    public synchronized Bid peekHighestBid() {
        return bidQueue.peek();
    }

    /**
     * Returns the number of bids placed in this auction.
     */
    public synchronized int getBidCount() {
        return bidHistory.size();
    }

    @Override
    public synchronized String toString() {
        String result = String.format("Auction %s | Lot: %s | Status: %s | Bids: %d",
                auctionId, lotId, status, bidHistory.size());
        if (winningBidAmount != null) {
            result += String.format(" | Winner: %s | Winning Bid: INR %s",
                    winningMerchantId, winningBidAmount.toPlainString());
        }
        if (totalCropValue != null) {
            result += String.format(" | Total Value: INR %s", totalCropValue.toPlainString());
        }
        return result;
    }

    /**
     * Serializes this Auction to a pipe-delimited string for file persistence.
     * Winner fields are stored as empty strings if no winner.
     */
    public synchronized String toFileString() {
        return auctionId + "|" + lotId + "|" + status.name() + "|"
                + (winningBidId != null ? winningBidId : "") + "|"
                + (winningMerchantId != null ? winningMerchantId : "") + "|"
                + (winningBidAmount != null ? winningBidAmount.toPlainString() : "") + "|"
                + (totalCropValue != null ? totalCropValue.toPlainString() : "") + "|"
                + nextSequence;
    }

    /**
     * Deserializes an Auction from a pipe-delimited string.
     * Bids must be loaded separately and re-added via addBidFromFile().
     */
    public static Auction fromFileString(String line) {
        if (line == null || line.isBlank()) return null;
        String[] parts = line.split("\\|", -1);
        if (parts.length != 8) return null;
        try {
            Auction auction = new Auction(parts[0].trim(), parts[1].trim());
            auction.setStatus(AuctionStatus.valueOf(parts[2].trim()));
            if (!parts[3].trim().isEmpty()) auction.setWinningBidId(parts[3].trim());
            if (!parts[4].trim().isEmpty()) auction.setWinningMerchantId(parts[4].trim());
            if (!parts[5].trim().isEmpty()) {
                auction.setWinningBidAmount(new BigDecimal(parts[5].trim()).setScale(2, RoundingMode.HALF_UP));
            }
            if (!parts[6].trim().isEmpty()) {
                auction.setTotalCropValue(new BigDecimal(parts[6].trim()).setScale(2, RoundingMode.HALF_UP));
            }
            auction.setNextSequence(Integer.parseInt(parts[7].trim()));
            return auction;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Re-adds a bid loaded from file to both the PriorityQueue and bid history,
     * WITHOUT incrementing the sequence counter (since it's already set from the file).
     */
    public synchronized void addBidFromFile(Bid bid) {
        bidHistory.add(bid);
        bidQueue.add(bid);
        if (bid.getSequenceNumber() >= nextSequence) {
            nextSequence = bid.getSequenceNumber() + 1;
        }
    }
}
