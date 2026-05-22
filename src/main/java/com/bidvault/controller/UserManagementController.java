package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.UserRole;
import com.bidvault.model.Role;
import com.bidvault.DATA.AuctionRepository;
import com.bidvault.DATA.ItemRepository;
import javafx.concurrent.Task;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.DATA.UserRepository;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;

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
public class UserManagementController implements DashboardController, ShellAware {

    /* ══ FXML ══════════════════════════════════ */
    @FXML private Label  lblClock;
    @FXML private Label  lblTotal, lblBidders, lblSellers, lblBanned;
    @FXML private Button tabAll, tabBidder, tabSeller, tabBanned, tabNew;
    @FXML private VBox   userContainer, emptyState;
    @FXML private VBox   navDash, navUsers, navAuctions, navReports;
    @FXML private TableView<AdminUserRecord> userTable;
    @FXML private TableColumn<AdminUserRecord, String> colUserName, colUsername, colEmail, colRole, colStatus;
    @FXML private TableColumn<AdminUserRecord, AdminUserRecord> colActions;

    /* modal */
    @FXML private StackPane modalOverlay;
    @FXML private Label     lblModalTitle, lblModalSub;
    @FXML private Button    btnModalConfirm;

    /* ══ State ══════════════════════════════════ */
    private User    currentUser;
    private String  activeFilter = "ALL";
    private String  searchKeyword = "";
    private Runnable pendingAction;
    private Timer   clockTimer;
    private MainShellController shell;
    private final com.bidvault.DATA.UserRepository userRepo = new com.bidvault.DATA.UserRepository();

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

    private List<AdminUserRecord> allUsers = new ArrayList<>();

