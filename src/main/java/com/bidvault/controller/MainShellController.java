package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;
import com.bidvault.NETWORKING.Message;
import com.bidvault.NETWORKING.MessageType;
import com.bidvault.NETWORKING.ServerClient;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Controller cho màn hình shell chính (MainShell.fxml).
 * Quản lý thanh điều hướng sidebar, topbar và vùng nội dung trung tâm.
 * Đóng vai trò là điểm trung chuyển giữa các màn hình con trong ứng dụng.
 */
public class MainShellController {

    /**
     * Danh sách thông báo in-memory dùng chung toàn ứng dụng (tối đa 50 mục).
     */
    public static final List<NotifItem> NOTIF_LIST = new ArrayList<>();

    /**
     * Đại diện cho một thông báo hệ thống.
     */
    public static class NotifItem {

        /** Nội dung thông báo. */
        public final String message;

        /** Thời gian tạo thông báo (định dạng HH:mm). */
        public final String time;

        /** Trạng thái đã đọc hay chưa. */
        public boolean read;

        /**
         * Tạo thông báo mới với thời gian hiện tại và trạng thái chưa đọc.
         *
         * @param message nội dung thông báo
         */
        public NotifItem(String message) {
            this.message = message;
            this.time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            this.read = false;
        }
    }

    /**
     * Đẩy thông báo mới vào đầu danh sách {@link #NOTIF_LIST}.
     * Danh sách bị giới hạn tối đa 50 mục; mục cũ nhất sẽ bị xóa nếu vượt giới hạn.
     * Phương thức này an toàn để gọi từ bất kỳ thread nào.
     *
     * @param message nội dung thông báo cần đẩy vào
     */
    public static void pushNotification(String message) {
        NOTIF_LIST.add(0, new NotifItem(message));
        if (NOTIF_LIST.size() > 50) NOTIF_LIST.remove(NOTIF_LIST.size() - 1);
    }

    /** Vùng hiển thị nội dung màn hình con. */
    @FXML private StackPane contentPane;

    /** Nhãn hiển thị tên người dùng trên topbar. */
    @FXML private Label lblUserName;

    /** Nhãn hiển thị chữ cái đầu của tên người dùng trên topbar. */
    @FXML private Label lblUserInitial;

    /** Nhãn hiển thị vai trò của người dùng trên topbar. */
    @FXML private Label lblUserRole;

    /** Nhãn tiêu đề trang hiện tại trên topbar. */
    @FXML private Label lblPageTitle;

    /** Nút điều hướng đến màn hình danh sách phiên đấu giá. */
    @FXML private Button navAuctions;

    /** Nút điều hướng đến màn hình lịch sử bid. */
    @FXML private Button navHistory;

    /** Nút điều hướng đến màn hình thông báo. */
    @FXML private Button navNotif;

    /** Nút điều hướng đến màn hình tài khoản. */
    @FXML private Button navAccount;

    /** Nút điều hướng đến màn hình quản lý bán hàng (chỉ Seller/Admin). */
    @FXML private Button navSeller;

    /** Nút điều hướng đến màn hình quản lý người dùng (chỉ Admin). */
    @FXML private Button navAdminUsers;

    /** Nút điều hướng đến màn hình quản lý phiên đấu giá (chỉ Admin). */
    @FXML private Button navAdminAuctions;

    /** Nút điều hướng mô đun kiểm duyệt (chỉ Admin). */
    @FXML private Button navAdminMod;

    /** Nút điều hướng mô đun báo cáo (chỉ Admin). */
    @FXML private Button navAdminReports;

    /** Người dùng hiện đang đăng nhập. */
    private User currentUser;

    /**
     * Cache lưu người dẫn đầu (winner ID) của từng phiên đấu giá.
     * Dùng để phát hiện khi bidder bị vượt giá (outbid).
     * Key = auctionId, Value = winnerId lần push trước.
     */
    private final Map<String, String> lastWinnerCache = new ConcurrentHashMap<>();

