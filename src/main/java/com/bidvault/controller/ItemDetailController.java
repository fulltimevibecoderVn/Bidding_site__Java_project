package com.bidvault.controller;


import com.bidvault.domain.user.User;
import com.bidvault.util.UI;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.text.NumberFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import com.bidvault.networking.ServerClient;
import javafx.concurrent.Task;

public class ItemDetailController implements DashboardController, ShellAware {

    public enum AuctionState {

        LIVE,

        OPEN,

        ENDED
    }

    public static class BidEntry {

        public String username;

        public String initials;

        public String timeAgo;

        public String avatarBg;

        public String avatarColor;

        public long   amount;

        public boolean isLeading;

        public BidEntry(String username, String initials, String timeAgo,
                        String avatarBg, String avatarColor,
                        long amount, boolean isLeading) {
            this.username = username; this.initials = initials;
            this.timeAgo = timeAgo; this.avatarBg = avatarBg;
            this.avatarColor = avatarColor; this.amount = amount;
            this.isLeading = isLeading;
        }
    }

    public static class AuctionDetail {

        public String id;

        public String name;

        public String sellerName;

        public String sellerInitials;

        public String sellerId;

        public String category;

        public String description;

        public String condition;

        public String origin;

        public java.time.LocalDate postedDate;

        public double sellerRating;

        public long   currentPrice;

        public long   startPrice;

        public long   minIncrement;

        public int    bidCount;

        public long   secondsRemaining;

        public AuctionState state;

        public String winner;

        public List<BidEntry>          bidHistory   = new ArrayList<>();

        public List<long[]>            priceHistory = new ArrayList<>();

        public Map<String, String>     specs        = new LinkedHashMap<>();
    }

    @FXML private Label  lblClock;

    @FXML private Label  lblHeroIcon;

    @FXML private Label  lblCategory;

    @FXML private HBox   dotRow;

    @FXML private Label  lblItemName;

    @FXML private Label  lblItemId;

    @FXML private Label  lblSellerInitial;

    @FXML private Label  lblSellerName;

    @FXML private Label  lblPriceLabel;

    @FXML private Label  lblPrice;

    @FXML private Label  lblStartPrice;

    @FXML private Label  lblBidCount;

    @FXML private Label  lblTimerKey;

    @FXML private Label  lblHours;

    @FXML private Label  lblMins;

    @FXML private Label  lblSecs;

    @FXML private ProgressBar timerBar;

    @FXML private LineChart<String, Number> priceChart;

    @FXML private CategoryAxis xAxis;

    @FXML private NumberAxis   yAxis;

    @FXML private Button       rangeAll;

    @FXML private Button       range1h;

    @FXML private Button       range30m;

    @FXML private VBox bidHistoryList;

    @FXML private Label lblDescription;

    @FXML private VBox  descContentBox;

    @FXML private Button btnToggleDesc;

    @FXML private GridPane specsGrid;

    @FXML private Label  lblStatusBadge;

    @FXML private Label  lblItemEmoji;

    @FXML private Label  lblCurrentPrice;

    @FXML private Label  lblPriceBase;

    @FXML private Label  lblStartTime;

    @FXML private Label  lblEndTime;

    @FXML private Label  lblAuctionId;

    @FXML private Label  lblNoBids;

    @FXML private VBox   recentBidsList;

    @FXML private Button btnBidNow;

    @FXML private Button btnNotAvail;

    @FXML private Button  btnWatch;

    @FXML private Button  btnAutoBid;

    @FXML private Button  btnPlaceBid;

    @FXML private Label   lblWatchIcon;

    @FXML private Label   lblBidInputPh;

    @FXML private Label   lblMinBid;

    @FXML private StackPane bidOverlay;

    @FXML private Label     lblSheetCurrent;

    @FXML private Label     lblBidError;

    @FXML private TextField txtBidAmount;

    @FXML private Button    qBtn1;

    @FXML private Button    qBtn2;

    @FXML private Button    qBtn3;

    @FXML private Button    btnConfirmBid;

    private User          currentUser;

    private MainShellController shell;

    private AuctionDetail auction;

    private boolean       watching    = false;

    private boolean       autoBidOn   = false;

    private Timeline      countdownTimer;

    private long          secondsLeft;

    private String        auctionId   = null;

