package storage;

import models.*;
import utils.FileHandler;
import utils.IdGenerator;

import java.util.*;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Central in-memory storage using LinkedHashMap (O(1) lookup + insertion order),
 * with simple file save/load support for offline mode and tests.
 */
public class DataStore {
    private final LinkedHashMap<String, Farmer> farmers = new LinkedHashMap<>();
    private final LinkedHashMap<String, Merchant> merchants = new LinkedHashMap<>();
    private final LinkedHashMap<String, CropLot> cropLots = new LinkedHashMap<>();
    private final LinkedHashMap<String, Auction> auctions = new LinkedHashMap<>();
    private final LinkedHashMap<String, Bid> bids = new LinkedHashMap<>();

    private String dataDir = "data";
    private volatile boolean dirty = false;

    public DataStore() {}

    public DataStore(String dataDir) {
        this.dataDir = dataDir;
    }

    public String getDataDir() { return dataDir; }
    public boolean isDirty() { return dirty; }
    public void markDirty() { this.dirty = true; }
    public void clearDirty() { this.dirty = false; }

    public synchronized void addFarmer(Farmer f)     { farmers.put(f.getId(), f); dirty = true; }
    public synchronized void addMerchant(Merchant m) { merchants.put(m.getId(), m); dirty = true; }
    public synchronized void addCropLot(CropLot l)   { cropLots.put(l.getLotId(), l); dirty = true; }
    public synchronized void addAuction(Auction a)   { auctions.put(a.getAuctionId(), a); dirty = true; }
    public synchronized void addBid(Bid b)           { bids.put(b.getBidId(), b); dirty = true; }

    public synchronized Map<String, Farmer> getAllFarmers()     { return farmers; }
    public synchronized Map<String, Merchant> getAllMerchants() { return merchants; }
    public synchronized Map<String, CropLot> getAllCropLots()   { return cropLots; }
    public synchronized Map<String, Auction> getAllAuctions()   { return auctions; }
    public synchronized Map<String, Bid> getAllBids()           { return bids; }

    /** Saves all in-memory records to pipe-delimited files in dataDir. */
    public synchronized void saveAll() {
        FileHandler.ensureDirectory(dataDir);
        writeFile("/farmers.txt", farmers.values(), Farmer::toFileString);
        writeFile("/merchants.txt", merchants.values(), Merchant::toFileString);
        writeFile("/cropLots.txt", cropLots.values(), CropLot::toFileString);
        writeFile("/auctions.txt", auctions.values(), Auction::toFileString);
        writeFile("/bids.txt", bids.values(), Bid::toFileString);
        dirty = false;
    }

    /** Loads all records from files in dataDir and resyncs IdGenerator counters. */
    public synchronized void loadAll() {
        clearAll();
        FileHandler.ensureDirectory(dataDir);

        loadFile("/farmers.txt", farmers, Farmer::fromFileString, Farmer::getId, "F", IdGenerator::resyncFarmer);
        loadFile("/merchants.txt", merchants, Merchant::fromFileString, Merchant::getId, "M", IdGenerator::resyncMerchant);
        loadFile("/cropLots.txt", cropLots, CropLot::fromFileString, CropLot::getLotId, "LOT", IdGenerator::resyncCropLot);
        loadFile("/auctions.txt", auctions, Auction::fromFileString, Auction::getAuctionId, "AUC", IdGenerator::resyncAuction);
        loadFile("/bids.txt", bids, Bid::fromFileString, Bid::getBidId, "BID", IdGenerator::resyncBid);

        // Re-link loaded bids back into their Auction's PriorityQueue and history
        for (Bid b : bids.values()) {
            Auction auction = auctions.get(b.getAuctionId());
            if (auction != null) {
                auction.addBidFromFile(b);
            }
        }
        dirty = false;
    }

    public synchronized void clearAll() {
        farmers.clear();
        merchants.clear();
        cropLots.clear();
        auctions.clear();
        bids.clear();
        dirty = false;
    }

    private <T> void writeFile(String fileName, Collection<T> items, Function<T, String> serializer) {
        List<String> lines = new ArrayList<>();
        for (T item : items) {
            lines.add(serializer.apply(item));
        }
        FileHandler.writeLines(dataDir + fileName, lines);
    }

    private <T> void loadFile(String fileName, Map<String, T> map, Function<String, T> parser,
                              Function<T, String> idGetter, String prefix, IntConsumer resync) {
        int maxId = 0;
        for (String line : FileHandler.readLines(dataDir + fileName)) {
            T obj = parser.apply(line);
            if (obj != null) {
                String id = idGetter.apply(obj);
                map.put(id, obj);
                maxId = Math.max(maxId, IdGenerator.extractNumericId(id, prefix));
            } else {
                System.err.println("[WARNING] Skipping malformed line in " + fileName + ": " + line);
            }
        }
        resync.accept(maxId);
    }
}
