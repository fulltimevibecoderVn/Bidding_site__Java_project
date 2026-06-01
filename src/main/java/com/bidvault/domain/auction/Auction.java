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

public class Auction extends Entity {

    // Trạng thái bid được khóa để tránh lỗi khi nhiều client đặt giá cùng lúc.
    private final String itemId;

    private volatile double currentPrice;

    private volatile String currentWinnerId;

    private LocalDateTime startTime;

    private volatile LocalDateTime endTime;

    private volatile AuctionStatus status;

    private final List<BidTransaction> bidHistory;

    private final List<AuctionObserver> observers;

    private final ReentrantLock bidLock;

    private final int antiSnipingExtensionSeconds;

    private static final int ANTI_SNIPE_WINDOW_SECONDS = 30;

    public Auction(String id, String itemId, double startPrice, LocalDateTime endTime) {
        this(itemId, startPrice, endTime, 60);
        this.id = id;
    }

    public Auction(String itemId, double startPrice, LocalDateTime endTime) {
        this(itemId, startPrice, endTime, 60);
    }

    public Auction(String itemId, double startPrice, LocalDateTime endTime, int antiSnipingExtensionSeconds) {
        super();
        this.itemId                       = itemId;
        this.currentPrice                = startPrice;
        this.currentWinnerId             = null;
        this.endTime                     = endTime;
        this.startTime                   = null;
        this.status                      = AuctionStatus.OPEN;
        this.bidHistory                  = new ArrayList<>();
        this.observers                   = new CopyOnWriteArrayList<>();
        this.bidLock                     = new ReentrantLock(true);
        this.antiSnipingExtensionSeconds = antiSnipingExtensionSeconds;
    }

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

            // Chỉ bid hợp lệ mới nhất được đánh dấu đang thắng.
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

            // Gia hạn phiên nếu có bid sát thời điểm kết thúc.
            checkAntiSniping();

            notifyObservers(new BidEvent(getId(), newTransaction, previousPrice, amount));
            return true;

        } finally {
            bidLock.unlock();
        }
    }

    public void start() {
        if (status != AuctionStatus.OPEN) return;
        this.startTime = LocalDateTime.now();
        this.status    = AuctionStatus.RUNNING;
        markUpdated();
        notifyStatusChange(AuctionStatus.RUNNING);
    }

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

    public void extendTime(int seconds) {
        if (seconds <= 0) return;
        this.endTime = this.endTime.plusSeconds(seconds);
        markUpdated();
        notifyExtension(seconds);
    }

    public boolean isActive() { return status == AuctionStatus.RUNNING; }

    public void addObserver(AuctionObserver observer) {
        if (observer != null && !observers.contains(observer)) observers.add(observer);
    }

    public void removeObserver(AuctionObserver observer) { observers.remove(observer); }

    public void notifyObservers(BidEvent event) {
        for (AuctionObserver observer : observers) {
            try {
                observer.onBidPlaced(event);
            } catch (Exception e) {
                // Observer lỗi không được làm gián đoạn phiên đấu giá.
                System.err.println("Lỗi khi thông báo observer " + observer.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
    }

    private void checkAntiSniping() {
        LocalDateTime now = LocalDateTime.now();

        LocalDateTime antiSnipeThreshold = endTime.minusSeconds(ANTI_SNIPE_WINDOW_SECONDS);

        if (now.isAfter(antiSnipeThreshold) && now.isBefore(endTime))
            extendTime(antiSnipingExtensionSeconds);
    }

    private void notifyStatusChange(AuctionStatus newStatus) {
        for (AuctionObserver observer : observers) {
            try {
                observer.onAuctionStatusChanged(this, newStatus);
            } catch (Exception e) {
                System.err.println("Lỗi khi thông báo thay đổi trạng thái: " + e.getMessage());
            }
        }
    }

    private void notifyExtension(int extraSeconds) {
        for (AuctionObserver observer : observers) {
            try {
                observer.onAuctionExtended(this, extraSeconds);
            } catch (Exception e) {
                System.err.println("Lỗi khi thông báo gia hạn: " + e.getMessage());
            }
        }
    }

    private BidTransaction findCurrentWinningTransaction() {

        for (int i = bidHistory.size() - 1; i >= 0; i--) {
            if (bidHistory.get(i).isWinning()) return bidHistory.get(i);
        }
        return null;
    }

    public String getItemId() { return itemId; }

    public double getCurrentPrice() { return currentPrice; }

    public String getCurrentWinnerId() { return currentWinnerId; }

    public void setCurrentWinnerId(String winnerId) { this.currentWinnerId = winnerId; }

    public LocalDateTime getStartTime() { return startTime; }

    public void setStartTime(LocalDateTime time) { this.startTime = time; }

    public LocalDateTime getEndTime() { return endTime; }

    public AuctionStatus getStatus() { return status; }

    public List<BidTransaction> getBidHistory() { return Collections.unmodifiableList(bidHistory); }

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