    /**
     * Listener nhận Message push từ server theo thời gian thực.
     * Được đăng ký khi người dùng đăng nhập và hủy khi đăng xuất.
     */
    private Consumer<Message> globalMsgListener;

    /**
     * Thiết lập người dùng hiện tại, cập nhật topbar và tải màn hình mặc định.
     *
     * @param user người dùng đã đăng nhập thành công
     */
    public void setCurrentUser(User user) {
        this.currentUser = user;

        // Hủy listener cũ (nếu có) trước khi đăng ký mới
        if (globalMsgListener != null) {
            ServerClient.getInstance().removeMessageListener(globalMsgListener);
        }
        lastWinnerCache.clear();

        // Đăng ký listener nhận push từ server để xử lý thông báo theo vai trò
        globalMsgListener = msg -> {
            if (msg.getType() == MessageType.BID_UPDATE
                    && msg.getPayload() instanceof com.bidvault.model.Auction auction) {

                String bidderName = msg.getSenderId() != null ? msg.getSenderId() : "Ai đó";
                String priceStr   = String.format("%,.0f₫", auction.getCurrentPriceRaw());
                String itemName   = auction.getItemName();
                String newWinner  = auction.getCurrentWinnerId();

                if (currentUser.getRole() == UserRole.SELLER
                        && currentUser.getId().equals(auction.getSellerId())) {
                    // Seller: thông báo khi có người đặt giá vào phiên của mình
                    Platform.runLater(() -> pushNotification(
                            "💰 " + bidderName + " vừa đặt " + priceStr
                                    + " trong phiên [" + itemName + "]"));

                } else if (currentUser.getRole() == UserRole.ADMIN) {
                    // Admin: thông báo tất cả bid trong hệ thống
                    Platform.runLater(() -> pushNotification(
                            "💰 " + bidderName + " vừa đặt " + priceStr
                                    + " trong phiên [" + itemName + "]"));

                } else if (currentUser.getRole() == UserRole.BIDDER) {
                    // Bidder: phát hiện dẫn đầu hoặc bị vượt giá
                    String myId      = currentUser.getId();
                    String prevWinner = lastWinnerCache.get(auction.getAuctionId());
                    lastWinnerCache.put(auction.getAuctionId(),
                            newWinner != null ? newWinner : "");

                    if (newWinner != null && newWinner.equals(myId)) {
                        Platform.runLater(() -> pushNotification(
                                "🥇 Bạn đang dẫn đầu phiên [" + itemName + "]!"));
                    } else if (prevWinner != null && prevWinner.equals(myId)
                            && newWinner != null && !newWinner.equals(myId)) {
                        Platform.runLater(() -> pushNotification(
                                "⚡ Bạn bị vượt giá trong phiên [" + itemName + "]!"));
                    }
                }

            } else if (msg.getType() == MessageType.PROFILE_UPDATED
                    && currentUser.getRole() == UserRole.ADMIN) {
                // Admin: thông báo khi bất kỳ người dùng nào thay đổi thông tin cá nhân
                String who = msg.getSenderId() != null ? msg.getSenderId() : "Ai đó";
                Platform.runLater(() -> pushNotification(
                        "👤 " + who + " đã thay đổi thông tin cá nhân"));
            }
        };
        ServerClient.getInstance().addMessageListener(globalMsgListener);

        if (lblUserName != null)
            lblUserName.setText(user.getFullName() != null && !user.getFullName().isBlank()
                    ? user.getFullName() : user.getUsername());
        if (lblUserRole != null)
            lblUserRole.setText(user.getRole().name());
        if (lblUserInitial != null) {
            String name = user.getFullName() != null && !user.getFullName().isBlank()
                    ? user.getFullName() : user.getUsername();
            lblUserInitial.setText(String.valueOf(name.charAt(0)).toUpperCase());
        }

        if (user.getRole() == UserRole.SELLER || user.getRole() == UserRole.ADMIN) {
            if (navSeller != null) { navSeller.setVisible(true); navSeller.setManaged(true); }
        }

        if (user.getRole() == UserRole.ADMIN) {
            if (navAuctions != null) { navAuctions.setVisible(false); navAuctions.setManaged(false); }
            if (navHistory != null) { navHistory.setVisible(false); navHistory.setManaged(false); }
            if (navAdminUsers    != null) { navAdminUsers.setVisible(true);    navAdminUsers.setManaged(true); }
            if (navAdminAuctions != null) { navAdminAuctions.setVisible(true); navAdminAuctions.setManaged(true); }
            if (navAdminMod      != null) { navAdminMod.setVisible(false);      navAdminMod.setManaged(false); }
            if (navAdminReports  != null) { navAdminReports.setVisible(false);  navAdminReports.setManaged(false); }
        }

        if (user.getRole() == UserRole.ADMIN) {
            loadScreen("/fxml/AdminPanel.fxml");
            setActive(navAdminUsers);
            if (lblPageTitle != null) lblPageTitle.setText("Người dùng");
        } else {
            loadScreen("/fxml/Dashboard.fxml");
            setActive(navAuctions);
            if (lblPageTitle != null) lblPageTitle.setText("Phiên đấu giá");
        }
    }

