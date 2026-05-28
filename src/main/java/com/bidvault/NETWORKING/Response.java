package com.bidvault.networking;

import java.io.Serial;
import java.io.Serializable;

/**
 * Lớp Response — đóng gói kết quả xử lý của Server trả về cho Client.
 *
 * <p>Mỗi {@link Request} từ Client sẽ nhận lại đúng một {@code Response}.
 * Response cho biết thao tác có thành công không, thông điệp mô tả,
 * và dữ liệu trả về (nếu có).</p>
 *
 * <p>Các phương thức factory tĩnh ({@link #ok}, {@link #error}) giúp tạo
 * Response nhanh hơn mà không cần nhớ status code.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Request
 */
public class Response implements Serializable {

    /** Hằng số phiên bản serialization — tránh {@code InvalidClassException}. */
    @Serial
    private static final long serialVersionUID = 1L;

    /** {@code true} nếu Server xử lý thành công, {@code false} nếu thất bại. */
    private final boolean success;

    /** Thông điệp mô tả kết quả (thành công) hoặc nguyên nhân lỗi (thất bại). */
    private final String message;

    /**
     * Dữ liệu trả về kèm theo (có thể null).
     * Ví dụ: {@code Auction} khi GET_AUCTION_DETAILS, {@code User} khi LOGIN.
     */
    private Object data;

    /**
     * Mã trạng thái HTTP-style để phân loại kết quả.
     * Ví dụ: 200 = OK, 400 = Bad Request, 401 = Unauthorized, 404 = Not Found, 500 = Server Error.
     */
    private final int statusCode;

    /**
     * Constructor chính.
     *
     * @param success    Thành công hay thất bại
     * @param message    Thông điệp mô tả
     * @param statusCode Mã trạng thái
     */
    public Response(boolean success, String message, int statusCode) {
        this.success    = success;
        this.message    = message;
        this.statusCode = statusCode;
    }

    /**
     * Constructor rút gọn: tự suy mã trạng thái (200 nếu thành công, 400 nếu thất bại).
     *
     * @param success Thành công hay thất bại
     * @param message Thông điệp mô tả
     */
    public Response(boolean success, String message) { this(success, message, success ? 200 : 400); }

    /**
     * Factory method: tạo Response thành công (200 OK) kèm dữ liệu.
     *
     * @param message Thông điệp thành công
     * @param data    Dữ liệu trả về
     * @return Response thành công
     */
    public static Response ok(String message, Object data) {
        Response response = new Response(true, message, 200);
        response.setData(data);
        return response;
    }

    /**
     * Factory method: tạo Response thành công không kèm dữ liệu.
     *
     * @param message Thông điệp thành công
     * @return Response thành công
     */
    public static Response ok(String message) { return new Response(true, message, 200); }

    /**
     * Factory method: tạo Response thất bại kèm mã lỗi.
     *
     * @param message    Thông điệp mô tả lỗi
     * @param statusCode Mã lỗi (400, 401, 404, 500...)
     * @return Response thất bại
     */
    public static Response error(String message, int statusCode) { return new Response(false, message, statusCode); }

    /**
     * Factory method: tạo Response thất bại với mã 400 (Bad Request).
     *
     * @param message Thông điệp mô tả lỗi
     * @return Response thất bại
     */
    public static Response error(String message) { return new Response(false, message, 400); }

    /** @return {@code true} nếu xử lý thành công. */
    public boolean isSuccess() { return success; }

    /** @return Thông điệp mô tả kết quả hoặc lỗi. */
    public String getMessage() { return message; }

    /** @return Dữ liệu trả về, có thể null. */
    public Object getData() { return data; }

    /**
     * Gán dữ liệu trả về cho Response.
     *
     * @param data Dữ liệu, phải {@link Serializable}
     */
    public void setData(Object data) { this.data = data; }

    /** @return Mã trạng thái HTTP-style. */
    public int getStatusCode() { return statusCode; }

    /** @return Chuỗi dạng {@code "Response{success=..., statusCode=..., message='...'}"}. */
    @Override
    public String toString() {
        return "Response{success=" + success + ", statusCode=" + statusCode + ", message='" + message + "'}";
    }
}
