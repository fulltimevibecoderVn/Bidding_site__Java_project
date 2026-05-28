package com.bidvault.controller;

import com.bidvault.domain.auction.AuctionStatus;
import com.bidvault.repository.AuctionRepository;
import com.bidvault.repository.ItemRepository;
import com.bidvault.repository.UserRepository;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

import java.text.DecimalFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import com.bidvault.networking.ServerClient;
import com.bidvault.networking.Response;

/**
 * Controller cho màn hình hồ sơ người dùng (Profile.fxml).
 * Hiển thị thông tin cá nhân, thống kê hoạt động và lịch sử theo từng vai trò,
 * đồng thời cho phép cập nhật thông tin và đổi mật khẩu.
 */
public class ProfileController implements DashboardController, ShellAware {

    /** Nhãn hiển thị đồng hồ thời gian thực. */
    @FXML private Label lblClock;

    /** Nhãn hiển thị chữ cái viết tắt trên avatar. */
    @FXML private Label lblInitials;

    /** Nhãn hiển thị họ tên đầy đủ. */
    @FXML private Label lblFullName;

    /** Nhãn hiển thị tên đăng nhập. */
    @FXML private Label lblUsername;

    /** Nhãn badge hiển thị vai trò người dùng. */
    @FXML private Label lblRolePill;

    /** Nhãn hiển thị địa chỉ email. */
    @FXML private Label lblEmail;

    /** Nhãn hiển thị vai trò. */
    @FXML private Label lblRole;

    /** Nhãn hiển thị trạng thái tài khoản (Hoạt động / Bị khóa). */
    @FXML private Label lblStatus;

    /** Nhãn hiển thị mã định danh người dùng. */
    @FXML private Label lblId;

    /** Nhãn giá trị thống kê ô 1. */
    @FXML private Label lblStat1Val;

    /** Nhãn tiêu đề thống kê ô 1. */
    @FXML private Label lblStat1Key;

    /** Nhãn giá trị thống kê ô 2. */
    @FXML private Label lblStat2Val;

    /** Nhãn tiêu đề thống kê ô 2. */
    @FXML private Label lblStat2Key;

    /** Nhãn giá trị thống kê ô 3. */
    @FXML private Label lblStat3Val;

    /** Nhãn tiêu đề thống kê ô 3. */
    @FXML private Label lblStat3Key;

    /** Nhãn giá trị thống kê ô 4. */
    @FXML private Label lblStat4Val;

    /** Nhãn tiêu đề thống kê ô 4. */
    @FXML private Label lblStat4Key;

    /** Container chứa danh sách hoạt động gần đây. */
    @FXML private VBox  activityList;

    /** Nhãn hiển thị khi danh sách hoạt động trống. */
    @FXML private Label lblEmptyActivity;

    /** Hình tròn avatar của người dùng. */
    @FXML private Circle avatarCircle;

    /** Card hiển thị thông tin tài chính. */
    @FXML private VBox   balanceCard;

    /** Nhãn tiêu đề thẻ tài chính. */
    @FXML private Label  lblFinanceLabel;

    /** Nhãn giá trị thẻ tài chính. */
    @FXML private Label  lblFinanceVal;

    /** Nhãn phụ thẻ tài chính. */
    @FXML private Label  lblFinanceSub;

    /** Nhãn hiển thị lỗi trên form chỉnh sửa hồ sơ. */
    @FXML private Label  lblProfileError;

    /** Trường chỉnh sửa họ tên. */
    @FXML private TextField txtEditFullName;

    /** Trường chỉnh sửa tên đăng nhập. */
    @FXML private TextField txtEditUsername;

    /** Trường chỉnh sửa email. */
    @FXML private TextField txtEditEmail;

    /** Trường hiển thị vai trò (chỉ đọc). */
    @FXML private TextField txtEditRole;

    /** Trường nhập mật khẩu cũ khi đổi mật khẩu. */
    @FXML private PasswordField txtOldPass;

