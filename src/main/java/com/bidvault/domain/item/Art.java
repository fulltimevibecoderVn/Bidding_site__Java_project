package com.bidvault.domain.item;

/**
 * Lớp Art — tác phẩm nghệ thuật trong hệ thống đấu giá.
 *
 * @author Nhóm sinh viên
 * @version 1.0
 */
public class Art extends Item {

    private String artist;
    private int year;
    private String medium;
    private String dimensions;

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

    public Art(String name, double startPrice, String artist) {
        this(null, name, startPrice, artist);
    }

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

    @Override
    public String getSpecificDetails() {
        return "Artist: " + artist
                + " | Year: " + (year == 0 ? "Unknown" : year)
                + " | Medium: " + medium
                + " | Dimensions: " + dimensions;
    }

    public String getArtist() { return artist; }
    public int getYear() { return year; }

    public void setYear(int year) {
        if (year < 0) throw new IllegalArgumentException("Năm sáng tác không hợp lệ!");
        this.year = year;
        markUpdated();
    }

    public String getMedium() { return medium; }
    public void setMedium(String medium) { this.medium = medium; markUpdated(); }
    public String getDimensions() { return dimensions; }
    public void setDimensions(String dimensions) { this.dimensions = dimensions; markUpdated(); }

    @Override
    public String toString() {
        return "Art{id='" + id + "', name='" + name + "', artist='" + artist + "'}";
    }
}
