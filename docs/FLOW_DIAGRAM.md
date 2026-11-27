# Flow Diagram — APMC Mandi System

## Auction Lifecycle Flow

```mermaid
flowchart TD
    A["Farmer registers Crop Lot"] --> B["CropLot: AVAILABLE"]
    B --> C["Create Auction for Lot"]
    C --> D["Auction: NOT_STARTED"]
    D --> E["CropLot: UNDER_AUCTION"]
    E --> F["Start Auction"]
    F --> G["Auction: ACTIVE"]
    G --> H{"Merchants place bids?"}
    H -->|Yes| I["Validate Bid"]
    I --> J{"Bid valid?"}
    J -->|"≥ minBid AND > highest"| K["Add to PriorityQueue + History"]
    J -->|"< minBid OR ≤ highest"| L["Reject: InvalidBidException"]
    K --> H
    L --> H
    H -->|"Close Auction"| M{"Any bids?"}
    M -->|Yes| N["Winner = PQ.peek()"]
    N --> O["CropLot: SOLD"]
    O --> P["Compute TotalCropValue"]
    P --> Q["Auction: COMPLETED"]
    M -->|No| R["CropLot: UNSOLD"]
    R --> Q
```

## Bid Validation Flow

```mermaid
flowchart TD
    A["Place Bid Request"] --> B{"Auction ACTIVE?"}
    B -->|No| C["InvalidAuctionStateException"]
    B -->|Yes| D{"Merchant registered?"}
    D -->|No| E["EntityNotFoundException"]
    D -->|Yes| F{"Amount ≥ minimumBid?"}
    F -->|No| G["InvalidBidException: below minimum"]
    F -->|Yes| H{"Amount > currentHighest?"}
    H -->|No| I["InvalidBidException: not higher"]
    H -->|Yes| J["Create Bid, add to Auction"]
    J --> K["Save to DataStore"]
```

## Application Startup Flow

```mermaid
flowchart TD
    A["Application Start"] --> B["Initialize DataStore"]
    B --> C["Load data files"]
    C --> D["Parse farmers.txt"]
    D --> E["Parse merchants.txt"]
    E --> F["Parse cropLots.txt"]
    F --> G["Parse auctions.txt"]
    G --> H["Parse bids.txt"]
    H --> I["Re-link bids to Auctions"]
    I --> J["Resync IdGenerator counters"]
    J --> K["Display Main Menu"]
    K --> L["User Interaction Loop"]
    L --> M{"User selects Exit?"}
    M -->|No| L
    M -->|Yes| N["Save all data"]
    N --> O["Application End"]
```

## Data Persistence Flow

```mermaid
flowchart LR
    A["In-Memory Data"] --> B["Serialize to pipe-delimited"]
    B --> C["Write to .tmp file"]
    C --> D{"Atomic move?"}
    D -->|Success| E["Replace target file"]
    D -->|Fail| F["Fallback: copy + delete"]
    F --> E
```
