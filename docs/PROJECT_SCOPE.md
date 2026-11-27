# Project Scope — APMC Mandi System (Phase 1)

## Course Information
- **Course:** Programming in Java (25CSE0202)
- **Evaluation:** 25-Mark Project
- **Phase:** 1 (Core Java Console Application)

## Project Objective
Build a console-based APMC (Agricultural Produce Market Committee) Mandi system that manages:
- Farmer and merchant registration with validation
- Crop lot management with quality grading
- A deterministic auction engine with bid validation
- File-based persistence with crash recovery

## In Scope (Phase 1)
1. **Farmer Management** — CRUD operations with duplicate phone prevention
2. **Merchant Management** — CRUD operations with duplicate phone prevention
3. **Crop Lot Management** — Registration linked to farmers, status lifecycle
4. **Auction Engine** — Create, start, bid, close with PriorityQueue-based winner selection
5. **Bid Validation** — Minimum bid check, highest bid check, registered merchant check
6. **File Persistence** — Pipe-delimited UTF-8 files with atomic writes
7. **ID Management** — Sequential generation with startup resync
8. **Mandi Summary** — Entity counts, status breakdowns, total traded value

## Out of Scope (Phase 2)
- JDBC / MySQL database integration
- Payment processing, cess calculation, receipt generation
- Analytics and reporting dashboards
- Multi-threading and concurrent auction support
- GUI / Web interface
- External library dependencies

## Technical Constraints
- **Language:** Core Java 17+ only
- **Dependencies:** Zero external libraries (no Maven/Gradle/Spring)
- **Data Storage:** Flat file persistence (pipe-delimited)
- **UI:** Console-based with ASCII formatting
- **Currency:** BigDecimal for all monetary values

## Entity Model
| Entity | ID Format | Key Fields |
|--------|-----------|------------|
| Farmer | F101+ | name, phone, village |
| Merchant | M101+ | name, phone, businessName |
| CropLot | LOT1001+ | farmerId, cropName, quantity, qualityGrade, minimumBid, status |
| Auction | AUC5001+ | lotId, status, winningBidId, totalCropValue |
| Bid | BID10001+ | auctionId, merchantId, amount, sequenceNumber |

## Status Lifecycles

### CropLotStatus
`AVAILABLE` → `UNDER_AUCTION` → `SOLD` or `UNSOLD`

### AuctionStatus
`NOT_STARTED` → `ACTIVE` → `COMPLETED` (or `CANCELLED`)
