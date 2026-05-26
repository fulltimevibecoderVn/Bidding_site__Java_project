package com.bidvault.USER_HIERACHY;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lớp Seller — đại diện cho người bán trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link User} và cung cấp các chức năng:</p>
 * <ul>
 *   <li>Tạo sản phẩm đưa ra đấu giá ({@link #createItem})</li>
 *   <li>Xóa sản phẩm khỏi danh sách ({@link #removeItem})</li>
 *   <li>Theo dõi tổng doanh thu ({@link #addRevenue})</li>
 * </ul>
 *
 * <p>Cây kế thừa: {@code Entity → User → Seller}</p>
 *
 * <p><b>Lưu ý:</b> Các phương thức trong lớp này là prototype OOP phục vụ yêu cầu
 * học thuật. Trong hệ thống thực, việc tạo/xóa sản phẩm được xử lý qua
 * {@code ItemRepository} ở tầng DATA.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see User
 */
public class Seller extends User {

    /**
     * Danh sách các sản phẩm mà Seller đang đưa ra đấu giá.
     * Dùng {@code List<Object>} vì tầng domain và tầng UI dùng các class Item khác nhau.
     */
    private List<Object> itemsForSale;

    /**
     * Tổng doanh thu tích lũy từ các phiên đấu giá thành công (đơn vị: VNĐ).
     * Được tăng lên khi một phiên của Seller chuyển sang trạng thái PAID.
     */
    private double revenue;

    /**
     * Tạo Seller với đầy đủ thông tin.
     * Role tự động đặt là {@link UserRole#SELLER}.
     *
     * @param id       ID người dùng (null → tự sinh UUID)
     * @param username Tên đăng nhập
     * @param password Mật khẩu (đã hash)
     */
    public Seller(String id, String username, String password) {
        super(id, username, password, UserRole.SELLER);
        this.itemsForSale = new ArrayList<>();
        this.revenue      = 0.0;
    }

    /**
     * Tạo Seller không cần ID (tự sinh UUID).
     *
     * @param username Tên đăng nhập
     * @param password Mật khẩu
     */
    public Seller(String username, String password) {
        this(null, username, password);
    }

    /**
     * Tạo một sản phẩm mới và thêm vào danh sách bán của Seller.
     *
     * <p><b>Lưu ý:</b> Trong hệ thống thực, dùng {@code ItemFactory} kết hợp
     * {@code ItemRepository} để tạo và lưu sản phẩm. Phương thức này là prototype.</p>
     *
     * @param name        Tên sản phẩm — không được null hoặc rỗng
     * @param description Mô tả chi tiết sản phẩm
     * @param startPrice  Giá khởi điểm — phải lớn hơn 0
     * @return Đối tượng Item vừa tạo (hiện trả về {@code null} vì chưa tích hợp đầy đủ)
     */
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

    /**
     * Xóa một sản phẩm khỏi danh sách bán dựa trên ID.
     *
     * <p><b>Lưu ý:</b> Không nên xóa khi phiên đấu giá đang RUNNING.
     * Kiểm tra trạng thái phiên phải được thực hiện ở tầng Service/Server.</p>
     *
     * @param itemId ID của sản phẩm muốn xóa
     */
    public void removeItem(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            System.out.println("[ITEM] Lỗi: ItemId không hợp lệ!");
            return;
        }
        System.out.println("[ITEM] Yêu cầu xóa sản phẩm có ID: " + itemId);
    }

    /**
     * Cộng thêm doanh thu cho Seller (gọi khi phiên đấu giá kết thúc và thanh toán thành công).
     *
     * @param amount Số tiền cộng thêm — phải lớn hơn 0
     */
    public void addRevenue(double amount) {
        if (amount <= 0) {
            System.out.println("[REVENUE] Lỗi: Số tiền doanh thu phải lớn hơn 0!");
            return;
        }
        this.revenue += amount;
        markUpdated();
        System.out.println("[REVENUE] Doanh thu mới: " + revenue + " VNĐ");
    }

    /** In thông tin Seller ra console, bao gồm số sản phẩm và doanh thu. */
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

    /**
     * @return Danh sách sản phẩm đang rao bán (chỉ đọc, không sửa được từ ngoài).
     */
    public List<Object> getItemsForSale() {
        return Collections.unmodifiableList(itemsForSale);
    }

    /** @return Tổng doanh thu tích lũy (VNĐ). */
    public double getRevenue() { return revenue; }

    /** @return Chuỗi dạng {@code "Seller{id='...', username='...', revenue=...}"}. */
    @Override
    public String toString() {
        return "Seller{id='" + id + "', username='" + username + "', revenue=" + revenue + '}';
    }
}
