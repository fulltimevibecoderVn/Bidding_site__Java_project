package com.bidvault.controller;

import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import com.bidvault.networking.Message;
import com.bidvault.networking.MessageType;
import com.bidvault.networking.ServerClient;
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
 * Controller cho màn hình shell chính (MainShell.fxml) — "khung" chứa toàn bộ ứng dụng.
 *
 * <p><b>Vai trò:</b> MainShell là layout tổng, gồm:
 * <ul>
 *   <li>Sidebar (thanh điều hướng trái) với các nút nav</li>
 *   <li>Topbar (thanh trên) với tên user, avatar, nút thông báo</li>
 *   <li>contentPane (StackPane trung tâm) — nơi tải các màn hình con</li>
 * </ul>
 * </p>
 *
 * <p><b>Shell Pattern (SPA-like):</b> Không reload toàn bộ window khi chuyển trang.
 * Chỉ thay đổi nội dung trong contentPane → hiệu ứng mượt như Single Page App.
 * Shell giữ nguyên sidebar, topbar; chỉ contentPane thay đổi.</p>
 *
 * <p><b>Role-based Navigation:</b>
 * <ul>
 *   <li>BIDDER: navAuctions, navHistory, navNotif, navAccount</li>
 *   <li>SELLER: + navSeller (quản lý sản phẩm)</li>
 *   <li>ADMIN: navAdminUsers, navAdminAuctions (ẩn navAuctions, navHistory)</li>
 * </ul>
 * </p>
 *
 * <p><b>Global Push Listener:</b> Shell đăng ký 1 globalMsgListener với ServerClient.
 * Nhận tất cả Message push từ server và tạo thông báo theo role:
 * <ul>
 *   <li>SELLER: thông báo khi có người đặt giá vào phiên của mình</li>
 *   <li>BIDDER: thông báo khi đang dẫn đầu hoặc bị vượt giá</li>
 *   <li>ADMIN: thông báo tất cả bid và thay đổi profile</li>
 * </ul>
 * </p>
 *
 * <p><b>NOTIF_LIST:</b> Danh sách static — dùng chung toàn app, tối đa 50 mục.
 * NotificationsController đọc từ đây để hiển thị.</p>
 */
public class MainShellController {

    // ═══════════════════════════════════════════════════════
    // Static Notification Store — chia sẻ toàn app
    // ═══════════════════════════════════════════════════════

    /**
     * Danh sách thông báo in-memory dùng chung toàn ứng dụng.
     * Static: tất cả controller đều truy cập cùng 1 list này.
     * Tối đa 50 mục — cũ nhất bị xóa khi vượt giới hạn.
     */
    public static final List<NotifItem> NOTIF_LIST = new ArrayList<>();

    /**
     * DTO thông báo — lưu nội dung, thời gian và trạng thái đọc.
     *
     * <p>Static inner class để NotificationsController có thể import
     * MainShellController.NotifItem mà không cần file riêng.</p>
     */
    public static class NotifItem {

        /** Nội dung thông báo — hiển thị trong NotificationsController. */
        public final String message;

        /** Thời gian tạo thông báo dạng "HH:mm" (ví dụ: "14:30"). */
        public final String time;

        /** Trạng thái đọc — false khi mới tạo, true sau khi user xem. */
        public boolean read;

        /**
         * Tạo NotifItem mới với thời gian hiện tại và trạng thái chưa đọc.
         *
         * @param message Nội dung thông báo
         */
        public NotifItem(String message) {
            this.message = message;
            // LocalTime.now().format(): lấy giờ hiện tại dạng "HH:mm" (vd: "14:30")
            this.time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            this.read = false; // Mới tạo → chưa đọc
        }
    }

    /**
     * Thêm thông báo mới vào đầu danh sách (mới nhất lên đầu).
     *
     * <p>Thread-safe về list operations nhưng NOTIF_LIST bản thân không synchronized.
     * Trong thực tế, pushNotification() được gọi từ Platform.runLater()
     * → luôn trên JavaFX thread → an toàn.</p>
     *
     * @param message Nội dung thông báo cần thêm
     */
    public static void pushNotification(String message) {
        NOTIF_LIST.add(0, new NotifItem(message)); // add(0,...) = thêm vào đầu list
        // Giới hạn 50 mục — xóa mục cuối (cũ nhất) nếu vượt
        if (NOTIF_LIST.size() > 50) NOTIF_LIST.remove(NOTIF_LIST.size() - 1);
    }

    // ═══════════════════════════════════════════════════════
    // FXML Fields — Layout Components
    // ═══════════════════════════════════════════════════════

