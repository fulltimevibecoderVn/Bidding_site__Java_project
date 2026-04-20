/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package BAITAPLON.Enum;

/**
 *
 * @author Admin
 */
public enum AuctionStatus {
    OPEN,       // Mới tạo, chưa đến giờ bắt đầu
    RUNNING,    // Đang diễn ra, cho phép đặt giá
    FINISHED,   // Đã kết thúc (hết giờ)
    PAID,       // Người thắng đã thanh toán
    CANCELED
}
