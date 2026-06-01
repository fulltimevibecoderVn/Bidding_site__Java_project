package com.bidvault.controller;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;

import com.bidvault.domain.user.User;
import com.bidvault.dto.Auction;
import com.bidvault.dto.BidRecord;
import com.bidvault.repository.AuctionRepository;
import com.bidvault.service.AuctionService;
import com.bidvault.util.UI;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

public class DashboardBidderController implements DashboardController, ShellAware {

    @FXML private Label  lblClock;

    @FXML private Label  lblGreeting;

    @FXML private Label  lblUsername;

    @FXML private Label  lblRole;

    @FXML private Label  lblAvatar;

    @FXML private Circle notifDot;

    @FXML private Label lblLiveCount;

    @FXML private Label lblEndingSoon;

    @FXML private Label lblWinCount;

    @FXML private Label lblActiveCount;

    @FXML private Label lblWatchCount;

    @FXML private Label lblEndingAlert;

    @FXML private Label lblWinTrend;

    @FXML private Button tabAll;

    @FXML private Button tabElec;

    @FXML private Button tabArt;

    @FXML private Button tabVeh;

    @FXML private HBox auctionCardRow;

    @FXML private VBox bidHistoryList;

    @FXML private javafx.scene.layout.FlowPane auctionGrid;

    @FXML private VBox emptyState;

    @FXML private TextField txtSearch;

    @FXML private Label lblUserName;

    @FXML private Label lblUserInitial;

    @FXML private javafx.scene.control.ComboBox<String> cmbSort;

    @FXML private Button chipElec;

    @FXML private Button chipArt;

    @FXML private Button chipVeh;

    @FXML private Button chipRunning;

    @FXML private Button chipOpen;

    @FXML private Button chipFinished;

    @FXML private Button btnClearFilter;

    @FXML private Label lblCountHint;

    @FXML private VBox navHome;

    @FXML private VBox navAuction;

    @FXML private VBox navMine;

    @FXML private VBox navProfile;

    private User currentUser;

    private MainShellController shell;

    private Timer clockTimer;

    private final AuctionRepository auctionRepo = new AuctionRepository();

    private final AuctionService auctionService = AuctionService.getInstance();

    private String activeCatFilter = "all";

    private String activeStatusFilter = "live";

