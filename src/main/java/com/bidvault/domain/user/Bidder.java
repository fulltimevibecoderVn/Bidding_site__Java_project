package com.bidvault.domain.user;

import com.bidvault.domain.auction.AutoBid;
import com.bidvault.domain.auction.BidTransaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Bidder — đại diện cho người đặt giá trong hệ thống đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Bidder extends User {

    private List<BidTransaction> bidHistory;
    private double balance;
    private List<AutoBid> autoBids;

    public Bidder(String id, String username, String password) {
        super(id, username, password, UserRole.BIDDER);
        this.bidHistory = new ArrayList<>();
        this.autoBids   = new ArrayList<>();
        this.balance    = 0.0;
    }

    public Bidder(String username, String password) {
        this(null, username, password);
    }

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

    public void setAutoBid(String auctionId, double maxBid, double increment) {
        if (maxBid <= 0) {
            System.out.println("[AUTO-BID] Lỗi: maxBid phải lớn hơn 0!");
            return;
        }
        if (increment <= 0) {
            System.out.println("[AUTO-BID] Lỗi: increment phải lớn hơn 0!");
            return;
        }
        autoBids.removeIf(ab -> ab.getAuctionId().equals(auctionId));
        autoBids.add(new AutoBid(this.id, auctionId, maxBid, increment));
        markUpdated();
        System.out.println("[AUTO-BID] Đã thiết lập: maxBid=" + maxBid + ", increment=" + increment);
    }

    public void removeAutoBid(String auctionId) {
        autoBids.removeIf(ab -> ab.getAuctionId().equals(auctionId));
        markUpdated();
        System.out.println("[AUTO-BID] Đã hủy auto-bid cho phiên: " + auctionId);
    }

    public void addBalance(double amount) {
        if (amount <= 0) {
            System.out.println("[BALANCE] Lỗi: Số tiền nạp phải lớn hơn 0!");
            return;
        }
        this.balance += amount;
        markUpdated();
        System.out.println("[BALANCE] Nạp tiền thành công! Số dư mới: " + balance);
    }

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

    public List<BidTransaction> getBidHistory() {
        return Collections.unmodifiableList(bidHistory);
    }

    public double getBalance() { return balance; }

    public List<AutoBid> getAutoBids() {
        return Collections.unmodifiableList(autoBids);
    }

    @Override
    public String toString() {
        return "Bidder{id='" + id + "', username='" + username + "', balance=" + balance + '}';
    }
}
