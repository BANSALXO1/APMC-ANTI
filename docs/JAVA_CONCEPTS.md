# Java Concepts Mapping — APMC Mandi System

This document maps every key Java concept demonstrated in the project to its exact file, class, method, and design rationale.

## 1. Object-Oriented Programming (OOP)

### 1.1 Abstraction
| Concept | File | Class | Method/Field | Rationale |
|---------|------|-------|-------------|-----------|
| Abstract class | `src/models/Person.java` | `Person` | `abstract class Person` | Defines common structure for Farmer and Merchant without instantiation |
| Abstract methods | `src/models/Person.java` | `Person` | `getRole()`, `getSummary()` | Forces subclasses to provide their own role-specific implementations |

### 1.2 Inheritance
| Concept | File | Class | Detail | Rationale |
|---------|------|-------|--------|-----------|
| Single inheritance | `src/models/Farmer.java` | `Farmer extends Person` | Inherits id, name, phone; adds village | Code reuse and IS-A relationship |
| Single inheritance | `src/models/Merchant.java` | `Merchant extends Person` | Inherits id, name, phone; adds businessName | Code reuse and IS-A relationship |
| Constructor chaining | `src/models/Farmer.java` | `Farmer` | `super(id, name, phone)` | Initializes parent class fields |

### 1.3 Polymorphism
| Concept | File | Class | Method | Rationale |
|---------|------|-------|--------|-----------|
| Runtime polymorphism | `src/models/Farmer.java` | `Farmer` | `getRole()` returns "Farmer" | Different behavior via same method signature |
| Runtime polymorphism | `src/models/Merchant.java` | `Merchant` | `getRole()` returns "Merchant" | Different behavior via same method signature |
| Method overriding | `src/models/Farmer.java` | `Farmer` | `getSummary()` includes village | Specialized string representation |
| Method overriding | `src/models/Merchant.java` | `Merchant` | `getSummary()` includes businessName | Specialized string representation |
| Polymorphic reference | `tests/SystemTest.java` | `SystemTest` | `Person p1 = farmer` | Demonstrates LSP and dynamic dispatch |

### 1.4 Encapsulation
| Concept | File | Class | Detail | Rationale |
|---------|------|-------|--------|-----------|
| Private fields | `src/models/Person.java` | `Person` | `private String id, name, phone` | Data hiding, controlled access |
| Getters/setters | `src/models/Person.java` | `Person` | `getId()`, `setName()`, etc. | Controlled mutation of internal state |
| Private fields | `src/models/CropLot.java` | `CropLot` | All fields private | Prevents direct manipulation |

## 2. Enumerations (Enums)

| Concept | File | Class | Values | Rationale |
|---------|------|-------|--------|-----------|
| Enum type | `src/enums/CropLotStatus.java` | `CropLotStatus` | AVAILABLE, UNDER_AUCTION, SOLD, UNSOLD | Type-safe status lifecycle |
| Enum type | `src/enums/AuctionStatus.java` | `AuctionStatus` | NOT_STARTED, ACTIVE, COMPLETED, CANCELLED | Type-safe auction state machine |
| Switch on enum | `src/Main.java` | `Main` | `viewMandiSummary()` | Pattern matching with enums |

## 3. Exception Handling

| Concept | File | Class | Detail | Rationale |
|---------|------|-------|--------|-----------|
| Custom checked exception | `src/exceptions/EntityNotFoundException.java` | `EntityNotFoundException` | `extends Exception` | Signals missing entity lookups |
| Custom checked exception | `src/exceptions/InvalidBidException.java` | `InvalidBidException` | `extends Exception` | Signals bid rule violations |
| Custom checked exception | `src/exceptions/InvalidAuctionStateException.java` | `InvalidAuctionStateException` | `extends Exception` | Signals invalid state transitions |
| Custom checked exception | `src/exceptions/ValidationException.java` | `ValidationException` | `extends Exception` | Signals input validation failures |
| Try-catch handling | `src/Main.java` | `Main` | All service calls wrapped in try-catch | Graceful error display to user |
| Multi-catch | `src/Main.java` | `Main` | `catch (EntityNotFoundException \| ValidationException e)` | Concise exception handling |

## 4. Collections Framework

| Concept | File | Class | Usage | Rationale |
|---------|------|-------|-------|-----------|
| LinkedHashMap | `src/storage/DataStore.java` | `DataStore` | `LinkedHashMap<String, Farmer>` etc. | Insertion order + O(1) lookup, single source of truth |
| ArrayList | `src/models/Auction.java` | `Auction` | `List<Bid> bidHistory` | Chronological bid history for display and serialization |
| PriorityQueue | `src/models/Auction.java` | `Auction` | `PriorityQueue<Bid> bidQueue` | Efficient O(log n) highest-bid access |
| Comparator | `src/models/Auction.java` | `Auction` | `BID_COMPARATOR` | Custom ordering: highest amount DESC, earliest sequence ASC |
| List interface | `src/services/FarmerService.java` | `FarmerService` | `List<Farmer> getAllFarmers()` | Programming to interface, not implementation |

## 5. Java I/O & NIO