    /* ══ DashboardController ════════════════════ */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadData();
    }

    @Override
    public void setShell(MainShellController shell) {
        this.shell = shell;
    }

    /* ══ initialize() ═══════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        startClock();
        setupTable();
    }

    @FXML
    private void onReload() {
        loadData();
    }


    private void loadData() {
        Task<List<AdminUserRecord>> task = new Task<>() {
            @Override
            protected List<AdminUserRecord> call() {
                List<AdminUserRecord> result = new ArrayList<>();
                java.util.List<com.bidvault.USER_HIERACHY.User> users = userRepo.findAll();
                for (com.bidvault.USER_HIERACHY.User u : users) {
                    UserStatus status = u.isBanned() ? UserStatus.BANNED : UserStatus.ACTIVE;
                    // NEW = tạo trong 24h gần đây (đơn giản hoá)
                    AdminUserRecord rec = new AdminUserRecord(
                            u.getId(),
                            u.getFullName() != null ? u.getFullName() : u.getUsername(),
                            u.getEmail() != null ? u.getEmail() : "",
                            u.getUsername(),
                            u.getRole() == UserRole.SELLER ? Role.SELLER
                                    : u.getRole() == UserRole.ADMIN ? Role.ADMIN : Role.BIDDER,
                            status,
                            "—", "—",
                            0, 0, 0, "", "", null, 0, true
                    );
                    result.add(rec);
                }
                return result;
            }
        };
        task.setOnSucceeded(e -> {
            allUsers = task.getValue();
            refreshStats();
            renderList();
        });
        task.setOnFailed(e ->
            System.err.println("[UserMgmt] loadData error: " + task.getException().getMessage()));
        new Thread(task, "usermgmt-load").start();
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
            .filter(u -> searchKeyword.isBlank()
                    || u.username.toLowerCase().contains(searchKeyword)
                    || u.fullName.toLowerCase().contains(searchKeyword))
            .filter(u -> switch (activeFilter) {
                case "BIDDER" -> u.role == Role.BIDDER && u.status != UserStatus.BANNED;
                case "SELLER" -> u.role == Role.SELLER;
                case "BANNED" -> u.status == UserStatus.BANNED;
                case "NEW"    -> u.status == UserStatus.NEW;
                default       -> true;
            })
            .collect(Collectors.toList());

        if (userContainer != null) userContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);

        if (userTable != null) {
            userTable.setItems(FXCollections.observableArrayList(filtered));
        } else if (userContainer != null) {
            for (AdminUserRecord u : filtered) {
                userContainer.getChildren().add(buildUserCard(u));
            }
        }
    }

    private void setupTable() {
        if (userTable == null) return;
        colUserName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().fullName));
        colUsername.setCellValueFactory(c -> new SimpleStringProperty("@" + c.getValue().username));
        colEmail.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().email));
        colRole.setCellValueFactory(c -> new SimpleStringProperty(roleName(c.getValue().role)));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(statusText(c.getValue().status)));
        colActions.setCellValueFactory(c -> new javafx.beans.property.SimpleObjectProperty<>(c.getValue()));
        colActions.setCellFactory(col -> new TableCell<>() {
            private final Button toggle = new Button();
            private final Button delete = new Button("Xóa");
            private final HBox box = new HBox(6, toggle, delete);
            {
                toggle.setOnAction(e -> {
                    AdminUserRecord rec = getItem();
                    if (rec == null) return;
                    if (rec.status == UserStatus.BANNED) doUnban(rec);
                    else doBan(rec);
                });
                delete.setOnAction(e -> {
                    AdminUserRecord rec = getItem();
                    if (rec == null) return;
                    showModal("Xóa tài khoản?", "Xóa " + rec.fullName + " khỏi hệ thống.", "danger", "Xóa", () -> doDelete(rec));
                });
            }
            @Override protected void updateItem(AdminUserRecord rec, boolean empty) {
                super.updateItem(rec, empty);
                if (empty || rec == null) {
                    setGraphic(null);
                    return;
                }
                toggle.setText(rec.status == UserStatus.BANNED ? "Mở khóa" : "Khóa");
                setGraphic(box);
            }
        });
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
            showProfile(rec);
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
        Task<Void> t = new Task<>() {
            @Override protected Void call() {
                userRepo.setBanned(rec.id, true);
                return null;
            }
        };
        t.setOnSucceeded(e -> loadData());
        new Thread(t).start();
    }

    private void doUnban(AdminUserRecord rec) {
        Task<Void> t = new Task<>() {
            @Override protected Void call() {
                userRepo.setBanned(rec.id, false);
                return null;
            }
        };
        t.setOnSucceeded(e -> loadData());
        new Thread(t).start();
    }

    private void doDelete(AdminUserRecord rec) {
        Task<Void> t = new Task<>() {
            @Override protected Void call() {
                userRepo.deleteById(rec.id);
                return null;
            }
        };
        t.setOnSucceeded(e -> loadData());
        new Thread(t).start();
    }

    private void doChangeRole(AdminUserRecord rec) {
        // Đổi role trong DB rồi cập nhật memory và UI
        com.bidvault.USER_HIERACHY.UserRole newRole =
                (rec.role == Role.BIDDER) ? com.bidvault.USER_HIERACHY.UserRole.SELLER
                                          : com.bidvault.USER_HIERACHY.UserRole.BIDDER;
        Task<Boolean> t = new Task<>() {
            @Override protected Boolean call() {
                return userRepo.changeRole(rec.id, newRole);
            }
        };
        t.setOnSucceeded(e -> {
            if (Boolean.TRUE.equals(t.getValue())) {
                rec.role = (rec.role == Role.BIDDER) ? Role.SELLER : Role.BIDDER;
                refreshStats();
                renderList();
            }
        });
        new Thread(t).start();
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

    @FXML private void onNavDash()     { setActiveNav(navDash);     /* Trang chủ = UserManagement cho admin, đang ở đây rồi */ }
    @FXML private void onNavUsers()    { setActiveNav(navUsers); }
    @FXML private void onNavAuctions() { setActiveNav(navAuctions); navigateTo("/fxml/AdminAuctions.fxml"); }
    @FXML private void onNavReports()  { setActiveNav(navReports);  navigateTo("/fxml/Profile.fxml"); }
    @FXML private void onSearch() {
        javafx.scene.control.TextInputDialog dialog =
                new javafx.scene.control.TextInputDialog(searchKeyword);
        dialog.setTitle("Tìm kiếm người dùng");
        dialog.setHeaderText(null);
        dialog.setContentText("Tìm username, họ tên:");
        dialog.showAndWait().ifPresent(kw -> {
            searchKeyword = kw.trim().toLowerCase();
            renderList();
        });
    }
    @FXML private void onToggleSort()  { /* Sort bằng filter tabs phía trên */ }

    private void navigateTo(String path) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null)
                dc.setCurrentUser(currentUser);
            if (shell != null) {
                shell.loadScreen(path);
                return;
            }
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight()));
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

    /** Hien popup thong tin chi tiet nguoi dung */
    private void showProfile(AdminUserRecord rec) {
        String roleStr = rec.role == Role.SELLER ? "Seller"
                       : rec.role == Role.BIDDER ? "Bidder" : "Admin";
        String statusStr = switch (rec.status) {
            case BANNED -> "Da bi khoa";
            case NEW    -> "Moi dang ky";
            default     -> "Hoat dong";
        };

        javafx.scene.control.Dialog<Void> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Ho so: " + rec.username);
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);

        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(16);
        grid.setVgap(10);
        grid.setPadding(new javafx.geometry.Insets(20));

        int row = 0;
        addRow(grid, row++, "Ho ten",     rec.fullName);
        addRow(grid, row++, "Username",   "@" + rec.username);
        addRow(grid, row++, "Email",      rec.email.isBlank() ? "—" : rec.email);
        addRow(grid, row++, "Vai tro",    roleStr);
        addRow(grid, row++, "Trang thai", statusStr);
        addRow(grid, row++, "Tham gia",   rec.joinDate);
        addRow(grid, row++, "Dang nhap",  rec.lastLogin);

        if (rec.role == Role.BIDDER) {
            addRow(grid, row++, "Da dat bid",  String.valueOf(rec.bidCount));
            addRow(grid, row++, "Da thang",    String.valueOf(rec.winCount));
        } else if (rec.role == Role.SELLER) {
            addRow(grid, row++, "San pham",    String.valueOf(rec.itemCount));
            addRow(grid, row++, "Doanh thu",   rec.revenue.isBlank() ? "—" : rec.revenue);
        }
        if (rec.status == UserStatus.BANNED && rec.banReason != null) {
            addRow(grid, row, "Ly do khoa", rec.banReason);
        }

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(380);
        dialog.showAndWait();
    }

    private void addRow(javafx.scene.layout.GridPane grid, int row, String key, String value) {
        javafx.scene.control.Label k = new javafx.scene.control.Label(key + ":");
        k.setStyle("-fx-font-weight: bold; -fx-text-fill: #666;");
        javafx.scene.control.Label v = new javafx.scene.control.Label(value);
        v.setWrapText(true);
        grid.add(k, 0, row);
        grid.add(v, 1, row);
    }



    /** Dashboard: tóm tắt thống kê hệ thống */
    private void showDashboard() {
        com.bidvault.DATA.AuctionRepository aRepo = new com.bidvault.DATA.AuctionRepository();
        com.bidvault.DATA.UserRepository    uRepo = new com.bidvault.DATA.UserRepository();
        com.bidvault.DATA.ItemRepository    iRepo = new com.bidvault.DATA.ItemRepository();

        javafx.concurrent.Task<String> task = new javafx.concurrent.Task<>() {
            @Override protected String call() {
                long totalUsers    = uRepo.findAll().size();
                long totalAuctions = aRepo.findAll().size();
                long liveAuctions  = aRepo.findActive().size();
                long totalItems    = iRepo.findAll().size();

                long totalBids = aRepo.findAll().stream()
                        .mapToLong(a -> a.getBidHistory().size()).sum();

                double totalRevenue = aRepo.findAll().stream()
                        .filter(a -> a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.FINISHED
                                  || a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.PAID)
                        .mapToDouble(com.bidvault.AUCTION_CORE.Auction::getCurrentPrice).sum();

                java.text.DecimalFormat fmt = new java.text.DecimalFormat("#,###");
                StringBuilder sb = new StringBuilder();
                sb.append("=== TONG QUAN HE THONG ===").append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("Nguoi dung:      ").append(totalUsers).append(System.lineSeparator());
                sb.append("San pham:        ").append(totalItems).append(System.lineSeparator());
                sb.append("Phien dau gia:   ").append(totalAuctions).append(System.lineSeparator());
                sb.append("  - Dang live:   ").append(liveAuctions).append(System.lineSeparator());
                sb.append("Tong luot bid:   ").append(totalBids).append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("Doanh thu DG:    ").append(fmt.format((long)totalRevenue)).append("d");
                return sb.toString();
            }
        };

        task.setOnSucceeded(e -> {
            javafx.scene.control.Dialog<Void> dlg = new javafx.scene.control.Dialog<>();
            dlg.setTitle("Dashboard");
            dlg.setHeaderText("Thong ke tong hop");
            dlg.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
            javafx.scene.control.TextArea ta = new javafx.scene.control.TextArea(task.getValue());
            ta.setEditable(false);
            ta.setWrapText(false);
            ta.setStyle("-fx-font-family: monospace; -fx-font-size: 13px;");
            ta.setPrefRowCount(14);
            ta.setPrefColumnCount(32);
            dlg.getDialogPane().setContent(ta);
            dlg.showAndWait();
        });

        new Thread(task, "dashboard-stats").start();
    }

    /** Báo cáo: thống kê chi tiết */
    private void showReports() {
        com.bidvault.DATA.AuctionRepository aRepo = new com.bidvault.DATA.AuctionRepository();
        com.bidvault.DATA.UserRepository    uRepo = new com.bidvault.DATA.UserRepository();

        javafx.concurrent.Task<String> task = new javafx.concurrent.Task<>() {
            @Override protected String call() {
                var auctions = aRepo.findAll();
                var users    = uRepo.findAll();

                long running  = auctions.stream().filter(a -> a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.RUNNING).count();
                long finished = auctions.stream().filter(a -> a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.FINISHED
                                                           || a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.PAID).count();
                long canceled = auctions.stream().filter(a -> a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.CANCELED).count();
                long banned   = users.stream().filter(com.bidvault.USER_HIERACHY.User::isBanned).count();
                long bidders  = users.stream().filter(u -> u.getRole() == com.bidvault.USER_HIERACHY.UserRole.BIDDER).count();
                long sellers  = users.stream().filter(u -> u.getRole() == com.bidvault.USER_HIERACHY.UserRole.SELLER).count();

                double totalBid = auctions.stream().mapToDouble(com.bidvault.AUCTION_CORE.Auction::getCurrentPrice).sum();
                java.text.DecimalFormat fmt = new java.text.DecimalFormat("#,###");

                StringBuilder sb = new StringBuilder();
                sb.append("=== BAO CAO HE THONG ===").append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("PHIEN DAU GIA:").append(System.lineSeparator());
                sb.append("  Dang live:   ").append(running).append(System.lineSeparator());
                sb.append("  Ket thuc:    ").append(finished).append(System.lineSeparator());
                sb.append("  Da huy:      ").append(canceled).append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("NGUOI DUNG:").append(System.lineSeparator());
                sb.append("  Bidder:      ").append(bidders).append(System.lineSeparator());
                sb.append("  Seller:      ").append(sellers).append(System.lineSeparator());
                sb.append("  Bi khoa:     ").append(banned).append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("GIAO DICH:").append(System.lineSeparator());
                sb.append("  Tong gia tri:").append(fmt.format((long)totalBid)).append("d");
                return sb.toString();
            }
        };

        task.setOnSucceeded(e -> {
            javafx.scene.control.Dialog<Void> dlg = new javafx.scene.control.Dialog<>();
            dlg.setTitle("Bao cao");
            dlg.setHeaderText("Thong ke chi tiet");
            dlg.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
            javafx.scene.control.TextArea ta = new javafx.scene.control.TextArea(task.getValue());
            ta.setEditable(false);
            ta.setWrapText(false);
            ta.setStyle("-fx-font-family: monospace; -fx-font-size: 13px;");
            ta.setPrefRowCount(14);
            ta.setPrefColumnCount(32);
            dlg.getDialogPane().setContent(ta);
            dlg.showAndWait();
        });

        new Thread(task, "reports-stats").start();
    }

    public void onClose() { if (clockTimer != null) clockTimer.cancel(); }
}
