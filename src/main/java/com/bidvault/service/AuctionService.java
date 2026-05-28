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
 * <p>Đóng vai trò trung gian giữa các UI Controller và tầng repository
 * ({@link AuctionRepository}, {@link ItemRepository}, {@link AutoBidRepository});
 * trả về DTO ({@link com.bidvault.dto.Auction}) thay vì domain object để
 * Controller không phụ thuộc vào logic nghiệp vụ.</p>
 *
 * <p>Duy trì một cache nội bộ ({@link #auctionCache}) để đảm bảo mọi thread
 * dùng chung một domain object, giúp {@code bidLock} bên trong {@link com.bidvault.domain.auction.Auction}
 * phát huy tác dụng ngăn race condition.</p>
 */
public class AuctionService {

    /**
     * Instance duy nhất của Singleton; {@code volatile} đảm bảo Double-Checked Locking
     * hoạt động đúng trên môi trường đa luồng.
     */
    private static volatile AuctionService instance;

    /** Repository thao tác với bảng auctions và bids. */
    private final AuctionRepository auctionRepo;

    /** Repository thao tác với bảng items. */
    private final ItemRepository    itemRepo;

    /** Repository thao tác với bảng users. */
    private final com.bidvault.repository.UserRepository userRepo;

    /** Repository thao tác với bảng auto_bids. */
    private final AutoBidRepository autoBidRepo = new AutoBidRepository();

    /**
     * Map theo dõi auction nào đang có auto-bid thread chạy.
     * Đảm bảo chỉ có 1 thread auto-bid cho mỗi auction tại một thời điểm
     * để tránh race condition khi nhiều manual bid đến liên tiếp.
     */
    private final java.util.concurrent.ConcurrentHashMap<String, Boolean> autoBidRunning
            = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Cache domain object {@link com.bidvault.domain.auction.Auction} theo auctionId.
     * Đảm bảo tất cả luồng (manual bid và auto-bid) dùng chung một object
     * để {@code bidLock} bên trong {@link com.bidvault.domain.auction.Auction} có hiệu lực.
     */
    private final ConcurrentHashMap<String, com.bidvault.domain.auction.Auction> auctionCache
            = new ConcurrentHashMap<>();

    /** Khởi tạo service và các repository dependency. */
    private AuctionService() {
        this.auctionRepo = new AuctionRepository();
        this.itemRepo    = new ItemRepository();
        this.userRepo    = new com.bidvault.repository.UserRepository();
    }

    /**
     * Trả về instance duy nhất của {@code AuctionService} theo pattern Singleton
     * (Double-Checked Locking).
     *
     * @return instance singleton
     */
    public static AuctionService getInstance() {
        if (instance == null) {
            synchronized (AuctionService.class) {
                if (instance == null) {
                    instance = new AuctionService();
                }
            }
        }
        return instance;
    }

    // ════════════════════════════════════════════════════════════
    //  QUERY — dùng bởi DashboardBidderController & AuctionListController
    // ════════════════════════════════════════════════════════════

    /**
     * Lấy tối đa {@code n} phiên đang hoạt động (RUNNING hoặc OPEN)
     * để hiển thị trên Dashboard.
     *
     * @param n số lượng phiên tối đa cần trả về
     * @return danh sách DTO phiên đang hoạt động
     */
    public List<Auction> getLiveAuctions(int n) {
        List<Auction> result = new ArrayList<>();
        List<com.bidvault.domain.auction.Auction> active = auctionRepo.findActive();

        for (com.bidvault.domain.auction.Auction a : active) {
            if (result.size() >= n) break;
            Auction dto = buildDTO(a);
            if (dto != null) result.add(dto);
        }
        return result;
    }

    /**
     * Lấy tất cả phiên đấu giá (mọi trạng thái) để hiển thị trên AuctionList.
     *
     * @return danh sách DTO tất cả phiên
     */
    public List<Auction> getAllAuctions() {
        List<Auction> result = new ArrayList<>();
        for (com.bidvault.domain.auction.Auction a : auctionRepo.findAll()) {
            Auction dto = buildDTO(a);
            if (dto != null) result.add(dto);
        }
        return result;
    }

    /**
     * Lấy thông tin một phiên đấu giá theo ID.
     *
     * @param auctionId ID phiên cần tra cứu
     * @return DTO phiên, hoặc {@code null} nếu không tìm thấy
     */
    public Auction getAuctionById(String auctionId) {
        com.bidvault.domain.auction.Auction a = auctionRepo.findById(auctionId);
        return a != null ? buildDTO(a) : null;
    }

    /**
     * Lấy tối đa {@code n} lượt đặt giá gần nhất của một user, dùng cho màn hình Dashboard.
     *
     * @param userId ID của bidder cần truy vấn
     * @param n      số lượng bản ghi tối đa cần trả về
     * @return danh sách {@link BidRecord} gần nhất
     */
    public List<BidRecord> getMyRecentBids(String userId, int n) {
        List<BidRecord> result = new ArrayList<>();
        List<AuctionRepository.BidRecord> raw = auctionRepo.findBidsByUser(userId);

        for (AuctionRepository.BidRecord r : raw) {
            if (result.size() >= n) break;
            result.add(new BidRecord(
                    r.auctionId,
                    r.itemName,
                    r.category,
                    r.myBid,
                    r.currentPrice,
                    r.status,
                    r.timestamp
            ));
        }
        return result;
    }

    /**
     * Đếm số phiên đấu giá mà user đã thắng.
     * Điều kiện: phiên ở trạng thái FINISHED hoặc PAID VÀ giá đặt của user
     * bằng giá hiện tại cao nhất.
     *
     * @param userId ID của user cần đếm
     * @return số phiên đã thắng
     */
    public int getWinCount(String userId) {
        return (int) auctionRepo.findBidsByUser(userId).stream()
                .filter(r -> "FINISHED".equals(r.status) || "PAID".equals(r.status))
                .filter(r -> r.myBid >= r.currentPrice)
                .count();
    }

    /**
     * Đếm số phiên đang RUNNING mà user đang có lượt đặt giá.
     *
     * @param userId ID của user cần đếm
     * @return số phiên đang active có bid của user
     */
    public int getActiveBidCount(String userId) {
        return (int) auctionRepo.findBidsByUser(userId).stream()
                .filter(r -> "RUNNING".equals(r.status))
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
        return 0;
    }

    // ════════════════════════════════════════════════════════════
    //  COMMAND — tạo và đặt giá
    // ════════════════════════════════════════════════════════════

    /**
     * Tạo phiên đấu giá mới từ một item đã có trong DB, tự động bắt đầu ngay lập tức.
     *
     * @param itemId        ID sản phẩm cần đấu giá
     * @param durationHours thời lượng phiên tính bằng giờ ({@code end_time = now + durationHours})
     * @return DTO của phiên vừa tạo, hoặc {@code null} nếu item không tồn tại hoặc lỗi DB
     */
    public Auction createAuction(String itemId, int durationHours) {
        Item item = itemRepo.findById(itemId);
        if (item == null) {
            System.err.println("[AuctionService] Item not found: " + itemId);
            return null;
        }

        java.time.LocalDateTime endTime =
                java.time.LocalDateTime.now().plusHours(durationHours);

        com.bidvault.domain.auction.Auction auction =
                new com.bidvault.domain.auction.Auction(itemId, item.getStartPrice(), endTime);

        auction.start(); // phiên tạo bằng overload này luôn bắt đầu ngay

        com.bidvault.domain.auction.Auction saved = auctionRepo.save(auction);
        return saved != null ? buildDTO(saved) : null;
    }

    /**
     * Lấy domain object {@link com.bidvault.domain.auction.Auction} từ cache nội bộ;
     * nếu chưa có thì tải từ DB và cache lại.
     * Đảm bảo tất cả luồng dùng chung một object để {@code bidLock} phát huy tác dụng.
     *
     * @param auctionId ID phiên cần lấy
     * @return domain object từ cache (hoặc mới tải từ DB)
     */
    private com.bidvault.domain.auction.Auction getOrLoadAuction(String auctionId) {
        return auctionCache.computeIfAbsent(auctionId, id -> auctionRepo.findById(id));
    }

    /**
     * Xóa phiên khỏi cache sau khi kết thúc hoặc hủy để giải phóng bộ nhớ.
     *
     * @param auctionId ID phiên cần xóa khỏi cache
     */
    public void evictFromCache(String auctionId) {
        auctionCache.remove(auctionId);
    }

    /**
     * Luồng đặt giá thủ công: kiểm tra hợp lệ, ghi vào DB, cập nhật trạng thái,
     * và kích hoạt auto-bid engine sau đó.
     *
     * <p>Dùng chung domain object từ cache để đảm bảo thread-safety qua
     * {@code bidLock} bên trong {@link com.bidvault.domain.auction.Auction}.</p>
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt giá
     * @param amount    số tiền đặt
     * @return {@code true} nếu đặt giá thành công
     * @throws RuntimeException nếu phiên không tồn tại, đã đóng, hoặc giá không hợp lệ
     */
    public boolean placeBid(String auctionId, String bidderId, double amount) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId);

        if (auction == null) {
            throw new RuntimeException("Không tìm thấy phiên đấu giá");
        }

        try {
            boolean ok = auction.placeBid(bidderId, amount);

            if (ok) {
                auctionRepo.saveBid(auctionId, bidderId, amount);
                auctionRepo.update(auction);
                // Truyền cùng cached object để auto-bid engine dùng chung bidLock
                processAutoBidsFromDb(auctionId, auction);
            }
            return ok;

        } catch (com.bidvault.exception.AuctionClosedException e) {
            throw new RuntimeException("Phiên đấu giá đã đóng");
        } catch (com.bidvault.exception.InvalidBidException e) {
            throw new RuntimeException(e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  INTERNAL — chuyển đổi domain → DTO
    // ════════════════════════════════════════════════════════════

    /**
     * Tra cứu tên hiển thị của seller từ DB.
     * Ưu tiên {@code fullName}, fallback về {@code username}, rồi {@code sellerId}
     * nếu không tìm thấy user.
     *
     * @param sellerId ID của seller
     * @return tên hiển thị, hoặc {@code "—"} nếu sellerId null
     */
    private String resolveSellerName(String sellerId) {
        if (sellerId == null) return "—";
        try {
            com.bidvault.domain.user.User seller = userRepo.findById(sellerId);
            if (seller != null) {
                String name = seller.getFullName();
                return (name != null && !name.isBlank()) ? name : seller.getUsername();
            }
        } catch (Exception ignored) {}
        return sellerId; // fallback
    }

    /**
     * Tạo phiên đấu giá với thời gian bắt đầu và kết thúc tùy chỉnh.
     * Nếu {@code startTime} đã qua (hoặc bằng now), phiên được start ngay;
     * ngược lại ở trạng thái OPEN chờ lịch.
     *
     * @param itemId    ID sản phẩm
     * @param startTime thời điểm bắt đầu phiên
     * @param endTime   thời điểm kết thúc phiên
     * @return DTO của phiên vừa tạo, hoặc {@code null} nếu item không tồn tại hoặc lỗi DB
     */
    public Auction createAuction(String itemId,
                                 java.time.LocalDateTime startTime,
                                 java.time.LocalDateTime endTime) {
        Item item = itemRepo.findById(itemId);
        if (item == null) {
            System.err.println("[AuctionService] Item not found: " + itemId);
            return null;
        }
        com.bidvault.domain.auction.Auction auction =
                new com.bidvault.domain.auction.Auction(itemId, item.getStartPrice(), endTime);
        boolean startNow = !startTime.isAfter(java.time.LocalDateTime.now());
        if (startNow) auction.start();
        auction.setStartTime(startTime);
        com.bidvault.domain.auction.Auction saved = auctionRepo.save(auction);
        return saved != null ? buildDTO(saved) : null;
    }

    /**
     * Chuyển domain object {@link com.bidvault.domain.auction.Auction} + {@link Item}
     * thành DTO ({@link com.bidvault.dto.Auction}) để Controller sử dụng.
     *
     * @param a domain object phiên đấu giá
     * @return DTO tương ứng, hoặc {@code null} nếu item đã bị xóa hoặc dữ liệu lỗi
     */
    private Auction buildDTO(com.bidvault.domain.auction.Auction a) {
        Item item = itemRepo.findById(a.getItemId());
        if (item == null) {
            return null;
        }

        int bidCount = a.getBidHistory().size();

        com.bidvault.dto.Auction dto = new Auction(
                a.getId(),
                item.getId(),
                a.getCurrentPrice(),
                item.getStartPrice(),
                a.getStatus(),
                a.getEndTime(),
                bidCount,
                a.getCurrentWinnerId(),
                item.getName(),
                item.getCategory(),
                item.getSellerId(),
                resolveSellerName(item.getSellerId())
        );
        dto.setItemDescription(item.getDescription() != null ? item.getDescription() : "");
        return dto;
    }

    // ════════════════════════════════════════════════════════════
    //  AUTO-BID — lưu config vào DB và xử lý từ DB
    // ════════════════════════════════════════════════════════════

    /**
     * Kết thúc phiên đấu giá: chuyển trạng thái RUNNING → FINISHED,
     * đồng bộ DB và xóa cache.
     *
     * <p>Nếu phiên vẫn đang ở OPEN (chưa có bid nào), tự động start trước
     * để đảm bảo luồng trạng thái đúng. Dùng bởi Scheduler (auto-close)
     * hoặc Seller (kết thúc thủ công).</p>
     *
     * @param auctionId ID phiên cần kết thúc
     * @throws RuntimeException nếu phiên không tồn tại hoặc không thể kết thúc ở trạng thái hiện tại
     */
    public void finishAuction(String auctionId) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId);
        if (auction == null) throw new RuntimeException("Không tìm thấy phiên");
        com.bidvault.domain.auction.AuctionStatus status = auction.getStatus();
        // Phiên ở OPEN (chưa có bid nào) phải được start trước để chuyển đúng thứ tự trạng thái
        if (status == com.bidvault.domain.auction.AuctionStatus.OPEN) {
            auction.start();
        }
        if (!auction.isActive()) throw new RuntimeException("Phiên không thể kết thúc ở trạng thái: " + auction.getStatus());
        auction.finish();
        auctionRepo.update(auction);
        evictFromCache(auctionId);
        System.out.println("[AuctionService] Kết thúc phiên: " + auctionId
                + " | Winner: " + auction.getCurrentWinnerId()
                + " | Giá: " + auction.getCurrentPrice());
    }

    /**
     * Hủy phiên đấu giá: chuyển trạng thái OPEN/RUNNING → CANCELED,
     * đồng bộ DB và xóa cache.
     * Không ghi nhận kết quả giao dịch nào.
     *
     * @param auctionId ID phiên cần hủy
     * @throws RuntimeException nếu phiên không tồn tại hoặc đã FINISHED/PAID
     */
    public void cancelAuction(String auctionId) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId);
        if (auction == null) throw new RuntimeException("Không tìm thấy phiên");
        com.bidvault.domain.auction.AuctionStatus status = auction.getStatus();
        if (status == com.bidvault.domain.auction.AuctionStatus.FINISHED
                || status == com.bidvault.domain.auction.AuctionStatus.PAID) {
            throw new RuntimeException("Phiên đã hoàn tất, không thể hủy.");
        }
        auction.cancel(); // OPEN/RUNNING → CANCELED
        auctionRepo.update(auction);
        evictFromCache(auctionId);
        System.out.println("[AuctionService] Hủy phiên: " + auctionId);
    }

    /**
     * Lưu cấu hình auto-bid của một bidder vào DB; tồn tại qua restart ứng dụng.
     *
     * @param auctionId ID phiên đấu giá
     * @param bidderId  ID người đặt auto-bid
     * @param maxBid    giá tối đa cho phép
     * @param increment bước tăng mỗi lần auto-bid kích hoạt
     * @return {@code true} nếu lưu thành công
     */
    public boolean saveAutoBid(String auctionId, String bidderId,
                               double maxBid, double increment) {
        return autoBidRepo.save(auctionId, bidderId, maxBid, increment);
    }

    /**
     * Kích hoạt engine auto-bid sau mỗi lần có bid mới vào phiên.
     *
     * <p>Đảm bảo chỉ có 1 thread auto-bid chạy cho mỗi auction tại một thời điểm
     * bằng cách dùng {@link #autoBidRunning} map với {@code putIfAbsent}. Thread tự loop
     * cho đến khi không còn auto-bid nào hợp lệ hoặc phiên đóng, sau đó tự xóa flag
     * trong khối {@code finally} để lần sau có thể tạo thread mới.</p>
     *
     * @param auctionId ID phiên đấu giá
     * @param auction   domain object dùng chung từ cache (để bidLock có hiệu lực)
     */
    private void processAutoBidsFromDb(String auctionId,
                                       com.bidvault.domain.auction.Auction auction) {
        // putIfAbsent trả về null nếu chưa có entry → thread chưa chạy → tiếp tục tạo thread
        if (autoBidRunning.putIfAbsent(auctionId, Boolean.TRUE) != null) {
            System.out.println("[AutoBid] Thread đã đang chạy, bỏ qua tạo mới");
            return;
        }

        new Thread(() -> {
            try {
                System.out.println("[AutoBid] Thread khởi động cho: " + auctionId);

                boolean anyBid = true;
                while (anyBid && auction.isActive()) {
                    anyBid = false;

                    // Nhường lock cho manual bid nếu đang chờ
                    try { Thread.sleep(100); } catch (InterruptedException ie) { break; }

                    List<AutoBidRepository.AutoBidRecord> records =
                            autoBidRepo.findActiveByAuction(auctionId);

                    if (records.isEmpty()) break;

                    // Ưu tiên bidder sẵn sàng trả cao hơn
                    records.sort((a, b) -> Double.compare(b.maxBid(), a.maxBid()));

                    String currentWinner = auction.getCurrentWinnerId();
                    System.out.println("[AutoBid] Xử lý " + records.size()
                            + " records, winner hiện tại: " + currentWinner);

                    for (AutoBidRepository.AutoBidRecord ab : records) {
                        if (!auction.isActive()) break;

                        // Người đang dẫn đầu không cần auto-bid thêm
                        if (ab.bidderId().equals(auction.getCurrentWinnerId())) {
                            continue;
                        }

                        double nextBid = auction.getCurrentPrice() + ab.increment();
                        System.out.println("[AutoBid] " + ab.bidderId()
                                + " thử đặt " + nextBid + " / max=" + ab.maxBid());

                        if (nextBid > ab.maxBid()) {
                            // Bidder đã chạm ngưỡng tối đa — vô hiệu hóa để không xử lý lại
                            autoBidRepo.deactivate(auctionId, ab.bidderId());
                            System.out.println("[AutoBid] Vượt maxBid, dừng: " + ab.bidderId());
                            continue;
                        }

                        try {
                            boolean ok = auction.placeBid(ab.bidderId(), nextBid);
                            if (ok) {
                                auctionRepo.saveBid(auctionId, ab.bidderId(), nextBid);
                                auctionRepo.update(auction);
                                System.out.println("[AutoBid] ✓ " + ab.bidderId()
                                        + " → " + nextBid);
                                anyBid = true; // đánh dấu để while chạy thêm vòng kiểm tra
                                // Delay nhỏ để tránh spam bid liên tiếp
                                try { Thread.sleep(150); } catch (InterruptedException ie) { break; }
                                break; // quay lại đầu while để reload danh sách auto-bid
                            }
                        } catch (com.bidvault.exception.InvalidBidException e) {
                            // Giá không hợp lệ (ví dụ: ai đó vừa đặt cao hơn) — thử bidder tiếp theo
                            System.out.println("[AutoBid] InvalidBid " + ab.bidderId()
                                    + ": " + e.getMessage());
                        } catch (com.bidvault.exception.AuctionClosedException e) {
                            System.out.println("[AutoBid] Phiên đã đóng, dừng.");
                            return;
                        } catch (Exception e) {
                            System.err.println("[AutoBid] Lỗi: " + e.getMessage());
                            autoBidRepo.deactivate(auctionId, ab.bidderId());
                        }
                    }
                }
                System.out.println("[AutoBid] Thread kết thúc cho: " + auctionId);
            } finally {
                // Bắt buộc xóa flag để lần sau có thể tạo thread mới nếu cần
                autoBidRunning.remove(auctionId);
            }
        }, "auto-bid-" + auctionId).start();
    }

}
