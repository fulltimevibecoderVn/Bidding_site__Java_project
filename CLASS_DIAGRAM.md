# BidVault — Class Diagram

> Rendered with [Mermaid](https://mermaid.js.org/). Paste vào [mermaid.live](https://mermaid.live) hoặc xem trực tiếp trong VS Code (extension Markdown Preview Mermaid Support).

---

## 1. Tổng quan kiến trúc phân tầng

```
┌─────────────────────────────────────────────────────────────┐
│  CLIENT (JavaFX)                                            │
│  Controllers ←→ ServerClient ←→ Socket                      │
└──────────────────────────┬──────────────────────────────────┘
                           │  TCP Socket (Port 9999 / 10000)
┌──────────────────────────▼──────────────────────────────────┐
│  SERVER                                                     │
│  AuctionServer → ClientHandler → Services → Repositories   │
│                                    ↕                        │
│                               MySQL DB                      │
└─────────────────────────────────────────────────────────────┘
```

---

## 2. Domain — Phân cấp kế thừa (OOP Inheritance)

```mermaid
classDiagram
    direction TB

    class Entity {
        <<abstract>>
        #String id
        #LocalDateTime createdAt
        #LocalDateTime updatedAt
        +Entity(id: String)
        +Entity()
        +printInfo() void*
        +getId() String
        +getCreatedAt() LocalDateTime
        +getUpdatedAt() LocalDateTime
        #markUpdated() void
    }

    class User {
        <<abstract>>
        #String username
        #String password
        #String email
        #String fullName
        #UserRole role
        #boolean loggedIn
        #boolean banned
        +User(id, username, password, role)
        +login(username, password) boolean
        +logout() void
        +printInfo() void*
        +getUsername() String
        +getEmail() String
        +getRole() UserRole
        +isBanned() boolean
        +setBanned(banned) void
    }

    class Bidder {
        -List~BidTransaction~ bidHistory
        -double balance
        -List~AutoBid~ autoBids
        +Bidder(id, username, password)
        +Bidder(username, password)
        +placeBid(auction, amount) boolean
        +setAutoBid(auctionId, maxBid, increment) void
        +removeAutoBid(auctionId) void
        +addBalance(amount) void
        +deductBalance(amount) boolean
        +printInfo() void
        +getBidHistory() List~BidTransaction~
        +getBalance() double
        +getAutoBids() List~AutoBid~
    }

    class Seller {
        -List~Object~ itemsForSale
        -double revenue
        +Seller(id, username, password)
        +Seller(username, password)
        +createItem(name, desc, price) Object
        +removeItem(itemId) void
        +addRevenue(amount) void
        +printInfo() void
        +getRevenue() double
    }

    class Admin {
        -List~String~ permissions
        +Admin(id, username, password)
        +Admin(username, password)
        +manageUser(user, action) void
        +manageAuction(auction, action) void
        +viewSystemStats() void
        +addPermission(permission) void
        +hasPermission(permission) boolean
        +printInfo() void
    }

    class Item {
        <<abstract>>
        #String name
        #String description
        #double startPrice
        #String sellerId
        #ItemCategory category
        #String imageUrl
        +Item(id, name, startPrice)
        +printInfo() void*
        +getSpecificDetails() String*
        +getName() String
        +getStartPrice() double
        +getSellerId() String
        +getCategory() ItemCategory
        +setDescription(desc) void
        +setImageUrl(url) void
        +setSellerId(sellerId) void
    }

    class Electronics {
        +Electronics(id, name, startPrice)
        +Electronics(name, startPrice)
        +printInfo() void
        +getSpecificDetails() String
    }

    class Art {
        +Art(id, name, startPrice)
        +Art(name, startPrice)
        +printInfo() void
        +getSpecificDetails() String
    }

    class Vehicle {
        +Vehicle(id, name, startPrice)
        +Vehicle(name, startPrice)
        +printInfo() void
        +getSpecificDetails() String
    }

    class Auction {
        -String itemId
        -volatile double currentPrice
        -volatile String currentWinnerId
        -LocalDateTime startTime
        -volatile LocalDateTime endTime
        -volatile AuctionStatus status
        -List~BidTransaction~ bidHistory
        -List~AuctionObserver~ observers
        -ReentrantLock bidLock
        -int antiSnipingExtensionSeconds
        -static int ANTI_SNIPE_WINDOW_SECONDS
        +Auction(id, itemId, startPrice, endTime)
        +Auction(itemId, startPrice, endTime)
        +placeBid(bidderId, amount) boolean
        +start() void
        +finish() void
        +cancel() void
        +extendTime(seconds) void
        +isActive() boolean
        +addObserver(observer) void
        +removeObserver(observer) void
        +notifyObservers(event) void
        +printInfo() void
    }

    class BidTransaction {
        -String auctionId
        -String bidderId
        -double amount
        -LocalDateTime timestamp
        -BidType bidType
        -volatile boolean isWinning
        +BidTransaction(auctionId, bidderId, amount)
        +BidTransaction(auctionId, bidderId, amount, bidType)
        +getAmount() double
        +getTimestamp() LocalDateTime
        +getBidType() BidType
        +isWinning() boolean
        +setWinning(isWinning) void
        +printInfo() void
    }

    class AutoBid {
        -String bidderId
        -String auctionId
        -double maxBid
        -double increment
        -LocalDateTime createdAt
        -volatile boolean isActive
        +AutoBid(bidderId, auctionId, maxBid, increment)
        +shouldBid(currentPrice) boolean
        +calculateNextBid(currentPrice) double
        +deactivate() void
        +getBidderId() String
        +getAuctionId() String
        +getMaxBid() double
        +getIncrement() double
    }

    class BidEvent {
        -String auctionId
        -BidTransaction transaction
        -double previousPrice
        -double newPrice
        -LocalDateTime timestamp
        +BidEvent(auctionId, transaction, prevPrice, newPrice)
        +getAuctionId() String
        +getTransaction() BidTransaction
        +getPreviousPrice() double
        +getNewPrice() double
        +getPriceIncrease() double
    }

    %% Inheritance relationships
    Entity <|-- User : extends
    Entity <|-- Item : extends
    Entity <|-- Auction : extends
    Entity <|-- BidTransaction : extends

    User <|-- Bidder : extends
    User <|-- Seller : extends
    User <|-- Admin : extends

    Item <|-- Electronics : extends
    Item <|-- Art : extends
    Item <|-- Vehicle : extends

    %% Composition
    Bidder "1" *-- "0..*" AutoBid : owns
    Bidder "1" *-- "0..*" BidTransaction : bidHistory

    Auction "1" *-- "0..*" BidTransaction : bidHistory
    Auction ..> BidEvent : publishes
    BidEvent --> BidTransaction : wraps
```

---

## 3. Design Patterns

```mermaid
classDiagram
    direction LR

    %% ── OBSERVER PATTERN ──────────────────────────────────
    class AuctionObserver {
        <<interface>>
        +onBidPlaced(event: BidEvent) void
        +onAuctionStatusChanged(auction, status) void
        +onAuctionExtended(auction, extraSeconds) void
    }

    class Auction {
        -List~AuctionObserver~ observers
        +addObserver(observer) void
        +removeObserver(observer) void
        +notifyObservers(event) void
    }

    class ClientHandler {
        +onBidPlaced(event) void
        +onAuctionStatusChanged(auction, status) void
        +onAuctionExtended(auction, seconds) void
    }

    %% ── FACTORY METHOD PATTERN ────────────────────────────
    class ItemFactory {
        <<utility>>
        -ItemFactory()
        +createItem(category, name, price, params) Item$
    }

    class Item { <<abstract>> }
    class Electronics
    class Art
    class Vehicle

    %% ── SINGLETON PATTERN ─────────────────────────────────
    class AuctionManager {
        <<Singleton>>
        -volatile static AuctionManager instance$
        -Map~String,Auction~ auctions
        -Map~String,User~ users
        -Map~String,Item~ items
        -ExecutorService executorService
        -ScheduledExecutorService scheduler
        +getInstance() AuctionManager$
        +createAuction(item, endTime) Auction
        +registerUser(user) void
        +addItem(item) void
        +processAutoBids(auctionId, newPrice) void
        +scheduleAuctionEnd(auction) void
        +authenticateUser(username, password) User
        +getActiveAuctions() List~Auction~
        +shutdown() void
    }

    class DatabaseManager {
        <<Singleton>>
        -static DatabaseManager instance$
        -Connection connection
        +getInstance() DatabaseManager$
        +getConnection() Connection
        +hashPassword(password) String
    }

    class AuthService {
        <<Singleton>>
        -volatile static AuthService instance$
        -UserRepository userRepository
        +getInstance() AuthService$
        +login(username, password) User
        +register(username, password, role) boolean
    }

    class AuctionService {
        <<Singleton>>
        -volatile static AuctionService instance$
        -AuctionRepository auctionRepo
        -ItemRepository itemRepo
        -UserRepository userRepo
        -AutoBidRepository autoBidRepo
        -ConcurrentHashMap auctionCache
        -ConcurrentHashMap autoBidRunning
        +getInstance() AuctionService$
        +getLiveAuctions(n) List~AuctionDTO~
        +getAllAuctions() List~AuctionDTO~
        +getAuctionById(id) AuctionDTO
        +getMyRecentBids(userId, n) List~BidRecordDTO~
        +createAuction(itemId, duration) AuctionDTO
        +createAuction(itemId, startTime, endTime) AuctionDTO
        +placeBid(auctionId, bidderId, amount) boolean
        +finishAuction(auctionId) void
        +cancelAuction(auctionId) void
        +saveAutoBid(auctionId, bidderId, maxBid, incr) boolean
        +evictFromCache(auctionId) void
    }

    %% Observer relationships
    Auction "subject" o-- "0..*" AuctionObserver : observes
    AuctionObserver <|.. ClientHandler : implements

    %% Factory relationships
    ItemFactory ..> Item : creates
    ItemFactory ..> Electronics : <<creates>>
    ItemFactory ..> Art : <<creates>>
    ItemFactory ..> Vehicle : <<creates>>
    Item <|-- Electronics
    Item <|-- Art
    Item <|-- Vehicle

    %% Singleton self-references (shown as note)
    AuctionManager ..> AuctionManager : getInstance()
    DatabaseManager ..> DatabaseManager : getInstance()
    AuthService ..> AuthService : getInstance()
    AuctionService ..> AuctionService : getInstance()
```

---

## 4. Repository & Data Layer

```mermaid
classDiagram
    direction TB

    class DatabaseManager {
        <<Singleton>>
        -Connection connection
        +getInstance() DatabaseManager$
        +getConnection() Connection
        +hashPassword(password) String
        -connect() void
        -initSchema() void
        -seedDefaultAdmin() void
    }

    class UserRepository {
        -DatabaseManager dbManager
        +findById(id) User
        +findByUsername(username) User
        +findAll() List~User~
        +save(user) User
        +update(user) void
        +login(username, password) User
        +ban(userId, banned) boolean
        +delete(userId) boolean
    }

    class AuctionRepository {
        -DatabaseManager dbManager
        +findById(id) Auction
        +findAll() List~Auction~
        +findActive() List~Auction~
        +save(auction) Auction
        +update(auction) void
        +saveBid(auctionId, bidderId, amount) void
        +findBidsByUser(userId) List~BidRecord~
    }

    class ItemRepository {
        -DatabaseManager dbManager
        +findById(id) Item
        +findAll() List~Item~
        +findBySeller(sellerId) List~Item~
        +save(item) Item
        +update(item) void
        +delete(id) boolean
    }

    class AutoBidRepository {
        -DatabaseManager dbManager
        +save(auctionId, bidderId, maxBid, incr) boolean
        +findActiveByAuction(auctionId) List~AutoBidRecord~
        +deactivate(auctionId, bidderId) void
    }

    DatabaseManager --> UserRepository : provides Connection
    DatabaseManager --> AuctionRepository : provides Connection
    DatabaseManager --> ItemRepository : provides Connection
    DatabaseManager --> AutoBidRepository : provides Connection

    note for DatabaseManager "MySQL tables:\nusers, items, auctions\nbids, auto_bids"
```

---

## 5. Networking — Client–Server

```mermaid
classDiagram
    direction LR

    class AuctionServer {
        +PORT = 9999$
        +PUSH_PORT = 10000$
        -ServerSocket rpcServer
        -ServerSocket pushServer
        -Set~ClientHandler~ handlers
        +start() void
        -acceptRpc() void
        -acceptPush() void
    }

    class ClientHandler {
        -Socket rpcSocket
        -Socket pushSocket
        -ObjectInputStream rpcIn
        -ObjectOutputStream rpcOut
        -ObjectOutputStream pushOut
        -AuctionService auctionService
        -AuthService authService
        -String userId
        -Set~String~ watchedAuctions
        +run() void
        +onBidPlaced(event) void
        +onAuctionStatusChanged(auction, status) void
        +onAuctionExtended(auction, seconds) void
        +sendPush(message) void
        -handleRequest(request) Response
        -handleLogin(request) Response
        -handleBid(request) Response
    }

    class ServerClient {
        -Socket rpcSocket
        -Socket pushSocket
        -ObjectOutputStream rpcOut
        -ObjectInputStream rpcIn
        -ObjectInputStream pushIn
        +connect(host, rpcPort, pushPort) void
        +sendRequest(request) Response
        +startPushListener(callback) void
        +disconnect() void
    }

    class Request {
        -RequestType type
        -Map~String,Object~ payload
        +getType() RequestType
        +get(key) Object
    }

    class Response {
        -boolean success
        -Object data
        -String error
        +isSuccess() boolean
        +getData() Object
        +getError() String
    }

    class Message {
        -MessageType type
        -Object payload
        +getType() MessageType
        +getPayload() Object
    }

    class RequestType {
        <<enum>>
        LOGIN
        REGISTER
        GET_AUCTIONS
        GET_AUCTION_BY_ID
        PLACE_BID
        CREATE_AUCTION
        CANCEL_AUCTION
        FINISH_AUCTION
        SET_AUTO_BID
        WATCH_AUCTION
    }

    class MessageType {
        <<enum>>
        BID_UPDATE
        AUCTION_STARTED
        AUCTION_FINISHED
        AUCTION_EXTENDED
        NOTIFICATION
    }

    AuctionServer "1" *-- "0..*" ClientHandler : manages
    ServerClient ..> AuctionServer : connects to
    ClientHandler --> Request : receives
    ClientHandler --> Response : sends
    ClientHandler --> Message : pushes
    ServerClient --> Request : sends
    ServerClient --> Response : receives
    ServerClient --> Message : receives push
    Request --> RequestType
    Message --> MessageType
```

---

## 6. Service Layer + Scheduler

```mermaid
classDiagram
    direction TB

    class AuctionService {
        <<Singleton>>
        +getInstance() AuctionService$
        +getLiveAuctions(n) List
        +getAllAuctions() List
        +placeBid(auctionId, bidderId, amount) boolean
        +createAuction(itemId, durationHours) AuctionDTO
        +finishAuction(auctionId) void
        +cancelAuction(auctionId) void
        +saveAutoBid(auctionId, bidderId, maxBid, incr) boolean
        +getWinCount(userId) int
        +getActiveBidCount(userId) int
    }

    class AuthService {
        <<Singleton>>
        +getInstance() AuthService$
        +login(username, password) User
        +register(username, password, role) boolean
    }

    class AuctionScheduler {
        -AuctionService auctionService
        -AuctionRepository auctionRepo
        -ScheduledExecutorService scheduler
        +start() void
        +stop() void
        -tick() void
    }

    AuctionService --> AuctionRepository : uses
    AuctionService --> ItemRepository : uses
    AuctionService --> UserRepository : uses
    AuctionService --> AutoBidRepository : uses
    AuthService --> UserRepository : uses
    AuctionScheduler --> AuctionService : calls finishAuction()
    AuctionScheduler --> AuctionRepository : queries active auctions

    class AuctionRepository { }
    class ItemRepository { }
    class UserRepository { }
    class AutoBidRepository { }
```

---

## 7. DTO Layer

```mermaid
classDiagram
    direction LR

    class AuctionDTO {
        <<DTO — dto.Auction>>
        -String auctionId
        -String itemId
        -double currentPrice
        -double startPrice
        -AuctionStatus status
        -LocalDateTime endTime
        -int bidCount
        -String currentWinnerId
        -String itemName
        -ItemCategory category
        -String sellerId
        -String sellerName
        -String itemDescription
        +getFormattedPrice() String
        +getTimeRemaining() String
        +isLive() boolean
    }

    class BidRecordDTO {
        <<DTO — dto.BidRecord>>
        -String auctionId
        -String itemName
        -String category
        -double myBid
        -double currentPrice
        -String status
        -LocalDateTime timestamp
    }

    class UserDTO {
        <<DTO — dto.UserDTO>>
        -String id
        -String username
        -String fullName
        -String email
        -String role
        -boolean banned
    }

    note for AuctionDTO "Gộp domain Auction + Item\ncho Controller/UI binding"
    note for BidRecordDTO "Lịch sử đặt giá của Bidder\nhiển thị trên Dashboard"
```

---

## 8. Enumerations

```mermaid
classDiagram
    direction LR

    class UserRole {
        <<enumeration>>
        BIDDER
        SELLER
        ADMIN
    }

    class AuctionStatus {
        <<enumeration>>
        OPEN
        RUNNING
        FINISHED
        PAID
        CANCELED
    }

    class ItemCategory {
        <<enumeration>>
        ELECTRONICS
        ART
        VEHICLE
        OTHER
    }

    class BidType {
        <<enumeration>>
        MANUAL
        AUTO
        SYSTEM
    }

    class AdminAction {
        <<enumeration>>
        ACTIVATE
        DEACTIVATE
        DELETE
        VIEW
    }
```

---

## 9. Exceptions

```mermaid
classDiagram
    direction TB

    class RuntimeException { }
    class Exception { }

    class AuctionClosedException {
        +AuctionClosedException(message)
    }

    class InvalidBidException {
        +InvalidBidException(message)
    }

    class ItemNotFoundException {
        +ItemNotFoundException(message)
    }

    class AuthenticationException {
        +AuthenticationException(message)
    }

    RuntimeException <|-- AuctionClosedException
    RuntimeException <|-- InvalidBidException
    RuntimeException <|-- ItemNotFoundException
    Exception <|-- AuthenticationException
```

---

## 10. Controller Layer (JavaFX MVC)

```mermaid
classDiagram
    direction TB

    class ShellAware {
        <<interface>>
        +setShell(shell: MainShellController) void
    }

    class MainShellController {
        -ServerClient client
        -User currentUser
        +navigateTo(viewName) void
        +showNotification(msg) void
    }

    class LoginController {
        -AuthService authService (via ServerClient)
        +handleLogin() void
        +handleRegister() void
    }

    class RegisterController {
        +handleRegister() void
    }

    class DashboardController {
        -AuctionService auctionService (via ServerClient)
        +loadLiveAuctions() void
        +loadRecentBids() void
    }

    class DashboardBidderController {
        +loadStats() void
        +loadWatchlist() void
    }

    class AuctionListController {
        +loadAllAuctions() void
        +handleSearch() void
        +handleFilter() void
    }

    class BiddingRoomController {
        -AuctionService auctionService (via ServerClient)
        +handlePlaceBid() void
        +handleAutoBid() void
        +updateUI(event: BidEvent) void
    }

    class ItemDetailController {
        +loadItemDetails() void
        +handleJoinAuction() void
    }

    class ManageItemsController {
        +loadMyItems() void
        +handleAddItem() void
        +handleEditItem() void
        +handleDeleteItem() void
        +handleScheduleAuction() void
    }

    class AdminAuctionsController {
        +loadAllAuctions() void
        +handleCancelAuction() void
        +handleFinishAuction() void
    }

    class UserManagementController {
        +loadAllUsers() void
        +handleBanUser() void
        +handleDeleteUser() void
    }

    class NotificationsController {
        +loadNotifications() void
        +markAsRead() void
    }

    class ProfileController {
        +loadProfile() void
        +loadStats() void
    }

    class MyBidsController {
        +loadMyBids() void
        +filterBids() void
    }

    class AuctionResultController {
        +showResult() void
    }

    ShellAware <|.. LoginController
    ShellAware <|.. DashboardController
    ShellAware <|.. BiddingRoomController
    ShellAware <|.. ManageItemsController
    ShellAware <|.. AuctionListController
    ShellAware <|.. NotificationsController

    MainShellController --> LoginController : loads
    MainShellController --> DashboardController : loads
    MainShellController --> AuctionListController : loads
    MainShellController --> ManageItemsController : loads
    MainShellController --> BiddingRoomController : loads
    MainShellController --> AdminAuctionsController : loads
    MainShellController --> UserManagementController : loads
```

---

## 11. Luồng xử lý đặt giá (Sequence Overview)

```
Client (BiddingRoomController)
  │
  ├─[1]─ ServerClient.sendRequest(PLACE_BID, auctionId, bidderId, amount)
  │                  │ TCP Port 9999
  │         AuctionServer → ClientHandler.handleBid()
  │                              │
  │                         AuctionService.placeBid()
  │                              │
  │                    ┌─── Auction.placeBid() ──────────────────┐
  │                    │   [bidLock.lock()]                      │
  │                    │   validate status == RUNNING            │
  │                    │   validate amount > currentPrice        │
  │                    │   create BidTransaction                 │
  │                    │   update currentPrice, currentWinnerId  │
  │                    │   checkAntiSniping() → extendTime()?    │
  │                    │   notifyObservers(BidEvent)             │
  │                    │   [bidLock.unlock()]                    │
  │                    └─────────────────────────────────────────┘
  │                              │
  │                    auctionRepo.saveBid() → MySQL
  │                    auctionRepo.update()  → MySQL
  │                    processAutoBidsFromDb() → AutoBid Thread
  │
  ├─[2]─ Response(success=true)  ← ClientHandler
  │
  └─[3]─ ServerClient.pushListener receives Message(BID_UPDATE)
            │ TCP Port 10000
        BiddingRoomController.updateUI(event) → Platform.runLater()
```

---

## 12. Checklist yêu cầu đề bài

| # | Yêu cầu | Class / File thực hiện | Trạng thái |
|---|---|---|---|
| 1 | Quản lý người dùng (Bidder/Seller/Admin) | User, Bidder, Seller, Admin, UserRepository, AuthService | ✅ |
| 2 | Quản lý sản phẩm CRUD | Item, Electronics, Art, Vehicle, ItemFactory, ItemRepository | ✅ |
| 3 | Tham gia đấu giá realtime | Auction.placeBid(), AuctionService, BiddingRoomController | ✅ |
| 4 | Kết thúc phiên tự động | AuctionScheduler, Auction.finish(), AuctionService.finishAuction() | ✅ |
| 5 | Xử lý lỗi & ngoại lệ | AuctionClosedException, InvalidBidException, AuthenticationException, ItemNotFoundException | ✅ |
| 6 | GUI JavaFX | 14 Controllers + FXML files | ✅ |
| 7 | OOP đầy đủ | Entity hierarchy, abstract classes, polymorphism (printInfo) | ✅ |
| 8 | Singleton Pattern | AuctionManager, DatabaseManager, AuthService, AuctionService | ✅ |
| 9 | Factory Method Pattern | ItemFactory.createItem() | ✅ |
| 10 | Observer Pattern | AuctionObserver interface, Auction (subject), ClientHandler (observer) | ✅ |
| 11 | Client–Server + MVC | AuctionServer (2 ports), ClientHandler, ServerClient | ✅ |
| 12 | Concurrency | ReentrantLock (Auction), ConcurrentHashMap, volatile, ExecutorService | ✅ |
| 13 | Unit Test JUnit | 8 test files trong src/test/ | ✅ |
| 14 | CI/CD GitHub Actions | .github/workflows/build.yml, qodana_code_quality.yml | ✅ |
| 15 | Auto-Bidding | AutoBid, AutoBidRepository, AuctionService.processAutoBidsFromDb() | ✅ |
| 16 | Anti-sniping | Auction.checkAntiSniping(), extendTime() | ✅ |
| 17 | Bid History Visualization | BidEvent (có data), cần kiểm tra LineChart trong BiddingRoomController | ⚠️ |
| 18 | README.md đầy đủ | Có PROJECT_OVERVIEW.md — nên đổi/thêm README.md theo yêu cầu | ⚠️ |
