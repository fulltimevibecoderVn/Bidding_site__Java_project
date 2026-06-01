package com.bidvault.service;

import com.bidvault.repository.AuctionRepository;
import com.bidvault.repository.AutoBidRepository;
import com.bidvault.repository.ItemRepository;
import com.bidvault.domain.item.Item;
import com.bidvault.dto.Auction;
import com.bidvault.dto.BidRecord;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tầng service xử lý toàn bộ nghiệp vụ đấu giá: truy vấn phiên, đặt giá thủ công,
 * điều phối auto-bid, tạo và kết thúc phiên.
 *
 * <p><b>Vai trò:</b> Trung gian giữa Controller và Repository.
 * Controller gọi AuctionService thay vì tự gọi SQL qua Repository.
 * Trả về DTO ({@link com.bidvault.dto.Auction}) thay vì domain object
 * để Controller không phụ thuộc vào logic nghiệp vụ.</p>
 *
 * <p><b>Singleton Pattern (Double-Checked Locking):</b>
 * Chỉ có 1 instance AuctionService trong toàn bộ ứng dụng.
 * Tất cả Controller và ClientHandler gọi {@code AuctionService.getInstance()}.</p>
 *
 * <p><b>auctionCache:</b> Map lưu domain Auction object theo ID.
 * Đảm bảo mọi thread (manual bid, auto-bid, scheduler) đều dùng chung
 * <b>cùng một object</b> → bidLock bên trong Auction mới có tác dụng ngăn race condition.
 * Nếu mỗi thread load riêng từ DB → mỗi người có lock riêng → mất thread safety!</p>
 *
 * <p><b>autoBidRunning:</b> Map theo dõi phiên nào đang có auto-bid thread chạy.
 * Tránh tình trạng nhiều manual bid đến liên tiếp → tạo nhiều auto-bid thread cho cùng phiên.</p>
 */
public class AuctionService {

    /**
     * Instance duy nhất của Singleton.
     * {@code volatile} bắt buộc cho Double-Checked Locking: ngăn CPU reorder
     * việc gán instance trước khi constructor hoàn tất.
     */
    private static volatile AuctionService instance;

    /** Repository thao tác với bảng auctions và bids trong DB. */
    private final AuctionRepository auctionRepo;

    /** Repository thao tác với bảng items trong DB. */
    private final ItemRepository    itemRepo;

    /** Repository thao tác với bảng users — dùng để resolve sellerName. */
    private final com.bidvault.repository.UserRepository userRepo;

    /** Repository thao tác với bảng auto_bids trong DB. */
    private final AutoBidRepository autoBidRepo = new AutoBidRepository();

    /**
     * Map theo dõi auction nào đang có auto-bid thread chạy.
     * Key: auctionId, Value: true (đang có thread).
     * {@code ConcurrentHashMap} vì nhiều thread đọc/ghi đồng thời.
     * {@code putIfAbsent} đảm bảo atomic check-and-set.
     */
    private final java.util.concurrent.ConcurrentHashMap<String, Boolean> autoBidRunning
            = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Cache domain object {@link com.bidvault.domain.auction.Auction} theo auctionId.
     *
     * <p><b>Tại sao cần cache này?</b>
     * Auction chứa bidLock (ReentrantLock). Lock chỉ có tác dụng nếu tất cả thread
     * dùng <b>cùng một instance</b>. Nếu mỗi thread load từ DB → họ có object khác nhau
     * → lock khác nhau → không ngăn được race condition.
     * Cache đảm bảo mọi thread đều thao tác trên 1 Auction object duy nhất.</p>
     *
     * {@code ConcurrentHashMap} vì nhiều thread có thể truy cập đồng thời.
     */
    private final ConcurrentHashMap<String, com.bidvault.domain.auction.Auction> auctionCache
            = new ConcurrentHashMap<>();

    /**
     * Constructor private — ngăn tạo từ bên ngoài (Singleton pattern).
     * Khởi tạo 3 repository cần thiết.
     */
    private AuctionService() {
        this.auctionRepo = new AuctionRepository();
        this.itemRepo    = new ItemRepository();
        this.userRepo    = new com.bidvault.repository.UserRepository();
    }

