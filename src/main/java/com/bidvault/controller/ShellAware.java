package com.bidvault.controller;

/**
 * Interface đánh dấu controller cần tham chiếu đến {@link MainShellController}.
 *
 * <p><b>Tại sao cần interface này?</b>
 * Controller con (BiddingRoomController, ProfileController...) cần điều hướng
 * sang màn hình khác qua shell (shell.loadScreen("/fxml/...")).
 * Không thể gọi trực tiếp vì controller con không có reference đến shell.</p>
 *
 * <p><b>Cách dùng:</b>
 * <ol>
 *   <li>Controller implement ShellAware: {@code implements ShellAware}</li>
 *   <li>Khai báo: {@code private MainShellController shell;}</li>
 *   <li>Override setShell(): {@code this.shell = shell;}</li>
 *   <li>Dùng: {@code shell.loadScreen("/fxml/BiddingRoom.fxml");}</li>
 * </ol>
 * </p>
 *
 * <p><b>Khi nào MainShellController gọi setShell():</b>
 * Trong loadScreen() sau khi load FXML:
 * {@code if (ctrl instanceof ShellAware sa) sa.setShell(this);}</p>
 *
 * @see MainShellController#loadScreen(String)  Nơi inject shell reference
 * @see DashboardController  Interface inject User
 */
public interface ShellAware {

    /**
     * Thiết lập tham chiếu đến MainShellController chứa controller này.
     *
     * <p>Được gọi bởi MainShellController.loadScreen() ngay sau setCurrentUser().
     * Controller lưu tham chiếu để dùng khi cần điều hướng:
     * {@code shell.loadScreen("/fxml/BiddingRoom.fxml");}</p>
     *
     * @param shell Controller shell chính quản lý điều hướng toàn app
     */
    void setShell(MainShellController shell);
}
