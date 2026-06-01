package com.bidvault.networking;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Lớp Message — đóng gói thông điệp Server chủ động đẩy xuống Client (Server Push).
 *
 * <p><b>Vai trò:</b> Khác với Request/Response (Client hỏi → Server trả lời),
 * Message là thông điệp Server TỰ GỬI khi có sự kiện mới mà không cần Client hỏi.
 * Ví dụ: có bid mới từ người khác, phiên vừa kết thúc, thông báo hệ thống...</p>
 *
 * <p><b>Tại sao cần server push?</b>
 * Trong đấu giá thời gian thực, Client cần biết ngay khi có bid mới.
 * Nếu dùng polling (Client hỏi 1 giây/lần), sẽ chậm và tốn tài nguyên.
 * Server push: Server gửi ngay khi có sự kiện → độ trễ gần như 0.</p>
 *
 * <p><b>Kiến trúc dual-port:</b>
 * <ul>
 *   <li>Port 9999 — RPC port: Client gửi Request, Server trả Response (1-1)</li>
 *   <li>Port 10000 — Push port: Server gửi Message tới Client (server-initiated)</li>
 * </ul>
 * Message chỉ được gửi qua port 10000 (kênh push).</p>
 *
 * <p><b>Immutable (bất biến):</b> Tất cả fields đều final → thread-safe,
 * không thể bị thay đổi sau khi tạo.</p>
 *
 * <p><b>Ví dụ loại Message và payload:</b>
 * <ul>
 *   <li>{@code BID_UPDATE} → payload: {@code BidEvent} (bidderId, amount, newPrice)</li>
 *   <li>{@code AUCTION_ENDED} → payload: {@code dto.Auction} (kết quả cuối)</li>
 *   <li>{@code NOTIFICATION} → payload: {@code String} (nội dung thông báo)</li>
 *   <li>{@code AUCTION_EXTENDED} → payload: {@code LocalDateTime} (endTime mới)</li>
 * </ul>
 * </p>
 *
 * @see MessageType  Enum liệt kê tất cả loại thông điệp push
 * @see ClientHandler Tạo và gửi Message qua kênh push
 * @see com.bidvault.networking ServerClient nhận và xử lý Message trên client
 */
public class Message implements Serializable {

    /**
     * Hằng số phiên bản serialization.
     * Cần thiết để Java kiểm tra tính tương thích khi deserialize.
     * Giữ cố định = 1L để tránh InvalidClassException.
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Loại thông điệp — Client dùng để phân biệt cách xử lý payload.
     *
     * <p>Ví dụ: nếu type = BID_UPDATE, Client biết payload là BidEvent
     * và cần cập nhật giá hiển thị trong BiddingRoomController.</p>
     */
    private final MessageType type;

    /**
     * Nội dung đính kèm — dữ liệu thực sự của thông điệp.
     *
     * <p>Kiểu {@code Object} vì mỗi MessageType mang payload khác nhau.
     * Client ép kiểu dựa vào getType():
     * <pre>
     *   if (msg.getType() == MessageType.BID_UPDATE) {
     *     BidEvent event = (BidEvent) msg.getPayload();
     *     // cập nhật UI
     *   }
     * </pre>
     * </p>
     *
     * <p>Phải Serializable để gửi qua ObjectOutputStream (socket).</p>
     */
    private final Object payload;

    /**
     * ID người gửi thông điệp.
     * Thường là null (thông điệp từ hệ thống/server),
     * hoặc ID của bidder gây ra sự kiện (ví dụ: người vừa đặt giá).
     */
    private final String senderId;

    /**
     * Thời điểm Message được tạo ra (phía server).
     * Dùng để hiển thị timestamp trong giao diện thông báo,
     * hoặc để Client sắp xếp thứ tự nhận Message.
     */
    private final LocalDateTime timestamp;

    /**
     * Constructor chính — tạo Message với type, payload và senderId.
     *
     * <p>Ghi nhận {@code timestamp = LocalDateTime.now()} tại thời điểm tạo Message.
     * Mọi field đều final → object immutable sau khi tạo.</p>
     *
     * @param type     Loại thông điệp (không được null)
     * @param payload  Dữ liệu đính kèm (phải Serializable)
     * @param senderId ID người gửi (null nếu là thông điệp hệ thống)
     */
    public Message(MessageType type, Object payload, String senderId) {
        this.type      = type;                   // Loại thông điệp để phân biệt xử lý
        this.payload   = payload;                // Dữ liệu thực sự của thông điệp
        this.senderId  = senderId;               // Ai gửi (null = hệ thống)
        this.timestamp = LocalDateTime.now();    // Ghi thời điểm tạo (phía server)
    }

    /**
     * Constructor rút gọn — không cần senderId.
     *
     * <p>Dùng cho thông điệp hệ thống không gắn với người dùng cụ thể.
     * Ví dụ: AUCTION_ENDED — phiên kết thúc do scheduler, không phải do ai.</p>
     *
     * @param type    Loại thông điệp
     * @param payload Dữ liệu đính kèm
     */
    public Message(MessageType type, Object payload) {
        this(type, payload, null); // senderId = null (thông điệp hệ thống)
    }

    /**
     * @return Loại thông điệp — Client dùng để switch/case xử lý payload.
     */
    public MessageType getType() { return type; }

    /**
     * @return Dữ liệu đính kèm — Client cần ép kiểu dựa vào getType().
     *         Ví dụ: {@code (BidEvent) msg.getPayload()} khi type=BID_UPDATE.
     */
    public Object getPayload() { return payload; }

    /**
     * @return ID người gửi, null nếu là thông điệp hệ thống.
     *         Dùng để hiển thị "Ai đặt giá" hoặc skip notify cho chính người đó.
     */
    public String getSenderId() { return senderId; }

    /**
     * @return Thời điểm Message được tạo phía server — dùng cho timestamp trong UI.
     */
    public LocalDateTime getTimestamp() { return timestamp; }

    /**
     * @return Chuỗi debug-friendly cho log/trace.
     */
    @Override
    public String toString() {
        return "Message{type=" + type + ", senderId='" + senderId
                + "', timestamp=" + timestamp + '}';
    }
}