    private String searchKeyword = "";

    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        Platform.runLater(this::populateUI);
    }

    @Override
    public void setShell(MainShellController shell) {
        this.shell = shell;
    }

    @FXML
    public void initialize() {
        startClock();

        if (cmbSort != null) {

            cmbSort.getItems().addAll("Giá thấp → cao", "Giá cao → thấp", "Kết thúc sớm nhất", "Mới nhất");
            cmbSort.setPromptText("Sắp xếp…");
        }

        if (btnClearFilter != null) { btnClearFilter.setVisible(false); btnClearFilter.setManaged(false); }
    }

    @FXML
    private void onReload() {
        if (currentUser != null) setCurrentUser(currentUser);
    }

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
        if (lblClock    != null) lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
        if (lblGreeting != null) {
            int hour = LocalTime.now().getHour();
            lblGreeting.setText(hour < 12 ? "Chào buổi sáng" :
                    hour < 18 ? "Chào buổi chiều" : "Chào buổi tối");
        }
    }

    private void populateUI() {
        if (currentUser != null) {

            if (lblUsername    != null) lblUsername.setText(currentUser.getFullName());
            if (lblAvatar      != null) lblAvatar.setText(getInitials(currentUser.getFullName()));
            if (lblRole        != null) lblRole.setText("Bidder");
            if (lblUserName    != null) lblUserName.setText(currentUser.getFullName());
            if (lblUserInitial != null) lblUserInitial.setText(getInitials(currentUser.getFullName()));
        }

        Task<Void> load = new Task<>() {
            @Override protected Void call() {

                List<Auction> live   = auctionService.getLiveAuctions(50);
                List<BidRecord> bids = auctionService.getMyRecentBids(currentUser.getId(), 5);
                int wins   = auctionService.getWinCount(currentUser.getId());
                int active = auctionService.getActiveBidCount(currentUser.getId());
                int watch  = auctionService.getWatchlistCount(currentUser.getId());

                Platform.runLater(() -> {
                    updateStats(wins, active, watch);
                    renderAuctionCards(live);
                    if (bidHistoryList != null) renderBidHistory(bids);
                });
                return null;
            }
        };
        new Thread(load, "dashboard-load").start();
    }

    private void updateStats(int wins, int active, int watch) {
        if (lblWinCount    != null) lblWinCount.setText(String.valueOf(wins));
        if (lblActiveCount != null) lblActiveCount.setText(String.valueOf(active));
        if (lblWatchCount  != null) lblWatchCount.setText(String.valueOf(watch));
    }

    private void renderAuctionCards(List<Auction> auctions) {
        if (auctionGrid != null) {

            auctionGrid.getChildren().clear();
            for (Auction a : auctions) {
                auctionGrid.getChildren().add(buildDesktopCard(a));
            }

            if (emptyState != null) {
                emptyState.setVisible(auctions.isEmpty());
                emptyState.setManaged(auctions.isEmpty());
            }
            return;
        }
        if (auctionCardRow != null) {

            auctionCardRow.getChildren().clear();
            for (Auction a : auctions) {
                auctionCardRow.getChildren().add(buildAuctionCard(a));
            }
        }
    }

    private VBox buildDesktopCard(Auction auction) {
        VBox card = new VBox(0);
        card.getStyleClass().addAll("auction-card-d");
        card.setPrefWidth(240); card.setMaxWidth(240);
        card.setOnMouseClicked(e -> openBiddingRoom(auction));

        StackPane imgBox = new StackPane();
        imgBox.setMinHeight(140); imgBox.setMaxHeight(140);
        imgBox.setStyle("-fx-background-color: #e2e8f0; -fx-background-radius: 12 12 0 0;");

        String emoji = switch (auction.getCategoryStyle()) {
            case "cat-elec" -> "💻";
            case "cat-art"  -> "🎨";
            case "cat-veh"  -> "🚗";
            default         -> "📦";
        };
        Label catEmoji = new Label(emoji);
        catEmoji.setStyle("-fx-font-size: 48px;");

        Label catBadge = new Label(auction.getCategoryLabel());
        catBadge.setStyle("-fx-background-color: #2563eb; -fx-text-fill: white; " +
                "-fx-background-radius: 4; -fx-padding: 2 8; -fx-font-size: 11px; -fx-font-weight: bold;");
        StackPane.setAlignment(catBadge, javafx.geometry.Pos.TOP_LEFT);
        StackPane.setMargin(catBadge, new javafx.geometry.Insets(10, 0, 0, 10));
        imgBox.getChildren().addAll(catEmoji, catBadge);

        VBox info = new VBox(6);
        info.setStyle("-fx-padding: 14 14 14 14;");

        Label name = new Label(auction.getItemName());
        name.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #0f172a;");
        name.setWrapText(true);

        Label desc = new Label(auction.getSellerName() != null ? "Người bán: " + auction.getSellerName() : "");
        desc.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748b;");

        HBox priceRow = new HBox(6);
        priceRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label priceLbl = new Label("Giá hiện tại:");
        priceLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748b;");
        Label priceVal = new Label(auction.formatCurrentPrice());
        priceVal.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #16a34a;");
        priceRow.getChildren().addAll(priceLbl, priceVal);

        String timeStr = auction.formatTimeRemaining();
        boolean urgent = auction.getTimeRemainingRatio() > 0.6;
        Label bidLbl = new Label("📊 " + auction.getBidCount() + " lượt đấu");
        bidLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748b;");
        Label timerLbl = new Label("⏱ " + timeStr);
        timerLbl.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: "
                + (urgent ? "#dc2626;" : "#2563eb;"));

        HBox bottom = new HBox(8);
        bottom.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        bottom.getChildren().addAll(bidLbl,
                new javafx.scene.layout.Region() {{ HBox.setHgrow(this, javafx.scene.layout.Priority.ALWAYS); }},
                timerLbl);

        info.getChildren().addAll(name, desc, priceRow, bottom);
        card.getChildren().addAll(imgBox, info);
        return card;
    }

    private VBox buildAuctionCard(Auction auction) {
        VBox card = new VBox(4);
        card.getStyleClass().add("auction-card");
        card.setOnMouseClicked(e -> openBiddingRoom(auction));

        StackPane imgBox = new StackPane();
        imgBox.getStyleClass().add("card-img-box");
        imgBox.setMinHeight(64); imgBox.setMaxHeight(64);

        Label catBadge = new Label(auction.getCategoryLabel());
        catBadge.getStyleClass().addAll("card-cat-badge", auction.getCategoryStyle());
        StackPane.setAlignment(catBadge, javafx.geometry.Pos.TOP_LEFT);
        imgBox.getChildren().add(catBadge);

        Label name = new Label(auction.getItemName());
        name.getStyleClass().add("card-item-name");
        name.setMaxWidth(112);

        Label priceLbl = new Label("Giá hiện tại");
        priceLbl.getStyleClass().add("card-price-lbl");
        Label price = new Label(auction.formatCurrentPrice());
        price.getStyleClass().add("card-price");

        HBox timerRow = buildTimerBar(auction);

        card.getChildren().addAll(imgBox, name, priceLbl, price, timerRow);
        return card;
    }

    private HBox buildTimerBar(Auction auction) {
        HBox row = new HBox(4);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        double ratio = auction.getTimeRemainingRatio();
        boolean urgent = ratio > 0.6;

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

        StackPane av = new StackPane();
        av.getStyleClass().addAll("bid-avatar", bid.getCategoryAvStyle());
        Label avLbl = new Label(bid.getItemInitial());
        avLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
        av.getChildren().add(avLbl);

        VBox info = new VBox(2);
        HBox.setHgrow(info, Priority.ALWAYS);
        Label name = new Label(bid.getItemName());
        name.getStyleClass().add("bid-item-name");
        name.setMaxWidth(120);
        Label sub = new Label(bid.getSubtext());
        sub.getStyleClass().add("bid-item-sub");
        info.getChildren().addAll(name, sub);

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

    @FXML
    private void onFilterTab(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();

        boolean isCatChip    = clicked == chipElec || clicked == chipArt || clicked == chipVeh;
        boolean isStatusChip = clicked == chipRunning || clicked == chipOpen || clicked == chipFinished;

        if (isCatChip) {

            String newCat = clicked == chipElec ? "cat-elec"
                    : clicked == chipArt  ? "cat-art" : "cat-veh";
            if (activeCatFilter.equals(newCat)) {

                activeCatFilter = "all";
                clicked.getStyleClass().remove("filter-chip-ah-on");
            } else {

                activeCatFilter = newCat;

                for (Button b : new Button[]{chipElec, chipArt, chipVeh}) {
                    if (b != null) b.getStyleClass().remove("filter-chip-ah-on");
                }
                clicked.getStyleClass().add("filter-chip-ah-on");
            }
        } else if (isStatusChip) {

            String newStatus = clicked == chipRunning ? "live"
                    : clicked == chipOpen    ? "open" : "finished";
            if (activeStatusFilter.equals(newStatus)) {

                activeStatusFilter = "all";
                clicked.getStyleClass().remove("filter-chip-ah-on");
            } else {

                activeStatusFilter = newStatus;
                for (Button b : new Button[]{chipRunning, chipOpen, chipFinished}) {
                    if (b != null) b.getStyleClass().remove("filter-chip-ah-on");
                }
                clicked.getStyleClass().add("filter-chip-ah-on");
            }
        }

        boolean hasFilter = !activeCatFilter.equals("all") || !activeStatusFilter.equals("all")
                || !searchKeyword.isBlank();
        if (btnClearFilter != null) {
            btnClearFilter.setVisible(hasFilter);
            btnClearFilter.setManaged(hasFilter);
        }

        applyFilters();
    }

    private void applyFilters() {

        final String cat    = activeCatFilter;
        final String status = activeStatusFilter;
        final String kw     = searchKeyword;

        Task<List<Auction>> task = new Task<>() {
            @Override protected List<Auction> call() {

                return auctionService.getLiveAuctions(100).stream()

                        .filter(a -> cat.equals("all") || cat.equals(a.getCategoryFilterKey()))

                        .filter(a -> {
                            if (status.equals("all"))      return true;
                            if (status.equals("live"))     return a.isLive();
                            if (status.equals("open"))     return !a.isLive() && !a.isFinished();
                            if (status.equals("finished")) return a.isFinished();
                            return true;
                        })

                        .filter(a -> kw.isBlank()
                                || a.getItemName().toLowerCase().contains(kw)
                                || (a.getSellerName() != null && a.getSellerName().toLowerCase().contains(kw)))
                        .toList();
            }
        };
        task.setOnSucceeded(ev -> {
            List<Auction> result = task.getValue();
            javafx.application.Platform.runLater(() -> {
                renderAuctionCards(result);
                if (lblCountHint != null) lblCountHint.setText(result.size() + " phiên phù hợp");
            });
        });
        new Thread(task, "filter-auctions").start();
    }

    private void setActiveNav(VBox active) {

        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavHome()      { setActiveNav(navHome); }

    @FXML private void onNavAuction()   { setActiveNav(navAuction); navigateTo("/fxml/AuctionList.fxml"); }

    @FXML private void onNavMine()      { setActiveNav(navMine);    navigateTo("/fxml/MyBids.fxml"); }

    @FXML private void onNavProfile()   { setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }

    @FXML private void onNavAuctions()  { navigateTo("/fxml/Dashboard.fxml"); }

    @FXML private void onNavMyBids()    { navigateTo("/fxml/MyBids.fxml"); }

    @FXML private void onLogout() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Login.fxml"));
            Parent root = loader.load();
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 900, 620));
            stage.setMinWidth(900); stage.setMinHeight(620);
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    @FXML private void onSearch() {
        if (txtSearch != null) {

            searchKeyword = txtSearch.getText().trim().toLowerCase();
            boolean hasFilter = !activeCatFilter.equals("all") || !activeStatusFilter.equals("all")
                    || !searchKeyword.isBlank();
            if (btnClearFilter != null) { btnClearFilter.setVisible(hasFilter); btnClearFilter.setManaged(hasFilter); }
            applyFilters();
        } else {

            navigateTo("/fxml/AuctionList.fxml");
        }
    }

    @FXML private void onNotification() {
        if (shell != null) {
            shell.loadScreen("/fxml/Notifications.fxml");
        } else {

            int count = MainShellController.NOTIF_LIST.size();
            String msg = count == 0 ? "Chưa có thông báo nào" : "Bạn có " + count + " thông báo";
            new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.INFORMATION, msg,
                    javafx.scene.control.ButtonType.OK)
                    .show();
        }
    }

    @FXML private void onProfile()         { navigateTo("/fxml/Profile.fxml"); }

    @FXML private void onViewAllAuctions() { navigateTo("/fxml/AuctionList.fxml"); }

    @FXML private void onViewHistory()     { navigateTo("/fxml/MyBids.fxml"); }

    @FXML private void onMyWins()          {}

    @FXML private void onActiveBids()      {}

    @FXML private void onWatchlist()       {}

    @FXML
    private void onSortChange() {
        applyFilters();
    }

    @FXML
    private void onClearFilter() {
        activeCatFilter    = "all";
        activeStatusFilter = "all";
        searchKeyword      = "";
        if (txtSearch    != null) txtSearch.clear();
        if (btnClearFilter != null) { btnClearFilter.setVisible(false); btnClearFilter.setManaged(false); }

        for (Button b : new Button[]{chipElec, chipArt, chipVeh, chipRunning, chipOpen, chipFinished}) {
            if (b != null) b.getStyleClass().remove("filter-chip-ah-on");
        }

        if (chipRunning != null) chipRunning.getStyleClass().add("filter-chip-ah-on");
        if (chipOpen    != null) chipOpen.getStyleClass().add("filter-chip-ah-on");
        applyFilters();
    }

    private void openBiddingRoom(Auction auction) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/ItemDetail.fxml")
            );
            Parent root = loader.load();

            ItemDetailController ctrl = loader.getController();
            ctrl.setCurrentUser(currentUser);
            ctrl.setAuctionId(auction.getAuctionId(), (long) auction.getStartPrice());

            ItemDetailController.AuctionDetail detail = new ItemDetailController.AuctionDetail();
            detail.id          = auction.getAuctionId();
            detail.name        = auction.getItemName();
            detail.sellerName  = auction.getSellerName() != null ? auction.getSellerName() : "—";

            detail.sellerInitials = detail.sellerName.length() >= 2
                    ? detail.sellerName.substring(0, 2).toUpperCase() : "??";
            detail.category    = auction.getCategoryLabel();
            detail.description = auction.getItemDescription();

            if (detail.description == null || detail.description.isBlank()) {
                var dbAuction = auctionRepo.findById(auction.getAuctionId());
                if (dbAuction != null) {
                    var item = new com.bidvault.repository.ItemRepository().findById(dbAuction.getItemId());
                    if (item != null && item.getDescription() != null) {
                        detail.description = item.getDescription();
                    }
                }
            }

            detail.currentPrice  = (long) auction.getCurrentPriceRaw();
            detail.startPrice    = (long) auction.getStartPrice();
            detail.minIncrement  = UI.DEFAULT_MIN_INCREMENT;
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

            java.util.List<AuctionRepository.BidHistoryEntry> bids =
                    auctionRepo.findBidsByAuction(detail.id);
            String myUser2 = currentUser != null ? currentUser.getUsername() : "";
            for (AuctionRepository.BidHistoryEntry b : bids) {
                boolean isMine2 = b.username.equals(myUser2);
                detail.bidHistory.add(new ItemDetailController.BidEntry(
                        b.username, b.initials(),
                        b.formatTime(),
                        isMine2 ? UI.AVATAR_BG_MINE : UI.AVATAR_BG_OTHER,
                        isMine2 ? UI.AVATAR_FG_MINE : UI.AVATAR_FG_OTHER,
                        (long) b.amount,
                        detail.bidHistory.isEmpty()
                ));
            }

            ctrl.setAuction(detail);

            if (shell != null) {
                ctrl.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
            } else {

                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight()));
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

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
            Object ctrl = loader.getController();

            if (ctrl instanceof DashboardController dc) {
                dc.setCurrentUser(currentUser);
            }
            if (shell != null) {

                if (ctrl instanceof ShellAware sa) sa.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
                return;
            }

            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    private String getInitials(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return (parts[0].charAt(0) + "" + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    public void onClose() {
        if (clockTimer != null) clockTimer.cancel();
    }
}
