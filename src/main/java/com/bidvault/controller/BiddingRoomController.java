package com.bidvault.controller;

import com.bidvault.controller.MainShellController;

import com.bidvault.domain.user.User;
import com.bidvault.service.AuctionService;
import com.bidvault.networking.ServerClient;
import com.bidvault.networking.Message;
import com.bidvault.networking.MessageType;
import com.bidvault.networking.Response;
import com.bidvault.util.UI;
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

public class BiddingRoomController implements DashboardController, ShellAware {

    // Các ngưỡng hiển thị cảnh báo khi phiên sắp kết thúc.
    private static final long SNIPE_THRESHOLD = 120;

    private static final long SNIPE_EXTEND    = 180;

    private static final int  MAX_FEED_ITEMS  = 30;

    private static final int  LEADERBOARD_SIZE = 4;

    public enum RoomState { LIVE, OPEN, ENDED }

    public static class BidEntry {

        public String username;

        public String initials;

        public String avatarBg;

        public String avatarColor;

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

        public String     auctionId;

        public String     itemName;

        public String     sellerName;

        public String     sellerId;

        public String     itemDescription = "";

        public long       currentPrice;

        public long       startPrice;

        public long       minIncrement;

        public int        bidCount;

        public int        viewers;

        public long       secondsRemaining;

        public RoomState  state;

        public String     myUsername;

        public List<BidEntry>    bidHistory   = new ArrayList<>();

        public List<long[]>      priceHistory = new ArrayList<>();

        public boolean autoBidEnabled = false;

        public long    autoBidMax     = 0;

        public long    autoBidStep    = 0;
    }

    @FXML private Label  lblClock;

    @FXML private Label  lblAuctionName;

    @FXML private Label  lblAuctionId;

    @FXML private HBox   livePill;

    @FXML private Label  lblCurrentPrice;

    @FXML private Label  lblPriceChange;

    @FXML private Label  lblPriceBase;

    @FXML private Label  lblTimer;

    @FXML private Label  lblBidCount;

    @FXML private Label  lblViewers;

    @FXML private LineChart<String, Number> priceChart;

    @FXML private CategoryAxis xAxis;

    @FXML private NumberAxis   yAxis;

    @FXML private Button rangeAll;

    @FXML private Button range1h;

    @FXML private Button range30m;

    @FXML private Label  lblViewersBadge;

    @FXML private GridPane leaderGrid;

    @FXML private HBox  snipeBanner;

    @FXML private HBox   bidBar;

    @FXML private HBox   sellerBar;

    @FXML private Button btnEndAuction;

    @FXML private Button btnCancelAuction;

    @FXML private Label lblSnipeMsg;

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

    @FXML private VBox  feedList;

    @FXML private Label lblFeedCount;

    @FXML private Label  lblItemDescription;

    @FXML private VBox   descContentBox;

    @FXML private Button btnToggleDesc;

    @FXML private Button  btnAutoBid;

    @FXML private Button  btnPlaceBid;

    @FXML private Label   lblBidVal;

    @FXML private Label   lblMinHint;

    @FXML private StackPane bidSheetOverlay;

    @FXML private Label     lblSheetTitle;

    @FXML private Label     lblSheetInfo;

    @FXML private Label     lblBidErr;

    @FXML private TextField txtBid;

    @FXML private Button    qb1;

    @FXML private Button    qb2;

    @FXML private Button    qb3;

    @FXML private StackPane autoBidOverlay;

    @FXML private TextField txtMaxBid;

    @FXML private TextField txtIncrement;

    @FXML private Label     lblAutoErr;

    private User     currentUser;

    private MainShellController shell;

    private RoomData room;

    private final AuctionService auctionService = AuctionService.getInstance();

    private final ServerClient   serverClient   = ServerClient.getInstance();

    private Consumer<Message> messageListener;

    private Timeline countdownTimer;

    private boolean  snipeBannerShown = false;

    private long     chartPointIndex  = 0;

    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    public void setRoom(RoomData data) {
        this.room = data;

        System.out.println("[BiddingRoom] setRoom — auctionId=" + data.auctionId
                + " currentUser=" + (currentUser != null ? currentUser.getId() : "NULL"));

        messageListener = this::handleServerMessage;

        serverClient.addMessageListener(messageListener);

        Platform.runLater(this::populateUI);
    }