    private long          auctionStartPrice = 0;

    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    public void setAuctionId(String id, long startPrice) {
        this.auctionId = id;
        this.auctionStartPrice = startPrice;
    }

    public void setAuction(AuctionDetail data) {
        this.auction = data;
        Platform.runLater(this::populateUI);
    }

    @FXML
    public void initialize() {
        updateClock();
        setupChart();
    }

    @FXML
    private void onReload() {
        if (currentUser != null) setCurrentUser(currentUser);
    }

    private void updateClock() {
        if (lblClock != null) lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    private void loadStubData() {
        AuctionDetail d = new AuctionDetail();
        d.id           = "AUC-2024-001";
        d.name         = "MacBook Pro M3 14\" 512GB Space Black — Like New";
        d.sellerName   = "tech_store_vn";
        d.sellerInitials = "TS";
        d.sellerRating = 4.9;
        d.category     = "Điện tử";
        d.description  = "MacBook Pro 14\" chip M3, RAM 16GB, SSD 512GB màu Space Black. "
                + "Mua tháng 3/2024, còn bảo hành Apple Care đến 3/2026. "
                + "Máy 99%, không trầy xước, đầy đủ phụ kiện gốc.";
        d.condition    = "Như mới 99%";
        d.origin       = "Chính hãng Apple";
        d.postedDate   = java.time.LocalDate.now().minusDays(2);
        d.currentPrice = 32_500_000L;
        d.startPrice   = 25_000_000L;
        d.minIncrement = 500_000L;
        d.bidCount     = 47;
        d.secondsRemaining = 1122L;
        d.state        = AuctionState.LIVE;

        d.specs.put("CPU",       "Apple M3");
        d.specs.put("RAM",       "16 GB");
        d.specs.put("SSD",       "512 GB");
        d.specs.put("Màn hình",  "14\" Liquid Retina");
        d.specs.put("Tình trạng","99% Like new");
        d.specs.put("Bảo hành",  "đến 3/2026");

        d.bidHistory.add(new BidEntry("bidder_hn","BH","2p trước",UI.AVATAR_BG_OTHER,UI.AVATAR_FG_OTHER,32_500_000L,true));
        d.bidHistory.add(new BidEntry("nguyen_a", "NA","8p trước",UI.AVATAR_BG_OTHER,UI.AVATAR_FG_OTHER,31_000_000L,false));
        d.bidHistory.add(new BidEntry("tran_minh","TM","15p trước",UI.AVATAR_BG_OTHER,UI.AVATAR_FG_OTHER,29_500_000L,false));

        long[] prices = {25,25,26,26,27,28,28,29,29,30,31,31,32,32,33};
        for (int i = 0; i < prices.length; i++) {
            d.priceHistory.add(new long[]{i, prices[i] * 1_000_000L});
        }

        auction = d;
        populateUI();
    }

    private void populateUI() {
        if (auction == null) return;

        if (lblHeroIcon  != null) lblHeroIcon.setText(categoryIcon(auction.category));
        if (lblItemEmoji != null) lblItemEmoji.setText(categoryIcon(auction.category));
        if (lblStatusBadge != null) {
            lblStatusBadge.setText(auction.state == AuctionState.LIVE ? "● LIVE" :
                    auction.state == AuctionState.OPEN ? "Sắp mở" : "Đã kết thúc");
        }
        if (lblCurrentPrice != null) lblCurrentPrice.setText(formatPrice(auction.currentPrice));
        if (lblPriceBase    != null) lblPriceBase.setText("Khởi điểm: " + formatPrice(auction.startPrice));
        if (lblAuctionId    != null) lblAuctionId.setText("#" + auction.id);
        if (lblSellerName   != null) lblSellerName.setText(auction.sellerName);
        if (lblCategory     != null) lblCategory.setText(auction.category);
        if (lblCategory != null) lblCategory.setText(auction.category);

        if (dotRow != null) dotRow.getChildren().clear();
        for (int i = 0; i < 3; i++) {
            Rectangle dot = new Rectangle(i == 0 ? 12 : 5, 5);
            dot.setArcWidth(3); dot.setArcHeight(3);
            dot.setStyle(i == 0
                    ? "-fx-fill: #EF9F27;"
                    : "-fx-fill: #ffffff22;");
            if (dotRow != null) dotRow.getChildren().add(dot);
        }

        if (lblItemName != null) lblItemName.setText(auction.name);
        if (lblItemId != null) lblItemId.setText("#" + auction.id + " · Đăng 2 giờ trước");

        if (lblSellerInitial != null) lblSellerInitial.setText(auction.sellerInitials);
        if (lblSellerName != null) lblSellerName.setText(auction.sellerName);

        updatePriceUI();

        secondsLeft = auction.secondsRemaining;
        startCountdown();

        renderChart(auction.priceHistory);

        renderBidHistory(auction.bidHistory);

        if (lblDescription != null) lblDescription.setText(auction.description);

        if (specsGrid != null) renderSpecs(auction.specs);

        long minBid = auction.currentPrice + auction.minIncrement;
        if (lblMinBid != null) lblMinBid.setText("≥ " + formatShort(minBid));

        if (lblSheetCurrent != null) lblSheetCurrent.setText("Giá hiện tại: " + formatPrice(auction.currentPrice)
                + " · Tối thiểu: " + formatPrice(minBid));

        long[] quicks = { minBid, minBid + auction.minIncrement * 2, minBid + auction.minIncrement * 5 };
        if (qBtn1 != null) qBtn1.setText(formatShort(quicks[0]));
        if (qBtn2 != null) qBtn2.setText(formatShort(quicks[1]));
        if (qBtn3 != null) qBtn3.setText(formatShort(quicks[2]));

        if (qBtn1 != null) qBtn1.setUserData(quicks[0]);
        if (qBtn2 != null) qBtn2.setUserData(quicks[1]);
        if (qBtn3 != null) qBtn3.setUserData(quicks[2]);

        applyStateUI();
    }

    private void updatePriceUI() {
        switch (auction.state) {
            case LIVE -> {
                if (lblPriceLabel != null) lblPriceLabel.setText("Giá hiện tại");
                if (lblPrice != null) {
                    lblPrice.getStyleClass().removeAll("price-val-ended");
                    if (!lblPrice.getStyleClass().contains("price-val")) lblPrice.getStyleClass().add("price-val");
                    lblPrice.setText(formatPrice(auction.currentPrice));
                }
                if (lblCurrentPrice != null) lblCurrentPrice.setText(formatPrice(auction.currentPrice));
            }
            case OPEN -> {
                if (lblPriceLabel != null) lblPriceLabel.setText("Giá khởi điểm");
                if (lblPrice != null) lblPrice.setText(formatPrice(auction.startPrice));
                if (lblCurrentPrice != null) lblCurrentPrice.setText(formatPrice(auction.startPrice));
            }
            case ENDED -> {
                if (lblPriceLabel != null) lblPriceLabel.setText("Giá bán cuối");
                if (lblPrice != null) {
                    lblPrice.getStyleClass().removeAll("price-val");
                    lblPrice.getStyleClass().add("price-val-ended");
                    lblPrice.setText(formatPrice(auction.currentPrice));
                }
                if (lblCurrentPrice != null) lblCurrentPrice.setText(formatPrice(auction.currentPrice));
            }
        }
        if (lblStartPrice != null) lblStartPrice.setText("Khởi điểm: " + formatPrice(auction.startPrice));
        if (lblPriceBase  != null) lblPriceBase.setText("Khởi điểm: " + formatPrice(auction.startPrice));
        if (lblBidCount   != null) lblBidCount.setText(String.valueOf(auction.bidCount));
    }

    private void applyStateUI() {
        boolean isSeller = currentUser != null
                && currentUser.getRole() == com.bidvault.domain.user.UserRole.SELLER;
        boolean isAdmin  = currentUser != null
                && currentUser.getRole() == com.bidvault.domain.user.UserRole.ADMIN;

        switch (auction.state) {
            case LIVE -> {
                if (lblTimerKey != null) lblTimerKey.setText("Kết thúc sau");
                if (isSeller || isAdmin) {

                    if (btnPlaceBid != null) { btnPlaceBid.setDisable(false); btnPlaceBid.setText("Xem phòng đấu giá"); }
                    if (btnAutoBid != null) { btnAutoBid.setVisible(false); btnAutoBid.setManaged(false); }
                } else {
                    if (btnPlaceBid != null) { btnPlaceBid.setDisable(false); btnPlaceBid.setText("Đặt giá"); }
                }
            }
            case OPEN -> {
                if (lblTimerKey != null) lblTimerKey.setText("Bắt đầu sau");
                btnPlaceBid.setDisable(isSeller || isAdmin);
                btnPlaceBid.setText(isSeller || isAdmin ? "Xem phòng đấu giá" : "Chưa mở");
            }
            case ENDED -> {
                if (lblTimerKey != null) lblTimerKey.setText("Đã kết thúc");
                lblHours.setText("00"); lblMins.setText("00"); lblSecs.setText("00");
                timerBar.setProgress(0);
                btnPlaceBid.setDisable(true);
                btnPlaceBid.setText("Đã kết thúc");
                if (countdownTimer != null) countdownTimer.stop();
            }
        }
    }

    private void startCountdown() {
        if (countdownTimer != null) countdownTimer.stop();
        if (auction.state == AuctionState.ENDED) return;

        long totalSecs = auction.secondsRemaining;
        if (timerBar != null) timerBar.setProgress(1.0);

        countdownTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (secondsLeft <= 0) {
                countdownTimer.stop();
                auction.state = AuctionState.ENDED;
                applyStateUI();
                return;
            }
            secondsLeft--;
            long h = secondsLeft / 3600;
            long m = (secondsLeft % 3600) / 60;
            long s = secondsLeft % 60;
            if (lblHours != null) lblHours.setText(String.format("%02d", h));
            if (lblMins  != null) lblMins.setText(String.format("%02d",  m));
            if (lblSecs  != null) lblSecs.setText(String.format("%02d",  s));
            double ratio = totalSecs > 0 ? (double) secondsLeft / totalSecs : 0;
            if (timerBar != null) timerBar.setProgress(ratio);

            if (secondsLeft <= 300 && timerBar != null) {
                timerBar.getStyleClass().add("timer-progress-urgent");
            }
        }));
        countdownTimer.setCycleCount(Timeline.INDEFINITE);
        countdownTimer.play();
    }

    private void setupChart() {
        if (priceChart == null) return;
        priceChart.setCreateSymbols(false);
        priceChart.setAnimated(false);
        priceChart.setLegendVisible(false);

        if (yAxis != null) {
            yAxis.setForceZeroInRange(false);
            yAxis.setTickMarkVisible(true);
            yAxis.setMinorTickVisible(false);
            yAxis.setTickLabelsVisible(true);
            yAxis.setTickLabelFormatter(new javafx.util.StringConverter<Number>() {
                @Override public String toString(Number n) {
                    long v = n.longValue();
                    if (v >= 1_000_000_000L) return String.format("%.1ftỷ", v / 1_000_000_000.0);
                    if (v >= 1_000_000L)     return String.format("%.1fM",   v / 1_000_000.0);
                    if (v >= 1_000L)         return String.format("%.0fK",   v / 1_000.0);
                    return String.valueOf(v);
                }
                @Override public Number fromString(String s) { return 0; }
            });
        }
        if (xAxis != null) {
            xAxis.setLabel("Lượt bid");
            xAxis.setTickMarkVisible(false);
            xAxis.setTickLabelsVisible(false);
        }
    }

    private void renderChart(List<long[]> history) {
        if (priceChart == null) return;
        priceChart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (long[] point : history) {
            series.getData().add(new XYChart.Data<>(String.valueOf(point[0]), point[1]));
        }
        priceChart.getData().add(series);

        Platform.runLater(() -> {
            if (!series.getData().isEmpty()) {
                series.getNode().setStyle("-fx-stroke: #EF9F27; -fx-stroke-width: 2;");
            }
        });
    }

    private void renderBidHistory(List<BidEntry> bids) {
        if (bidHistoryList == null) return;
        bidHistoryList.getChildren().clear();
        for (int i = 0; i < bids.size(); i++) {
            bidHistoryList.getChildren().add(
                    buildBidRow(bids.get(i), i == bids.size() - 1)
            );
        }
    }

    private HBox buildBidRow(BidEntry bid, boolean isLast) {
        HBox row = new HBox(8);
        row.getStyleClass().add(isLast ? "bid-hist-row-last" : "bid-hist-row");
        row.setAlignment(Pos.CENTER_LEFT);

        StackPane av = new StackPane();
        av.getStyleClass().add("bid-av");
        av.setStyle("-fx-background-color: " + bid.avatarBg + "; -fx-background-radius: 7;");
        av.setMinSize(24, 24); av.setMaxSize(24, 24);
        Label avLbl = new Label(bid.initials);
        avLbl.setStyle("-fx-text-fill: " + bid.avatarColor + "; -fx-font-size: 9px; -fx-font-weight: bold;");
        av.getChildren().add(avLbl);

        Label uname = new Label(bid.username);
        uname.getStyleClass().add("bid-username");
        HBox.setHgrow(uname, Priority.ALWAYS);

        Label time = new Label(bid.timeAgo);
        time.getStyleClass().add("bid-time");

        Label amount = new Label(formatShort(bid.amount));
        amount.getStyleClass().add("bid-amount");

        Label badge = new Label(bid.isLeading ? "Dẫn đầu" : "Bị vượt");
        badge.getStyleClass().addAll("bid-badge", bid.isLeading ? "bb-lead" : "bb-behind");

        row.getChildren().addAll(av, uname, time, amount, badge);
        return row;
    }

    private void renderSpecs(Map<String, String> specs) {
        if (specsGrid == null) return;
        specsGrid.getChildren().clear();
        int col = 0, row = 0;
        for (Map.Entry<String, String> e : specs.entrySet()) {
            VBox cell = new VBox(2);
            cell.getStyleClass().add("spec-cell");
            Label k = new Label(e.getKey());   k.getStyleClass().add("spec-key");
            Label v = new Label(e.getValue()); v.getStyleClass().add("spec-val");
            cell.getChildren().addAll(k, v);
            specsGrid.add(cell, col, row);
            GridPane.setHgrow(cell, Priority.ALWAYS);
            col++;
            if (col == 2) { col = 0; row++; }
        }

        if (specsGrid.getColumnConstraints().isEmpty()) {
            specsGrid.getColumnConstraints().addAll(
                    new ColumnConstraints(Double.MIN_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                            Priority.ALWAYS, javafx.geometry.HPos.LEFT, true),
                    new ColumnConstraints(Double.MIN_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                            Priority.ALWAYS, javafx.geometry.HPos.LEFT, true)
            );
        }
    }

    @FXML
    private void onToggleWatch() {
        watching = !watching;
        lblWatchIcon.setText(watching ? "★" : "☆");
        if (watching) {
            btnWatch.getStyleClass().add("nav-act-btn-on");
        } else {
            btnWatch.getStyleClass().remove("nav-act-btn-on");
        }
    }

    @FXML
    private void onToggleAutoBid() {
        autoBidOn = !autoBidOn;
        Label icon = (Label) btnAutoBid.getGraphic();
        if (autoBidOn) {
            btnAutoBid.getStyleClass().add("auto-btn-on");
            icon.getStyleClass().add("auto-icon-on");
            icon.getStyleClass().remove("auto-icon");
        } else {
            btnAutoBid.getStyleClass().remove("auto-btn-on");
            icon.getStyleClass().remove("auto-icon-on");
            icon.getStyleClass().add("auto-icon");
        }
    }

    @FXML
    private void onRange(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{rangeAll, range1h, range30m}) {
            b.getStyleClass().remove("range-on");
        }
        clicked.getStyleClass().add("range-on");

        if (auction == null || auction.priceHistory.isEmpty()) return;

        java.util.List<long[]> filtered;
        int totalPoints = auction.priceHistory.size();

        if (clicked == range30m) {
            int keep = Math.max(1, totalPoints * 30 / 100);
            filtered = auction.priceHistory.subList(totalPoints - keep, totalPoints);
        } else if (clicked == range1h) {
            int keep = Math.max(1, totalPoints * 60 / 100);
            filtered = auction.priceHistory.subList(totalPoints - keep, totalPoints);
        } else {
            filtered = auction.priceHistory;
        }

        renderChart(new java.util.ArrayList<>(filtered));
    }

    @FXML
    private void onOpenBidInput() {
        if (auction == null || auction.state != AuctionState.LIVE) return;
        if (txtBidAmount != null) txtBidAmount.clear();
        if (lblBidError  != null) { lblBidError.setVisible(false); lblBidError.setManaged(false); }
        if (bidOverlay   != null) { bidOverlay.setVisible(true);   bidOverlay.setManaged(true); }
    }

    @FXML private void onPlaceBid() {
        if (auctionId != null && !auctionId.isBlank()) {
            navigateToBiddingRoom();
        } else {
            onOpenBidInput();
        }
    }

    private void navigateToBiddingRoom() {
        if (countdownTimer != null) countdownTimer.stop();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/BiddingRoom.fxml"));
            Parent root = loader.load();
            BiddingRoomController ctrl = loader.getController();
            ctrl.setCurrentUser(currentUser);

            BiddingRoomController.RoomData data = new BiddingRoomController.RoomData();
            data.auctionId    = auctionId;
            data.itemName     = auction != null ? auction.name : "";
            data.sellerName   = auction != null ? auction.sellerName : "";
            data.sellerId     = auction != null ? auction.sellerId : null;
            data.currentPrice = auction != null ? auction.currentPrice : 0;
            data.startPrice   = auctionStartPrice > 0 ? auctionStartPrice
                    : (auction != null ? auction.startPrice : 0);
            data.minIncrement = auction != null ? auction.minIncrement : UI.DEFAULT_MIN_INCREMENT;
            data.bidCount     = auction != null ? auction.bidCount : 0;
            data.viewers      = 0;
            data.myUsername   = currentUser != null ? currentUser.getUsername() : "";
            data.secondsRemaining = auction != null ? secondsLeft : 0;
            data.state = (auction != null && auction.state == AuctionState.LIVE)
                    ? BiddingRoomController.RoomState.LIVE : BiddingRoomController.RoomState.OPEN;
            data.itemDescription = auction != null ? auction.description : "";

            if (auction != null) {
                for (BidEntry b : auction.bidHistory) {
                    boolean isMine = currentUser != null
                            && currentUser.getUsername().equals(b.username);
                    data.bidHistory.add(new BiddingRoomController.BidEntry(
                            b.username, b.initials,
                            isMine ? UI.AVATAR_BG_MINE : b.avatarBg,
                            isMine ? UI.AVATAR_FG_MINE : b.avatarColor,
                            b.amount, b.timeAgo, isMine));
                }
                for (long[] pt : auction.priceHistory) {
                    data.priceHistory.add(new long[]{pt[0], pt[1]});
                }
            }

            ctrl.setRoom(data);
            if (shell != null) {
                ctrl.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
            } else {
                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, 390, 844));
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    @FXML
    private void onQuickBid(javafx.event.ActionEvent e) {
        Button btn = (Button) e.getSource();
        Object data = btn.getUserData();
        if (data instanceof Long amt) {
            txtBidAmount.setText(String.valueOf(amt));
        }
    }

    @FXML
    private void onConfirmBid() {
        if (txtBidAmount == null || auction == null) return;
        String raw = txtBidAmount.getText().trim().replaceAll("[^0-9]", "");
        if (raw.isBlank()) {
            showBidError("Vui lòng nhập số tiền");
            return;
        }
        long amount;
        try { amount = Long.parseLong(raw); } catch (NumberFormatException ex) {
            showBidError("Số tiền không hợp lệ"); return;
        }

        long minBid = auction.currentPrice + auction.minIncrement;
        if (amount < minBid) {
            showBidError("Giá đặt phải ≥ " + formatPrice(minBid)); return;
        }

        long finalAmount = amount;
        auction.currentPrice = finalAmount;
        auction.bidCount++;
        String myName = currentUser != null ? currentUser.getUsername() : "me";
        String myInitials = myName.length() >= 2
                ? myName.substring(0, 2).toUpperCase() : myName.toUpperCase();
        auction.bidHistory.add(0, new BidEntry(
                myName, myInitials, "vừa xong",
                UI.AVATAR_BG_PLACED, UI.AVATAR_FG_PLACED,
                finalAmount, true));
        for (int i = 1; i < auction.bidHistory.size(); i++) {
            auction.bidHistory.get(i).isLeading = false;
        }
        auction.priceHistory.add(new long[]{auction.priceHistory.size(), finalAmount});

        hideBidSheet();
        updatePriceUI();
        renderBidHistory(auction.bidHistory.subList(0, Math.min(5, auction.bidHistory.size())));
        renderChart(auction.priceHistory);

        long newMin = finalAmount + auction.minIncrement;
        lblMinBid.setText("≥ " + formatShort(newMin));
        lblSheetCurrent.setText("Giá hiện tại: " + formatPrice(finalAmount)
                + " · Tối thiểu: " + formatPrice(newMin));
        qBtn1.setUserData(newMin);
        qBtn2.setUserData(newMin + auction.minIncrement * 2);
        qBtn3.setUserData(newMin + auction.minIncrement * 5);

        if (auctionId != null && !auctionId.isBlank() && currentUser != null) {
            String userId = currentUser.getId();
            Task<Boolean> bidTask = new Task<>() {
                @Override protected Boolean call() {
                    return ServerClient.getInstance()
                            .placeBid(auctionId, userId, (double) finalAmount);
                }
            };
            bidTask.setOnFailed(ev ->
                System.err.println("[ItemDetail] placeBid failed: " + bidTask.getException()));
            new Thread(bidTask).start();
        }
    }

    @FXML private void onCancelBid() { hideBidSheet(); }

    @FXML
    private void onOverlayClick(MouseEvent e) {
        if (e.getTarget() == bidOverlay) hideBidSheet();
    }

    private void hideBidSheet() {
        if (bidOverlay != null) { bidOverlay.setVisible(false); bidOverlay.setManaged(false); }
    }

    private void showBidError(String msg) {
        if (lblBidError == null) return;
        lblBidError.setText(msg);
        lblBidError.setVisible(true);
        lblBidError.setManaged(true);
    }

    @FXML private void onViewAllBids() {
        if (countdownTimer != null) countdownTimer.stop();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/MyBids.fxml"));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc) dc.setCurrentUser(currentUser);
            if (shell != null) {
                if (ctrl instanceof ShellAware sa) sa.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
            } else {
                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, 390, 844));
            }
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    @FXML private void onViewSeller() {
        if (auction == null) return;
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.INFORMATION);
        alert.setTitle("Thông tin người bán");
        alert.setHeaderText(auction.sellerName);
        alert.setContentText("Người bán: " + auction.sellerName
                + "\nSản phẩm: " + auction.name);
        alert.showAndWait();
    }

    @FXML private void onShare() {
        if (auction == null) return;
        String info = "[BidVault] " + auction.name
                + " | Giá hiện tại: " + formatPrice(auction.currentPrice)
                + " | ID: " + auction.id;
        javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
        content.putString(info);
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.INFORMATION);
        alert.setTitle("Đã sao chép");
        alert.setHeaderText(null);
        alert.setContentText("Thông tin phiên đã được sao chép vào clipboard!");
        alert.showAndWait();
    }

    @FXML
    private void onToggleDescription() {
        if (descContentBox == null || btnToggleDesc == null) return;
        boolean visible = descContentBox.isVisible();
        descContentBox.setVisible(!visible);
        descContentBox.setManaged(!visible);
        btnToggleDesc.setText(visible ? "Xem thêm" : "Thu gọn");
    }

    @FXML
    private void onBack() {
        if (countdownTimer != null) countdownTimer.stop();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/AuctionList.fxml"));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null) dc.setCurrentUser(currentUser);
            if (shell != null) {
                if (ctrl instanceof ShellAware sa) sa.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
            } else {
                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight()));
            }
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    private String formatPrice(long price) {
        return FMT.format(price) + "đ";
    }

    private String formatShort(long price) {
        if (price >= 1_000_000_000) return (price / 1_000_000_000) + " tỷ";
        if (price >= 1_000_000)     return (price / 1_000_000) + "." + ((price % 1_000_000) / 100_000) + "M";
        return FMT.format(price) + "đ";
    }

    private String categoryIcon(String cat) {
        if (cat == null) return "📦";
        return switch (cat.toLowerCase()) {
            case "điện tử", "elec" -> "🖥";
            case "nghệ thuật", "art" -> "🖼";
            case "xe", "veh"        -> "🚗";
            default                 -> "📦";
        };
    }

    public void onClose() {
        if (countdownTimer != null) countdownTimer.stop();
    }

    @FXML private void onBidNow() {
        if (auctionId != null && !auctionId.isBlank()) {
            navigateToBiddingRoom();
        } else {
            onOpenBidInput();
        }
    }
}
