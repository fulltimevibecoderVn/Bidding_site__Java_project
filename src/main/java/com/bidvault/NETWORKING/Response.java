package com.bidvault.networking;

import java.io.Serial;
import java.io.Serializable;

/**
 * Lớp Response — đóng gói kết quả xử lý của Server trả về cho Client.
 *
 * <p><b>Vai trò:</b> "Phong bì thư trả lời" — mỗi {@link Request} từ Client
 * sẽ nhận lại đúng 1 Response. Response báo cho Client biết:
 * (1) Thành công hay thất bại, (2) Thông điệp mô tả, (3) Dữ liệu trả về (nếu có).</p>
 *
 * <p><b>Serializable:</b> Phải implement để Java serialize thành byte stream
 * và gửi qua ObjectOutputStream → Client nhận, deserialize thành object.</p>
 *
 * <p><b>Factory Methods:</b> ok() và error() là static factory methods — giúp
 * tạo Response nhanh, rõ ý định (không cần nhớ tham số constructor).</p>
 *
 * <p><b>HTTP-style status codes:</b>
 * <ul>
 *   <li>200 — OK (thành công)</li>
 *   <li>400 — Bad Request (tham số sai, validation thất bại)</li>
 *   <li>401 — Unauthorized (chưa đăng nhập hoặc sai mật khẩu)</li>
 *   <li>403 — Forbidden (không có quyền)</li>
 *   <li>404 — Not Found (không tìm thấy phiên/sản phẩm)</li>
 *   <li>500 — Internal Server Error (lỗi DB, NullPointerException...)</li>
 * </ul>
 * </p>
 *
 * <p><b>Ví dụ sử dụng phía server:</b>
 * <pre>
 *   // Thành công với dữ liệu
 *   return Response.ok("Đặt giá thành công", auction);
 *
 *   // Thất bại
 *   return Response.error("Giá phải cao hơn giá hiện tại", 400);
 * </pre>
 * </p>
 *
 * @see Request   Object gửi từ Client → Server
 * @see ClientHandler Nơi tạo và gửi Response về Client
 */
public class Response implements Serializable {

    /**
     * Hằng số phiên bản serialization.
     * Giữ cố định = 1L để tránh {@code InvalidClassException}
     * khi class thay đổi cấu trúc field giữa các phiên.
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Cờ trạng thái thành công/thất bại.
     * {@code true} nếu Server xử lý Request thành công, {@code false} nếu thất bại.
     * Client dùng field này để quyết định xử lý tiếp hay hiển thị lỗi.
     */
    private final boolean success;

    /**
     * Thông điệp mô tả kết quả.
     * - Khi thành công: mô tả ngắn ("Đặt giá thành công", "Đăng nhập OK")
     * - Khi thất bại: nguyên nhân lỗi ("Giá phải cao hơn hiện tại", "Sai mật khẩu")
     * Thường được hiển thị trực tiếp trong alert hoặc notification bar của UI.
     */
    private final String message;

    /**
     * Dữ liệu trả về kèm theo, có thể null.
     *
     * <p>Tùy loại Request, data có thể là:</p>
     * <ul>
     *   <li>LOGIN → {@code User} object (Bidder/Seller/Admin)</li>
     *   <li>GET_AUCTION_LIST → {@code List<dto.Auction>}</li>
     *   <li>GET_AUCTION_DETAILS → {@code dto.Auction}</li>
     *   <li>PLACE_BID → {@code dto.Auction} đã cập nhật giá mới</li>
     *   <li>GET_BID_HISTORY → {@code List<BidRecord>}</li>
     * </ul>
     *
     * <p>Không phải final vì được set riêng qua setData() sau khi tạo Response.</p>
     */
    private Object data;

    /**
     * Mã trạng thái HTTP-style — phân loại kết quả chi tiết hơn boolean success.
     * Cho phép phân biệt "sai mật khẩu" (401) vs "DB lỗi" (500) — đều là failure.
     */
    private final int statusCode;

    /**
     * Constructor chính — tạo Response với đầy đủ thông tin.
     *
     * @param success    true nếu xử lý thành công
     * @param message    Thông điệp mô tả kết quả hoặc lỗi
     * @param statusCode Mã trạng thái HTTP-style (200, 400, 401, 500...)
     */
    public Response(boolean success, String message, int statusCode) {
        this.success    = success;     // Cờ thành công/thất bại
        this.message    = message;     // Thông điệp hiển thị cho user
        this.statusCode = statusCode;  // Mã phân loại chi tiết
    }