    /** Xử lý điều hướng đến màn hình danh sách phiên đấu giá. */
    @FXML private void onNavAuctions()    { setActive(navAuctions);    setTitle("Phiên đấu giá");   loadScreen("/fxml/Dashboard.fxml"); }

    /** Xử lý điều hướng đến màn hình lịch sử bid. */
    @FXML private void onNavHistory()     { setActive(navHistory);     setTitle("Lịch sử bid");     loadScreen("/fxml/History.fxml"); }

    /** Xử lý điều hướng đến màn hình thông báo. */
    @FXML private void onNavNotif()       { setActive(navNotif); setTitle("Thông báo"); loadScreen("/fxml/Notifications.fxml"); }

    /** Xử lý điều hướng đến màn hình tài khoản cá nhân. */
    @FXML private void onNavAccount()     { setActive(navAccount);     setTitle("Tài khoản");       loadScreen("/fxml/Profile.fxml"); }

    /** Xử lý điều hướng đến màn hình quản lý bán hàng. */
    @FXML private void onNavSeller()      { setActive(navSeller);      setTitle("Quản lý bán");     loadScreen("/fxml/ManageItems.fxml"); }

    /** Xử lý điều hướng đến màn hình quản lý người dùng (Admin). */
    @FXML private void onNavAdminUsers()  { setActive(navAdminUsers);  setTitle("Người dùng");      loadScreen("/fxml/AdminPanel.fxml"); }

    /** Xử lý điều hướng đến màn hình quản lý phiên đấu giá (Admin). */
    @FXML private void onNavAdminAuctions(){ setActive(navAdminAuctions); setTitle("Phiên đấu giá"); loadScreen("/fxml/AdminAuctions.fxml"); }

    /** Xử lý điều hướng đến mô đun kiểm duyệt (Admin). */
    @FXML private void onNavAdminMod()    { setActive(navAdminUsers);  setTitle("Người dùng");      loadScreen("/fxml/AdminPanel.fxml"); }

    /** Xử lý điều hướng đến mô đun báo cáo (Admin). */
    @FXML private void onNavAdminReports(){ setActive(navAdminUsers);  setTitle("Người dùng");      loadScreen("/fxml/AdminPanel.fxml"); }

    /** Xử lý mở màn hình thông báo từ topbar. */
    @FXML private void onOpenNotif()   { setActive(navNotif); setTitle("Thông báo"); loadScreen("/fxml/Notifications.fxml"); }

    /** Xử lý mở màn hình tài khoản từ topbar. */
    @FXML private void onOpenProfile() { setActive(navAccount); setTitle("Tài khoản"); loadScreen("/fxml/Profile.fxml"); }

