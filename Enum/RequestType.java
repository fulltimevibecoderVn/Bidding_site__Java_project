/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Enum.java to edit this template
 */
package BAITAPLON.Enum;

/**
 *
 * @author Admin
 */
public enum RequestType {
    LOGIN,          // Client gửi yêu cầu đăng nhập
    REGISTER,       // Client gửi yêu cầu đăng ký
    CREATE_AUCTION, // Client (Seller) gửi yêu cầu tạo phiên
    PLACE_BID,      // Client (Bidder) gửi yêu cầu đặt giá
    GET_AUCTIONS,   // Client yêu cầu lấy danh sách các phiên đang chạy
    SET_AUTO_BID    // Client cài đặt tính năng đấu giá tự động
}