    /**
     * Constructor rút gọn — tự suy statusCode từ success.
     *
     * <p>success=true → statusCode=200 (OK)<br>
     * success=false → statusCode=400 (Bad Request — mặc định cho lỗi chung)</p>
     *
     * <p>Dùng khi không cần phân biệt mã lỗi cụ thể.</p>
     *
     * @param success true nếu thành công
     * @param message Thông điệp mô tả
     */
    public Response(boolean success, String message) {
        // Gọi constructor chính: success → 200, failure → 400
        this(success, message, success ? 200 : 400);
    }

    /**
     * Factory method: tạo Response thành công (200) kèm dữ liệu.
     *
     * <p>Dùng khi cần trả về dữ liệu cho Client (ví dụ: trả về Auction sau PLACE_BID).</p>
     *
     * <pre>
     *   return Response.ok("Đặt giá thành công", updatedAuction);
     * </pre>
     *
     * @param message Thông điệp thành công
     * @param data    Dữ liệu trả về — phải Serializable
     * @return Response thành công với dữ liệu đính kèm
     */
    public static Response ok(String message, Object data) {
        Response response = new Response(true, message, 200); // Tạo Response thành công
        response.setData(data);  // Đính kèm dữ liệu trả về
        return response;
    }

    /**
     * Factory method: tạo Response thành công không kèm dữ liệu.
     *
     * <p>Dùng khi chỉ cần xác nhận thành công (ví dụ: sau SET_AUTO_BID, DELETE_AUCTION).</p>
     *
     * <pre>
     *   return Response.ok("Auto-bid đã được lưu");
     * </pre>
     *
     * @param message Thông điệp thành công
     * @return Response thành công, data=null
     */
    public static Response ok(String message) {
        return new Response(true, message, 200); // Không cần setData
    }

    /**
     * Factory method: tạo Response thất bại với mã lỗi cụ thể.
     *
     * <p>Dùng khi cần phân biệt loại lỗi (401 sai mật khẩu, 404 không tìm thấy).</p>
     *
     * <pre>
     *   return Response.error("Tài khoản không tồn tại", 401);
     * </pre>
     *
     * @param message    Thông điệp mô tả lỗi — hiển thị cho user
     * @param statusCode Mã lỗi HTTP-style
     * @return Response thất bại với mã lỗi chi tiết
     */
    public static Response error(String message, int statusCode) {
        return new Response(false, message, statusCode); // success=false
    }

    /**
     * Factory method: tạo Response thất bại với mã mặc định 400 (Bad Request).
     *
     * <p>Dùng cho hầu hết lỗi validation hoặc nghiệp vụ không cần phân biệt mã.</p>
     *
     * <pre>
     *   return Response.error("Giá phải cao hơn giá hiện tại");
     * </pre>
     *
     * @param message Thông điệp mô tả lỗi
     * @return Response thất bại, statusCode=400
     */
    public static Response error(String message) {
        return new Response(false, message, 400); // 400 = Bad Request mặc định
    }

    /** @return true nếu Server xử lý thành công — Client dùng để phân nhánh xử lý. */
    public boolean isSuccess() { return success; }

    /** @return Thông điệp mô tả kết quả — thường hiển thị trực tiếp trong UI. */
    public String getMessage() { return message; }

    /** @return Dữ liệu trả về — null nếu không có. Client ép kiểu dựa vào RequestType đã gửi. */
    public Object getData() { return data; }

    /**
     * Gán dữ liệu trả về (dùng nội bộ bởi factory method ok()).
     *
     * @param data Dữ liệu, phải Serializable để gửi qua ObjectOutputStream
     */
    public void setData(Object data) { this.data = data; }

    /** @return Mã trạng thái HTTP-style (200, 400, 401, 404, 500...). */
    public int getStatusCode() { return statusCode; }

    /** @return Chuỗi debug-friendly hiển thị success, statusCode, message. */
    @Override
    public String toString() {
        return "Response{success=" + success + ", statusCode=" + statusCode
                + ", message='" + message + "'}";
    }
}