    /**
     * Vùng nội dung trung tâm — nơi load các màn hình con.
     * StackPane: chứa nhiều node chồng lên nhau, chỉ node trên cùng visible.
     * loadScreen() gọi setAll() để thay thế toàn bộ content.
     */
    @FXML private StackPane contentPane;

    /** Nhãn tên người dùng trên topbar (fullName hoặc username). */
    @FXML private Label lblUserName;

    /** Nhãn chữ cái đầu tên — dùng làm avatar chữ (ví dụ: "N" cho "Nguyễn Văn An"). */
    @FXML private Label lblUserInitial;

    /** Nhãn vai trò người dùng (BIDDER / SELLER / ADMIN). */
    @FXML private Label lblUserRole;

    /** Nhãn tiêu đề trang hiện đang hiển thị. */
    @FXML private Label lblPageTitle;

    // Sidebar navigation buttons — mỗi nút tương ứng 1 màn hình
    @FXML private Button navAuctions;      // Danh sách phiên đấu giá (BIDDER/SELLER)
    @FXML private Button navHistory;       // Lịch sử bid của Bidder
    @FXML private Button navNotif;         // Thông báo
    @FXML private Button navAccount;       // Tài khoản cá nhân
    @FXML private Button navSeller;        // Quản lý sản phẩm (SELLER/ADMIN)
    @FXML private Button navAdminUsers;    // Quản lý người dùng (ADMIN)
    @FXML private Button navAdminAuctions; // Quản lý phiên đấu giá (ADMIN)
    @FXML private Button navAdminMod;      // Kiểm duyệt (ADMIN — chưa implement)
    @FXML private Button navAdminReports;  // Báo cáo (ADMIN — chưa implement)

    // ═══════════════════════════════════════════════════════
    // State
    // ═══════════════════════════════════════════════════════

    /** Người dùng đang đăng nhập — được set sau khi LoginController thành công. */
    private User currentUser;

    /**
     * Cache lưu ID người dẫn đầu (winner) của từng phiên đấu giá theo thời gian thực.
     * Key = auctionId, Value = winnerId của lần push gần nhất.
     *
     * <p>Dùng để phát hiện "outbid" — khi Bidder từng dẫn đầu nhưng bị người khác vượt.
     * ConcurrentHashMap vì push-listener thread (không phải UI thread) ghi vào đây.</p>
     */
    private final Map<String, String> lastWinnerCache = new ConcurrentHashMap<>();

    /**
     * Listener nhận tất cả Message push từ server.
     * Lưu tham chiếu để có thể removeMessageListener() khi đăng xuất — tránh memory leak.
     */
    private Consumer<Message> globalMsgListener;

    // ═══════════════════════════════════════════════════════
    // Initialization
    // ═══════════════════════════════════════════════════════

    /**
     * Khởi tạo controller — gán hover effects cho tất cả nav buttons.
     *
     * <p>Phải khai báo sau @FXML fields (JavaFX inject trước khi gọi initialize()).
     * Các button null-safe với null check ở đầu vòng lặp.</p>
     */
    @FXML
    public void initialize() {
        // Mảng tất cả nav buttons — dùng để áp dụng hover effect hàng loạt
        Button[] allNav = {
            navAuctions, navHistory, navNotif, navAccount,
            navSeller, navAdminUsers, navAdminAuctions, navAdminMod, navAdminReports
        };
        for (Button b : allNav) {
            if (b == null) continue; // Skip button không có trong FXML (ADMIN-only buttons)
            b.setStyle(NAV_NORMAL);  // Style mặc định (không active)

            // Hover effect: thay style khi chuột vào/ra
            // Kiểm tra không override active style (chứa "#1d4ed8")
            b.setOnMouseEntered(e -> { if (!b.getStyle().contains("#1d4ed8")) b.setStyle(NAV_HOVER); });
            b.setOnMouseExited(e ->  { if (!b.getStyle().contains("#1d4ed8")) b.setStyle(NAV_NORMAL); });
        }
    }

    // ═══════════════════════════════════════════════════════
    // Setup cho User đăng nhập
    // ═══════════════════════════════════════════════════════

