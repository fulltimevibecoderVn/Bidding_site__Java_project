package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Controller cho màn hình thông báo (Notifications.fxml).
 * Hiển thị danh sách thông báo từ {@link MainShellController#NOTIF_LIST}
 * và cho phép người dùng đánh dấu đã đọc từng mục hoặc tất cả.
 */
public class NotificationsController implements DashboardController, ShellAware {

    /** Nhãn tóm tắt số lượng thông báo và số chưa đọc. */
    @FXML private Label lblSummary;

    /** Container chứa danh sách các hàng thông báo. */
    @FXML private VBox notificationList;

    /** Vùng hiển thị khi danh sách thông báo trống. */
    @FXML private VBox emptyState;

    /** Nút đánh dấu tất cả thông báo là đã đọc. */
    @FXML private Button btnMarkAllRead;

    /** Người dùng hiện đang đăng nhập. */
    private User currentUser;

    /** Tham chiếu đến shell chính để điều hướng. */
    private MainShellController shell;

    /**
     * {@inheritDoc}
     * Lưu người dùng và render danh sách thông báo.
     */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        render();
    }

    /** {@inheritDoc} */
    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    /**
     * Khởi tạo controller sau khi FXML được nạp và render danh sách thông báo.
     */
    @FXML
    public void initialize() {
        render();
    }

    /**
     * Xử lý sự kiện làm mới danh sách thông báo.
     */
    @FXML
    private void onRefresh() {
        render();
    }

    /**
     * Xử lý sự kiện đánh dấu tất cả thông báo là đã đọc.
     */
    @FXML
    private void onMarkAllRead() {
        for (MainShellController.NotifItem item : MainShellController.NOTIF_LIST) {
            item.read = true;
        }
        render();
    }

    /**
     * Xử lý sự kiện quay lại màn hình danh sách phiên đấu giá.
     */
    @FXML
    private void onBackToAuctions() {
        if (shell != null) {
            shell.loadScreen("/fxml/Dashboard.fxml");
        }
    }

    /**
     * Render lại toàn bộ danh sách thông báo từ {@link MainShellController#NOTIF_LIST}.
     * Cập nhật nhãn tóm tắt, trạng thái empty state và xây dựng các hàng thông báo.
     */
    private void render() {
        if (notificationList == null) return;

        notificationList.getChildren().clear();
        long unread = MainShellController.NOTIF_LIST.stream().filter(n -> !n.read).count();
        int total = MainShellController.NOTIF_LIST.size();

        if (lblSummary != null) {
            String name = currentUser != null ? currentUser.getUsername() : "người dùng";
            lblSummary.setText(total + " thông báo cho " + name + " · " + unread + " chưa đọc");
        }
        if (btnMarkAllRead != null) btnMarkAllRead.setDisable(unread == 0);

        boolean empty = MainShellController.NOTIF_LIST.isEmpty();
        if (emptyState != null) {
            emptyState.setVisible(empty);
            emptyState.setManaged(empty);
        }
        notificationList.setVisible(!empty);
        notificationList.setManaged(!empty);
        if (empty) return;

        for (MainShellController.NotifItem item : MainShellController.NOTIF_LIST) {
            notificationList.getChildren().add(buildRow(item));
        }
    }

    /**
     * Xây dựng một hàng hiển thị cho một thông báo.
     * Hàng bao gồm chấm trạng thái, nội dung thông báo + thời gian, và nút đánh dấu đã đọc.
     *
     * @param item đối tượng thông báo cần hiển thị
     * @return {@link HBox} đại diện cho hàng thông báo
     */
    private HBox buildRow(MainShellController.NotifItem item) {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(12, 14, 12, 14));
        row.setStyle(item.read
                ? "-fx-background-color: transparent; -fx-border-color: #e5e7eb; -fx-border-radius: 6;"
                : "-fx-background-color: #fff7ed; -fx-border-color: #fdba74; -fx-border-radius: 6;");

        Label dot = new Label(item.read ? "" : "●");
        dot.setMinWidth(18);
        dot.setStyle("-fx-text-fill: #f97316; -fx-font-size: 12px;");

        VBox textBox = new VBox(3);
        Label message = new Label(item.message);
        message.setWrapText(true);
        message.setStyle("-fx-font-size: 13px; -fx-text-fill: #111827;");
        Label time = new Label(item.time);
        time.setStyle("-fx-font-size: 11px; -fx-text-fill: #6b7280;");
        textBox.getChildren().addAll(message, time);
        HBox.setHgrow(textBox, Priority.ALWAYS);

        Button markRead = new Button(item.read ? "Đã đọc" : "Đánh dấu đọc");
        markRead.setDisable(item.read);
        markRead.setOnAction(e -> {
            item.read = true;
            render();
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        row.getChildren().addAll(dot, textBox, markRead);
        return row;
    }
}
