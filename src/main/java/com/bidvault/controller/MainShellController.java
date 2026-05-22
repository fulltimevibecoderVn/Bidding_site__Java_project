package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
import com.bidvault.USER_HIERACHY.UserRole;
import com.bidvault.NETWORKING.ServerClient;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.*;
import javafx.stage.Popup;
import javafx.stage.Stage;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class MainShellController {

    // ── Notification store (in-memory, static) ──
    public static final List<NotifItem> NOTIF_LIST = new ArrayList<>();

    public static class NotifItem {
        public final String message;
        public final String time;
        public boolean read;
        public NotifItem(String message) {
            this.message = message;
            this.time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            this.read = false;
        }
    }

    /** Gọi từ bất kỳ controller nào để đẩy thông báo vào hệ thống. Thread-safe. */
    public static void pushNotification(String message) {
        NOTIF_LIST.add(0, new NotifItem(message));
        if (NOTIF_LIST.size() > 50) NOTIF_LIST.remove(NOTIF_LIST.size() - 1);
    }

    private Popup notifPopup;

    // ── Content area ──────────────────────────
    @FXML private StackPane contentPane;

    // ── Topbar ────────────────────────────────
    @FXML private Label lblUserName;
    @FXML private Label lblUserInitial;
    @FXML private Label lblUserRole;
    @FXML private Label lblPageTitle;

    // ── Sidebar nav buttons ───────────────────
    // (fx:id từ MainShell.fxml)
    @FXML private Button navAuctions;
    @FXML private Button navHistory;
    @FXML private Button navNotif;
    @FXML private Button navAccount;
    @FXML private Button navSeller;       // visible=false by default
    @FXML private Button navAdminUsers;   // visible=false by default
    @FXML private Button navAdminAuctions;
    @FXML private Button navAdminMod;
    @FXML private Button navAdminReports;

    private User currentUser;

    public void setCurrentUser(User user) {
        this.currentUser = user;

        // Topbar user info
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

        // Hiện nav Seller
        if (user.getRole() == UserRole.SELLER || user.getRole() == UserRole.ADMIN) {
            if (navSeller != null) { navSeller.setVisible(true); navSeller.setManaged(true); }
        }

        // Hiện nav Admin
        if (user.getRole() == UserRole.ADMIN) {
            if (navAuctions != null) { navAuctions.setVisible(false); navAuctions.setManaged(false); }
            if (navHistory != null) { navHistory.setVisible(false); navHistory.setManaged(false); }
            if (navAdminUsers    != null) { navAdminUsers.setVisible(true);    navAdminUsers.setManaged(true); }
            if (navAdminAuctions != null) { navAdminAuctions.setVisible(true); navAdminAuctions.setManaged(true); }
            if (navAdminMod      != null) { navAdminMod.setVisible(false);      navAdminMod.setManaged(false); }
            if (navAdminReports  != null) { navAdminReports.setVisible(false);  navAdminReports.setManaged(false); }
        }

        // Load màn hình mặc định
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

    // ── Nav handlers (khớp với onAction trong FXML) ───
    @FXML private void onNavAuctions()    { setActive(navAuctions);    setTitle("Phiên đấu giá");   loadScreen("/fxml/Dashboard.fxml"); }
    @FXML private void onNavHistory()     { setActive(navHistory);     setTitle("Lịch sử bid");     loadScreen("/fxml/History.fxml"); }
    @FXML private void onNavNotif()       { setActive(navNotif); setTitle("Thông báo"); showNotifPopup(); }
    @FXML private void onNavAccount()     { setActive(navAccount);     setTitle("Tài khoản");       loadScreen("/fxml/Profile.fxml"); }
    @FXML private void onNavSeller()      { setActive(navSeller);      setTitle("Quản lý bán");     loadScreen("/fxml/ManageItems.fxml"); }
    @FXML private void onNavAdminUsers()  { setActive(navAdminUsers);  setTitle("Người dùng");      loadScreen("/fxml/AdminPanel.fxml"); }
    @FXML private void onNavAdminAuctions(){ setActive(navAdminAuctions); setTitle("Phiên đấu giá"); loadScreen("/fxml/AdminAuctions.fxml"); }
    @FXML private void onNavAdminMod()    { setActive(navAdminUsers);  setTitle("Người dùng");      loadScreen("/fxml/AdminPanel.fxml"); }
    @FXML private void onNavAdminReports(){ setActive(navAdminUsers);  setTitle("Người dùng");      loadScreen("/fxml/AdminPanel.fxml"); }

    // ── Topbar handlers ───────────────────────
    @FXML private void onOpenNotif()   { showNotifPopup(); }
    @FXML private void onOpenProfile() { setActive(navAccount); setTitle("Tài khoản"); loadScreen("/fxml/Profile.fxml"); }

    @FXML private void onLogout() {
        try {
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

    // ── Notification popup ───────────────────────────────
    /** Public accessor cho các controller con gọi vào */
    public void showNotifPopupPublic() { showNotifPopup(); }
    private void showNotifPopup() {
        if (notifPopup != null && notifPopup.isShowing()) {
            notifPopup.hide();
            return;
        }

        VBox container = new VBox(0);
        container.setStyle(
                "-fx-background-color: #1C2030; -fx-border-color: #2E3450; " +
                        "-fx-border-radius: 12; -fx-background-radius: 12; " +
                        "-fx-effect: dropshadow(gaussian,rgba(0,0,0,0.5),16,0,0,4); " +
                        "-fx-min-width: 320; -fx-max-width: 320;");

        // Header
        HBox header = new HBox();
        header.setPadding(new Insets(14, 16, 12, 16));
        header.setAlignment(Pos.CENTER_LEFT);
        Label lblTitle = new Label("Thông báo");
        lblTitle.setStyle("-fx-text-fill: #e8e4dc; -fx-font-size: 15; -fx-font-weight: bold;");
        long unread = NOTIF_LIST.stream().filter(n -> !n.read).count();
        Label badge = new Label(unread > 0 ? String.valueOf(unread) : "");
        badge.setStyle("-fx-background-color: #EF9F27; -fx-text-fill: white; " +
                "-fx-font-size: 11; -fx-font-weight: bold; " +
                "-fx-background-radius: 10; -fx-padding: 1 6 1 6;");
        badge.setVisible(unread > 0);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(lblTitle, spacer, badge);

        // Divider
        Region sep = new Region();
        sep.setPrefHeight(1);
        sep.setStyle("-fx-background-color: #2E3450;");

        // List
        VBox listBox = new VBox(0);
        if (NOTIF_LIST.isEmpty()) {
            Label empty = new Label("Chưa có thông báo nào");
            empty.setStyle("-fx-text-fill: #8a8fa8; -fx-font-size: 13;");
            empty.setPadding(new Insets(20, 16, 20, 16));
            listBox.getChildren().add(empty);
        } else {
            for (int i = 0; i < NOTIF_LIST.size(); i++) {
                NotifItem item = NOTIF_LIST.get(i);
                HBox row = new HBox(10);
                row.setPadding(new Insets(10, 16, 10, 16));
                row.setAlignment(Pos.TOP_LEFT);
                row.setStyle(item.read
                        ? "-fx-background-color: transparent;"
                        : "-fx-background-color: #EF9F2710;");

                Label dot = new Label(item.read ? "  " : "●");
                dot.setStyle("-fx-text-fill: #EF9F27; -fx-font-size: 10;");
                dot.setMinWidth(14);

                VBox textBox = new VBox(2);
                Label msg = new Label(item.message);
                msg.setStyle("-fx-text-fill: #e8e4dc; -fx-font-size: 13;");
                msg.setWrapText(true);
                msg.setMaxWidth(255);
                Label time = new Label(item.time);
                time.setStyle("-fx-text-fill: #5a6080; -fx-font-size: 11;");
                textBox.getChildren().addAll(msg, time);

                row.getChildren().addAll(dot, textBox);
                NotifItem captured = item;
                row.setOnMouseClicked(e -> {
                    captured.read = true;
                    row.setStyle("-fx-background-color: transparent;");
                    dot.setText("  ");
                });
                listBox.getChildren().add(row);

                if (i < NOTIF_LIST.size() - 1) {
                    Region div = new Region();
                    div.setPrefHeight(1);
                    div.setStyle("-fx-background-color: #23293d;");
                    listBox.getChildren().add(div);
                }
            }
        }

        ScrollPane scroll = new ScrollPane(listBox);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(Math.min(380, NOTIF_LIST.size() * 62 + 40));
        scroll.setStyle("-fx-background: transparent; -fx-background-color: transparent; " +
                "-fx-border-color: transparent;");

        container.getChildren().addAll(header, sep, scroll);

        notifPopup = new Popup();
        notifPopup.setAutoHide(true);
        notifPopup.getContent().add(container);

        Stage stage = (Stage) contentPane.getScene().getWindow();
        double x = stage.getX() + stage.getWidth() - 340;
        double y = stage.getY() + 60;
        notifPopup.show(stage, x, y);
    }

    // ── Public API ────────────────────────────
    public StackPane getContentPane() { return contentPane; }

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

    // ── Helpers ───────────────────────────────
    private void setTitle(String title) {
        if (lblPageTitle != null) lblPageTitle.setText(title);
    }

    private void setActive(Button active) {
        Button[] all = { navAuctions, navHistory, navNotif, navAccount,
                navSeller, navAdminUsers, navAdminAuctions, navAdminMod, navAdminReports };
        for (Button b : all) {
            if (b == null) continue;
            b.getStyleClass().removeAll("nav-item-ah-active");
        }
        if (active != null) active.getStyleClass().add("nav-item-ah-active");
    }
}
