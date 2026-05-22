package com.bidvault.service;

import com.bidvault.AUCTION_CORE.AuctionManager;
import com.bidvault.AUCTION_CORE.AuctionStatus;
import com.bidvault.DATA.AuctionRepository;
import com.bidvault.DATA.AutoBidRepository;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.ITEM_HIERACHY.Item;
import com.bidvault.model.Auction;
import com.bidvault.model.BidRecord;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AuctionService — tầng service cho toàn bộ nghiệp vụ đấu giá.
 *
 * Kết nối UI Controllers ↔ AuctionRepository + ItemRepository.
 * Trả về model.Auction (DTO) thay vì AUCTION_CORE.Auction (domain)
 * để Controller không phụ thuộc vào logic nghiệp vụ phức tạp.
 */
public class AuctionService {

    private static volatile AuctionService instance; // volatile: bắt buộc cho Double-Checked Locking

    private final AuctionRepository auctionRepo;
    private final ItemRepository    itemRepo;
    private final com.bidvault.DATA.UserRepository userRepo;
    private final AutoBidRepository autoBidRepo = new AutoBidRepository();
    // Track auction nào đang có auto-bid thread chạy → tránh tạo nhiều thread trùng
    private final java.util.concurrent.ConcurrentHashMap<String, Boolean> autoBidRunning
            = new java.util.concurrent.ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, com.bidvault.AUCTION_CORE.Auction> auctionCache
            = new ConcurrentHashMap<>();

    private AuctionService() {
        this.auctionRepo = new AuctionRepository();
        this.itemRepo    = new ItemRepository();
        this.userRepo    = new com.bidvault.DATA.UserRepository();
    }

