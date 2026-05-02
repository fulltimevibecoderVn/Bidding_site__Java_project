package com.bidvault.controller;

import com.bidvault.model.Role;
import com.bidvault.model.User;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;
import java.util.stream.Collectors;

/**
 * Controller — Admin quản lý người dùng.
 *
 * Tính năng:
 *  - Thống kê (Tổng / Bidder / Seller / Bị khóa)
 *  - Filter: ALL | BIDDER | SELLER | BANNED | NEW
 *  - Mỗi card bấm mở/đóng panel chi tiết + nút hành động
 *  - Confirm modal (bottom sheet) trước khi Khóa / Mở khóa / Xóa
 *  - Đổi vai trò (Bidder ↔ Seller)
 */
public class UserManagementController implements DashboardController {

    /* ══ FXML ══════════════════════════════════ */
    @FXML private Label  lblClock;
    @FXML private Label  lblTotal, lblBidders, lblSellers, lblBanned;
    @FXML private Button tabAll, tabBidder, tabSeller, tabBanned, tabNew;
    @FXML private VBox   userContainer, emptyState;
    @FXML private VBox   navDash, navUsers, navAuctions, navReports;

    /* modal */
    @FXML private StackPane modalOverlay;
    @FXML private Label     lblModalTitle, lblModalSub;
    @FXML private Button    btnModalConfirm;

    /* ══ State ══════════════════════════════════ */
    private User    currentUser;
    private String  activeFilter = "ALL";
    private Runnable pendingAction;
    private Timer   clockTimer;

    /* ══ AdminUserRecord — nội bộ ══════════════ */
    public enum UserStatus { ACTIVE, BANNED, NEW }

    public static class AdminUserRecord {
        public String id, fullName, email, username;
        public Role       role;
        public UserStatus status;
        public String joinDate, lastLogin;
        public int    bidCount, winCount, itemCount;
        public String revenue, spending;
        public String banReason;
        public int    violations;
        public boolean emailVerified;

        public AdminUserRecord(String id, String fullName, String email, String username,
                               Role role, UserStatus status,
                               String joinDate, String lastLogin,
                               int bidCount, int winCount, int itemCount,
                               String revenue, String spending,
                               String banReason, int violations, boolean emailVerified) {
            this.id = id; this.fullName = fullName; this.email = email;
            this.username = username; this.role = role; this.status = status;
            this.joinDate = joinDate; this.lastLogin = lastLogin;
            this.bidCount = bidCount; this.winCount = winCount;
            this.itemCount = itemCount; this.revenue = revenue;
            this.spending = spending; this.banReason = banReason;
            this.violations = violations; this.emailVerified = emailVerified;
        }

        public String getInitials() {
            if (fullName == null || fullName.isBlank()) return "?";
            String[] p = fullName.trim().split("\\s+");
            if (p.length == 1) return p[0].substring(0, Math.min(2, p[0].length())).toUpperCase();
            return ("" + p[0].charAt(0) + p[p.length - 1].charAt(0)).toUpperCase();
        }
    }

    /* ══ Stub data ══════════════════════════════ */
    private final List<AdminUserRecord> allUsers = new ArrayList<>(List.of(
        new AdminUserRecord("USR-00142","Nguyễn Văn A","nguyenvana@email.com","nguyenvana",
            Role.BIDDER, UserStatus.ACTIVE,
            "12/03/2024","2 giờ trước",
            24,3,0,"","64.500.000đ",null,0,true),

        new AdminUserRecord("USR-00098","Trần Thị Minh","minhtt@gallery.vn","minhtt_seller",
            Role.SELLER, UserStatus.ACTIVE,
            "05/01/2024","Hôm nay 8:22",
            0,0,18,"480.000.000đ","",null,0,true),

        new AdminUserRecord("USR-00231","Lê Văn Hùng","levanhhung@mail.com","lehung231",
            Role.BIDDER, UserStatus.BANNED,
            "03/09/2023","20/11/2024",
            12,0,0,"","15.000.000đ",
            "Không thanh toán 3 lần",3,true),

        new AdminUserRecord("USR-01284","Phạm Thị Lan","phamlan99@gmail.com","phamlan99",
            Role.BIDDER, UserStatus.NEW,
            "Hôm nay 07:14","1 lần",
            0,0,0,"","",null,0,false),

        new AdminUserRecord("USR-00315","Hoàng Minh Đức","hoangminhduc@corp.vn","hmduc_seller",
            Role.SELLER, UserStatus.ACTIVE,
            "20/06/2024","Hôm qua",
            0,0,9,"120.000.000đ","",null,0,true)
    ));

