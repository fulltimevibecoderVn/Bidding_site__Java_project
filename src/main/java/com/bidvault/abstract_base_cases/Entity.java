package com.bidvault.abstract_base_cases;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Lớp trừu tượng Entity — lớp gốc (base class) của toàn bộ hệ thống.
 *
 * <p>Mọi đối tượng trong hệ thống (User, Item, Auction, ...) đều kế thừa từ lớp này.
 * Cung cấp các thuộc tính chung nhất: id, thời gian tạo, thời gian cập nhật.</p>
 *
 * <p>Implements {@link Serializable} để hỗ trợ:</p>
 * <ul>
 *   <li>Truyền đối tượng qua Socket (Client-Server)</li>
 *   <li>Lưu đối tượng xuống file (Data Persistence)</li>
 * </ul>
 *
 * <p><b>Áp dụng OOP — Abstraction:</b> Lớp abstract, không thể tạo đối tượng trực tiếp.
 * Mọi lớp con phải cài đặt {@link #printInfo()}.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public abstract class Entity implements Serializable {

    /**
     * Hằng số bắt buộc khi implement {@link Serializable}.
     * Dùng để kiểm tra tính tương thích phiên bản khi deserialize.
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Mã định danh duy nhất của đối tượng (UUID dạng chuỗi).
     * {@code protected} để lớp con có thể ghi đè (ví dụ: khi tái tạo từ DB).
     */
    protected String id;

    /**
     * Thời điểm đối tượng được tạo ra trong hệ thống.
     * Được gán một lần duy nhất trong constructor.
     */
    protected LocalDateTime createdAt;

    /**
     * Thời điểm đối tượng được cập nhật gần nhất.
     * Tự động cập nhật bằng {@link #markUpdated()} mỗi khi có thay đổi.
     */
    protected LocalDateTime updatedAt;

    /**
     * Tạo Entity với ID cho trước.
     * Thường được gọi từ constructor lớp con qua {@code super(id)}.
     *
     * @param id Mã định danh duy nhất. Nếu null hoặc rỗng, UUID mới sẽ tự sinh.
     */
    public Entity(String id) {
        this.id        = (id != null && !id.isBlank()) ? id : UUID.randomUUID().toString();
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * Tạo Entity với UUID tự sinh.
     * Hữu ích khi không cần truyền ID thủ công.
     */
    public Entity() {
        this(UUID.randomUUID().toString());
    }

    /**
     * In thông tin chi tiết của đối tượng ra console.
     *
     * <p>Mỗi lớp con PHẢI override phương thức này — đây là ví dụ của
     * <b>Polymorphism</b>: cùng lời gọi {@code printInfo()} nhưng hành vi khác nhau
     * tùy lớp con (Bidder, Seller, Item...).</p>
     */
    public abstract void printInfo();

    /** @return Mã định danh duy nhất của đối tượng (UUID). */
    public String getId() { return id; }

    /** @return Thời điểm đối tượng được tạo. */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /** @return Thời điểm đối tượng được cập nhật lần cuối. */
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    /**
     * Cập nhật {@code updatedAt} về thời điểm hiện tại.
     * Nên gọi trong mọi setter làm thay đổi trạng thái đối tượng.
     */
    protected void markUpdated() {
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * @return Chuỗi dạng {@code "Entity{id='...', createdAt=...}"}
     */
    @Override
    public String toString() {
        return "Entity{id='" + id + "', createdAt=" + createdAt + '}';
    }
}