    private void handleServerMessage(Message msg) {
        if (msg.getType() == MessageType.BID_UPDATE) {

            if (msg.getPayload() instanceof com.bidvault.dto.Auction updatedAuction) {

                if (!updatedAuction.getAuctionId().equals(room.auctionId)) return;

                long newPrice = (long) updatedAuction.getCurrentPriceRaw();
                String bidderId = msg.getSenderId();

                boolean isMyBid = currentUser != null
                        && (currentUser.getId().equals(bidderId)
                        || currentUser.getUsername().equals(bidderId));

                String bidderName = msg.getSenderId() != null ? msg.getSenderId() : "Bidder";
                Platform.runLater(() -> {
                    room.currentPrice = newPrice;
                    if (!isMyBid) {

                        String init = bidderName.substring(0, Math.min(2, bidderName.length())).toUpperCase();
                        BidEntry entry = new BidEntry(
                                bidderName, init, UI.AVATAR_BG_OTHER, UI.AVATAR_FG_OTHER,
                                newPrice, "vừa xong", false);
                        applyBidToUI(newPrice, entry);

                        MainShellController.pushNotification(
                                bidderName + " vừa đặt " + String.format("%,.0f₫", (double) newPrice)
                                        + " trong phiên [" + room.itemName + "]");
                    }
                    System.out.println("[BiddingRoom] Realtime: " + bidderName + " đặt " + newPrice);
                });
            }
        } else if (msg.getType() == MessageType.AUCTION_STATUS_CHANGE) {

            Platform.runLater(() -> {
                System.out.println("[BiddingRoom] Trạng thái phiên thay đổi: " + msg.getPayload());
            });
        }
    }

    @FXML
    public void initialize() {
        // Khởi tạo phần UI không phụ thuộc dữ liệu phiên.
        updateClock();
        setupChart();
    }

    @FXML
    private void onReload() {
        if (room != null) Platform.runLater(this::populateUI);
    }

    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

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

    private void populateUI() {
        if (room == null) return;

        lblAuctionName.setText(room.itemName);
        lblAuctionId.setText("#" + room.auctionId + " · " + room.sellerName);

        refreshPriceHero();

        lblBidCount.setText(String.valueOf(room.bidCount));
        lblViewers.setText(String.valueOf(room.viewers));
        lblViewersBadge.setText("● " + room.viewers + " người xem");

        if (lblSeller != null) lblSeller.setText(room.sellerName != null && !room.sellerName.isBlank() ? room.sellerName : "-");
        if (lblCategory != null) lblCategory.setText(resolveCategoryLabel());
        if (lblStartPrice != null) lblStartPrice.setText(formatPrice(room.startPrice));

        if (lblEndTime != null) lblEndTime.setText(room.secondsRemaining > 0 ? "Còn " + formatDuration(room.secondsRemaining) : "Đã kết thúc");

        startCountdown(room.secondsRemaining);

        renderChart(room.priceHistory);

        renderLeaderboard();

        room.bidHistory.forEach(b -> addFeedItem(b, false));
        lblFeedCount.setText(room.bidCount + " bid");

        if (lblItemDescription != null) {
            String desc = (room.itemDescription != null && !room.itemDescription.isBlank())
                    ? room.itemDescription : "Chưa có mô tả sản phẩm.";
            lblItemDescription.setText(desc);
        }

        refreshMinHint();
        applyStateUI();
    }

    private String resolveCategoryLabel() {
        if (room == null || room.auctionId == null) return "-";
        try {

            var auction = new com.bidvault.repository.AuctionRepository().findById(room.auctionId);
            if (auction == null) return "-";

            var item = new com.bidvault.repository.ItemRepository().findById(auction.getItemId());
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

        boolean isAuctionOwner = currentUser != null && room != null
                && room.sellerId != null
                && room.sellerId.equals(currentUser.getId());

        boolean isSeller = (currentUser != null
                && currentUser.getRole() == com.bidvault.domain.user.UserRole.SELLER)
                || isAuctionOwner;

        if (isSeller) {

            if (bidBar    != null) { bidBar.setVisible(false);    bidBar.setManaged(false); }
            if (sellerBar != null) { sellerBar.setVisible(true);  sellerBar.setManaged(true); }
            boolean notLive = room.state != RoomState.LIVE;
            if (btnEndAuction    != null) btnEndAuction.setDisable(notLive);
            if (btnCancelAuction != null) btnCancelAuction.setDisable(notLive);
        } else {

            if (bidBar    != null) { bidBar.setVisible(true);     bidBar.setManaged(true); }
            if (sellerBar != null) { sellerBar.setVisible(false); sellerBar.setManaged(false); }
        }

        switch (room.state) {
            case LIVE -> {
                btnPlaceBid.setDisable(isSeller);
                btnPlaceBid.setText(isSeller ? "Đang chạy" : "Đặt giá");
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
                if (btnEndAuction    != null) btnEndAuction.setDisable(true);
                if (btnCancelAuction != null) btnCancelAuction.setDisable(true);

                lblCurrentPrice.getStyleClass().remove("ph-price");
                lblCurrentPrice.getStyleClass().add("ph-price-ended");
            }
        }
    }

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

            String timerStyle = secsLeft[0] <= 300
                    ? "-fx-text-fill: #E24B4A;"
                    : secsLeft[0] <= 600
                    ? "-fx-text-fill: #EF9F27;"
                    : "-fx-text-fill: #f0ede8;";

            Platform.runLater(() -> {
                lblTimer.setText(display);
                lblTimer.setStyle(timerStyle);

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

    private void extendIfSnipe(long[] secsLeft) {
        if (room.state == RoomState.LIVE && secsLeft[0] <= SNIPE_THRESHOLD) {
            secsLeft[0] += SNIPE_EXTEND;
            snipeBannerShown = false;
        }
    }

    private void setupChart() {
        priceChart.setCreateSymbols(false);
        priceChart.setAnimated(false);
        priceChart.setLegendVisible(false);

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

        xAxis.setLabel("Lượt bid");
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

    private void addChartPoint(long price) {
        if (chartSeries == null) return;
        chartSeries.getData().add(
                new XYChart.Data<>(String.valueOf(chartPointIndex++), price)
        );
        if (chartSeries.getData().size() > 50) {
            chartSeries.getData().remove(0);
        }
    }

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

    private void addFeedItem(BidEntry entry, boolean isNew) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);

        String rowStyle = "feed-item";
        if (isNew && !entry.isMine) rowStyle += " feed-item-new";
        else if (entry.isMine)      rowStyle += " feed-item-mine";
        row.getStyleClass().addAll(rowStyle.split(" "));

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
            feedList.getChildren().add(0, row);
            if (feedList.getChildren().size() > MAX_FEED_ITEMS) {
                feedList.getChildren().remove(feedList.getChildren().size() - 1);
            }
        });
    }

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

