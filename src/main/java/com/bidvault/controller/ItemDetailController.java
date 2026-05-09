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
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.text.NumberFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Controller — Màn hình chi tiết sản phẩm đấu giá.
 *
 * Tính năng:
 *  - Hiển thị thông tin SP: tên, mô tả, người bán, thông số kỹ thuật
 *  - Giá realtime + đồng hồ đếm ngược HH:MM:SS
 *  - Biểu đồ giá lịch sử (JavaFX LineChart)
 *  - Danh sách 3–5 bid gần nhất
 *  - Bottom sheet đặt giá với quick-amount buttons
 *  - Toggle theo dõi (★) và Auto-bid (⚡)
 *  - Thay đổi UI theo trạng thái: LIVE / OPEN / ENDED
 */
public class ItemDetailController implements DashboardController {

    /* ══ Model nội bộ ════════════════════════════ */
    public enum AuctionState { LIVE, OPEN, ENDED }

    public static class BidEntry {
        public String username, initials, timeAgo, avatarBg, avatarColor;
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
        public String id, name, sellerName, sellerInitials, category, description;
        public double sellerRating;
        public long   currentPrice, startPrice, minIncrement;
        public int    bidCount;
        public long   secondsRemaining;
        public AuctionState state;
        public String winner;
        public List<BidEntry>          bidHistory   = new ArrayList<>();
        public List<long[]>            priceHistory = new ArrayList<>();  // [timestampIndex, price]
        public Map<String, String>     specs        = new LinkedHashMap<>();
    }

    /* ══ FXML ════════════════════════════════════ */
    @FXML private Label  lblClock;
    @FXML private Label  lblHeroIcon, lblCategory;
    @FXML private HBox   dotRow;

    @FXML private Label  lblItemName, lblItemId;
    @FXML private Label  lblSellerInitial, lblSellerName, lblSellerRating;

    @FXML private Label  lblPriceLabel, lblPrice, lblStartPrice;
    @FXML private Label  lblBidCount;
    @FXML private Label  lblTimerKey, lblHours, lblMins, lblSecs;
    @FXML private ProgressBar timerBar;

    @FXML private LineChart<String, Number> priceChart;
    @FXML private CategoryAxis xAxis;
    @FXML private NumberAxis   yAxis;
    @FXML private Button       rangeAll, range1h, range30m;

    @FXML private VBox bidHistoryList;
    @FXML private Label lblDescription;
    @FXML private GridPane specsGrid;

    @FXML private Button  btnWatch,     btnAutoBid, btnPlaceBid;
    @FXML private Label   lblWatchIcon, lblBidInputPh, lblMinBid;

    @FXML private StackPane bidOverlay;
    @FXML private Label     lblSheetCurrent, lblBidError;
    @FXML private TextField txtBidAmount;
    @FXML private Button    qBtn1, qBtn2, qBtn3, btnConfirmBid;

    /* ══ State ════════════════════════════════════ */
    private User          currentUser;
    private AuctionDetail auction;
    private boolean       watching    = false;
    private boolean       autoBidOn   = false;
    private Timeline      countdownTimer;
    private long          secondsLeft;

    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    /* ══ DashboardController ════════════════════ */
    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    /** Gọi sau khi navigate để truyền dữ liệu phiên đấu giá vào màn hình */
    public void setAuction(AuctionDetail data) {
        this.auction = data;
        Platform.runLater(this::populateUI);
    }

    /* ══ initialize() ════════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        setupChart();
        // Load stub data nếu không được truyền từ ngoài
        if (auction == null) loadStubData();
    }

    /* ── Clock ──────────────────────────────── */
    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /* ── Stub data ──────────────────────────── */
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
        d.currentPrice = 32_500_000L;
        d.startPrice   = 25_000_000L;
        d.minIncrement = 500_000L;
        d.bidCount     = 47;
        d.secondsRemaining = 1122L;  // 18 phút 42 giây
        d.state        = AuctionState.LIVE;

