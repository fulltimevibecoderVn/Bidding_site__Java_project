package com.bidvault.controller;

import com.bidvault.model.User;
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
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.text.NumberFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Controller — Phòng đấu giá realtime (BiddingRoom).
 *
 * Tính năng:
 *  - Đồng hồ đếm ngược HH:MM:SS (Timeline)
 *  - Giá realtime cập nhật mỗi khi có bid mới
 *  - Biểu đồ giá (JavaFX LineChart) — tự cập nhật khi có bid
 *  - Leaderboard 2×2 — top 4 người đặt giá cao nhất
 *  - Live feed — danh sách bid cuộn, bid mới thêm vào đầu
 *  - Anti-snipe banner — hiện khi còn < SNIPE_THRESHOLD giây
 *  - Auto-bid — mở sheet nhập maxBid + increment
 *  - Bid sheet — nhập giá + quick amounts
 *  - Trạng thái LIVE / OPEN / ENDED
 */
public class BiddingRoomController implements DashboardController {

    /* ══ Hằng số ════════════════════════════════ */
    private static final long   SNIPE_THRESHOLD = 120;   // 2 phút
    private static final long   SNIPE_EXTEND    = 180;   // gia hạn 3 phút
    private static final int    MAX_FEED_ITEMS  = 30;
    private static final int    LEADERBOARD_SIZE = 4;

    /* ══ Model nội bộ ════════════════════════════ */
    public enum RoomState { LIVE, OPEN, ENDED }

    public static class BidEntry {
        public String username, initials, avatarBg, avatarColor;
        public long   amount;
        public String timeAgo;
        public boolean isMine;

        public BidEntry(String username, String initials,
                        String avatarBg, String avatarColor,
                        long amount, String timeAgo, boolean isMine) {
            this.username = username; this.initials = initials;
            this.avatarBg = avatarBg; this.avatarColor = avatarColor;
            this.amount = amount; this.timeAgo = timeAgo; this.isMine = isMine;
        }
    }

    public static class RoomData {
        public String     auctionId, itemName, sellerName;
        public long       currentPrice, startPrice, minIncrement;
        public int        bidCount, viewers;
        public long       secondsRemaining;
        public RoomState  state;
        public String     myUsername;
        public List<BidEntry>    bidHistory   = new ArrayList<>();
        public List<long[]>      priceHistory = new ArrayList<>();
        // auto-bid state
        public boolean autoBidEnabled = false;
        public long    autoBidMax     = 0;
        public long    autoBidStep    = 0;
    }

    /* ══ FXML ════════════════════════════════════ */
    @FXML private Label  lblClock;

    // Top bar
    @FXML private Label  lblAuctionName, lblAuctionId;
    @FXML private HBox   livePill;

    // Price hero
    @FXML private Label  lblCurrentPrice, lblPriceChange, lblPriceBase;

    // Stats
    @FXML private Label  lblTimer, lblBidCount, lblViewers;

    // Chart
    @FXML private LineChart<String, Number> priceChart;
    @FXML private CategoryAxis xAxis;
    @FXML private NumberAxis   yAxis;
    @FXML private Button rangeAll, range1h, range30m;
    @FXML private Label  lblViewersBadge;

    // Leaderboard
    @FXML private GridPane leaderGrid;

    // Anti-snipe
    @FXML private HBox  snipeBanner;
    @FXML private Label lblSnipeMsg;

    // Feed
    @FXML private VBox  feedList;
    @FXML private Label lblFeedCount;

    // Bottom bar
    @FXML private Button  btnAutoBid, btnPlaceBid;
    @FXML private Label   lblBidVal, lblMinHint;

    // Bid sheet
    @FXML private StackPane bidSheetOverlay;
    @FXML private Label     lblSheetTitle, lblSheetInfo, lblBidErr;
    @FXML private TextField txtBid;
    @FXML private Button    qb1, qb2, qb3;

    // Auto-bid sheet
    @FXML private StackPane autoBidOverlay;
    @FXML private TextField txtMaxBid, txtIncrement;
    @FXML private Label     lblAutoErr;

