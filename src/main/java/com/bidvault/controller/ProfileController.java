package com.bidvault.controller;

import com.bidvault.AUCTION_CORE.AuctionStatus;
import com.bidvault.DATA.AuctionRepository;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.DATA.UserRepository;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;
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
import com.bidvault.NETWORKING.ServerClient;
import com.bidvault.NETWORKING.Response;

public class ProfileController implements DashboardController, ShellAware {

    /* ── FXML ── */
    @FXML private Label lblClock;
    @FXML private Label lblInitials, lblFullName, lblUsername, lblRolePill;
    @FXML private Label lblEmail, lblRole, lblStatus, lblId;
    @FXML private Label lblStat1Val, lblStat1Key;
    @FXML private Label lblStat2Val, lblStat2Key;
    @FXML private Label lblStat3Val, lblStat3Key;
    @FXML private Label lblStat4Val, lblStat4Key;
    @FXML private VBox  activityList;
    @FXML private Label lblEmptyActivity;
    @FXML private Circle avatarCircle;

    // New desktop Profile.fxml fields
    @FXML private VBox   balanceCard;
    @FXML private Label  lblFinanceLabel, lblFinanceVal, lblFinanceSub;
    @FXML private Label  lblProfileError;
    @FXML private TextField txtEditFullName, txtEditUsername, txtEditEmail, txtEditRole;
    @FXML private PasswordField txtOldPass, txtNewPass, txtConfirmPass;
    @FXML private VBox  navHome, navAuction, navMine, navProfile;

    /* ── State ── */
    private User currentUser;
    private MainShellController shell;
    private static final DecimalFormat FMT = new DecimalFormat("#,###");

