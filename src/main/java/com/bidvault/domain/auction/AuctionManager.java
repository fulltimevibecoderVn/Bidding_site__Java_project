package com.bidvault.domain.auction;

import com.bidvault.exception.AuthenticationException;
import com.bidvault.domain.user.User;
import com.bidvault.domain.item.Item;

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
 * Lớp quản lý trung tâm toàn bộ hệ thống đấu giá (Singleton Pattern).
 *
 * <p><b>Design Pattern — Singleton:</b> Chỉ tồn tại duy nhất 1 instance
 * trong suốt vòng đời ứng dụng. Đảm bảo tất cả các component đều chia sẻ
 * cùng một trạng thái (danh sách auction, user, item).</p>
 *
 * <p><b>Thread Safety:</b> Dùng {@code ConcurrentHashMap} cho các map lưu trữ
 * và {@code ExecutorService} để xử lý Auto-Bid song song mà không block main thread.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 * @see AutoBid
 */
public class AuctionManager {

    /**
     * Instance duy nhất của AuctionManager.
     * {@code volatile} đảm bảo Double-Checked Locking hoạt động đúng trên multi-core:
     * ngăn CPU reorder lệnh gán trước khi constructor hoàn tất.
     */
    private static volatile AuctionManager instance;

    /**
     * Map lưu tất cả phiên đấu giá theo ID.
     * Key = auctionId (UUID), Value = đối tượng Auction.
     * {@code ConcurrentHashMap} cho phép nhiều thread đọc/ghi đồng thời an toàn.
     */
    private final Map<String, Auction> auctions;

    /**
     * Map lưu tất cả người dùng theo ID.
     * Key = userId (UUID), Value = đối tượng User (Bidder/Seller/Admin).
     */
    private final Map<String, User> users;

    /**
     * Map lưu tất cả sản phẩm theo ID.
     * Key = itemId (UUID), Value = đối tượng Item (Electronics/Art/Vehicle).
     */
    private final Map<String, Item> items;

    /**
     * Thread pool dùng cho xử lý Auto-Bid bất đồng bộ.
     * Kích thước = số core CPU — tận dụng tối đa phần cứng.
     * Mỗi khi có bid mới, một task Auto-Bid được submit vào pool này.
     */
    private final ExecutorService executorService;

    /**
     * Scheduler dùng để lên lịch tự động kết thúc phiên đấu giá sau X giây.
     * Có 2 thread nền để xử lý nhiều phiên hết giờ đồng thời.
     */
    private final ScheduledExecutorService scheduler;

    /**
     * Constructor private — ngăn tạo instance từ bên ngoài (Singleton Pattern).
     * Khởi tạo tất cả các Map và thread pool.
     */
    private AuctionManager() {
        // Khởi tạo 3 ConcurrentHashMap để lưu dữ liệu in-memory thread-safe
        this.auctions = new ConcurrentHashMap<>();
        this.users    = new ConcurrentHashMap<>();
        this.items    = new ConcurrentHashMap<>();

        // Lấy số core CPU để tạo thread pool phù hợp với phần cứng
        int coreCount = Runtime.getRuntime().availableProcessors();
        // Thread pool cố định — xử lý Auto-Bid song song không block main thread
        this.executorService = Executors.newFixedThreadPool(coreCount);
        // Scheduler 2 thread — đủ để xử lý nhiều phiên hết giờ đồng thời
        this.scheduler = Executors.newScheduledThreadPool(2);
    }

    /**
     * Lấy instance duy nhất của AuctionManager (Double-Checked Locking).
     *
     * <p><b>Double-Checked Locking:</b>
     * <ol>
     *   <li>Kiểm tra null lần đầu KHÔNG synchronized → nhanh, tránh lock mỗi lần gọi</li>
     *   <li>Nếu null → vào khối synchronized → kiểm tra lại → tạo nếu vẫn null</li>
     * </ol>
     * Kết hợp {@code volatile} ngăn CPU reorder → thread-safe hoàn toàn.</p>
     *
     * @return Instance duy nhất của {@code AuctionManager}
     */
    public static AuctionManager getInstance() {
        if (instance == null) {                          // Lần kiểm tra thứ nhất — không lock (nhanh)
            synchronized (AuctionManager.class) {        // Khóa class để tránh race condition
                if (instance == null) {                  // Lần kiểm tra thứ hai — bên trong lock (an toàn)
                    instance = new AuctionManager();     // Tạo instance duy nhất
                }
            }
        }
        return instance; // Trả về instance đã tồn tại hoặc vừa tạo
    }

