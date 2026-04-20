/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Enum.java to edit this template
 */
package BAITAPLON.Enum;

/**
 *
 * @author Admin
 */
public enum MessageType {
    BID_UPDATE,             // Bắn từ Server về Client khi có người vừa đặt giá
    AUCTION_STATUS_CHANGE,  // Bắn từ Server về Client khi phiên đổi trạng thái (VD: Mở -> Đóng)
    USER_NOTIFICATION,      // Bắn từ Server về 1 Client cụ thể (VD: "Bạn đã bị vượt giá!")
    SYSTEM_MESSAGE          // Các thông báo hệ thống chung
}
