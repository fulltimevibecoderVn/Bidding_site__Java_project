package com.bidvault.ITEM_HIERACHY;

/**
 * Lớp Art — tác phẩm nghệ thuật trong hệ thống đấu giá.
 *
 * <p>Kế thừa từ {@link Item} và bổ sung các thuộc tính đặc thù:
 * tác giả, năm sáng tác, chất liệu, kích thước.</p>
 *
 * <p>Cây kế thừa: {@code Entity → Item → Art}</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Art extends Item {

    /** Tên tác giả sáng tác, ví dụ: "Van Gogh", "Picasso", "Nguyễn Tư Nghiêm". */
    private String artist;

    /**
     * Năm sáng tác tác phẩm (dương lịch), ví dụ: 1889.
     * 0 nếu chưa có thông tin.
     */
    private int year;

    /**
     * Chất liệu / kỹ thuật thực hiện, ví dụ: "Sơn dầu", "Màu nước", "Điêu khắc đá".
     * Ảnh hưởng đến độ bền và giá trị của tác phẩm.
     */
    private String medium;

    /**
     * Kích thước tác phẩm, ví dụ: "73.7 cm × 92.1 cm".
     * Quan trọng để người mua đánh giá không gian trưng bày.
     */
    private String dimensions;

    /**
     * Tạo Art với các thông tin cơ bản.
     *
     * @param id         ID sản phẩm (null → tự sinh UUID)
     * @param name       Tên tác phẩm, ví dụ: "Hoa hướng dương"
     * @param startPrice Giá khởi điểm — phải > 0
     * @param artist     Tên tác giả — không được null hoặc rỗng
     * @throws IllegalArgumentException nếu artist null hoặc rỗng
     */
    public Art(String id, String name, double startPrice, String artist) {
        super(id, name, startPrice);
        if (artist == null || artist.isBlank())
            throw new IllegalArgumentException("Tên tác giả không được để trống!");
        this.artist     = artist;
        this.category   = ItemCategory.ART;
        this.year       = 0;
        this.medium     = "Chưa xác định";
        this.dimensions = "Chưa xác định";
    }

    /**
     * Tạo Art không cần ID (tự sinh UUID).
     *
     * @param name       Tên tác phẩm
     * @param startPrice Giá khởi điểm
     * @param artist     Tên tác giả
     */
    public Art(String name, double startPrice, String artist) {
        this(null, name, startPrice, artist);
    }

    /** In thông tin tổng quan và đặc thù của tác phẩm ra console. */
    @Override
    public void printInfo() {
        System.out.println("====== TÁC PHẨM NGHỆ THUẬT ======");
        System.out.println("ID           : " + id);
        System.out.println("Tên          : " + name);
        System.out.println("Tác giả      : " + artist);
        System.out.println("Năm sáng tác : " + (year == 0 ? "Chưa xác định" : year));
        System.out.println("Chất liệu    : " + medium);
        System.out.println("Kích thước   : " + dimensions);
        System.out.println("Giá khởi điểm: " + startPrice + " VNĐ");
        System.out.println("Mô tả        : " + description);
        System.out.println("==================================");
    }

    /**
     * @return Chuỗi thông tin đặc thù: artist, year, medium, dimensions.
     */
    @Override
    public String getSpecificDetails() {
        return "Artist: " + artist
                + " | Year: " + (year == 0 ? "Unknown" : year)
                + " | Medium: " + medium
                + " | Dimensions: " + dimensions;
    }

    /** @return Tên tác giả. */
    public String getArtist() { return artist; }

    /** @return Năm sáng tác. 0 nếu chưa được cài đặt. */
    public int getYear() { return year; }

    /**
     * Cập nhật năm sáng tác.
     * @param year Năm — phải >= 0.
     * @throws IllegalArgumentException nếu âm.
     */
    public void setYear(int year) {
        if (year < 0) throw new IllegalArgumentException("Năm sáng tác không hợp lệ!");
        this.year = year;
        markUpdated();
    }

    /** @return Chất liệu / kỹ thuật thực hiện tác phẩm. */
    public String getMedium() { return medium; }

    /**
     * Cập nhật chất liệu.
     * @param medium Chất liệu mới, ví dụ: "Sơn dầu trên vải".
     */
    public void setMedium(String medium) { this.medium = medium; markUpdated(); }

    /** @return Kích thước tác phẩm. */
    public String getDimensions() { return dimensions; }

    /**
     * Cập nhật kích thước tác phẩm.
     * @param dimensions Kích thước mới, ví dụ: "60cm x 80cm".
     */
    public void setDimensions(String dimensions) { this.dimensions = dimensions; markUpdated(); }

    /** @return Chuỗi dạng {@code "Art{id='...', name='...', artist='...'}"}. */
    @Override
    public String toString() {
        return "Art{id='" + id + "', name='" + name + "', artist='" + artist + "'}";
    }
}
