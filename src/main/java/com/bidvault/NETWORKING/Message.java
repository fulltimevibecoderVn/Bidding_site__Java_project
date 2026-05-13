package com.bidvault.NETWORKING; // Giao tiếp mạng



import java.io.Serial;
import java.io.Serializable;    // Import để Message có thể truyền qua ObjectOutputStream
import java.time.LocalDateTime; // Import kiểu ngày giờ

/**
 * Lớp Message - đóng gói thông điệp Server chủ động đẩy xuống Client (push).
 *
 * <p>Khác với {@link Request}/{@link Response} (giao tiếp theo mô hình request-response),
 * {@code Message} được Server chủ động gửi không cần Client hỏi trước.
 * Ví dụ: có bid mới, phiên kết thúc, v.v.</p>
 *
 * <p>Lớp được thiết kế <b>bất biến (immutable)</b> và {@link Serializable}
 * để truyền an toàn qua {@code ObjectOutputStream}.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see MessageType
 * @see ClientHandler
 */
public class Message implements Serializable { // Serializable: bắt buộc để gửi qua ObjectOutputStream

    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialization

    /** Loại thông điệp, xác định Client cần xử lý như thế nào. */
    private final MessageType type; // Loại message: BID_UPDATE, STATUS_CHANGE...

    /**
     * Nội dung đính kèm của thông điệp.
     * Ví dụ: {@link com.bidvault.AUCTION_CORE.BidEvent} cho BID_UPDATE,
     * {@link com.bidvault.AUCTION_CORE.Auction} cho STATUS_CHANGE.
     * Kiểu {@code Object} để linh hoạt; Client ép kiểu dựa vào {@code type}.
     */
    private final Object payload; // Dữ liệu đính kèm; Client ép kiểu dựa vào type

    /** ID của người gửi thông điệp (thường là Server hoặc ID người dùng liên quan). */
    private final String senderId; // ID người gửi, có thể null nếu là thông điệp hệ thống

    /** Thời điểm thông điệp được tạo ra. */
    private final LocalDateTime timestamp; // Thời điểm tạo message, dùng để đồng bộ client

    /**
     * Constructor chính: tạo Message với type, payload và senderId.
     *
     * @param type     Loại thông điệp, không được null.
     * @param payload  Dữ liệu đính kèm, phải {@link Serializable}.
     * @param senderId ID người gửi, có thể null.
     */
    public Message(MessageType type, Object payload, String senderId) { // Constructor đầy đủ
        this.type = type;                    // Gán loại thông điệp
        this.payload = payload;              // Gán dữ liệu đính kèm
        this.senderId = senderId;            // Gán ID người gửi
        this.timestamp = LocalDateTime.now(); // Ghi lại thời điểm tạo message
    }

    /**
     * Constructor rút gọn: không cần senderId (thường dùng cho thông điệp hệ thống).
     *
     * @param type    Loại thông điệp.
     * @param payload Dữ liệu đính kèm.
     */
    public Message(MessageType type, Object payload) { // Constructor không cần senderId
        this(type, payload, null); // Gọi constructor chính với senderId = null
    }

    /** @return Loại thông điệp. */
    public MessageType getType() { // Getter cho loại thông điệp
        return type; // Trả về loại message
    }

    /** @return Dữ liệu đính kèm; Client cần ép kiểu dựa vào {@code getType()}. */
    public Object getPayload() { // Getter cho payload
        return payload; // Trả về dữ liệu đính kèm
    }

    /** @return ID người gửi, có thể null. */
    public String getSenderId() { // Getter cho senderId
        return senderId; // Trả về ID người gửi
    }

    /** @return Thời điểm thông điệp được tạo. */
    public LocalDateTime getTimestamp() { // Getter cho timestamp
        return timestamp; // Trả về thời điểm tạo
    }

    /** @return Chuỗi dạng {@code "Message{type=..., senderId='...', timestamp=...}"}. */
    @Override
    public String toString() { // Biểu diễn chuỗi cho debug
        return "Message{type=" + type + ", senderId='" + senderId + "', timestamp=" + timestamp + '}';
    }
}