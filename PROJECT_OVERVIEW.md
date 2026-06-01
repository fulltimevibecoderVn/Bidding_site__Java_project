/btw# BidVault System — Tài liệu tổng quan dự án

> **Loại project:** Java 21 + JavaFX (Desktop GUI) + MySQL + Socket Networking  
> **Build tool:** Maven  
> **Kiến trúc:** 3-tier (Repository → Service → Controller) + Client-Server Socket

---

## Mục lục

1. [Tổng quan kiến trúc](#1-tổng-quan-kiến-trúc)
2. [Package `domain`](#2-package-domain)
3. [Package `repository`](#3-package-repository)
4. [Package `service`](#4-package-service)
5. [Package `networking`](#5-package-networking)
6. [Package `dto`](#6-package-dto)
7. [Package `exception`](#7-package-exception)
8. [Package `util`](#8-package-util)
9. [Package `controller`](#9-package-controller)
10. [Lược đồ cơ sở dữ liệu](#10-lược-đồ-cơ-sở-dữ-liệu)
11. [Luồng hoạt động chính](#11-luồng-hoạt-động-chính)
12. [Design Patterns được sử dụng](#12-design-patterns-được-sử-dụng)

---

## 1. Tổng quan kiến trúc

```
┌─────────────────────────────────────────────────────────────┐
│                    CLIENT (JavaFX App)                       │
│  controller/ ──► networking/ServerClient ──► Socket RPC     │
│       │                    │                                 │
│       └── dto/  ◄──────────┘                                │
└──────────────────────────┬──────────────────────────────────┘
                           │ TCP Socket (port 9999 / 10000)
┌──────────────────────────▼──────────────────────────────────┐
│                    SERVER (AuctionServer)                     │
│  networking/ClientHandler ──► service/ ──► repository/       │
│                                  │               │           │
│                               domain/         MySQL DB       │
└─────────────────────────────────────────────────────────────┘
```

**Hai cổng mạng:**
- **Port 9999** — RPC (request/response): client gửi `Request`, server trả `Response`
- **Port 10000** — Push messaging: server chủ động đẩy `Message` xuống client theo thời gian thực

---

## 2. Package `domain`

> **Vai trò:** Chứa toàn bộ logic nghiệp vụ cốt lõi (business domain). Các class ở đây mô hình hóa các thực thể trong hệ thống đấu giá và không phụ thuộc vào UI hay database.

### 2.1 `domain/base`

| Class | Vai trò |
|-------|---------|
| `Entity` | Abstract base class cho mọi entity. Cung cấp `id` (UUID), `createdAt`, `updatedAt`, `markUpdated()`, và abstract `printInfo()` |

### 2.2 `domain/user`

> Quản lý người dùng với phân cấp kế thừa.

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `User` *(abstract)* | Gốc của phân cấp người dùng | `username`, `password`, `email`, `fullName`, `role`, `loggedIn`, `banned`; `login()`, `logout()` |
| `Bidder` | Người đặt giá | `bidHistory`, `balance`, `autoBids`; đặt giá thủ công/tự động, quản lý số dư |
| `Seller` | Người bán | `itemsForSale`, `revenue`; tạo/xóa item, theo dõi doanh thu |
| `Admin` | Quản trị viên | Quản lý người dùng, phiên đấu giá, phân quyền |
| `UserRole` *(Enum)* | Phân loại vai trò | `BIDDER`, `SELLER`, `ADMIN` |
| `AdminAction` *(Enum)* | Hành động admin | `ACTIVATE`, `DEACTIVATE`, `DELETE`, `VIEW` |

### 2.3 `domain/item`

> Mô hình hóa các loại hàng hóa được đưa ra đấu giá.

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `Item` *(abstract)* | Gốc của phân cấp hàng hóa | `name`, `description`, `startPrice`, `sellerId`, `category`, `imageUrl`; abstract `printInfo()`, `getSpecificDetails()` |
| `Electronics` | Hàng điện tử | `brand`, `model`, `warrantyMonths`, `condition` |
| `Art` | Tác phẩm nghệ thuật | `artist`, `year`, `medium`, `dimensions` |
| `Vehicle` | Phương tiện | `make`, `model`, `year`, `mileage`, `fuelType` |
| `ItemCategory` *(Enum)* | Danh mục hàng | `ELECTRONICS`, `ART`, `VEHICLE`, `OTHER` |
| `ItemFactory` | Tạo Item theo loại | Factory Pattern: nhận `ItemCategory` → trả đúng subclass |

### 2.4 `domain/auction`

> Chứa logic cốt lõi của phiên đấu giá — phức tạp nhất trong hệ thống.

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `Auction` | Phiên đấu giá | `currentPrice` (volatile), `bidHistory`, `observers`, `bidLock` (ReentrantLock); `placeBid()` thread-safe, `start()`, `finish()`, `cancel()`, `extendTime()`, `checkAntiSniping()` |
| `AutoBid` | Cấu hình đấu giá tự động | `maxBid`, `increment`, `isActive` (volatile); `shouldBid(currentPrice)`, `calculateNextBid()`, `deactivate()` |
| `BidTransaction` | Một lần đặt giá | `auctionId`, `bidderId`, `amount`, `timestamp`, `bidType`, `isWinning` (volatile) |
| `BidEvent` | Sự kiện đặt giá | Immutable, Serializable; `previousPrice`, `newPrice`; dùng để thông báo cho observers |
| `AuctionObserver` *(Interface)* | Lắng nghe sự kiện đấu giá | `onBidPlaced(BidEvent)`, `onAuctionStatusChanged()`, `onAuctionExtended()` |
| `AuctionManager` | Quản lý tập trung (ít dùng) | Singleton; `createAuction()`, `processAutoBids()`, `scheduleAuctionEnd()` |
| `AuctionStatus` *(Enum)* | Trạng thái phiên đấu giá | `OPEN`, `RUNNING`, `FINISHED`, `PAID`, `CANCELED` |
| `BidType` *(Enum)* | Loại lần đặt giá | `MANUAL`, `AUTO`, `SYSTEM` |

**Cơ chế Anti-Sniping:** Nếu có bid trong vòng 30 giây cuối, `Auction` tự động gia hạn thêm thời gian để tránh "snipe" (đặt giá vào phút chót).

---

## 3. Package `repository`

> **Vai trò:** Tầng truy cập dữ liệu (Data Access Layer). Cô lập toàn bộ logic JDBC/SQL, ánh xạ `ResultSet` thành domain objects, và ngược lại.

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `DatabaseManager` | Quản lý kết nối MySQL (Singleton) | Đọc cấu hình từ `db.properties`; tự tạo schema lần đầu; seed tài khoản admin mặc định; `getConnection()`, `hashPassword()` (SHA-256), `close()` |
| `UserRepository` | CRUD bảng `users` | `login()`, `register()`, `findByUsername()`, `findById()`, `findAll()`, `setBanned()`, `deleteById()`, `updateProfile()`, `changePassword()`, `changeRole()`, `existsByUsername()`; ánh xạ sang đúng subclass (Bidder/Seller/Admin) theo role |
| `ItemRepository` | CRUD bảng `items` | `findAll()`, `findById()`, `findBySeller()`, `save()`, `update()`, `delete()`; ánh xạ sang Electronics/Art/Vehicle theo category |
| `AuctionRepository` | CRUD bảng `auctions` và `bids` | `findAll()`, `findActive()`, `findById()`, `save()`, `update()`, `saveBid()`, `updateEndTime()`, `findBidsByUser()`, `findBidsByAuction()`, `findBidsBySeller()`; inner DTOs `BidHistoryEntry`, `BidRecord` |
| `AutoBidRepository` | CRUD bảng `auto_bids` | `save()` (UPSERT), `findActiveByAuction()`, `deactivate()`, `delete()`; inner record `AutoBidRecord` |

---

## 4. Package `service`

> **Vai trò:** Tầng nghiệp vụ (Business Logic Layer). Điều phối giữa repository và networking, xử lý các quy tắc kinh doanh phức tạp.

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `AuthService` | Xác thực người dùng (Singleton) | `login(username, password, role)` — kiểm tra hash SHA-256; `register(...)` — tạo tài khoản mới |
| `AuctionService` | Logic đấu giá cốt lõi (Singleton) | Cache `Auction` domain objects trong RAM; `createAuction()`, `placeBid()`, `finishAuction()`, `cancelAuction()`, `saveAutoBid()`; `processAutoBidsFromDb()` — spawn thread xử lý auto-bid; `buildDTO()` — chuyển domain object sang DTO cho UI; `getLiveAuctions()`, `getAllAuctions()`, thống kê bidder |
| `AuctionScheduler` | Lịch đóng phiên đấu giá (Singleton) | `ScheduledExecutorService`; `start()` lên lịch kiểm tra mỗi 30 giây; `tick()` — tìm phiên RUNNING đã hết giờ và gọi `finishAuction()` |

---

## 5. Package `networking`

> **Vai trò:** Tầng mạng. Xây dựng giao tiếp client-server dựa trên TCP socket với hai kênh: RPC đồng bộ và Push bất đồng bộ.

### 5.1 Các class dùng chung (Client & Server)

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `Request` *(Serializable)* | Thông điệp từ Client → Server | `type` (RequestType), `params` (Map), `userId`; `addParam()`, `getParam()` |
| `Response` *(Serializable)* | Thông điệp từ Server → Client (RPC) | `success`, `message`, `data`, `statusCode`; factory `ok()`, `error()` |
| `Message` *(Serializable)* | Thông điệp push từ Server → Client | Immutable; `type` (MessageType), `payload`, `senderId`, `timestamp` |
| `RequestType` *(Enum)* | Loại yêu cầu | `LOGIN`, `REGISTER`, `LOGOUT`, `CREATE_AUCTION`, `PLACE_BID`, `GET_AUCTIONS`, `GET_AUCTION_DETAILS`, `SET_AUTO_BID`, `CREATE_ITEM`, `UPDATE_ITEM`, `DELETE_ITEM`, `GET_ITEMS`, `GET_PROFILE`, `UPDATE_PROFILE` |
| `MessageType` *(Enum)* | Loại thông điệp push | `BID_UPDATE`, `AUCTION_STATUS_CHANGE`, `USER_NOTIFICATION`, `SYSTEM_MESSAGE`, `PROFILE_UPDATED` |

### 5.2 Server-side

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `AuctionServer` | Server chính | Lắng nghe port 9999 (RPC) và 10000 (Push); `connectedClients` (ConcurrentHashMap); `broadcast()`, `broadcastExcept()`; `acceptPushConnections()` daemon thread ghép push socket vào đúng ClientHandler |
| `ClientHandler` *(Runnable + AuctionObserver)* | Xử lý một client | Dual-socket (RPC + Push); vòng lặp `run()` đọc `Request`; `handleRequest()` dispatch theo `RequestType`; `sendRpcResponse()`, `sendPushMessage()` thread-safe; implement `onBidPlaced()`, `onAuctionStatusChanged()`, `onAuctionExtended()` để forward event xuống client |

### 5.3 Client-side

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `ServerClient` *(Singleton)* | Proxy phía client | Dual-socket matching server; `connect(host, port)`; `sendRequest(req)` — RPC đồng bộ; fallback sang LOCAL mode nếu mất kết nối; `login()`, `register()`, `getAllAuctions()`, `placeBid()`, `createAuction()`, `updateProfile()`, `saveAutoBid()`; `addMessageListener()`, `removeMessageListener()` — đăng ký nhận push |

---

## 6. Package `dto`

> **Vai trò:** Data Transfer Objects — các class thuần dữ liệu dùng để truyền thông tin giữa server và client, hoặc giữa service và controller. Tách biệt domain objects với lớp UI.

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `Auction` *(DTO, Serializable)* | Gộp thông tin Auction + Item cho UI | `auctionId`, `itemId`, `currentPrice`, `startPrice`, `status`, `endTime`, `bidCount`, `itemName`, `category`, `sellerName`; helper: `formatCurrentPrice()`, `formatTimeRemaining()`, `getTimeRemainingRatio()`, `getCategoryStyle()`, `getStatusStyle()`, `isLive()`, `isFinished()` |
| `BidRecord` *(DTO)* | Một dòng lịch sử đặt giá của user | `auctionId`, `itemName`, `category`, `myBid`, `currentPrice`, `status`, `timestamp`; helper: `formatAmount()`, `getSubtext()`, `getStatusStyle()` |
| `UserDTO` *(DTO)* | Thông tin user đơn giản (không có password) | `id`, `username`, `email`, `role` |
| `Role` *(Enum)* | Phân loại vai trò (bản DTO) | `BIDDER`, `SELLER`, `ADMIN` |

---

## 7. Package `exception`

> **Vai trò:** Định nghĩa các exception nghiệp vụ tùy chỉnh, giúp phân biệt rõ loại lỗi xảy ra.

| Class | Khi nào được ném |
|-------|-----------------|
| `AuthenticationException` | Đăng nhập thất bại hoặc thiếu xác thực |
| `InvalidBidException` | Bid vi phạm quy tắc (giá quá thấp, bidder không hợp lệ, v.v.) |
| `AuctionClosedException` | Đặt giá vào phiên không ở trạng thái RUNNING |
| `ItemNotFoundException` | Không tìm thấy item trong database |

---

## 8. Package `util`

> **Vai trò:** Các tiện ích dùng chung trong toàn ứng dụng.

| Class | Vai trò | Tính năng chính |
|-------|---------|-----------------|
| `UI` | Hằng số giao diện | Màu avatar (`AVATAR_BG_MINE`, `AVATAR_FG_OTHER`...); ngưỡng đồng hồ đếm ngược (`TIMER_WARN_RATIO=0.7`, `TIMER_AMBER_RATIO=0.4`); `DEFAULT_MIN_INCREMENT` (100,000đ), `DEFAULT_SECONDS_REMAINING` (1800s) |
| `PasswordUtil` | Tiện ích mã hóa mật khẩu | Wrapper ủy quyền cho `DatabaseManager.hashPassword()` (SHA-256) |
| `SeedData` | Tạo dữ liệu mẫu | Tạo 3 user (`seller1`, `bidder1`, `bidder2`, password: `123456`), 5 items (MacBook Pro, tranh nghệ thuật, Honda Civic, Sony camera, đồng hồ Seiko), 5 phiên đấu giá với các trạng thái khác nhau |

---

## 9. Package `controller`

> **Vai trò:** Tầng điều khiển giao diện JavaFX. Mỗi controller tương ứng với một màn hình FXML, nhận sự kiện từ user và gọi `ServerClient` để tương tác với server.

| Class | Màn hình | Tính năng chính |
|-------|----------|-----------------|
| `LoginController` | Đăng nhập / Đăng ký | Xử lý form login/register, gửi `REQUEST.LOGIN` / `REQUEST.REGISTER` |
| `DashboardBidderController` | Trang chủ Bidder | Hiển thị tổng quan: số bid đang hoạt động, số win, watchlist; danh sách phiên nổi bật |
| `DashboardController` | Trang chủ Admin/Seller | Thống kê tổng quan, shortcut đến các chức năng quản lý |
| `AuctionListController` | Duyệt danh sách phiên đấu giá | Lọc theo trạng thái/danh mục, tìm kiếm, phân trang |
| `BiddingRoomController` | Phòng đấu giá trực tiếp | Hiển thị giá hiện tại, đồng hồ đếm ngược, lịch sử bid; nhận push updates; đặt giá thủ công và tự động |
| `ItemDetailController` | Chi tiết hàng hóa | Thông tin đầy đủ về item (thông số kỹ thuật, mô tả, hình ảnh) |
| `MyBidsController` | Lịch sử đặt giá của Bidder | Danh sách `BidRecord`, trạng thái từng phiên |
| `ProfileController` | Hồ sơ người dùng | Xem và cập nhật thông tin cá nhân, đổi mật khẩu |
| `ManageItemsController` | Quản lý hàng của Seller | CRUD items, tạo phiên đấu giá mới |
| `AdminAuctionsController` | Quản lý phiên đấu giá (Admin) | Xem tất cả phiên, hủy phiên, xem báo cáo |
| `UserManagementController` | Quản lý người dùng (Admin) | Danh sách user, ban/unban, xóa, đổi role |

### Class khởi động

| Class | Vai trò |
|-------|---------|
| `App` | Entry point JavaFX (`Application.launch()`); khởi động `AuctionServer`, `AuctionScheduler`, kết nối `ServerClient`; load màn hình Login |

---

## 10. Lược đồ cơ sở dữ liệu

```
┌─────────────┐     ┌───────────────┐     ┌──────────────┐
│    users     │     │     items     │     │   auctions   │
│─────────────│     │───────────────│     │──────────────│
│ id (PK)     │◄──┐ │ id (PK)       │◄──┐ │ id (PK)      │
│ username    │   │ │ name          │   └─┤ item_id (FK) │
│ password    │   │ │ category      │     │ start_time   │
│ email       │   │ │ start_price   │     │ end_time     │
│ full_name   │   │ │ seller_id(FK)─┼─┐  │ status       │
│ role        │   └─┼───────────────┘ │  │ current_price│
│ is_banned   │     │ description   │  └──┤ winner_id(FK)│
│ created_at  │     │ created_at    │     └──────┬───────┘
└─────────────┘     └───────────────┘            │
       ▲                                          │
       │            ┌───────────────┐             │
       │            │     bids      │             │
       │            │───────────────│             │
       └────────────┤ bidder_id(FK) │             │
                    │ auction_id(FK)├─────────────┘
                    │ amount        │
                    │ timestamp     │
                    └───────────────┘

                    ┌───────────────┐
                    │  auto_bids    │
                    │───────────────│
                    │ auction_id(FK)│
                    │ bidder_id(FK) │
                    │ max_bid       │
                    │ increment     │
                    │ active        │
                    │ UNIQUE(auction_id, bidder_id)
                    └───────────────┘
```

---

## 11. Luồng hoạt động chính

### 11.1 Khởi động ứng dụng

```
App.main()
  ├── AuctionServer.start()          // Mở port 9999 + 10000
  ├── AuctionScheduler.start()       // Lên lịch kiểm tra đóng phiên mỗi 30s
  ├── DatabaseManager.init()         // Kết nối MySQL, tự tạo schema nếu chưa có
  ├── SeedData.seed()                // Tạo dữ liệu mẫu nếu DB trống
  └── ServerClient.connect()         // Client kết nối đến server (localhost:9999/10000)
```

---

### 11.2 Đăng nhập

```
[User nhập username/password]
  │
  ▼
LoginController.handleLogin()
  │
  ▼
ServerClient.login(username, password, role)
  │  (gửi Request{type=LOGIN, params={username, password, role}})
  │
  ▼ TCP port 9999
AuctionServer → ClientHandler.handleLogin()
  │
  ▼
AuthService.login(username, password, role)
  │
  ▼
UserRepository.login(username)
  │  (SELECT từ MySQL, so sánh SHA-256 hash)
  │
  ▼
Response{success=true, data=UserDTO} → ServerClient
  │
  ▼
LoginController nhận kết quả → chuyển đến Dashboard
```

---

### 11.3 Xem danh sách phiên đấu giá

```
AuctionListController.initialize()
  │
  ▼
ServerClient.getAllAuctions()
  │  (Request{type=GET_AUCTIONS})
  │
  ▼
ClientHandler.handleGetAuctions()
  │
  ▼
AuctionService.getAllAuctions()
  │
  ▼
AuctionRepository.findAll() → ItemRepository.findById() (cho từng auction)
  │
  ▼
AuctionService.buildDTO(auction, item) → List<dto.Auction>
  │
  ▼
Response{data=List<dto.Auction>} → AuctionListController
  │
  ▼
Render danh sách lên UI (TableView / ListView)
```

---

### 11.4 Đặt giá (Place Bid)

```
[Bidder nhập số tiền, nhấn "Đặt giá"]
  │
  ▼
BiddingRoomController.handlePlaceBid()
  │
  ▼
ServerClient.placeBid(auctionId, amount)
  │  (Request{type=PLACE_BID, params={auctionId, amount, bidderId}})
  │
  ▼
ClientHandler.handlePlaceBid()
  │
  ▼
AuctionService.placeBid(auctionId, bidderId, amount)
  ├── Lấy Auction từ cache (hoặc load từ DB)
  │
  ▼
Auction.placeBid(bidderId, amount)        // Thread-safe với ReentrantLock
  ├── Kiểm tra status == RUNNING
  ├── Kiểm tra amount > currentPrice + minIncrement
  ├── Tạo BidTransaction{type=MANUAL}
  ├── Cập nhật currentPrice, currentWinnerId
  ├── checkAntiSniping() → extendTime() nếu còn < 30s
  └── notifyObservers(BidEvent)
         │
         ▼
  ClientHandler.onBidPlaced(BidEvent)
  ├── Lưu BidTransaction vào DB (AuctionRepository.saveBid())
  ├── sendRpcResponse() → Bidder nhận kết quả
  └── AuctionServer.broadcast(Message{type=BID_UPDATE})
         │
         ▼
  Mọi client đang xem phiên này nhận Message qua push port 10000
  └── BiddingRoomController cập nhật giá, lịch sử bid trên UI
         │
         ▼
  AuctionService.processAutoBidsFromDb(auctionId)
  └── Spawn thread xử lý Auto-Bid (xem luồng 11.5)
```

---

### 11.5 Xử lý Auto-Bid

```
processAutoBidsFromDb(auctionId)
  │
  ▼
AutoBidRepository.findActiveByAuction(auctionId)
  └── Lấy tất cả auto-bid đang active, sort theo maxBid DESC, createdAt ASC
         │
  ┌──────▼──────────────────────────────────────┐
  │  Vòng lặp qua từng AutoBidRecord            │
  │                                              │
  │  autoBid.shouldBid(currentPrice)?            │
  │    NO  → deactivate() (hết maxBid)           │
  │    YES → Auction.placeBid(bidderId, nextBid) │
  │            type = AUTO                       │
  │          Thành công → lặp lại từ đầu        │
  │          Thất bại  → thử bidder tiếp theo   │
  └──────────────────────────────────────────────┘
```

---

### 11.6 Đóng phiên đấu giá (tự động)

```
AuctionScheduler.tick()  ← chạy mỗi 30 giây
  │
  ▼
AuctionRepository.findActive()  // Lấy tất cả phiên RUNNING
  │
  ▼
[Với mỗi phiên có endTime < now]
  │
  ▼
AuctionService.finishAuction(auctionId)
  ├── Auction.finish() → status = FINISHED
  ├── AuctionRepository.update() → lưu DB
  ├── Evict khỏi cache
  └── notifyObservers(statusChanged=FINISHED)
         │
         ▼
  ClientHandler.onAuctionStatusChanged()
  └── AuctionServer.broadcast(Message{type=AUCTION_STATUS_CHANGE})
         │
         ▼
  Mọi client nhận thông báo, UI cập nhật trạng thái phiên
```

---

### 11.7 Tạo phiên đấu giá (Seller)

```
[Seller chọn item, nhập thời lượng, nhấn "Tạo phiên"]
  │
  ▼
ManageItemsController → ServerClient.createAuction(itemId, durationHours)
  │
  ▼
ClientHandler.handleCreateAuction()
  │
  ▼
AuctionService.createAuction(itemId, durationHours)
  ├── Tạo domain.Auction{status=RUNNING, endTime=now+duration}
  ├── AuctionRepository.save()
  └── Đưa vào cache
         │
         ▼
  AuctionServer.broadcast(Message{type=AUCTION_STATUS_CHANGE})
  └── Tất cả client nhận thông báo phiên mới
```

---

## 12. Design Patterns được sử dụng

| Pattern | Nơi áp dụng | Mục đích |
|---------|-------------|----------|
| **Singleton** | `AuthService`, `AuctionService`, `AuctionScheduler`, `ServerClient`, `DatabaseManager`, `AuctionManager` | Đảm bảo chỉ có một instance, chia sẻ trạng thái toàn cục |
| **Factory** | `ItemFactory` | Tạo đúng subclass (`Electronics`/`Art`/`Vehicle`) từ `ItemCategory` |
| **Observer** | `AuctionObserver` ← `Auction` → `ClientHandler` | Thông báo real-time khi có bid mới, trạng thái thay đổi, hoặc gia hạn |
| **Repository** | `UserRepository`, `ItemRepository`, `AuctionRepository`, `AutoBidRepository` | Tách biệt logic database khỏi business logic |
| **DTO** | `dto.Auction`, `dto.BidRecord`, `dto.UserDTO` | Truyền dữ liệu qua mạng và vào UI mà không lộ domain internals |
| **Strategy** (ngầm) | Các subclass `Electronics`, `Art`, `Vehicle` | Đa hình trong `printInfo()`, `getSpecificDetails()` |
| **Double-Checked Locking** | Tất cả Singleton | Thread-safe lazy initialization |
| **Template Method** (ngầm) | `Entity.printInfo()` (abstract) | Định nghĩa khung, subclass điền chi tiết |

---

*Tài liệu phân tích mã nguồn — cập nhật lần cuối: 2026-05-31*
