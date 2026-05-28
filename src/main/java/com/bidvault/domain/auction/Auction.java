package com.bidvault.domain.auction;

import com.bidvault.domain.base.Entity;
import com.bidvault.exception.AuctionClosedException;
import com.bidvault.exception.InvalidBidException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Lớp Auction — trung tâm nghiệp vụ của toàn bộ hệ thống đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see BidTransaction
 * @see AuctionObserver
 * @see AuctionStatus
 */
public class Auction extends Entity {

    /** ID sản phẩm đang được đấu giá. */
    private final String itemId;

    /** Giá cao nhất hiện tại. */
    private volatile double currentPrice;

    /** ID Bidder đang dẫn đầu. */
    private volatile String currentWinnerId;

    /** Thời điểm phiên thực sự bắt đầu. */
    private LocalDateTime startTime;

    /** Thời điểm dự kiến kết thúc. */
    private volatile LocalDateTime endTime;

    /** Trạng thái hiện tại. */
    private volatile AuctionStatus status;

    /** Lịch sử toàn bộ bid hợp lệ theo thứ tự thời gian. */
    private final List<BidTransaction> bidHistory;

    /** Danh sách Observer đang theo dõi phiên. */
    private final List<AuctionObserver> observers;

    /** Khóa bảo vệ critical section khi đặt giá. */
    private final ReentrantLock bidLock;

    /** Số giây gia hạn thêm mỗi lần anti-sniping kích hoạt. */
    private final int antiSnipingExtensionSeconds;

    /** Cửa sổ thời gian (giây) cuối phiên để phát hiện bid snipe. */
    private static final int ANTI_SNIPE_WINDOW_SECONDS = 30;

    /**
     * Tái tạo Auction từ DB với ID cụ thể.
     */
    public Auction(String id, String itemId, double startPrice, LocalDateTime endTime) {
        this(itemId, startPrice, endTime, 60);
        this.id = id;
    }

    /**
     * Tạo Auction mới với anti-sniping 60 giây (mặc định).
     */
    public Auction(String itemId, double startPrice, LocalDateTime endTime) {
        this(itemId, startPrice, endTime, 60);
    }

    /**
     * Tạo Auction với cấu hình anti-sniping tùy chỉnh.
     */
    public Auction(String itemId, double startPrice, LocalDateTime endTime, int antiSnipingExtensionSeconds) {
        super();
        this.itemId                      = itemId;
        this.currentPrice               = startPrice;
        this.currentWinnerId            = null;
        this.endTime                    = endTime;
        this.startTime                  = null;
        this.status                     = AuctionStatus.OPEN;
        this.bidHistory                 = new ArrayList<>();
        this.observers                  = new CopyOnWriteArrayList<>();
        this.bidLock                    = new ReentrantLock(true);
        this.antiSnipingExtensionSeconds = antiSnipingExtensionSeconds;
    }

    /**
     * Đặt giá vào phiên đấu giá — nghiệp vụ cốt lõi nhất, thread-safe.
     *
     * @param bidderId ID Bidder đặt giá — không được null
     * @param amount   Số tiền muốn đặt
     * @return {@code true} nếu bid được chấp nhận
     * @throws AuctionClosedException nếu phiên không ở trạng thái RUNNING
     * @throws InvalidBidException    nếu amount <= currentPrice hoặc bidderId không hợp lệ
     */
    public boolean placeBid(String bidderId, double amount)
            throws AuctionClosedException, InvalidBidException {
        bidLock.lock();
        try {
            if (status != AuctionStatus.RUNNING)
                throw new AuctionClosedException("Phiên " + getId() + " không ở trạng thái RUNNING. Hiện tại: " + status);
            if (bidderId == null || bidderId.isBlank())
                throw new InvalidBidException("ID người đặt giá không được null hoặc rỗng.");
            if (amount <= currentPrice)
                throw new InvalidBidException("Giá đặt " + amount + " phải lớn hơn giá hiện tại " + currentPrice);
            if (bidderId.equals(currentWinnerId))
                throw new InvalidBidException("Người đang dẫn đầu không thể đặt giá tiếp cho đến khi có người khác vượt qua.");

            double previousPrice = this.currentPrice;
            BidTransaction newTransaction = new BidTransaction(getId(), bidderId, amount);
            newTransaction.setWinning(true);

            if (!bidHistory.isEmpty()) {
                BidTransaction previousWinner = findCurrentWinningTransaction();
                if (previousWinner != null) previousWinner.setWinning(false);
            }

            bidHistory.add(newTransaction);
            this.currentPrice    = amount;
            this.currentWinnerId = bidderId;
            markUpdated();

            checkAntiSniping();
            notifyObservers(new BidEvent(getId(), newTransaction, previousPrice, amount));
            return true;
        } finally {
            bidLock.unlock();
        }
    }

    /**
     * Bắt đầu phiên: chuyển OPEN → RUNNING.
     */
    public void start() {
        if (status != AuctionStatus.OPEN) return;
        this.startTime = LocalDateTime.now();
        this.status    = AuctionStatus.RUNNING;
        markUpdated();
        notifyStatusChange(AuctionStatus.RUNNING);
    }

