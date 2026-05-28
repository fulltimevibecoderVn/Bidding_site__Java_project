package com.bidvault.domain.user;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Seller — đại diện cho người bán trong hệ thống đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Seller extends User {

    private List<Object> itemsForSale;
    private double revenue;

    public Seller(String id, String username, String password) {
        super(id, username, password, UserRole.SELLER);
        this.itemsForSale = new ArrayList<>();
        this.revenue      = 0.0;
    }

    public Seller(String username, String password) {
        this(null, username, password);
    }

    public Object createItem(String name, String description, double startPrice) {
        if (name == null || name.isBlank()) {
            System.out.println("[ITEM] Lỗi: Tên sản phẩm không được để trống!");
            return null;
        }
        if (startPrice <= 0) {
            System.out.println("[ITEM] Lỗi: Giá khởi điểm phải lớn hơn 0!");
            return null;
        }
        System.out.println("[ITEM] Đã tạo sản phẩm: " + name + " | Giá khởi điểm: " + startPrice);
        markUpdated();
        return null;
    }

    public void removeItem(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            System.out.println("[ITEM] Lỗi: ItemId không hợp lệ!");
            return;
        }
        System.out.println("[ITEM] Yêu cầu xóa sản phẩm có ID: " + itemId);
    }

    public void addRevenue(double amount) {
        if (amount <= 0) {
            System.out.println("[REVENUE] Lỗi: Số tiền doanh thu phải lớn hơn 0!");
            return;
        }
        this.revenue += amount;
        markUpdated();
        System.out.println("[REVENUE] Doanh thu mới: " + revenue + " VNĐ");
    }

    @Override
    public void printInfo() {
        System.out.println("====== THÔNG TIN SELLER ======");
        System.out.println("ID         : " + id);
        System.out.println("Username   : " + username);
        System.out.println("Email      : " + email);
        System.out.println("Họ tên     : " + fullName);
        System.out.println("Số SP bán  : " + itemsForSale.size());
        System.out.println("Doanh thu  : " + revenue + " VNĐ");
        System.out.println("Đăng nhập  : " + (loggedIn ? "Có" : "Không"));
        System.out.println("==============================");
    }

    public List<Object> getItemsForSale() {
        return Collections.unmodifiableList(itemsForSale);
    }

    public double getRevenue() { return revenue; }

    @Override
    public String toString() {
        return "Seller{id='" + id + "', username='" + username + "', revenue=" + revenue + '}';
    }
}
