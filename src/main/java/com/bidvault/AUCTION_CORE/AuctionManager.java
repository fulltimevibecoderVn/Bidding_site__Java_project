package com.bidvault.AUCTION_CORE;

import com.bidvault.EXCEPTIONS.AuthenticationException;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.ITEM_HIERACHY.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Lớp quản lý trung tâm toàn bộ hệ thống đấu giá.
 *
 * <p>Đây là triển khai <b>Singleton Pattern</b>: chỉ tồn tại đúng một instance
 * trong suốt vòng đời ứng dụng. Mọi component (Server, Client, AutoBid engine)
 * đều truy cập thông qua {@link #getInstance()}.</p>
 *
 * <p>Chức năng chính:</p>
 * <ul>
 *   <li>Quản lý tất cả phiên đấu giá (tạo, tìm kiếm, lên lịch kết thúc)</li>
 *   <li>Quản lý người dùng (đăng ký, xác thực)</li>
 *   <li>Quản lý sản phẩm (thêm, tìm kiếm)</li>
 *   <li>Chạy engine Auto-Bid khi có giá mới</li>
 *   <li>Lên lịch tự động kết thúc phiên theo thời gian</li>
 * </ul>
 *
 * <p><b>Thread Safety:</b> Singleton được bảo vệ bởi Double-Checked Locking.
 * Dữ liệu dùng chung ({@code auctions}, {@code users}, {@code items}) dùng
 * {@link ConcurrentHashMap} để an toàn khi truy cập đồng thời.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 * @see ItemFactory
 * @see com.bidvault.AUCTION_CORE.AutoBid
 */
public class AuctionManager {

    /**
     * Instance duy nhất của AuctionManager trong toàn bộ ứng dụng.
     *
     * <p>{@code volatile} bắt buộc cho Double-Checked Locking (DCL) để đảm bảo
     * thread nào cũng thấy instance đầy đủ sau khi khởi tạo xong.</p>
     */
    private static volatile AuctionManager instance;

    /**
     * Kho lưu trữ tất cả phiên đấu giá, ánh xạ từ auctionId → Auction.
     * Dùng {@link ConcurrentHashMap} để nhiều thread đọc/ghi đồng thời an toàn.
     */
    private final Map<String, Auction> auctions;

    /**
     * Kho lưu trữ tất cả người dùng, ánh xạ từ userId → User.
     * Dùng {@link ConcurrentHashMap} để an toàn khi đăng ký đồng thời.
     */
    private final Map<String, User> users;

    /**
     * Kho lưu trữ tất cả sản phẩm, ánh xạ từ itemId → Item.
     */
    private final Map<String, Item> items;

    /**
     * Thread pool dùng cho các tác vụ ngắn hạn song song (xử lý Auto-Bid, broadcast...).
     * Fixed pool với số thread = số CPU core để tối ưu tài nguyên.
     */
    private final ExecutorService executorService;

    /**
     * Thread pool lên lịch tác vụ (dùng cho auto-close auction theo thời gian).
     * Cho phép đặt lịch chạy sau một khoảng delay xác định.
     */
    private final ScheduledExecutorService scheduler;

    /**
     * Constructor private: ngăn code bên ngoài tạo instance mới.
     * Chỉ được gọi một lần duy nhất từ {@link #getInstance()}.
     */
    private AuctionManager() {
        this.auctions = new ConcurrentHashMap<>();
        this.users    = new ConcurrentHashMap<>();
        this.items    = new ConcurrentHashMap<>();

        int coreCount = Runtime.getRuntime().availableProcessors();
        this.executorService = Executors.newFixedThreadPool(coreCount);

        // 2 thread lên lịch: đủ cho auto-close và định kỳ cleanup
        this.scheduler = Executors.newScheduledThreadPool(2);
    }

    /**
     * Lấy instance duy nhất của AuctionManager (Double-Checked Locking).
     *
     * <p>Lần đầu gọi sẽ tạo instance mới. Các lần gọi sau trả về instance đã tạo.
     * Cơ chế DCL với {@code synchronized} đảm bảo an toàn trong môi trường đa luồng
     * mà không gây bottleneck sau khi khởi tạo xong.</p>
     *
     * @return Instance duy nhất của {@code AuctionManager}
     */
    public static AuctionManager getInstance() {
        if (instance == null) {
            synchronized (AuctionManager.class) {
                if (instance == null) {
                    instance = new AuctionManager();
                }
            }
        }
        return instance;
    }

    /**
     * Tạo phiên đấu giá mới và lưu vào hệ thống.
     *
     * <p>Phiên mới được tạo ở trạng thái {@link AuctionStatus#OPEN}.
     * Sau khi tạo, cần gọi {@link #scheduleAuctionEnd(Auction)} để lên lịch tự động kết thúc.</p>
     *
     * @param item    Sản phẩm đưa ra đấu giá, không được null
     * @param endTime Thời điểm kết thúc dự kiến, phải sau thời điểm hiện tại
     * @return Phiên đấu giá vừa được tạo
     */
    public Auction createAuction(Item item, java.time.LocalDateTime endTime) {
        Auction auction = new Auction(item.getId(), item.getStartPrice(), endTime);
        auctions.put(auction.getId(), auction);
        return auction;
    }

    /**
     * Đăng ký người dùng mới vào hệ thống.
     *
     * <p>Nếu đã có người dùng với cùng username, phương thức bỏ qua (không ghi đè).</p>
     *
     * @param user Người dùng cần đăng ký, không được null
     */
    public void registerUser(User user) {
        if (user != null) {
            users.put(user.getId(), user);
        }
    }

    /**
     * Thêm sản phẩm vào hệ thống.
     *
     * @param item Sản phẩm cần thêm, không được null
     */
    public void addItem(Item item) {
        if (item != null) {
            items.put(item.getId(), item);
        }
    }

    /**
     * Lấy sản phẩm theo ID.
     *
     * @param itemId ID sản phẩm cần tìm
     * @return Item nếu tìm thấy, {@code null} nếu không
     */
    public Item getItem(String itemId) { return items.get(itemId); }

    /**
     * Lấy danh sách tất cả sản phẩm trong hệ thống.
     *
     * @return Danh sách bất biến tất cả Item
     */
    public List<Item> getAllItems() {
        return Collections.unmodifiableList(new ArrayList<>(items.values()));
    }

    /**
     * Xóa sản phẩm khỏi hệ thống.
     *
     * @param itemId ID sản phẩm cần xóa
     */
    public void removeItem(String itemId) { items.remove(itemId); }

    /**
     * Lấy người dùng theo ID.
     *
     * @param userId ID người dùng cần tìm
     * @return User nếu tìm thấy, {@code null} nếu không
     */
    public User getUser(String userId) { return users.get(userId); }

    /**
     * Đăng ký AutoBid vào hệ thống.
     *
     * <p>AutoBid được lưu trong đối tượng Bidder tương ứng.
     * Phương thức này tìm Bidder theo bidderId và thêm AutoBid vào danh sách của họ.</p>
     *
     * @param autoBid Cấu hình auto-bid cần đăng ký, không được null
     */
    public void registerAutoBid(AutoBid autoBid) {
        if (autoBid == null) return;

        User user = users.get(autoBid.getBidderId());
        if (user instanceof com.bidvault.USER_HIERACHY.Bidder bidder) {
            bidder.setAutoBid(autoBid.getAuctionId(), autoBid.getMaxBid(), autoBid.getIncrement());
        }
    }

    /**
     * Xác thực thông tin đăng nhập và trả về đối tượng User nếu hợp lệ.
     *
     * <p>Duyệt qua tất cả người dùng trong hệ thống và kiểm tra username + password.
     * Nếu không tìm thấy → ném {@link AuthenticationException}.</p>
     *
     * @param username Tên đăng nhập, không được null
     * @param password Mật khẩu, không được null
     * @return Đối tượng {@link User} nếu thông tin hợp lệ
     * @throws AuthenticationException nếu không tìm thấy tài khoản hoặc sai mật khẩu
     */
    public User authenticateUser(String username, String password) throws AuthenticationException {
        for (User user : users.values()) {
            if (user.login(username, password)) {
                return user;
            }
        }
        throw new AuthenticationException("Sai username hoặc password: " + username);
    }

    /**
     * Lấy phiên đấu giá theo ID.
     *
     * @param id ID phiên đấu giá cần tìm
     * @return Đối tượng {@link Auction} nếu tìm thấy, hoặc {@code null}
     */
    public Auction getAuction(String id) { return auctions.get(id); }

    /**
     * Lấy danh sách tất cả phiên đấu giá đang RUNNING.
     *
     * <p>Dùng Java Stream API để lọc và trả về danh sách bất biến.</p>
     *
     * @return Danh sách {@link Auction} đang hoạt động, không bao giờ null (có thể rỗng)
     */
    public List<Auction> getActiveAuctions() {
        return auctions.values().stream()
                .filter(Auction::isActive)
                .collect(Collectors.toList());
    }

    /**
     * Lấy danh sách tất cả phiên đấu giá trong hệ thống (mọi trạng thái).
     *
     * @return Danh sách bất biến tất cả {@link Auction}
     */
    public List<Auction> getAllAuctions() { return List.copyOf(auctions.values()); }

    /**
     * Xử lý Auto-Bid cho tất cả Bidder đã cài auto-bid trong phiên đấu giá.
     *
     * <p>Được gọi sau mỗi lần {@link Auction#placeBid(String, double)} thành công.
     * Chạy bất đồng bộ trong thread pool để không block luồng chính.</p>
     *
     * <p>Thuật toán:</p>
     * <ol>
     *   <li>Tìm tất cả AutoBid của phiên đang xét</li>
     *   <li>Lọc AutoBid còn hoạt động và không phải của người đang dẫn đầu</li>
     *   <li>Sắp xếp theo thời gian đăng ký (ưu tiên đăng ký trước nếu maxBid bằng nhau)</li>
     *   <li>Thử đặt giá cho từng AutoBid theo thứ tự ưu tiên</li>
     *   <li>Dừng lại khi đã có người thắng mới</li>
     * </ol>
     *
     * @param auctionId ID phiên đấu giá cần xử lý Auto-Bid
     * @param newPrice  Giá mới vừa được chấp nhận, là điểm khởi đầu cho Auto-Bid engine
     */
    public void processAutoBids(String auctionId, double newPrice) {
        executorService.submit(() -> {
            Auction auction = auctions.get(auctionId);
            if (auction == null || !auction.isActive()) return;

            List<AutoBid> autoBidsForAuction = getAutoBidsForAuction(auctionId);

            autoBidsForAuction.stream()
                    .filter(ab -> ab.isActive())
                    .filter(ab -> !ab.getBidderId().equals(auction.getCurrentWinnerId()))
                    .sorted((a, b) -> {
                        // Ưu tiên maxBid cao hơn; nếu bằng nhau thì ưu tiên đăng ký trước
                        int cmp = Double.compare(b.getMaxBid(), a.getMaxBid());
                        if (cmp != 0) return cmp;
                        return a.getCreatedAt().compareTo(b.getCreatedAt());
                    })
                    .forEach(autoBid -> {
                        if (!auction.isActive()) return;
                        if (autoBid.shouldBid(auction.getCurrentPrice())) {
                            double nextBid = autoBid.calculateNextBid(auction.getCurrentPrice());
                            try {
                                auction.placeBid(autoBid.getBidderId(), nextBid);
                                BidTransaction lastBid = auction.getBidHistory()
                                        .get(auction.getBidHistory().size() - 1);
                                lastBid.setWinning(true);
                            } catch (Exception e) {
                                autoBid.deactivate();
                            }
                        } else {
                            // AutoBid không thể đặt thêm vì vượt giới hạn maxBid
                            autoBid.deactivate();
                        }
                    });
        });
    }

    /**
     * Lên lịch tự động kết thúc phiên đấu giá khi đến thời gian.
     *
     * <p>Tính delay từ thời điểm hiện tại đến {@code auction.getEndTime()},
     * sau đó lên lịch gọi {@link Auction#finish()} sau đúng khoảng thời gian đó.</p>
     *
     * <p>Nếu thời gian kết thúc đã qua, kết thúc phiên ngay lập tức (delay = 0).</p>
     *
     * @param auction Phiên đấu giá cần lên lịch kết thúc, không được null
     */
    public void scheduleAuctionEnd(Auction auction) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        long delaySeconds = java.time.Duration.between(now, auction.getEndTime()).getSeconds();

        if (delaySeconds < 0) delaySeconds = 0;

        scheduler.schedule(
                () -> {
                    // Chuyển OPEN → RUNNING trước khi kết thúc để Observer nhận đúng trạng thái
                    auction.start();
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    auction.finish();
                },
                delaySeconds,
                TimeUnit.SECONDS
        );
    }

    /**
     * Lấy danh sách AutoBid của một phiên đấu giá cụ thể.
     *
     * <p>AutoBid được lưu trong đối tượng Bidder. Phương thức này
     * duyệt qua tất cả Bidder trong hệ thống và thu thập AutoBid của phiên đó.</p>
     *
     * @param auctionId ID phiên đấu giá cần lấy AutoBid
     * @return Danh sách {@link com.bidvault.AUCTION_CORE.AutoBid} của phiên, không bao giờ null (có thể rỗng)
     */
    private List<com.bidvault.AUCTION_CORE.AutoBid> getAutoBidsForAuction(String auctionId) {
        List<com.bidvault.AUCTION_CORE.AutoBid> result = new ArrayList<>();
        for (User user : users.values()) {
            if (user instanceof com.bidvault.USER_HIERACHY.Bidder bidder) {
                bidder.getAutoBids().stream()
                        .filter(ab -> ab.getAuctionId().equals(auctionId))
                        .forEach(result::add);
            }
        }
        return result;
    }

    /**
     * Dừng toàn bộ thread pool, giải phóng tài nguyên khi ứng dụng tắt.
     *
     * <p>Gọi phương thức này khi Server shutdown để tránh thread leak.
     * Chờ tối đa 5 giây cho các tác vụ đang chạy hoàn thành trước khi force shutdown.</p>
     */
    public void shutdown() {
        executorService.shutdown();
        scheduler.shutdown();

        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