    /* ══ State ════════════════════════════════════ */
    private User     currentUser;
    private RoomData room;
    private Timeline countdownTimer;
    private boolean  snipeBannerShown = false;
    private long     chartPointIndex  = 0;

    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    /* ══ DashboardController ════════════════════ */
    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    /** Gọi trước khi hiển thị màn hình để truyền dữ liệu phiên */
    public void setRoom(RoomData data) {
        this.room = data;
        Platform.runLater(this::populateUI);
    }

    /* ══ initialize() ════════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        setupChart();
        if (room == null) loadStubData();
    }

    /* ── Clock ──────────────────────────────── */
    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /* ══ Stub data ════════════════════════════════ */
    private void loadStubData() {
        RoomData d = new RoomData();
        d.auctionId     = "AUC-2024-001";
        d.itemName      = "MacBook Pro M3 14\" 512GB";
        d.sellerName    = "tech_store_vn";
        d.currentPrice  = 32_500_000L;
        d.startPrice    = 25_000_000L;
        d.minIncrement  = 500_000L;
        d.bidCount      = 47;
        d.viewers       = 12;
        d.secondsRemaining = 1122L;
        d.state         = RoomState.LIVE;
        d.myUsername    = currentUser != null ? currentUser.getUsername() : "nguyen_a";

        d.bidHistory.add(new BidEntry("bidder_hn", "BH", "#0C447C22", "#85B7EB", 32_500_000L, "vừa xong", false));
        d.bidHistory.add(new BidEntry(d.myUsername,"NA", "#3B6D1118", "#97C459",  31_000_000L, "8p",       true));
        d.bidHistory.add(new BidEntry("tran_minh", "TM", "#26215C22", "#AFA9EC",  29_500_000L, "15p",      false));
        d.bidHistory.add(new BidEntry("collector_sg","CS","#04342C22","#5DCAA5", 27_000_000L,  "22p",      false));
        d.bidHistory.add(new BidEntry("techfan",   "TF", "#1a1a28",  "#5a5a72",  26_000_000L,  "30p",      false));

        long[] pts = {25, 25, 26, 26, 27, 28, 28, 29, 29, 30, 31, 31, 32, 32, 33};
        for (long p : pts) {
            d.priceHistory.add(new long[]{chartPointIndex++, p * 1_000_000L});
        }

        room = d;
        populateUI();
    }

    /* ══ Populate UI ══════════════════════════════ */
    private void populateUI() {
        if (room == null) return;

        // Top bar
        lblAuctionName.setText(room.itemName);
        lblAuctionId.setText("#" + room.auctionId + " · " + room.sellerName);

        // Price hero
        refreshPriceHero();

        // Stats
        lblBidCount.setText(String.valueOf(room.bidCount));
        lblViewers.setText(String.valueOf(room.viewers));
        lblViewersBadge.setText("● " + room.viewers + " người xem");

        // Countdown
        startCountdown(room.secondsRemaining);

        // Chart
        renderChart(room.priceHistory);

        // Leaderboard
        renderLeaderboard();

        // Feed
        room.bidHistory.forEach(b -> addFeedItem(b, false));
        lblFeedCount.setText(room.bidCount + " bid");

        // Bottom bar
        refreshMinHint();
        applyStateUI();
    }

    /* ── Price hero ─────────────────────────────── */
    private void refreshPriceHero() {
        lblCurrentPrice.setText(formatPrice(room.currentPrice));
        long delta = room.currentPrice - room.startPrice;
        lblPriceChange.setText("▲ +" + formatPrice(delta) + " so với khởi điểm");
        lblPriceBase.setText("Khởi điểm: " + formatPrice(room.startPrice)
                + " · " + room.bidCount + " lượt bid");
    }

    private void refreshMinHint() {
        long minBid = room.currentPrice + room.minIncrement;
        lblMinHint.setText("≥ " + formatShort(minBid));
        lblBidVal.setText(formatShort(minBid));
        updateQuickButtons();
    }