    /**
     * Tạo phiên đấu giá mới từ một sản phẩm và thời gian kết thúc.
     *
     * <p>Auction mới được lưu ngay vào map {@code auctions} để có thể
     * truy cập bởi các thread khác (Auto-Bid, Scheduler).</p>
     *
     * @param item    Sản phẩm sẽ đem ra đấu giá — không được null
     * @param endTime Thời điểm kết thúc phiên — phải sau thời điểm hiện tại
     * @return Đối tượng {@link Auction} vừa được tạo
     */
    public Auction createAuction(Item item, java.time.LocalDateTime endTime) {
        // Tạo Auction mới với itemId, giá khởi điểm và giờ kết thúc từ sản phẩm
        Auction auction = new Auction(item.getId(), item.getStartPrice(), endTime);
        // Lưu vào map theo ID để tìm kiếm O(1) sau này
        auctions.put(auction.getId(), auction);
        return auction; // Trả về auction vừa tạo để caller dùng tiếp (lưu DB, lên lịch...)
    }

    /**
     * Đăng ký User vào hệ thống để AuctionManager biết và có thể xác thực.
     *
     * @param user Đối tượng User cần đăng ký — nếu null thì bỏ qua (tránh NullPointerException)
     */
    public void registerUser(User user) {
        if (user != null) {                       // Kiểm tra null trước khi thao tác
            users.put(user.getId(), user);        // Lưu vào map theo UUID của user
        }
    }

    /**
     * Thêm sản phẩm vào danh sách quản lý của hệ thống.
     *
     * @param item Sản phẩm cần thêm — nếu null thì bỏ qua
     */
    public void addItem(Item item) {
        if (item != null) {                       // Bảo vệ tránh null được thêm vào map
            items.put(item.getId(), item);        // Lưu vào map theo UUID của item
        }
    }

    /**
     * Tìm sản phẩm theo ID.
     *
     * @param itemId UUID của sản phẩm cần tìm
     * @return Đối tượng {@link Item} hoặc {@code null} nếu không tìm thấy
     */
    public Item getItem(String itemId) { return items.get(itemId); } // ConcurrentHashMap.get() thread-safe

    /**
     * Lấy danh sách tất cả sản phẩm dưới dạng read-only.
     *
     * <p>Trả về {@code Collections.unmodifiableList} để tránh caller
     * thay đổi trực tiếp danh sách nội bộ từ bên ngoài.</p>
     *
     * @return Danh sách bất biến (unmodifiable) của tất cả sản phẩm
     */
    public List<Item> getAllItems() {
        // Tạo copy ArrayList từ ConcurrentHashMap.values() rồi bọc bằng unmodifiable
        return Collections.unmodifiableList(new ArrayList<>(items.values()));
    }

    /**
     * Xóa sản phẩm khỏi danh sách quản lý theo ID.
     *
     * @param itemId UUID của sản phẩm cần xóa
     */
    public void removeItem(String itemId) { items.remove(itemId); } // remove() thread-safe trên ConcurrentHashMap

    /**
     * Tìm User theo ID.
     *
     * @param userId UUID của User cần tìm
     * @return Đối tượng {@link User} hoặc {@code null} nếu không tìm thấy
     */
    public User getUser(String userId) { return users.get(userId); }

    /**
     * Đăng ký cấu hình Auto-Bid cho một Bidder trong một phiên đấu giá.
     *
     * <p>Tìm User theo bidderId → ép kiểu sang {@link com.bidvault.domain.user.Bidder} →
     * gọi {@code setAutoBid()} để lưu cấu hình. Nếu user không phải Bidder, bỏ qua.</p>
     *
     * @param autoBid Cấu hình Auto-Bid cần đăng ký — nếu null thì bỏ qua
     */
    public void registerAutoBid(AutoBid autoBid) {
        if (autoBid == null) return; // Bảo vệ null — không xử lý nếu autoBid không tồn tại

        // Tìm User theo bidderId trong map — có thể trả null nếu chưa đăng ký
        User user = users.get(autoBid.getBidderId());
        // Pattern matching instanceof (Java 16+) — ép kiểu an toàn sang Bidder
        if (user instanceof com.bidvault.domain.user.Bidder bidder) {
            // Gọi setAutoBid() trên Bidder để lưu maxBid và increment cho phiên này
            bidder.setAutoBid(autoBid.getAuctionId(), autoBid.getMaxBid(), autoBid.getIncrement());
        }
        // Nếu user là Seller hoặc Admin → không có Auto-Bid → bỏ qua
    }