    /**
     * Thiết lập shell cho user đã đăng nhập — được gọi từ LoginController.navigateToShell().
     *
     * <p><b>Luồng setup:</b>
     * <ol>
     *   <li>Lưu currentUser</li>
     *   <li>Hủy globalMsgListener cũ (nếu đã đăng nhập trước) → đăng ký mới</li>
     *   <li>Cập nhật topbar (tên, avatar, role)</li>
     *   <li>Hiện/ẩn nav buttons theo role</li>
     *   <li>Load màn hình mặc định (Dashboard cho BIDDER/SELLER, AdminPanel cho ADMIN)</li>
     * </ol>
     * </p>
     *
     * @param user User đã được xác thực từ server
     */
    public void setCurrentUser(User user) {
        this.currentUser = user;

        // [1] Hủy listener cũ trước khi đăng ký mới — tránh listener tích lũy
        if (globalMsgListener != null) {
            ServerClient.getInstance().removeMessageListener(globalMsgListener);
        }
        lastWinnerCache.clear(); // Reset cache khi đổi user (đăng nhập lại)

        // [2] Tạo global listener xử lý tất cả Message push theo role
        globalMsgListener = msg -> {
            // Xử lý BID_UPDATE — ai đó vừa đặt giá trong hệ thống
            if (msg.getType() == MessageType.BID_UPDATE
                    && msg.getPayload() instanceof com.bidvault.dto.Auction auction) {

                String bidderName = msg.getSenderId() != null ? msg.getSenderId() : "Ai đó";
                String priceStr   = String.format("%,.0f₫", auction.getCurrentPriceRaw()); // Định dạng số tiền
                String itemName   = auction.getItemName();     // Tên sản phẩm đang đấu giá
                String newWinner  = auction.getCurrentWinnerId(); // Người dẫn đầu mới

                if (currentUser.getRole() == UserRole.SELLER
                        && currentUser.getId().equals(auction.getSellerId())) {
                    // SELLER: thông báo khi có người đặt giá VÀO PHIÊN CỦA MÌNH
                    Platform.runLater(() -> pushNotification(
                            "💰 " + bidderName + " vừa đặt " + priceStr
                                    + " trong phiên [" + itemName + "]"));

                } else if (currentUser.getRole() == UserRole.ADMIN) {
                    // ADMIN: nhận TỔNG HỢP tất cả bid trong hệ thống (không lọc)
                    Platform.runLater(() -> pushNotification(
                            "💰 " + bidderName + " vừa đặt " + priceStr
                                    + " trong phiên [" + itemName + "]"));

                } else if (currentUser.getRole() == UserRole.BIDDER) {
                    // BIDDER: phát hiện trạng thái dẫn đầu của bản thân
                    String myId       = currentUser.getId();
                    String prevWinner = lastWinnerCache.get(auction.getAuctionId()); // Winner lần trước
                    // Cập nhật cache với winner mới nhất
                    lastWinnerCache.put(auction.getAuctionId(), newWinner != null ? newWinner : "");

                    if (newWinner != null && newWinner.equals(myId)) {
                        // Tôi vừa trở thành người dẫn đầu
                        Platform.runLater(() -> pushNotification(
                                "🥇 Bạn đang dẫn đầu phiên [" + itemName + "]!"));
                    } else if (prevWinner != null && prevWinner.equals(myId)
                            && newWinner != null && !newWinner.equals(myId)) {
                        // Tôi từng dẫn đầu (prevWinner) nhưng giờ người khác dẫn (newWinner != myId)
                        Platform.runLater(() -> pushNotification(
                                "⚡ Bạn bị vượt giá trong phiên [" + itemName + "]!"));
                    }
                }

            } else if (msg.getType() == MessageType.PROFILE_UPDATED
                    && currentUser.getRole() == UserRole.ADMIN) {
                // ADMIN: thông báo khi bất kỳ user nào cập nhật thông tin cá nhân
                String who = msg.getSenderId() != null ? msg.getSenderId() : "Ai đó";
                Platform.runLater(() -> pushNotification(
                        "👤 " + who + " đã thay đổi thông tin cá nhân"));
            }
        };
        ServerClient.getInstance().addMessageListener(globalMsgListener); // Đăng ký listener

        // [3] Cập nhật topbar với thông tin user
        if (lblUserName != null) {
            // Ưu tiên fullName, fallback về username nếu fullName trống
            lblUserName.setText(user.getFullName() != null && !user.getFullName().isBlank()
                    ? user.getFullName() : user.getUsername());
        }
        if (lblUserRole != null) {
            lblUserRole.setText(user.getRole().name()); // "BIDDER", "SELLER", hoặc "ADMIN"
        }
        if (lblUserInitial != null) {
            // Lấy chữ cái đầu của tên để làm avatar chữ (ví dụ: "N" cho "Nguyễn Văn An")
            String name = user.getFullName() != null && !user.getFullName().isBlank()
                    ? user.getFullName() : user.getUsername();
            lblUserInitial.setText(String.valueOf(name.charAt(0)).toUpperCase()); // Viết hoa
        }

        // [4] Hiện nav buttons theo role
        if (user.getRole() == UserRole.SELLER || user.getRole() == UserRole.ADMIN) {
            // SELLER và ADMIN đều thấy navSeller (quản lý sản phẩm)
            if (navSeller != null) { navSeller.setVisible(true); navSeller.setManaged(true); }
        }
        if (user.getRole() == UserRole.ADMIN) {
            // ADMIN: ẩn các nav của Bidder (không cần xem đấu giá như bidder)
            if (navAuctions != null) { navAuctions.setVisible(false); navAuctions.setManaged(false); }
            if (navHistory  != null) { navHistory.setVisible(false);  navHistory.setManaged(false); }
            // Hiện nav ADMIN-specific
            if (navAdminUsers    != null) { navAdminUsers.setVisible(true);    navAdminUsers.setManaged(true); }
            if (navAdminAuctions != null) { navAdminAuctions.setVisible(true); navAdminAuctions.setManaged(true); }
            // Ẩn nav ADMIN chưa implement
            if (navAdminMod     != null) { navAdminMod.setVisible(false);     navAdminMod.setManaged(false); }
            if (navAdminReports != null) { navAdminReports.setVisible(false);  navAdminReports.setManaged(false); }
        }

        // [5] Load màn hình mặc định theo role
        if (user.getRole() == UserRole.ADMIN) {
            loadScreen("/fxml/AdminPanel.fxml"); // Admin → quản lý người dùng
            setActive(navAdminUsers);
            if (lblPageTitle != null) lblPageTitle.setText("Người dùng");
        } else {
            loadScreen("/fxml/Dashboard.fxml"); // BIDDER/SELLER → dashboard phiên đấu giá
            setActive(navAuctions);
            if (lblPageTitle != null) lblPageTitle.setText("Phiên đấu giá");
        }
    }

