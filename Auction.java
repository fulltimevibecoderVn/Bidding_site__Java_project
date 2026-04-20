/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package BAITAPLON;

/**
 *
 * @author Admin
 */
import BAITAPLON.Enum.AuctionStatus;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

// Interface hỗ trợ cho Observer Pattern
interface AuctionObserver {
    void onBidPlaced(BidEvent event);
}

// Event để thông báo khi có bid mới
class BidEvent {
    String auctionId;
    BidTransaction transaction;
    double previousPrice;
    double newPrice;

    public BidEvent(String auctionId, BidTransaction transaction, double previousPrice, double newPrice) {
        this.auctionId = auctionId;
        this.transaction = transaction;
        this.previousPrice = previousPrice;
        this.newPrice = newPrice;
    }
}

public class Auction {
    private String id;
    private String itemId;
    private double currentPrice;
    private String currentWinnerId;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private AuctionStatus status;
    private List<BidTransaction> bidHistory;
    private List<AuctionObserver> observers;
    
    private final ReentrantLock bidLock;
    private int antiSnipingExtensionSeconds = 60; 

    public Auction(String id, String itemId, LocalDateTime endTime, double startPrice) {
        this.id = id;
        this.itemId = itemId;
        this.startTime = LocalDateTime.now();
        this.endTime = endTime;
        this.currentPrice = startPrice;
        this.status = AuctionStatus.OPEN;
        this.bidHistory = new ArrayList<>();
        this.observers = new ArrayList<>();
        this.bidLock = new ReentrantLock();
    }

    public boolean placeBid(String bidderId, double amount, BidType bidType) 
            throws AuctionClosedException, InvalidBidException {
        
        bidLock.lock(); // Đảm bảo chỉ 1 người đặt giá tại 1 thời điểm
        try {
            if (status != AuctionStatus.RUNNING) {
                throw new AuctionClosedException("Phiên đấu giá đang không diễn ra!");
            }
            if (LocalDateTime.now().isAfter(endTime)) {
                finish();
                throw new AuctionClosedException("Phiên đấu giá đã hết giờ!");
            }
            if (amount <= currentPrice) {
                throw new InvalidBidException("Giá đặt phải lớn hơn giá hiện tại!");
            }

            // Đổi trạng thái người thắng cũ
            if (!bidHistory.isEmpty()) {
                bidHistory.get(bidHistory.size() - 1).setWinning(false);
            }

            double previousPrice = this.currentPrice;
            this.currentPrice = amount;
            this.currentWinnerId = bidderId;
            
            // Lưu lịch sử
            BidTransaction newTx = new BidTransaction(null, this.id, bidderId, amount, bidType);
            bidHistory.add(newTx);

            // Anti-sniping
            long secondsLeft = Duration.between(LocalDateTime.now(), endTime).getSeconds();
            if (secondsLeft >= 0 && secondsLeft < antiSnipingExtensionSeconds) {
                extendTime(antiSnipingExtensionSeconds);
            }

            // Gửi thông báo
            notifyObservers(new BidEvent(this.id, newTx, previousPrice, this.currentPrice));
            
            return true;
        } finally {
            bidLock.unlock();
        }
    }

    public void start() {
        if (status == AuctionStatus.OPEN) {
            status = AuctionStatus.RUNNING;
            this.startTime = LocalDateTime.now();
        }
    }

    public void finish() {
        if (status == AuctionStatus.RUNNING) {
            status = AuctionStatus.FINISHED;
        }
    }

    public void cancel() {
        status = AuctionStatus.CANCELED;
    }

    public void extendTime(int seconds) {
        this.endTime = this.endTime.plusSeconds(seconds);
    }

    public boolean isActive() {
        return status == AuctionStatus.RUNNING && LocalDateTime.now().isBefore(endTime);
    }

    // Observer Pattern methods
    public void addObserver(AuctionObserver observer) { observers.add(observer); }
    public void removeObserver(AuctionObserver observer) { observers.remove(observer); }
    public void notifyObservers(BidEvent event) {
        for (AuctionObserver obs : observers) {
            obs.onBidPlaced(event);
        }
    }

    // Getters
    public String getId() { return id; }
    public String getItemId() { return itemId; }
    public double getCurrentPrice() { return currentPrice; }
    public String getCurrentWinnerId() { return currentWinnerId; }
    public LocalDateTime getStartTime() { return startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public AuctionStatus getStatus() { return status; }
    public List<BidTransaction> getBidHistory() { return bidHistory; }
}