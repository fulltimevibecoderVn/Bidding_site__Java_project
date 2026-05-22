package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
import com.bidvault.controller.BiddingRoomController;
import com.bidvault.DATA.AuctionRepository;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.DATA.UserRepository;
import com.bidvault.ITEM_HIERACHY.ItemCategory;
import javafx.concurrent.Task;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import com.bidvault.USER_HIERACHY.UserRole;
import java.util.stream.Collectors;

public class AdminAuctionsController implements DashboardController {

    /* ══ FXML — old mobile layout ══ */
    @FXML private Label  lblClock;
    @FXML private Label  lblLive, lblLiveSub, lblToday, lblRevenue;
    @FXML private Label  lblTotal, lblFlagged, lblFlaggedSub;

    @FXML private Button tabAll, tabLive, tabOpen, tabFinished, tabFlagged, tabCanceled;
    @FXML private Button sortNew, sortEnd, sortPrice, sortBid, sortFlagged;

    @FXML private VBox   cardContainer, emptyState;
    @FXML private VBox   navDash, navUsers, navAuctions, navReports;

    @FXML private StackPane modalOverlay;
    @FXML private Label     lblModalTitle, lblModalSub;
    @FXML private Button    btnModalConfirm;

    /* ══ FXML — new desktop AdminPanel.fxml ══ */
    @FXML private Button tabOverview, tabUsers, tabAuctions;
    @FXML private VBox   paneUsers, paneAuctions;
    @FXML private javafx.scene.control.ScrollPane paneOverview;

    // Metric labels
    @FXML private Label lblTotalUsers, lblActiveAuctions, lblTotalRevenue, lblReportCount;
    @FXML private Label lblUserTrend, lblAuctionTrend, lblRevenueTrend;
    @FXML private Label lblRunningCount, lblOpenCount, lblFinishedCount, lblCanceledCount;

    // Activity feed
    @FXML private VBox recentActivityList;
    @FXML private BarChart<String, Number> activityChart;

    // User table
    @FXML private VBox userTableRows, emptyUsers;
    @FXML private javafx.scene.control.TextField txtUserSearch;
    @FXML private Button roleAll, roleBidder, roleSeller, roleAdmin;
    @FXML private Label  lblUserCount;

    // Auction table
    @FXML private VBox auctionTableRows, emptyAuctions;
    @FXML private javafx.scene.control.TextField txtAuctionSearch;
    @FXML private Button statusAll, statusRunning, statusOpen, statusFinished, statusCanceled;

    /* ══ State ══ */
    private User     currentUser;
    private String   activeFilter = "ALL";
    private String   activeSort   = "NEW";
    private Runnable pendingAction;
    private Timer    clockTimer;
    private String   searchKeyword = "";

    private final AuctionRepository auctionRepo = new AuctionRepository();
    private final ItemRepository    itemRepo    = new ItemRepository();
    private final UserRepository    userRepo    = new UserRepository();

    /* ══ AuctionRecord ══ */
    public enum UIAuctionStatus { RUNNING, OPEN, FINISHED, CANCELED }

    public static class AuctionRecord {
        public String id, name, sellerName, category;
        public String currentPrice, startPrice, timerLabel, startDate;
        public String winner, winnerBid, paymentStatus;
        public long   priceValue;
        public double timerRatio;
        public int    bidCount, viewers, watchers, reportCount;
        public UIAuctionStatus status;

        public AuctionRecord(String id, String name, String sellerName, String category,
                             String currentPrice, long priceValue, String startPrice,
                             String timerLabel, double timerRatio,
                             int bidCount, int viewers, int watchers, int reportCount,
                             UIAuctionStatus status, String startDate,
                             String winner, String winnerBid, String paymentStatus) {
            this.id = id; this.name = name; this.sellerName = sellerName;
            this.category = category; this.currentPrice = currentPrice;
            this.priceValue = priceValue; this.startPrice = startPrice;
            this.timerLabel = timerLabel; this.timerRatio = timerRatio;
            this.bidCount = bidCount; this.viewers = viewers;
            this.watchers = watchers; this.reportCount = reportCount;
            this.status = status; this.startDate = startDate;
            this.winner = winner; this.winnerBid = winnerBid;
            this.paymentStatus = paymentStatus;
        }

