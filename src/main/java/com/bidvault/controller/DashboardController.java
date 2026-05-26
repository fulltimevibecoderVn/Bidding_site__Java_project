package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;

/**
 * Interface chung cho tất cả Dashboard controller.
 * Mỗi dashboard (Bidder/Seller/Admin) sẽ implement cái này.
 */
public interface DashboardController {

    /**
     * Thiết lập người dùng hiện tại và khởi tạo nội dung màn hình.
     *
     * @param user người dùng đã đăng nhập
     */
    void setCurrentUser(User user);
}