| Concept | File | Class | Method | Rationale |
|---------|------|-------|--------|-----------|
| BufferedReader | `src/utils/FileHandler.java` | `FileHandler` | `readLines()` | Efficient line-by-line file reading |
| BufferedWriter | `src/utils/FileHandler.java` | `FileHandler` | `writeLines()` | Efficient buffered file writing |
| Files.move (atomic) | `src/utils/FileHandler.java` | `FileHandler` | `writeLines()` | Atomic file replacement for crash safety |
| Path/Paths | `src/utils/FileHandler.java` | `FileHandler` | Throughout | Modern NIO path handling |
| StandardCharsets.UTF_8 | `src/utils/FileHandler.java` | `FileHandler` | Read/write methods | Explicit encoding for cross-platform compatibility |

## 6. BigDecimal (Exact Currency Math)

| Concept | File | Class | Usage | Rationale |
|---------|------|-------|-------|-----------|
| BigDecimal creation | `src/models/CropLot.java` | `CropLot` | `BigDecimal minimumBid` | Exact decimal representation |
| Scale & rounding | `src/services/AuctionService.java` | `AuctionService` | `.setScale(2, RoundingMode.HALF_UP)` | Consistent 2-decimal precision |
| Arithmetic | `src/services/AuctionService.java` | `AuctionService` | `quantity.multiply(winnerAmount)` | Total crop value calculation |
| Comparison | `src/services/AuctionService.java` | `AuctionService` | `scaledAmount.compareTo(lot.getMinimumBid())` | Correct monetary comparison |

## 7. String Processing

| Concept | File | Class | Method | Rationale |
|---------|------|-------|--------|-----------|
| String.format | `src/models/Person.java` | `Person` | `toString()` | Formatted output strings |
| String.split with regex | `src/models/Farmer.java` | `Farmer` | `fromFileString()` | Pipe-delimited parsing |
| String.matches regex | `src/utils/InputValidator.java` | `InputValidator` | `validatePhone()` | 10-digit phone validation |
| String.contains | `src/utils/InputValidator.java` | `InputValidator` | `validateNotBlank()` | Pipe injection detection |

## 8. Static Methods & Fields

| Concept | File | Class | Detail | Rationale |
|---------|------|-------|--------|-----------|
| Static factory | `src/models/Farmer.java` | `Farmer` | `fromFileString()` | Deserialization without constructing first |
| Static counters | `src/utils/IdGenerator.java` | `IdGenerator` | `farmerCounter`, etc. | Application-wide sequential IDs |
| Static utility | `src/utils/InputValidator.java` | `InputValidator` | All methods static | Stateless validation, no instance needed |
| Static constant | `src/models/Auction.java` | `Auction` | `BID_COMPARATOR` | Shared comparator instance |

## 9. Design Patterns

| Pattern | File | Implementation | Rationale |
|---------|------|---------------|-----------|
| Repository/DAO | `src/storage/DataStore.java` | Isolates storage from services | Phase 2 JDBC swap without service changes |
| Service Layer | `src/services/*.java` | Business logic separated from UI | Clean architecture, testability |
| MVC (simplified) | `src/Main.java` + services + models | UI → Service → Data | Separation of concerns |
| Factory Method | `src/utils/IdGenerator.java` | `nextFarmerId()` etc. | Centralized ID creation |

## 10. Multithreading & Concurrency

| Concept | File | Class / Symbol | Rationale |
|---------|------|----------------|-----------|
| `Runnable` & Daemon `Thread` | `src/utils/AutoSaveThread.java` | `AutoSaveThread` | Background auto-save every 15s without blocking UI |
| `volatile` keyword | `src/storage/DataStore.java`, `AutoSaveThread.java` | `dirty`, `running` | Cross-thread visibility for dirty flag and stop signal |
| `synchronized` blocks/methods | `src/services/AuctionService.java`, `src/models/Auction.java`, `DataStore.java` | `synchronized (auction)` | Atomic highest-bid check + insert across racing threads |
| `AtomicInteger` | `src/utils/IdGenerator.java` | `farmerCounter`, `bidCounter`, etc. | Lock-free thread-safe sequential ID generation |
| `ExecutorService` & `CountDownLatch` | `src/services/ConcurrentBidSimulator.java` | `runIsolatedDemo()` | Fixed thread pool + synchronized race start for concurrent bidding |

## 11. JDBC (`java.sql.*`)

| Concept | File | Class / Symbol | Rationale |
|---------|------|----------------|-----------|
| `DriverManager` & `Connection` | `src/storage/DatabaseManager.java` | `getConnection()`, `testConnection()` | Standard JDK JDBC connectivity with graceful offline fallback |
| `Statement` DDL & Queries | `src/storage/DatabaseManager.java` | `initializeSchema()`, `getTableCounts()` | Creates normalized MySQL tables and inspects row counts |
| `PreparedStatement` & Batching | `src/storage/DatabaseManager.java` | `upsertFarmers()`, `loadFromDatabase()` | SQL-injection-safe parameterized batch upserts and `ResultSet` mapping |
| JDBC Transactions | `src/storage/DatabaseManager.java` | `syncToDatabase()` | `setAutoCommit(false)` + `commit()` / `rollback()` atomic DB sync |