    /**
     * Trả về instance duy nhất theo Double-Checked Locking.
     * Thread-safe: 2 lần kiểm tra null tránh race condition khi khởi tạo lần đầu.
     *
     * @return instance singleton của AuctionService
     */
    public static AuctionService getInstance() {
        if (instance == null) {                        // Lần 1: không lock (nhanh)
            synchronized (AuctionService.class) {      // Lock khi cần tạo mới
                if (instance == null) {                // Lần 2: trong lock (an toàn)
                    instance = new AuctionService();
                }
            }
        }
        return instance;
    }

    // ════════════════════════════════════════════════════════════
    //  QUERY — các phương thức truy vấn dùng bởi Controller
    // ════════════════════════════════════════════════════════════

    /**
     * Lấy tối đa {@code n} phiên đang hoạt động (RUNNING hoặc OPEN)
     * để hiển thị trên Dashboard của Bidder.
     *
     * @param n số lượng phiên tối đa cần trả về
     * @return danh sách DTO phiên đang hoạt động (tối đa n phần tử)
     */
    public List<Auction> getLiveAuctions(int n) {
        List<Auction> result = new ArrayList<>();
        List<com.bidvault.domain.auction.Auction> active = auctionRepo.findActive(); // Load từ DB

        for (com.bidvault.domain.auction.Auction a : active) {
            if (result.size() >= n) break; // Đủ n phần tử → dừng
            Auction dto = buildDTO(a);     // Chuyển domain → DTO
            if (dto != null) result.add(dto); // null nếu item đã bị xóa
        }
        return result;
    }

    /**
     * Lấy tất cả phiên đấu giá (mọi trạng thái) để hiển thị trên trang AuctionList.
     * Dùng bởi AuctionListController và AdminAuctionsController.
     *
     * @return danh sách DTO tất cả phiên (mới nhất lên đầu)
     */
    public List<Auction> getAllAuctions() {
        List<Auction> result = new ArrayList<>();
        for (com.bidvault.domain.auction.Auction a : auctionRepo.findAll()) {
            Auction dto = buildDTO(a); // Chuyển từng domain → DTO
            if (dto != null) result.add(dto);
        }
        return result;
    }

    /**
     * Lấy thông tin một phiên đấu giá cụ thể theo ID.
     * Dùng khi Bidder click vào 1 phiên để xem chi tiết.
     *
     * @param auctionId ID phiên cần tra cứu
     * @return DTO của phiên, hoặc {@code null} nếu không tìm thấy
     */
    public Auction getAuctionById(String auctionId) {
        com.bidvault.domain.auction.Auction a = auctionRepo.findById(auctionId);
        return a != null ? buildDTO(a) : null; // null-safe chuyển sang DTO
    }

    /**
     * Lấy tối đa {@code n} lượt đặt giá gần nhất của một user.
     * Dùng cho màn hình Dashboard (Bidder xem lịch sử gần đây).
     *
     * @param userId ID của bidder cần truy vấn
     * @param n      số lượng bản ghi tối đa
     * @return danh sách {@link BidRecord} gần nhất (dto.BidRecord, không phải repo.BidRecord)
     */
    public List<BidRecord> getMyRecentBids(String userId, int n) {
        List<BidRecord> result = new ArrayList<>();
        // findBidsByUser trả về repo.BidRecord (inner class) — cần chuyển thành dto.BidRecord
        List<AuctionRepository.BidRecord> raw = auctionRepo.findBidsByUser(userId);

        for (AuctionRepository.BidRecord r : raw) {
            if (result.size() >= n) break; // Đủ n phần tử → dừng
            // Tạo dto.BidRecord từ repo.BidRecord (copy các fields sang DTO layer)
            result.add(new BidRecord(
                    r.auctionId,    // ID phiên
                    r.itemName,     // Tên sản phẩm
                    r.category,     // Danh mục
                    r.myBid,        // Số tiền đã đặt
                    r.currentPrice, // Giá cao nhất hiện tại
                    r.status,       // Trạng thái phiên
                    r.timestamp     // Khi nào đặt
            ));
        }
        return result;
    }