    /* ══ DashboardController ════════════════════ */
    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    /* ══ initialize() ═══════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        startClock();
        refreshStats();
        renderList();
    }

    /* ── Clock ──────────────────────────────── */
    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }
    private void startClock() {
        clockTimer = new Timer(true);
        clockTimer.scheduleAtFixedRate(new TimerTask() {
            @Override public void run() { Platform.runLater(() -> updateClock()); }
        }, 60_000, 60_000);
    }

    /* ── Stats ──────────────────────────────── */
    private void refreshStats() {
        long total   = allUsers.size();
        long bidders = allUsers.stream().filter(u -> u.role == Role.BIDDER).count();
        long sellers = allUsers.stream().filter(u -> u.role == Role.SELLER).count();
        long banned  = allUsers.stream().filter(u -> u.status == UserStatus.BANNED).count();
        lblTotal.setText(String.valueOf(total));
        lblBidders.setText(String.valueOf(bidders));
        lblSellers.setText(String.valueOf(sellers));
        lblBanned.setText(String.valueOf(banned));
    }

    /* ══ Filter ══════════════════════════════════ */
    @FXML
    private void onFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{tabAll, tabBidder, tabSeller, tabBanned, tabNew}) {
            b.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabBidder) activeFilter = "BIDDER";
        else if (clicked == tabSeller) activeFilter = "SELLER";
        else if (clicked == tabBanned) activeFilter = "BANNED";
        else if (clicked == tabNew)    activeFilter = "NEW";
        else                           activeFilter = "ALL";

        renderList();
    }

    /* ══ Render list ═════════════════════════════ */
    private void renderList() {
        List<AdminUserRecord> filtered = allUsers.stream()
            .filter(u -> switch (activeFilter) {
                case "BIDDER" -> u.role == Role.BIDDER && u.status != UserStatus.BANNED;
                case "SELLER" -> u.role == Role.SELLER;
                case "BANNED" -> u.status == UserStatus.BANNED;
                case "NEW"    -> u.status == UserStatus.NEW;
                default       -> true;
            })
            .collect(Collectors.toList());

        userContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);

        for (AdminUserRecord u : filtered) {
            userContainer.getChildren().add(buildUserCard(u));
        }
    }

    /* ══ Build one user card ══════════════════════ */
    private VBox buildUserCard(AdminUserRecord rec) {
        VBox card = new VBox(0);
        card.getStyleClass().add("user-card");
        if (rec.status == UserStatus.BANNED) card.getStyleClass().add("user-card-banned");

        /* ── Top row: avatar | info | status + chevron ── */
        HBox topRow = new HBox(9);
        topRow.setAlignment(Pos.CENTER_LEFT);

        // Avatar
        StackPane av = buildAvatar(rec);

        // Info column
        VBox info = new VBox(3);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMinWidth(0);

        Label nameLbl = new Label(rec.fullName);
        nameLbl.getStyleClass().add(
            rec.status == UserStatus.BANNED ? "user-name-banned" : "user-name");
        nameLbl.setMaxWidth(Double.MAX_VALUE);

        Label emailLbl = new Label(rec.email);
        emailLbl.getStyleClass().add(
            rec.status == UserStatus.BANNED ? "user-email-banned" : "user-email");
        emailLbl.setMaxWidth(Double.MAX_VALUE);

        HBox metaRow = new HBox(5);
        metaRow.setAlignment(Pos.CENTER_LEFT);
        Label rolePill = new Label(roleName(rec.role));
        rolePill.getStyleClass().addAll("role-pill", rolePillStyle(rec.role));
        metaRow.getChildren().add(rolePill);
        // mini chips
        if (rec.role == Role.BIDDER && rec.bidCount > 0) {
            Label c1 = chip(rec.bidCount + " bid");
            Label c2 = chip(rec.winCount + " thắng");
            metaRow.getChildren().addAll(c1, c2);
        } else if (rec.role == Role.SELLER && rec.itemCount > 0) {
            metaRow.getChildren().add(chip(rec.itemCount + " SP"));
            if (!rec.revenue.isBlank()) metaRow.getChildren().add(chip(rec.revenue));
        } else if (rec.status == UserStatus.BANNED) {
            metaRow.getChildren().add(chip("Vi phạm: " + rec.violations + " lần"));
        }

        info.getChildren().addAll(nameLbl, emailLbl, metaRow);

        // Right: status pill + chevron
        VBox rightCol = new VBox(5);
        rightCol.setAlignment(Pos.TOP_RIGHT);
        Label statusPill = new Label(statusText(rec.status));
        statusPill.getStyleClass().addAll("status-pill", statusPillStyle(rec.status));
        Label chevron = new Label("▾");
        chevron.getStyleClass().add("chevron");
        rightCol.getChildren().addAll(statusPill, chevron);

        topRow.getChildren().addAll(av, info, rightCol);

        /* ── Expanded detail + action panel ── */
        VBox detailSection = buildDetailSection(rec);
        detailSection.setVisible(false);
        detailSection.setManaged(false);

        // Toggle on card click
        card.setOnMouseClicked(e -> {
            boolean showing = detailSection.isVisible();
            detailSection.setVisible(!showing);
            detailSection.setManaged(!showing);
            chevron.setText(showing ? "▾" : "▴");
        });

        card.getChildren().addAll(topRow, detailSection);
        return card;
    }

    /* ── Avatar ─────────────────────────────── */
    private StackPane buildAvatar(AdminUserRecord rec) {
        StackPane av = new StackPane();
        av.getStyleClass().addAll("avatar-box",
            rec.status == UserStatus.BANNED ? "av-banned" : avatarBgStyle(rec.role));
        av.setAlignment(Pos.CENTER);

        Label lbl = new Label(rec.getInitials());
        lbl.getStyleClass().add(
            rec.status == UserStatus.BANNED ? "av-lbl-banned" : avatarLblStyle(rec.role));
        av.getChildren().add(lbl);
        return av;
    }

    /* ── Detail section ─────────────────────── */
    private VBox buildDetailSection(AdminUserRecord rec) {
        VBox section = new VBox(0);
        section.getStyleClass().add("detail-section");

        // Detail rows
        addDetailRow(section, "ID người dùng", "#" + rec.id, "detail-val", false);
        addDetailRow(section, "Ngày tham gia",  rec.joinDate, "detail-val", false);
        addDetailRow(section, "Lần đăng nhập",  rec.lastLogin, "detail-val", false);

        if (rec.status == UserStatus.BANNED) {
            addDetailRow(section, "Ngày khóa",    rec.lastLogin,  "detail-val-warn", false);
            addDetailRow(section, "Lý do khóa",   rec.banReason,  "detail-val-warn", false);
            addDetailRow(section, "Tổng vi phạm", rec.violations + " lần", "detail-val-warn", true);
        } else {
            if (!rec.spending.isBlank())
                addDetailRow(section, "Tổng chi tiêu", rec.spending, "detail-val-ok", false);
            if (!rec.revenue.isBlank())
                addDetailRow(section, "Doanh thu", rec.revenue, "detail-val-ok", false);
            if (rec.role == Role.SELLER && rec.itemCount > 0)
                addDetailRow(section, "SP đang live", "2 phiên", "detail-val-amb", false);
            String verifiedTxt = rec.emailVerified ? "Đã xác thực email" : "Chưa xác thực email";
            String verifiedStyle = rec.emailVerified ? "detail-val-ok" : "detail-val-warn";
            addDetailRow(section, "Xác thực", verifiedTxt, verifiedStyle, true);
        }

        // Action buttons
        HBox actionRow = buildActionRow(rec);
        section.getChildren().add(actionRow);

        return section;
    }

    private void addDetailRow(VBox parent, String key, String value,
                               String valueStyle, boolean isLast) {
        HBox row = new HBox();
        row.getStyleClass().add(isLast ? "detail-row-last" : "detail-row");
        row.setAlignment(Pos.CENTER_LEFT);

        Label k = new Label(key);
        k.getStyleClass().add("detail-key");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label v = new Label(value != null ? value : "-");
        v.getStyleClass().add(valueStyle);

        row.getChildren().addAll(k, sp, v);
        parent.getChildren().add(row);
    }

    /* ── Action row buttons ─────────────────── */
    private HBox buildActionRow(AdminUserRecord rec) {
        HBox row = new HBox(6);
        row.getStyleClass().add("action-row");

        Button btnView = actBtn("Xem hồ sơ", "ab-view");
        btnView.setOnAction(e -> {
            e.consume();
            // TODO: navigate to user profile detail screen
        });

        if (rec.status == UserStatus.BANNED) {
            Button btnUnban = actBtn("Mở khóa", "ab-unban");
            Button btnDel   = actBtn("Xóa", "ab-delete");
            HBox.setHgrow(btnView,  Priority.ALWAYS);
            HBox.setHgrow(btnUnban, Priority.ALWAYS);
            HBox.setHgrow(btnDel,   Priority.ALWAYS);
            btnUnban.setOnAction(e -> { e.consume(); showModal(
                "Mở khóa tài khoản?",
                rec.fullName + " sẽ có thể đăng nhập và tham gia đấu giá trở lại.",
                "warn", "Mở khóa",
                () -> doUnban(rec)); });
            btnDel.setOnAction(e -> { e.consume(); showModal(
                "Xóa tài khoản?",
                "Dữ liệu của " + rec.fullName + " sẽ bị xóa vĩnh viễn. Không thể hoàn tác.",
                "danger", "Xóa vĩnh viễn",
                () -> doDelete(rec)); });
            row.getChildren().addAll(btnView, btnUnban, btnDel);
        } else {
            Button btnRole = actBtn("Đổi vai trò", "ab-role");
            Button btnBan  = actBtn("Khóa", "ab-ban");
            HBox.setHgrow(btnView, Priority.ALWAYS);
            HBox.setHgrow(btnRole, Priority.ALWAYS);
            HBox.setHgrow(btnBan,  Priority.ALWAYS);
            btnRole.setOnAction(e -> { e.consume(); showModal(
                "Đổi vai trò?",
                "Chuyển " + rec.fullName + " sang "
                    + (rec.role == Role.BIDDER ? "Seller" : "Bidder") + "?",
                "warn", "Đổi vai trò",
                () -> doChangeRole(rec)); });
            btnBan.setOnAction(e -> { e.consume();
                String extra = (rec.role == Role.SELLER && rec.itemCount > 0)
                    ? " Seller này đang có " + rec.itemCount + " SP live. Khóa sẽ dừng tất cả phiên." : "";
                showModal(
                    "Khóa tài khoản?",
                    rec.fullName + " sẽ không thể đăng nhập cho đến khi được mở khóa." + extra,
                    "danger", "Khóa tài khoản",
                    () -> doBan(rec)); });
            row.getChildren().addAll(btnView, btnRole, btnBan);
        }
        return row;
    }

    private Button actBtn(String text, String styleClass) {
        Button btn = new Button(text);
        btn.getStyleClass().addAll("act-btn", styleClass);
        btn.setMaxWidth(Double.MAX_VALUE);
        return btn;
    }

    /* ══ Business actions ════════════════════════ */
    private void doBan(AdminUserRecord rec) {
        rec.status    = UserStatus.BANNED;
        rec.banReason = "Khóa bởi Admin";
        rec.violations++;
        refreshStats();
        renderList();
    }

    private void doUnban(AdminUserRecord rec) {
        rec.status = UserStatus.ACTIVE;
        refreshStats();
        renderList();
    }

    private void doDelete(AdminUserRecord rec) {
        allUsers.remove(rec);
        refreshStats();
        renderList();
    }

    private void doChangeRole(AdminUserRecord rec) {
        rec.role = (rec.role == Role.BIDDER) ? Role.SELLER : Role.BIDDER;
        refreshStats();
        renderList();
    }

    /* ══ Modal helpers ════════════════════════════ */
    private void showModal(String title, String sub,
                            String type, String btnText,
                            Runnable onConfirm) {
        lblModalTitle.setText(title);
        lblModalSub.setText(sub);
        pendingAction = onConfirm;

        // swap CSS class on confirm button
        btnModalConfirm.getStyleClass()
            .removeAll("modal-confirm-danger", "modal-confirm-warn");
        btnModalConfirm.getStyleClass().add(
            "danger".equals(type) ? "modal-confirm-danger" : "modal-confirm-warn");
        btnModalConfirm.setText(btnText);

        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
    }

    @FXML private void onModalConfirm() {
        hideModal();
        if (pendingAction != null) { pendingAction.run(); pendingAction = null; }
    }
    @FXML private void onModalCancel() { hideModal(); }
    @FXML private void onOverlayClick(MouseEvent e) {
        if (e.getTarget() == modalOverlay) hideModal();
    }
    private void hideModal() {
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
    }

    /* ══ Navigation ══════════════════════════════ */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navDash, navUsers, navAuctions, navReports}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavDash()     { setActiveNav(navDash);     navigateTo("/fxml/AdminDashboard.fxml"); }
    @FXML private void onNavUsers()    { setActiveNav(navUsers); }
    @FXML private void onNavAuctions() { setActiveNav(navAuctions); navigateTo("/fxml/AdminAuctions.fxml"); }
    @FXML private void onNavReports()  { setActiveNav(navReports);  navigateTo("/fxml/AdminReports.fxml"); }
    @FXML private void onSearch()      { /* TODO: search overlay */ }
    @FXML private void onToggleSort()  { /* TODO: sort sheet */ }

    private void navigateTo(String path) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null)
                dc.setCurrentUser(currentUser);
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /* ══ Label helpers ════════════════════════════ */
    private Label chip(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("stat-chip");
        return l;
    }
    private String roleName(Role r) {
        return switch (r) { case BIDDER -> "Bidder"; case SELLER -> "Seller"; default -> "Admin"; };
    }
    private String rolePillStyle(Role r) {
        return switch (r) { case BIDDER -> "rp-bidder"; case SELLER -> "rp-seller"; default -> "rp-admin"; };
    }
    private String avatarBgStyle(Role r) {
        return switch (r) { case BIDDER -> "av-bidder"; case SELLER -> "av-seller"; default -> "av-admin"; };
    }
    private String avatarLblStyle(Role r) {
        return switch (r) { case BIDDER -> "av-lbl-bidder"; case SELLER -> "av-lbl-seller"; default -> "av-lbl-admin"; };
    }
    private String statusText(UserStatus s) {
        return switch (s) { case ACTIVE -> "Hoạt động"; case BANNED -> "Đã khóa"; case NEW -> "Mới"; };
    }
    private String statusPillStyle(UserStatus s) {
        return switch (s) { case ACTIVE -> "sp-active"; case BANNED -> "sp-banned"; case NEW -> "sp-new"; };
    }

    public void onClose() { if (clockTimer != null) clockTimer.cancel(); }
}