        d.specs.put("CPU",       "Apple M3");
        d.specs.put("RAM",       "16 GB");
        d.specs.put("SSD",       "512 GB");
        d.specs.put("Màn hình",  "14\" Liquid Retina");
        d.specs.put("Tình trạng","99% Like new");
        d.specs.put("Bảo hành",  "đến 3/2026");

        d.bidHistory.add(new BidEntry("bidder_hn","BH","2p trước","#0C447C22","#85B7EB",32_500_000L,true));
        d.bidHistory.add(new BidEntry("nguyen_a", "NA","8p trước","#26215C22","#AFA9EC",31_000_000L,false));
        d.bidHistory.add(new BidEntry("tran_minh","TM","15p trước","#04342C22","#5DCAA5",29_500_000L,false));

        // Price history: index → price (triệu)
        long[] prices = {25,25,26,26,27,28,28,29,29,30,31,31,32,32,33};
        for (int i = 0; i < prices.length; i++) {
            d.priceHistory.add(new long[]{i, prices[i] * 1_000_000L});
        }

        auction = d;
        populateUI();
    }

    /* ══ Populate UI ══════════════════════════════ */
    private void populateUI() {
        if (auction == null) return;

        // Hero icon
        lblHeroIcon.setText(categoryIcon(auction.category));
        lblCategory.setText(auction.category);

        // Image dots (stub: 3 dots)
        dotRow.getChildren().clear();
        for (int i = 0; i < 3; i++) {
            Rectangle dot = new Rectangle(i == 0 ? 12 : 5, 5);
            dot.setArcWidth(3); dot.setArcHeight(3);
            dot.setStyle(i == 0
                    ? "-fx-fill: #EF9F27;"
                    : "-fx-fill: #ffffff22;");
            dotRow.getChildren().add(dot);
        }

        // Name & ID
        lblItemName.setText(auction.name);
        lblItemId.setText("#" + auction.id + " · Đăng 2 giờ trước");

        // Seller
        lblSellerInitial.setText(auction.sellerInitials);
        lblSellerName.setText(auction.sellerName);
        lblSellerRating.setText("★ " + auction.sellerRating);

        // Price
        updatePriceUI();

        // Timer
        secondsLeft = auction.secondsRemaining;
        startCountdown();

        // Chart
        renderChart(auction.priceHistory);

        // Bid history
        renderBidHistory(auction.bidHistory);

        // Description
        lblDescription.setText(auction.description);

        // Specs
        renderSpecs(auction.specs);

        // Min bid hint
        long minBid = auction.currentPrice + auction.minIncrement;
        lblMinBid.setText("≥ " + formatShort(minBid));

        // Sheet
        lblSheetCurrent.setText("Giá hiện tại: " + formatPrice(auction.currentPrice)
                + " · Tối thiểu: " + formatPrice(minBid));

        // Quick bid buttons
        long[] quicks = { minBid, minBid + auction.minIncrement * 2, minBid + auction.minIncrement * 5 };
        qBtn1.setText(formatShort(quicks[0]));
        qBtn2.setText(formatShort(quicks[1]));
        qBtn3.setText(formatShort(quicks[2]));

        // Quick bid tag values
        qBtn1.setUserData(quicks[0]);
        qBtn2.setUserData(quicks[1]);
        qBtn3.setUserData(quicks[2]);

        // State-specific UI
        applyStateUI();
    }

    private void updatePriceUI() {
        switch (auction.state) {
            case LIVE -> {
                lblPriceLabel.setText("Giá hiện tại");
                lblPrice.getStyleClass().removeAll("price-val-ended");
                if (!lblPrice.getStyleClass().contains("price-val"))
                    lblPrice.getStyleClass().add("price-val");
                lblPrice.setText(formatPrice(auction.currentPrice));
            }
            case OPEN -> {
                lblPriceLabel.setText("Giá khởi điểm");
                lblPrice.setText(formatPrice(auction.startPrice));
            }
            case ENDED -> {
                lblPriceLabel.setText("Giá bán cuối");
                lblPrice.getStyleClass().removeAll("price-val");
                lblPrice.getStyleClass().add("price-val-ended");
                lblPrice.setText(formatPrice(auction.currentPrice));
            }
        }
        lblStartPrice.setText("Khởi điểm: " + formatPrice(auction.startPrice));
        lblBidCount.setText(String.valueOf(auction.bidCount));
    }

    private void applyStateUI() {
        switch (auction.state) {
            case LIVE -> {
                lblTimerKey.setText("Kết thúc sau");
                btnPlaceBid.setDisable(false);
                btnPlaceBid.setText("Đặt giá");
            }
            case OPEN -> {
                lblTimerKey.setText("Bắt đầu sau");
                btnPlaceBid.setDisable(true);
                btnPlaceBid.setText("Chưa mở");
            }
            case ENDED -> {
                lblTimerKey.setText("Đã kết thúc");
                lblHours.setText("00"); lblMins.setText("00"); lblSecs.setText("00");
                timerBar.setProgress(0);
                btnPlaceBid.setDisable(true);
                btnPlaceBid.setText("Đã kết thúc");
                if (countdownTimer != null) countdownTimer.stop();
            }
        }
    }

    /* ══ Countdown timer ════════════════════════ */
    private void startCountdown() {
        if (countdownTimer != null) countdownTimer.stop();
        if (auction.state == AuctionState.ENDED) return;

        long totalSecs = auction.secondsRemaining;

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
            lblHours.setText(String.format("%02d", h));
            lblMins.setText(String.format("%02d",  m));
            lblSecs.setText(String.format("%02d",  s));

            double ratio = totalSecs > 0 ? (double) secondsLeft / totalSecs : 0;
            timerBar.setProgress(ratio);

            // Urgent: đổi màu thanh timer khi < 5 phút
            if (secondsLeft <= 300) {
                timerBar.getStyleClass().add("timer-progress-urgent");
            }
        }));
        countdownTimer.setCycleCount(Timeline.INDEFINITE);
        countdownTimer.play();
    }

    /* ══ Price chart ════════════════════════════ */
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

    private void renderChart(List<long[]> history) {
        priceChart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (long[] point : history) {
            series.getData().add(new XYChart.Data<>(String.valueOf(point[0]), point[1]));
        }
        priceChart.getData().add(series);

        // Style the line after adding
        Platform.runLater(() -> {
            if (!series.getData().isEmpty()) {
                series.getNode().setStyle("-fx-stroke: #EF9F27; -fx-stroke-width: 2;");
            }
        });
    }

    /* ══ Bid history ════════════════════════════ */
    private void renderBidHistory(List<BidEntry> bids) {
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

        // Avatar
        StackPane av = new StackPane();
        av.getStyleClass().add("bid-av");
        av.setStyle("-fx-background-color: " + bid.avatarBg + "; -fx-background-radius: 7;");
        av.setMinSize(24, 24); av.setMaxSize(24, 24);
        Label avLbl = new Label(bid.initials);
        avLbl.setStyle("-fx-text-fill: " + bid.avatarColor + "; -fx-font-size: 9px; -fx-font-weight: bold;");
        av.getChildren().add(avLbl);

        // Username
        Label uname = new Label(bid.username);
        uname.getStyleClass().add("bid-username");
        HBox.setHgrow(uname, Priority.ALWAYS);

        // Time
        Label time = new Label(bid.timeAgo);
        time.getStyleClass().add("bid-time");

        // Amount
        Label amount = new Label(formatShort(bid.amount));
        amount.getStyleClass().add("bid-amount");

        // Badge
        Label badge = new Label(bid.isLeading ? "Dẫn đầu" : "Bị vượt");
        badge.getStyleClass().addAll("bid-badge", bid.isLeading ? "bb-lead" : "bb-behind");

        row.getChildren().addAll(av, uname, time, amount, badge);
        return row;
    }

    /* ══ Specs grid ══════════════════════════════ */
    private void renderSpecs(Map<String, String> specs) {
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
        // Make columns equal width
        if (specsGrid.getColumnConstraints().isEmpty()) {
            specsGrid.getColumnConstraints().addAll(
                    new ColumnConstraints(Double.MIN_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                            Priority.ALWAYS, javafx.geometry.HPos.LEFT, true),
                    new ColumnConstraints(Double.MIN_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                            Priority.ALWAYS, javafx.geometry.HPos.LEFT, true)
            );
        }
    }

    /* ══ Toggle watch ════════════════════════════ */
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

    /* ══ Toggle auto-bid ════════════════════════ */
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

    /* ══ Range buttons ════════════════════════════ */
    @FXML
    private void onRange(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{rangeAll, range1h, range30m}) {
            b.getStyleClass().remove("range-on");
        }
        clicked.getStyleClass().add("range-on");
        // TODO: filter chart data by range
    }

    /* ══ Bid sheet ════════════════════════════════ */
    @FXML
    private void onOpenBidInput() {
        if (auction.state != AuctionState.LIVE) return;
        txtBidAmount.clear();
        lblBidError.setVisible(false);
        lblBidError.setManaged(false);
        bidOverlay.setVisible(true);
        bidOverlay.setManaged(true);
    }

    @FXML private void onPlaceBid() { onOpenBidInput(); }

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

        // TODO: gọi AuctionService.placeBid(auction.id, amount, currentUser.getId())
        // Cập nhật UI ngay (optimistic update)
        auction.currentPrice = amount;
        auction.bidCount++;
        String myInitials = currentUser != null ? "ME" : "ME";
        auction.bidHistory.add(0, new BidEntry(
                currentUser != null ? currentUser.getUsername() : "me",
                myInitials, "vừa xong",
                "#EF9F2720", "#EF9F27",
                amount, true));
        // Cập nhật trạng thái Dẫn đầu/Bị vượt
        for (int i = 1; i < auction.bidHistory.size(); i++) {
            auction.bidHistory.get(i).isLeading = false;
        }
        // Cập nhật lịch sử giá
        auction.priceHistory.add(new long[]{auction.priceHistory.size(), amount});

        hideBidSheet();
        updatePriceUI();
        renderBidHistory(auction.bidHistory.subList(0, Math.min(5, auction.bidHistory.size())));
        renderChart(auction.priceHistory);

        long newMin = amount + auction.minIncrement;
        lblMinBid.setText("≥ " + formatShort(newMin));
        lblSheetCurrent.setText("Giá hiện tại: " + formatPrice(amount)
                + " · Tối thiểu: " + formatPrice(newMin));
        qBtn1.setUserData(newMin);
        qBtn2.setUserData(newMin + auction.minIncrement * 2);
        qBtn3.setUserData(newMin + auction.minIncrement * 5);
    }

    @FXML private void onCancelBid() { hideBidSheet(); }

    @FXML
    private void onOverlayClick(MouseEvent e) {
        if (e.getTarget() == bidOverlay) hideBidSheet();
    }

    private void hideBidSheet() {
        bidOverlay.setVisible(false);
        bidOverlay.setManaged(false);
    }

    private void showBidError(String msg) {
        lblBidError.setText(msg);
        lblBidError.setVisible(true);
        lblBidError.setManaged(true);
    }

    /* ══ View all bids ════════════════════════════ */
    @FXML private void onViewAllBids()  { /* TODO: navigate to full bid history screen */ }
    @FXML private void onViewSeller()   { /* TODO: navigate to seller profile */ }
    @FXML private void onShare()        { /* TODO: share auction link */ }

    /* ══ Navigation ══════════════════════════════ */
    @FXML
    private void onBack() {
        if (countdownTimer != null) countdownTimer.stop();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/AuctionList.fxml"));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null) dc.setCurrentUser(currentUser);
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /* ══ Helpers ══════════════════════════════════ */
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
}