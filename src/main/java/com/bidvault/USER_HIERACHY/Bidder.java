package com.bidvault.USER_HIERACHY; // Khai báo package chứa class Bidder

import com.bidvault.abstract_base_cases.Entity; // Import lớp cha Entity (thông qua User)
import com.bidvault.AUCTION_CORE.AutoBid; // Import class AutoBid dùng cho auto bidding
import com.bidvault.AUCTION_CORE.BidTransaction; // Import class BidTransaction lưu lịch sử bid

import java.util.ArrayList;   // Import ArrayList để tạo danh sách động
import java.util.Collections; // Import Collections để tạo danh sách chỉ đọc
import java.util.List;        // Import interface List

/**
 * =========================================================
 * CLASS: Bidder
 * =========================================================
 *
 * <p>Đại diện cho người dùng tham gia đấu giá trong hệ thống.</p>
 *
 * <p><b>Kế thừa:</b></p>
 * <pre>
 * Entity → User → Bidder
 * </pre>
 *
 * <p><b>Chức năng chính:</b></p>
 * <ul>
 *   <li>Đặt giá thủ công</li>
 *   <li>Thiết lập auto-bid</li>
 *   <li>Quản lý số dư</li>
 *   <li>Lưu lịch sử giao dịch</li>
 * </ul>
 */
public class Bidder extends User { // Class Bidder kế thừa từ User

    // FIELDS

    /** Danh sách lịch sử đặt giá của bidder */
    private List<BidTransaction> bidHistory; // Lưu các giao dịch đặt giá

    /** Số dư tài khoản hiện tại */
    private double balance; // Giá trị tiền trong tài khoản

    /** Danh sách cấu hình auto-bid */
    private List<AutoBid> autoBids; // Lưu các cấu hình tự động đặt giá

    // =========================================================
    // CONSTRUCTORS
    // =========================================================

    /**
     * Constructor đầy đủ
     *
     * @param id ID của user
     * @param username tên đăng nhập
     * @param password mật khẩu
     */
    public Bidder(String id, String username, String password) { // Constructor chính
        super(id, username, password, UserRole.BIDDER); // Gọi constructor của User với role BIDDER
        this.bidHistory = new ArrayList<>(); // Khởi tạo danh sách lịch sử rỗng
        this.autoBids = new ArrayList<>();   // Khởi tạo danh sách auto-bid rỗng
        this.balance = 0.0;                  // Khởi tạo số dư = 0
    }

    /**
     * Constructor rút gọn (tự sinh ID)
     *
     * @param username tên đăng nhập
     * @param password mật khẩu
     */
    public Bidder(String username, String password) { // Constructor không cần ID
        this(null, username, password); // Gọi constructor chính
    }

    // =========================================================
    // BUSINESS METHODS
    // =========================================================

    /**
     * Đặt giá vào phiên đấu giá
     *
     * @param auction phiên đấu giá (tạm thời dùng Object)
     * @param amount số tiền đặt
     * @return true nếu thành công
     */
    public boolean placeBid(Object auction, double amount) { // Method đặt giá

        if (!this.isLoggedIn()) { // Kiểm tra user đã đăng nhập chưa
            System.out.println("[BID] Lỗi: Vui lòng đăng nhập trước khi đặt giá!"); // In lỗi
            return false; // Kết thúc nếu chưa đăng nhập
        }

        if (this.balance < amount) { // Kiểm tra đủ tiền không
            System.out.println("[BID] Lỗi: Số dư không đủ! Số dư hiện tại: " + balance); // In lỗi
            return false; // Kết thúc nếu không đủ tiền
        }

        // TODO: Gọi Auction.placeBid khi class Auction hoàn chỉnh

        System.out.println("[BID] " + username + " đặt giá " + amount + " thành công!"); // Thông báo thành công
        return true; // Trả về true
    }

