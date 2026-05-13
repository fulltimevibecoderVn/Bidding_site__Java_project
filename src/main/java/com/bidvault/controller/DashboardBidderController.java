package com.bidvault.controller;

import com.bidvault.model.Auction;
import com.bidvault.model.BidRecord;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.DATA.AuctionRepository;
import com.bidvault.service.AuctionService;
import com.bidvault.controller.ItemDetailController;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;

/**
 * Dashboard cho vai trò Bidder.
 * Hiển thị: thống kê cá nhân, phiên đấu giá đang live, lịch sử đặt giá.
 *
 * Cách dùng:
 *   DashboardBidderController ctrl = loader.getController();
 *   ctrl.setCurrentUser(user);
 */
public class DashboardBidderController implements DashboardController {

    /* ── FXML — header ──────────────────────── */
    @FXML private Label  lblClock;
    @FXML private Label  lblGreeting;
    @FXML private Label  lblUsername;
    @FXML private Label  lblRole;
    @FXML private Label  lblAvatar;
    @FXML private Circle notifDot;

    /* ── FXML — live banner ─────────────────── */
    @FXML private Label lblLiveCount;
    @FXML private Label lblEndingSoon;

    /* ── FXML — stats ───────────────────────── */
    @FXML private Label lblWinCount;
    @FXML private Label lblActiveCount;
    @FXML private Label lblWatchCount;
    @FXML private Label lblEndingAlert;
    @FXML private Label lblWinTrend;

    /* ── FXML — filter tabs ─────────────────── */
    @FXML private Button tabAll, tabElec, tabArt, tabVeh;

    /* ── FXML — dynamic lists ───────────────── */
    @FXML private HBox auctionCardRow;
    @FXML private VBox bidHistoryList;

    /* ── FXML — bottom nav ──────────────────── */
    @FXML private VBox navHome, navAuction, navMine, navProfile;

    /* ── State ──────────────────────────────── */
    private User currentUser;
    private Timer clockTimer;
    private final AuctionRepository auctionRepo = new AuctionRepository();
    private final AuctionService auctionService = AuctionService.getInstance();