    /**
     * Kết thúc phiên: chuyển RUNNING → FINISHED.
     */
    public void finish() {
        bidLock.lock();
        try {
            if (status != AuctionStatus.RUNNING) return;
            this.status = AuctionStatus.FINISHED;
            markUpdated();
            notifyStatusChange(AuctionStatus.FINISHED);
        } finally {
            bidLock.unlock();
        }
    }

    /**
     * Hủy phiên đấu giá (từ OPEN hoặc RUNNING → CANCELED).
     */
    public void cancel() {
        bidLock.lock();
        try {
            if (status == AuctionStatus.FINISHED || status == AuctionStatus.PAID) return;
            this.status = AuctionStatus.CANCELED;
            markUpdated();
            notifyStatusChange(AuctionStatus.CANCELED);
        } finally {
            bidLock.unlock();
        }
    }

    /**
     * Gia hạn thêm thời gian cho phiên (Anti-sniping).
     *
     * @param seconds Số giây gia hạn — phải > 0
     */
    public void extendTime(int seconds) {
        if (seconds <= 0) return;
        this.endTime = this.endTime.plusSeconds(seconds);
        markUpdated();
        notifyExtension(seconds);
    }

    /** @return {@code true} nếu trạng thái là RUNNING. */
    public boolean isActive() { return status == AuctionStatus.RUNNING; }

    /** Đăng ký Observer nhận thông báo sự kiện của phiên. */
    public void addObserver(AuctionObserver observer) {
        if (observer != null && !observers.contains(observer)) observers.add(observer);
    }

    /** Hủy đăng ký Observer. */
    public void removeObserver(AuctionObserver observer) { observers.remove(observer); }

    /** Thông báo tất cả Observer về bid mới. */
    public void notifyObservers(BidEvent event) {
        for (AuctionObserver observer : observers) {
            try {
                observer.onBidPlaced(event);
            } catch (Exception e) {
                System.err.println("Lỗi khi thông báo observer " + observer.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
    }

    /** Kiểm tra và kích hoạt anti-sniping nếu bid xảy ra trong cửa sổ cuối phiên. */
    private void checkAntiSniping() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime antiSnipeThreshold = endTime.minusSeconds(ANTI_SNIPE_WINDOW_SECONDS);
        if (now.isAfter(antiSnipeThreshold) && now.isBefore(endTime))
            extendTime(antiSnipingExtensionSeconds);
    }

    /** Thông báo Observer về thay đổi trạng thái phiên. */
    private void notifyStatusChange(AuctionStatus newStatus) {
        for (AuctionObserver observer : observers) {
            try {
                observer.onAuctionStatusChanged(this, newStatus);
            } catch (Exception e) {
                System.err.println("Lỗi khi thông báo thay đổi trạng thái: " + e.getMessage());
            }
        }
    }

    /** Thông báo Observer về việc phiên được gia hạn. */
    private void notifyExtension(int extraSeconds) {
        for (AuctionObserver observer : observers) {
            try {
                observer.onAuctionExtended(this, extraSeconds);
            } catch (Exception e) {
                System.err.println("Lỗi khi thông báo gia hạn: " + e.getMessage());
            }
        }
    }

    /** Tìm giao dịch đang dẫn đầu trong lịch sử bid. */
    private BidTransaction findCurrentWinningTransaction() {
        for (int i = bidHistory.size() - 1; i >= 0; i--) {
            if (bidHistory.get(i).isWinning()) return bidHistory.get(i);
        }
        return null;
    }

    /** @return ID sản phẩm đang được đấu giá. */
    public String getItemId() { return itemId; }

    /** @return Giá cao nhất hiện tại. */
    public double getCurrentPrice() { return currentPrice; }

    /** @return ID Bidder đang dẫn đầu, hoặc {@code null} nếu chưa có bid. */
    public String getCurrentWinnerId() { return currentWinnerId; }

    /** Khôi phục currentWinnerId khi tái tạo Auction từ DB. */
    public void setCurrentWinnerId(String winnerId) { this.currentWinnerId = winnerId; }

    /** @return Thời điểm phiên thực sự bắt đầu. */
    public LocalDateTime getStartTime() { return startTime; }

    /** Gán startTime thủ công. */
    public void setStartTime(LocalDateTime time) { this.startTime = time; }

    /** @return Thời điểm kết thúc. */
    public LocalDateTime getEndTime() { return endTime; }

    /** @return Trạng thái hiện tại của phiên đấu giá. */
    public AuctionStatus getStatus() { return status; }

    /** @return Lịch sử toàn bộ bid hợp lệ (danh sách bất biến). */
    public List<BidTransaction> getBidHistory() { return Collections.unmodifiableList(bidHistory); }

    /** In thông tin tổng quan phiên đấu giá ra console. */
    @Override
    public void printInfo() {
        System.out.println("Auction{");
        System.out.println("  id           = " + getId());
        System.out.println("  itemId       = " + itemId);
        System.out.printf( "  currentPrice = %.2f%n", currentPrice);
        System.out.println("  winner       = " + (currentWinnerId != null ? currentWinnerId : "Chưa có"));
        System.out.println("  status       = " + status);
        System.out.println("  endTime      = " + endTime);
        System.out.println("  totalBids    = " + bidHistory.size());
        System.out.println("}");
    }

    @Override
    public String toString() {
        return "Auction{id='" + getId() + "', status=" + status
                + ", currentPrice=" + currentPrice + ", winner='" + currentWinnerId + "'}";
    }
}
