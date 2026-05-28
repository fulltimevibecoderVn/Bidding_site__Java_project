package com.bidvault.networking;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Lớp Message — đóng gói thông điệp Server chủ động đẩy xuống Client (push).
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
public class Message implements Serializable {

    /** Hằng số phiên bản serialization — tránh {@code InvalidClassException}. */
    @Serial
    private static final long serialVersionUID = 1L;

    /** Loại thông điệp, xác định Client cần xử lý như thế nào. */
    private final MessageType type;

    /**
     * Nội dung đính kèm của thông điệp.
     * Ví dụ: {@link com.bidvault.domain.auction.BidEvent} cho BID_UPDATE,
     * {@link com.bidvault.domain.auction.Auction} cho STATUS_CHANGE.
     * Kiểu {@code Object} để linh hoạt; Client ép kiểu dựa vào {@code type}.
     */
    private final Object payload;

    /** ID của người gửi thông điệp (thường là Server hoặc ID người dùng liên quan, có thể null). */
    private final String senderId;

    /** Thời điểm thông điệp được tạo ra. */
    private final LocalDateTime timestamp;

    /**
     * Constructor chính: tạo Message với type, payload và senderId.
     *
     * @param type     Loại thông điệp, không được null
     * @param payload  Dữ liệu đính kèm, phải {@link Serializable}
     * @param senderId ID người gửi, có thể null
     */
    public Message(MessageType type, Object payload, String senderId) {
        this.type      = type;
        this.payload   = payload;
        this.senderId  = senderId;
        this.timestamp = LocalDateTime.now();
    }

    /**
     * Constructor rút gọn: không cần senderId (thường dùng cho thông điệp hệ thống).
     *
     * @param type    Loại thông điệp
     * @param payload Dữ liệu đính kèm
     */
    public Message(MessageType type, Object payload) { this(type, payload, null); }

    /** @return Loại thông điệp ({@link MessageType}). */
    public MessageType getType() { return type; }

    /** @return Dữ liệu đính kèm; Client cần ép kiểu dựa vào {@code getType()}. */
    public Object getPayload() { return payload; }

    /** @return ID người gửi, có thể null nếu là thông điệp hệ thống. */
    public String getSenderId() { return senderId; }

    /** @return Thời điểm thông điệp được tạo. */
    public LocalDateTime getTimestamp() { return timestamp; }

    /** @return Chuỗi dạng {@code "Message{type=..., senderId='...', timestamp=...}"}. */
    @Override
    public String toString() {
        return "Message{type=" + type + ", senderId='" + senderId + "', timestamp=" + timestamp + '}';
    }
}