    /**
     * Xử lý sự kiện đăng xuất: gọi logout, ngắt kết nối server và quay về màn hình đăng nhập.
     */
    @FXML private void onLogout() {
        try {
            // Hủy đăng ký listener trước khi đăng xuất
            if (globalMsgListener != null) {
                ServerClient.getInstance().removeMessageListener(globalMsgListener);
                globalMsgListener = null;
            }
            lastWinnerCache.clear();
            if (currentUser != null) currentUser.logout();
            ServerClient.getInstance().disconnect();
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Login.fxml"));
            Parent root = loader.load();
            Stage stage = (Stage) contentPane.getScene().getWindow();
            stage.setScene(new Scene(root, 900, 620));
            stage.setMinWidth(900);
            stage.setMinHeight(620);
        } catch (Exception e) { e.printStackTrace(); }
    }

    /**
     * Trả về vùng nội dung trung tâm để các controller khác có thể thao tác trực tiếp.
     *
     * @return {@link StackPane} chứa màn hình con đang hiển thị
     */
    public StackPane getContentPane() { return contentPane; }

    /**
     * Tải và hiển thị màn hình con theo đường dẫn FXML.
     * Tự động truyền {@code currentUser} và tham chiếu shell cho controller con nếu phù hợp.
     *
     * @param fxmlPath đường dẫn tài nguyên FXML (ví dụ: {@code "/fxml/Dashboard.fxml"})
     */
    public void loadScreen(String fxmlPath) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Node screen = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc) dc.setCurrentUser(currentUser);
            if (ctrl instanceof ShellAware sa) sa.setShell(this);
            contentPane.getChildren().setAll(screen);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** CSS style cho nút điều hướng ở trạng thái bình thường. */
    private static final String NAV_NORMAL =
            "-fx-background-color: transparent; -fx-text-fill: #94a3b8; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-alignment: CENTER_LEFT;";

    /** CSS style cho nút điều hướng khi hover. */
    private static final String NAV_HOVER =
            "-fx-background-color: #1e293b; -fx-text-fill: #e2e8f0; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-alignment: CENTER_LEFT;";

    /** CSS style cho nút điều hướng khi đang active. */
    private static final String NAV_ACTIVE =
            "-fx-background-color: #1d4ed8; -fx-text-fill: #ffffff; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-font-weight: bold; -fx-alignment: CENTER_LEFT;";

    /**
     * Khởi tạo controller sau khi FXML được nạp.
     * Gán hiệu ứng hover cho tất cả các nút điều hướng trong sidebar.
     */
    @FXML
    public void initialize() {
        Button[] allNav = { navAuctions, navHistory, navNotif, navAccount,
                navSeller, navAdminUsers, navAdminAuctions, navAdminMod, navAdminReports };
        for (Button b : allNav) {
            if (b == null) continue;
            b.setStyle(NAV_NORMAL);
            b.setOnMouseEntered(e -> { if (!b.getStyle().contains("#1d4ed8")) b.setStyle(NAV_HOVER); });
            b.setOnMouseExited(e -> { if (!b.getStyle().contains("#1d4ed8")) b.setStyle(NAV_NORMAL); });
        }
    }

    /**
     * Cập nhật tiêu đề trang trên topbar.
     *
     * @param title tiêu đề cần hiển thị
     */
    private void setTitle(String title) {
        if (lblPageTitle != null) lblPageTitle.setText(title);
    }

    /**
     * Đặt nút được chọn thành trạng thái active và reset tất cả các nút còn lại.
     *
     * @param active nút cần được đánh dấu là active
     */
    private void setActive(Button active) {
        Button[] all = { navAuctions, navHistory, navNotif, navAccount,
                navSeller, navAdminUsers, navAdminAuctions, navAdminMod, navAdminReports };
        for (Button b : all) {
            if (b == null) continue;
            b.setStyle(NAV_NORMAL);
        }
        if (active != null) active.setStyle(NAV_ACTIVE);
    }
}
