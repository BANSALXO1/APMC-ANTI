# Test Cases — APMC Mandi System

## Test Suite: `tests/SystemTest.java`
- **Framework:** Zero-dependency (no JUnit/TestNG)
- **Isolation:** Uses temporary data directory per run
- **Total Tests:** 109
- **Exit Code:** 0 on all pass, 1 on any failure

## Test Groups

### 1. Polymorphism Tests (6 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Farmer.getRole() | Polymorphic dispatch via Person reference | "Farmer" |
| 2 | Merchant.getRole() | Polymorphic dispatch via Person reference | "Merchant" |
| 3 | Farmer.getSummary() contains village | Role-specific summary | Contains "Nashik" |
| 4 | Merchant.getSummary() contains business | Role-specific summary | Contains "Suresh Traders" |
| 5 | Person.toString() [Farmer] | toString via Person reference | Contains "[Farmer]" |
| 6 | Person.toString() [Merchant] | toString via Person reference | Contains "[Merchant]" |

### 2. IdGenerator Tests (5 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Sequential IDs | Consecutive calls return sequential IDs | IDs start with "F" |
| 2 | Differ by 1 | Numeric portions differ by exactly 1 | num2 - num1 = 1 |
| 3 | extractNumericId valid | Extract from "LOT1005" | 1005 |
| 4 | extractNumericId null | Null input handling | -1 |
| 5 | extractNumericId invalid | Wrong prefix | -1 |

### 3. InputValidator Tests (10 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Reject blank | Empty string | ValidationException |
| 2 | Reject null | Null input | ValidationException |
| 3 | Reject pipe | Input with "\|" | ValidationException |
| 4 | Reject newline | Input with "\n" | ValidationException |
| 5 | Valid phone | "9876543210" | No exception |
| 6 | Short phone | "12345" | ValidationException |
| 7 | Valid grade A | "A" | No exception |
| 8 | Invalid grade D | "D" | ValidationException |
| 9 | Zero quantity | 0 | ValidationException |
| 10 | Negative quantity | -5 | ValidationException |

### 4. FarmerService Tests (7 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Register valid ID | ID starts with "F" | true |
| 2 | Register name | Correct name stored | "Rajesh Kumar" |
| 3 | Register success | No exception | Pass |
| 4 | Duplicate phone | Same phone twice | ValidationException |
| 5 | Search by ID | Find registered farmer | Correct name |
| 6 | Non-existent ID | F9999 | EntityNotFoundException |
| 7 | Update name | Change farmer name | "Rajesh Updated" |

### 5. MerchantService Tests (3 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Register valid ID | ID starts with "M" | true |
| 2 | Register success | No exception | Pass |
| 3 | Duplicate phone | Same phone twice | ValidationException |

### 6. CropLotService Tests (6 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Lot ID format | Starts with "LOT" | true |
| 2 | Initial status | AVAILABLE | CropLotStatus.AVAILABLE |
| 3 | Crop name | Stored correctly | "Wheat" |
| 4 | Register success | No exception | Pass |
| 5 | Filter by farmer | 1 lot for farmer | size = 1 |
| 6 | Non-existent farmer | F9999 | EntityNotFoundException |

### 7. AuctionService Tests (10 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Auction ID format | Starts with "AUC" | true |
| 2 | Initial status | NOT_STARTED | AuctionStatus.NOT_STARTED |
| 3 | Lot status change | UNDER_AUCTION | CropLotStatus.UNDER_AUCTION |
| 4 | Create success | No exception | Pass |
| 5 | Start status | ACTIVE | AuctionStatus.ACTIVE |
| 6 | Start success | No exception | Pass |
| 7 | Bid ID format | Starts with "BID" | true |
| 8 | Bid amount | Stored correctly | 1600.00 |
| 9 | Bid success | No exception | Pass |
| 10 | Highest bid | PQ.peek() matches | Correct bid ID |

### 8. Bid Guard Tests (4 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Below minimumBid | 2000 < 3000 min | InvalidBidException |
| 2 | Equal to highest | 3500 = 3500 | InvalidBidException |
| 3 | Below highest | 3200 < 3500 | InvalidBidException |
| 4 | Unregistered merchant | M9999 | EntityNotFoundException |

