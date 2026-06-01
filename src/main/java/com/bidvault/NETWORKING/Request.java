package com.bidvault.networking;

import java.io.Serial;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * Lớp Request — đóng gói yêu cầu từ Client → Server qua TCP socket.
 *
 * <p><b>Vai trò:</b> "Phong bì thư" chứa thông tin về hành động người dùng muốn thực hiện.
 * Mỗi khi người dùng bấm nút (đặt giá, đăng nhập, tạo sản phẩm...), UI tạo 1 Request,
 * gán params, và gửi đến Server qua ObjectOutputStream.</p>
 *
 * <p><b>Serializable:</b> Request phải implement Serializable để Java có thể
 * chuyển đổi object thành byte stream (serialization) và gửi qua socket.
 * Server nhận byte stream và tái tạo lại object (deserialization).</p>
 *
 * <p><b>Cấu trúc:</b>
 * <pre>
 *   Request {
 *     type   = PLACE_BID          ← Client muốn làm gì
 *     userId = "user-123"         ← Ai gửi (được set bởi ClientHandler sau auth)
 *     params = {
 *       "auctionId" → "abc-456"   ← Phiên nào
 *       "amount"    → 500000.0    ← Giá bao nhiêu
 *     }
 *   }
 * </pre>
 * </p>
 *
 * <p><b>Luồng xử lý:</b>
 * <pre>
 *   UI (client) → tạo Request → gửi qua ObjectOutputStream
 *   → Server (ClientHandler) nhận → đọc type → dispatch xử lý
 *   → Server trả về Response
 * </pre>
 * </p>
 *
 * @see RequestType  Enum liệt kê tất cả loại yêu cầu hợp lệ
 * @see Response     Object trả lời từ Server → Client
 * @see ClientHandler Handler phía server giải mã và xử lý Request
 */
public class Request implements Serializable {

    /**
     * Hằng số phiên bản serialization.
     *
     * <p><b>Tại sao cần serialVersionUID?</b>
     * Khi serialize/deserialize, Java kiểm tra serialVersionUID của class.
     * Nếu class thay đổi (thêm field) mà không khai báo serialVersionUID,
     * Java tự tính lại → khác với giá trị cũ → ném {@code InvalidClassException}.
     * Khai báo cố định = 1L để kiểm soát tương thích phiên bản.</p>
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Loại yêu cầu — xác định Server cần thực hiện hành động gì.
     *
     * <p>Là enum {@link RequestType}, ví dụ: LOGIN, REGISTER, PLACE_BID,
     * CREATE_AUCTION, SET_AUTO_BID, GET_AUCTION_LIST, ...</p>
     *
     * <p>{@code final} vì type không thay đổi sau khi Request được tạo.</p>
     */
    private final RequestType type;

    /**
     * Tập tham số của yêu cầu, lưu dưới dạng key-value.
     *
     * <p>Dùng Map thay vì các field riêng biệt vì mỗi RequestType có bộ tham số
     * khác nhau. Tất cả tham số phải là Serializable (String, Double, Integer...).</p>
     *
     * <p><b>Ví dụ tham số cho từng loại request:</b>
     * <ul>
     *   <li>LOGIN: {@code {"username": "admin", "password": "1234"}}</li>
     *   <li>PLACE_BID: {@code {"auctionId": "abc", "amount": 500000.0}}</li>
     *   <li>CREATE_AUCTION: {@code {"itemId": "xyz", "startPrice": 1000000.0, "duration": 60}}</li>
     *   <li>SET_AUTO_BID: {@code {"auctionId": "abc", "maxBid": 2000000.0, "increment": 100000.0}}</li>
     * </ul>
     * </p>
     *
     * <p>{@code final} vì params map không bị thay thế — chỉ add thêm entry.</p>
     */
    private final Map<String, Object> params;

    /**
     * ID của User thực hiện yêu cầu.
     *
     * <p>{@code null} cho các request chưa cần auth (LOGIN, REGISTER).
     * Với các request khác, ClientHandler tự set userId sau khi xác định
     * session của connection — client không cần tự gửi userId.</p>
     *
     * <p>Không phải {@code final} vì được set sau khi Request được tạo.</p>
     */
    private String userId;

    /**
     * Tạo Request mới với loại yêu cầu cho trước.
     * Khởi tạo params là HashMap rỗng sẵn để addParam() sau.
     *
     * @param type Loại yêu cầu từ enum {@link RequestType}, không được null
     */
    public Request(RequestType type) {
        this.type   = type;            // Lưu type để server dispatch xử lý
        this.params = new HashMap<>(); // Khởi tạo map rỗng (sẽ addParam() bên dưới)
    }

    /**
     * Thêm một tham số vào Request.
     *
     * <p><b>Builder-style:</b> Thường gọi liên tiếp sau new Request():</p>
     * <pre>
     *   Request req = new Request(RequestType.PLACE_BID);
     *   req.addParam("auctionId", "abc-123"); // thêm phiên đấu giá
     *   req.addParam("amount", 500000.0);     // thêm số tiền đặt giá
     * </pre>
     *
     * @param key   Tên tham số, không được null (ví dụ: "auctionId", "amount")
     * @param value Giá trị tham số — phải Serializable để gửi qua socket
     */
    public void addParam(String key, Object value) {
        params.put(key, value); // Đơn giản là put vào HashMap
    }

    /**
     * Lấy giá trị một tham số theo tên.
     *
     * <p><b>Type casting:</b> Server thường ép kiểu sau khi lấy:
     * {@code String auctionId = (String) request.getParam("auctionId");}
     * Hoặc: {@code double amount = (Double) request.getParam("amount");}</p>
     *
     * @param key Tên tham số cần lấy
     * @return Giá trị tham số, hoặc {@code null} nếu key không tồn tại
     */
    public Object getParam(String key) {
        return params.get(key); // Trả về giá trị trong HashMap (null-safe)
    }

    /**
     * @return Loại yêu cầu ({@link RequestType}) — dùng để dispatch xử lý trong ClientHandler.
     */
    public RequestType getType() { return type; }

    /**
     * @return Toàn bộ map tham số — dùng khi cần iterate tất cả params (ví dụ: ItemFactory).
     */
    public Map<String, Object> getParams() { return params; }

    /**
     * @return ID người dùng gửi request — null nếu chưa auth (LOGIN, REGISTER).
     */
    public String getUserId() { return userId; }

    /**
     * Gán ID người dùng cho Request.
     *
     * <p>Được gọi bởi {@link ClientHandler} sau khi xác định session:
     * mỗi connection được liên kết với 1 userId đã đăng nhập.
     * Client không cần tự gửi userId trong params — server tự set từ session.</p>
     *
     * @param userId ID người dùng đã xác thực (từ session của ClientHandler)
     */
    public void setUserId(String userId) {
        this.userId = userId; // Gán userId từ session của ClientHandler
    }

    /**
     * Biểu diễn Request dưới dạng chuỗi để debug/log.
     *
     * @return Chuỗi dạng {@code "Request{type=PLACE_BID, userId='user-123', params={...}}"}
     */
    @Override
    public String toString() {
        return "Request{type=" + type + ", userId='" + userId + "', params=" + params + '}';
    }
}