    /** Trường nhập mật khẩu mới. */
    @FXML private PasswordField txtNewPass;

    /** Trường xác nhận mật khẩu mới. */
    @FXML private PasswordField txtConfirmPass;

    /** Nút điều hướng về trang chủ (mobile nav). */
    @FXML private VBox  navHome;

    /** Nút điều hướng đến danh sách đấu giá (mobile nav). */
    @FXML private VBox  navAuction;

    /** Nút điều hướng đến bid của tôi (mobile nav). */
    @FXML private VBox  navMine;

    /** Nút điều hướng đến hồ sơ (mobile nav). */
    @FXML private VBox  navProfile;

    /** Người dùng hiện đang đăng nhập. */
    private User currentUser;

    /** Tham chiếu đến shell chính để điều hướng. */
    private MainShellController shell;

    /** Bộ định dạng số tiền theo dạng #,###. */
    private static final DecimalFormat FMT = new DecimalFormat("#,###");

    /** Repository truy xuất dữ liệu phiên đấu giá. */
    private final AuctionRepository auctionRepo = new AuctionRepository();

    /** Repository truy xuất dữ liệu sản phẩm. */
    private final ItemRepository    itemRepo    = new ItemRepository();

    /** Repository truy xuất dữ liệu người dùng. */
    private final UserRepository    userRepo    = new UserRepository();

