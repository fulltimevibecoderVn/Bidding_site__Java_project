package com.bidvault.USER_HIERACHY; // Khai báo package chứa các lớp thực thể

import com.bidvault.abstract_base_cases.Entity;

import java.util.ArrayList;   // Import ArrayList để dùng cho danh sách sản phẩm
import java.util.Collections; // Import Collections để bảo vệ danh sách khi trả về
import java.util.List;        // Import interface List để khai báo kiểu danh sách

// NOTE: Item sẽ được import khi bạn hoàn thiện class đó.
// import item.Item;

/**
 * Lớp Seller - đại diện cho người bán trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link User} và cung cấp các chức năng:</p>
 * <ul>
 *   <li>Tạo và đăng sản phẩm lên hệ thống</li>
 *   <li>Xóa sản phẩm khỏi danh sách</li>
 *   <li>Xem danh sách sản phẩm đang bán</li>
 *   <li>Theo dõi doanh thu từ các phiên đấu giá thành công</li>
 * </ul>
 *
 * <p>Cây kế thừa:</p>
 * <pre>
 *   Entity → User → Seller
 * </pre>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see User
 * @see Bidder
 * @see Admin
 */
public class Seller extends User { // Seller kế thừa User, đại diện người bán

    // =========================================================
    // FIELDS (Thuộc tính riêng của Seller)
    // =========================================================

    /**
     * Danh sách các sản phẩm mà Seller này đang đưa ra để đấu giá.
     *
     * <p>Mỗi phần tử là một {@code Item} (Electronics, Art hoặc Vehicle).
     * Dùng {@code List<Object>} tạm thời; thay bằng {@code List<Item>} khi có class Item.</p>
     */
    private List<Object> itemsForSale; // Danh sách sản phẩm đang bán (thay Object bằng Item khi có)

    /**
     * Tổng doanh thu mà Seller đã nhận được từ các phiên đấu giá thành công.
     *
     * <p>Được tăng lên khi một phiên đấu giá của Seller kết thúc với trạng thái PAID.</p>
     */
    private double revenue; // Tổng doanh thu tích lũy, ban đầu là 0.0

    // CONSTRUCTORS
    /**
     * Constructor đầy đủ: tạo Seller với id, username và password.
     *
     * <p>Role tự động được đặt là {@link UserRole#SELLER}.</p>
     *
     * @param id       Mã định danh duy nhất. Nếu null, UUID tự sinh.
     * @param username Tên đăng nhập.
     * @param password Mật khẩu.
     */
    public Seller(String id, String username, String password) { // Constructor đầy đủ
        super(id, username, password, UserRole.SELLER); // Gọi constructor User với role=SELLER
        this.itemsForSale = new ArrayList<>(); // Khởi tạo danh sách sản phẩm rỗng
        this.revenue = 0.0;                    // Doanh thu ban đầu bằng 0
    }

    /**
     * Constructor rút gọn: tự sinh UUID.
     *
     * @param username Tên đăng nhập.
     * @param password Mật khẩu.
     */
    public Seller(String username, String password) { // Constructor không cần id
        this(null, username, password); // Gọi constructor đầy đủ, id=null → tự sinh UUID
    }

    // BUSINESS METHODS (Nghiệp vụ chính)
    /**
     * Tạo một sản phẩm mới và thêm vào danh sách bán của Seller.
     *
     * <p>Phương thức này là điểm khởi đầu cho việc đăng sản phẩm.
     * Trong hệ thống hoàn chỉnh, nên dùng {@code ItemFactory} để tạo
     * đúng loại sản phẩm (Electronics, Art, Vehicle).</p>
     *
     * <p><b>Lưu ý:</b> Hiện tại trả về {@code Object} tạm thời.
     * Khi có class {@code Item}, đổi kiểu trả về thành {@code Item}.</p>
     *
     * @param name        Tên sản phẩm. Không được null hoặc rỗng.
     * @param description Mô tả chi tiết sản phẩm.
     * @param startPrice  Giá khởi điểm. Phải lớn hơn 0.
     * @return Đối tượng {@code Item} vừa được tạo, hoặc {@code null} nếu thất bại.
     */
    public Object createItem(String name, String description, double startPrice) { // Tạo và đăng sản phẩm
        // Kiểm tra đầu vào: tên sản phẩm không được rỗng
        if (name == null || name.isBlank()) { // Nếu tên null hoặc chỉ toàn khoảng trắng
            System.out.println("[ITEM] Lỗi: Tên sản phẩm không được để trống!"); // In lỗi
            return null; // Trả về null: tạo thất bại
        }

        // Kiểm tra giá khởi điểm hợp lệ
        if (startPrice <= 0) { // Giá phải dương
            System.out.println("[ITEM] Lỗi: Giá khởi điểm phải lớn hơn 0!"); // In lỗi
            return null; // Trả về null: tạo thất bại
        }

        // TODO: Dùng ItemFactory khi có:
        // Item newItem = ItemFactory.createItem(ItemCategory.OTHER, name, startPrice, params);
        // newItem.setDescription(description);
        // newItem.setSellerId(this.id);
        // itemsForSale.add(newItem);
        // markUpdated();
        // return newItem;

        // Placeholder: in thông báo và trả về null cho đến khi tích hợp Item
        System.out.println("[ITEM] Đã tạo sản phẩm: " + name + " | Giá khởi điểm: " + startPrice); // Thông báo
        markUpdated(); // Cập nhật thời gian sửa đổi của Seller
        return null;   // TODO: thay bằng newItem khi có class Item
    }

