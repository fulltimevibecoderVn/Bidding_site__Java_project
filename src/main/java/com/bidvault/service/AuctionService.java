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

public class AuctionService {

    // Service trung tâm cho đọc phiên, đặt giá, cache và auto-bid.
    private static volatile AuctionService instance;

    private final AuctionRepository auctionRepo;

    private final ItemRepository    itemRepo;

    private final com.bidvault.repository.UserRepository userRepo;

    private final AutoBidRepository autoBidRepo = new AutoBidRepository();

    private final java.util.concurrent.ConcurrentHashMap<String, Boolean> autoBidRunning
            = new java.util.concurrent.ConcurrentHashMap<>();

    // Giữ phiên đang dùng trong bộ nhớ để các bid cùng dùng một lock.
    private final ConcurrentHashMap<String, com.bidvault.domain.auction.Auction> auctionCache
            = new ConcurrentHashMap<>();

    private AuctionService() {
        this.auctionRepo = new AuctionRepository();
        this.itemRepo    = new ItemRepository();
        this.userRepo    = new com.bidvault.repository.UserRepository();
    }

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

    public List<Auction> getAllAuctions() {
        List<Auction> result = new ArrayList<>();
        for (com.bidvault.domain.auction.Auction a : auctionRepo.findAll()) {
            Auction dto = buildDTO(a);
            if (dto != null) result.add(dto);
        }
        return result;
    }

    public Auction getAuctionById(String auctionId) {
        com.bidvault.domain.auction.Auction a = auctionRepo.findById(auctionId);
        return a != null ? buildDTO(a) : null;
    }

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

    public int getWinCount(String userId) {
        return (int) auctionRepo.findBidsByUser(userId).stream()
                .filter(r -> "FINISHED".equals(r.status) || "PAID".equals(r.status))
                .filter(r -> r.myBid >= r.currentPrice)
                .count();
    }

    public int getActiveBidCount(String userId) {
        return (int) auctionRepo.findBidsByUser(userId).stream()
                .filter(r -> "RUNNING".equals(r.status))
                .count();
    }

    public int getWatchlistCount(String userId) {
        return 0;
    }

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

        auction.start();

        com.bidvault.domain.auction.Auction saved = auctionRepo.save(auction);
        return saved != null ? buildDTO(saved) : null;
    }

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

    private com.bidvault.domain.auction.Auction getOrLoadAuction(String auctionId) {

        return auctionCache.computeIfAbsent(auctionId, id -> auctionRepo.findById(id));
    }

    public void evictFromCache(String auctionId) {
        auctionCache.remove(auctionId);
    }

    public boolean placeBid(String auctionId, String bidderId, double amount) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId);

        if (auction == null) {
            throw new RuntimeException("Không tìm thấy phiên đấu giá");
        }

        try {

            boolean ok = auction.placeBid(bidderId, amount);

            if (ok) {
                // Lưu cả lịch sử bid và trạng thái mới của phiên.
                auctionRepo.saveBid(auctionId, bidderId, amount);

                auctionRepo.update(auction);

                processAutoBidsFromDb(auctionId, auction);
            }
            return ok;

        } catch (com.bidvault.exception.AuctionClosedException e) {
            throw new RuntimeException("Phiên đấu giá đã đóng");
        } catch (com.bidvault.exception.InvalidBidException e) {
            throw new RuntimeException(e.getMessage());
        }
    }

    public void finishAuction(String auctionId) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId);
        if (auction == null) throw new RuntimeException("Không tìm thấy phiên");

        com.bidvault.domain.auction.AuctionStatus status = auction.getStatus();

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

    public void cancelAuction(String auctionId) {
        com.bidvault.domain.auction.Auction auction = getOrLoadAuction(auctionId);
        if (auction == null) throw new RuntimeException("Không tìm thấy phiên");

        com.bidvault.domain.auction.AuctionStatus status = auction.getStatus();

        if (status == com.bidvault.domain.auction.AuctionStatus.FINISHED
                || status == com.bidvault.domain.auction.AuctionStatus.PAID) {
            throw new RuntimeException("Phiên đã hoàn tất, không thể hủy.");
        }

        auction.cancel();
        auctionRepo.update(auction);
        evictFromCache(auctionId);
        System.out.println("[AuctionService] Hủy phiên: " + auctionId);
    }

    public boolean saveAutoBid(String auctionId, String bidderId,
                               double maxBid, double increment) {
        return autoBidRepo.save(auctionId, bidderId, maxBid, increment);
    }

    private void processAutoBidsFromDb(String auctionId,
                                       com.bidvault.domain.auction.Auction auction) {

        // Mỗi phiên chỉ cho một worker auto-bid chạy.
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

                    try { Thread.sleep(100); } catch (InterruptedException ie) { break; }

                    List<AutoBidRepository.AutoBidRecord> records =
                            autoBidRepo.findActiveByAuction(auctionId);

                    if (records.isEmpty()) break;

                    // Người có maxBid cao hơn được xử lý trước.
                    records.sort((a, b) -> Double.compare(b.maxBid(), a.maxBid()));

                    String currentWinner = auction.getCurrentWinnerId();
                    System.out.println("[AutoBid] Xử lý " + records.size()
                            + " records, winner hiện tại: " + currentWinner);

                    for (AutoBidRepository.AutoBidRecord ab : records) {
                        if (!auction.isActive()) break;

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
                                anyBid = true;

                                try { Thread.sleep(150); } catch (InterruptedException ie) { break; }

                                break;
                            }
                        } catch (com.bidvault.exception.InvalidBidException e) {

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

                autoBidRunning.remove(auctionId);
            }
        }, "auto-bid-" + auctionId).start();
    }

    private String resolveSellerName(String sellerId) {
        if (sellerId == null) return "—";
        try {
            com.bidvault.domain.user.User seller = userRepo.findById(sellerId);
            if (seller != null) {
                String name = seller.getFullName();

                return (name != null && !name.isBlank()) ? name : seller.getUsername();
            }
        } catch (Exception ignored) {}
        return sellerId;
    }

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
}
