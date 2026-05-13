package com.bidvault.NETWORKING; // Khai báo package chứa các lớp liên quan đến giao tiếp mạng



import java.io.Serial;
import java.io.Serializable; // Import để Request có thể truyền qua ObjectOutputStream
import java.util.HashMap;    // Import HashMap để lưu tham số yêu cầu
import java.util.Map;        // Import interface Map

/**
 * Lớp Request - đóng gói yêu cầu từ Client → Server.
 *
 * <p>Mỗi hành động của người dùng (đăng nhập, đặt giá, tạo sản phẩm...)
 * được đóng gói thành một {@code Request} và gửi lên Server qua
 * {@code ObjectOutputStream}. Server giải mã dựa vào {@link RequestType}
 * và điều phối đến controller phù hợp.</p>
 *
 * <p>Tham số của yêu cầu được lưu trong {@code Map<String, Object>} để linh hoạt:
 * mỗi loại request có bộ tham số khác nhau.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see RequestType
 * @see Response
 */
public class Request implements Serializable { // Serializable: bắt buộc để gửi qua ObjectOutputStream

    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialization

    /** Loại yêu cầu, xác định Server cần làm gì. */
    private final RequestType type; // Loại yêu cầu: LOGIN, PLACE_BID...

    /**
     * Tập tham số của yêu cầu dưới dạng key-value.
     * Ví dụ với {@code PLACE_BID}: {@code {"auctionId": "abc", "amount": 500000.0}}.
     */
    private final Map<String, Object> params; // Map tham số: key là tên, value là giá trị

    /** ID của User thực hiện yêu cầu (null nếu chưa đăng nhập, ví dụ: LOGIN, REGISTER). */
    private String userId; // ID người dùng gửi request, có thể null khi chưa xác thực

    /**
     * Constructor: tạo Request với loại yêu cầu cho trước.
     *
     * @param type Loại yêu cầu, không được null.
     */
    public Request(RequestType type) { // Constructor: khởi tạo với loại yêu cầu
        this.type = type;               // Gán loại yêu cầu
        this.params = new HashMap<>();  // Khởi tạo map tham số rỗng, sẽ được thêm sau
    }

    /**
     * Thêm một tham số vào Request.
     *
     * <p>Ví dụ: {@code request.addParam("auctionId", "abc-123")}.</p>
     *
     * @param key   Tên tham số, không được null.
     * @param value Giá trị tham số, phải {@link Serializable}.
     */
    public void addParam(String key, Object value) { // Thêm tham số vào map
        params.put(key, value); // Lưu cặp key-value vào map tham số
    }

    /**
     * Lấy giá trị một tham số theo tên.
     *
     * @param key Tên tham số cần lấy.
     * @return Giá trị tham số, hoặc {@code null} nếu không tìm thấy.
     */
    public Object getParam(String key) { // Lấy tham số theo key
        return params.get(key); // Trả về giá trị từ map, null nếu không có
    }

    /** @return Loại yêu cầu ({@link RequestType}). */
    public RequestType getType() { // Getter cho loại yêu cầu
        return type; // Trả về loại yêu cầu
    }

    /** @return Toàn bộ map tham số. */
    public Map<String, Object> getParams() { // Getter cho toàn bộ tham số
        return params; // Trả về map tham số
    }

    /** @return ID người dùng gửi request, có thể null. */
    public String getUserId() { // Getter cho userId
        return userId; // Trả về ID người dùng
    }

    /**
     * Gán ID người dùng cho Request (thường được set bởi {@link ClientHandler}
     * sau khi xác thực).
     *
     * @param userId ID người dùng đã xác thực.
     */
    public void setUserId(String userId) { // Setter cho userId
        this.userId = userId; // Gán ID người dùng
    }

    /** @return Chuỗi dạng {@code "Request{type=..., userId='...'}"}. */
    @Override
    public String toString() { // Biểu diễn chuỗi cho debug
        return "Request{type=" + type + ", userId='" + userId + "', params=" + params + '}';
    }
}