package com.bidvault.AUCTION_CORE; // Khai báo package chứa toàn bộ logic trung tâm của hệ thống đấu giá

import com.bidvault.abstract_base_cases.Entity; // Import lớp Entity để kế thừa id, createdAt, updatedAt

import java.time.LocalDateTime; // Import kiểu ngày giờ hiện đại của Java

/**
 * Lớp BidTransaction - đại diện cho một lần đặt giá được ghi nhận chính thức.
 *
 * <p>Mỗi khi {@link Auction#placeBid(String, double)} chấp nhận một giá đặt hợp lệ,
 * một {@code BidTransaction} mới được tạo ra và lưu vào:</p>
 * <ul>
 *   <li>{@code Auction.bidHistory} – lịch sử tất cả giá đặt của phiên</li>
 *   <li>{@code Bidder.bidHistory} – lịch sử đặt giá của từng Bidder</li>
 * </ul>
 *
 * <p>Lớp này kế thừa {@link Entity} để có sẵn {@code id}, {@code createdAt},
 * {@code updatedAt} mà không cần khai báo lại.</p>
 *
 * <p>Cây kế thừa:</p>
 * <pre>
 *   Entity → BidTransaction
 * </pre>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 * @see BidEvent
 * @see BidType
 */
public class BidTransaction extends Entity { // Kế thừa Entity để có id, thời gian tạo/cập nhật

    /**
     * ID của phiên đấu giá mà giao dịch này thuộc về.
     * Dùng String ID (không phải tham chiếu {@code Auction}) để tránh circular reference khi serialize.
     */
    private final String auctionId; // ID phiên đấu giá, bất biến sau khi tạo

    /**
     * ID của Bidder đã thực hiện lần đặt giá này.
     * Dùng String ID (không phải tham chiếu {@code Bidder}) để tránh circular reference khi serialize.
     */
    private final String bidderId; // ID người đặt giá, bất biến sau khi tạo

    /**
     * Số tiền của lần đặt giá này (đơn vị: VNĐ hoặc USD).
     * Đã được kiểm tra hợp lệ trước khi tạo BidTransaction (> currentPrice của phiên).
     */
    private final double amount; // Số tiền đặt giá, luôn hợp lệ và bất biến

    /**
     * Thời điểm lần đặt giá này được hệ thống ghi nhận.
     * Quan trọng để phân giải xung đột khi hai bid có cùng số tiền.
     */
    private final LocalDateTime timestamp; // Thời điểm đặt giá, dùng để phân giải tranh chấp

    /**
     * Phân loại nguồn gốc của lần đặt giá này.
     *
     * @see BidType
     */
    private final BidType bidType; // Loại bid: MANUAL (tay), AUTO (tự động), SYSTEM (hệ thống)

    /**
     * Cờ đánh dấu đây có phải là bid đang dẫn đầu phiên hay không.
     *
     * <p>Chỉ có một BidTransaction trong mỗi phiên có {@code isWinning = true}
     * tại một thời điểm. Khi có bid mới cao hơn, bid cũ bị đặt lại thành {@code false}.</p>
     *
     * <p>Cần {@code volatile} vì nhiều thread có thể đọc/ghi cờ này đồng thời.</p>
     */
    private volatile boolean isWinning; // true nếu đây là bid cao nhất hiện tại; volatile để thread-safe

    /**
     * Constructor chính: tạo một giao dịch đặt giá mới.
     *
     * <p>ID tự động được sinh bởi {@link Entity#Entity()} (dùng UUID).
     * Loại bid mặc định là {@code MANUAL} (người tự đặt).</p>
     *
     * @param auctionId ID phiên đấu giá, không được null
     * @param bidderId  ID người đặt giá, không được null
     * @param amount    Số tiền đặt giá, phải lớn hơn giá hiện tại của phiên
     */
    public BidTransaction(String auctionId, String bidderId, double amount) { // Constructor cơ bản: mặc định là MANUAL bid
        super(); // Gọi Entity() để sinh UUID tự động và gán createdAt/updatedAt
        this.auctionId = auctionId;         // Gán ID phiên đấu giá
        this.bidderId = bidderId;           // Gán ID người đặt giá
        this.amount = amount;               // Gán số tiền đặt giá
        this.timestamp = LocalDateTime.now(); // Ghi lại thời điểm đặt giá ngay khi tạo object
        this.bidType = BidType.MANUAL;      // Mặc định là đặt tay; dùng constructor bên dưới để chỉ định loại khác
        this.isWinning = false;             // Ban đầu chưa biết có thắng không, Auction sẽ cập nhật sau
    }

