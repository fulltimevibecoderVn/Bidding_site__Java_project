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

public class MainShellController {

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

    public static void pushNotification(String message) {
        NOTIF_LIST.add(0, new NotifItem(message));

        if (NOTIF_LIST.size() > 50) NOTIF_LIST.remove(NOTIF_LIST.size() - 1);
    }

    @FXML private StackPane contentPane;

    @FXML private Label lblUserName;

    @FXML private Label lblUserInitial;

    @FXML private Label lblUserRole;

    @FXML private Label lblPageTitle;

    @FXML private Button navAuctions;
    @FXML private Button navHistory;
    @FXML private Button navNotif;
    @FXML private Button navAccount;
    @FXML private Button navSeller;
    @FXML private Button navAdminUsers;
    @FXML private Button navAdminAuctions;
    @FXML private Button navAdminMod;
    @FXML private Button navAdminReports;

    private User currentUser;

    private final Map<String, String> lastWinnerCache = new ConcurrentHashMap<>();

    private Consumer<Message> globalMsgListener;

    @FXML
    public void initialize() {

        Button[] allNav = {
            navAuctions, navHistory, navNotif, navAccount,
            navSeller, navAdminUsers, navAdminAuctions, navAdminMod, navAdminReports
        };
        for (Button b : allNav) {
            if (b == null) continue;
            b.setStyle(NAV_NORMAL);

            b.setOnMouseEntered(e -> { if (!b.getStyle().contains("#1d4ed8")) b.setStyle(NAV_HOVER); });
            b.setOnMouseExited(e ->  { if (!b.getStyle().contains("#1d4ed8")) b.setStyle(NAV_NORMAL); });
        }
    }

    public void setCurrentUser(User user) {
        this.currentUser = user;

        if (globalMsgListener != null) {
            ServerClient.getInstance().removeMessageListener(globalMsgListener);
        }
        lastWinnerCache.clear();

        globalMsgListener = msg -> {

            if (msg.getType() == MessageType.BID_UPDATE
                    && msg.getPayload() instanceof com.bidvault.dto.Auction auction) {

                String bidderName = msg.getSenderId() != null ? msg.getSenderId() : "Ai đó";
                String priceStr   = String.format("%,.0f₫", auction.getCurrentPriceRaw());
                String itemName   = auction.getItemName();
                String newWinner  = auction.getCurrentWinnerId();

                if (currentUser.getRole() == UserRole.SELLER
                        && currentUser.getId().equals(auction.getSellerId())) {

                    Platform.runLater(() -> pushNotification(
                            "💰 " + bidderName + " vừa đặt " + priceStr
                                    + " trong phiên [" + itemName + "]"));

                } else if (currentUser.getRole() == UserRole.ADMIN) {

                    Platform.runLater(() -> pushNotification(
                            "💰 " + bidderName + " vừa đặt " + priceStr
                                    + " trong phiên [" + itemName + "]"));

                } else if (currentUser.getRole() == UserRole.BIDDER) {

                    String myId       = currentUser.getId();
                    String prevWinner = lastWinnerCache.get(auction.getAuctionId());

                    lastWinnerCache.put(auction.getAuctionId(), newWinner != null ? newWinner : "");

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

                String who = msg.getSenderId() != null ? msg.getSenderId() : "Ai đó";
                Platform.runLater(() -> pushNotification(
                        "👤 " + who + " đã thay đổi thông tin cá nhân"));
            }
        };
        ServerClient.getInstance().addMessageListener(globalMsgListener);

        if (lblUserName != null) {

            lblUserName.setText(user.getFullName() != null && !user.getFullName().isBlank()
                    ? user.getFullName() : user.getUsername());
        }
        if (lblUserRole != null) {
            lblUserRole.setText(user.getRole().name());
        }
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
            if (navHistory  != null) { navHistory.setVisible(false);  navHistory.setManaged(false); }

            if (navAdminUsers    != null) { navAdminUsers.setVisible(true);    navAdminUsers.setManaged(true); }
            if (navAdminAuctions != null) { navAdminAuctions.setVisible(true); navAdminAuctions.setManaged(true); }

            if (navAdminMod     != null) { navAdminMod.setVisible(false);     navAdminMod.setManaged(false); }
            if (navAdminReports != null) { navAdminReports.setVisible(false);  navAdminReports.setManaged(false); }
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

    @FXML private void onNavAuctions()    { setActive(navAuctions);    setTitle("Phiên đấu giá");  loadScreen("/fxml/Dashboard.fxml"); }

    @FXML private void onNavHistory()     { setActive(navHistory);     setTitle("Lịch sử bid");    loadScreen("/fxml/History.fxml"); }

    @FXML private void onNavNotif()       { setActive(navNotif);       setTitle("Thông báo");      loadScreen("/fxml/Notifications.fxml"); }

    @FXML private void onNavAccount()     { setActive(navAccount);     setTitle("Tài khoản");      loadScreen("/fxml/Profile.fxml"); }

    @FXML private void onNavSeller()      { setActive(navSeller);      setTitle("Quản lý bán");    loadScreen("/fxml/ManageItems.fxml"); }

    @FXML private void onNavAdminUsers()  { setActive(navAdminUsers);  setTitle("Người dùng");     loadScreen("/fxml/AdminPanel.fxml"); }

    @FXML private void onNavAdminAuctions(){ setActive(navAdminAuctions); setTitle("Phiên đấu giá"); loadScreen("/fxml/AdminAuctions.fxml"); }

    @FXML private void onNavAdminMod()    { setActive(navAdminUsers);  setTitle("Người dùng");     loadScreen("/fxml/AdminPanel.fxml"); }

    @FXML private void onNavAdminReports(){ setActive(navAdminUsers);  setTitle("Người dùng");     loadScreen("/fxml/AdminPanel.fxml"); }

    @FXML private void onOpenNotif()      { setActive(navNotif);       setTitle("Thông báo");      loadScreen("/fxml/Notifications.fxml"); }

    @FXML private void onOpenProfile()    { setActive(navAccount);     setTitle("Tài khoản");      loadScreen("/fxml/Profile.fxml"); }

    @FXML
    private void onLogout() {
        try {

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
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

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

    private static final String NAV_NORMAL =
            "-fx-background-color: transparent; -fx-text-fill: #94a3b8; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-alignment: CENTER_LEFT;";

    private static final String NAV_HOVER =
            "-fx-background-color: #1e293b; -fx-text-fill: #e2e8f0; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-alignment: CENTER_LEFT;";

    private static final String NAV_ACTIVE =
            "-fx-background-color: #1d4ed8; -fx-text-fill: #ffffff; -fx-padding: 10 12;" +
            " -fx-background-radius: 8; -fx-cursor: hand; -fx-font-size: 13px; -fx-font-weight: bold; -fx-alignment: CENTER_LEFT;";

    private void setTitle(String title) {
        if (lblPageTitle != null) lblPageTitle.setText(title);
    }

    private void setActive(Button active) {
        Button[] all = {
            navAuctions, navHistory, navNotif, navAccount,
            navSeller, navAdminUsers, navAdminAuctions, navAdminMod, navAdminReports
        };

        for (Button b : all) {
            if (b == null) continue;
            b.setStyle(NAV_NORMAL);
        }

        if (active != null) active.setStyle(NAV_ACTIVE);
    }
}