    /**
     * Xác thực đăng nhập bằng cách duyệt toàn bộ danh sách user.
     *
     * <p><b>Lưu ý hiệu năng:</b> Duyệt O(n) — không phù hợp khi có nhiều user.
     * Trong thực tế nên dùng {@code UserRepository.login()} tìm theo username trong DB.</p>
     *
     * @param username Tên đăng nhập cần kiểm tra
     * @param password Mật khẩu cần kiểm tra (đã hash hoặc plain tùy context)
     * @return Đối tượng {@link User} nếu đăng nhập thành công
     * @throws AuthenticationException nếu không tìm thấy user khớp
     */
    public User authenticateUser(String username, String password) throws AuthenticationException {
        // Duyệt tất cả user trong map để tìm người có username và password khớp
        for (User user : users.values()) {
            if (user.login(username, password)) { // login() kiểm tra cả username lẫn password
                return user;                      // Tìm thấy → trả về user đã đăng nhập
            }
        }
        // Không tìm thấy user nào khớp → ném ngoại lệ xác thực thất bại
        throw new AuthenticationException("Sai username hoặc password: " + username);
    }

    /**
     * Tìm phiên đấu giá theo ID.
     *
     * @param id UUID của phiên đấu giá cần tìm
     * @return Đối tượng {@link Auction} hoặc {@code null} nếu không tìm thấy
     */
    public Auction getAuction(String id) { return auctions.get(id); }

    /**
     * Lấy danh sách các phiên đấu giá đang hoạt động (RUNNING).
     *
     * <p>Dùng Stream API để lọc phiên theo trạng thái {@code isActive()} —
     * tức trạng thái RUNNING. Phiên OPEN, FINISHED, CANCELED không được trả về.</p>
     *
     * @return Danh sách các phiên đang RUNNING
     */
    public List<Auction> getActiveAuctions() {
        return auctions.values().stream()
                .filter(Auction::isActive)          // Chỉ giữ các phiên đang RUNNING
                .collect(Collectors.toList());       // Gom vào List mới để trả về
    }

    /**
     * Lấy toàn bộ danh sách phiên đấu giá (tất cả trạng thái).
     *
     * @return Danh sách bất biến của tất cả phiên (OPEN, RUNNING, FINISHED, CANCELED)
     */
    public List<Auction> getAllAuctions() { return List.copyOf(auctions.values()); } // copyOf() = unmodifiable + copy

    /**
     * Xử lý Auto-Bid bất đồng bộ sau khi có bid mới trong một phiên.
     *
     * <p>Được gọi ngay sau khi {@link Auction#placeBid(String, double)} thành công.
     * Submit task vào {@code executorService} để không block luồng chính.</p>
     *
     * <p><b>Thuật toán:</b>
     * <ol>
     *   <li>Lấy tất cả AutoBid đang active trong phiên.</li>
     *   <li>Bỏ qua Bidder đang dẫn đầu (không cần bid thêm).</li>
     *   <li>Sắp xếp theo maxBid giảm dần → người có maxBid cao nhất bid trước.</li>
     *   <li>Nếu hòa maxBid → ai đặt AutoBid trước (createdAt) → bid trước.</li>
     *   <li>Mỗi AutoBid: nếu shouldBid() → tính nextBid → placeBid().</li>
     * </ol>
     * </p>
     *
     * @param auctionId ID phiên vừa nhận bid mới
     * @param newPrice  Giá mới vừa được chấp nhận — dùng để kiểm tra Auto-Bid có nên bid không
     */
    public void processAutoBids(String auctionId, double newPrice) {
        // Submit task bất đồng bộ vào thread pool — không block luồng gọi
        executorService.submit(() -> {
            Auction auction = auctions.get(auctionId); // Lấy phiên từ map (thread-safe)
            if (auction == null || !auction.isActive()) return; // Phiên không tồn tại hoặc đã đóng → bỏ qua

            // Lấy danh sách tất cả AutoBid đang active trong phiên này
            List<AutoBid> autoBidsForAuction = getAutoBidsForAuction(auctionId);

            autoBidsForAuction.stream()
                    .filter(ab -> ab.isActive())                       // Chỉ xét AutoBid còn active
                    .filter(ab -> !ab.getBidderId().equals(auction.getCurrentWinnerId())) // Bỏ qua người đang dẫn đầu
                    .sorted((a, b) -> {
                        // Sắp xếp theo maxBid giảm dần (người trả cao nhất bid trước)
                        int cmp = Double.compare(b.getMaxBid(), a.getMaxBid());
                        if (cmp != 0) return cmp;
                        // Nếu maxBid bằng nhau → người đặt Auto-Bid trước có ưu tiên
                        return a.getCreatedAt().compareTo(b.getCreatedAt());
                    })
                    .forEach(autoBid -> {
                        if (!auction.isActive()) return; // Re-check: phiên có thể đã đóng trong lúc xử lý
                        if (autoBid.shouldBid(auction.getCurrentPrice())) {
                            // Tính giá bid tiếp theo = currentPrice + increment (nếu <= maxBid)
                            double nextBid = autoBid.calculateNextBid(auction.getCurrentPrice());
                            try {
                                auction.placeBid(autoBid.getBidderId(), nextBid); // Đặt giá tự động
                                // Đánh dấu bid này là winning bid trong lịch sử
                                BidTransaction lastBid = auction.getBidHistory()
                                        .get(auction.getBidHistory().size() - 1);
                                lastBid.setWinning(true); // Bid cuối vừa đặt = đang dẫn đầu
                            } catch (Exception e) {
                                autoBid.deactivate(); // Nếu lỗi (vượt maxBid, phiên đóng...) → tắt AutoBid
                            }
                        } else {
                            autoBid.deactivate(); // AutoBid không còn khả năng bid (newPrice > maxBid)
                        }
                    });
        });
    }

