package storage;

import enums.AuctionStatus;
import enums.CropLotStatus;
import models.*;
import utils.IdGenerator;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

/**
 * Simple JDBC manager for connecting DataStore with MySQL (apmc_mandi).
 * Saves in-memory data to MySQL and fetches stored records back on startup/demo.
 */
public class DatabaseManager {
    private static final String DRIVER = "com.mysql.cj.jdbc.Driver";
    private static final String DEFAULT_URL = "jdbc:mysql://localhost:3306/apmc_mandi";

    private final String url;
    private final String user;
    private final String password;

    public DatabaseManager() {
        Properties props = new Properties();
        Path cfg = Paths.get("db.properties");
        if (Files.exists(cfg)) {
            try (InputStream in = Files.newInputStream(cfg)) {
                props.load(in);
            } catch (Exception ignored) {}
        }
        this.url = props.getProperty("db.url", DEFAULT_URL).trim();
        this.user = props.getProperty("db.user", "root").trim();
        this.password = props.getProperty("db.password", "").trim();
    }

    public DatabaseManager(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public String getUrl()  { return url; }
    public String getUser() { return user; }

    public boolean isDriverAvailable() {
        try {
            Class.forName(DRIVER);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    public Connection getConnection() throws SQLException {
        if (!isDriverAvailable()) {
            throw new SQLException("MySQL JDBC driver not found on classpath.");
        }
        return DriverManager.getConnection(url, user, password);
    }

    public boolean isConnected() {
        try (Connection conn = getConnection()) {
            return conn.isValid(2);
        } catch (SQLException e) {
            return false;
        }
    }

    public String testConnection() {
        try (Connection conn = getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            return "[CONNECTED] " + meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion()
                    + " (Database: " + conn.getCatalog() + ")";
        } catch (SQLException e) {
            return "[OFFLINE] " + e.getMessage();
        }
    }

    /** Saves all DataStore records into MySQL inside one transaction. */
    public String syncToDatabase(DataStore store) throws SQLException {
        synchronized (store) {
            try (Connection conn = getConnection()) {
                conn.setAutoCommit(false);
                try {
                    saveFarmers(conn, store.getAllFarmers().values());
                    saveMerchants(conn, store.getAllMerchants().values());
                    saveCropLots(conn, store.getAllCropLots().values());
                    saveAuctions(conn, store.getAllAuctions().values());
                    saveBids(conn, store.getAllBids().values());
                    conn.commit();
                    return String.format("Synced to MySQL: %d farmers, %d merchants, %d lots, %d auctions, %d bids.",
                            store.getAllFarmers().size(), store.getAllMerchants().size(),
                            store.getAllCropLots().size(), store.getAllAuctions().size(),
                            store.getAllBids().size());
                } catch (SQLException e) {
                    conn.rollback();
                    throw e;
                }
            }
        }
    }

    /** Fetches all records from MySQL into DataStore and restores Auction queues & IDs. */
    public String loadFromDatabase(DataStore store) throws SQLException {
        synchronized (store) {
            try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
                store.clearAll();
                int maxF = 0, maxM = 0, maxL = 0, maxA = 0, maxB = 0;

                try (ResultSet rs = stmt.executeQuery("SELECT * FROM farmers ORDER BY farmer_id")) {
                    while (rs.next()) {
                        Farmer f = new Farmer(rs.getString("farmer_id"), rs.getString("name"),
                                rs.getString("phone"), rs.getString("village"));
                        store.addFarmer(f);
                        maxF = Math.max(maxF, IdGenerator.extractNumericId(f.getId(), "F"));
                    }
                }
                try (ResultSet rs = stmt.executeQuery("SELECT * FROM merchants ORDER BY merchant_id")) {
                    while (rs.next()) {
                        Merchant m = new Merchant(rs.getString("merchant_id"), rs.getString("name"),
                                rs.getString("phone"), rs.getString("business_name"));
                        store.addMerchant(m);
                        maxM = Math.max(maxM, IdGenerator.extractNumericId(m.getId(), "M"));
                    }
                }
                try (ResultSet rs = stmt.executeQuery("SELECT * FROM crop_lots ORDER BY lot_id")) {
                    while (rs.next()) {
                        CropLot lot = new CropLot(rs.getString("lot_id"), rs.getString("farmer_id"),
                                rs.getString("crop_name"), rs.getDouble("quantity"),
                                rs.getString("quality_grade"), rs.getBigDecimal("minimum_bid").setScale(2, RoundingMode.HALF_UP));
                        lot.setStatus(CropLotStatus.valueOf(rs.getString("status")));
                        store.addCropLot(lot);
                        maxL = Math.max(maxL, IdGenerator.extractNumericId(lot.getLotId(), "LOT"));
                    }
                }
                try (ResultSet rs = stmt.executeQuery("SELECT * FROM auctions ORDER BY auction_id")) {
                    while (rs.next()) {
                        Auction a = new Auction(rs.getString("auction_id"), rs.getString("lot_id"));
                        a.setStatus(AuctionStatus.valueOf(rs.getString("status")));
                        a.setWinningBidId(rs.getString("winning_bid_id"));
                        a.setWinningMerchantId(rs.getString("winning_merchant_id"));
                        BigDecimal winAmt = rs.getBigDecimal("winning_bid_amount");
                        if (winAmt != null) a.setWinningBidAmount(winAmt.setScale(2, RoundingMode.HALF_UP));
                        BigDecimal total = rs.getBigDecimal("total_crop_value");
                        if (total != null) a.setTotalCropValue(total.setScale(2, RoundingMode.HALF_UP));
                        a.setNextSequence(rs.getInt("next_sequence"));
                        store.addAuction(a);
                        maxA = Math.max(maxA, IdGenerator.extractNumericId(a.getAuctionId(), "AUC"));
                    }
                }
                try (ResultSet rs = stmt.executeQuery("SELECT * FROM bids ORDER BY sequence_number, bid_id")) {
                    while (rs.next()) {
                        Bid b = new Bid(rs.getString("bid_id"), rs.getString("auction_id"),
                                rs.getString("merchant_id"),
                                rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP),
                                rs.getInt("sequence_number"));
                        store.addBid(b);
                        maxB = Math.max(maxB, IdGenerator.extractNumericId(b.getBidId(), "BID"));
                        Auction auc = store.getAllAuctions().get(b.getAuctionId());
                        if (auc != null) auc.addBidFromFile(b);
                    }
                }

                IdGenerator.resyncFarmer(maxF);
                IdGenerator.resyncMerchant(maxM);
                IdGenerator.resyncCropLot(maxL);
                IdGenerator.resyncAuction(maxA);
                IdGenerator.resyncBid(maxB);
                store.clearDirty();

                return String.format("Loaded from MySQL: %d farmers, %d merchants, %d lots, %d auctions, %d bids.",
                        store.getAllFarmers().size(), store.getAllMerchants().size(),
                        store.getAllCropLots().size(), store.getAllAuctions().size(),
                        store.getAllBids().size());
            }
        }
    }

    /** Returns row counts for all 5 MySQL tables. */
    public Map<String, Integer> getTableCounts() throws SQLException {
        Map<String, Integer> counts = new LinkedHashMap<>();
        String[] tables = {"farmers", "merchants", "crop_lots", "auctions", "bids"};
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            for (String table : tables) {
                try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    if (rs.next()) counts.put(table, rs.getInt(1));
                }
            }
        }
        return counts;
    }

    private void saveFarmers(Connection conn, Collection<Farmer> list) throws SQLException {
        String sql = "INSERT INTO farmers VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE name=?, phone=?, village=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Farmer f : list) {
                ps.setString(1, f.getId());
                ps.setString(2, f.getName());
                ps.setString(3, f.getPhone());
                ps.setString(4, f.getVillage());
                ps.setString(5, f.getName());
                ps.setString(6, f.getPhone());
                ps.setString(7, f.getVillage());
                ps.executeUpdate();
            }
        }
    }

    private void saveMerchants(Connection conn, Collection<Merchant> list) throws SQLException {
        String sql = "INSERT INTO merchants VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE name=?, phone=?, business_name=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Merchant m : list) {
                ps.setString(1, m.getId());
                ps.setString(2, m.getName());
                ps.setString(3, m.getPhone());
                ps.setString(4, m.getBusinessName());
                ps.setString(5, m.getName());
                ps.setString(6, m.getPhone());
                ps.setString(7, m.getBusinessName());
                ps.executeUpdate();
            }
        }
    }

    private void saveCropLots(Connection conn, Collection<CropLot> list) throws SQLException {
        String sql = "INSERT INTO crop_lots VALUES (?, ?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE crop_name=?, quantity=?, quality_grade=?, minimum_bid=?, status=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CropLot l : list) {
                ps.setString(1, l.getLotId());
                ps.setString(2, l.getFarmerId());
                ps.setString(3, l.getCropName());
                ps.setDouble(4, l.getQuantity());
                ps.setString(5, l.getQualityGrade());
                ps.setBigDecimal(6, l.getMinimumBid());
                ps.setString(7, l.getStatus().name());
                ps.setString(8, l.getCropName());
                ps.setDouble(9, l.getQuantity());
                ps.setString(10, l.getQualityGrade());
                ps.setBigDecimal(11, l.getMinimumBid());
                ps.setString(12, l.getStatus().name());
                ps.executeUpdate();
            }
        }
    }

    private void saveAuctions(Connection conn, Collection<Auction> list) throws SQLException {
        String sql = "INSERT INTO auctions VALUES (?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE status=?, winning_bid_id=?, winning_merchant_id=?, winning_bid_amount=?, total_crop_value=?, next_sequence=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Auction a : list) {
                ps.setString(1, a.getAuctionId());
                ps.setString(2, a.getLotId());
                ps.setString(3, a.getStatus().name());
                ps.setString(4, a.getWinningBidId());
                ps.setString(5, a.getWinningMerchantId());
                ps.setObject(6, a.getWinningBidAmount(), Types.DECIMAL);
                ps.setObject(7, a.getTotalCropValue(), Types.DECIMAL);
                ps.setInt(8, a.getNextSequence());
                ps.setString(9, a.getStatus().name());
                ps.setString(10, a.getWinningBidId());
                ps.setString(11, a.getWinningMerchantId());
                ps.setObject(12, a.getWinningBidAmount(), Types.DECIMAL);
                ps.setObject(13, a.getTotalCropValue(), Types.DECIMAL);
                ps.setInt(14, a.getNextSequence());
                ps.executeUpdate();
            }
        }
    }

    private void saveBids(Connection conn, Collection<Bid> list) throws SQLException {
        String sql = "INSERT INTO bids VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE amount=?, sequence_number=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Bid b : list) {
                ps.setString(1, b.getBidId());
                ps.setString(2, b.getAuctionId());
                ps.setString(3, b.getMerchantId());
                ps.setBigDecimal(4, b.getAmount());
                ps.setInt(5, b.getSequenceNumber());
                ps.setBigDecimal(6, b.getAmount());
                ps.setInt(7, b.getSequenceNumber());
                ps.executeUpdate();
            }
        }
    }
}
