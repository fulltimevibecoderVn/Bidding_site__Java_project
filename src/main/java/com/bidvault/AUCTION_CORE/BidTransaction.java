package com.bidvault.AUCTION_CORE;

import com.bidvault.abstract_base_cases.Entity;

import java.time.LocalDateTime;

/**
 * Lớp BidTransaction — đại diện cho một lần đặt giá được ghi nhận chính thức.
 *
 * <p>Mỗi khi {@link Auction#placeBid(String, double)} chấp nhận một giá hợp lệ,
 * một {@code BidTransaction} mới được tạo và lưu vào:</p>
 * <ul>
 *   <li>{@code Auction.bidHistory} — lịch sử tất cả bid của phiên</li>
 *   <li>{@code Bidder.bidHistory} — lịch sử đặt giá của từng Bidder</li>
 * </ul>
 *
 * <p>Cây kế thừa: {@code Entity → BidTransaction}</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 * @see BidEvent
 * @see BidType
 */
public class BidTransaction extends Entity {

    /** ID phiên đấu giá. Dùng String ID (không phải tham chiếu) để tránh circular reference khi serialize. */
    private final String auctionId;

    /** ID Bidder đã thực hiện lần đặt giá. Dùng String ID để tránh circular reference. */
    private final String bidderId;

    /**
     * Số tiền đặt giá (VNĐ). Đã được Auction kiểm tra hợp lệ (> currentPrice) trước khi tạo.
     */
    private final double amount;

    /** Thời điểm đặt giá được ghi nhận — dùng để phân giải tranh chấp khi hai bid cùng số tiền. */
    private final LocalDateTime timestamp;

    /** Phân loại nguồn gốc của lần đặt giá (tay / tự động / hệ thống). */
    private final BidType bidType;

    /**
     * Cờ đánh dấu bid này có đang dẫn đầu phiên không.
     * {@code volatile} vì nhiều thread có thể đọc/ghi đồng thời.
     * Chỉ một bid trong mỗi phiên có giá trị {@code true} tại một thời điểm.
     */
    private volatile boolean isWinning;

    /**
     * Tạo BidTransaction đặt tay (MANUAL) với ID tự sinh.
     *
     * @param auctionId ID phiên đấu giá — không được null
     * @param bidderId  ID người đặt giá — không được null
     * @param amount    Số tiền — phải lớn hơn giá hiện tại của phiên
     */
    public BidTransaction(String auctionId, String bidderId, double amount) {
        super();
        this.auctionId = auctionId;
        this.bidderId  = bidderId;
        this.amount    = amount;
        this.timestamp = LocalDateTime.now();
        this.bidType   = BidType.MANUAL;
        this.isWinning = false;
    }

    /**
     * Tạo BidTransaction với loại bid được chỉ định (MANUAL / AUTO / SYSTEM).
     *
     * @param auctionId ID phiên đấu giá — không được null
     * @param bidderId  ID người đặt giá — không được null
     * @param amount    Số tiền — phải hợp lệ
     * @param bidType   Phân loại nguồn gốc bid — không được null
     */
    public BidTransaction(String auctionId, String bidderId, double amount, BidType bidType) {
        super();
        this.auctionId = auctionId;
        this.bidderId  = bidderId;
        this.amount    = amount;
        this.timestamp = LocalDateTime.now();
        this.bidType   = bidType;
        this.isWinning = false;
    }

    /** @return ID phiên đấu giá. */
    public String getAuctionId() { return auctionId; }

    /** @return ID Bidder đã thực hiện lần đặt giá. */
    public String getBidderId() { return bidderId; }

    /** @return Số tiền đặt giá (VNĐ). */
    public double getAmount() { return amount; }

    /** @return Thời điểm đặt giá được ghi nhận. */
    public LocalDateTime getTimestamp() { return timestamp; }

    /** @return Loại bid: {@link BidType#MANUAL}, {@link BidType#AUTO} hoặc {@link BidType#SYSTEM}. */
    public BidType getBidType() { return bidType; }

    /** @return {@code true} nếu đây là bid cao nhất hiện tại trong phiên. */
    public boolean isWinning() { return isWinning; }

    /**
     * Cập nhật trạng thái dẫn đầu của giao dịch.
     * Auction gọi với {@code true} khi bid vượt lên dẫn đầu, {@code false} khi bị vượt qua.
     *
     * @param isWinning {@code true} nếu đây là bid đang thắng
     */
    public void setWinning(boolean isWinning) {
        this.isWinning = isWinning;
        markUpdated();
    }

    /** In thông tin chi tiết giao dịch ra console. */
    @Override
    public void printInfo() {
        System.out.println("BidTransaction{");
        System.out.println("  id        = " + getId());
        System.out.println("  auctionId = " + auctionId);
        System.out.println("  bidderId  = " + bidderId);
        System.out.printf( "  amount    = %.2f%n", amount);
        System.out.println("  timestamp = " + timestamp);
        System.out.println("  bidType   = " + bidType);
        System.out.println("  isWinning = " + isWinning);
        System.out.println("}");
    }

    /** @return Chuỗi dạng {@code "BidTransaction{bidderId='...', amount=..., isWinning=...}"}. */
    @Override
    public String toString() {
        return "BidTransaction{bidderId='" + bidderId + "', amount=" + amount
                + ", bidType=" + bidType + ", isWinning=" + isWinning + ", timestamp=" + timestamp + '}';
    }
}