    /**
     * Constructor mở rộng: tạo giao dịch với loại bid được chỉ định.
     *
     * <p>Dùng khi cần phân biệt bid tự động (Auto-Bid) với bid thủ công.</p>
     *
     * @param auctionId ID phiên đấu giá, không được null
     * @param bidderId  ID người đặt giá, không được null
     * @param amount    Số tiền đặt giá, phải hợp lệ
     * @param bidType   Phân loại nguồn gốc bid, không được null
     */
    public BidTransaction(String auctionId, String bidderId, // Constructor mở rộng: cho phép chỉ định BidType
                          double amount, BidType bidType) {
        super(); // Gọi Entity() để sinh UUID tự động
        this.auctionId = auctionId;         // Gán ID phiên đấu giá
        this.bidderId = bidderId;           // Gán ID người đặt giá
        this.amount = amount;               // Gán số tiền đặt giá
        this.timestamp = LocalDateTime.now(); // Ghi lại thời điểm đặt giá
        this.bidType = bidType;             // Gán loại bid (MANUAL / AUTO / SYSTEM)
        this.isWinning = false;             // Khởi tạo chưa thắng, Auction sẽ cập nhật
    }

    /**
     * Lấy ID phiên đấu giá mà giao dịch này thuộc về.
     *
     * @return Chuỗi ID phiên đấu giá
     */
    public String getAuctionId() { // Getter: trả về ID phiên đấu giá
        return auctionId; // Trả về ID phiên đấu giá
    }

    /**
     * Lấy ID của Bidder đã thực hiện lần đặt giá này.
     *
     * @return Chuỗi ID Bidder
     */
    public String getBidderId() { // Getter: trả về ID người đặt giá
        return bidderId; // Trả về ID người đặt giá
    }

    /**
     * Lấy số tiền của lần đặt giá này.
     *
     * @return Số tiền dương, đã được kiểm tra hợp lệ trước khi tạo object
     */
    public double getAmount() { // Getter: trả về số tiền đặt giá
        return amount; // Trả về số tiền đặt giá
    }

    /**
     * Lấy thời điểm lần đặt giá được ghi nhận.
     *
     * @return {@link LocalDateTime} không bao giờ null
     */
    public LocalDateTime getTimestamp() { // Getter: trả về thời điểm đặt giá
        return timestamp; // Trả về thời điểm đặt giá
    }

    /**
     * Lấy loại của lần đặt giá này.
     *
     * @return {@link BidType} cho biết MANUAL, AUTO hay SYSTEM
     */
    public BidType getBidType() { // Getter: trả về loại bid
        return bidType; // Trả về loại bid (MANUAL, AUTO, SYSTEM)
    }

    /**
     * Kiểm tra xem đây có phải là bid đang dẫn đầu phiên hay không.
     *
     * @return {@code true} nếu đây là bid cao nhất hiện tại
     */
    public boolean isWinning() { // Getter: kiểm tra bid có đang thắng không
        return isWinning; // Trả về trạng thái thắng/thua
    }

    /**
     * Cập nhật trạng thái dẫn đầu của giao dịch.
     *
     * <p>Được gọi bởi {@link Auction}:</p>
     * <ul>
     *   <li>Gọi với {@code true} khi bid này vừa vượt lên dẫn đầu</li>
     *   <li>Gọi với {@code false} khi có bid mới cao hơn xuất hiện</li>
     * </ul>
     *
     * @param isWinning {@code true} nếu đây là bid đang thắng, {@code false} nếu đã bị vượt
     */
    public void setWinning(boolean isWinning) { // Setter: cập nhật trạng thái dẫn đầu
        this.isWinning = isWinning; // Cập nhật cờ thắng/thua
        markUpdated(); // Đánh dấu đối tượng đã được cập nhật (từ Entity)
    }

    /**
     * In thông tin chi tiết của giao dịch ra console.
     *
     * <p>Hiển thị: auctionId, bidderId, số tiền, thời điểm, loại bid, trạng thái thắng.</p>
     */
    @Override // Bắt buộc override vì Entity khai báo abstract printInfo()
    public void printInfo() { // In thông tin giao dịch ra console
        System.out.println("BidTransaction{"); // Bắt đầu in thông tin
        System.out.println("  id        = " + getId()); // In ID giao dịch từ Entity
        System.out.println("  auctionId = " + auctionId); // In ID phiên đấu giá
        System.out.println("  bidderId  = " + bidderId); // In ID người đặt giá
        System.out.printf("  amount    = %.2f%n", amount); // In số tiền, định dạng 2 chữ số thập phân
        System.out.println("  timestamp = " + timestamp); // In thời điểm đặt giá
        System.out.println("  bidType   = " + bidType); // In loại bid
        System.out.println("  isWinning = " + isWinning); // In trạng thái thắng/thua
        System.out.println("}"); // Kết thúc in thông tin
    }

    /**
     * Trả về chuỗi mô tả ngắn gọn, hữu ích khi debug.
     *
     * @return Chuỗi dạng {@code "BidTransaction{bidderId='...', amount=..., isWinning=...}"}
     */
    @Override // Ghi đè toString() từ Object
    public String toString() { // Phương thức trả về mô tả ngắn gọn của giao dịch
        return "BidTransaction{" +                       // Bắt đầu chuỗi
                "bidderId='" + bidderId + '\'' +         // Thêm ID người đặt giá
                ", amount=" + amount +                   // Thêm số tiền
                ", bidType=" + bidType +                 // Thêm loại bid
                ", isWinning=" + isWinning +             // Thêm trạng thái thắng
                ", timestamp=" + timestamp +             // Thêm thời điểm
                '}';                                     // Kết thúc chuỗi
    }
}