    /**
     * Đếm số phiên đấu giá mà user đã thắng.
     * Điều kiện thắng: phiên FINISHED/PAID VÀ giá của user = giá cao nhất.
     *
     * @param userId ID của bidder cần đếm
     * @return số phiên đã thắng
     */
    public int getWinCount(String userId) {
        return (int) auctionRepo.findBidsByUser(userId).stream()
                .filter(r -> "FINISHED".equals(r.status) || "PAID".equals(r.status)) // Phiên đã kết thúc
                .filter(r -> r.myBid >= r.currentPrice) // Giá của mình = giá cao nhất → thắng
                .count();
    }

    /**
     * Đếm số phiên RUNNING mà user đang có lượt đặt giá.
     * Dùng cho ProfileController (thống kê Bidder).
     *
     * @param userId ID của bidder cần đếm
     * @return số phiên đang active có bid của user
     */
    public int getActiveBidCount(String userId) {
        return (int) auctionRepo.findBidsByUser(userId).stream()
                .filter(r -> "RUNNING".equals(r.status)) // Chỉ tính phiên đang chạy
                .count();
    }

    /**
     * Số phiên trong watchlist của user.
     * TODO: chưa có bảng watchlist trong DB — hiện luôn trả về 0.
     *
     * @param userId ID của user
     * @return 0 (chưa triển khai)
     */
    public int getWatchlistCount(String userId) {
        return 0; // Placeholder — cần bảng watchlist trong DB để triển khai
    }

    // ════════════════════════════════════════════════════════════
    //  COMMAND — tạo phiên và đặt giá
    // ════════════════════════════════════════════════════════════

    /**
     * Tạo phiên đấu giá mới từ một item đã có trong DB, bắt đầu ngay lập tức.
     *
     * <p><b>Luồng:</b>
     * <pre>
     *   1. Load Item từ DB theo itemId
     *   2. Tính endTime = now + durationHours
     *   3. Tạo domain Auction object
     *   4. Gọi auction.start() → OPEN → RUNNING
     *   5. Lưu vào DB qua auctionRepo.save()
     *   6. Trả về DTO
     * </pre>
     * </p>
     *
     * @param itemId        ID sản phẩm cần đấu giá — phải tồn tại trong DB
     * @param durationHours thời lượng phiên (giờ) — endTime = now + duration
     * @return DTO của phiên vừa tạo, hoặc {@code null} nếu item không tồn tại / lỗi DB
     */
    public Auction createAuction(String itemId, int durationHours) {
        Item item = itemRepo.findById(itemId); // Load item để lấy startPrice
        if (item == null) {
            System.err.println("[AuctionService] Item not found: " + itemId);
            return null;
        }

        // Tính thời điểm kết thúc = hiện tại + số giờ chỉ định
        java.time.LocalDateTime endTime =
                java.time.LocalDateTime.now().plusHours(durationHours);

        // Tạo domain Auction — mặc định OPEN, currentPrice = startPrice
        com.bidvault.domain.auction.Auction auction =
                new com.bidvault.domain.auction.Auction(itemId, item.getStartPrice(), endTime);

        auction.start(); // OPEN → RUNNING: phiên tạo bằng overload này luôn bắt đầu ngay

        // Lưu vào DB
        com.bidvault.domain.auction.Auction saved = auctionRepo.save(auction);
        return saved != null ? buildDTO(saved) : null;
    }

