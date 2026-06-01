package com.bidvault.domain.user;

import com.bidvault.domain.auction.AutoBid;
import com.bidvault.domain.auction.BidTransaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Bidder — đại diện cho người đặt giá trong hệ thống đấu giá.
 *
 * <p><b>OOP — Inheritance:</b> Kế thừa User, thêm các chức năng riêng của người đặt giá:
 * lịch sử đặt giá, số dư tài khoản, và danh sách auto-bid đang hoạt động.</p>
 *
 * <p><b>Luồng sử dụng thực tế:</b>
 * <pre>
 *   1. Bidder đăng nhập → AuthService.login() trả về đối tượng Bidder
 *   2. Bidder xem danh sách phiên đấu giá → DashboardBidderController
 *   3. Bidder đặt giá → ServerClient → AuctionService.placeBid()
 *   4. Nếu bật Auto-Bid → AutoBidRepository lưu + AuctionService xử lý nền
 * </pre>
 * </p>
 */
public class Bidder extends User {

    /**
     * Lịch sử các lần đặt giá của Bidder này.
     * Mỗi phần tử là một {@link BidTransaction} ghi nhận: phiên nào, bao nhiêu tiền, khi nào.
     * ArrayList vì chỉ cần duyệt tuần tự, không cần tìm kiếm nhanh.
     */
    private List<BidTransaction> bidHistory;

    /**
     * Số dư tài khoản (VNĐ).
     * Trong phiên bản hiện tại chưa tích hợp thanh toán thật — giữ để mô phỏng logic.
     */
    private double balance;

    /**
     * Danh sách cấu hình Auto-Bid đang hoạt động.
     * Mỗi {@link AutoBid} ứng với một phiên đấu giá cụ thể.
     * Thực tế được lưu trong DB bảng auto_bids, danh sách này là cache in-memory.
     */
    private List<AutoBid> autoBids;

    /**
     * Constructor đầy đủ — dùng khi tái tạo Bidder từ database (có sẵn ID).
     *
     * @param id       UUID từ DB
     * @param username Tên đăng nhập
     * @param password Mật khẩu đã hash SHA-256
     */
    public Bidder(String id, String username, String password) {
        super(id, username, password, UserRole.BIDDER); // Gọi User(id, username, password, role)
        this.bidHistory = new ArrayList<>(); // Khởi tạo rỗng — lịch sử sẽ load từ DB khi cần
        this.autoBids   = new ArrayList<>(); // Khởi tạo rỗng — auto-bid load từ AutoBidRepository
        this.balance    = 0.0;              // Số dư khởi điểm = 0
    }

    /**
     * Constructor rút gọn — dùng khi tạo Bidder mới (chưa có ID).
     * UUID sẽ tự sinh bởi Entity().
     */
    public Bidder(String username, String password) {
        this(null, username, password); // Truyền null → Entity tự sinh UUID
    }

    /**
     * Đặt giá vào một phiên đấu giá.
     *
     * <p><b>Lưu ý:</b> Phương thức này là phiên bản domain-layer đơn giản,
     * chỉ kiểm tra đăng nhập và số dư. Logic nghiệp vụ thực tế (kiểm tra giá,
     * anti-sniping, notify observer) nằm trong {@code Auction.placeBid()} và
     * {@code AuctionService.placeBid()}.</p>
     *
     * @param auction Object phiên đấu giá (dùng Object vì tránh circular import)
     * @param amount  Số tiền muốn đặt
     * @return true nếu đặt giá thành công
     */
    public boolean placeBid(Object auction, double amount) {
        // Kiểm tra phải đăng nhập mới được đặt giá
        if (!this.isLoggedIn()) {
            System.out.println("[BID] Lỗi: Vui lòng đăng nhập trước khi đặt giá!");
            return false;
        }
        // Kiểm tra số dư đủ để đặt giá (logic đơn giản — thực tế dùng AuctionService)
        if (this.balance < amount) {
            System.out.println("[BID] Lỗi: Số dư không đủ! Số dư hiện tại: " + balance);
            return false;
        }
        System.out.println("[BID] " + username + " đặt giá " + amount + " thành công!");
        return true;
    }

