package com.bidvault.controller;

import com.bidvault.controller.MainShellController;

import com.bidvault.USER_HIERACHY.User;
import com.bidvault.service.AuctionService;
import com.bidvault.NETWORKING.ServerClient;
import com.bidvault.NETWORKING.Message;
import com.bidvault.NETWORKING.MessageType;
import java.util.function.Consumer;
import javafx.concurrent.Task;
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
        public String     itemDescription = "";   // mô tả sản phẩm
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
    @FXML private HBox   bidBar;      // thanh đặt giá — ẩn với seller
    @FXML private HBox   sellerBar;   // thanh kết thúc phiên — chỉ hiện với seller
    @FXML private Button btnEndAuction;
    @FXML private Label lblSnipeMsg;

    // New desktop FXML fields
    @FXML private Label  liveDot;
    @FXML private Label  lblCategoryBadge;
    @FXML private VBox   bidderPanel;
    @FXML private VBox   sellerPanel;
    @FXML private VBox   autoBidConfig;
    @FXML private Label  lblBidError;
    @FXML private Label  lblMinBid;
    @FXML private VBox   leaderList;
    @FXML private Label  lblSeller;
    @FXML private Label  lblCategory;
    @FXML private Label  lblStartPrice;
    @FXML private Label  lblEndTime;


    // Feed
    @FXML private VBox  feedList;
    @FXML private Label lblFeedCount;

    // Description
    @FXML private Label  lblItemDescription;
    @FXML private VBox   descContentBox;
    @FXML private Button btnToggleDesc;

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
    private final AuctionService auctionService = AuctionService.getInstance();
    private final ServerClient   serverClient   = ServerClient.getInstance();
    /** Listener nhận BID_UPDATE từ Server realtime — lưu lại để removeListener khi đóng */
    private Consumer<Message> messageListener;
    private Timeline countdownTimer;
    private boolean  snipeBannerShown = false;
    private long     chartPointIndex  = 0;

    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    /* ══ DashboardController ════════════════════ */
    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    /** Gọi sau setCurrentUser() để truyền dữ liệu phiên và render UI */
    public void setRoom(RoomData data) {
        this.room = data;
        System.out.println("[BiddingRoom] setRoom — auctionId=" + data.auctionId
                + " currentUser=" + (currentUser != null ? currentUser.getId() : "NULL"));

        // Đăng ký nhận BID_UPDATE realtime từ Server
        messageListener = this::handleServerMessage;
        serverClient.addMessageListener(messageListener);

        Platform.runLater(this::populateUI);
    }

    /**
     * Xử lý Message push từ Server — cập nhật UI realtime khi có bid mới từ người khác.
     * Được gọi bởi ServerClient listener thread → phải dùng Platform.runLater để update JavaFX.
     */
    private void handleServerMessage(Message msg) {
        if (msg.getType() == MessageType.BID_UPDATE) {
            // Payload là Auction mới nhất với giá cập nhật
            if (msg.getPayload() instanceof com.bidvault.model.Auction updatedAuction) {
                if (!updatedAuction.getAuctionId().equals(room.auctionId)) return;

                // Lấy giá mới từ Auction
                long newPrice = (long) updatedAuction.getCurrentPriceRaw();
                String bidderId = msg.getSenderId();

                // Không tự cập nhật bid của chính mình (đã xử lý trong placeBid)
                boolean isMyBid = currentUser != null && currentUser.getId().equals(bidderId);

                Platform.runLater(() -> {
                    // bidderName = username Server gửi trong senderId
                    String bidderName = msg.getSenderId() != null ? msg.getSenderId() : "Unknown";
                    Platform.runLater(() -> {
                        room.currentPrice = newPrice;
                        if (!isMyBid) {
                            String nm   = bidderName;
                            String init = nm.substring(0, Math.min(2, nm.length())).toUpperCase();
                            BidEntry entry = new BidEntry(
                                    nm, init, "#0C447C22", "#85B7EB",
                                    newPrice, "vừa xong", false);
                            applyBidToUI(newPrice, entry);
                            // Push thông báo hệ thống
                            MainShellController.pushNotification(
                                    nm + " vừa đặt " + String.format("%,.0f₫", (double)newPrice)
                                            + " trong phiên [" + room.itemName + "]");
                        }
                        System.out.println("[BiddingRoom] Realtime: " + bidderName + " đặt " + newPrice);
                    });
                });
            }
        } else if (msg.getType() == MessageType.AUCTION_STATUS_CHANGE) {
            // Phiên kết thúc → thông báo UI
            Platform.runLater(() -> {
                System.out.println("[BiddingRoom] Trạng thái phiên thay đổi: " + msg.getPayload());
            });
        }
    }

    /* ══ initialize() ════════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        setupChart();
        // KHÔNG gọi loadStubData() ở đây
        // setRoom() sẽ được gọi sau initialize() và trigger populateUI()
    }

    @FXML
    private void onReload() {
        if (room != null) Platform.runLater(this::populateUI);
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
        d.itemDescription = "MacBook Pro 14\" chip M3, RAM 16GB, SSD 512GB màu Space Black. "
                + "Mua tháng 3/2024, còn bảo hành Apple Care đến 3/2026. "
                + "Máy 99%, không trầy xước, đầy đủ phụ kiện gốc.";
        d.currentPrice  = 32_500_000L;
        d.startPrice    = 25_000_000L;
        d.minIncrement  = 500_000L;
        d.bidCount      = 47;
        d.viewers       = 12;
        d.secondsRemaining = 1122L;
        d.state         = RoomState.LIVE;
        d.myUsername    = currentUser != null ? currentUser.getUsername() : "nguyen_a";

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
        if (lblSeller != null) lblSeller.setText(room.sellerName != null && !room.sellerName.isBlank() ? room.sellerName : "-");
        if (lblCategory != null) lblCategory.setText(resolveCategoryLabel());
        if (lblStartPrice != null) lblStartPrice.setText(formatPrice(room.startPrice));
        if (lblEndTime != null) lblEndTime.setText(room.secondsRemaining > 0 ? "Còn " + formatDuration(room.secondsRemaining) : "Đã kết thúc");

        // Countdown
        startCountdown(room.secondsRemaining);

        // Chart
        renderChart(room.priceHistory);

        // Leaderboard
        renderLeaderboard();

        // Feed
        room.bidHistory.forEach(b -> addFeedItem(b, false));
        lblFeedCount.setText(room.bidCount + " bid");

        // Description
        if (lblItemDescription != null) {
            String desc = (room.itemDescription != null && !room.itemDescription.isBlank())
                    ? room.itemDescription : "Chưa có mô tả sản phẩm.";
            lblItemDescription.setText(desc);
        }

        // Bottom bar
        refreshMinHint();
        applyStateUI();
    }

    private String resolveCategoryLabel() {
        if (room == null || room.auctionId == null) return "-";
        try {
            var auction = new com.bidvault.DATA.AuctionRepository().findById(room.auctionId);
            if (auction == null) return "-";
            var item = new com.bidvault.DATA.ItemRepository().findById(auction.getItemId());
            if (item == null || item.getCategory() == null) return "-";
            return switch (item.getCategory()) {
                case ELECTRONICS -> "Điện tử";
                case ART -> "Nghệ thuật";
                case VEHICLE -> "Xe";
                default -> "Khác";
            };
        } catch (Exception ignored) {
            return "-";
        }
    }

    private String formatDuration(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        return h > 0 ? h + "g " + m + "p" : m + "p";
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
        // Kiểm tra role — seller không được đặt giá
        boolean isSeller = currentUser != null
                && currentUser.getRole() == com.bidvault.USER_HIERACHY.UserRole.SELLER;

        if (isSeller) {
            // Ẩn hoàn toàn bid bar, hiện seller bar
            if (bidBar    != null) { if (bidBar != null) bidBar.setVisible(false);    if (bidBar != null) bidBar.setManaged(false); }
            if (sellerBar != null) { if (sellerBar != null) sellerBar.setVisible(true);  if (sellerBar != null) sellerBar.setManaged(true); }
            // Seller chỉ có thể kết thúc khi phiên đang LIVE
            if (btnEndAuction != null)
                btnEndAuction.setDisable(room.state != RoomState.LIVE);
        } else {
            // Bidder: ẩn seller bar, hiện bid bar
            if (bidBar    != null) { if (bidBar != null) bidBar.setVisible(true);     if (bidBar != null) bidBar.setManaged(true); }
            if (sellerBar != null) { if (sellerBar != null) sellerBar.setVisible(false); if (sellerBar != null) sellerBar.setManaged(false); }
        }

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
                if (btnEndAuction != null) btnEndAuction.setDisable(true);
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

        if (room == null || room.priceHistory.isEmpty()) return;

        java.util.List<long[]> filtered;
        int totalPoints = room.priceHistory.size();

        if (clicked == range30m) {
            // Giữ lại 30% điểm cuối (đại diện 30 phút gần nhất)
            int keep = Math.max(1, totalPoints * 30 / 100);
            filtered = room.priceHistory.subList(totalPoints - keep, totalPoints);
        } else if (clicked == range1h) {
            // Giữ lại 60% điểm cuối (đại diện 1 giờ gần nhất)
            int keep = Math.max(1, totalPoints * 60 / 100);
            filtered = room.priceHistory.subList(totalPoints - keep, totalPoints);
        } else {
            // rangeAll — hiển thị toàn bộ lịch sử giá
            filtered = room.priceHistory;
        }

        renderChart(new java.util.ArrayList<>(filtered));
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

        // Lưu auto-bid vào DB qua Server (persist qua restart)
        if (room.auctionId != null && currentUser != null) {
            final long finalMax  = max;
            final long finalStep = step;
            new Thread(() -> {
                com.bidvault.NETWORKING.Request req =
                        new com.bidvault.NETWORKING.Request(
                                com.bidvault.NETWORKING.RequestType.SET_AUTO_BID);
                req.addParam("auctionId", room.auctionId);
                req.addParam("maxBid",    (double) finalMax);
                req.addParam("increment", (double) finalStep);
                req.setUserId(currentUser.getId());
                // Gửi qua ServerClient (có Server thì Socket, không thì local)
                boolean ok = serverClient.saveAutoBid(
                        room.auctionId, currentUser.getId(),
                        (double) finalMax, (double) finalStep);
                System.out.println("[BiddingRoom] Auto-bid saved: " + ok
                        + " max=" + finalMax + " step=" + finalStep);
            }, "save-autobid").start();
        }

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
        System.out.println("[DEBUG] onOpenBidSheet called, state=" + (room != null ? room.state : "room=NULL"));
        if (room.state != RoomState.LIVE) { System.out.println("[DEBUG] BLOCKED: state not LIVE"); return; }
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

    /** Alias cho FXML mới dùng onPlaceBid thay vì onOpenBidSheet */
    @FXML
    private void onPlaceBid() { onOpenBidSheet(); }

    /** Alias cho FXML mới dùng onQuickBid thay vì onQuick */
    @FXML
    private void onQuickBid(javafx.event.ActionEvent e) { onQuick(e); }

    @FXML
    private void onConfirmBid() {
        System.out.println("[DEBUG] onConfirmBid called");
        String raw = txtBid.getText().trim().replaceAll("[^0-9]", "");
        if (raw.isBlank()) { showBidErr("Vui lòng nhập số tiền"); return; }

        long amount;
        try { amount = Long.parseLong(raw); }
        catch (NumberFormatException ex) { showBidErr("Số tiền không hợp lệ"); return; }

        long minBid = room.currentPrice + room.minIncrement;
        if (amount < minBid) {
            showBidErr("Giá đặt phải ≥ " + formatPrice(minBid)); return;
        }

        System.out.println("[DEBUG] Calling placeBid amount=" + amount);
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
        String myName = (currentUser != null) ? currentUser.getUsername() : "guest";
        String name   = isMine ? myName : "bidder_unknown";
        String init   = name.substring(0, Math.min(2, name.length())).toUpperCase();

        BidEntry entry = new BidEntry(
                name, init,
                isMine ? "#3B6D1118" : "#0C447C22",
                isMine ? "#97C459"   : "#85B7EB",
                amount, "vừa xong", isMine
        );

        System.out.println("[BiddingRoom] placeBid called — amount=" + amount
                + " isMine=" + isMine
                + " auctionId=" + (room != null ? room.auctionId : "NULL")
                + " currentUser=" + (currentUser != null ? currentUser.getId() : "NULL"));

        if (isMine && room.auctionId != null && currentUser != null) {
            System.out.println("[BiddingRoom] Starting DB task...");
            // ── Gọi DB trên background thread ──────────────────
            Task<Boolean> task = new Task<>() {
                @Override
                protected Boolean call() {
                    // Gọi qua ServerClient: nếu có Server → Socket, không thì local
                    return serverClient.placeBid(
                            room.auctionId,
                            currentUser.getId(),
                            (double) amount
                    );
                }
            };

            task.setOnSucceeded(e -> {
                if (task.getValue()) {
                    // DB lưu thành công → cập nhật UI
                    applyBidToUI(amount, entry);
                } else {
                    // Không thành công (lỗi logic)
                    Platform.runLater(() ->
                            showBidErr("Đặt giá thất bại. Vui lòng thử lại.")
                    );
                }
            });

            task.setOnFailed(e -> {
                // Lỗi exception (giá thấp, phiên đóng...)
                String msg = task.getException() != null
                        ? task.getException().getMessage()
                        : "Lỗi không xác định";
                Platform.runLater(() -> showBidErr(msg));
            });

            new Thread(task, "place-bid").start();

        } else {
            // Bid từ người khác (realtime feed) → cập nhật UI trực tiếp
            applyBidToUI(amount, entry);
        }
    }

    /** Cập nhật toàn bộ UI sau khi bid được chấp nhận */
    private void applyBidToUI(long amount, BidEntry entry) {
        room.currentPrice = amount;
        room.bidCount++;
        room.bidHistory.add(0, entry);

        for (int i = 1; i < room.bidHistory.size(); i++) {
            BidEntry old = room.bidHistory.get(i);
            if (old.timeAgo.equals("vừa xong")) old.timeAgo = "1p";
        }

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
    private void onToggleDescription() {
        if (descContentBox == null || btnToggleDesc == null) return;
        boolean visible = descContentBox.isVisible();
        descContentBox.setVisible(!visible);
        descContentBox.setManaged(!visible);
        btnToggleDesc.setText(visible ? "Xem thêm" : "Thu gọn");
    }

    @FXML
    private void onEndAuction() {
        if (room == null || room.auctionId == null) return;

        javafx.scene.control.Alert confirm = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Kết thúc phiên");
        confirm.setHeaderText("Kết thúc phiên: " + room.itemName + "?");
        confirm.setContentText("Người đang dẫn đầu sẽ là người thắng cuộc.");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == javafx.scene.control.ButtonType.OK) {
                new Thread(() -> {
                    try {
                        // Gọi AuctionService để đóng phiên
                        AuctionService.getInstance().finishAuction(room.auctionId);
                        javafx.application.Platform.runLater(() -> {
                            // Broadcast trạng thái mới đến tất cả client
                            room.state = RoomState.ENDED;
                            applyStateUI();
                            javafx.scene.control.Alert done = new javafx.scene.control.Alert(
                                    javafx.scene.control.Alert.AlertType.INFORMATION,
                                    "Phiên đấu giá đã kết thúc.");
                            done.showAndWait();
                        });
                    } catch (Exception e) {
                        javafx.application.Platform.runLater(() ->
                                new javafx.scene.control.Alert(
                                        javafx.scene.control.Alert.AlertType.ERROR,
                                        "Lỗi: " + e.getMessage()).showAndWait()
                        );
                    }
                }, "end-auction").start();
            }
        });
    }

    @FXML
    private void onBack() {
        // Hủy listener realtime trước khi rời màn hình
        if (messageListener != null) {
            serverClient.removeMessageListener(messageListener);
            messageListener = null;
        }
        stopAll();
        try {
            // Navigate back — nếu MainShell thì dùng shell, không thì fallback
            Stage stage = (Stage) lblClock.getScene().getWindow();
            // Try load MainShell
            try {
                FXMLLoader shellLoader = new FXMLLoader(getClass().getResource("/fxml/MainShell.fxml"));
                Parent shellRoot = shellLoader.load();
                MainShellController shell = shellLoader.getController();
                shell.setCurrentUser(currentUser);
                stage.setScene(new Scene(shellRoot, stage.getWidth(), stage.getHeight()));
            } catch (Exception ex2) {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Dashboard.fxml"));
                Parent root = loader.load();
                Object ctrl = loader.getController();
                if (ctrl instanceof DashboardController dc && currentUser != null) dc.setCurrentUser(currentUser);
                stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight()));
            }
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
