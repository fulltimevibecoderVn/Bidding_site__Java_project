package com.bidvault.NETWORKING; // Khai báo package chứa các lớp liên quan đến giao tiếp mạng

import java.io.Serial;
import java.io.Serializable; // Import để Response có thể truyền qua ObjectOutputStream

/**
 * Lớp Response - đóng gói kết quả xử lý của Server trả về cho Client.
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
public class Response implements Serializable { // Serializable: bắt buộc để gửi qua ObjectOutputStream

    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialization

    /** {@code true} nếu Server xử lý thành công, {@code false} nếu thất bại. */
    private final boolean success; // Kết quả: thành công hay thất bại

    /** Thông điệp mô tả kết quả (thành công) hoặc nguyên nhân lỗi (thất bại). */
    private final String message; // Thông điệp mô tả kết quả

    /**
     * Dữ liệu trả về kèm theo (có thể null).
     * Ví dụ: {@code Auction} khi GET_AUCTION_DETAILS, {@code User} khi LOGIN.
     */
    private Object data; // Dữ liệu đính kèm; null nếu không có gì trả về

    /**
     * Mã trạng thái HTTP-style để phân loại kết quả.
     * Ví dụ: 200 = OK, 400 = Bad Request, 401 = Unauthorized, 404 = Not Found, 500 = Server Error.
     */
    private final int statusCode; // Mã trạng thái theo chuẩn HTTP

    /**
     * Constructor chính.
     *
     * @param success    Thành công hay thất bại.
     * @param message    Thông điệp mô tả.
     * @param statusCode Mã trạng thái.
     */
    public Response(boolean success, String message, int statusCode) { // Constructor đầy đủ
        this.success = success;       // Gán kết quả thành công/thất bại
        this.message = message;       // Gán thông điệp mô tả
        this.statusCode = statusCode; // Gán mã trạng thái
    }

    /**
     * Constructor rút gọn: tự suy mã trạng thái (200 nếu thành công, 400 nếu thất bại).
     *
     * @param success Thành công hay thất bại.
     * @param message Thông điệp mô tả.
     */
    public Response(boolean success, String message) { // Constructor rút gọn
        this(success, message, success ? 200 : 400); // Tự chọn status code theo success/fail
    }

    /**
     * Factory method: tạo Response thành công (200 OK) kèm dữ liệu.
     *
     * @param message Thông điệp thành công.
     * @param data    Dữ liệu trả về.
     * @return Response thành công.
     */
    public static Response ok(String message, Object data) { // Factory: tạo response thành công kèm data
        Response response = new Response(true, message, 200); // Tạo response thành công với mã 200
        response.setData(data); // Gán dữ liệu trả về
        return response; // Trả về response đã tạo
    }

    /**
     * Factory method: tạo Response thành công không kèm dữ liệu.
     *
     * @param message Thông điệp thành công.
     * @return Response thành công.
     */
    public static Response ok(String message) { // Factory: tạo response thành công không có data
        return new Response(true, message, 200); // Tạo và trả về response thành công
    }

    /**
     * Factory method: tạo Response thất bại kèm mã lỗi.
     *
     * @param message    Thông điệp mô tả lỗi.
     * @param statusCode Mã lỗi (400, 401, 404, 500...).
     * @return Response thất bại.
     */
    public static Response error(String message, int statusCode) { // Factory: tạo response thất bại với mã cụ thể
        return new Response(false, message, statusCode); // Tạo và trả về response lỗi
    }

    /**
     * Factory method: tạo Response thất bại với mã 400 (Bad Request).
     *
     * @param message Thông điệp mô tả lỗi.
     * @return Response thất bại.
     */
    public static Response error(String message) { // Factory: tạo response lỗi mặc định 400
        return new Response(false, message, 400); // Tạo và trả về response lỗi mặc định
    }

    /** @return {@code true} nếu xử lý thành công. */
    public boolean isSuccess() { // Getter cho trạng thái thành công/thất bại
        return success; // Trả về kết quả
    }

    /** @return Thông điệp mô tả kết quả hoặc lỗi. */
    public String getMessage() { // Getter cho thông điệp
        return message; // Trả về thông điệp
    }

    /** @return Dữ liệu trả về, có thể null. */
    public Object getData() { // Getter cho dữ liệu đính kèm
        return data; // Trả về dữ liệu đính kèm
    }

    /**
     * Gán dữ liệu trả về cho Response.
     * @param data Dữ liệu, phải {@link Serializable}.
     */
    public void setData(Object data) { // Setter cho dữ liệu đính kèm
        this.data = data; // Gán dữ liệu
    }

    /** @return Mã trạng thái HTTP-style. */
    public int getStatusCode() { // Getter cho mã trạng thái
        return statusCode; // Trả về mã trạng thái
    }

    /** @return Chuỗi dạng {@code "Response{success=..., statusCode=..., message='...'}"}. */
    @Override
    public String toString() { // Biểu diễn chuỗi cho debug
        return "Response{success=" + success + ", statusCode=" + statusCode + ", message='" + message + "'}";
    }
}