    /* ══════════════════════════════════════════
       DashboardController interface
    ══════════════════════════════════════════ */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        Platform.runLater(this::populateUI);
    }

    /* ══════════════════════════════════════════
       initialize — gọi sau khi FXML load
    ══════════════════════════════════════════ */
    @FXML
    public void initialize() {
        startClock();
    }

    @FXML
    private void onReload() {
        if (currentUser != null) setCurrentUser(currentUser);
    }


    /* ── Clock ──────────────────────────────── */
    private void startClock() {
        updateClock();
        clockTimer = new Timer(true);
        clockTimer.scheduleAtFixedRate(new TimerTask() {
            @Override public void run() {
                Platform.runLater(() -> updateClock());
            }
        }, 30_000, 30_000);
    }

    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
        int hour = LocalTime.now().getHour();
        lblGreeting.setText(hour < 12 ? "Chào buổi sáng" :
                hour < 18 ? "Chào buổi chiều" : "Chào buổi tối");
    }

    /* ══════════════════════════════════════════
       Populate UI after user is set
    ══════════════════════════════════════════ */
    private void populateUI() {
        // Header
        if (currentUser != null) {
            lblUsername.setText(currentUser.getFullName());
            String initials = getInitials(currentUser.getFullName());
            lblAvatar.setText(initials);
            lblRole.setText("Bidder");
        }

        // Load data from service on background thread
        Task<Void> load = new Task<>() {
            @Override protected Void call() {
                List<Auction> live    = auctionService.getLiveAuctions(10);
                List<BidRecord> bids  = auctionService.getMyRecentBids(currentUser.getId(), 5);
                int wins    = auctionService.getWinCount(currentUser.getId());
                int active  = auctionService.getActiveBidCount(currentUser.getId());
                int watch   = auctionService.getWatchlistCount(currentUser.getId());

                Platform.runLater(() -> {
                    updateStats(wins, active, watch);
                    renderAuctionCards(live);
                    renderBidHistory(bids);
                });
                return null;
            }
        };
        new Thread(load, "dashboard-load").start();
    }

    /* ── Stats ──────────────────────────────── */
    private void updateStats(int wins, int active, int watch) {
        lblWinCount.setText(String.valueOf(wins));
        lblActiveCount.setText(String.valueOf(active));
        lblWatchCount.setText(String.valueOf(watch));
    }

    /* ══════════════════════════════════════════
       Render auction cards (horizontal scroll)
    ══════════════════════════════════════════ */
    private void renderAuctionCards(List<Auction> auctions) {
        auctionCardRow.getChildren().clear();
        for (Auction a : auctions) {
            auctionCardRow.getChildren().add(buildAuctionCard(a));
        }
    }

    private VBox buildAuctionCard(Auction auction) {
        VBox card = new VBox(4);
        card.getStyleClass().add("auction-card");
        card.setOnMouseClicked(e -> openBiddingRoom(auction));

        // Image placeholder + category badge
        StackPane imgBox = new StackPane();
        imgBox.getStyleClass().add("card-img-box");
        imgBox.setMinHeight(64); imgBox.setMaxHeight(64);

        Label catBadge = new Label(auction.getCategoryLabel());
        catBadge.getStyleClass().addAll("card-cat-badge", auction.getCategoryStyle());
        StackPane.setAlignment(catBadge, javafx.geometry.Pos.TOP_LEFT);
        imgBox.getChildren().add(catBadge);

        // Item name
        Label name = new Label(auction.getItemName());
        name.getStyleClass().add("card-item-name");
        name.setMaxWidth(112);

        // Price
        Label priceLbl = new Label("Giá hiện tại");
        priceLbl.getStyleClass().add("card-price-lbl");
        Label price = new Label(auction.formatCurrentPrice());
        price.getStyleClass().add("card-price");

        // Timer bar
        HBox timerRow = buildTimerBar(auction);

        card.getChildren().addAll(imgBox, name, priceLbl, price, timerRow);
        return card;
    }

    private HBox buildTimerBar(Auction auction) {
        HBox row = new HBox(4);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        double ratio = auction.getTimeRemainingRatio(); // 0.0–1.0
        boolean urgent = ratio > 0.6; // < 40% time left

        HBox track = new HBox();
        track.getStyleClass().add("timer-track");
        HBox.setHgrow(track, Priority.ALWAYS);

        HBox fill = new HBox();
        fill.getStyleClass().add(urgent ? "timer-fill-urgent" : "timer-fill-normal");
        fill.setMinWidth(0);
        fill.setPrefWidth(112 * (1 - ratio));

        track.getChildren().add(fill);

        Label time = new Label(auction.formatTimeRemaining());
        time.getStyleClass().add("card-timer-txt");

        row.getChildren().addAll(track, time);
        return row;
    }

    /* ══════════════════════════════════════════
       Render bid history list
    ══════════════════════════════════════════ */
    private void renderBidHistory(List<BidRecord> bids) {
        bidHistoryList.getChildren().clear();
        for (BidRecord bid : bids) {
            bidHistoryList.getChildren().add(buildBidItem(bid));
        }
    }

    private HBox buildBidItem(BidRecord bid) {
        HBox row = new HBox(10);
        row.getStyleClass().add("bid-item");
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        row.setOnMouseClicked(e -> openBiddingRoom(bid.getAuction()));

        // Avatar
        StackPane av = new StackPane();
        av.getStyleClass().addAll("bid-avatar", bid.getCategoryAvStyle());
        Label avLbl = new Label(bid.getItemInitial());
        avLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
        av.getChildren().add(avLbl);

        // Info
        VBox info = new VBox(2);
        HBox.setHgrow(info, Priority.ALWAYS);
        Label name = new Label(bid.getItemName());
        name.getStyleClass().add("bid-item-name");
        name.setMaxWidth(120);
        Label sub = new Label(bid.getSubtext());
        sub.getStyleClass().add("bid-item-sub");
        info.getChildren().addAll(name, sub);

        // Right: amount + status pill
        VBox right = new VBox(2);
        right.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        Label amt = new Label(bid.formatAmount());
        amt.getStyleClass().add("bid-amount");
        Label status = new Label(bid.getStatusLabel());
        status.getStyleClass().addAll("status-pill", bid.getStatusStyle());
        right.getChildren().addAll(amt, status);

        row.getChildren().addAll(av, info, right);
        return row;
    }

    /* ══════════════════════════════════════════
       Filter tab handler
    ══════════════════════════════════════════ */
    @FXML
    private void onFilterTab(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button tab : new Button[]{tabAll, tabElec, tabArt, tabVeh}) {
            tab.getStyleClass().remove("filter-tab-on");
        }
        clicked.getStyleClass().add("filter-tab-on");

        // TODO: re-fetch with category filter
    }

    /* ══════════════════════════════════════════
       Navigation
    ══════════════════════════════════════════ */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavHome()    { setActiveNav(navHome); }
    @FXML private void onNavAuction() { setActiveNav(navAuction); navigateTo("/fxml/AuctionList.fxml"); }
    @FXML private void onNavMine()    { setActiveNav(navMine);    navigateTo("/fxml/MyBids.fxml"); }
    @FXML private void onNavProfile() { setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }

    @FXML private void onSearch()       { navigateTo("/fxml/AuctionList.fxml"); }
    @FXML private void onNotification() { /* Notifications chua co FXML */; }
    @FXML private void onProfile()      { navigateTo("/fxml/Profile.fxml"); }
    @FXML private void onViewAllAuctions() { navigateTo("/fxml/AuctionList.fxml"); }
    @FXML private void onViewHistory()     { navigateTo("/fxml/MyBids.fxml"); }
    @FXML private void onMyWins()    {}
    @FXML private void onActiveBids() {}
    @FXML private void onWatchlist()  {}

    private void openBiddingRoom(Auction auction) {
        // Navigate qua ItemDetail trước
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/ItemDetail.fxml")
            );
            Parent root = loader.load();

            ItemDetailController ctrl = loader.getController();
            ctrl.setCurrentUser(currentUser);
            ctrl.setAuctionId(auction.getAuctionId(), (long) auction.getStartPrice());

            // Xây dựng AuctionDetail
            ItemDetailController.AuctionDetail detail = new ItemDetailController.AuctionDetail();
            detail.id          = auction.getAuctionId();
            detail.name        = auction.getItemName();
            detail.sellerName  = auction.getSellerName() != null ? auction.getSellerName() : "—";
            detail.sellerInitials = detail.sellerName.length() >= 2
                    ? detail.sellerName.substring(0, 2).toUpperCase() : "??";
            detail.sellerRating = 4.8;
            detail.category    = auction.getCategoryLabel();
            detail.description = "";
            detail.currentPrice  = (long) auction.getCurrentPriceRaw();
            detail.startPrice    = (long) auction.getStartPrice();
            detail.minIncrement  = 100_000L;
            detail.bidCount      = auction.getBidCount();
            if (auction.getEndTime() != null) {
                java.time.Duration rem = java.time.Duration.between(
                        java.time.LocalDateTime.now(), auction.getEndTime());
                detail.secondsRemaining = Math.max(0, rem.toSeconds());
            } else {
                detail.secondsRemaining = 86400L;
            }
            detail.state = auction.isLive()
                    ? ItemDetailController.AuctionState.LIVE
                    : ItemDetailController.AuctionState.OPEN;

            // Load bid history
            java.util.List<AuctionRepository.BidHistoryEntry> bids =
                    auctionRepo.findBidsByAuction(detail.id);
            String myUser2 = currentUser != null ? currentUser.getUsername() : "";
            for (AuctionRepository.BidHistoryEntry b : bids) {
                boolean isMine2 = b.username.equals(myUser2);
                detail.bidHistory.add(new ItemDetailController.BidEntry(
                        b.username, b.initials(),
                        b.formatTime(),
                        isMine2 ? "#3B6D1118" : "#0C447C22",
                        isMine2 ? "#97C459"   : "#85B7EB",
                        (long) b.amount,
                        detail.bidHistory.isEmpty()
                ));
            }

            ctrl.setAuction(detail);

            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }


    /** Hien thong tin ca nhan nguoi dung dang dang nhap */
    private void showProfilePopup() {
        if (currentUser == null) return;

        javafx.scene.control.Dialog<Void> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Ho so ca nhan");
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);

        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(16);
        grid.setVgap(10);
        grid.setPadding(new javafx.geometry.Insets(20));

        int row = 0;
        addProfileRow(grid, row++, "Ho ten",   currentUser.getFullName() != null ? currentUser.getFullName() : "—");
        addProfileRow(grid, row++, "Username", "@" + currentUser.getUsername());
        addProfileRow(grid, row++, "Email",    currentUser.getEmail()    != null ? currentUser.getEmail()    : "—");
        addProfileRow(grid, row,   "Vai tro",  currentUser.getRole().name());

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(320);
        dialog.showAndWait();
    }

    private void addProfileRow(javafx.scene.layout.GridPane grid, int row, String key, String value) {
        javafx.scene.control.Label k = new javafx.scene.control.Label(key + ":");
        k.setStyle("-fx-font-weight: bold; -fx-text-fill: #888;");
        javafx.scene.control.Label v = new javafx.scene.control.Label(value);
        grid.add(k, 0, row);
        grid.add(v, 1, row);
    }

    private void navigateTo(String fxmlPath) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Parent root = loader.load();
            // Pass user if the target implements DashboardController
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc) {
                dc.setCurrentUser(currentUser);
            }
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    /* ── Helpers ────────────────────────────── */
    private String getInitials(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return (parts[0].charAt(0) + "" + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    /** Dọn dẹp timer khi màn hình bị đóng */
    public void onClose() {
        if (clockTimer != null) clockTimer.cancel();
    }
}