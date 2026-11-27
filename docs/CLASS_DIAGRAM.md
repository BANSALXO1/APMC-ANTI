# Class Diagram — APMC Mandi System

## Mermaid Class Diagram

```mermaid
classDiagram
    class Person {
        <<abstract>>
        -String id
        -String name
        -String phone
        +getId() String
        +getName() String
        +getPhone() String
        +setName(String)
        +setPhone(String)
        +getRole() String*
        +getSummary() String*
        +toString() String
    }

    class Farmer {
        -String village
        +Farmer(id, name, phone, village)
        +getVillage() String
        +setVillage(String)
        +getRole() String
        +getSummary() String
        +toFileString() String
        +fromFileString(String) Farmer$
    }

    class Merchant {
        -String businessName
        +Merchant(id, name, phone, businessName)
        +getBusinessName() String
        +setBusinessName(String)
        +getRole() String
        +getSummary() String
        +toFileString() String
        +fromFileString(String) Merchant$
    }

    class CropLot {
        -String lotId
        -String farmerId
        -String cropName
        -double quantity
        -String qualityGrade
        -BigDecimal minimumBid
        -CropLotStatus status
        +getLotId() String
        +setStatus(CropLotStatus)
        +toFileString() String
        +fromFileString(String) CropLot$
    }

    class Bid {
        -String bidId
        -String auctionId
        -String merchantId
        -BigDecimal amount
        -int sequenceNumber
        +getters()
        +toFileString() String
        +fromFileString(String) Bid$
    }

    class Auction {
        -String auctionId
        -String lotId
        -AuctionStatus status
        -String winningBidId
        -String winningMerchantId
        -BigDecimal winningBidAmount
        -BigDecimal totalCropValue
        -List~Bid~ bidHistory
        -PriorityQueue~Bid~ bidQueue
        -int nextSequence
        +BID_COMPARATOR Comparator~Bid~$
        +addBid(Bid)
        +addBidFromFile(Bid)
        +peekHighestBid() Bid
        +getBidCount() int
        +toFileString() String
        +fromFileString(String) Auction$
    }

    class CropLotStatus {
        <<enumeration>>
        AVAILABLE
        UNDER_AUCTION
        SOLD
        UNSOLD
    }

    class AuctionStatus {
        <<enumeration>>
        NOT_STARTED
        ACTIVE
        COMPLETED
        CANCELLED
    }

    Person <|-- Farmer : extends
    Person <|-- Merchant : extends
    CropLot --> CropLotStatus : uses
    Auction --> AuctionStatus : uses
    Auction "1" o-- "*" Bid : contains
    CropLot "1" -- "0..1" Auction : auctioned in
    Farmer "1" -- "*" CropLot : owns

    class DataStore {
        -LinkedHashMap~String,Farmer~ farmers
        -LinkedHashMap~String,Merchant~ merchants
        -LinkedHashMap~String,CropLot~ cropLots
        -LinkedHashMap~String,Auction~ auctions
        -LinkedHashMap~String,Bid~ bids
        +addFarmer(Farmer)
        +addMerchant(Merchant)
        +addCropLot(CropLot)
        +addAuction(Auction)
        +addBid(Bid)
        +saveAll()
        +loadAll()
    }

    class FarmerService {
        -DataStore dataStore
        +registerFarmer()
        +getFarmerById()
        +getAllFarmers()
        +updateFarmer()
    }

    class MerchantService {
        -DataStore dataStore
        +registerMerchant()
        +getMerchantById()
        +getAllMerchants()
        +updateMerchant()
    }

    class CropLotService {
        -DataStore dataStore
        +registerCropLot()
        +getCropLotById()
        +getAllCropLots()
        +getCropLotsByFarmer()
        +getCropLotsByStatus()
    }

    class AuctionService {
        -DataStore dataStore
        +createAuction()
        +startAuction()
        +placeBid()
        +closeAuction()
        +getAuctionById()
        +getTotalTradedValue()
    }

    FarmerService --> DataStore : uses
    MerchantService --> DataStore : uses
    CropLotService --> DataStore : uses
    AuctionService --> DataStore : uses
```

## Layer Architecture

```mermaid
flowchart TD
    A["Main.java (Console UI)"] --> B["Service Layer"]
    B --> C["DataStore (Storage)"]
    C --> D["FileHandler (I/O)"]
    B --> E["InputValidator"]
    B --> F["IdGenerator"]

    subgraph Services
        B1["FarmerService"]
        B2["MerchantService"]
        B3["CropLotService"]
        B4["AuctionService"]
    end

    B --> B1
    B --> B2
    B --> B3
    B --> B4
```