    // ═══════════════════════════════════════════════════════
    // Navigation Event Handlers
    // ═══════════════════════════════════════════════════════

    /** Chuyển sang màn hình danh sách phiên đấu giá. */
    @FXML private void onNavAuctions()    { setActive(navAuctions);    setTitle("Phiên đấu giá");  loadScreen("/fxml/Dashboard.fxml"); }

    /** Chuyển sang màn hình lịch sử bid. */
    @FXML private void onNavHistory()     { setActive(navHistory);     setTitle("Lịch sử bid");    loadScreen("/fxml/History.fxml"); }

    /** Chuyển sang màn hình thông báo. */
    @FXML private void onNavNotif()       { setActive(navNotif);       setTitle("Thông báo");      loadScreen("/fxml/Notifications.fxml"); }

    /** Chuyển sang màn hình tài khoản cá nhân. */
    @FXML private void onNavAccount()     { setActive(navAccount);     setTitle("Tài khoản");      loadScreen("/fxml/Profile.fxml"); }

    /** Chuyển sang màn hình quản lý sản phẩm (SELLER/ADMIN). */
    @FXML private void onNavSeller()      { setActive(navSeller);      setTitle("Quản lý bán");    loadScreen("/fxml/ManageItems.fxml"); }

    /** Chuyển sang màn hình quản lý người dùng (ADMIN). */
    @FXML private void onNavAdminUsers()  { setActive(navAdminUsers);  setTitle("Người dùng");     loadScreen("/fxml/AdminPanel.fxml"); }

    /** Chuyển sang màn hình quản lý phiên đấu giá (ADMIN). */
    @FXML private void onNavAdminAuctions(){ setActive(navAdminAuctions); setTitle("Phiên đấu giá"); loadScreen("/fxml/AdminAuctions.fxml"); }

    /** Kiểm duyệt (ADMIN — hiện tạm dùng lại AdminPanel). */
    @FXML private void onNavAdminMod()    { setActive(navAdminUsers);  setTitle("Người dùng");     loadScreen("/fxml/AdminPanel.fxml"); }

    /** Báo cáo (ADMIN — hiện tạm dùng lại AdminPanel). */
    @FXML private void onNavAdminReports(){ setActive(navAdminUsers);  setTitle("Người dùng");     loadScreen("/fxml/AdminPanel.fxml"); }

    /** Mở thông báo từ topbar bell icon. */
    @FXML private void onOpenNotif()      { setActive(navNotif);       setTitle("Thông báo");      loadScreen("/fxml/Notifications.fxml"); }

    /** Mở tài khoản từ topbar avatar. */
    @FXML private void onOpenProfile()    { setActive(navAccount);     setTitle("Tài khoản");      loadScreen("/fxml/Profile.fxml"); }

