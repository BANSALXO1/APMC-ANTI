-- ============================================================================
-- APMC Mandi Crop Auction & Farmer Trading Management System
-- MySQL Database Schema File
-- Run this script in MySQL Workbench or MySQL CLI before connecting via JDBC.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS apmc_mandi;
USE apmc_mandi;

-- 1. Farmers (matches models.Farmer)
CREATE TABLE IF NOT EXISTS farmers (
    farmer_id VARCHAR(20)  PRIMARY KEY,
    name      VARCHAR(100) NOT NULL,
    phone     VARCHAR(15)  NOT NULL UNIQUE,
    village   VARCHAR(100) NOT NULL
);

-- 2. Merchants (matches models.Merchant)
CREATE TABLE IF NOT EXISTS merchants (
    merchant_id   VARCHAR(20)  PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    phone         VARCHAR(15)  NOT NULL UNIQUE,
    business_name VARCHAR(120) NOT NULL
);

-- 3. Crop Lots (matches models.CropLot)
CREATE TABLE IF NOT EXISTS crop_lots (
    lot_id        VARCHAR(20)    PRIMARY KEY,
    farmer_id     VARCHAR(20)    NOT NULL,
    crop_name     VARCHAR(100)   NOT NULL,
    quantity      DOUBLE         NOT NULL,
    quality_grade VARCHAR(5)     NOT NULL,
    minimum_bid   DECIMAL(12, 2) NOT NULL,
    status        VARCHAR(20)    NOT NULL DEFAULT 'AVAILABLE',
    CONSTRAINT fk_lot_farmer FOREIGN KEY (farmer_id) REFERENCES farmers(farmer_id)
);

-- 4. Auctions (matches models.Auction)
CREATE TABLE IF NOT EXISTS auctions (
    auction_id          VARCHAR(20)    PRIMARY KEY,
    lot_id              VARCHAR(20)    NOT NULL,
    status              VARCHAR(20)    NOT NULL DEFAULT 'NOT_STARTED',
    winning_bid_id      VARCHAR(20)    NULL,
    winning_merchant_id VARCHAR(20)    NULL,
    winning_bid_amount  DECIMAL(12, 2) NULL,
    total_crop_value    DECIMAL(14, 2) NULL,
    next_sequence       INT            NOT NULL DEFAULT 1,
    CONSTRAINT fk_auction_lot FOREIGN KEY (lot_id) REFERENCES crop_lots(lot_id)
);

-- 5. Bids (matches models.Bid)
CREATE TABLE IF NOT EXISTS bids (
    bid_id          VARCHAR(20)    PRIMARY KEY,
    auction_id      VARCHAR(20)    NOT NULL,
    merchant_id     VARCHAR(20)    NOT NULL,
    amount          DECIMAL(12, 2) NOT NULL,
    sequence_number INT            NOT NULL,
    CONSTRAINT fk_bid_auction  FOREIGN KEY (auction_id)  REFERENCES auctions(auction_id),
    CONSTRAINT fk_bid_merchant FOREIGN KEY (merchant_id) REFERENCES merchants(merchant_id)
);
