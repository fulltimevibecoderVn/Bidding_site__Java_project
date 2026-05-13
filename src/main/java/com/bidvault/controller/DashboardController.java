package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;

/**
 * Interface chung cho tất cả Dashboard controller.
 * Mỗi dashboard (Bidder/Seller/Admin) sẽ implement cái này.
 */
public interface DashboardController {
    void setCurrentUser(User user);
}