    /**
     * Thiết lập auto bid cho một phiên đấu giá
     * 
     * @param auctionId ID phiên đấu giá
     * @param maxBid Giá tối đa sẵn sàng trả
     * @param increment Bước tăng giá mỗi lần
     */
    public void setAutoBid(String auctionId, double maxBid, double increment) { // Method auto bid

        if (maxBid <= 0) { // Kiểm tra maxBid hợp lệ
            System.out.println("[AUTO-BID] Lỗi: maxBid phải lớn hơn 0!"); // In lỗi
            return; // Thoát
        }

        if (increment <= 0) { // Kiểm tra increment hợp lệ
            System.out.println("[AUTO-BID] Lỗi: increment phải lớn hơn 0!"); // In lỗi
            return; // Thoát
        }

        // Xóa auto-bid cũ cho phiên này nếu có
        autoBids.removeIf(ab -> ab.getAuctionId().equals(auctionId));
        
        // Tạo AutoBid mới và thêm vào danh sách
        AutoBid autoBid = new AutoBid(this.id, auctionId, maxBid, increment);
        autoBids.add(autoBid);
        markUpdated(); // Đánh dấu cập nhật

        System.out.println("[AUTO-BID] Đã thiết lập auto-bid: maxBid=" + maxBid + ", increment=" + increment); // Thông báo
    }

    /**
     * Xóa auto bid theo auctionId
     * 
     * @param auctionId ID phiên đấu giá cần hủy auto-bid
     */
    public void removeAutoBid(String auctionId) { // Method xóa auto bid
        autoBids.removeIf(ab -> ab.getAuctionId().equals(auctionId)); // Xóa AutoBid theo auctionId
        markUpdated(); // Đánh dấu cập nhật
        System.out.println("[AUTO-BID] Đã hủy auto-bid cho phiên: " + auctionId); // Thông báo
    }

    // =========================================================
    // BALANCE METHODS
    // =========================================================

    /**
     * Nạp tiền vào tài khoản
     */
    public void addBalance(double amount) { // Method nạp tiền

        if (amount <= 0) { // Kiểm tra số tiền hợp lệ
            System.out.println("[BALANCE] Lỗi: Số tiền nạp phải lớn hơn 0!"); // In lỗi
            return; // Thoát
        }

        this.balance += amount; // Cộng tiền vào số dư
        markUpdated(); // Đánh dấu object đã thay đổi
        System.out.println("[BALANCE] Nạp tiền thành công! Số dư mới: " + balance); // In thông báo
    }

    /**
     * Trừ tiền khỏi tài khoản
     */
    public boolean deductBalance(double amount) { // Method trừ tiền

        if (amount <= 0) { // Kiểm tra hợp lệ
            System.out.println("[BALANCE] Lỗi: Số tiền trừ phải lớn hơn 0!"); // In lỗi
            return false; // Thất bại
        }

        if (this.balance < amount) { // Kiểm tra đủ tiền
            System.out.println("[BALANCE] Lỗi: Số dư không đủ!"); // In lỗi
            return false; // Thất bại
        }

        this.balance -= amount; // Trừ tiền
        markUpdated(); // Đánh dấu cập nhật
        return true; // Thành công
    }

    // =========================================================
    // OVERRIDE METHODS
    // =========================================================

    @Override
    public void printInfo() { // In thông tin bidder
        System.out.println("====== THÔNG TIN BIDDER ======"); // Tiêu đề
        System.out.println("ID       : " + id); // In ID
        System.out.println("Username : " + username); // In username
        System.out.println("Email    : " + email); // In email
        System.out.println("Họ tên   : " + fullName); // In tên
        System.out.println("Số dư    : " + balance + " VNĐ"); // In số dư
        System.out.println("Số lần đặt giá: " + bidHistory.size()); // In số lần bid
        System.out.println("Đăng nhập: " + (loggedIn ? "Có" : "Không")); // In trạng thái login
        System.out.println("=============================="); // Kết thúc
    }

    // =========================================================
    // GETTERS
    // =========================================================

    public List<BidTransaction> getBidHistory() { // Getter lịch sử
        return Collections.unmodifiableList(bidHistory); // Trả danh sách chỉ đọc
    }

    public double getBalance() { // Getter balance
        return balance; // Trả về số dư
    }

    public List<AutoBid> getAutoBids() { // Getter auto bids
        return Collections.unmodifiableList(autoBids); // Trả danh sách chỉ đọc
    }

    @Override
    public String toString() { // Override toString
        return "Bidder{" + // Chuỗi bắt đầu
                "id='" + id + '\'' + // Thêm ID
                ", username='" + username + '\'' + // Thêm username
                ", balance=" + balance + // Thêm balance
                '}'; // Kết thúc chuỗi
    }
}