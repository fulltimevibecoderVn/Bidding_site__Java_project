# BidVault — Hệ thống đấu giá trực tuyến

> Bài tập lớn môn Lập trình nâng cao — Hệ thống đấu giá trực tuyến theo mô hình Client–Server với giao diện JavaFX.

---

## Mục lục

1. [Giới thiệu](#1-giới-thiệu)
2. [Tính năng](#2-tính-năng)
3. [Kiến trúc hệ thống](#3-kiến-trúc-hệ-thống)
4. [Yêu cầu cài đặt](#4-yêu-cầu-cài-đặt)
5. [Hướng dẫn cài đặt & chạy](#5-hướng-dẫn-cài-đặt--chạy)
6. [Cấu trúc project](#6-cấu-trúc-project)
7. [Design Patterns](#7-design-patterns)
8. [Unit Test & Coverage](#8-unit-test--coverage)
9. [CI/CD](#9-cicd)

---

## 1. Giới thiệu

BidVault là nền tảng đấu giá trực tuyến theo thời gian thực, cho phép nhiều người dùng đồng thời tham gia đặt giá cho các sản phẩm. Hệ thống được xây dựng theo kiến trúc Client–Server sử dụng Java Socket, giao diện người dùng bằng JavaFX, và dữ liệu lưu trữ trên MySQL.

---

## 2. Tính năng

### Chức năng bắt buộc
| Tính năng | Mô tả |
|-----------|-------|
| Quản lý người dùng | Đăng ký, đăng nhập, phân quyền Bidder / Seller / Admin |
| Quản lý sản phẩm | Seller thêm/sửa/xóa sản phẩm đấu giá (Electronics, Art, Vehicle) |
| Tham gia đấu giá | Đặt giá realtime, kiểm tra hợp lệ, cập nhật người dẫn đầu |
| Kết thúc phiên | Tự động đóng phiên, xác định người thắng, chuyển trạng thái |
| Xử lý lỗi | `InvalidBidException`, `AuctionClosedException`, `AuthenticationException` |
| GUI JavaFX | Login, Dashboard, BiddingRoom, Profile, AdminPanel, ManageItems |
| Admin panel | Quản lý người dùng, khóa/mở khóa, đổi vai trò, xem tất cả phiên |

### Chức năng nâng cao
| Tính năng | Mô tả |
|-----------|-------|
| Auto-Bidding | Người dùng đặt `maxBid` + `increment`, hệ thống tự động bid thay |
| Anti-sniping | Bid trong 30 giây cuối → tự động gia hạn thêm 2 phút |
| Bid History Chart | LineChart hiển thị lịch sử giá realtime, filter theo 30m / 1h / All |
| Realtime Update | Observer Pattern qua Socket — tất cả client xem cùng phiên nhận bid mới ngay lập tức |

---

## 3. Kiến trúc hệ thống

```
┌─────────────────────────────────────────────────────┐
│                     CLIENT                          │
│  JavaFX GUI  ←→  Controller (MVC)  ←→  ServerClient │
└──────────────────────┬──────────────────────────────┘
                       │ Java Socket (port 9999 / 10000)
┌──────────────────────▼──────────────────────────────┐
│                     SERVER                          │
│  AuctionServer  →  ClientHandler  →  AuctionService │
│                                  →  UserRepository  │
│                                  →  AuctionRepository│
└──────────────────────┬──────────────────────────────┘
                       │ JDBC
              ┌────────▼────────┐
              │   MySQL DB      │
              │   (bidvault)    │
              └─────────────────┘
```

- **Port 9999** — RPC: Client gửi Request, Server trả Response (đồng bộ)
- **Port 10000** — Push: Server chủ động đẩy Message realtime xuống Client

---

## 4. Yêu cầu cài đặt

| Phần mềm | Phiên bản tối thiểu |
|----------|---------------------|
| JDK | 21 |
| Maven | 3.8+ |
| MySQL | 8.0+ |

---

## 5. Hướng dẫn cài đặt & chạy

### Bước 1 — Clone repository

```bash
git clone https://github.com/<your-org>/bidvault-system.git
cd bidvault-system
```

### Bước 2 — Cấu hình MySQL

Tạo database:
```sql
CREATE DATABASE bidvault CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

Chỉnh file `src/main/resources/db.properties`:
```properties
db.host=localhost
db.port=3306
db.name=bidvault
db.username=root
db.password=your_password
```

> Schema (bảng `users`, `items`, `auctions`, `bids`, `auto_bids`) sẽ được tạo **tự động** khi chạy lần đầu.

### Bước 3 — Build project

```bash
mvn clean compile
```

### Bước 4 — Chạy ứng dụng

Khởi động ứng dụng (Server nhúng sẵn trong cùng process với Client):

```bash
mvn javafx:run
```

Hoặc chạy Server riêng (terminal 1), sau đó chạy Client (terminal 2):

```bash
# Terminal 1 — Server
mvn compile exec:java -Dexec.mainClass="com.bidvault.NETWORKING.AuctionServer"

# Terminal 2 — Client
mvn javafx:run
```

### Bước 5 — Tài khoản mặc định

Khi chạy lần đầu, `SeedData` tự động tạo sẵn các tài khoản:

| Username | Password | Vai trò |
|----------|----------|---------|
| `admin` | `admin123` | Admin |
| `seller1` | `password123` | Seller |
| `bidder1` | `password123` | Bidder |
| `bidder2` | `password123` | Bidder |

---

## 6. Cấu trúc project

```
src/main/java/com/bidvault/
├── abstract_base_cases/
│   └── Entity.java                 # Lớp cơ sở (id, createdAt, updatedAt)
│
├── USER_HIERACHY/
│   ├── User.java                   # abstract, kế thừa Entity
│   ├── Bidder.java
│   ├── Seller.java
│   └── Admin.java
│
├── ITEM_HIERACHY/
│   ├── Item.java                   # abstract, kế thừa Entity
│   ├── Electronics.java
│   ├── Art.java
│   └── Vehicle.java
│
├── AUCTION_CORE/
│   ├── Auction.java                # Logic đấu giá, anti-sniping, Observer
│   ├── AuctionManager.java         # Singleton — quản lý tất cả phiên
│   ├── BidTransaction.java
│   ├── AutoBid.java
│   ├── ItemFactory.java            # Factory Method
│   └── AuctionObserver.java        # Observer interface
│
├── NETWORKING/
│   ├── AuctionServer.java          # TCP Server, port 9999 + 10000
│   ├── ClientHandler.java          # Xử lý từng client trong thread riêng
│   ├── ServerClient.java           # Singleton — phía Client giao tiếp Server
│   ├── Request.java / Response.java
│   └── Message.java                # Push realtime
│
├── DATA/
│   ├── DatabaseManager.java        # Singleton — quản lý JDBC connection
│   ├── UserRepository.java
│   ├── AuctionRepository.java
│   ├── ItemRepository.java
│   └── AutoBidRepository.java
│
├── service/
│   ├── AuctionService.java         # Business logic
│   ├── AuthService.java            # Singleton
│   └── AuctionScheduler.java       # Tự động đóng phiên hết giờ
│
├── controller/                     # JavaFX Controllers (MVC)
│   ├── LoginController.java
│   ├── DashboardBidderController.java
│   ├── BiddingRoomController.java  # Realtime bidding + chart
│   ├── ItemDetailController.java
│   ├── ManageItemsController.java
│   ├── UserManagementController.java
│   ├── AdminAuctionsController.java
│   └── ProfileController.java
│
└── App.java                        # JavaFX entry point

src/test/java/com/bidvault/
├── AuctionCoreTest.java            # Unit test core logic
├── AuctionServiceTest.java         # Unit + concurrent test
├── AuctionTest.java                # Concurrent bidding
├── AuthServiceTest.java            # Integration test
├── UserRepositoryTest.java         # Integration test (updateProfile, changePassword...)
├── ItemHierarchyTest.java
└── UserHierarchyTest.java
```

---

## 7. Design Patterns

### Singleton
Đảm bảo chỉ có một instance duy nhất cho các thành phần dùng chung:
- `DatabaseManager.getInstance()` — kết nối database
- `AuctionManager.getInstance()` — quản lý tất cả phiên đấu giá
- `ServerClient.getInstance()` — kết nối client–server
- `AuthService.getInstance()` — xác thực người dùng
- `AuctionService.getInstance()` — business logic đấu giá

### Factory Method
`ItemFactory.create(category, name, startPrice, ...)` tạo đúng loại `Item` tương ứng (`Electronics`, `Art`, `Vehicle`) mà không cần biết class cụ thể ở phía gọi.

### Observer
`AuctionObserver` interface với `onBidPlaced()`, `onAuctionStatusChanged()`, `onAuctionExtended()`. Mỗi `ClientHandler` đăng ký vào `Auction` đang được theo dõi — khi có bid mới, tất cả client đang xem phiên đó được push realtime qua socket.

---

## 8. Unit Test & Coverage

Chạy toàn bộ test:

```bash
mvn test
```

Xem báo cáo coverage (sau khi chạy `mvn test`):

```
target/site/jacoco/index.html
```

Danh sách test files:

| File | Số test | Loại |
|------|---------|------|
| `AuctionCoreTest` | 16 | Unit |
| `AuctionServiceTest` | 15 | Unit + Concurrent |
| `AuctionTest` | 10 | Concurrent |
| `UserRepositoryTest` | 15 | Integration |
| `AuthServiceTest` | 5 | Integration |
| `ItemHierarchyTest` | ~5 | Unit |
| `UserHierarchyTest` | ~5 | Unit |

> Integration tests tự động **skip** nếu MySQL không khả dụng — không làm fail CI.

---

## 9. CI/CD

GitHub Actions tự động chạy khi push lên `main`, `dev`, `master`:

```
.github/workflows/build.yml
```

Pipeline gồm các bước:
1. Checkout code
2. Cài JDK 21 (Eclipse Temurin)
3. Cache Maven dependencies
4. `mvn test` — build + chạy unit test
5. Upload test results lên GitHub Actions artifacts

Xem kết quả tại tab **Actions** trên GitHub repository.
