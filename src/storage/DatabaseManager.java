package storage;

import enums.AuctionStatus;
import enums.CropLotStatus;
import models.*;
import utils.IdGenerator;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * JDBC persistence bridge for MySQL using standard java.sql.* APIs.
 *
 * Design goals:
 *   - Compiles with ZERO external libraries (uses JDK java.sql.* only).
 *   - Uses PreparedStatement, Statement, ResultSet, DriverManager, and JDBC transactions.
 *   - Reads connection details from APMC_DB_* env vars or db.properties.
 *   - Gracefully detects if the MySQL Connector/J driver or server is unavailable
 *     so Phase 1 flat-file storage always continues working without crashing.
 */
public class DatabaseManager {
    private static final String MYSQL_DRIVER = "com.mysql.cj.jdbc.Driver";
    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/apmc_mandi?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

    private final String url;
    private final String user;
    private final String password;

    public DatabaseManager() {
        Properties props = loadProperties();
        this.url = resolveConfig("APMC_DB_URL", props.getProperty("db.url"), DEFAULT_URL);
        this.user = resolveConfig("APMC_DB_USER", props.getProperty("db.user"), "root");
        this.password = resolveConfig("APMC_DB_PASS", props.getProperty("db.password"), "");
    }

    public DatabaseManager(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public String getUrl() {
        return url;
    }

    public String getUser() {
        return user;
    }

    /**
     * Checks whether the MySQL JDBC driver class is present on the runtime classpath.
     */
    public boolean isDriverAvailable() {
        try {
            Class.forName(MYSQL_DRIVER);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * Attempts to open a JDBC connection to the configured database.
     *
     * @return an open Connection
     * @throws SQLException if the driver is missing or the connection fails
     */
    public Connection getConnection() throws SQLException {
        if (!isDriverAvailable()) {
            throw new SQLException("MySQL JDBC driver (" + MYSQL_DRIVER
                    + ") not found on classpath. Add mysql-connector-j JAR to classpath to connect live.");
        }
        return DriverManager.getConnection(url, user, password);
    }

    /**
     * Returns true if both the JDBC driver is available and a MySQL connection succeeds.
     */
    public boolean isConnected() {
        if (!isDriverAvailable()) {
            return false;
        }
        try (Connection conn = getConnection()) {
            return conn.isValid(2);
        } catch (SQLException e) {
            return false;
        }
    }

    /**
     * Tests the JDBC connection and returns a human-readable status message.
     */
    public String testConnection() {
        if (!isDriverAvailable()) {
            return "[OFFLINE] MySQL Connector/J driver not on classpath. File storage remains active.";
        }
        try (Connection conn = getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            return "[CONNECTED] " + meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion()
                    + " (Database: " + conn.getCatalog() + ")";
        } catch (SQLException e) {
            return "[OFFLINE] Connection failed (" + e.getMessage() + "). File storage remains active.";
        }
    }

    /**
     * Creates all required APMC mandi tables if they do not already exist.
     */
    public void initializeSchema(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS farmers (
                        farmer_id VARCHAR(20) PRIMARY KEY,
                        name      VARCHAR(100) NOT NULL,
                        phone     VARCHAR(15)  NOT NULL UNIQUE,
                        village   VARCHAR(100) NOT NULL
                    )""");
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS merchants (
                        merchant_id   VARCHAR(20) PRIMARY KEY,
                        name          VARCHAR(100) NOT NULL,
                        phone         VARCHAR(15)  NOT NULL UNIQUE,
                        business_name VARCHAR(120) NOT NULL
                    )""");
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS crop_lots (
                        lot_id        VARCHAR(20) PRIMARY KEY,
                        farmer_id     VARCHAR(20) NOT NULL,
                        crop_name     VARCHAR(100) NOT NULL,
                        quantity      DOUBLE NOT NULL,
                        quality_grade VARCHAR(5) NOT NULL,
                        minimum_bid   DECIMAL(12, 2) NOT NULL,
                        status        VARCHAR(20) NOT NULL,
                        CONSTRAINT fk_lot_farmer FOREIGN KEY (farmer_id) REFERENCES farmers(farmer_id)
                    )""");
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS auctions (
                        auction_id          VARCHAR(20) PRIMARY KEY,
                        lot_id              VARCHAR(20) NOT NULL,
                        status              VARCHAR(20) NOT NULL,
                        winning_bid_id      VARCHAR(20) NULL,
                        winning_merchant_id VARCHAR(20) NULL,
                        winning_bid_amount  DECIMAL(12, 2) NULL,
                        total_crop_value    DECIMAL(14, 2) NULL,
                        next_sequence       INT NOT NULL DEFAULT 1,
                        CONSTRAINT fk_auction_lot FOREIGN KEY (lot_id) REFERENCES crop_lots(lot_id)
                    )""");
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS bids (
                        bid_id          VARCHAR(20) PRIMARY KEY,
                        auction_id      VARCHAR(20) NOT NULL,
                        merchant_id     VARCHAR(20) NOT NULL,
                        amount          DECIMAL(12, 2) NOT NULL,
                        sequence_number INT NOT NULL,
                        CONSTRAINT fk_bid_auction  FOREIGN KEY (auction_id)  REFERENCES auctions(auction_id),
                        CONSTRAINT fk_bid_merchant FOREIGN KEY (merchant_id) REFERENCES merchants(merchant_id)
                    )""");
        }
    }

    /**
     * Synchronizes all in-memory DataStore records into MySQL inside a single atomic transaction.
     *
     * @param dataStore the active in-memory DataStore
     * @return summary message of synced row counts
     * @throws SQLException if driver is missing or any SQL error occurs (rolls back automatically)
     */
    public String syncToDatabase(DataStore dataStore) throws SQLException {
        synchronized (dataStore) {
            try (Connection conn = getConnection()) {
                initializeSchema(conn);
                boolean previousAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);

                try {
                    upsertFarmers(conn, dataStore.getAllFarmers());
                    upsertMerchants(conn, dataStore.getAllMerchants());
                    upsertCropLots(conn, dataStore.getAllCropLots());
                    upsertAuctions(conn, dataStore.getAllAuctions());
                    upsertBids(conn, dataStore.getAllBids());

                    conn.commit();
                    return String.format(
                            "Synced to MySQL: %d farmers, %d merchants, %d lots, %d auctions, %d bids.",
                            dataStore.getAllFarmers().size(),
                            dataStore.getAllMerchants().size(),
                            dataStore.getAllCropLots().size(),
                            dataStore.getAllAuctions().size(),
                            dataStore.getAllBids().size());
                } catch (SQLException e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(previousAutoCommit);
                }
            }
        }
    }

    /**
     * Loads all records from MySQL into the DataStore, re-links bids to Auction PriorityQueues,
     * and resyncs IdGenerator counters.
     *
     * @param dataStore target DataStore to populate
     * @return summary message of loaded row counts
     * @throws SQLException if driver is missing or query fails
     */
    public String loadFromDatabase(DataStore dataStore) throws SQLException {
        synchronized (dataStore) {
            try (Connection conn = getConnection()) {
                initializeSchema(conn);
                dataStore.clearAll();

                int maxFarmerId = 0, maxMerchantId = 0, maxLotId = 0, maxAuctionId = 0, maxBidId = 0;

                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT farmer_id, name, phone, village FROM farmers ORDER BY farmer_id");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Farmer f = new Farmer(
                                rs.getString("farmer_id"),
                                rs.getString("name"),
                                rs.getString("phone"),
                                rs.getString("village"));
                        dataStore.addFarmer(f);
                        maxFarmerId = Math.max(maxFarmerId, IdGenerator.extractNumericId(f.getId(), "F"));
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT merchant_id, name, phone, business_name FROM merchants ORDER BY merchant_id");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Merchant m = new Merchant(
                                rs.getString("merchant_id"),
                                rs.getString("name"),
                                rs.getString("phone"),
                                rs.getString("business_name"));
                        dataStore.addMerchant(m);
                        maxMerchantId = Math.max(maxMerchantId, IdGenerator.extractNumericId(m.getId(), "M"));
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT lot_id, farmer_id, crop_name, quantity, quality_grade, minimum_bid, status FROM crop_lots ORDER BY lot_id");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        CropLot lot = new CropLot(
                                rs.getString("lot_id"),
                                rs.getString("farmer_id"),
                                rs.getString("crop_name"),
                                rs.getDouble("quantity"),
                                rs.getString("quality_grade"),
                                rs.getBigDecimal("minimum_bid").setScale(2, RoundingMode.HALF_UP));
                        lot.setStatus(CropLotStatus.valueOf(rs.getString("status")));
                        dataStore.addCropLot(lot);
                        maxLotId = Math.max(maxLotId, IdGenerator.extractNumericId(lot.getLotId(), "LOT"));
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT auction_id, lot_id, status, winning_bid_id, winning_merchant_id, winning_bid_amount, total_crop_value, next_sequence FROM auctions ORDER BY auction_id");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Auction a = new Auction(rs.getString("auction_id"), rs.getString("lot_id"));
                        a.setStatus(AuctionStatus.valueOf(rs.getString("status")));
                        a.setWinningBidId(rs.getString("winning_bid_id"));
                        a.setWinningMerchantId(rs.getString("winning_merchant_id"));
                        BigDecimal winAmt = rs.getBigDecimal("winning_bid_amount");
                        if (winAmt != null) a.setWinningBidAmount(winAmt.setScale(2, RoundingMode.HALF_UP));
                        BigDecimal totalVal = rs.getBigDecimal("total_crop_value");
                        if (totalVal != null) a.setTotalCropValue(totalVal.setScale(2, RoundingMode.HALF_UP));
                        a.setNextSequence(rs.getInt("next_sequence"));
                        dataStore.addAuction(a);
                        maxAuctionId = Math.max(maxAuctionId, IdGenerator.extractNumericId(a.getAuctionId(), "AUC"));
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT bid_id, auction_id, merchant_id, amount, sequence_number FROM bids ORDER BY sequence_number, bid_id");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Bid b = new Bid(
                                rs.getString("bid_id"),
                                rs.getString("auction_id"),
                                rs.getString("merchant_id"),
                                rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP),
                                rs.getInt("sequence_number"));
                        dataStore.addBid(b);
                        maxBidId = Math.max(maxBidId, IdGenerator.extractNumericId(b.getBidId(), "BID"));
                        Auction auction = dataStore.getAllAuctions().get(b.getAuctionId());
                        if (auction != null) {
                            auction.addBidFromFile(b);
                        }
                    }
                }

                IdGenerator.resyncFarmer(maxFarmerId);
                IdGenerator.resyncMerchant(maxMerchantId);
                IdGenerator.resyncCropLot(maxLotId);
                IdGenerator.resyncAuction(maxAuctionId);
                IdGenerator.resyncBid(maxBidId);
                dataStore.clearDirty();

                return String.format(
                        "Loaded from MySQL: %d farmers, %d merchants, %d lots, %d auctions, %d bids.",
                        dataStore.getAllFarmers().size(),
                        dataStore.getAllMerchants().size(),
                        dataStore.getAllCropLots().size(),
                        dataStore.getAllAuctions().size(),
                        dataStore.getAllBids().size());
            }
        }
    }

    /**
     * Queries row counts for all 5 tables from MySQL.
     */
    public Map<String, Integer> getTableCounts() throws SQLException {
        Map<String, Integer> counts = new LinkedHashMap<>();
        String[] tables = {"farmers", "merchants", "crop_lots", "auctions", "bids"};
        try (Connection conn = getConnection()) {
            initializeSchema(conn);
            for (String table : tables) {
                try (Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    if (rs.next()) {
                        counts.put(table, rs.getInt(1));
                    }
                }
            }
        }
        return counts;
    }

    // ── Private batch upsert helpers ─────────────────────────────────────

    private void upsertFarmers(Connection conn, Map<String, Farmer> farmers) throws SQLException {
        String sql = """
                INSERT INTO farmers (farmer_id, name, phone, village)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE name = VALUES(name), phone = VALUES(phone), village = VALUES(village)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Farmer f : farmers.values()) {
                ps.setString(1, f.getId());
                ps.setString(2, f.getName());
                ps.setString(3, f.getPhone());
                ps.setString(4, f.getVillage());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void upsertMerchants(Connection conn, Map<String, Merchant> merchants) throws SQLException {
        String sql = """
                INSERT INTO merchants (merchant_id, name, phone, business_name)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE name = VALUES(name), phone = VALUES(phone), business_name = VALUES(business_name)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Merchant m : merchants.values()) {
                ps.setString(1, m.getId());
                ps.setString(2, m.getName());
                ps.setString(3, m.getPhone());
                ps.setString(4, m.getBusinessName());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void upsertCropLots(Connection conn, Map<String, CropLot> lots) throws SQLException {
        String sql = """
                INSERT INTO crop_lots (lot_id, farmer_id, crop_name, quantity, quality_grade, minimum_bid, status)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE crop_name = VALUES(crop_name), quantity = VALUES(quantity),
                    quality_grade = VALUES(quality_grade), minimum_bid = VALUES(minimum_bid), status = VALUES(status)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CropLot lot : lots.values()) {
                ps.setString(1, lot.getLotId());
                ps.setString(2, lot.getFarmerId());
                ps.setString(3, lot.getCropName());
                ps.setDouble(4, lot.getQuantity());
                ps.setString(5, lot.getQualityGrade());
                ps.setBigDecimal(6, lot.getMinimumBid());
                ps.setString(7, lot.getStatus().name());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void upsertAuctions(Connection conn, Map<String, Auction> auctions) throws SQLException {
        String sql = """
                INSERT INTO auctions (auction_id, lot_id, status, winning_bid_id, winning_merchant_id,
                    winning_bid_amount, total_crop_value, next_sequence)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE status = VALUES(status), winning_bid_id = VALUES(winning_bid_id),
                    winning_merchant_id = VALUES(winning_merchant_id), winning_bid_amount = VALUES(winning_bid_amount),
                    total_crop_value = VALUES(total_crop_value), next_sequence = VALUES(next_sequence)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Auction a : auctions.values()) {
                ps.setString(1, a.getAuctionId());
                ps.setString(2, a.getLotId());
                ps.setString(3, a.getStatus().name());
                ps.setString(4, a.getWinningBidId());
                ps.setString(5, a.getWinningMerchantId());
                if (a.getWinningBidAmount() != null) {
                    ps.setBigDecimal(6, a.getWinningBidAmount());
                } else {
                    ps.setNull(6, Types.DECIMAL);
                }
                if (a.getTotalCropValue() != null) {
                    ps.setBigDecimal(7, a.getTotalCropValue());
                } else {
                    ps.setNull(7, Types.DECIMAL);
                }
                ps.setInt(8, a.getNextSequence());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void upsertBids(Connection conn, Map<String, Bid> bids) throws SQLException {
        String sql = """
                INSERT INTO bids (bid_id, auction_id, merchant_id, amount, sequence_number)
                VALUES (?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE amount = VALUES(amount), sequence_number = VALUES(sequence_number)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Bid b : bids.values()) {
                ps.setString(1, b.getBidId());
                ps.setString(2, b.getAuctionId());
                ps.setString(3, b.getMerchantId());
                ps.setBigDecimal(4, b.getAmount());
                ps.setInt(5, b.getSequenceNumber());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static Properties loadProperties() {
        Properties props = new Properties();
        Path path = Paths.get("db.properties");
        if (Files.exists(path)) {
            try (InputStream in = Files.newInputStream(path)) {
                props.load(in);
            } catch (IOException ignored) {}
        }
        return props;
    }

    private static String resolveConfig(String envKey, String propValue, String defaultValue) {
        String envVal = System.getenv(envKey);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        if (propValue != null && !propValue.isBlank()) {
            return propValue.trim();
        }
        return defaultValue;
    }
}
