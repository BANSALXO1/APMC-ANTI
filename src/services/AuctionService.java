package services;

import enums.AuctionStatus;
import enums.CropLotStatus;
import exceptions.EntityNotFoundException;
import exceptions.InvalidAuctionStateException;
import exceptions.InvalidBidException;
import models.Auction;
import models.Bid;
import models.CropLot;
import models.Merchant;
import storage.DataStore;
import utils.IdGenerator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Service layer for the APMC mandi auction engine.
 *
 * Key design:
 *   - PriorityQueue<Bid> with Comparator: highest amount DESC, earliest sequence ASC (tie-breaker)
 *   - BigDecimal (scale 2, HALF_UP) for all monetary values
 *   - Strict state machine: NOT_STARTED → ACTIVE → COMPLETED (or CANCELLED)
 *   - CropLotStatus lifecycle: AVAILABLE → UNDER_AUCTION → SOLD / UNSOLD
 *   - Rejects bids from unregistered merchants, bids < minimumBid, bids <= currentHighest
 *   - Clean UNSOLD handling when zero bids at close
 *   - Total Crop Value = Quantity × Winning Bid (BigDecimal)
 */
public class AuctionService {
    private final DataStore dataStore;

    public AuctionService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    /**
     * Creates a new auction for a crop lot that is AVAILABLE.
     * Sets lot status to UNDER_AUCTION and auction status to NOT_STARTED.
     *
     * @param lotId the crop lot ID
     * @return the newly created Auction
     * @throws EntityNotFoundException       if the lot does not exist
     * @throws InvalidAuctionStateException  if the lot is not AVAILABLE
     */
    public Auction createAuction(String lotId)
            throws EntityNotFoundException, InvalidAuctionStateException {
        synchronized (dataStore) {
            CropLot lot = dataStore.getAllCropLots().get(lotId);
            if (lot == null) {
                throw new EntityNotFoundException("Crop lot not found with ID: " + lotId);
            }
            if (lot.getStatus() != CropLotStatus.AVAILABLE) {
                throw new InvalidAuctionStateException(
                        "Crop lot " + lotId + " is not AVAILABLE. Current status: " + lot.getStatus());
            }

            // Check if an auction already exists for this lot
            for (Auction a : dataStore.getAllAuctions().values()) {
                if (a.getLotId().equals(lotId) && a.getStatus() != AuctionStatus.COMPLETED
                        && a.getStatus() != AuctionStatus.CANCELLED) {
                    throw new InvalidAuctionStateException(
                            "An auction (" + a.getAuctionId() + ") already exists for lot " + lotId);
                }
            }

            String auctionId = IdGenerator.nextAuctionId();
            Auction auction = new Auction(auctionId, lotId);
            lot.setStatus(CropLotStatus.UNDER_AUCTION);
            dataStore.addAuction(auction);
            return auction;
        }
    }

    /**
     * Starts an auction, changing its status from NOT_STARTED to ACTIVE.
     *
     * @param auctionId the auction ID
     * @return the started Auction
     * @throws EntityNotFoundException       if the auction does not exist
     * @throws InvalidAuctionStateException  if the auction is not in NOT_STARTED state
     */
    public Auction startAuction(String auctionId)
            throws EntityNotFoundException, InvalidAuctionStateException {
        Auction auction = getAuctionById(auctionId);
        if (auction.getStatus() != AuctionStatus.NOT_STARTED) {
            throw new InvalidAuctionStateException(
                    "Auction " + auctionId + " cannot be started. Current status: " + auction.getStatus());
        }
        auction.setStatus(AuctionStatus.ACTIVE);
        dataStore.markDirty();
        return auction;
    }