    /**
     * Lên lịch tự động kết thúc phiên đấu giá sau khi hết thời gian.
     *
     * <p>Tính số giây còn lại đến {@code auction.getEndTime()}, rồi dùng
     * {@link ScheduledExecutorService#schedule(Runnable, long, TimeUnit)} để
     * chạy task kết thúc phiên đúng giờ.</p>
     *
     * <p><b>Lưu ý:</b> Nếu endTime đã qua (delaySeconds < 0), kết thúc ngay (delay = 0).</p>
     *
     * @param auction Phiên đấu giá cần lên lịch kết thúc
     */
    public void scheduleAuctionEnd(Auction auction) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now(); // Thời điểm hiện tại
        // Tính số giây từ bây giờ đến thời điểm kết thúc phiên
        long delaySeconds = java.time.Duration.between(now, auction.getEndTime()).getSeconds();

        if (delaySeconds < 0) delaySeconds = 0; // Đảm bảo không delay âm (phiên đã hết giờ)

        // Lên lịch task chạy sau delaySeconds giây
        scheduler.schedule(
                () -> {
                    auction.start(); // Chuyển trạng thái sang RUNNING (nếu chưa start)
                    try {
                        Thread.sleep(1000); // Chờ 1 giây để đảm bảo tất cả bid cuối được xử lý
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt(); // Restore interrupted flag — best practice
                    }
                    auction.finish(); // Kết thúc phiên → chuyển sang FINISHED, xác định người thắng
                },
                delaySeconds,    // Delay trước khi chạy task
                TimeUnit.SECONDS // Đơn vị thời gian delay
        );
    }

    /**
     * Lấy tất cả AutoBid đang active trong một phiên từ danh sách user.
     *
     * <p>Duyệt qua tất cả user, chỉ lấy Bidder (instanceof check),
     * rồi lọc AutoBid thuộc phiên {@code auctionId}.</p>
     *
     * @param auctionId ID phiên đấu giá cần lọc AutoBid
     * @return Danh sách AutoBid trong phiên — có thể rỗng nếu không có AutoBid nào
     */
    private List<AutoBid> getAutoBidsForAuction(String auctionId) {
        List<AutoBid> result = new ArrayList<>(); // Danh sách kết quả khởi tạo rỗng
        for (User user : users.values()) {        // Duyệt tất cả user trong hệ thống
            // Pattern matching: chỉ xử lý Bidder (Seller và Admin không có AutoBid)
            if (user instanceof com.bidvault.domain.user.Bidder bidder) {
                bidder.getAutoBids().stream()
                        .filter(ab -> ab.getAuctionId().equals(auctionId)) // Lọc theo phiên
                        .forEach(result::add);  // Thêm vào danh sách kết quả
            }
        }
        return result; // Trả về danh sách AutoBid cho phiên đã cho
    }

    /**
     * Dừng tất cả thread pool khi ứng dụng tắt.
     *
     * <p>Quy trình shutdown an toàn (Graceful Shutdown):
     * <ol>
     *   <li>Gọi {@code shutdown()} — không nhận task mới, hoàn tất task đang chạy.</li>
     *   <li>Chờ tối đa 5 giây.</li>
     *   <li>Nếu vẫn chưa xong → gọi {@code shutdownNow()} — cưỡng bức dừng.</li>
     * </ol>
     * Thực hiện tương tự cho cả {@code executorService} và {@code scheduler}.</p>
     */
    public void shutdown() {
        executorService.shutdown(); // Báo hiệu không nhận task mới — task đang chạy vẫn hoàn tất
        scheduler.shutdown();       // Tương tự cho scheduler

        try {
            // Chờ executorService hoàn tất trong 5 giây
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow(); // Quá 5 giây → buộc dừng tất cả task đang chờ
            }
            // Chờ scheduler hoàn tất trong 5 giây
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow(); // Quá 5 giây → buộc dừng tất cả task đã lên lịch
            }
        } catch (InterruptedException e) {
            // Thread bị interrupt trong lúc chờ → buộc dừng ngay
            executorService.shutdownNow();
            scheduler.shutdownNow();
            Thread.currentThread().interrupt(); // Restore interrupted flag — không nên nuốt interrupt
        }
    }
}
