package services;

import models.*;
import storage.DataStore;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Demonstrates concurrent multi-merchant bidding using Java Multithreading:
 *   - ExecutorService fixed thread pool
 *   - CountDownLatch for synchronized start and deterministic completion
 *   - Thread-safe AuctionService.placeBid() with per-auction synchronization
 */
public class ConcurrentBidSimulator {

    public static class SimulationReport {
        private final List<String> logs;
        private final Auction closedAuction;
        private final int acceptedBids;
        private final int rejectedBids;

        public SimulationReport(List<String> logs, Auction closedAuction, int acceptedBids, int rejectedBids) {
            this.logs = logs;
            this.closedAuction = closedAuction;
            this.acceptedBids = acceptedBids;
            this.rejectedBids = rejectedBids;
        }

        public List<String> getLogs() { return logs; }
        public Auction getClosedAuction() { return closedAuction; }
        public int getAcceptedBids() { return acceptedBids; }
        public int getRejectedBids() { return rejectedBids; }
    }

    /**
     * Runs an isolated concurrent bidding simulation in memory (does not pollute live data files).
     * Multiple merchant threads race simultaneously using CountDownLatch to test thread safety.
     */
    public static SimulationReport runIsolatedDemo() throws Exception {
        DataStore simStore = new DataStore();
        FarmerService fs = new FarmerService(simStore);
        MerchantService ms = new MerchantService(simStore);
        CropLotService cls = new CropLotService(simStore);
        AuctionService as = new AuctionService(simStore);

        Farmer farmer = fs.registerFarmer("Demo Farmer", "9999900001", "Nashik");
        Merchant m1 = ms.registerMerchant("Demo Merchant A", "9999900011", "Agro Traders");
        Merchant m2 = ms.registerMerchant("Demo Merchant B", "9999900012", "Mandi Exports");
        Merchant m3 = ms.registerMerchant("Demo Merchant C", "9999900013", "Kisan Wholesale");
        Merchant m4 = ms.registerMerchant("Demo Merchant D", "9999900014", "Bharat Grains");

        CropLot lot = cls.registerCropLot(farmer.getId(), "Onion", 20.0, "A", "2000.00");
        Auction auction = as.createAuction(lot.getLotId());
        as.startAuction(auction.getAuctionId());

        String[] merchantIds = {m1.getId(), m2.getId(), m3.getId(), m4.getId()};
        BigDecimal[] bidAmounts = {
                new BigDecimal("2200.00"),
                new BigDecimal("2500.00"),
                new BigDecimal("2500.00"), // intentional race with m2
                new BigDecimal("2850.00")
        };

        List<String> logs = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(merchantIds.length);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(merchantIds.length);
        AtomicInteger accepted = new AtomicInteger(0);
        AtomicInteger rejected = new AtomicInteger(0);

        for (int i = 0; i < merchantIds.length; i++) {
            final String mId = merchantIds[i];
            final BigDecimal amt = bidAmounts[i];
            pool.submit(() -> {
                String tName = Thread.currentThread().getName();
                try {
                    startGate.await(); // all threads start racing at the same instant
                    Bid bid = as.placeBid(auction.getAuctionId(), mId, amt);
                    accepted.incrementAndGet();
                    logs.add(String.format("[%s] Merchant %s bid INR %s -> ACCEPTED (%s, seq=%d)",
                            tName, mId, amt.toPlainString(), bid.getBidId(), bid.getSequenceNumber()));
                } catch (Exception e) {
                    rejected.incrementAndGet();
                    logs.add(String.format("[%s] Merchant %s bid INR %s -> REJECTED (%s)",
                            tName, mId, amt.toPlainString(), e.getMessage()));
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startGate.countDown();
        doneLatch.await(5, TimeUnit.SECONDS);
        pool.shutdownNow();

        Auction closed = as.closeAuction(auction.getAuctionId());
        return new SimulationReport(logs, closed, accepted.get(), rejected.get());
    }
}
