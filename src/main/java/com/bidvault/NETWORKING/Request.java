package com.bidvault.NETWORKING;

import java.io.Serial;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * Lớp Request — đóng gói yêu cầu từ Client → Server.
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
public class Request implements Serializable {

    /** Hằng số phiên bản serialization — tránh {@code InvalidClassException}. */
    @Serial
    private static final long serialVersionUID = 1L;

    /** Loại yêu cầu, xác định Server cần làm gì. */
    private final RequestType type;

    /**
     * Tập tham số của yêu cầu dưới dạng key-value.
     * Ví dụ với {@code PLACE_BID}: {@code {"auctionId": "abc", "amount": 500000.0}}.
     */
    private final Map<String, Object> params;

    /** ID của User thực hiện yêu cầu — null nếu chưa đăng nhập (LOGIN, REGISTER). */
    private String userId;

    /**
     * Tạo Request với loại yêu cầu cho trước.
     *
     * @param type Loại yêu cầu, không được null
     */
    public Request(RequestType type) {
        this.type   = type;
        this.params = new HashMap<>();
    }

    /**
     * Thêm một tham số vào Request.
     *
     * <p>Ví dụ: {@code request.addParam("auctionId", "abc-123")}.</p>
     *
     * @param key   Tên tham số, không được null
     * @param value Giá trị tham số, phải {@link Serializable}
     */
    public void addParam(String key, Object value) { params.put(key, value); }

    /**
     * Lấy giá trị một tham số theo tên.
     *
     * @param key Tên tham số cần lấy
     * @return Giá trị tham số, hoặc {@code null} nếu không tìm thấy
     */
    public Object getParam(String key) { return params.get(key); }

    /** @return Loại yêu cầu ({@link RequestType}). */
    public RequestType getType() { return type; }

    /** @return Toàn bộ map tham số. */
    public Map<String, Object> getParams() { return params; }

    /** @return ID người dùng gửi request, có thể null. */
    public String getUserId() { return userId; }

    /**
     * Gán ID người dùng cho Request (thường được set bởi {@link ClientHandler}
     * sau khi xác thực).
     *
     * @param userId ID người dùng đã xác thực
     */
    public void setUserId(String userId) { this.userId = userId; }

    /** @return Chuỗi dạng {@code "Request{type=..., userId='...', params={...}}"}. */
    @Override
    public String toString() {
        return "Request{type=" + type + ", userId='" + userId + "', params=" + params + '}';
    }
}
