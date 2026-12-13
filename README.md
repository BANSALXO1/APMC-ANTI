# APMC Mandi — Crop Auction & Farmer Trading Management System

> **Phase 1** | Programming in Java (25CSE0202) | Core Java 17+

## Overview
A console-based Agricultural Produce Market Committee (APMC) system that manages farmer registration, merchant registration, crop lot management, and a deterministic auction engine with file persistence.

## Quick Start

### Prerequisites
- Java 17+ (JDK)
- Git (for version control)

### Compile
```bash
javac -d out src/enums/*.java src/exceptions/*.java src/models/*.java src/utils/*.java src/storage/*.java src/services/*.java src/Main.java
```

### Run
```bash
java -cp out Main
```

### Run With Live MySQL JDBC (Optional)
1. Run [sql/schema.sql](sql/schema.sql) in MySQL (or let `DatabaseManager` auto-create tables).
2. Copy `db.properties.example` to `db.properties` and set your MySQL username/password (or set `APMC_DB_URL`, `APMC_DB_USER`, `APMC_DB_PASS`).
3. Run with the MySQL Connector/J JAR on the classpath:
```bash
java -cp "out;lib/*" Main
```

### Run Tests
```bash
javac -d out src/enums/*.java src/exceptions/*.java src/models/*.java src/utils/*.java src/storage/*.java src/services/*.java tests/SystemTest.java
java -cp out SystemTest
```

## Architecture

```
APMC-ANTI/
├── src/
│   ├── Main.java              # Console UI controller (zero business logic)
│   ├── enums/
│   │   ├── CropLotStatus.java # AVAILABLE, UNDER_AUCTION, SOLD, UNSOLD
│   │   └── AuctionStatus.java # NOT_STARTED, ACTIVE, COMPLETED, CANCELLED
│   ├── exceptions/
│   │   ├── EntityNotFoundException.java
│   │   ├── InvalidBidException.java
│   │   ├── InvalidAuctionStateException.java
│   │   └── ValidationException.java
│   ├── models/
│   │   ├── Person.java        # Abstract base class (OOP polymorphism)
│   │   ├── Farmer.java        # Extends Person, adds village
│   │   ├── Merchant.java      # Extends Person, adds businessName
│   │   ├── CropLot.java       # Crop lot with BigDecimal minimumBid
│   │   ├── Bid.java           # Bid with BigDecimal amount
│   │   └── Auction.java       # PriorityQueue<Bid> + bid history
│   ├── services/
│   │   ├── FarmerService.java
│   │   ├── MerchantService.java
│   │   ├── CropLotService.java
│   │   ├── AuctionService.java
│   │   └── ConcurrentBidSimulator.java # ExecutorService + CountDownLatch demo
│   ├── storage/
│   │   ├── DataStore.java         # Synchronized LinkedHashMap storage
│   │   └── DatabaseManager.java   # MySQL JDBC bridge (PreparedStatement + tx)
│   └── utils/
│       ├── AutoSaveThread.java    # Background daemon auto-save thread
│       ├── IdGenerator.java       # AtomicInteger ID generation with resync
│       ├── InputValidator.java    # Input validation & pipe injection guard
│       └── FileHandler.java       # Atomic file I/O with Windows fallback
├── sql/
│   └── schema.sql                 # MySQL DDL schema for JDBC sync
├── tests/
│   └── SystemTest.java            # 107 automated tests, zero dependencies
├── data/                      # Pipe-delimited UTF-8 persistence files
├── docs/                      # Project documentation
└── out/                       # Compiled .class files (git-ignored)
```

## Key Design Decisions

| Feature | Implementation | Rationale |
|---------|---------------|-----------|
| **OOP Polymorphism** | `Person` (abstract) → `Farmer`, `Merchant` | `getRole()`, `getSummary()` demonstrate runtime polymorphism |
| **Collections** | `LinkedHashMap<String, T>` | Insertion order + O(1) lookup, single source of truth |
| **Currency** | `BigDecimal` (scale 2, HALF_UP) | Exact decimal arithmetic, no floating-point errors |
| **Auction Engine** | `PriorityQueue<Bid>` with custom `Comparator` | Highest bid DESC, earliest sequence ASC (tie-breaker) |
| **Persistence** | Pipe-delimited UTF-8 files + optional MySQL JDBC | Atomic `.tmp` writes; `DatabaseManager` uses `PreparedStatement` + transactions |
| **Multithreading** | `AutoSaveThread` + `ConcurrentBidSimulator` | Daemon auto-save, `AtomicInteger` IDs, `synchronized` auction guards, `ExecutorService` |
| **ID Management** | `IdGenerator` with resync on startup | Prevents duplicate IDs after application restart |
| **Validation** | Centralized `InputValidator` | Rejects blanks, pipe injection, invalid phones/grades |

## Sample CLI Walkthrough

```
╔══════════════════════════════════════════════════════════════╗
║      APMC MANDI - Crop Auction & Trading System (v1.0)      ║
║      Agricultural Produce Market Committee                   ║
╚══════════════════════════════════════════════════════════════╝

┌──────────────── MAIN MENU ────────────────┐
│  1. Farmer Management                     │
│  2. Merchant Management                   │
│  3. Crop Lot Management                   │
│  4. Auction Management                    │
│  5. View Auction Results                  │
│  6. View Mandi Summary                    │
│  7. Save & Exit                           │
└───────────────────────────────────────────┘
```

## Modules
1. **Farmer Management** — Register (F101+), view, search, update, duplicate phone prevention
2. **Merchant Management** — Register (M101+), view, search, update, duplicate phone prevention
3. **Crop Lot Management** — Register lots (LOT1001+) linked to farmers, quality grades A/B/C
4. **Auction & Bidding** — Create/start/bid/close auctions with full bid validation
5. **Auction Results** — Detailed results with bid history
6. **Mandi Summary** — Entity counts, status breakdowns, total traded value

## Documentation
- [Project Scope](docs/PROJECT_SCOPE.md)
- [Class Diagram](docs/CLASS_DIAGRAM.md)
- [Flow Diagram](docs/FLOW_DIAGRAM.md)
- [Java Concepts](docs/JAVA_CONCEPTS.md)
- [Test Cases](docs/TEST_CASES.md)
- [Progress Log](docs/PROGRESS.md)

## License
Academic project — Chitkara University, 25CSE0202 Programming in Java