### 9. Auction Close Tests (7 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Status COMPLETED | After close | AuctionStatus.COMPLETED |
| 2 | Lot SOLD | After close with bids | CropLotStatus.SOLD |
| 3 | Winning amount | Highest bid | 3000.00 |
| 4 | Winning merchant | Correct merchant | m2.getId() |
| 5 | Total crop value | 25 × 3000 | 75000.00 |
| 6 | Close success | No exception | Pass |
| 7 | Post-close bid | Bid after COMPLETED | InvalidAuctionStateException |

### 10. Unsold Auction (5 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Status COMPLETED | Zero bids close | AuctionStatus.COMPLETED |
| 2 | Lot UNSOLD | No bids | CropLotStatus.UNSOLD |
| 3 | No winning bid | null | null |
| 4 | No total value | null | null |
| 5 | Unsold handled | No exception | Pass |

### 11. Persistence & Reload (11 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1-5 | Entity counts | Reload matches save | 1 each |
| 6 | Farmer name | Data integrity | "Persist Farmer" |
| 7 | Farmer village | Data integrity | "PersistVillage" |
| 8 | Auction bid count | Bids re-linked | 1 |
| 9 | PriorityQueue restored | PQ has bid | not null |
| 10 | Bid amount | BigDecimal survived | 4500.00 |
| 11 | Full reload success | No exception | Pass |

### 12. ID Resync (3 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | No collision | New ID ≠ last loaded | true |
| 2 | ID > last | New numeric > loaded | true |
| 3 | Resync success | No exception | Pass |

### 13. Malformed File Resilience (3 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Valid farmers loaded | Skip bad lines | ≥ 2 |
| 2 | Empty merchants | No crash | 0 |
| 3 | No crash | Graceful handling | Pass |

### 14. BigDecimal Precision (2 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Total value precision | 7.33 × 1500.75 | Correct to 2dp |
| 2 | Precision confirmed | No exception | Pass |

### 15. PriorityQueue Tie-Breaker (3 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Highest wins | 6000 > 5000 | BID_T3 |
| 2 | Tie → earliest | Same amount, seq 1 vs 2 | BID_T1 |
| 3 | Tie-breaker confirmed | No exception | Pass |

### 16. Audit & Final Review Regression Tests (12 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Farmer keep own phone | Update farmer keeping own phone | Succeeds |
| 2 | Farmer duplicate phone | Update farmer to another's phone | ValidationException |
| 3 | Merchant keep own phone | Update merchant keeping own phone | Succeeds |
| 4 | Merchant duplicate phone | Update merchant to another's phone | ValidationException |
| 5 | loadAll() idempotent bidHistory | Repeated loadAll() | size = 1 |
| 6 | loadAll() idempotent bidQueue | Repeated loadAll() | size = 1 |
| 7 | Reloaded CropLot scale | minimumBid BigDecimal scale | 2 |
| 8 | Reloaded Bid scale | amount BigDecimal scale | 2 |
| 9 | Reject NaN quantity | Double.NaN | ValidationException |
| 10 | Reject Infinity quantity | Double.POSITIVE_INFINITY | ValidationException |
| 11 | Valid BigDecimal price | "2500.75" | Pass |
| 12 | Negative BigDecimal price | "-100.50" | ValidationException |

### 17. Multithreading & JDBC Bridge Tests (12 tests)
| # | Test Name | Description | Expected |
|---|-----------|-------------|----------|
| 1 | Concurrent IdGenerator | 8 threads × 5 bid IDs | 40 unique IDs |
| 2 | Concurrent simulation status | `ConcurrentBidSimulator.runIsolatedDemo()` | `COMPLETED` |
| 3 | Concurrent simulation winner | Highest bid wins under race | `2850.00` |
| 4 | Concurrent simulation sync | `bidHistory` vs `bidQueue` | Equal sizes |
| 5 | Concurrent simulation accepts | Thread race execution | `>= 1` accepted |
| 6 | AutoSaveThread alive | Daemon starts cleanly | `isRunning() == true` |
| 7 | AutoSaveThread saves | Dirty store persisted | `saveCount >= 1` |
| 8 | AutoSaveThread file output | Disk file written | `farmers.txt` exists |
| 9 | DatabaseManager status | `testConnection()` unreachable test | Non-blank status |
| 10 | DatabaseManager offline | `syncToDatabase()` when unreachable | Clean `SQLException` |
| 11 | Concurrent stress completion | 4 bidder threads + rapid `AutoSaveThread` | Completes within 5s |
| 12 | No deadlock / CME | Concurrent `saveAll()`, `placeBid()`, `getAllAuctions()` | Zero exceptions |