    /**
     * Đăng xuất: hủy listener, ngắt kết nối server, quay về Login.
     */
    @FXML
    private void onLogout() {
        try {
            // Hủy global listener để tránh memory leak
            if (globalMsgListener != null) {
                ServerClient.getInstance().removeMessageListener(globalMsgListener);
                globalMsgListener = null; // GC có thể thu hồi
            }
            lastWinnerCache.clear(); // Xóa cache

            if (currentUser != null) currentUser.logout(); // Cập nhật trạng thái User (isLoggedIn=false)

            // Ngắt kết nối server (đóng socket, push listener)
            ServerClient.getInstance().disconnect();

            // Quay về màn hình Login
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Login.fxml"));
            Parent root = loader.load();
            Stage stage = (Stage) contentPane.getScene().getWindow(); // Lấy stage từ contentPane
            stage.setScene(new Scene(root, 900, 620));
            stage.setMinWidth(900);
            stage.setMinHeight(620);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ═══════════════════════════════════════════════════════
    // Screen Loading
    // ═══════════════════════════════════════════════════════

    /**
     * @return StackPane contentPane — để controller con có thể thêm node trực tiếp
     */
    public StackPane getContentPane() { return contentPane; }

    /**
     * Tải màn hình con vào contentPane.
     *
     * <p><b>Dependency Injection:</b>
     * <ul>
     *   <li>Nếu controller con implement {@link DashboardController}: gọi setCurrentUser()</li>
     *   <li>Nếu controller con implement {@link ShellAware}: gọi setShell(this)
     *       — cho phép controller con điều hướng qua shell</li>
     * </ul>
     * </p>
     *
     * <p>{@code contentPane.getChildren().setAll(screen)}: xóa nội dung cũ và thêm mới.
     * setAll = clear() + addAll() trong 1 lần gọi.</p>
     *
     * @param fxmlPath Đường dẫn classpath đến FXML (ví dụ: "/fxml/Dashboard.fxml")
     */
    public void loadScreen(String fxmlPath) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Node screen = loader.load(); // Load FXML và tạo controller
            Object ctrl = loader.getController(); // Lấy controller instance

            // Inject currentUser nếu controller cần (implement DashboardController)
            if (ctrl instanceof DashboardController dc) dc.setCurrentUser(currentUser);

            // Inject shell reference nếu controller cần navigate (implement ShellAware)
            if (ctrl instanceof ShellAware sa) sa.setShell(this);

            // Thay thế nội dung contentPane bằng màn hình mới
            contentPane.getChildren().setAll(screen);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ═══════════════════════════════════════════════════════
    // Navigation Styling (CSS inline)
    // ═══════════════════════════════════════════════════════

    /** CSS cho nav button ở trạng thái bình thường (màu xám, background transparent). */
    private static final String NAV_NORMAL =
            "-fx-background-color: transparent; -fx-text-fill: #94a3b8; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-alignment: CENTER_LEFT;";

    /** CSS cho nav button khi hover (background tối hơn một chút). */
    private static final String NAV_HOVER =
            "-fx-background-color: #1e293b; -fx-text-fill: #e2e8f0; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-alignment: CENTER_LEFT;";

    /** CSS cho nav button đang active/selected (background xanh nổi bật). */
    private static final String NAV_ACTIVE =
            "-fx-background-color: #1d4ed8; -fx-text-fill: #ffffff; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-font-weight: bold; -fx-alignment: CENTER_LEFT;";

    /**
     * Cập nhật tiêu đề trang trên topbar.
     *
     * @param title Tiêu đề mới (ví dụ: "Phiên đấu giá", "Tài khoản")
     */
    private void setTitle(String title) {
        if (lblPageTitle != null) lblPageTitle.setText(title);
    }

    /**
     * Đặt 1 nav button thành active, reset tất cả button còn lại về normal.
     *
     * <p>Chỉ 1 button active tại mỗi thời điểm — tương ứng trang đang hiển thị.</p>
     *
     * @param active Button cần active (null-safe — kiểm tra null trước khi setStyle)
     */
    private void setActive(Button active) {
        Button[] all = {
            navAuctions, navHistory, navNotif, navAccount,
            navSeller, navAdminUsers, navAdminAuctions, navAdminMod, navAdminReports
        };
        // Reset tất cả về normal style
        for (Button b : all) {
            if (b == null) continue;
            b.setStyle(NAV_NORMAL);
        }
        // Set active style cho button được chọn
        if (active != null) active.setStyle(NAV_ACTIVE);
    }
}