    private void applyStateUI() {
        switch (room.state) {
            case LIVE -> {
                btnPlaceBid.setDisable(false);
                btnPlaceBid.setText("Đặt giá");
                livePill.setVisible(true);
                livePill.setManaged(true);
            }
            case OPEN -> {
                btnPlaceBid.setDisable(true);
                btnPlaceBid.setText("Chưa mở");
                livePill.setVisible(false);
                livePill.setManaged(false);
            }
            case ENDED -> {
                btnPlaceBid.setDisable(true);
                btnPlaceBid.setText("Đã kết thúc");
                btnAutoBid.setDisable(true);
                livePill.setVisible(false);
                livePill.setManaged(false);
                // Đổi màu giá sang xanh
                lblCurrentPrice.getStyleClass().remove("ph-price");
                lblCurrentPrice.getStyleClass().add("ph-price-ended");
            }
        }
    }

    /* ══ Countdown ════════════════════════════════ */
    private void startCountdown(long totalSecs) {
        if (countdownTimer != null) countdownTimer.stop();
        long[] secsLeft = {totalSecs};

        countdownTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (secsLeft[0] <= 0) {
                countdownTimer.stop();
                room.state = RoomState.ENDED;
                Platform.runLater(() -> {
                    lblTimer.setText("00:00:00");
                    applyStateUI();
                });
                return;
            }
            secsLeft[0]--;
            long h = secsLeft[0] / 3600;
            long m = (secsLeft[0] % 3600) / 60;
            long s = secsLeft[0] % 60;
            String display = String.format("%02d:%02d:%02d", h, m, s);

            // Đổi màu timer khi < 5 phút
            String timerStyle = secsLeft[0] <= 300
                    ? "-fx-text-fill: #E24B4A;"
                    : secsLeft[0] <= 600
                      ? "-fx-text-fill: #EF9F27;"
                      : "-fx-text-fill: #f0ede8;";

            Platform.runLater(() -> {
                lblTimer.setText(display);
                lblTimer.setStyle(timerStyle);

                // Anti-snipe: hiện banner khi còn < SNIPE_THRESHOLD giây
                if (secsLeft[0] <= SNIPE_THRESHOLD && !snipeBannerShown) {
                    snipeBannerShown = true;
                    lblSnipeMsg.setText(
                            "Anti-snipe: Nếu có bid trong " + (SNIPE_THRESHOLD / 60) +
                                    " phút cuối, phiên sẽ tự động gia hạn " + (SNIPE_EXTEND / 60) + " phút.");
                    snipeBanner.setVisible(true);
                    snipeBanner.setManaged(true);
                }
            });
        }));
        countdownTimer.setCycleCount(Timeline.INDEFINITE);
        countdownTimer.play();
    }

    /** Gọi khi có bid mới trong SNIPE_THRESHOLD giây cuối → gia hạn */
    private void extendIfSnipe(long[] secsLeft) {
        if (room.state == RoomState.LIVE && secsLeft[0] <= SNIPE_THRESHOLD) {
            secsLeft[0] += SNIPE_EXTEND;
            snipeBannerShown = false;     // reset để hiện lại nếu cần
        }
    }

    /* ══ Chart ════════════════════════════════════ */
    private void setupChart() {
        priceChart.setCreateSymbols(false);
        priceChart.setAnimated(false);
        priceChart.setLegendVisible(false);
        yAxis.setForceZeroInRange(false);
        yAxis.setTickMarkVisible(false);
        yAxis.setMinorTickVisible(false);
        yAxis.setTickLabelsVisible(false);
        xAxis.setTickMarkVisible(false);
        xAxis.setTickLabelsVisible(false);
    }

    private XYChart.Series<String, Number> chartSeries;

    private void renderChart(List<long[]> history) {
        priceChart.getData().clear();
        chartSeries = new XYChart.Series<>();
        for (long[] pt : history) {
            chartSeries.getData().add(
                    new XYChart.Data<>(String.valueOf(pt[0]), pt[1])
            );
        }
        priceChart.getData().add(chartSeries);

        Platform.runLater(() -> {
            if (chartSeries.getNode() != null) {
                chartSeries.getNode().setStyle(
                        "-fx-stroke: #EF9F27; -fx-stroke-width: 2;"
                );
            }
        });
    }

    /** Thêm 1 điểm mới vào chart sau mỗi bid */
    private void addChartPoint(long price) {
        if (chartSeries == null) return;
        chartSeries.getData().add(
                new XYChart.Data<>(String.valueOf(chartPointIndex++), price)
        );
        // Giữ tối đa 50 điểm để tránh quá tải
        if (chartSeries.getData().size() > 50) {
            chartSeries.getData().remove(0);
        }
    }

    /* ══ Leaderboard ══════════════════════════════ */
    private void renderLeaderboard() {
        leaderGrid.getChildren().clear();

        List<BidEntry> top = room.bidHistory.stream()
                .sorted((a, b) -> Long.compare(b.amount, a.amount))
                .limit(LEADERBOARD_SIZE)
                .toList();

        for (int i = 0; i < top.size(); i++) {
            BidEntry entry = top.get(i);
            VBox card = buildLeaderCard(i + 1, entry);
            leaderGrid.add(card, i % 2, i / 2);
            GridPane.setHgrow(card, Priority.ALWAYS);
        }
    }

    private VBox buildLeaderCard(int rank, BidEntry entry) {
        VBox card = new VBox(3);
        String cardStyle = "leader-card";
        if (rank == 1) cardStyle += " leader-card-first";
        else if (entry.isMine) cardStyle += " leader-card-me";
        card.getStyleClass().addAll(cardStyle.split(" "));

        // Rank row
        HBox rankRow = new HBox(4);
        rankRow.setAlignment(Pos.CENTER_LEFT);
        Label rankLbl = new Label("#" + rank);
        rankLbl.getStyleClass().add("lc-rank");

        if (rank == 1) {
            Label badge = new Label("★");
            badge.getStyleClass().addAll("rank-badge", "rb-lead");
            rankRow.getChildren().addAll(rankLbl, badge);
        } else if (entry.isMine) {
            Label badge = new Label("Tôi");
            badge.getStyleClass().addAll("rank-badge", "rb-me");
            rankRow.getChildren().addAll(rankLbl, badge);
        } else {
            rankRow.getChildren().add(rankLbl);
        }

        Label nameLbl = new Label(entry.isMine
                ? entry.username + " (bạn)" : entry.username);
        nameLbl.getStyleClass().add("lc-name");
        nameLbl.setMaxWidth(Double.MAX_VALUE);

        Label priceLbl = new Label(formatPrice(entry.amount));
        String priceStyle = rank == 1 ? "lc-price"
                : entry.isMine ? "lc-price-me" : "lc-price-behind";
        priceLbl.getStyleClass().add(priceStyle);

        Label timeLbl = new Label(entry.timeAgo);
        timeLbl.getStyleClass().add("lc-time");

        card.getChildren().addAll(rankRow, nameLbl, priceLbl, timeLbl);
        return card;
    }

    /* ══ Live feed ════════════════════════════════ */
    private void addFeedItem(BidEntry entry, boolean isNew) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        String rowStyle = "feed-item";
        if (isNew && !entry.isMine) rowStyle += " feed-item-new";
        else if (entry.isMine)      rowStyle += " feed-item-mine";
        row.getStyleClass().addAll(rowStyle.split(" "));

        // Avatar
        StackPane av = new StackPane();
        av.getStyleClass().add("feed-av");
        av.setStyle("-fx-background-color: " + entry.avatarBg + "; -fx-background-radius: 7;");
        av.setMinSize(24, 24); av.setMaxSize(24, 24);
        Label avLbl = new Label(entry.initials);
        avLbl.setStyle("-fx-text-fill: " + entry.avatarColor + "; -fx-font-size: 9px; -fx-font-weight: bold;");
        av.getChildren().add(avLbl);
        av.setAlignment(Pos.CENTER);

        Label uname = new Label(entry.isMine ? entry.username + " (bạn)" : entry.username);
        uname.getStyleClass().add("feed-username");
        HBox.setHgrow(uname, Priority.ALWAYS);

        Label time = new Label(entry.timeAgo);
        time.getStyleClass().add("feed-time");

        Label amt = new Label(formatShort(entry.amount));
        amt.getStyleClass().add("feed-amount");

        row.getChildren().addAll(av, uname, time, amt);

        Platform.runLater(() -> {
            feedList.getChildren().add(0, row);   // thêm vào đầu
            if (feedList.getChildren().size() > MAX_FEED_ITEMS) {
                feedList.getChildren().remove(feedList.getChildren().size() - 1);
            }
        });
    }

    /* ══ Range filter ══════════════════════════════ */
    @FXML
    private void onRange(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{rangeAll, range1h, range30m}) {
            b.getStyleClass().remove("rb-on");
        }
        clicked.getStyleClass().add("rb-on");
        // TODO: lọc priceHistory theo khoảng thời gian và re-render chart
    }

    /* ══ Auto-bid ══════════════════════════════════ */
    @FXML
    private void onToggleAutoBid() {
        if (!room.autoBidEnabled) {
            // Chưa bật → mở sheet cấu hình
            txtMaxBid.clear();
            txtIncrement.setText(String.valueOf(room.minIncrement));
            lblAutoErr.setVisible(false);
            lblAutoErr.setManaged(false);
            autoBidOverlay.setVisible(true);
            autoBidOverlay.setManaged(true);
        } else {
            // Đang bật → tắt
            room.autoBidEnabled = false;
            updateAutoBidBtn();
        }
    }

    @FXML
    private void onConfirmAuto() {
        String maxRaw = txtMaxBid.getText().trim().replaceAll("[^0-9]", "");
        String stepRaw = txtIncrement.getText().trim().replaceAll("[^0-9]", "");

        if (maxRaw.isBlank() || stepRaw.isBlank()) {
            showAutoErr("Vui lòng nhập đầy đủ thông tin"); return;
        }
        long max  = Long.parseLong(maxRaw);
        long step = Long.parseLong(stepRaw);

        long minBid = room.currentPrice + room.minIncrement;
        if (max < minBid) {
            showAutoErr("Giá tối đa phải ≥ " + formatPrice(minBid)); return;
        }
        if (step < room.minIncrement) {
            showAutoErr("Bước giá tối thiểu: " + formatPrice(room.minIncrement)); return;
        }

        room.autoBidEnabled = true;
        room.autoBidMax     = max;
        room.autoBidStep    = step;
        updateAutoBidBtn();
        hideAutoSheet();
    }

    @FXML private void onCancelAuto() { hideAutoSheet(); }
    @FXML private void onAutoOverlayClick(MouseEvent e) {
        if (e.getTarget() == autoBidOverlay) hideAutoSheet();
    }
    private void hideAutoSheet() {
        autoBidOverlay.setVisible(false);
        autoBidOverlay.setManaged(false);
    }
    private void showAutoErr(String msg) {
        lblAutoErr.setText(msg);
        lblAutoErr.setVisible(true);
        lblAutoErr.setManaged(true);
    }
    private void updateAutoBidBtn() {
        Label icon = (Label) btnAutoBid.getGraphic();
        if (room.autoBidEnabled) {
            btnAutoBid.getStyleClass().add("auto-btn-on");
            icon.getStyleClass().removeAll("auto-icon");
            icon.getStyleClass().add("auto-icon-on");
        } else {
            btnAutoBid.getStyleClass().remove("auto-btn-on");
            icon.getStyleClass().removeAll("auto-icon-on");
            icon.getStyleClass().add("auto-icon");
        }
    }

    /* ══ Bid sheet ════════════════════════════════ */
    @FXML
    private void onOpenBidSheet() {
        if (room.state != RoomState.LIVE) return;
        txtBid.clear();
        lblBidErr.setVisible(false);
        lblBidErr.setManaged(false);
        long minBid = room.currentPrice + room.minIncrement;
        lblSheetTitle.setText("Đặt giá");
        lblSheetInfo.setText("Giá hiện tại: " + formatPrice(room.currentPrice)
                + "\nTối thiểu: " + formatPrice(minBid));
        updateQuickButtons();
        bidSheetOverlay.setVisible(true);
        bidSheetOverlay.setManaged(true);
    }

    private void updateQuickButtons() {
        long minBid = room.currentPrice + room.minIncrement;
        long[] quicks = {
                minBid,
                minBid + room.minIncrement * 2,
                minBid + room.minIncrement * 5
        };
        qb1.setText(formatShort(quicks[0])); qb1.setUserData(quicks[0]);
        qb2.setText(formatShort(quicks[1])); qb2.setUserData(quicks[1]);
        qb3.setText(formatShort(quicks[2])); qb3.setUserData(quicks[2]);
    }

    @FXML
    private void onQuick(javafx.event.ActionEvent e) {
        Button btn = (Button) e.getSource();
        if (btn.getUserData() instanceof Long amt) {
            txtBid.setText(String.valueOf(amt));
        }
    }

    @FXML
    private void onConfirmBid() {
        String raw = txtBid.getText().trim().replaceAll("[^0-9]", "");
        if (raw.isBlank()) { showBidErr("Vui lòng nhập số tiền"); return; }

        long amount;
        try { amount = Long.parseLong(raw); }
        catch (NumberFormatException ex) { showBidErr("Số tiền không hợp lệ"); return; }

        long minBid = room.currentPrice + room.minIncrement;
        if (amount < minBid) {
            showBidErr("Giá đặt phải ≥ " + formatPrice(minBid)); return;
        }

        hideBidSheet();
        placeBid(amount, true);
    }

    @FXML private void onCancelBid() { hideBidSheet(); }
    @FXML private void onOverlayClick(MouseEvent e) {
        if (e.getTarget() == bidSheetOverlay) hideBidSheet();
    }
    private void hideBidSheet() {
        bidSheetOverlay.setVisible(false);
        bidSheetOverlay.setManaged(false);
    }
    private void showBidErr(String msg) {
        lblBidErr.setText(msg);
        lblBidErr.setVisible(true);
        lblBidErr.setManaged(true);
    }

    /* ══ Place bid (optimistic update) ═══════════ */
    /**
     * Cập nhật UI ngay sau khi đặt giá thành công.
     * isMine = true nếu là bid của người dùng hiện tại.
     * Trong thực tế: gọi AuctionService.placeBid() trên background thread,
     * rồi nhận kết quả qua Observer / WebSocket để gọi hàm này.
     */
    public void placeBid(long amount, boolean isMine) {
        String myName = (currentUser != null) ? currentUser.getUsername() : "nguyen_a";
        String name   = isMine ? myName : "bidder_unknown";
        String init   = name.substring(0, Math.min(2, name.length())).toUpperCase();

        BidEntry entry = new BidEntry(
                name, init,
                isMine ? "#3B6D1118" : "#0C447C22",
                isMine ? "#97C459"   : "#85B7EB",
                amount, "vừa xong", isMine
        );

        // Cập nhật trạng thái phiên
        room.currentPrice = amount;
        room.bidCount++;
        room.bidHistory.add(0, entry);
        // Đặt lại timeAgo cho các entry cũ (stub đơn giản)
        for (int i = 1; i < room.bidHistory.size(); i++) {
            BidEntry old = room.bidHistory.get(i);
            if (old.timeAgo.equals("vừa xong")) old.timeAgo = "1p";
        }

        // Thêm điểm vào chart
        room.priceHistory.add(new long[]{chartPointIndex, amount});
        addChartPoint(amount);

        Platform.runLater(() -> {
            refreshPriceHero();
            refreshMinHint();
            renderLeaderboard();
            addFeedItem(entry, true);
            lblBidCount.setText(String.valueOf(room.bidCount));
            lblFeedCount.setText(room.bidCount + " bid");
        });
    }

    /* ══ Navigation ══════════════════════════════ */
    @FXML
    private void onBack() {
        stopAll();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/AuctionList.fxml"));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null) {
                dc.setCurrentUser(currentUser);
            }
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    private void stopAll() {
        if (countdownTimer != null) countdownTimer.stop();
    }

    public void onClose() { stopAll(); }

    /* ══ Helpers ══════════════════════════════════ */
    private String formatPrice(long price) {
        return FMT.format(price) + "đ";
    }

    private String formatShort(long price) {
        if (price >= 1_000_000_000L) {
            double v = price / 1_000_000_000.0;
            return String.format("%.1f tỷ", v);
        }
        if (price >= 1_000_000L) {
            double v = price / 1_000_000.0;
            return String.format("%.1fM", v);
        }
        return FMT.format(price) + "đ";
    }
}