    public static AuctionService getInstance() {
        if (instance == null) { // Kiểm tra lần 1: không lock nếu đã có
            synchronized (AuctionService.class) {
                if (instance == null) { // Kiểm tra lần 2: trong lock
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
     * Lấy tối đa n phiên đang live (RUNNING hoặc OPEN) để hiển thị trên Dashboard.
     */
    public List<Auction> getLiveAuctions(int n) {
        List<Auction> result = new ArrayList<>();
        List<com.bidvault.AUCTION_CORE.Auction> active = auctionRepo.findActive();

        for (com.bidvault.AUCTION_CORE.Auction a : active) {
            if (result.size() >= n) break;
            Auction dto = buildDTO(a);
            if (dto != null) result.add(dto);
        }
        return result;
    }

    /**
     * Lấy tất cả phiên (mọi trạng thái) để hiển thị trên AuctionList.
     */
    public List<Auction> getAllAuctions() {
        List<Auction> result = new ArrayList<>();
        for (com.bidvault.AUCTION_CORE.Auction a : auctionRepo.findAll()) {
            Auction dto = buildDTO(a);
            if (dto != null) result.add(dto);
        }
        return result;
    }

    /**
     * Lấy 1 phiên cụ thể theo ID.
     */
    public Auction getAuctionById(String auctionId) {
        com.bidvault.AUCTION_CORE.Auction a = auctionRepo.findById(auctionId);
        return a != null ? buildDTO(a) : null;
    }

    /**
     * Lấy n lịch sử đặt giá gần nhất của 1 user.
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
     * Tổng số phiên user đã thắng (FINISHED + là currentWinner).
     */
    public int getWinCount(String userId) {
        return (int) auctionRepo.findBidsByUser(userId).stream()
                .filter(r -> "FINISHED".equals(r.status) || "PAID".equals(r.status))
                .filter(r -> r.myBid >= r.currentPrice)
                .count();
    }

    /**
     * Số phiên user đang đặt giá (RUNNING).
     */
    public int getActiveBidCount(String userId) {
        return (int) auctionRepo.findBidsByUser(userId).stream()
                .filter(r -> "RUNNING".equals(r.status))
                .count();
    }

    /**
     * Watchlist chưa có trong DB — trả về 0.
     * TODO: thêm bảng watchlist sau.
     */
    public int getWatchlistCount(String userId) {
        return 0;
    }

    // ════════════════════════════════════════════════════════════
    //  COMMAND — tạo và đặt giá
    // ════════════════════════════════════════════════════════════

    /**
     * Tạo phiên đấu giá mới từ một item đã có trong DB.
     *
     * @param itemId    ID sản phẩm
     * @param durationHours  Thời gian phiên (giờ)
     * @return Auction DTO của phiên vừa tạo, hoặc null nếu thất bại
     */
    public Auction createAuction(String itemId, int durationHours) {
        Item item = itemRepo.findById(itemId);
        if (item == null) {
            System.err.println("[AuctionService] Item not found: " + itemId);
            return null;
        }

        java.time.LocalDateTime endTime =
                java.time.LocalDateTime.now().plusHours(durationHours);

        com.bidvault.AUCTION_CORE.Auction auction =
                new com.bidvault.AUCTION_CORE.Auction(itemId, item.getStartPrice(), endTime);

        // Tự động start luôn khi tạo
        auction.start();

        com.bidvault.AUCTION_CORE.Auction saved = auctionRepo.save(auction);
        return saved != null ? buildDTO(saved) : null;
    }

    /**
     * Đặt giá vào một phiên.
     *
     * @param auctionId ID phiên
     * @param bidderId  ID người đặt
     * @param amount    Số tiền
     * @return true nếu thành công
     * @throws RuntimeException nếu giá không hợp lệ hoặc phiên đã đóng
     */
    private com.bidvault.AUCTION_CORE.Auction getOrLoadAuction(String auctionId) {
        return auctionCache.computeIfAbsent(auctionId, id -> auctionRepo.findById(id));
    }

    /** Xoa khoi cache khi phien ket thuc */
    public void evictFromCache(String auctionId) {
        auctionCache.remove(auctionId);
    }

    public boolean placeBid(String auctionId, String bidderId, double amount) {
        // Dùng getOrLoadAuction để đảm bảo tất cả thread dùng chung 1 object
        // → bidLock trong Auction mới thực sự bảo vệ được critical section
        com.bidvault.AUCTION_CORE.Auction auction = getOrLoadAuction(auctionId);

        if (auction == null) {
            throw new RuntimeException("Không tìm thấy phiên đấu giá");
        }

        try {
            boolean ok = auction.placeBid(bidderId, amount);

            if (ok) {
                auctionRepo.saveBid(auctionId, bidderId, amount);
                auctionRepo.update(auction);
                // Truyền cùng object — auto-bid và manual bid dùng chung 1 lock
                processAutoBidsFromDb(auctionId, auction);
            }
            return ok;

        } catch (com.bidvault.EXCEPTIONS.AuctionClosedException e) {
            throw new RuntimeException("Phiên đấu giá đã đóng");
        } catch (com.bidvault.EXCEPTIONS.InvalidBidException e) {
            throw new RuntimeException(e.getMessage());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  INTERNAL — chuyển đổi domain → DTO
    // ════════════════════════════════════════════════════════════

    /**
     * Lấy Item tương ứng và gộp với Auction thành một DTO.
     * Trả về null nếu item không tìm thấy.
     */

    /** Lấy username của seller từ DB, fallback về sellerId nếu không tìm thấy */
    private String resolveSellerName(String sellerId) {
        if (sellerId == null) return "—";
        try {
            com.bidvault.USER_HIERACHY.User seller = userRepo.findById(sellerId);
            if (seller != null) {
                String name = seller.getFullName();
                return (name != null && !name.isBlank()) ? name : seller.getUsername();
            }
        } catch (Exception ignored) {}
        return sellerId; // fallback
    }


    /** Tao phien dau gia voi startTime va endTime tuy chinh */
    public Auction createAuction(String itemId,
                                 java.time.LocalDateTime startTime,
                                 java.time.LocalDateTime endTime) {
        Item item = itemRepo.findById(itemId);
        if (item == null) {
            System.err.println("[AuctionService] Item not found: " + itemId);
            return null;
        }
        com.bidvault.AUCTION_CORE.Auction auction =
                new com.bidvault.AUCTION_CORE.Auction(itemId, item.getStartPrice(), endTime);
        boolean startNow = !startTime.isAfter(java.time.LocalDateTime.now());
        if (startNow) auction.start();
        auction.setStartTime(startTime);
        com.bidvault.AUCTION_CORE.Auction saved = auctionRepo.save(auction);
        return saved != null ? buildDTO(saved) : null;
    }

    private Auction buildDTO(com.bidvault.AUCTION_CORE.Auction a) {
        Item item = itemRepo.findById(a.getItemId());
        if (item == null) {
            // Item bị xóa hoặc dữ liệu lỗi — bỏ qua
            return null;
        }

        // Đếm bid từ bidHistory của domain object
        int bidCount = a.getBidHistory().size();

        com.bidvault.model.Auction dto = new Auction(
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
     * Lưu cấu hình auto-bid của một bidder vào DB.
     * Persist qua restart — tắt app vẫn còn.
     */

    /** Kết thúc phiên — dùng bởi Scheduler (auto-close) và Seller (thủ công). */
    public void finishAuction(String auctionId) {
        com.bidvault.AUCTION_CORE.Auction auction = getOrLoadAuction(auctionId);
        if (auction == null) throw new RuntimeException("Không tìm thấy phiên");
        // BUG FIX: Phiên có thể ở OPEN nếu chưa có ai vào — auto-start trước khi finish
        // để trạng thái chuyển đúng OPEN → RUNNING → FINISHED thay vì bỏ qua
        com.bidvault.AUCTION_CORE.AuctionStatus status = auction.getStatus();
        if (status == com.bidvault.AUCTION_CORE.AuctionStatus.OPEN) {
            auction.start(); // OPEN → RUNNING
        }
        if (!auction.isActive()) throw new RuntimeException("Phiên không thể kết thúc ở trạng thái: " + auction.getStatus());
        auction.finish(); // RUNNING → FINISHED
        auctionRepo.update(auction);
        evictFromCache(auctionId);
        System.out.println("[AuctionService] Kết thúc phiên: " + auctionId
                + " | Winner: " + auction.getCurrentWinnerId()
                + " | Giá: " + auction.getCurrentPrice());
    }

    public boolean saveAutoBid(String auctionId, String bidderId,
                               double maxBid, double increment) {
        return autoBidRepo.save(auctionId, bidderId, maxBid, increment);
    }

    /**
     * Xử lý auto-bid sau mỗi lần có bid mới.
     * Đọc config từ DB, bỏ qua người đang dẫn đầu, đặt giá nếu còn trong maxBid.
     */
    /**
     * Trigger auto-bid engine sau khi có bid mới.
     *
     * Đảm bảo chỉ có 1 thread auto-bid chạy per auction tại 1 thời điểm.
     * Nếu thread đang chạy rồi → chỉ đánh dấu "cần chạy thêm", thread tự reload.
     * Tránh race condition: nhiều manual bid liên tiếp không tạo nhiều thread trùng.
     */
    private void processAutoBidsFromDb(String auctionId,
                                       com.bidvault.AUCTION_CORE.Auction auction) {
        // putIfAbsent: chỉ true nếu chưa có thread → chỉ 1 thread được tạo
        if (autoBidRunning.putIfAbsent(auctionId, Boolean.TRUE) != null) {
            // Đã có thread đang chạy — nó sẽ tự loop tiếp khi thấy bid mới
            System.out.println("[AutoBid] Thread đã đang chạy, bỏ qua tạo mới");
            return;
        }

        new Thread(() -> {
            try {
                System.out.println("[AutoBid] Thread khởi động cho: " + auctionId);

                // Tiếp tục loop chừng nào còn có bid được thực hiện
                boolean anyBid = true;
                while (anyBid && auction.isActive()) {
                    anyBid = false;

                    // Nhường lock cho manual bid nếu đang chờ
                    try { Thread.sleep(100); } catch (InterruptedException ie) { break; }

                    List<AutoBidRepository.AutoBidRecord> records =
                            autoBidRepo.findActiveByAuction(auctionId);

                    if (records.isEmpty()) break;

                    // Sắp xếp: maxBid cao nhất trước
                    records.sort((a, b) -> Double.compare(b.maxBid(), a.maxBid()));

                    String currentWinner = auction.getCurrentWinnerId();
                    System.out.println("[AutoBid] Xử lý " + records.size()
                            + " records, winner hiện tại: " + currentWinner);

                    for (AutoBidRepository.AutoBidRecord ab : records) {
                        if (!auction.isActive()) break;

                        // Bỏ qua người đang dẫn đầu
                        if (ab.bidderId().equals(auction.getCurrentWinnerId())) {
                            continue;
                        }

                        double nextBid = auction.getCurrentPrice() + ab.increment();
                        System.out.println("[AutoBid] " + ab.bidderId()
                                + " thử đặt " + nextBid + " / max=" + ab.maxBid());

                        if (nextBid > ab.maxBid()) {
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
                                anyBid = true; // có bid → while loop thêm 1 vòng
                                // Chờ trước khi xử lý vòng tiếp để tránh spam
                                try { Thread.sleep(150); } catch (InterruptedException ie) { break; }
                                break; // Thoát for, while reload lại từ đầu
                            }
                        } catch (com.bidvault.EXCEPTIONS.InvalidBidException e) {
                            // Giá không hợp lệ: bỏ qua, thử bidder tiếp theo
                            System.out.println("[AutoBid] InvalidBid " + ab.bidderId()
                                    + ": " + e.getMessage());
                        } catch (com.bidvault.EXCEPTIONS.AuctionClosedException e) {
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
                // QUAN TRỌNG: luôn xóa flag khi thread kết thúc
                autoBidRunning.remove(auctionId);
            }
        }, "auto-bid-" + auctionId).start();
    }

}