    /**
     * Tạo phiên đấu giá với thời gian bắt đầu và kết thúc tùy chỉnh.
     * Dùng khi Seller lên lịch phiên qua ManageItemsController.showScheduleDialog().
     *
     * <p>Nếu startTime đã qua (hoặc = now) → start ngay (RUNNING).
     * Nếu startTime trong tương lai → giữ OPEN, AuctionScheduler sẽ start đúng giờ.</p>
     *
     * @param itemId    ID sản phẩm
     * @param startTime thời điểm bắt đầu phiên
     * @param endTime   thời điểm kết thúc phiên (phải sau startTime)
     * @return DTO của phiên vừa tạo, hoặc {@code null} nếu item không tồn tại / lỗi DB
     */
    public Auction createAuction(String itemId,
                                 java.time.LocalDateTime startTime,
                                 java.time.LocalDateTime endTime) {
        Item item = itemRepo.findById(itemId);
        if (item == null) {
            System.err.println("[AuctionService] Item not found: " + itemId);
            return null;
        }

        // Tạo domain Auction — mặc định OPEN
        com.bidvault.domain.auction.Auction auction =
                new com.bidvault.domain.auction.Auction(itemId, item.getStartPrice(), endTime);

        // Kiểm tra có cần start ngay không
        boolean startNow = !startTime.isAfter(java.time.LocalDateTime.now()); // startTime <= now
        if (startNow) auction.start(); // OPEN → RUNNING nếu đã đến giờ

        auction.setStartTime(startTime); // Lưu startTime tùy chỉnh vào object

        com.bidvault.domain.auction.Auction saved = auctionRepo.save(auction);
        return saved != null ? buildDTO(saved) : null;
    }

    /**
     * Lấy domain Auction từ cache; nếu chưa có thì load từ DB và cache lại.
     *
     * <p><b>computeIfAbsent:</b> Atomic operation — nếu key chưa có → gọi lambda để tạo value
     * và put vào map. Thread-safe với ConcurrentHashMap.</p>
     *
     * @param auctionId ID phiên cần lấy
     * @return domain Auction object từ cache (hoặc mới load từ DB)
     */
    private com.bidvault.domain.auction.Auction getOrLoadAuction(String auctionId) {
        // computeIfAbsent: chỉ load từ DB nếu chưa có trong cache
        return auctionCache.computeIfAbsent(auctionId, id -> auctionRepo.findById(id));
    }

    /**
     * Xóa phiên khỏi cache sau khi kết thúc hoặc hủy để tránh giữ object cũ.
     * Được gọi sau finishAuction() và cancelAuction().
     *
     * @param auctionId ID phiên cần xóa khỏi cache
     */
    public void evictFromCache(String auctionId) {
        auctionCache.remove(auctionId); // Giải phóng bộ nhớ, force load lại từ DB lần sau
    }