            int keep = Math.max(1, totalPoints * 30 / 100);
            filtered = room.priceHistory.subList(totalPoints - keep, totalPoints);
        } else if (clicked == range1h) {

            int keep = Math.max(1, totalPoints * 60 / 100);
            filtered = room.priceHistory.subList(totalPoints - keep, totalPoints);
        } else {
            filtered = room.priceHistory;
        }

        renderChart(new java.util.ArrayList<>(filtered));
    }

    @FXML
    private void onToggleAutoBid() {
        if (!room.autoBidEnabled) {

            txtMaxBid.clear();
            txtIncrement.setText(String.valueOf(room.minIncrement));
            lblAutoErr.setVisible(false);
            lblAutoErr.setManaged(false);
            autoBidOverlay.setVisible(true);
            autoBidOverlay.setManaged(true);
        } else {

            room.autoBidEnabled = false;
            updateAutoBidBtn();
        }
    }

    @FXML
    private void onConfirmAuto() {

        String maxRaw  = txtMaxBid.getText().trim().replaceAll("[^0-9]", "");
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

        if (room.auctionId != null && currentUser != null) {
            final long finalMax  = max;
            final long finalStep = step;
            new Thread(() -> {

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

    @FXML
    private void onPlaceBid() { onOpenBidSheet(); }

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

    public void placeBid(long amount, boolean isMine) {
        // Gửi bid qua server để đảm bảo kiểm tra giá và đồng bộ realtime.
        String myName = (currentUser != null) ? currentUser.getUsername() : "";
        String name   = isMine ? myName : "Bidder";
        String init   = name.substring(0, Math.min(2, name.length())).toUpperCase();

        BidEntry entry = new BidEntry(
                name, init,
                isMine ? UI.AVATAR_BG_MINE : UI.AVATAR_BG_OTHER,
                isMine ? UI.AVATAR_FG_MINE : UI.AVATAR_FG_OTHER,
                amount, "vừa xong", isMine
        );

        System.out.println("[BiddingRoom] placeBid called — amount=" + amount
                + " isMine=" + isMine
                + " auctionId=" + (room != null ? room.auctionId : "NULL")
                + " currentUser=" + (currentUser != null ? currentUser.getId() : "NULL"));

        if (isMine && room.auctionId != null && currentUser != null) {

            System.out.println("[BiddingRoom] Starting DB task...");
            Task<Response> task = new Task<>() {
                @Override
                protected Response call() {

                    return serverClient.placeBidResponse(
                            room.auctionId,
                            currentUser.getId(),
                            (double) amount
                    );
                }
            };

            task.setOnSucceeded(e -> {
                Response response = task.getValue();
                if (response != null && response.isSuccess()) {
                    if (response.getData() instanceof com.bidvault.dto.Auction updated) {

                        long acceptedPrice = (long) updated.getCurrentPriceRaw();
                        entry.amount = acceptedPrice;
                        syncRoomFromAuction(updated);
                        applyAcceptedBidToUI(entry);

                        MainShellController.pushNotification(
                                "✅ Đặt giá " + String.format("%,.0f₫", (double) acceptedPrice)
                                        + " thành công trong phiên [" + room.itemName + "]");
                    } else {

                        room.currentPrice = amount;
                        applyBidToUI(amount, entry);
                        MainShellController.pushNotification(
                                "✅ Đặt giá " + String.format("%,.0f₫", (double) amount)
                                        + " thành công trong phiên [" + room.itemName + "]");
                    }
                } else {

                    String message = response != null && response.getMessage() != null
                            ? response.getMessage()
                            : "Đặt giá thất bại. Vui lòng thử lại.";
                    showBidFailure(message);
                }
            });

            task.setOnFailed(e -> {

                Throwable ex = task.getException();
                String msg = (ex != null && ex.getMessage() != null)
                        ? ex.getMessage()
                        : "Lỗi không xác định";
                showBidFailure(msg);
            });

            new Thread(task, "place-bid").start();

        } else {

            applyBidToUI(amount, entry);
        }
    }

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

    private void syncRoomFromAuction(com.bidvault.dto.Auction updated) {
        room.currentPrice = (long) updated.getCurrentPriceRaw();
        room.bidCount = updated.getBidCount();
        if (updated.getStatus() != null) {

            room.state = switch (updated.getStatus()) {
                case RUNNING -> RoomState.LIVE;
                case OPEN    -> RoomState.OPEN;
                default      -> RoomState.ENDED;
            };
        }
    }

    private void applyAcceptedBidToUI(BidEntry entry) {
        room.bidHistory.add(0, entry);

        for (int i = 1; i < room.bidHistory.size(); i++) {
            BidEntry old = room.bidHistory.get(i);
            if (old.timeAgo.equals("vừa xong")) old.timeAgo = "1p";
        }

        room.priceHistory.add(new long[]{chartPointIndex, room.currentPrice});
        addChartPoint(room.currentPrice);

        refreshPriceHero();
        refreshMinHint();
        renderLeaderboard();
        addFeedItem(entry, true);
        lblBidCount.setText(String.valueOf(room.bidCount));
        lblFeedCount.setText(room.bidCount + " bid");
    }

    private void showBidFailure(String message) {
        Platform.runLater(() -> {
            lblBidErr.setText(message);
            lblBidErr.setVisible(true);
            lblBidErr.setManaged(true);

            bidSheetOverlay.setVisible(true);
            bidSheetOverlay.setManaged(true);
        });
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

                        AuctionService.getInstance().finishAuction(room.auctionId);
                        javafx.application.Platform.runLater(() -> {
                            room.state = RoomState.ENDED;
                            applyStateUI();
                            MainShellController.pushNotification(
                                    "🏁 Phiên đấu giá [" + room.itemName + "] đã kết thúc.");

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
    private void onCancelAuction() {
        if (room == null || room.auctionId == null) return;

        javafx.scene.control.Alert confirm = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Dừng phiên");
        confirm.setHeaderText("Dừng phiên: " + room.itemName + "?");
        confirm.setContentText("Phiên sẽ bị hủy — không có người thắng, không có giao dịch nào.");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == javafx.scene.control.ButtonType.OK) {
                new Thread(() -> {
                    try {

                        AuctionService.getInstance().cancelAuction(room.auctionId);
                        javafx.application.Platform.runLater(() -> {
                            room.state = RoomState.ENDED;
                            applyStateUI();
                            MainShellController.pushNotification(
                                    "❌ Phiên đấu giá [" + room.itemName + "] đã bị dừng và hủy.");
                            new javafx.scene.control.Alert(
                                    javafx.scene.control.Alert.AlertType.INFORMATION,
                                    "Phiên đấu giá đã bị dừng.").showAndWait();
                        });
                    } catch (Exception e) {
                        javafx.application.Platform.runLater(() ->
                                new javafx.scene.control.Alert(
                                        javafx.scene.control.Alert.AlertType.ERROR,
                                        "Lỗi: " + e.getMessage()).showAndWait()
                        );
                    }
                }, "cancel-auction").start();
            }
        });
    }

    @FXML
    private void onBack() {

        if (messageListener != null) {
            serverClient.removeMessageListener(messageListener);
            messageListener = null;
        }
        stopAll();

        try {
            if (shell != null) {

                shell.loadScreen("/fxml/Dashboard.fxml");
            } else {

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Dashboard.fxml"));
                Parent root = loader.load();
                Object ctrl = loader.getController();
                if (ctrl instanceof DashboardController dc && currentUser != null) dc.setCurrentUser(currentUser);
                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight()));
            }
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    private void stopAll() {
        if (countdownTimer != null) countdownTimer.stop();
    }

    public void onClose() { stopAll(); }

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
