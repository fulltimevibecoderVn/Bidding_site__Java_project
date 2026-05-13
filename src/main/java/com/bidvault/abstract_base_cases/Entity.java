package com.bidvault.abstract_base_cases; // Khai báo package chứa các lớp thực thể (entity) của hệ thống

import java.io.Serial;
import java.io.Serializable;        // Import interface Serializable để hỗ trợ lưu/truyền đối tượng qua mạng
import java.time.LocalDateTime;     // Import kiểu dữ liệu ngày giờ hiện đại của Java
import java.util.UUID;              // Import UUID để tự động sinh mã định danh duy nhất

/**
 * Lớp trừu tượng Entity - lớp gốc (base class) của toàn bộ hệ thống.
 *
 * <p>Mọi đối tượng trong hệ thống (User, Item, ...) đều kế thừa từ lớp này.
 * Lớp cung cấp các thuộc tính chung nhất như id, thời gian tạo, thời gian cập nhật.</p>
 *
 * <p>Implements {@link Serializable} để hỗ trợ:</p>
 * <ul>
 *   <li>Truyền đối tượng qua Socket (Client-Server)</li>
 *   <li>Lưu đối tượng xuống file (Data Persistence)</li>
 * </ul>
 *
 * <b>Design Pattern:</b> Đây là nền tảng cho toàn bộ cây kế thừa OOP của dự án.
 *
 * @author  Nhóm sinh viên
 * @version 1.0
 */
public abstract class Entity implements Serializable { // abstract: không thể tạo đối tượng Entity trực tiếp; Serializable: cho phép serialize

    /**
     * Hằng số bắt buộc khi implement Serializable.
     * Dùng để kiểm tra phiên bản khi deserialize (đọc đối tượng từ file/mạng).
     * Nếu class thay đổi mà serialVersionUID khác → lỗi InvalidClassException.
     */
    @Serial
    private static final long serialVersionUID = 1L; // Phiên bản serialization, giúp Java kiểm tra tính tương thích khi đọc file

    /**
     * Mã định danh duy nhất của đối tượng (UUID).
     * Dùng {@code protected} để lớp con có thể đọc trực tiếp nếu cần,
     * nhưng bên ngoài phải dùng {@link #getId()}.
     */
    protected String id; // ID duy nhất của entity, ví dụ: "a3f1b2c4-..."

    /**
     * Thời điểm đối tượng được tạo ra trong hệ thống.
     * Được gán một lần duy nhất trong constructor, không thay đổi sau đó.
     */
    protected LocalDateTime createdAt; // Thời gian tạo, ví dụ: 2025-06-01T10:30:00

    /**
     * Thời điểm đối tượng được cập nhật gần nhất.
     * Nên được cập nhật mỗi khi dữ liệu của đối tượng thay đổi.
     */
    protected LocalDateTime updatedAt; // Thời gian cập nhật lần cuối

    // =========================================================
    // CONSTRUCTOR
    // =========================================================

    /**
     * Constructor chính: tạo Entity với một ID cho trước.
     *
     * <p>Thường được gọi từ constructor của lớp con (dùng {@code super(id)}).</p>
     *
     * @param id Mã định danh duy nhất. Nếu null hoặc rỗng, UUID mới sẽ tự động được sinh.
     */
    public Entity(String id) { // Constructor nhận vào id từ bên ngoài
        // Nếu id hợp lệ thì dùng, ngược lại tự sinh UUID mới để tránh lỗi null id
        this.id = (id != null && !id.isBlank()) ? id : UUID.randomUUID().toString(); // Gán id, tự sinh nếu null/rỗng

        this.createdAt = LocalDateTime.now(); // Ghi lại thời điểm hiện tại làm thời gian tạo
        this.updatedAt = LocalDateTime.now(); // Ban đầu, thời gian cập nhật = thời gian tạo
    }

    /**
     * Constructor không tham số: tự sinh UUID mới.
     *
     * <p>Hữu ích khi không cần truyền ID thủ công.</p>
     */
    public Entity() { // Constructor mặc định (không tham số)
        this(UUID.randomUUID().toString()); // Gọi constructor chính với UUID được sinh tự động
    }

    // =========================================================
    // ABSTRACT METHOD
    // =========================================================

    /**
     * In ra thông tin chi tiết của đối tượng ra console.
     *
     * <p>Mỗi lớp con PHẢI override phương thức này để in thông tin phù hợp.</p>
     * <p>Đây là ví dụ của <b>Polymorphism</b> (đa hình): cùng lời gọi {@code printInfo()}
     * nhưng hành vi khác nhau tùy lớp con (Bidder, Seller, Item...).</p>
     *
     * <b>Ví dụ:</b>
     * <pre>
     *   Entity e = new Bidder(...);
     *   e.printInfo(); // Gọi printInfo() của Bidder, không phải Entity
     * </pre>
     */
    public abstract void printInfo(); // Phương thức trừu tượng: bắt buộc lớp con phải cài đặt

    // GETTERS

    /**
     * Lấy mã định danh duy nhất của đối tượng.
     *
     * @return Chuỗi UUID, ví dụ {@code "a3f1-b2c4-..."}
     */
    public String getId() { // Getter cho thuộc tính id
        return id; // Trả về id của entity
    }

    /**
     * Lấy thời điểm tạo đối tượng.
     *
     * @return {@link LocalDateTime} thời điểm tạo, không bao giờ null
     */
    public LocalDateTime getCreatedAt() { // Getter cho thuộc tính createdAt
        return createdAt; // Trả về thời gian tạo
    }

    /**
     * Lấy thời điểm cập nhật gần nhất.
     *
     * @return {@link LocalDateTime} thời điểm cập nhật lần cuối
     */
    public LocalDateTime getUpdatedAt() { // Getter cho thuộc tính updatedAt
        return updatedAt; // Trả về thời gian cập nhật lần cuối
    }

    // UTILITY
    /**
     * Cập nhật trường {@code updatedAt} về thời điểm hiện tại.
     *
     * <p>Nên được gọi trong bất kỳ setter nào làm thay đổi trạng thái đối tượng,
     * để hệ thống luôn biết lần cuối đối tượng được sửa đổi là khi nào.</p>
     *
     * <b>Ví dụ sử dụng trong setter:</b>
     * <pre>
     *   public void setEmail(String email) {
     *       this.email = email;
     *       markUpdated(); // Đánh dấu đã thay đổi
     *   }
     * </pre>
     */
    protected void markUpdated() { // Phương thức tiện ích cho lớp con gọi khi có thay đổi dữ liệu
        this.updatedAt = LocalDateTime.now(); // Cập nhật thời gian sửa đổi về hiện tại
    }

    /**
     * Trả về biểu diễn chuỗi cơ bản của Entity, hữu ích khi debug.
     *
     * <p>Lớp con nên override nếu muốn biểu diễn đặc thù hơn.</p>
     *
     * @return Chuỗi dạng {@code "Entity{id='...', createdAt=...}"}
     */
    @Override // Ghi đè phương thức toString() của lớp Object
    public String toString() { // Phương thức trả về chuỗi mô tả đối tượng
        return "Entity{" +           // Bắt đầu chuỗi biểu diễn
                "id='" + id + '\'' + // Thêm id vào chuỗi
                ", createdAt=" + createdAt + // Thêm thời gian tạo vào chuỗi
                '}'; // Kết thúc chuỗi biểu diễn
    }
}