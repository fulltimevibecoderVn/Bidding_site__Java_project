package com.bidvault.ITEM_HIERACHY; // Khai báo package chứa các lớp sản phẩm

import com.bidvault.abstract_base_cases.Entity;

/**
 * Lớp Art - đại diện cho tác phẩm nghệ thuật trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link Item} và bổ sung các thuộc tính đặc thù:
 * tác giả, năm sáng tác, chất liệu, kích thước.</p>
 *
 * <p>Cây kế thừa:</p>
 * <pre>
 *   Entity → Item → Art
 * </pre>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Art extends Item { // Art kế thừa Item, đại diện tác phẩm nghệ thuật

    /** Tên tác giả sáng tác, ví dụ: "Van Gogh", "Picasso", "Nguyễn Tư Nghiêm". */
    private String artist; // Tên tác giả

    /**
     * Năm sáng tác tác phẩm (dương lịch).
     * Ví dụ: 1889 (The Starry Night của Van Gogh).
     */
    private int year; // Năm sáng tác

    /**
     * Chất liệu / kỹ thuật thực hiện, ví dụ: "Sơn dầu", "Màu nước", "Điêu khắc đá".
     * Ảnh hưởng đến độ bền và giá trị của tác phẩm.
     */
    private String medium; // Chất liệu / kỹ thuật

    /**
     * Kích thước tác phẩm, ví dụ: "73.7 cm × 92.1 cm".
     * Quan trọng để người mua đánh giá không gian trưng bày.
     */
    private String dimensions; // Kích thước tác phẩm

    /**
     * Constructor đầy đủ: tạo Art với các thông tin cơ bản.
     *
     * @param id         Mã định danh duy nhất. Nếu null, UUID tự sinh.
     * @param name       Tên tác phẩm, ví dụ: "Hoa hướng dương".
     * @param startPrice Giá khởi điểm. Phải lớn hơn 0.
     * @param artist     Tên tác giả. Không được null hoặc rỗng.
     */
    public Art(String id, String name, double startPrice, String artist) { // Constructor chính
        super(id, name, startPrice); // Gọi constructor Item để khởi tạo id, name, startPrice

        if (artist == null || artist.isBlank()) { // Kiểm tra tên tác giả không được rỗng
            throw new IllegalArgumentException("Tên tác giả không được để trống!"); // Ném lỗi nếu rỗng
        }

        this.artist = artist;          // Gán tên tác giả
        this.category = ItemCategory.ART; // Gán đúng danh mục cho Art
        this.year = 0;                 // Mặc định 0: chưa có thông tin năm sáng tác
        this.medium = "Chưa xác định"; // Mặc định: chưa có thông tin chất liệu
        this.dimensions = "Chưa xác định"; // Mặc định: chưa có thông tin kích thước
    }

    /**
     * Constructor rút gọn: tự sinh UUID.
     *
     * @param name       Tên tác phẩm.
     * @param startPrice Giá khởi điểm.
     * @param artist     Tên tác giả.
     */
    public Art(String name, double startPrice, String artist) { // Constructor không cần id
        this(null, name, startPrice, artist); // Gọi constructor đầy đủ với id=null
    }

    /**
     * In thông tin tổng quan và đặc thù của tác phẩm nghệ thuật.
     * Override {@code printInfo()} từ {@link Item}/{@link com.bidvault.abstract_base_cases/Entity}.
     */
    @Override
    public void printInfo() { // Cài đặt printInfo() cho Art
        System.out.println("====== TÁC PHẨM NGHỆ THUẬT ======"); // In tiêu đề
        System.out.println("ID           : " + id);               // In ID từ Entity
        System.out.println("Tên          : " + name);             // In tên từ Item
        System.out.println("Tác giả      : " + artist);           // In tên tác giả
        System.out.println("Năm sáng tác : " + (year == 0 ? "Chưa xác định" : year)); // In năm (kiểm tra 0)
        System.out.println("Chất liệu    : " + medium);           // In chất liệu
        System.out.println("Kích thước   : " + dimensions);       // In kích thước
        System.out.println("Giá khởi điểm: " + startPrice + " VNĐ"); // In giá từ Item
        System.out.println("Mô tả        : " + description);      // In mô tả từ Item
        System.out.println("=================================="); // Kết thúc
    }

    /**
     * Trả về chuỗi thông tin đặc thù của tác phẩm nghệ thuật.
     * Override {@code getSpecificDetails()} từ {@link Item}.
     *
     * @return Chuỗi mô tả artist, year, medium, dimensions.
     */
    @Override
    public String getSpecificDetails() { // Cài đặt getSpecificDetails() cho Art
        return "Artist: " + artist +                               // Thêm tác giả
                " | Year: " + (year == 0 ? "Unknown" : year) +    // Thêm năm (kiểm tra 0)
                " | Medium: " + medium +                           // Thêm chất liệu
                " | Dimensions: " + dimensions;                    // Thêm kích thước
    }

    /** @return Tên tác giả. */
    public String getArtist() { // Getter cho tác giả
        return artist; // Trả về tên tác giả
    }

    /** @return Năm sáng tác. 0 nếu chưa được cài đặt. */
    public int getYear() { // Getter cho năm sáng tác
        return year; // Trả về năm
    }

    /**
     * Cập nhật năm sáng tác.
     * @param year Năm sáng tác. Phải > 0 và không lớn hơn năm hiện tại.
     */
    public void setYear(int year) { // Setter cho năm sáng tác
        if (year < 0) { // Năm không được âm
            throw new IllegalArgumentException("Năm sáng tác không hợp lệ!"); // Ném lỗi
        }
        this.year = year; // Gán năm sáng tác
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Chất liệu / kỹ thuật thực hiện tác phẩm. */
    public String getMedium() { // Getter cho chất liệu
        return medium; // Trả về chất liệu
    }

    /**
     * Cập nhật chất liệu.
     * @param medium Chất liệu mới, ví dụ: "Sơn dầu trên vải".
     */
    public void setMedium(String medium) { // Setter cho chất liệu
        this.medium = medium; // Gán chất liệu mới
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Kích thước tác phẩm. */
    public String getDimensions() { // Getter cho kích thước
        return dimensions; // Trả về kích thước
    }

    /**
     * Cập nhật kích thước tác phẩm.
     * @param dimensions Kích thước mới, ví dụ: "60cm x 80cm".
     */
    public void setDimensions(String dimensions) { // Setter cho kích thước
        this.dimensions = dimensions; // Gán kích thước mới
        markUpdated(); // Đánh dấu đã thay đổi
    }

    /** @return Chuỗi dạng {@code "Art{id='...', name='...', artist='...'}"}. */
    @Override
    public String toString() { // Biểu diễn chuỗi cho debug
        return "Art{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", artist='" + artist + '\'' +
                '}';
    }
}