    /**
     * Thiết lập Auto-Bid cho một phiên đấu giá.
     *
     * <p>Nếu đã có Auto-Bid cũ cho phiên này, xóa đi và thay bằng cấu hình mới.
     * Thực tế gọi {@code AutoBidRepository.save()} để lưu xuống DB.</p>
     *
     * @param auctionId ID phiên đấu giá muốn bật auto-bid
     * @param maxBid    Giá tối đa chấp nhận — hệ thống không đặt vượt ngưỡng này
     * @param increment Bước tăng giá mỗi lần auto-bid kích hoạt (phải > 0)
     */
    public void setAutoBid(String auctionId, double maxBid, double increment) {
        // Validate maxBid
        if (maxBid <= 0) {
            System.out.println("[AUTO-BID] Lỗi: maxBid phải lớn hơn 0!");
            return;
        }
        // Validate increment
        if (increment <= 0) {
            System.out.println("[AUTO-BID] Lỗi: increment phải lớn hơn 0!");
            return;
        }
        // Xóa auto-bid cũ cho cùng phiên (nếu có) để tránh trùng lặp
        autoBids.removeIf(ab -> ab.getAuctionId().equals(auctionId));

        // Tạo AutoBid mới và thêm vào danh sách
        autoBids.add(new AutoBid(this.id, auctionId, maxBid, increment));
        markUpdated(); // Ghi nhận thời điểm thay đổi
        System.out.println("[AUTO-BID] Đã thiết lập: maxBid=" + maxBid + ", increment=" + increment);
    }

    /**
     * Hủy Auto-Bid cho một phiên đấu giá cụ thể.
     * Xóa khỏi danh sách in-memory; DB sẽ cập nhật qua AutoBidRepository.
     *
     * @param auctionId ID phiên muốn hủy auto-bid
     */
    public void removeAutoBid(String auctionId) {
        autoBids.removeIf(ab -> ab.getAuctionId().equals(auctionId)); // Xóa theo auctionId
        markUpdated();
        System.out.println("[AUTO-BID] Đã hủy auto-bid cho phiên: " + auctionId);
    }

    /**
     * Nạp tiền vào số dư tài khoản (mô phỏng thanh toán).
     *
     * @param amount Số tiền nạp — phải > 0
     */
    public void addBalance(double amount) {
        if (amount <= 0) {
            System.out.println("[BALANCE] Lỗi: Số tiền nạp phải lớn hơn 0!");
            return;
        }
        this.balance += amount; // Cộng dồn vào số dư hiện tại
        markUpdated();
        System.out.println("[BALANCE] Nạp tiền thành công! Số dư mới: " + balance);
    }

    /**
     * Trừ tiền từ số dư tài khoản (khi thanh toán sau đấu giá thắng).
     *
     * @param amount Số tiền trừ — phải > 0 và <= balance hiện tại
     * @return true nếu trừ thành công, false nếu không đủ số dư
     */
    public boolean deductBalance(double amount) {
        if (amount <= 0) {
            System.out.println("[BALANCE] Lỗi: Số tiền trừ phải lớn hơn 0!");
            return false;
        }
        if (this.balance < amount) {
            System.out.println("[BALANCE] Lỗi: Số dư không đủ!"); // Không đủ tiền
            return false;
        }
        this.balance -= amount; // Trừ số dư
        markUpdated();
        return true;
    }

    /**
     * In thông tin Bidder ra console (override từ User).
     * Hiển thị: ID, username, email, họ tên, số dư, số lần đặt giá, trạng thái đăng nhập.
     */
    @Override
    public void printInfo() {
        System.out.println("====== THÔNG TIN BIDDER ======");
        System.out.println("ID       : " + id);
        System.out.println("Username : " + username);
        System.out.println("Email    : " + email);
        System.out.println("Họ tên   : " + fullName);
        System.out.println("Số dư    : " + balance + " VNĐ");
        System.out.println("Số lần đặt giá: " + bidHistory.size()); // Kích thước lịch sử bid
        System.out.println("Đăng nhập: " + (loggedIn ? "Có" : "Không"));
        System.out.println("==============================");
    }

    // ── Getters ───────────────────────────────────────────────────────────────

    /**
     * @return Lịch sử đặt giá — trả về bản sao read-only để tránh sửa ngoài ý muốn.
     */
    public List<BidTransaction> getBidHistory() {
        return Collections.unmodifiableList(bidHistory); // Wrap bảo vệ — không thể add/remove từ ngoài
    }

    /** @return Số dư tài khoản hiện tại (VNĐ). */
    public double getBalance() { return balance; }

    /**
     * @return Danh sách Auto-Bid — trả về bản sao read-only.
     */
    public List<AutoBid> getAutoBids() {
        return Collections.unmodifiableList(autoBids); // Wrap bảo vệ
    }

    /** @return Chuỗi tóm tắt Bidder{id, username, balance}. */
    @Override
    public String toString() {
        return "Bidder{id='" + id + "', username='" + username + "', balance=" + balance + '}';
    }
}
