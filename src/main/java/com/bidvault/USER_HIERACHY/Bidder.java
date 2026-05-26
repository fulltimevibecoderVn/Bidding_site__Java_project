package com.bidvault.USER_HIERACHY;

import com.bidvault.AUCTION_CORE.AutoBid;
import com.bidvault.AUCTION_CORE.BidTransaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Bidder — đại diện cho người đặt giá trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link User}, bổ sung các chức năng:</p>
 * <ul>
 *   <li>Đặt giá thủ công ({@link #placeBid(Object, double)})</li>
 *   <li>Thiết lập / hủy auto-bid ({@link #setAutoBid}, {@link #removeAutoBid})</li>
 *   <li>Quản lý số dư tài khoản ({@link #addBalance}, {@link #deductBalance})</li>
 *   <li>Lưu lịch sử giao dịch ({@link #getBidHistory()})</li>
 * </ul>
 *
 * <p>Cây kế thừa: {@code Entity → User → Bidder}</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Bidder extends User {

    /** Danh sách lịch sử đặt giá, lưu các {@link BidTransaction} đã được chấp nhận. */
    private List<BidTransaction> bidHistory;

    /** Số dư tài khoản hiện tại (đơn vị: VNĐ). */
    private double balance;

    /** Danh sách cấu hình auto-bid đang hoạt động cho các phiên khác nhau. */
    private List<AutoBid> autoBids;

    /**
     * Tạo Bidder với ID, username và password.
     * Role tự động đặt là {@link UserRole#BIDDER}.
     *
     * @param id       ID người dùng (null → tự sinh UUID)
     * @param username Tên đăng nhập
     * @param password Mật khẩu (đã hash)
     */
    public Bidder(String id, String username, String password) {
        super(id, username, password, UserRole.BIDDER);
        this.bidHistory = new ArrayList<>();
        this.autoBids   = new ArrayList<>();
        this.balance    = 0.0;
    }

    /**
     * Tạo Bidder không cần ID (tự sinh UUID).
     *
     * @param username Tên đăng nhập
     * @param password Mật khẩu
     */
    public Bidder(String username, String password) {
        this(null, username, password);
    }

    /**
     * Đặt giá vào phiên đấu giá.
     *
     * <p><b>Lưu ý:</b> Phương thức này là prototype OOP. Trong hệ thống thực,
     * việc đặt giá được xử lý qua {@code AuctionService} ở tầng server.</p>
     *
     * @param auction Phiên đấu giá muốn tham gia
     * @param amount  Số tiền muốn đặt
     * @return {@code true} nếu đặt giá hợp lệ (đủ điều kiện)
     */
    public boolean placeBid(Object auction, double amount) {
        if (!this.isLoggedIn()) {
            System.out.println("[BID] Lỗi: Vui lòng đăng nhập trước khi đặt giá!");
            return false;
        }
        if (this.balance < amount) {
            System.out.println("[BID] Lỗi: Số dư không đủ! Số dư hiện tại: " + balance);
            return false;
        }
        System.out.println("[BID] " + username + " đặt giá " + amount + " thành công!");
        return true;
    }

    /**
     * Thiết lập auto-bid cho một phiên đấu giá.
     * Hệ thống sẽ tự động đặt giá thay Bidder khi có người vượt qua,
     * cho đến khi chạm giới hạn {@code maxBid}.
     *
     * @param auctionId ID phiên đấu giá muốn đặt auto-bid
     * @param maxBid    Giá tối đa sẵn sàng trả — phải lớn hơn 0
     * @param increment Bước tăng giá tối thiểu mỗi lần — phải lớn hơn 0
     */
    public void setAutoBid(String auctionId, double maxBid, double increment) {
        if (maxBid <= 0) {
            System.out.println("[AUTO-BID] Lỗi: maxBid phải lớn hơn 0!");
            return;
        }
        if (increment <= 0) {
            System.out.println("[AUTO-BID] Lỗi: increment phải lớn hơn 0!");
            return;
        }
        // Xóa auto-bid cũ cho phiên này nếu có, tránh trùng lặp
        autoBids.removeIf(ab -> ab.getAuctionId().equals(auctionId));
        autoBids.add(new AutoBid(this.id, auctionId, maxBid, increment));
        markUpdated();
        System.out.println("[AUTO-BID] Đã thiết lập: maxBid=" + maxBid + ", increment=" + increment);
    }

    /**
     * Hủy auto-bid cho một phiên đấu giá cụ thể.
     *
     * @param auctionId ID phiên đấu giá cần hủy auto-bid
     */
    public void removeAutoBid(String auctionId) {
        autoBids.removeIf(ab -> ab.getAuctionId().equals(auctionId));
        markUpdated();
        System.out.println("[AUTO-BID] Đã hủy auto-bid cho phiên: " + auctionId);
    }

    /**
     * Nạp tiền vào tài khoản.
     *
     * @param amount Số tiền nạp — phải lớn hơn 0
     */
    public void addBalance(double amount) {
        if (amount <= 0) {
            System.out.println("[BALANCE] Lỗi: Số tiền nạp phải lớn hơn 0!");
            return;
        }
        this.balance += amount;
        markUpdated();
        System.out.println("[BALANCE] Nạp tiền thành công! Số dư mới: " + balance);
    }

    /**
     * Trừ tiền khỏi tài khoản (ví dụ: khi thắng đấu giá và thanh toán).
     *
     * @param amount Số tiền trừ — phải lớn hơn 0 và không vượt quá số dư
     * @return {@code true} nếu trừ thành công, {@code false} nếu không đủ tiền
     */
    public boolean deductBalance(double amount) {
        if (amount <= 0) {
            System.out.println("[BALANCE] Lỗi: Số tiền trừ phải lớn hơn 0!");
            return false;
        }
        if (this.balance < amount) {
            System.out.println("[BALANCE] Lỗi: Số dư không đủ!");
            return false;
        }
        this.balance -= amount;
        markUpdated();
        return true;
    }

    /** In thông tin Bidder ra console, bao gồm số dư và số lần đặt giá. */
    @Override
    public void printInfo() {
        System.out.println("====== THÔNG TIN BIDDER ======");
        System.out.println("ID       : " + id);
        System.out.println("Username : " + username);
        System.out.println("Email    : " + email);
        System.out.println("Họ tên   : " + fullName);
        System.out.println("Số dư    : " + balance + " VNĐ");
        System.out.println("Số lần đặt giá: " + bidHistory.size());
        System.out.println("Đăng nhập: " + (loggedIn ? "Có" : "Không"));
        System.out.println("==============================");
    }

    /**
     * @return Danh sách lịch sử đặt giá (chỉ đọc, không thể sửa từ ngoài).
     */
    public List<BidTransaction> getBidHistory() {
        return Collections.unmodifiableList(bidHistory);
    }

    /** @return Số dư tài khoản hiện tại (VNĐ). */
    public double getBalance() { return balance; }

    /**
     * @return Danh sách cấu hình auto-bid đang hoạt động (chỉ đọc).
     */
    public List<AutoBid> getAutoBids() {
        return Collections.unmodifiableList(autoBids);
    }

    /** @return Chuỗi dạng {@code "Bidder{id='...', username='...', balance=...}"}. */
    @Override
    public String toString() {
        return "Bidder{id='" + id + "', username='" + username + "', balance=" + balance + '}';
    }
}