    private final AuctionRepository auctionRepo = new AuctionRepository();
    private final ItemRepository    itemRepo    = new ItemRepository();
    private final UserRepository    userRepo    = new UserRepository();

    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadProfile();
    }

    @Override
    public void setShell(MainShellController shell) {
        this.shell = shell;
    }

    @FXML
    public void initialize() {
        if (lblClock != null) if (lblClock != null) lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    @FXML
    private void onReload() {
        loadProfile();
    }


    /* ══════════════════════════════════════════════
       Load toàn bộ data profile từ DB
    ══════════════════════════════════════════════ */
    private void loadProfile() {
        if (currentUser == null) return;

        // Điền thông tin cơ bản ngay (không cần đợi DB)
        fillBasicInfo();

        // Load thống kê + lịch sử trên background thread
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

    /* ── Điền thông tin cơ bản ── */
    private void fillBasicInfo() {
        String name = currentUser.getFullName() != null
                && !currentUser.getFullName().isBlank()
                ? currentUser.getFullName()
                : currentUser.getUsername();

        // Initials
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

        // Màu avatar + role pill theo role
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
            default -> {}  // BIDDER: default purple
        }

        if (currentUser.isBanned()) {
            if (lblStatus != null) { lblStatus.setText("Bị khóa"); lblStatus.setStyle("-fx-text-fill: #b91c1c; -fx-font-weight: bold;"); }
        } else {
            if (lblStatus != null) lblStatus.setText("Hoạt động");
        }
    }

    /* ── Xây dựng data thống kê + lịch sử ── */
    private ProfileData buildProfileData() {
        ProfileData data = new ProfileData();
        String uid = currentUser.getId();
        UserRole role = currentUser.getRole();

        switch (role) {
            case BIDDER -> {
                // Lấy lịch sử bid
                List<AuctionRepository.BidRecord> bids = auctionRepo.findBidsByUser(uid);
                data.stat1 = bids.size();           // Tổng bid
                data.stat2 = (int) bids.stream()
                        .filter(b -> b.isLeading()
                                && ("FINISHED".equals(b.status) || "PAID".equals(b.status)))
                        .count();                   // Thắng
                data.stat3 = (long) bids.stream()
                        .mapToDouble(b -> b.myBid).sum(); // Tổng chi
                data.stat4 = (int) bids.stream()
                        .filter(b -> "RUNNING".equals(b.status)).count(); // Đang live

                data.stat1Key = "Bid đã đặt";
                data.stat2Key = "Phiên thắng";
                data.stat3Key = "Tổng chi";
                data.stat4Key = "Đang live";

                // Activity: mỗi bid là 1 dòng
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
                // Thống kê từ items và auctions
                List<com.bidvault.ITEM_HIERACHY.Item> items = itemRepo.findBySeller(uid);
                data.stat1 = items.size();
                long liveCount = 0, soldCount = 0, revenue = 0;
                for (com.bidvault.ITEM_HIERACHY.Item item : items) {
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

                // Lịch sử: các bid của bidders trong phiên của seller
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
                // Tổng quan hệ thống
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

                // Activity: 5 phiên gần nhất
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

    /* ── Điền stats vào UI ── */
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

    /* ── Render activity list ── */
    private void fillActivity(ProfileData data) {
        activityList.getChildren().clear();

        if (data.activities.isEmpty()) {
            lblEmptyActivity.setVisible(true);
            lblEmptyActivity.setManaged(true);
            return;
        }

        for (int i = 0; i < data.activities.size(); i++) {
            ActivityItem act = data.activities.get(i);
            boolean isLast = (i == data.activities.size() - 1);

            HBox row = new HBox(12);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setStyle("-fx-background-color: #f8fafc; -fx-background-radius: 8; -fx-padding: 10;");

            // Icon box
            StackPane iconBox = new StackPane();
            iconBox.setMinSize(34, 34);
            iconBox.setStyle("-fx-background-color: #dbeafe; -fx-background-radius: 8;");
            Label icon = new Label(act.icon);
            icon.setStyle("-fx-font-weight: bold;");
            iconBox.getChildren().add(icon);

            // Info
            VBox info = new VBox(2);
            HBox.setHgrow(info, Priority.ALWAYS);
            Label title = new Label(act.title);
            title.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: bold;");
            title.setMaxWidth(180);
            Label sub = new Label(act.subtitle);
            sub.setStyle("-fx-text-fill: #64748b;");
            info.getChildren().addAll(title, sub);

            // Right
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

    /* ══════════════════════════════════════════════
       Inner data classes
    ══════════════════════════════════════════════ */
    private static class ProfileData {
        int stat1, stat2, stat4;
        long stat3;
        String stat1Key = "", stat2Key = "", stat3Key = "", stat4Key = "";
        java.util.List<ActivityItem> activities = new java.util.ArrayList<>();
    }

    private static class ActivityItem {
        final String icon, title, subtitle, amount, statusText, statusStyle;
        ActivityItem(String icon, String title, String subtitle,
                     String amount, String statusText, String statusStyle) {
            this.icon = icon; this.title = title; this.subtitle = subtitle;
            this.amount = amount; this.statusText = statusText;
            this.statusStyle = statusStyle;
        }
    }

    /* ══════════════════════════════════════════════
       Navigation
    ══════════════════════════════════════════════ */
    @FXML private void onBack() {
        // Quay lại màn hình phù hợp với role
        String fxml = switch (currentUser.getRole()) {
            case BIDDER -> "/fxml/Dashboard.fxml";
            case SELLER -> "/fxml/ManageItems.fxml";
            case ADMIN  -> "/fxml/UserManagement.fxml";
        };
        navigateTo(fxml);
    }

    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            if (n != null) n.getStyleClass().remove("nav-active");
        }
        if (active != null) active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavHome()    { setActiveNav(navHome);    navigateTo(dashboardFxml()); }
    @FXML private void onNavAuction() { setActiveNav(navAuction); navigateTo("/fxml/AuctionList.fxml"); }
    @FXML private void onNavMine()    { setActiveNav(navMine);    navigateTo(mineFxml()); }
    @FXML private void onNavProfile() { setActiveNav(navProfile); /* already here */ }

    private String dashboardFxml() {
        return switch (currentUser.getRole()) {
            case SELLER -> "/fxml/ManageItems.fxml";
            case ADMIN  -> "/fxml/UserManagement.fxml";
            default     -> "/fxml/Dashboard.fxml";
        };
    }

    private String mineFxml() {
        return switch (currentUser.getRole()) {
            case SELLER -> "/fxml/ManageItems.fxml";
            case ADMIN  -> "/fxml/AdminAuctions.fxml";
            default     -> "/fxml/MyBids.fxml";
        };
    }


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
                    // Bidder: xóa bid của mình. Seller: xóa bid trong phiên của mình
                    if (currentUser.getRole() == com.bidvault.USER_HIERACHY.UserRole.SELLER) {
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

    private Stage getStage() {
        try {
            if (lblClock    != null && lblClock.getScene()    != null) return (Stage) lblClock.getScene().getWindow();
            if (lblFullName != null && lblFullName.getScene() != null) return (Stage) lblFullName.getScene().getWindow();
        } catch (Exception ignored) {}
        return null;
    }

    // ── Methods for new desktop Profile.fxml ──

    @FXML
    private void onTabSwitch(javafx.event.ActionEvent e) {
        // Khi người dùng bấm tab (Thông tin / Bảo mật / Hoạt động...)
        // Placeholder: có thể mở rộng để show/hide từng section
    }

    @FXML private void onSave() {
        if (currentUser == null) return;
        showError(null); // ẩn lỗi cũ

        // Lấy giá trị từ form
        String fullName    = txtEditFullName  != null ? txtEditFullName.getText().trim()  : "";
        String email       = txtEditEmail     != null ? txtEditEmail.getText().trim()      : "";
        String oldPassword = txtOldPass       != null ? txtOldPass.getText()               : "";
        String newPassword = txtNewPass       != null ? txtNewPass.getText()               : "";
        String confirmPass = txtConfirmPass   != null ? txtConfirmPass.getText()           : "";

        if (fullName.isBlank()) {
            showError("Họ tên không được để trống");
            return;
        }
        if (email.isBlank()) {
            showError("Email không được để trống");
            return;
        }
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            showError("Email không hợp lệ");
            return;
        }
        if (!newPassword.isBlank() && oldPassword.isBlank()) {
            showError("Vui lòng nhập mật khẩu cũ khi đổi mật khẩu");
            return;
        }
        if (newPassword.isBlank() && !confirmPass.isBlank()) {
            showError("Vui lòng nhập mật khẩu mới");
            return;
        }

        // Validate mật khẩu xác nhận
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
                // Cập nhật object trong memory
                currentUser.setFullName(fFullName);
                currentUser.setEmail(fEmail);
                // Refresh UI
                if (lblFullName  != null) lblFullName.setText(fFullName);
                if (lblEmail     != null) lblEmail.setText(fEmail);
                if (lblInitials  != null && !fFullName.isBlank())
                    lblInitials.setText(String.valueOf(fFullName.charAt(0)).toUpperCase());
                // Xoá field mật khẩu
                if (txtOldPass     != null) txtOldPass.clear();
                if (txtNewPass     != null) txtNewPass.clear();
                if (txtConfirmPass != null) txtConfirmPass.clear();

                javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                        javafx.scene.control.Alert.AlertType.INFORMATION,
                        "Đã lưu thông tin thành công", javafx.scene.control.ButtonType.OK);
                alert.setHeaderText(null);
                alert.showAndWait();
            } else {
                showError(res != null ? res.getMessage() : "Lưu thất bại, thử lại");
            }
        });

        task.setOnFailed(e ->
                showError("Lỗi kết nối: " + task.getException().getMessage()));

        new Thread(task, "profile-save").start();
    }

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
