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
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

import java.text.DecimalFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class ProfileController implements DashboardController {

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
    @FXML private VBox  navHome, navAuction, navMine, navProfile;

    /* ── State ── */
    private User currentUser;
    private static final DecimalFormat FMT = new DecimalFormat("#,###");

    private final AuctionRepository auctionRepo = new AuctionRepository();
    private final ItemRepository    itemRepo    = new ItemRepository();
    private final UserRepository    userRepo    = new UserRepository();

    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadProfile();
    }

    @FXML
    public void initialize() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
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
        lblInitials.setText(initials.toUpperCase());

        lblFullName.setText(name);
        lblUsername.setText("@" + currentUser.getUsername());
        lblEmail.setText(currentUser.getEmail() != null
                && !currentUser.getEmail().isBlank()
                ? currentUser.getEmail() : "—");
        lblId.setText(currentUser.getId());

        UserRole role = currentUser.getRole();
        String roleStr = switch (role) {
            case BIDDER -> "Bidder";
            case SELLER -> "Seller";
            case ADMIN  -> "Admin";
        };
        lblRole.setText(roleStr);
        lblRolePill.setText(roleStr);

        // Màu avatar + role pill theo role
        switch (role) {
            case SELLER -> {
                avatarCircle.setStyle("-fx-fill: #E65100;");
                lblRolePill.getStyleClass().add("role-pill-seller");
            }
            case ADMIN -> {
                avatarCircle.setStyle("-fx-fill: #C62828;");
                lblRolePill.getStyleClass().add("role-pill-admin");
            }
            default -> {}  // BIDDER: default purple
        }

        if (currentUser.isBanned()) {
            lblStatus.setText("Bị khóa");
            lblStatus.getStyleClass().remove("info-val-ok");
            lblStatus.getStyleClass().add("info-val-warn");
        } else {
            lblStatus.setText("Hoạt động");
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

                data.stat1 = (int) totalUsers;
                data.stat2 = (int) liveAuctions;
                data.stat3 = 0;
                data.stat4 = (int) totalItems;
                data.stat1Key = "Người dùng";
                data.stat2Key = "Phiên live";
                data.stat3Key = "Doanh thu";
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
        lblStat1Val.setText(String.valueOf(data.stat1));
        lblStat2Val.setText(String.valueOf(data.stat2));
        lblStat3Val.setText(data.stat3 > 0 ? FMT.format(data.stat3) + "đ" : "0đ");
        lblStat4Val.setText(String.valueOf(data.stat4));
        lblStat1Key.setText(data.stat1Key);
        lblStat2Key.setText(data.stat2Key);
        lblStat3Key.setText(data.stat3Key);
        lblStat4Key.setText(data.stat4Key);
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
            row.getStyleClass().add(isLast ? "activity-row-last" : "activity-row");

            // Icon box
            StackPane iconBox = new StackPane();
            iconBox.getStyleClass().add("act-icon-box");
            Label icon = new Label(act.icon);
            icon.getStyleClass().add("act-icon");
            iconBox.getChildren().add(icon);

            // Info
            VBox info = new VBox(2);
            HBox.setHgrow(info, Priority.ALWAYS);
            Label title = new Label(act.title);
            title.getStyleClass().add("act-title");
            title.setMaxWidth(180);
            Label sub = new Label(act.subtitle);
            sub.getStyleClass().add("act-sub");
            info.getChildren().addAll(title, sub);

            // Right
            VBox right = new VBox(2);
            right.setAlignment(Pos.TOP_RIGHT);
            Label amount = new Label(act.amount);
            amount.getStyleClass().add("act-amount");
            Label status = new Label(act.statusText);
            status.getStyleClass().add(act.statusStyle);
            right.getChildren().addAll(amount, status);

            row.getChildren().addAll(iconBox, info, right);
            activityList.getChildren().add(row);
        }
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
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/LoginMobile.fxml"));
            Parent root = loader.load();
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    private void navigateTo(String path) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null)
                dc.setCurrentUser(currentUser);
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }
}