    /**
     * {@inheritDoc}
     * Lưu người dùng và tải dữ liệu hồ sơ.
     */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadProfile();
    }

    /** {@inheritDoc} */
    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    /**
     * Khởi tạo controller sau khi FXML được nạp và hiển thị giờ hiện tại.
     */
    @FXML
    public void initialize() {
        if (lblClock != null) lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /**
     * Xử lý sự kiện nhấn nút tải lại hồ sơ.
     */
    @FXML
    private void onReload() {
        loadProfile();
    }

    /**
     * Tải toàn bộ dữ liệu hồ sơ.
     * Điền thông tin cơ bản ngay lập tức, sau đó tải thống kê và lịch sử trên background thread.
     */
    private void loadProfile() {
        if (currentUser == null) return;

        fillBasicInfo();

        Task<ProfileData> task = new Task<>() {
            @Override
            protected ProfileData call() {
                return buildProfileData();
            }
        };

        task.setOnSucceeded(e -> {
            fillStats(task.getValue());
            fillActivity(task.getValue());
        });

        task.setOnFailed(e ->
                System.err.println("[Profile] loadProfile error: "
                        + task.getException().getMessage()));

        new Thread(task, "profile-load").start();
    }

    /**
     * Điền thông tin cơ bản của người dùng vào các widget UI.
     * Bao gồm tên, username, email, id, vai trò và màu sắc theo vai trò.
     */
    private void fillBasicInfo() {
        String name = currentUser.getFullName() != null
                && !currentUser.getFullName().isBlank()
                ? currentUser.getFullName()
                : currentUser.getUsername();

        // Tính chữ cái viết tắt từ ký tự đầu của họ và tên
        String[] parts = name.trim().split("\\s+");
        String initials = parts.length >= 2
                ? "" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)
                : name.substring(0, Math.min(2, name.length()));
        if (lblInitials != null) lblInitials.setText(initials.toUpperCase());
        if (lblFullName != null) lblFullName.setText(name);
        if (lblUsername != null) lblUsername.setText("@" + currentUser.getUsername());
        if (lblEmail    != null) lblEmail.setText(currentUser.getEmail() != null
                && !currentUser.getEmail().isBlank()
                ? currentUser.getEmail() : "—");
        if (lblId       != null) lblId.setText(currentUser.getId());

        UserRole role = currentUser.getRole();
        String roleStr = switch (role) {
            case BIDDER -> "Bidder";
            case SELLER -> "Seller";
            case ADMIN  -> "Admin";
        };
        if (lblRole    != null) lblRole.setText(roleStr);
        if (lblRolePill != null) lblRolePill.setText(roleStr);
        if (txtEditFullName != null) txtEditFullName.setText(name);
        if (txtEditUsername != null) txtEditUsername.setText(currentUser.getUsername());
        if (txtEditEmail != null) txtEditEmail.setText(currentUser.getEmail() != null ? currentUser.getEmail() : "");
        if (txtEditRole != null) txtEditRole.setText(roleStr);

        if (avatarCircle != null) avatarCircle.setStyle("-fx-fill: #2563eb;");
        if (lblRolePill != null) lblRolePill.setStyle("-fx-background-color: #dbeafe; -fx-background-radius: 999; -fx-text-fill: #1d4ed8; -fx-font-weight: bold; -fx-padding: 5 12;");
        switch (role) {
            case SELLER -> {
                if (avatarCircle != null) avatarCircle.setStyle("-fx-fill: #E65100;");
                if (lblRolePill  != null) lblRolePill.setStyle("-fx-background-color: #ffedd5; -fx-background-radius: 999; -fx-text-fill: #c2410c; -fx-font-weight: bold; -fx-padding: 5 12;");
            }
            case ADMIN -> {
                if (avatarCircle != null) avatarCircle.setStyle("-fx-fill: #C62828;");
                if (lblRolePill != null) lblRolePill.setStyle("-fx-background-color: #fee2e2; -fx-background-radius: 999; -fx-text-fill: #b91c1c; -fx-font-weight: bold; -fx-padding: 5 12;");
            }
            default -> {}
        }

        if (currentUser.isBanned()) {
            if (lblStatus != null) { lblStatus.setText("Bị khóa"); lblStatus.setStyle("-fx-text-fill: #b91c1c; -fx-font-weight: bold;"); }
        } else {
            if (lblStatus != null) lblStatus.setText("Hoạt động");
        }
    }

    /**
     * Truy vấn dữ liệu thống kê và lịch sử hoạt động từ database theo vai trò người dùng.
     *
     * @return {@link ProfileData} chứa toàn bộ dữ liệu thống kê và danh sách hoạt động
     */
    private ProfileData buildProfileData() {
        ProfileData data = new ProfileData();
        String uid = currentUser.getId();
        UserRole role = currentUser.getRole();

        switch (role) {
            case BIDDER -> {
                List<AuctionRepository.BidRecord> bids = auctionRepo.findBidsByUser(uid);
                data.stat1 = bids.size();
                data.stat2 = (int) bids.stream()
                        .filter(b -> b.isLeading()
                                && ("FINISHED".equals(b.status) || "PAID".equals(b.status)))
                        .count();
                data.stat3 = (long) bids.stream()
                        .mapToDouble(b -> b.myBid).sum();
                data.stat4 = (int) bids.stream()
                        .filter(b -> "RUNNING".equals(b.status)).count();

                data.stat1Key = "Bid đã đặt";
                data.stat2Key = "Phiên thắng";
                data.stat3Key = "Tổng chi";
                data.stat4Key = "Đang live";

                for (AuctionRepository.BidRecord b : bids) {
                    String icon = switch (b.status) {
                        case "RUNNING"         -> "⏱";
                        case "FINISHED","PAID" -> b.isLeading() ? "✓" : "✕";
                        default                -> "○";
                    };
                    String statusText = switch (b.status) {
                        case "RUNNING"         -> b.isLeading() ? "Dẫn đầu" : "Bị vượt";
                        case "FINISHED","PAID" -> b.isLeading() ? "Đã thắng" : "Không thắng";
                        case "CANCELED"        -> "Đã hủy";
                        default                -> b.status;
                    };
                    String statusStyle = switch (b.status) {
                        case "RUNNING"         -> b.isLeading() ? "act-status-live" : "act-status-lose";
                        case "FINISHED","PAID" -> b.isLeading() ? "act-status-win"  : "act-status-lose";
                        default                -> "act-status-lose";
                    };
                    data.activities.add(new ActivityItem(
                            icon, b.itemName,
                            "Bid: " + FMT.format((long) b.myBid) + "đ",
                            FMT.format((long) b.currentPrice) + "đ",
                            statusText, statusStyle
                    ));
                }
            }

            case SELLER -> {
                List<com.bidvault.domain.item.Item> items = itemRepo.findBySeller(uid);
                data.stat1 = items.size();
                long liveCount = 0, soldCount = 0, revenue = 0;
                for (com.bidvault.domain.item.Item item : items) {
                    var auction = auctionRepo.findByItemId(item.getId());
                    if (auction != null) {
                        if (auction.getStatus() == AuctionStatus.RUNNING) liveCount++;
                        if (auction.getStatus() == AuctionStatus.FINISHED
                                || auction.getStatus() == AuctionStatus.PAID) {
                            soldCount++;
                            revenue += (long) auction.getCurrentPrice();
                        }
                    }
                }
                data.stat2 = (int) liveCount;
                data.stat3 = revenue;
                data.stat4 = (int) soldCount;
                data.stat1Key = "Tổng SP";
                data.stat2Key = "Đang live";
                data.stat3Key = "Doanh thu";
                data.stat4Key = "Đã bán";

                List<AuctionRepository.BidRecord> bids = auctionRepo.findBidsBySeller(uid);
                for (AuctionRepository.BidRecord b : bids) {
                    String icon = switch (b.status) {
                        case "RUNNING"         -> "⏱";
                        case "FINISHED","PAID" -> "✓";
                        case "CANCELED"        -> "✕";
                        default                -> "○";
                    };
                    String statusText = switch (b.status) {
                        case "RUNNING"         -> "Đang live";
                        case "FINISHED","PAID" -> "Đã bán";
                        case "CANCELED"        -> "Đã hủy";
                        default                -> b.status;
                    };
                    String statusStyle = switch (b.status) {
                        case "RUNNING"         -> "act-status-live";
                        case "FINISHED","PAID" -> "act-status-win";
                        default                -> "act-status-lose";
                    };
                    data.activities.add(new ActivityItem(
                            icon, b.itemName,
                            "Giá đặt: " + FMT.format((long) b.myBid) + "đ",
                            FMT.format((long) b.currentPrice) + "đ",
                            statusText, statusStyle
                    ));
                }
            }

            case ADMIN -> {
                long totalUsers    = userRepo.findAll().size();
                long totalAuctions = auctionRepo.findAll().size();
                long liveAuctions  = auctionRepo.findActive().size();
                long totalItems    = itemRepo.findAll().size();
                long platformRevenue = auctionRepo.findAll().stream()
                        .filter(a -> a.getStatus() == AuctionStatus.FINISHED || a.getStatus() == AuctionStatus.PAID)
                        .mapToLong(a -> (long) (a.getCurrentPrice() * 0.05))
                        .sum();

                data.stat1 = (int) totalUsers;
                data.stat2 = (int) liveAuctions;
                data.stat3 = platformRevenue;
                data.stat4 = (int) totalItems;
                data.stat1Key = "Người dùng";
                data.stat2Key = "Phiên live";
                data.stat3Key = "Doanh thu sàn";
                data.stat4Key = "Sản phẩm";

                var auctions = auctionRepo.findAll();
                int count = 0;
                for (var a : auctions) {
                    if (count++ >= 10) break;
                    var item = itemRepo.findById(a.getItemId());
                    String name = item != null ? item.getName() : a.getId();
                    String statusText = switch (a.getStatus()) {
                        case RUNNING  -> "Live";
                        case FINISHED,PAID -> "Kết thúc";
                        case CANCELED -> "Đã hủy";
                        default        -> "Mở";
                    };
                    data.activities.add(new ActivityItem(
                            "⚡", name,
                            a.getBidHistory().size() + " bids",
                            FMT.format((long) a.getCurrentPrice()) + "đ",
                            statusText,
                            a.getStatus() == AuctionStatus.RUNNING ? "act-status-live" : "act-status-win"
                    ));
                }
            }
        }

        return data;
    }

    /**
     * Điền dữ liệu thống kê vào 4 ô thống kê trên UI.
     *
     * @param data dữ liệu hồ sơ đã được tính toán
     */
    private void fillStats(ProfileData data) {
        if (lblStat1Val != null) lblStat1Val.setText(String.valueOf(data.stat1));
        if (lblStat2Val != null) lblStat2Val.setText(String.valueOf(data.stat2));
        if (lblStat3Val != null) lblStat3Val.setText(data.stat3 > 0 ? FMT.format(data.stat3) + "đ" : "0đ");
        if (lblStat4Val != null) lblStat4Val.setText(String.valueOf(data.stat4));
        if (lblStat1Key != null) lblStat1Key.setText(data.stat1Key);
        if (lblStat2Key != null) lblStat2Key.setText(data.stat2Key);
        if (lblStat3Key != null) lblStat3Key.setText(data.stat3Key);
        if (lblStat4Key != null) lblStat4Key.setText(data.stat4Key);
    }

    /**
     * Render danh sách hoạt động gần đây vào container {@link #activityList}.
     * Mỗi mục hoạt động được xây dựng thành một hàng HBox bao gồm icon, tiêu đề, phụ đề và badge trạng thái.
     *
     * @param data dữ liệu hồ sơ chứa danh sách hoạt động
     */
    private void fillActivity(ProfileData data) {
        activityList.getChildren().clear();

        if (data.activities.isEmpty()) {
            lblEmptyActivity.setVisible(true);
            lblEmptyActivity.setManaged(true);
            return;
        }

        for (int i = 0; i < data.activities.size(); i++) {
            ActivityItem act = data.activities.get(i);

            HBox row = new HBox(12);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setStyle("-fx-background-color: #f8fafc; -fx-background-radius: 8; -fx-padding: 10;");

            StackPane iconBox = new StackPane();
            iconBox.setMinSize(34, 34);
            iconBox.setStyle("-fx-background-color: #dbeafe; -fx-background-radius: 8;");
            Label icon = new Label(act.icon);
            icon.setStyle("-fx-font-weight: bold;");
            iconBox.getChildren().add(icon);

            VBox info = new VBox(2);
            HBox.setHgrow(info, Priority.ALWAYS);
            Label title = new Label(act.title);
            title.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: bold;");
            title.setMaxWidth(180);
            Label sub = new Label(act.subtitle);
            sub.setStyle("-fx-text-fill: #64748b;");
            info.getChildren().addAll(title, sub);

            VBox right = new VBox(2);
            right.setAlignment(Pos.TOP_RIGHT);
            Label amount = new Label(act.amount);
            amount.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: bold;");
            Label status = new Label(act.statusText);
            status.setStyle(activityStatusStyle(act.statusStyle));
            right.getChildren().addAll(amount, status);

            row.getChildren().addAll(iconBox, info, right);
            activityList.getChildren().add(row);
        }
    }

    /**
     * Tạo inline CSS style cho badge trạng thái hoạt động dựa trên CSS class name.
     *
     * @param statusStyle tên CSS class logic (act-status-live / act-status-win / mặc định)
     * @return chuỗi CSS style đầy đủ cho badge trạng thái
     */
    private String activityStatusStyle(String statusStyle) {
        String color = switch (statusStyle) {
            case "act-status-live" -> "#1d4ed8";
            case "act-status-win"  -> "#15803d";
            default                -> "#b91c1c";
        };
        String background = switch (statusStyle) {
            case "act-status-live" -> "#dbeafe";
            case "act-status-win"  -> "#dcfce7";
            default                -> "#fee2e2";
        };
        return "-fx-background-color: " + background + "; -fx-background-radius: 999; -fx-text-fill: "
                + color + "; -fx-font-size: 11; -fx-font-weight: bold; -fx-padding: 3 8;";
    }

    /**
     * Data object nội bộ chứa dữ liệu thống kê và danh sách hoạt động cho màn hình hồ sơ.
     */
    private static class ProfileData {

        /** Giá trị thống kê ô 1, 2, 4 (số nguyên). */
        int stat1, stat2, stat4;

        /** Giá trị thống kê ô 3 (số tiền dạng long). */
        long stat3;

        /** Tiêu đề các ô thống kê. */
        String stat1Key = "", stat2Key = "", stat3Key = "", stat4Key = "";

        /** Danh sách các mục hoạt động gần đây. */
        java.util.List<ActivityItem> activities = new java.util.ArrayList<>();
    }

    /**
     * Đại diện cho một mục trong danh sách hoạt động gần đây.
     */
    private static class ActivityItem {

        /** Icon biểu tượng hiển thị bên trái mục. */
        final String icon;

        /** Tiêu đề chính của mục hoạt động. */
        final String title;

        /** Phụ đề bổ sung thông tin chi tiết. */
        final String subtitle;

        /** Số tiền liên quan đến mục hoạt động. */
        final String amount;

        /** Văn bản hiển thị trên badge trạng thái. */
        final String statusText;

        /** Tên CSS class logic xác định màu badge trạng thái. */
        final String statusStyle;

        /**
         * Tạo một mục hoạt động với đầy đủ thông tin.
         *
         * @param icon        ký tự icon
         * @param title       tiêu đề
         * @param subtitle    phụ đề
         * @param amount      số tiền
         * @param statusText  văn bản trạng thái
         * @param statusStyle tên CSS class trạng thái
         */
        ActivityItem(String icon, String title, String subtitle,
                     String amount, String statusText, String statusStyle) {
            this.icon = icon; this.title = title; this.subtitle = subtitle;
            this.amount = amount; this.statusText = statusText;
            this.statusStyle = statusStyle;
        }
    }

    /**
     * Xử lý sự kiện nhấn nút quay lại, điều hướng đến màn hình phù hợp theo vai trò.
     */
    @FXML private void onBack() {
        String fxml = switch (currentUser.getRole()) {
            case BIDDER -> "/fxml/Dashboard.fxml";
            case SELLER -> "/fxml/ManageItems.fxml";
            case ADMIN  -> "/fxml/UserManagement.fxml";
        };
        navigateTo(fxml);
    }

    /**
     * Cập nhật trạng thái active cho nav button được chọn trong mobile nav.
     *
     * @param active nút nav cần đánh dấu active
     */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            if (n != null) n.getStyleClass().remove("nav-active");
        }
        if (active != null) active.getStyleClass().add("nav-active");
    }

    /** Xử lý điều hướng về trang chủ (mobile nav). */
    @FXML private void onNavHome()    { setActiveNav(navHome);    navigateTo(dashboardFxml()); }

    /** Xử lý điều hướng đến danh sách đấu giá (mobile nav). */
    @FXML private void onNavAuction() { setActiveNav(navAuction); navigateTo("/fxml/AuctionList.fxml"); }

    /** Xử lý điều hướng đến bid của tôi (mobile nav). */
    @FXML private void onNavMine()    { setActiveNav(navMine);    navigateTo(mineFxml()); }

    /** Xử lý điều hướng đến hồ sơ (mobile nav - đang ở màn hình này). */
    @FXML private void onNavProfile() { setActiveNav(navProfile); }

    /**
     * Trả về đường dẫn FXML trang chủ phù hợp với vai trò hiện tại.
     *
     * @return đường dẫn FXML trang chủ
     */
    private String dashboardFxml() {
        return switch (currentUser.getRole()) {
            case SELLER -> "/fxml/ManageItems.fxml";
            case ADMIN  -> "/fxml/UserManagement.fxml";
            default     -> "/fxml/Dashboard.fxml";
        };
    }

    /**
     * Trả về đường dẫn FXML màn hình "của tôi" phù hợp với vai trò hiện tại.
     *
     * @return đường dẫn FXML màn hình quản lý riêng của người dùng
     */
    private String mineFxml() {
        return switch (currentUser.getRole()) {
            case SELLER -> "/fxml/ManageItems.fxml";
            case ADMIN  -> "/fxml/AdminAuctions.fxml";
            default     -> "/fxml/MyBids.fxml";
        };
    }

    /**
     * Xử lý sự kiện xóa toàn bộ lịch sử hoạt động sau khi xác nhận từ người dùng.
     * Bidder xóa lịch sử bid của mình; Seller xóa lịch sử bid trong các phiên của mình.
     */
    @FXML
    private void onClearHistory() {
        if (currentUser == null) return;

        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION);
        alert.setTitle("Xóa lịch sử");
        alert.setHeaderText("Xóa toàn bộ lịch sử?");
        alert.setContentText("Hành động này không thể hoàn tác.");
        alert.showAndWait().ifPresent(btn -> {
            if (btn == javafx.scene.control.ButtonType.OK) {
                new Thread(() -> {
                    boolean ok;
                    if (currentUser.getRole() == com.bidvault.domain.user.UserRole.SELLER) {
                        ok = auctionRepo.clearBidHistoryForSeller(currentUser.getId());
                    } else {
                        ok = auctionRepo.clearBidHistory(currentUser.getId());
                    }
                    final boolean result = ok;
                    javafx.application.Platform.runLater(() -> {
                        if (result) {
                            loadProfile();
                        } else {
                            new javafx.scene.control.Alert(
                                    javafx.scene.control.Alert.AlertType.ERROR,
                                    "Xóa thất bại. Vui lòng thử lại.")
                                    .showAndWait();
                        }
                    });
                }, "clear-history").start();
            }
        });
    }

    /**
     * Xử lý sự kiện đăng xuất: gọi logout, ngắt kết nối server và quay về màn hình đăng nhập.
     */
    @FXML
    private void onLogout() {
        try {
            if (currentUser != null) currentUser.logout();
            ServerClient.getInstance().disconnect();
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Login.fxml"));
            Parent root = loader.load();
            Stage stage = getStage();
            if (stage != null) { stage.setScene(new Scene(root, 900, 620)); stage.setMinWidth(900); stage.setMinHeight(620); }
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /**
     * Điều hướng đến màn hình khác theo đường dẫn FXML.
     * Ưu tiên sử dụng shell nếu có; ngược lại tạo Scene mới.
     *
     * @param path đường dẫn tài nguyên FXML
     */
    private void navigateTo(String path) {
        try {
            if (shell != null) {
                shell.loadScreen(path);
                return;
            }
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null)
                dc.setCurrentUser(currentUser);
            Stage stage = getStage();
            if (stage != null) stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight()));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /**
     * Lấy tham chiếu đến cửa sổ hiện tại thông qua bất kỳ node FXML nào có sẵn.
     *
     * @return đối tượng {@link Stage} hiện tại, hoặc {@code null} nếu không tìm thấy
     */
    private Stage getStage() {
        try {
            if (lblClock    != null && lblClock.getScene()    != null) return (Stage) lblClock.getScene().getWindow();
            if (lblFullName != null && lblFullName.getScene() != null) return (Stage) lblFullName.getScene().getWindow();
        } catch (Exception ignored) {}
        return null;
    }

    /**
     * Xử lý sự kiện chuyển tab trên màn hình hồ sơ desktop.
     * Placeholder để mở rộng show/hide các section theo tab được chọn.
     *
     * @param e sự kiện action từ nút tab
     */
    @FXML
    private void onTabSwitch(javafx.event.ActionEvent e) {
    }

    /**
     * Xử lý sự kiện lưu thông tin hồ sơ đã chỉnh sửa.
     * Xác thực dữ liệu đầu vào, gửi request cập nhật lên server trên background thread,
     * sau đó cập nhật object trong bộ nhớ và refresh UI.
     */
    @FXML private void onSave() {
        if (currentUser == null) return;
        showError(null);

        String fullName    = txtEditFullName  != null ? txtEditFullName.getText().trim()  : "";
        String email       = txtEditEmail     != null ? txtEditEmail.getText().trim()      : "";
        String oldPassword = txtOldPass       != null ? txtOldPass.getText()               : "";
        String newPassword = txtNewPass       != null ? txtNewPass.getText()               : "";
        String confirmPass = txtConfirmPass   != null ? txtConfirmPass.getText()           : "";

        if (fullName.isBlank()) { showError("Họ tên không được để trống"); return; }
        if (email.isBlank())    { showError("Email không được để trống"); return; }
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) { showError("Email không hợp lệ"); return; }
        if (!newPassword.isBlank() && oldPassword.isBlank()) { showError("Vui lòng nhập mật khẩu cũ khi đổi mật khẩu"); return; }
        if (newPassword.isBlank() && !confirmPass.isBlank()) { showError("Vui lòng nhập mật khẩu mới"); return; }

        // Kiểm tra mật khẩu xác nhận có khớp với mật khẩu mới không
        if (!newPassword.isBlank() && !newPassword.equals(confirmPass)) {
            showError("Mật khẩu xác nhận không khớp");
            return;
        }

        final String fFullName    = fullName;
        final String fEmail       = email;
        final String fOldPassword = newPassword.isBlank() ? null : oldPassword;
        final String fNewPassword = newPassword.isBlank() ? null : newPassword;

        javafx.concurrent.Task<Response> task = new javafx.concurrent.Task<>() {
            @Override protected Response call() {
                return ServerClient.getInstance().updateProfile(
                        currentUser.getId(), fFullName, fEmail, fOldPassword, fNewPassword);
            }
        };

        task.setOnSucceeded(e -> {
            Response res = task.getValue();
            if (res != null && res.isSuccess()) {
                currentUser.setFullName(fFullName);
                currentUser.setEmail(fEmail);
                if (lblFullName  != null) lblFullName.setText(fFullName);
                if (lblEmail     != null) lblEmail.setText(fEmail);
                if (lblInitials  != null && !fFullName.isBlank())
                    lblInitials.setText(String.valueOf(fFullName.charAt(0)).toUpperCase());
                if (txtOldPass     != null) txtOldPass.clear();
                if (txtNewPass     != null) txtNewPass.clear();
                if (txtConfirmPass != null) txtConfirmPass.clear();

                javafx.scene.control.Alert alertOk = new javafx.scene.control.Alert(
                        javafx.scene.control.Alert.AlertType.INFORMATION,
                        "Đã lưu thông tin thành công", javafx.scene.control.ButtonType.OK);
                alertOk.setHeaderText(null);
                alertOk.showAndWait();
                MainShellController.pushNotification(
                        "✅ Thông tin cá nhân đã được cập nhật thành công");
            } else {
                showError(res != null ? res.getMessage() : "Lưu thất bại, thử lại");
            }
        });

        task.setOnFailed(e ->
                showError("Lỗi kết nối: " + task.getException().getMessage()));

        new Thread(task, "profile-save").start();
    }

    /**
     * Hiển thị hoặc ẩn thông báo lỗi trên form chỉnh sửa hồ sơ.
     *
     * @param msg nội dung lỗi; nếu {@code null} hoặc blank thì ẩn nhãn
     */
    private void showError(String msg) {
        if (lblProfileError == null) return;
        if (msg == null || msg.isBlank()) {
            lblProfileError.setVisible(false);
            lblProfileError.setManaged(false);
        } else {
            lblProfileError.setText(msg);
            lblProfileError.setVisible(true);
            lblProfileError.setManaged(true);
        }
    }
}