        public boolean isFlagged() { return reportCount > 0; }
    }

    private List<AuctionRecord> allAuctions = new ArrayList<>();
    private List<com.bidvault.USER_HIERACHY.User> allUserList = new ArrayList<>();
    private String activeUserRole    = "ALL";
    private String activeAuctionStatus = "ALL";

    /* ══ DashboardController ══ */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadData();
    }

    @FXML
    public void initialize() {
        if (lblClock != null) {
            updateClock();
            startClock();
        }
    }

    @FXML private void onReload() { loadData(); }

    /* ══ Tab switch (new desktop layout) ══ */
    @FXML private void onTabSwitch(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        boolean isOverview  = clicked == tabOverview;
        boolean isUsers     = clicked == tabUsers;
        boolean isAuctions  = clicked == tabAuctions;

        if (paneOverview != null) { paneOverview.setVisible(isOverview);  paneOverview.setManaged(isOverview); }
        if (paneUsers    != null) { paneUsers.setVisible(isUsers);        paneUsers.setManaged(isUsers); }
        if (paneAuctions != null) { paneAuctions.setVisible(isAuctions);  paneAuctions.setManaged(isAuctions); }

        for (Button b : new Button[]{tabOverview, tabUsers, tabAuctions}) {
            if (b == null) continue;
            b.getStyleClass().removeAll("screen-tab-active");
        }
        clicked.getStyleClass().add("screen-tab-active");
    }

    @FXML private void onUserSearch() { renderDesktopUserTable(); }

    @FXML private void onRoleFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{roleAll, roleBidder, roleSeller, roleAdmin}) {
            if (b != null) b.getStyleClass().remove("screen-tab-active");
        }
        clicked.getStyleClass().add("screen-tab-active");
        if      (clicked == roleBidder) activeUserRole = "BIDDER";
        else if (clicked == roleSeller) activeUserRole = "SELLER";
        else if (clicked == roleAdmin)  activeUserRole = "ADMIN";
        else                            activeUserRole = "ALL";
        renderDesktopUserTable();
    }

    @FXML private void onAuctionSearch() { renderDesktopAuctionTable(); }

    @FXML private void onStatusFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{statusAll, statusRunning, statusOpen, statusFinished, statusCanceled}) {
            if (b != null) b.getStyleClass().remove("screen-tab-active");
        }
        clicked.getStyleClass().add("screen-tab-active");
        if      (clicked == statusRunning)  activeAuctionStatus = "RUNNING";
        else if (clicked == statusOpen)     activeAuctionStatus = "OPEN";
        else if (clicked == statusFinished) activeAuctionStatus = "FINISHED";
        else if (clicked == statusCanceled) activeAuctionStatus = "CANCELED";
        else                                activeAuctionStatus = "ALL";
        renderDesktopAuctionTable();
    }

    /* ══ Desktop render — User table ══ */
    private void renderDesktopUserTable() {
        if (userTableRows == null) return;
        String kw = txtUserSearch != null ? txtUserSearch.getText().trim().toLowerCase() : "";
        List<com.bidvault.USER_HIERACHY.User> filtered = allUserList.stream()
                .filter(u -> {
                    if (!activeUserRole.equals("ALL")) {
                        try { if (!u.getRole().name().equals(activeUserRole)) return false; }
                        catch (Exception ignored) {}
                    }
                    if (!kw.isBlank()) {
                        String un = u.getUsername() != null ? u.getUsername().toLowerCase() : "";
                        String fn = u.getFullName()  != null ? u.getFullName().toLowerCase()  : "";
                        String em = u.getEmail()     != null ? u.getEmail().toLowerCase()     : "";
                        if (!un.contains(kw) && !fn.contains(kw) && !em.contains(kw)) return false;
                    }
                    return true;
                }).toList();

        userTableRows.getChildren().clear();
        if (lblUserCount != null) lblUserCount.setText(filtered.size() + " người dùng");
        if (emptyUsers != null) { emptyUsers.setVisible(filtered.isEmpty()); emptyUsers.setManaged(filtered.isEmpty()); }

        for (com.bidvault.USER_HIERACHY.User u : filtered) {
            userTableRows.getChildren().add(buildDesktopUserRow(u));
        }
    }

    private javafx.scene.layout.HBox buildDesktopUserRow(com.bidvault.USER_HIERACHY.User u) {
        javafx.scene.layout.HBox row = new javafx.scene.layout.HBox(12);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        row.getStyleClass().add("table-row");
        row.setPadding(new javafx.geometry.Insets(10, 16, 10, 16));

        // Avatar
        javafx.scene.layout.StackPane avatar = new javafx.scene.layout.StackPane();
        avatar.setMinSize(36, 36); avatar.setMaxSize(36, 36);
        avatar.getStyleClass().add("av-sm");
        String name = u.getFullName() != null && !u.getFullName().isBlank()
                ? u.getFullName() : u.getUsername();
        Label init = new Label(name.substring(0, Math.min(2, name.length())).toUpperCase());
        init.getStyleClass().add("av-lbl-sm");
        avatar.getChildren().add(init);

        // Info
        javafx.scene.layout.VBox info = new javafx.scene.layout.VBox(2);
        javafx.scene.layout.HBox.setHgrow(info, javafx.scene.layout.Priority.ALWAYS);
        Label lblName = new Label(name); lblName.getStyleClass().add("row-name");
        Label lblMeta = new Label("@" + u.getUsername()
                + (u.getEmail() != null ? "  ·  " + u.getEmail() : ""));
        lblMeta.getStyleClass().add("row-meta");
        info.getChildren().addAll(lblName, lblMeta);

        // Role badge
        String roleTxt = switch (u.getRole()) {
            case BIDDER -> "Bidder"; case SELLER -> "Seller"; case ADMIN -> "Admin";
        };
        String roleStyle = switch (u.getRole()) {
            case BIDDER -> "role-bidder"; case SELLER -> "role-seller"; case ADMIN -> "role-admin";
        };
        Label rolePill = new Label(roleTxt);
        rolePill.getStyleClass().addAll("role-pill", roleStyle);

        // Status
        Label status = new Label(u.isBanned() ? "Bị khóa" : "Hoạt động");
        status.getStyleClass().add(u.isBanned() ? "status-banned" : "status-active");

        row.getChildren().addAll(avatar, info, rolePill, status);
        return row;
    }

    /* ══ Desktop render — Auction table ══ */
    private void renderDesktopAuctionTable() {
        if (auctionTableRows == null) return;
        String kw = txtAuctionSearch != null ? txtAuctionSearch.getText().trim().toLowerCase() : "";
        List<AuctionRecord> filtered = allAuctions.stream()
                .filter(a -> {
                    if (!activeAuctionStatus.equals("ALL") && !a.status.name().equals(activeAuctionStatus)) return false;
                    if (!kw.isBlank()) {
                        String n  = a.name       != null ? a.name.toLowerCase()       : "";
                        String sn = a.sellerName != null ? a.sellerName.toLowerCase() : "";
                        String id = a.id         != null ? a.id.toLowerCase()         : "";
                        if (!n.contains(kw) && !sn.contains(kw) && !id.contains(kw)) return false;
                    }
                    return true;
                }).toList();

        auctionTableRows.getChildren().clear();
        if (emptyAuctions != null) { emptyAuctions.setVisible(filtered.isEmpty()); emptyAuctions.setManaged(filtered.isEmpty()); }

        for (AuctionRecord a : filtered) {
            auctionTableRows.getChildren().add(buildDesktopAuctionRow(a));
        }
    }

    private javafx.scene.layout.HBox buildDesktopAuctionRow(AuctionRecord a) {
        javafx.scene.layout.HBox row = new javafx.scene.layout.HBox(12);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        row.getStyleClass().add("table-row");
        row.setPadding(new javafx.geometry.Insets(10, 16, 10, 16));

        // Category badge
        Label cat = new Label(catLabel(a.category));
        cat.getStyleClass().addAll("cat-badge", catStyle(a.category));

        // Info
        javafx.scene.layout.VBox info = new javafx.scene.layout.VBox(2);
        javafx.scene.layout.HBox.setHgrow(info, javafx.scene.layout.Priority.ALWAYS);
        Label lblName = new Label(a.name); lblName.getStyleClass().add("row-name");
        Label lblMeta = new Label("Seller: " + a.sellerName + "  ·  " + a.bidCount + " bid");
        lblMeta.getStyleClass().add("row-meta");
        info.getChildren().addAll(lblName, lblMeta);

        // Price
        Label price = new Label(a.currentPrice); price.getStyleClass().add("row-price");

        // Status
        Label statusPill = new Label(statusText(a.status));
        statusPill.getStyleClass().addAll("status-pill", statusStyle(a.status));

        row.getChildren().addAll(cat, info, price, statusPill);
        return row;
    }

    /* ══ Load data ══ */
    private void loadData() {
        Task<List<AuctionRecord>> task = new Task<>() {
            @Override
            protected List<AuctionRecord> call() {
                List<AuctionRecord> result = new ArrayList<>();
                List<com.bidvault.AUCTION_CORE.Auction> auctions = auctionRepo.findAll();

                for (com.bidvault.AUCTION_CORE.Auction a : auctions) {
                    com.bidvault.ITEM_HIERACHY.Item item = itemRepo.findById(a.getItemId());
                    if (item == null) continue;

                    String cat = "elec";
                    if (item.getCategory() == ItemCategory.ART)     cat = "art";
                    else if (item.getCategory() == ItemCategory.VEHICLE) cat = "veh";

                    String timerLabel = "";
                    double timerRatio = 0;
                    if (a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.RUNNING && a.getEndTime() != null) {
                        java.time.Duration rem = java.time.Duration.between(
                                java.time.LocalDateTime.now(), a.getEndTime());
                        if (!rem.isNegative()) {
                            long h = rem.toHours(), m = rem.toMinutesPart();
                            timerLabel = h > 0 ? h + "g " + m + "p" : m + "p";
                            timerRatio = Math.max(0, Math.min(1, 1.0 - rem.toSeconds() / (24.0 * 3600)));
                        } else { timerLabel = "Kết thúc"; timerRatio = 1.0; }
                    }

                    UIAuctionStatus uiStatus = switch (a.getStatus()) {
                        case RUNNING  -> UIAuctionStatus.RUNNING;
                        case OPEN     -> UIAuctionStatus.OPEN;
                        case FINISHED, PAID -> UIAuctionStatus.FINISHED;
                        case CANCELED -> UIAuctionStatus.CANCELED;
                    };

                    java.text.DecimalFormat fmt = new java.text.DecimalFormat("#,###");
                    String currentPriceFmt = fmt.format((long) a.getCurrentPrice()) + "đ";
                    String startPriceFmt  = fmt.format((long) item.getStartPrice()) + "đ";

                    String winner = null, winnerBid = null, payStatus = null;
                    if (uiStatus == UIAuctionStatus.FINISHED && a.getCurrentWinnerId() != null) {
                        com.bidvault.USER_HIERACHY.User w = userRepo.findById(a.getCurrentWinnerId());
                        winner    = w != null ? w.getUsername() : a.getCurrentWinnerId();
                        winnerBid = currentPriceFmt;
                        payStatus = "Chờ xác nhận";
                    }

                    com.bidvault.USER_HIERACHY.User seller = userRepo.findById(item.getSellerId());
                    String sellerName = seller != null ? seller.getUsername() : item.getSellerId();
                    int bidCount = a.getBidHistory().size();

                    result.add(new AuctionRecord(
                            a.getId(), item.getName(), sellerName, cat,
                            currentPriceFmt, (long) a.getCurrentPrice(), startPriceFmt,
                            timerLabel, timerRatio,
                            bidCount, 0, 0, 0, uiStatus,
                            a.getEndTime() != null ? a.getEndTime().toString() : "—",
                            winner, winnerBid, payStatus
                    ));
                }
                return result;
            }
        };

        task.setOnSucceeded(e -> {
            allAuctions = task.getValue();
            if (lblLive != null) refreshStats();
            if (cardContainer != null) renderList();
            refreshDesktopMetrics();
            // Load danh sách user cho desktop table
            new Thread(() -> {
                List<com.bidvault.USER_HIERACHY.User> users = userRepo.findAll();
                javafx.application.Platform.runLater(() -> {
                    allUserList = users;
                    renderDesktopUserTable();
                    renderDesktopAuctionTable();
                });
            }, "admin-load-users").start();
        });
        task.setOnFailed(e -> System.err.println("[AdminAuctions] loadData error: "
                + task.getException().getMessage()));
        new Thread(task, "admin-load").start();
    }

    /* ══ Desktop metrics ══ */
    private void refreshDesktopMetrics() {
        if (lblTotalUsers == null) return;
        Platform.runLater(() -> {
            long running  = allAuctions.stream().filter(a -> a.status == UIAuctionStatus.RUNNING).count();
            long finished = allAuctions.stream().filter(a -> a.status == UIAuctionStatus.FINISHED).count();
            long open     = allAuctions.stream().filter(a -> a.status == UIAuctionStatus.OPEN).count();
            long canceled = allAuctions.stream().filter(a -> a.status == UIAuctionStatus.CANCELED).count();

            try { lblTotalUsers.setText(String.valueOf(userRepo.findAll().size())); } catch (Exception ignored) {}
            if (lblActiveAuctions != null) lblActiveAuctions.setText(String.valueOf(running));
            if (lblRunningCount   != null) lblRunningCount.setText(String.valueOf(running));
            if (lblOpenCount      != null) lblOpenCount.setText(String.valueOf(open));
            if (lblFinishedCount  != null) lblFinishedCount.setText(String.valueOf(finished));
            if (lblCanceledCount  != null) lblCanceledCount.setText(String.valueOf(canceled));
            if (lblReportCount    != null) lblReportCount.setText("0");
            if (lblTotalRevenue   != null) lblTotalRevenue.setText(String.valueOf(allAuctions.size()) + " phiên");
        });
    }

    /* ══ Clock ══ */
    private void updateClock() {
        if (lblClock != null)
            lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }
    private void startClock() {
        clockTimer = new Timer(true);
        clockTimer.scheduleAtFixedRate(new TimerTask() {
            @Override public void run() { Platform.runLater(() -> updateClock()); }
        }, 60_000, 60_000);
    }

    /* ══ Stats (mobile) ══ */
    private void refreshStats() {
        long live    = allAuctions.stream().filter(a -> a.status == UIAuctionStatus.RUNNING).count();
        long today   = allAuctions.stream().filter(a -> a.status == UIAuctionStatus.FINISHED).count();
        long total   = allAuctions.size();
        long flagged = allAuctions.stream().filter(AuctionRecord::isFlagged).count();

        if (lblLive    != null) lblLive.setText(String.valueOf(live));
        if (lblLiveSub != null) lblLiveSub.setText("▲ +" + (live / 2) + " giờ qua");
        if (lblToday   != null) lblToday.setText(String.valueOf(today));
        if (lblRevenue != null) lblRevenue.setText(today > 0 ? "340M doanh thu" : "");
        if (lblTotal   != null) lblTotal.setText(String.valueOf(total));
        if (lblFlagged != null) lblFlagged.setText(String.valueOf(flagged));
    }

    /* ══ Filter (mobile) ══ */
    @FXML private void onFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{tabAll, tabLive, tabOpen, tabFinished, tabFlagged, tabCanceled}) {
            if (b != null) b.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabLive)     activeFilter = "RUNNING";
        else if (clicked == tabOpen)     activeFilter = "OPEN";
        else if (clicked == tabFinished) activeFilter = "FINISHED";
        else if (clicked == tabFlagged)  activeFilter = "FLAGGED";
        else if (clicked == tabCanceled) activeFilter = "CANCELED";
        else                             activeFilter = "ALL";

        renderList();
    }

    @FXML private void onSort(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{sortNew, sortEnd, sortPrice, sortBid, sortFlagged}) {
            if (b != null) b.getStyleClass().remove("sort-on");
        }
        clicked.getStyleClass().add("sort-on");

        if      (clicked == sortEnd)     activeSort = "END";
        else if (clicked == sortPrice)   activeSort = "PRICE";
        else if (clicked == sortBid)     activeSort = "BID";
        else if (clicked == sortFlagged) activeSort = "FLAGGED";
        else                             activeSort = "NEW";

        renderList();
    }

    /* ══ Render list (mobile) ══ */
    private void renderList() {
        if (cardContainer == null) return;
        List<AuctionRecord> filtered = allAuctions.stream()
                .filter(a -> switch (activeFilter) {
                    case "RUNNING"  -> a.status == UIAuctionStatus.RUNNING;
                    case "OPEN"     -> a.status == UIAuctionStatus.OPEN;
                    case "FINISHED" -> a.status == UIAuctionStatus.FINISHED;
                    case "FLAGGED"  -> a.isFlagged();
                    case "CANCELED" -> a.status == UIAuctionStatus.CANCELED;
                    default         -> true;
                })
                .filter(a -> searchKeyword.isBlank()
                        || a.name.toLowerCase().contains(searchKeyword)
                        || a.sellerName.toLowerCase().contains(searchKeyword)
                        || a.id.toLowerCase().contains(searchKeyword))
                .sorted(switch (activeSort) {
                    case "END"     -> Comparator.comparingDouble((AuctionRecord x) -> -x.timerRatio);
                    case "PRICE"   -> Comparator.comparingLong((AuctionRecord x)  -> -x.priceValue);
                    case "BID"     -> Comparator.comparingInt((AuctionRecord x)   -> -x.bidCount);
                    case "FLAGGED" -> Comparator.comparingInt((AuctionRecord x)   -> -x.reportCount);
                    default        -> Comparator.comparingInt(x -> allAuctions.indexOf(x));
                })
                .collect(Collectors.toList());

        cardContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        if (emptyState != null) { emptyState.setVisible(empty); emptyState.setManaged(empty); }
        for (AuctionRecord a : filtered) cardContainer.getChildren().add(buildCard(a));
    }

    /* ══ Build card (mobile) ══ */
    private VBox buildCard(AuctionRecord auction) {
        VBox card = new VBox(0);
        card.getStyleClass().add("auction-card");
        if (auction.isFlagged()) card.getStyleClass().add("auction-card-flagged");

        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.TOP_LEFT);

        StackPane thumb = new StackPane();
        thumb.getStyleClass().add("thumb-box");
        Label catBadge = new Label(catLabel(auction.category));
        catBadge.getStyleClass().addAll("cat-badge", catStyle(auction.category));
        thumb.setAlignment(Pos.BOTTOM_LEFT);
        thumb.getChildren().add(catBadge);

        VBox info = new VBox(3);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMinWidth(0);

        Label name = new Label(auction.name);
        name.getStyleClass().add("item-name");
        name.setMaxWidth(Double.MAX_VALUE);

        Label seller = new Label("Người bán: " + auction.sellerName + " · #" + auction.id);
        seller.getStyleClass().add("item-seller");

        HBox priceRow = new HBox(4);
        priceRow.setAlignment(Pos.BASELINE_LEFT);
        Label pLbl = new Label(priceLblText(auction)); pLbl.getStyleClass().add("price-lbl");
        Label pVal = new Label(auction.currentPrice);  pVal.getStyleClass().add("price-val");
        priceRow.getChildren().addAll(pLbl, pVal);

        Label bidInfo = new Label(bidInfoText(auction));
        bidInfo.getStyleClass().add("bid-info");
        info.getChildren().addAll(name, seller, priceRow, bidInfo);

        VBox right = new VBox(5);
        right.setAlignment(Pos.TOP_RIGHT);
        Label statusPill = new Label(statusText(auction.status));
        statusPill.getStyleClass().addAll("status-pill", statusStyle(auction.status));
        Label chevron = new Label("▾");
        chevron.getStyleClass().add("chevron");
        right.getChildren().addAll(statusPill, chevron);

        topRow.getChildren().addAll(thumb, info, right);
        card.getChildren().add(topRow);

        if (!auction.timerLabel.isBlank()) card.getChildren().add(buildTimerBar(auction));
        card.getChildren().add(buildMetaRow(auction));

        VBox expSection = buildDetailSection(auction, card);
        expSection.setVisible(false);
        expSection.setManaged(false);
        card.getChildren().add(expSection);

        card.setOnMouseClicked(e -> {
            boolean showing = expSection.isVisible();
            expSection.setVisible(!showing);
            expSection.setManaged(!showing);
            chevron.setText(showing ? "▾" : "▴");
        });
        return card;
    }

    private VBox buildTimerBar(AuctionRecord a) {
        VBox section = new VBox(3);
        section.getStyleClass().add("timer-section");
        HBox top = new HBox();
        top.setAlignment(Pos.CENTER_LEFT);
        String keyTxt = a.status == UIAuctionStatus.OPEN ? "Bắt đầu sau" : "Kết thúc sau";
        Label key = new Label(keyTxt); key.getStyleClass().add("timer-key");
        Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
        Label val = new Label(a.timerLabel); val.getStyleClass().add("timer-val");
        top.getChildren().addAll(key, sp, val);
        HBox track = new HBox();
        track.getStyleClass().add("timer-track");
        HBox fill = new HBox();
        String fillStyle = a.timerRatio > 0.7 ? "tf-red" : a.timerRatio > 0.4 ? "tf-amber" : "tf-green";
        fill.getStyleClass().add(fillStyle);
        fill.setMinWidth(0);
        fill.setPrefWidth(340 * a.timerRatio);
        track.getChildren().add(fill);
        section.getChildren().addAll(top, track);
        return section;
    }

    private HBox buildMetaRow(AuctionRecord a) {
        HBox row = new HBox(8);
        row.getStyleClass().add("meta-row");
        row.setAlignment(Pos.CENTER_LEFT);
        if (a.status == UIAuctionStatus.FINISHED && a.winner != null) {
            Label w = new Label("✓ Người thắng: " + a.winner); w.getStyleClass().add("meta-val-ok");
            Label p = new Label("• " + (a.paymentStatus != null ? a.paymentStatus : "")); p.getStyleClass().add("meta-val-amb");
            row.getChildren().addAll(w, p);
        } else {
            if (a.bidCount > 0) { Label b = new Label("⟳ " + a.bidCount + " bid"); b.getStyleClass().add("meta-val"); row.getChildren().add(b); }
            if (a.isFlagged()) { Label f = new Label("⚑ " + a.reportCount + " báo cáo"); f.getStyleClass().add("flag-badge"); row.getChildren().add(f); }
        }
        return row;
    }

    private VBox buildDetailSection(AuctionRecord a, VBox card) {
        VBox section = new VBox(0);
        section.getStyleClass().add("detail-section");
        addRow(section, "Auction ID", "#" + a.id, "detail-val", false);
        addRow(section, "Người bán", a.sellerName, "detail-val", false);
        addRow(section, "Giá khởi điểm", a.startPrice, "detail-val", false);
        addRow(section, "Bắt đầu", a.startDate, "detail-val", true);
        section.getChildren().add(buildActionRow(a, card));
        return section;
    }

    private void addRow(VBox parent, String key, String value, String valStyle, boolean isLast) {
        HBox row = new HBox();
        row.getStyleClass().add(isLast ? "detail-row-last" : "detail-row");
        row.setAlignment(Pos.CENTER_LEFT);
        Label k = new Label(key); k.getStyleClass().add("detail-key");
        Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
        Label v = new Label(value != null ? value : "—"); v.getStyleClass().add(valStyle);
        row.getChildren().addAll(k, sp, v);
        parent.getChildren().add(row);
    }

    private HBox buildActionRow(AuctionRecord a, VBox card) {
        HBox row = new HBox(6);
        row.getStyleClass().add("action-row");
        Button btnView = actBtn("Xem chi tiết", "ab-view");
        btnView.setOnAction(e -> { e.consume(); navigateTo("/fxml/BiddingRoom.fxml"); });

        switch (a.status) {
            case RUNNING -> {
                Button btnStop = actBtn("Dừng phiên", "ab-stop");
                HBox.setHgrow(btnView, Priority.ALWAYS); HBox.setHgrow(btnStop, Priority.ALWAYS);
                btnStop.setOnAction(e -> { e.consume(); doStop(a); });
                row.getChildren().addAll(btnView, btnStop);
            }
            case OPEN -> {
                Button btnCancel = actBtn("Hủy phiên", "ab-stop");
                HBox.setHgrow(btnView, Priority.ALWAYS); HBox.setHgrow(btnCancel, Priority.ALWAYS);
                btnCancel.setOnAction(e -> { e.consume(); doCancel(a); });
                row.getChildren().addAll(btnView, btnCancel);
            }
            default -> {
                HBox.setHgrow(btnView, Priority.ALWAYS);
                row.getChildren().add(btnView);
            }
        }
        return row;
    }

    private Button actBtn(String text, String style) {
        Button b = new Button(text);
        b.getStyleClass().addAll("act-btn", style);
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    private void doStop(AuctionRecord a) {
        Task<Void> t = new Task<>() {
            @Override protected Void call() {
                com.bidvault.AUCTION_CORE.Auction auction = auctionRepo.findById(a.id);
                if (auction != null) { auction.cancel(); auctionRepo.update(auction); }
                return null;
            }
        };
        t.setOnSucceeded(e -> loadData());
        new Thread(t).start();
    }

    private void doCancel(AuctionRecord a) { doStop(a); }

    private void doDelete(AuctionRecord a) {
        Task<Void> t = new Task<>() {
            @Override protected Void call() { auctionRepo.delete(a.id); return null; }
        };
        t.setOnSucceeded(e -> loadData());
        new Thread(t).start();
    }

    /* ══ Modal ══ */
    @FXML private void onModalConfirm() {
        if (modalOverlay != null) { modalOverlay.setVisible(false); modalOverlay.setManaged(false); }
        if (pendingAction != null) { pendingAction.run(); pendingAction = null; }
    }
    @FXML private void onModalCancel() {
        if (modalOverlay != null) { modalOverlay.setVisible(false); modalOverlay.setManaged(false); }
    }
    @FXML private void onOverlayClick(MouseEvent e) {
        if (e.getTarget() == modalOverlay) onModalCancel();
    }

    /* ══ Navigation ══ */
    @FXML private void onSearch() { renderList(); }
    @FXML private void onToggleSort() {}
    @FXML private void onNavProfile()  { navigateTo("/fxml/Profile.fxml"); }
    @FXML private void onNavDash()     { navigateTo("/fxml/UserManagement.fxml"); }
    @FXML private void onNavUsers()    { navigateTo("/fxml/UserManagement.fxml"); }
    @FXML private void onNavAuctions() {}
    @FXML private void onNavReports()  {}

    private void navigateTo(String path) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null)
                dc.setCurrentUser(currentUser);
            Stage stage = (Stage) (lblClock != null
                    ? lblClock.getScene().getWindow()
                    : recentActivityList.getScene().getWindow());
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /* ══ Helpers ══ */
    private String catLabel(String cat) {
        return switch (cat) { case "elec" -> "Điện tử"; case "art" -> "Nghệ thuật"; case "veh" -> "Xe"; default -> cat; };
    }
    private String catStyle(String cat) {
        return switch (cat) { case "elec" -> "cat-elec"; case "art" -> "cat-art"; case "veh" -> "cat-veh"; default -> "cat-elec"; };
    }
    private String statusText(UIAuctionStatus s) {
        return switch (s) { case RUNNING -> "● Live"; case OPEN -> "Sắp mở"; case FINISHED -> "Đã bán"; case CANCELED -> "Đã hủy"; };
    }
    private String statusStyle(UIAuctionStatus s) {
        return switch (s) { case RUNNING -> "sp-run"; case OPEN -> "sp-open"; case FINISHED -> "sp-fin"; case CANCELED -> "sp-can"; };
    }
    private String priceLblText(AuctionRecord a) {
        return switch (a.status) { case RUNNING -> "Hiện tại"; case OPEN -> "Khởi điểm"; case FINISHED -> "Giá bán"; case CANCELED -> "Giá cuối"; };
    }
    private String bidInfoText(AuctionRecord a) {
        if (a.status == UIAuctionStatus.OPEN) return "Bắt đầu: " + a.startDate;
        if (a.bidCount > 0) return a.bidCount + " lượt bid";
        return "Chưa có bid";
    }

    public void onClose() { if (clockTimer != null) clockTimer.cancel(); }
}