    /**
     * Places a bid on an active auction.
     *
     * Guards:
     *   1. Auction must be ACTIVE
     *   2. Merchant must be registered
     *   3. Bid amount must be >= minimumBid of the lot
     *   4. Bid amount must be > current highest bid (if any)
     *
     * @param auctionId  the auction ID
     * @param merchantId the merchant placing the bid
     * @param amount     the bid amount in INR
     * @return the placed Bid
     * @throws EntityNotFoundException       if auction or merchant not found
     * @throws InvalidAuctionStateException  if auction is not ACTIVE
     * @throws InvalidBidException           if bid violates rules
     */
    public Bid placeBid(String auctionId, String merchantId, BigDecimal amount)
            throws EntityNotFoundException, InvalidAuctionStateException, InvalidBidException {
        // Consistent lock ordering: always acquire dataStore before auction to prevent deadlock
        // with background AutoSaveThread.saveAll() (which holds dataStore and calls auction.toFileString()).
        synchronized (dataStore) {
            Auction auction = getAuctionById(auctionId);

            // Guard 1: Auction must be ACTIVE
            if (auction.getStatus() != AuctionStatus.ACTIVE) {
                throw new InvalidAuctionStateException(
                        "Cannot place bids. Auction " + auctionId + " status: " + auction.getStatus());
            }

            // Guard 2: Merchant must be registered
            Merchant merchant = dataStore.getAllMerchants().get(merchantId);
            if (merchant == null) {
                throw new EntityNotFoundException(
                        "Merchant not found with ID: " + merchantId + ". Only registered merchants can bid.");
            }

            synchronized (auction) {
                if (auction.getStatus() != AuctionStatus.ACTIVE) {
                    throw new InvalidAuctionStateException(
                            "Cannot place bids. Auction " + auctionId + " status: " + auction.getStatus());
                }

                // Get the crop lot for minimum bid check
                CropLot lot = dataStore.getAllCropLots().get(auction.getLotId());
                if (lot == null) {
                    throw new EntityNotFoundException("Crop lot not found with ID: " + auction.getLotId());
                }

                // Guard 3: Bid must be >= minimumBid
                BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_UP);
                if (scaledAmount.compareTo(lot.getMinimumBid()) < 0) {
                    throw new InvalidBidException(
                            "Bid amount INR " + scaledAmount.toPlainString()
                                    + " is below the minimum bid of INR " + lot.getMinimumBid().toPlainString());
                }

                // Guard 4: Bid must be > current highest bid
                Bid currentHighest = auction.peekHighestBid();
                if (currentHighest != null && scaledAmount.compareTo(currentHighest.getAmount()) <= 0) {
                    throw new InvalidBidException(
                            "Bid amount INR " + scaledAmount.toPlainString()
                                    + " must be greater than the current highest bid of INR "
                                    + currentHighest.getAmount().toPlainString());
                }

                // Create and register the bid
                String bidId = IdGenerator.nextBidId();
                Bid bid = new Bid(bidId, auctionId, merchantId, scaledAmount, auction.getNextSequence());
                auction.addBid(bid);
                dataStore.addBid(bid);
                return bid;
            }
        }
    }

    /**
     * Closes an auction and determines the result.
     *
     * If bids exist:
     *   - Winner = PriorityQueue.peek() (highest amount, earliest on tie)
     *   - Lot status → SOLD
     *   - Total Crop Value = Quantity × Winning Bid (BigDecimal, scale 2, HALF_UP)
     *
     * If no bids:
     *   - Lot status → UNSOLD
     *   - No winner recorded
     *
     * Auction status → COMPLETED in both cases.
     *
     * @param auctionId the auction ID
     * @return the closed Auction with results populated
     * @throws EntityNotFoundException       if auction or lot not found
     * @throws InvalidAuctionStateException  if auction is not ACTIVE
     */
    public Auction closeAuction(String auctionId)
            throws EntityNotFoundException, InvalidAuctionStateException {
        synchronized (dataStore) {
            Auction auction = getAuctionById(auctionId);

            synchronized (auction) {
                if (auction.getStatus() != AuctionStatus.ACTIVE) {
                    throw new InvalidAuctionStateException(
                            "Auction " + auctionId + " cannot be closed. Current status: " + auction.getStatus());
                }

                CropLot lot = dataStore.getAllCropLots().get(auction.getLotId());
                if (lot == null) {
                    throw new EntityNotFoundException("Crop lot not found with ID: " + auction.getLotId());
                }

                if (auction.getBidCount() > 0) {
                    // Winner is at the head of the PriorityQueue
                    Bid winner = auction.peekHighestBid();
                    auction.setWinningBidId(winner.getBidId());
                    auction.setWinningMerchantId(winner.getMerchantId());
                    auction.setWinningBidAmount(winner.getAmount());

                    // Total Crop Value = Quantity × Winning Bid (BigDecimal)
                    BigDecimal quantity = BigDecimal.valueOf(lot.getQuantity())
                            .setScale(2, RoundingMode.HALF_UP);
                    BigDecimal totalValue = quantity.multiply(winner.getAmount())
                            .setScale(2, RoundingMode.HALF_UP);
                    auction.setTotalCropValue(totalValue);

                    lot.setStatus(CropLotStatus.SOLD);
                } else {
                    // No bids — lot is UNSOLD
                    lot.setStatus(CropLotStatus.UNSOLD);
                }

                auction.setStatus(AuctionStatus.COMPLETED);
                dataStore.markDirty();
                return auction;
            }
        }
    }

    /**
     * Retrieves an auction by ID.
     *
     * @param auctionId the auction ID
     * @return the Auction
     * @throws EntityNotFoundException if no auction with the given ID exists
     */
    public Auction getAuctionById(String auctionId) throws EntityNotFoundException {
        Auction auction = dataStore.getAllAuctions().get(auctionId);
        if (auction == null) {
            throw new EntityNotFoundException("Auction not found with ID: " + auctionId);
        }
        return auction;
    }

    /**
     * Returns all auctions.
     */
    public List<Auction> getAllAuctions() {
        synchronized (dataStore) {
            return new ArrayList<>(dataStore.getAllAuctions().values());
        }
    }

    /**
     * Returns all auctions with a specific status.
     */
    public List<Auction> getAuctionsByStatus(AuctionStatus status) {
        synchronized (dataStore) {
            List<Auction> result = new ArrayList<>();
            for (Auction a : dataStore.getAllAuctions().values()) {
                if (a.getStatus() == status) {
                    result.add(a);
                }
            }
            return result;
        }
    }

    /**
     * Computes the total traded value across all COMPLETED auctions with winners.
     *
     * @return total traded value as BigDecimal
     */
    public BigDecimal getTotalTradedValue() {
        synchronized (dataStore) {
            BigDecimal total = BigDecimal.ZERO;
            for (Auction a : dataStore.getAllAuctions().values()) {
                if (a.getStatus() == AuctionStatus.COMPLETED && a.getTotalCropValue() != null) {
                    total = total.add(a.getTotalCropValue());
                }
            }
            return total.setScale(2, RoundingMode.HALF_UP);
        }
    }
}