    /**
     * Xóa một sản phẩm khỏi danh sách bán dựa trên ID sản phẩm.
     *
     * <p><b>Lưu ý:</b> Không nên xóa sản phẩm khi phiên đấu giá đang chạy.
     * Logic kiểm tra này nên được thực hiện ở tầng Server.</p>
     *
     * @param itemId ID của sản phẩm muốn xóa.
     */
    public void removeItem(String itemId) { // Xóa sản phẩm theo id
        // Kiểm tra id hợp lệ
        if (itemId == null || itemId.isBlank()) { // Nếu id null hoặc rỗng
            System.out.println("[ITEM] Lỗi: ItemId không hợp lệ!"); // In lỗi
            return; // Thoát sớm
        }

        // TODO: Tìm và xóa Item có id khớp:
        // boolean removed = itemsForSale.removeIf(item -> ((Item) item).getId().equals(itemId));
        // if (removed) {
        //     System.out.println("[ITEM] Đã xóa sản phẩm: " + itemId);
        //     markUpdated();
        // } else {
        //     System.out.println("[ITEM] Không tìm thấy sản phẩm: " + itemId);
        // }

        System.out.println("[ITEM] Yêu cầu xóa sản phẩm có ID: " + itemId); // Thông báo tạm thời
    }

    /**
     * Cộng thêm doanh thu cho Seller (gọi khi phiên đấu giá kết thúc thành công).
     *
     * <p>Phương thức này được gọi bởi {@code AuctionManager} sau khi
     * phiên đấu giá chuyển sang trạng thái {@code PAID}.</p>
     *
     * @param amount Số tiền cộng thêm vào doanh thu. Phải lớn hơn 0.
     */
    public void addRevenue(double amount) { // Cộng doanh thu sau mỗi phiên đấu giá thành công
        if (amount <= 0) { // Kiểm tra số tiền hợp lệ
            System.out.println("[REVENUE] Lỗi: Số tiền doanh thu phải lớn hơn 0!"); // In lỗi
            return; // Thoát nếu không hợp lệ
        }
        this.revenue += amount; // Cộng thêm vào tổng doanh thu
        markUpdated();           // Đánh dấu đối tượng đã thay đổi
        System.out.println("[REVENUE] Doanh thu mới: " + revenue + " VNĐ"); // Thông báo
    }

    // OVERRIDE ABSTRACT METHOD
    /**
     * In thông tin của Seller ra console.
     *
     * <p>Override phương thức abstract {@code printInfo()} từ {@link Entity}/{@link User}.
     * Hiển thị thông tin đặc thù của Seller: danh sách sản phẩm và doanh thu.</p>
     */
    @Override // Ghi đè printInfo() từ Entity (thông qua User)
    public void printInfo() { // Cài đặt cụ thể cho Seller
        System.out.println("====== THÔNG TIN SELLER ======"); // In tiêu đề
        System.out.println("ID         : " + id);            // In ID từ Entity
        System.out.println("Username   : " + username);      // In username từ User
        System.out.println("Email      : " + email);         // In email từ User
        System.out.println("Họ tên     : " + fullName);      // In họ tên từ User
        System.out.println("Số SP bán  : " + itemsForSale.size()); // In số sản phẩm đang bán
        System.out.println("Doanh thu  : " + revenue + " VNĐ");    // In tổng doanh thu
        System.out.println("Đăng nhập  : " + (loggedIn ? "Có" : "Không")); // In trạng thái
        System.out.println("=============================="); // Kết thúc
    }

    // GETTERS
    /**
     * Lấy danh sách sản phẩm đang được rao bán (danh sách chỉ đọc).
     *
     * <p>Dùng {@code unmodifiableList} để tránh việc bên ngoài thêm/xóa
     * trực tiếp mà không qua {@link #createItem} hoặc {@link #removeItem}.</p>
     *
     * @return Danh sách {@code Item} không thể sửa đổi.
     */
    public List<Object> getItemsForSale() { // Getter trả về danh sách sản phẩm (chỉ đọc)
        return Collections.unmodifiableList(itemsForSale); // Bảo vệ danh sách nội bộ
    }

    /**
     * Lấy tổng doanh thu tích lũy của Seller.
     *
     * @return Tổng doanh thu (double, đơn vị VNĐ).
     */
    public double getRevenue() { // Getter cho doanh thu
        return revenue; // Trả về tổng doanh thu
    }

    /**
     * Trả về biểu diễn chuỗi của Seller, tiện cho debug.
     *
     * @return Chuỗi dạng {@code "Seller{id='...', username='...', revenue=...}"}
     */
    @Override // Override toString() từ Object
    public String toString() { // Biểu diễn chuỗi
        return "Seller{" +                          // Bắt đầu chuỗi
                "id='" + id + '\'' +                // Thêm id
                ", username='" + username + '\'' +  // Thêm username
                ", revenue=" + revenue +            // Thêm doanh thu
                '}'; // Kết thúc
    }
}