    /**
     * Luồng đặt giá thủ công (Manual Bid) — thread-safe.
     *
     * <p><b>Luồng xử lý:</b>
     * <pre>
     *   1. Lấy domain Auction từ cache (đảm bảo dùng chung object với bidLock)
     *   2. Gọi auction.placeBid() — trong bidLock, validate và ghi nhận bid
     *   3. Nếu thành công: saveBid vào DB + update auction trong DB
     *   4. Kích hoạt auto-bid engine cho các bidder đã đăng ký auto
     * </pre>
     * </p>
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt giá
     * @param amount    số tiền muốn đặt (VNĐ)
     * @return {@code true} nếu đặt giá thành công
     * @throws RuntimeException nếu phiên không tồn tại, đã đóng, hoặc giá không hợp lệ
     */
    public boolean placeBid(String auctionId, String bidderId, double amount) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId); // Từ cache

        if (auction == null) {
            throw new RuntimeException("Không tìm thấy phiên đấu giá");
        }

        try {
            // Gọi core business logic — trong bidLock, chỉ 1 thread vào được
            boolean ok = auction.placeBid(bidderId, amount);

            if (ok) {
                // Lưu bid vào DB (bảng bids + cập nhật current_price trong auctions)
                auctionRepo.saveBid(auctionId, bidderId, amount);
                // Cập nhật status, winner trong auctions table
                auctionRepo.update(auction);
                // Kích hoạt auto-bid engine — truyền cùng cached object để dùng chung bidLock
                processAutoBidsFromDb(auctionId, auction);
            }
            return ok;

        } catch (com.bidvault.exception.AuctionClosedException e) {
            throw new RuntimeException("Phiên đấu giá đã đóng");
        } catch (com.bidvault.exception.InvalidBidException e) {
            throw new RuntimeException(e.getMessage()); // Giữ nguyên message lỗi cho UI
        }
    }

    /**
     * Kết thúc phiên đấu giá: RUNNING → FINISHED, lưu DB, xóa cache.
     *
     * <p>Nếu phiên vẫn OPEN (chưa có bid nào hoặc Seller kết thúc sớm),
     * tự động start trước để đảm bảo luồng trạng thái đúng (phải qua RUNNING mới FINISH được).
     * Dùng bởi AuctionScheduler (auto-close) hoặc ManageItemsController (Seller kết thúc thủ công).</p>
     *
     * @param auctionId ID phiên cần kết thúc
     * @throws RuntimeException nếu phiên không tồn tại hoặc không thể kết thúc
     */
    public void finishAuction(String auctionId) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId);
        if (auction == null) throw new RuntimeException("Không tìm thấy phiên");

        com.bidvault.domain.auction.AuctionStatus status = auction.getStatus();

        // OPEN phải start trước mới finish được (theo finite state machine)
        if (status == com.bidvault.domain.auction.AuctionStatus.OPEN) {
            auction.start(); // OPEN → RUNNING
        }

        // Kiểm tra phiên có thể kết thúc không
        if (!auction.isActive()) throw new RuntimeException("Phiên không thể kết thúc ở trạng thái: " + auction.getStatus());

        auction.finish();         // RUNNING → FINISHED
        auctionRepo.update(auction); // Lưu trạng thái mới + winner vào DB
        evictFromCache(auctionId);   // Giải phóng object khỏi cache

        System.out.println("[AuctionService] Kết thúc phiên: " + auctionId
                + " | Winner: " + auction.getCurrentWinnerId()
                + " | Giá: " + auction.getCurrentPrice());
    }

    /**
     * Hủy phiên đấu giá: OPEN/RUNNING → CANCELED, lưu DB, xóa cache.
     * Không ghi nhận kết quả giao dịch — không có winner.
     *
     * @param auctionId ID phiên cần hủy
     * @throws RuntimeException nếu phiên không tồn tại hoặc đã FINISHED/PAID (không thể hủy)
     */
    public void cancelAuction(String auctionId) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId);
        if (auction == null) throw new RuntimeException("Không tìm thấy phiên");

        com.bidvault.domain.auction.AuctionStatus status = auction.getStatus();

        // Không thể hủy phiên đã hoàn tất hoặc đã thanh toán
        if (status == com.bidvault.domain.auction.AuctionStatus.FINISHED
                || status == com.bidvault.domain.auction.AuctionStatus.PAID) {
            throw new RuntimeException("Phiên đã hoàn tất, không thể hủy.");
        }

        auction.cancel(); // OPEN hoặc RUNNING → CANCELED
        auctionRepo.update(auction);
        evictFromCache(auctionId);
        System.out.println("[AuctionService] Hủy phiên: " + auctionId);
    }

    // ════════════════════════════════════════════════════════════
    //  AUTO-BID
    // ════════════════════════════════════════════════════════════

    /**
     * Lưu cấu hình auto-bid của một bidder vào DB.
     * Dùng UPSERT → tạo mới hoặc cập nhật nếu đã có.
     * Cấu hình tồn tại qua restart ứng dụng (DB persistent).
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt auto-bid
     * @param maxBid    giá tối đa chấp nhận đặt tự động
     * @param increment bước tăng giá mỗi lần auto-bid kích hoạt
     * @return {@code true} nếu lưu thành công
     */
    public boolean saveAutoBid(String auctionId, String bidderId,
                               double maxBid, double increment) {
        return autoBidRepo.save(auctionId, bidderId, maxBid, increment); // UPSERT vào DB
    }

    /**
     * Engine auto-bid: kích hoạt sau mỗi manual bid, tự động đặt giá cho các Bidder đã đăng ký.
     *
     * <p><b>Cơ chế an toàn:</b>
     * <ul>
     *   <li>{@code putIfAbsent}: atomic check — chỉ tạo thread mới nếu chưa có thread nào đang chạy</li>
     *   <li>Thread chạy trong vòng lặp while cho đến khi không còn auto-bid hợp lệ</li>
     *   <li>Trong finally: xóa flag để lần sau có thể tạo thread mới</li>
     * </ul>
     * </p>
     *
     * <p><b>Ưu tiên:</b> Sắp xếp theo maxBid DESC → bidder sẵn sàng trả cao hơn được xử lý trước.</p>
     *
     * @param auctionId ID phiên đấu giá
     * @param auction   domain object dùng chung từ cache (bidLock có hiệu lực)
     */
    private void processAutoBidsFromDb(String auctionId,
                                       com.bidvault.domain.auction.Auction auction) {
        // putIfAbsent: nếu đã có entry → trả về value cũ (Boolean.TRUE) → thread đang chạy → bỏ qua
        if (autoBidRunning.putIfAbsent(auctionId, Boolean.TRUE) != null) {
            System.out.println("[AutoBid] Thread đã đang chạy, bỏ qua tạo mới");
            return; // Có thread rồi → không tạo thêm
        }

        // Tạo daemon thread để không block JVM shutdown
        new Thread(() -> {
            try {
                System.out.println("[AutoBid] Thread khởi động cho: " + auctionId);

                boolean anyBid = true; // Cờ kiểm tra có bid nào trong vòng lặp này không
                while (anyBid && auction.isActive()) {
                    anyBid = false; // Reset cờ đầu mỗi vòng

                    // Nhường CPU cho manual bid thread nếu đang chờ bidLock
                    try { Thread.sleep(100); } catch (InterruptedException ie) { break; }

                    // Load danh sách auto-bid active từ DB (để lấy cấu hình mới nhất)
                    List<AutoBidRepository.AutoBidRecord> records =
                            autoBidRepo.findActiveByAuction(auctionId);

                    if (records.isEmpty()) break; // Không có auto-bid nào → kết thúc vòng lặp

                    // Sắp xếp: maxBid cao hơn → ưu tiên xử lý trước (trả nhiều hơn → thắng thế)
                    records.sort((a, b) -> Double.compare(b.maxBid(), a.maxBid()));

                    String currentWinner = auction.getCurrentWinnerId();
                    System.out.println("[AutoBid] Xử lý " + records.size()
                            + " records, winner hiện tại: " + currentWinner);

                    for (AutoBidRepository.AutoBidRecord ab : records) {
                        if (!auction.isActive()) break; // Phiên đã đóng → dừng

                        // Người đang dẫn đầu không cần auto-bid thêm (đã thắng rồi)
                        if (ab.bidderId().equals(auction.getCurrentWinnerId())) {
                            continue; // Bỏ qua, thử bidder tiếp theo
                        }

                        // Tính giá sẽ đặt: giá hiện tại + bước tăng
                        double nextBid = auction.getCurrentPrice() + ab.increment();
                        System.out.println("[AutoBid] " + ab.bidderId()
                                + " thử đặt " + nextBid + " / max=" + ab.maxBid());

                        if (nextBid > ab.maxBid()) {
                            // Vượt ngưỡng tối đa → deactivate auto-bid, thông báo cho bidder
                            autoBidRepo.deactivate(auctionId, ab.bidderId());
                            System.out.println("[AutoBid] Vượt maxBid, dừng: " + ab.bidderId());
                            continue; // Thử bidder tiếp theo
                        }

                        try {
                            // Đặt giá qua domain Auction (trong bidLock — thread-safe)
                            boolean ok = auction.placeBid(ab.bidderId(), nextBid);
                            if (ok) {
                                // Bid thành công → lưu vào DB
                                auctionRepo.saveBid(auctionId, ab.bidderId(), nextBid);
                                auctionRepo.update(auction);
                                System.out.println("[AutoBid] ✓ " + ab.bidderId()
                                        + " → " + nextBid);
                                anyBid = true; // Có bid → tiếp tục vòng lặp để kiểm tra lại

                                // Delay nhỏ tránh spam bid liên tiếp
                                try { Thread.sleep(150); } catch (InterruptedException ie) { break; }

                                break; // Quay lại while để reload danh sách và kiểm tra lại tất cả
                            }
                        } catch (com.bidvault.exception.InvalidBidException e) {
                            // Giá không hợp lệ (ví dụ: ai vừa bid cao hơn trong khoảng 100ms)
                            System.out.println("[AutoBid] InvalidBid " + ab.bidderId()
                                    + ": " + e.getMessage());
                            // Không deactivate — thử lại ở vòng while tiếp theo
                        } catch (com.bidvault.exception.AuctionClosedException e) {
                            System.out.println("[AutoBid] Phiên đã đóng, dừng.");
                            return; // Phiên đóng → kết thúc thread ngay
                        } catch (Exception e) {
                            System.err.println("[AutoBid] Lỗi: " + e.getMessage());
                            autoBidRepo.deactivate(auctionId, ab.bidderId()); // Deactivate khi lỗi không xác định
                        }
                    }
                }
                System.out.println("[AutoBid] Thread kết thúc cho: " + auctionId);

            } finally {
                // Luôn xóa flag trong finally — kể cả khi có exception
                // Đảm bảo lần sau có bid mới vẫn có thể tạo thread mới
                autoBidRunning.remove(auctionId);
            }
        }, "auto-bid-" + auctionId).start(); // Đặt tên thread để debug dễ hơn
    }

    // ════════════════════════════════════════════════════════════
    //  INTERNAL — chuyển đổi domain → DTO
    // ════════════════════════════════════════════════════════════

    /**
     * Tra cứu tên hiển thị của seller từ DB.
     * Ưu tiên: fullName → username → sellerId (fallback cuối).
     *
     * @param sellerId ID của seller cần lấy tên
     * @return tên hiển thị, hoặc "—" nếu sellerId null
     */
    private String resolveSellerName(String sellerId) {
        if (sellerId == null) return "—"; // Không có seller
        try {
            com.bidvault.domain.user.User seller = userRepo.findById(sellerId); // Load từ DB
            if (seller != null) {
                String name = seller.getFullName();
                // Ưu tiên fullName, fallback về username nếu fullName rỗng
                return (name != null && !name.isBlank()) ? name : seller.getUsername();
            }
        } catch (Exception ignored) {}
        return sellerId; // Cuối cùng dùng sellerId nếu không load được user
    }

    /**
     * Chuyển domain object {@link com.bidvault.domain.auction.Auction} + {@link Item}
     * thành DTO ({@link com.bidvault.dto.Auction}) để Controller/UI sử dụng.
     *
     * <p><b>Tại sao cần DTO?</b>
     * Domain Auction chỉ có itemId. Controller cần itemName, category, sellerName...
     * DTO gộp tất cả vào 1 object tiện lợi cho UI binding.</p>
     *
     * @param a domain object phiên đấu giá (từ DB hoặc cache)
     * @return DTO tương ứng, hoặc {@code null} nếu item liên kết đã bị xóa khỏi DB
     */
    private Auction buildDTO(com.bidvault.domain.auction.Auction a) {
        Item item = itemRepo.findById(a.getItemId()); // Load item để lấy name, category, seller
        if (item == null) {
            return null; // Item đã bị xóa — không thể build DTO
        }

        int bidCount = a.getBidHistory().size(); // Số lượt đặt giá trong phiên này

        // Tạo dto.Auction gộp thông tin auction + item + seller
        com.bidvault.dto.Auction dto = new Auction(
                a.getId(),                          // UUID phiên
                item.getId(),                       // UUID sản phẩm
                a.getCurrentPrice(),                // Giá cao nhất hiện tại
                item.getStartPrice(),               // Giá khởi điểm
                a.getStatus(),                      // OPEN / RUNNING / FINISHED...
                a.getEndTime(),                     // Thời điểm kết thúc
                bidCount,                           // Số lượt đặt giá
                a.getCurrentWinnerId(),             // ID người đang dẫn đầu (null nếu chưa có)
                item.getName(),                     // Tên sản phẩm
                item.getCategory(),                 // ELECTRONICS / ART / VEHICLE
                item.getSellerId(),                 // ID seller
                resolveSellerName(item.getSellerId()) // Tên hiển thị của seller
        );
        // Gán mô tả sản phẩm (brand/artist/make info)
        dto.setItemDescription(item.getDescription() != null ? item.getDescription() : "");
        return dto;
    }
}
