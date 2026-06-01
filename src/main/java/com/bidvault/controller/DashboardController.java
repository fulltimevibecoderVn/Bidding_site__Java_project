package com.bidvault.controller;

import com.bidvault.domain.user.User;

/**
 * Interface chung cho tất cả controller cần nhận User đã đăng nhập.
 *
 * <p><b>Tại sao cần interface này?</b>
 * MainShellController.loadScreen() tải bất kỳ FXML nào và cần inject currentUser
 * vào controller tương ứng. Không biết trước controller là loại gì.
 * Với interface DashboardController, chỉ cần kiểm tra:
 * {@code if (ctrl instanceof DashboardController dc) dc.setCurrentUser(user);}</p>
 *
 * <p><b>Ai implement:</b> Hầu hết các controller được load qua shell:
 * DashboardBidderController, AuctionListController, ManageItemsController,
 * ProfileController, NotificationsController, AdminAuctionsController,
 * UserManagementController, MyBidsController, AuctionResultController...</p>
 *
 * @see MainShellController#loadScreen(String)  Nơi gọi setCurrentUser()
 * @see ShellAware  Interface bổ sung để inject shell reference
 */
public interface DashboardController {

    /**
     * Thiết lập người dùng hiện tại và khởi tạo nội dung màn hình.
     *
     * <p>Được MainShellController gọi ngay sau khi load FXML.
     * Controller nên gọi loadData() hay render() trong phương thức này.</p>
     *
     * @param user Người dùng đã đăng nhập (Bidder, Seller, hoặc Admin)
     */
    void setCurrentUser(User user);
}
