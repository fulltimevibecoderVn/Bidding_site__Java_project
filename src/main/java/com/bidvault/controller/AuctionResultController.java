package com.bidvault.controller;

import com.bidvault.domain.user.User;
import com.bidvault.util.UI;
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
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.text.NumberFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class AuctionResultController implements DashboardController, ShellAware {

    public enum ResultState {

        SOLD,

        PENDING,

        CANCELED
    }

    public static class BidRecord {

        public String username;

        public String initials;

        public String avatarBg;

        public String avatarColor;

        public long   amount;

        public int    rank;

        public BidRecord(String username, String initials,
                         String avatarBg, String avatarColor,
                         long amount, int rank) {
            this.username = username; this.initials = initials;
            this.avatarBg = avatarBg; this.avatarColor = avatarColor;
            this.amount = amount; this.rank = rank;
        }
    }

    public enum PaymentStep {

        CONFIRM,

        PAYMENT,

        SHIPPING,

        DONE
    }

    public static class ResultData {

        public String      auctionId;

        public String      itemName;

        public String      sellerName;

        public long        soldPrice;

        public long        startPrice;

        public int         bidCount;

        public int         participantCount;

        public String      duration;

        public ResultState state;

        public String      cancelReason;

        public String      cancelTime;

        public String winnerUsername;

        public String winnerInitials;

        public String winnerEmail;

        public String winnerPhone;

        public String winnerCity;

        public String winnerRating;

        public PaymentStep paymentStep;

        public String      paymentMethod;

        public List<BidRecord> topBidders   = new ArrayList<>();

        public List<long[]>    priceHistory = new ArrayList<>();

        public List<String[]>  timeline     = new ArrayList<>();
    }

    @FXML private Label  lblClock;

    @FXML private Label  lblPageTitle;

    @FXML private Label  lblResultIcon;

    @FXML private Label  lblResultStatus;

    @FXML private Label  lblSoldPrice;

    @FXML private Label  lblItemSub;

    @FXML private HBox   profitBadge;

    @FXML private Label  lblProfit;

    @FXML private Label  lblBidCount;

    @FXML private Label  lblParticipants;

    @FXML private Label  lblDuration;

    @FXML private VBox soldSection;

    @FXML private VBox canceledSection;

    @FXML private VBox     winnerCard;

    @FXML private Label    lblWinnerInitial;

    @FXML private Label    lblWinnerName;

    @FXML private Label    lblWinnerRating;

    @FXML private GridPane winnerInfoGrid;

    @FXML private Label       lblPayAmount;

    @FXML private Label       lblPayMethod;

    @FXML private Label       lblPayStatus;

    @FXML private ProgressBar payProgress;

    @FXML private HBox        payStepRow;

    @FXML private Button      btnConfirmReceived;

    @FXML private LineChart<String, Number> bidChart;

    @FXML private CategoryAxis xAxis;

    @FXML private NumberAxis   yAxis;

    @FXML private VBox         topBidderList;

    @FXML private VBox timelineBox;

    @FXML private Label lblCancelReason;

    @FXML private Label lblCancelTime;

    private User       currentUser;

    private MainShellController shell;

    private ResultData data;

    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    private static final String[] PAY_STEP_LABELS = {"Xác nhận", "Thanh toán", "Giao hàng", "Hoàn tất"};

    private static final double[] PAY_STEP_PROGRESS = {0.15, 0.4, 0.7, 1.0};

    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    public void setResultData(ResultData result) {
        this.data = result;
        Platform.runLater(this::populateUI);
    }

    @FXML
    public void initialize() {
        updateClock();
        setupChart();
        if (data == null) {
            data = new ResultData();
            data.itemName = "";
            data.sellerName = "";
            data.state = ResultState.PENDING;
        }
    }

    @FXML
    private void onReload() {
        if (currentUser != null) setCurrentUser(currentUser);
    }

    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    private void loadStubData() {
        ResultData d = new ResultData();
        d.auctionId        = "AUC-2024-001";
        d.itemName         = "MacBook Pro M3 14\" 512GB";
        d.soldPrice        = 32_500_000L;
        d.startPrice       = 25_000_000L;
        d.bidCount         = 47;
        d.participantCount = 12;
        d.duration         = "2g 04p";
        d.state            = ResultState.SOLD;

        d.winnerUsername   = "bidder_hn";
        d.winnerInitials   = "BH";
        d.winnerEmail      = "bidder_hn@email.com";
        d.winnerPhone      = "0901 234 ***";
        d.winnerCity       = "Hà Nội, VN";
        d.winnerRating     = "★ 4.8 · Thành viên từ 2023";
        d.paymentStep      = PaymentStep.PAYMENT;
        d.paymentMethod    = "Chờ xác nhận";

        d.topBidders.add(new BidRecord("bidder_hn","BH",UI.AVATAR_BG_MINE, UI.AVATAR_FG_MINE, 32_500_000L,1));
        d.topBidders.add(new BidRecord("nguyen_a", "NA",UI.AVATAR_BG_OTHER,UI.AVATAR_FG_OTHER,31_000_000L,2));
        d.topBidders.add(new BidRecord("tran_minh","TM",UI.AVATAR_BG_OTHER,UI.AVATAR_FG_OTHER,29_500_000L,3));

        long[] pts = {25,25,26,27,28,28,29,30,31,31,32,32,33};
        for (int i = 0; i < pts.length; i++) d.priceHistory.add(new long[]{i, pts[i]*1_000_000L});

        d.timeline.add(new String[]{"Phiên bắt đầu", "47 bid được đặt trong 2 giờ", "14/12 08:00", "done"});
        d.timeline.add(new String[]{"Phiên kết thúc", "bidder_hn thắng với 32.500.000đ", "14/12 10:04", "done"});
        d.timeline.add(new String[]{"Thông báo người thắng", "Email xác nhận đã gửi", "14/12 10:05", "done"});
        d.timeline.add(new String[]{"Chờ thanh toán", "Hạn 3 ngày kể từ khi kết thúc", "...", "active"});
        d.timeline.add(new String[]{"Giao hàng", "", "", "idle"});
        d.timeline.add(new String[]{"Hoàn tất", "", "", "idle"});

        data = d;
        populateUI();
    }

    private void populateUI() {
        if (data == null) return;

        lblSoldPrice.setText(formatPrice(data.soldPrice));
        lblItemSub.setText(data.itemName + " · #" + data.auctionId);

        lblBidCount.setText(String.valueOf(data.bidCount));
        lblParticipants.setText(String.valueOf(data.participantCount));
        lblDuration.setText(data.duration);

        switch (data.state) {
            case SOLD, PENDING -> renderSoldState();
            case CANCELED      -> renderCanceledState();
        }
    }

    private void renderSoldState() {
        lblResultIcon.setText("🏆");
        lblResultStatus.setText(data.state == ResultState.SOLD ? "Đã bán thành công" : "Chờ thanh toán");
        lblResultStatus.getStyleClass().setAll("result-status",
            data.state == ResultState.SOLD ? "status-sold" : "status-pending");

        long profit = data.soldPrice - data.startPrice;
        if (profit > 0) {
            lblProfit.setText("▲ Lợi nhuận +" + formatShort(profit) + " so với khởi điểm");
            profitBadge.setVisible(true); profitBadge.setManaged(true);
        }

        show(soldSection,    true);
        show(canceledSection, false);

        lblWinnerInitial.setText(data.winnerInitials);
        lblWinnerName.setText(data.winnerUsername);
        lblWinnerRating.setText(data.winnerRating);
        buildWinnerInfo();

        lblPayAmount.setText(formatPrice(data.soldPrice));
        lblPayMethod.setText(data.paymentMethod);
        renderPaymentStatus();

        renderChart();
        renderTopBidders();
        renderTimeline();
    }

    private void buildWinnerInfo() {
        winnerInfoGrid.getChildren().clear();
        String[][] rows = {
            {"Email",   data.winnerEmail},
            {"SĐT",     data.winnerPhone},
            {"Địa chỉ", data.winnerCity}
        };
        for (int i = 0; i < rows.length; i++) {
            Label k = new Label(rows[i][0]); k.getStyleClass().add("info-key");
            Label v = new Label(rows[i][1]); v.getStyleClass().add("info-val");
            winnerInfoGrid.add(k, 0, i);
            winnerInfoGrid.add(v, 1, i);
        }
        if (winnerInfoGrid.getColumnConstraints().isEmpty()) {
            ColumnConstraints c1 = new ColumnConstraints(); c1.setMinWidth(60); c1.setPrefWidth(80);
            ColumnConstraints c2 = new ColumnConstraints(); c2.setHgrow(Priority.ALWAYS);
            winnerInfoGrid.getColumnConstraints().addAll(c1, c2);
        }
    }

    private void renderPaymentStatus() {
        int stepIdx = data.paymentStep.ordinal();
        payProgress.setProgress(PAY_STEP_PROGRESS[stepIdx]);

        lblPayStatus.setText(PAY_STEP_LABELS[stepIdx]);
        if (data.paymentStep == PaymentStep.DONE) {
            lblPayStatus.getStyleClass().setAll("pay-val-ok");
            payProgress.getStyleClass().add("pay-bar-done");
            btnConfirmReceived.setDisable(true);
        }

        payStepRow.getChildren().clear();
        for (int i = 0; i < PAY_STEP_LABELS.length; i++) {
            VBox stepBox = new VBox(3);
            stepBox.setAlignment(Pos.CENTER);
            HBox.setHgrow(stepBox, Priority.ALWAYS);

            Circle dot = new Circle(4);
            if (i < stepIdx)      dot.getStyleClass().add("pay-step-dot-done");
            else if (i == stepIdx) dot.getStyleClass().add("pay-step-dot-active");
            else                   dot.getStyleClass().add("pay-step-dot-idle");

            Label lbl = new Label(PAY_STEP_LABELS[i]);
            lbl.getStyleClass().add(i == stepIdx ? "pay-step-lbl-active" : "pay-step-lbl");

            stepBox.getChildren().addAll(dot, lbl);
            payStepRow.getChildren().add(stepBox);
        }
    }

    private void setupChart() {
        bidChart.setCreateSymbols(false);
        bidChart.setAnimated(false);
        bidChart.setLegendVisible(false);
        yAxis.setForceZeroInRange(false);
        yAxis.setTickMarkVisible(false); yAxis.setMinorTickVisible(false); yAxis.setTickLabelsVisible(false);
        xAxis.setTickMarkVisible(false); xAxis.setTickLabelsVisible(false);
    }

    private void renderChart() {
        bidChart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (long[] pt : data.priceHistory) {
            series.getData().add(new XYChart.Data<>(String.valueOf(pt[0]), pt[1]));
        }
        bidChart.getData().add(series);
        Platform.runLater(() -> {
            if (series.getNode() != null) {
                series.getNode().setStyle("-fx-stroke: #EF9F27; -fx-stroke-width: 2;");
            }
        });
    }

    private void renderTopBidders() {
        topBidderList.getChildren().clear();
        topBidderList.setSpacing(5);
        for (BidRecord bid : data.topBidders) {
            HBox row = new HBox(8);
            row.setAlignment(Pos.CENTER_LEFT);
            boolean isWinner = bid.rank == 1;
            row.getStyleClass().addAll(
                isWinner ? List.of("bidder-row", "bidder-row-winner") : List.of("bidder-row")
            );

            StackPane av = new StackPane();
            av.getStyleClass().add("bidder-av");
            av.setStyle("-fx-background-color: " + bid.avatarBg + "; -fx-background-radius: 7;");
            av.setMinSize(24, 24); av.setMaxSize(24, 24);
            Label avL = new Label(bid.initials);
            avL.setStyle("-fx-text-fill: " + bid.avatarColor + "; -fx-font-size: 9px; -fx-font-weight: bold;");
            av.getChildren().add(avL); av.setAlignment(Pos.CENTER);

            Label name = new Label(bid.username); name.getStyleClass().add("bidder-name");
            HBox.setHgrow(name, Priority.ALWAYS);

            Label rank = new Label(isWinner ? "👑 #1" : "#" + bid.rank);
            rank.getStyleClass().add("bidder-rank");

            Label amt = new Label(formatShort(bid.amount));
            amt.getStyleClass().add(isWinner ? "bidder-amount-winner" : "bidder-amount");

            row.getChildren().addAll(av, name, rank, amt);
            topBidderList.getChildren().add(row);
        }
    }

    private void renderTimeline() {
        timelineBox.getChildren().clear();
        for (int i = 0; i < data.timeline.size(); i++) {
            String[] entry = data.timeline.get(i);
            String title = entry[0], sub = entry[1], time = entry[2], state = entry[3];
            boolean isLast = (i == data.timeline.size() - 1);

            HBox row = new HBox(8);
            row.setAlignment(Pos.TOP_LEFT);

            VBox dotCol = new VBox(0);
            dotCol.setAlignment(Pos.TOP_CENTER);
            dotCol.setMinWidth(18); dotCol.setMaxWidth(18);

            Circle dot = new Circle(5);
            switch (state) {
                case "done"   -> dot.getStyleClass().add("tl-dot-done");
                case "active" -> dot.getStyleClass().add("tl-dot-active");
                default       -> dot.getStyleClass().add("tl-dot-idle");
            }

            dotCol.getChildren().add(dot);
            if (!isLast) {
                Line line = new Line(0, 0, 0, 30);
                line.getStyleClass().add("tl-line");
                dotCol.getChildren().add(line);
            }

            VBox content = new VBox(2);
            content.getStyleClass().add("tl-content");
            HBox.setHgrow(content, Priority.ALWAYS);

            HBox titleRow = new HBox();
            titleRow.setAlignment(Pos.CENTER_LEFT);
            Label titleLbl = new Label(title);
            titleLbl.getStyleClass().add("active".equals(state) ? "tl-title-active" : "tl-title");
            Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
            Label timeLbl = new Label(time); timeLbl.getStyleClass().add("tl-time");
            titleRow.getChildren().addAll(titleLbl, sp, timeLbl);

            content.getChildren().add(titleRow);
            if (!sub.isBlank()) {
                Label subLbl = new Label(sub); subLbl.getStyleClass().add("tl-sub");
                content.getChildren().add(subLbl);
            }

            row.getChildren().addAll(dotCol, content);
            timelineBox.getChildren().add(row);
        }
    }

    private void renderCanceledState() {
        lblResultIcon.setText("❌");
        lblResultStatus.setText("Phiên đã bị hủy");
        lblResultStatus.getStyleClass().setAll("result-status", "status-canceled");
        lblSoldPrice.setText("—");
        profitBadge.setVisible(false); profitBadge.setManaged(false);

        show(soldSection,     false);
        show(canceledSection, true);

        lblCancelReason.setText(data.cancelReason != null
            ? data.cancelReason : "Không đủ lượt bid tối thiểu");
        lblCancelTime.setText(data.cancelTime != null
            ? "Hủy lúc: " + data.cancelTime : "");
    }

    @FXML
    private void onConfirmPayment() {
        if (data.paymentStep == PaymentStep.PAYMENT) {
            data.paymentStep = PaymentStep.SHIPPING;
            renderPaymentStatus();
            btnConfirmReceived.setText("✓ Xác nhận đã giao hàng");
        } else if (data.paymentStep == PaymentStep.SHIPPING) {
            data.paymentStep = PaymentStep.DONE;
            renderPaymentStatus();
            data.state = ResultState.SOLD;
            lblResultStatus.setText("Đã bán thành công");
            lblResultStatus.getStyleClass().setAll("result-status", "status-sold");
        }
    }

    @FXML private void onMarkShipped() {
        if (data.paymentStep == PaymentStep.PAYMENT || data.paymentStep == PaymentStep.CONFIRM) {
            data.paymentStep = PaymentStep.SHIPPING;
            renderPaymentStatus();
        }
    }

    @FXML private void onMessageWinner() { showInfo("Chưa có thông tin liên hệ để nhắn tin."); }

    @FXML private void onCallWinner() {
        String phone = (data != null && data.winnerPhone != null && !data.winnerPhone.isBlank())
                ? data.winnerPhone : "Chưa có số điện thoại";
        showInfo("Liên hệ: " + phone);
    }

    @FXML
    private void onRepost() {
        navigateTo("/fxml/ItemForm.fxml");
    }

    @FXML private void onShare() { showInfo("Đã sao chép liên kết phiên đấu giá!"); }

    @FXML
    private void onBack() { navigateTo("/fxml/ManageItems.fxml"); }

    private void navigateTo(String path) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null)
                dc.setCurrentUser(currentUser);
            if (shell != null) {
                if (ctrl instanceof ShellAware sa) sa.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
                return;
            }
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    private void show(javafx.scene.Node n, boolean v) { n.setVisible(v); n.setManaged(v); }

    private void showInfo(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
        a.setHeaderText(null); a.setTitle("BidVault"); a.showAndWait();
    }

    private String formatPrice(long p) {
        return p > 0 ? FMT.format(p) + "đ" : "—";
    }

    private String formatShort(long p) {
        if (p >= 1_000_000_000L) return String.format("%.1f tỷ", p / 1_000_000_000.0);
        if (p >= 1_000_000L)     return String.format("%.1fM", p / 1_000_000.0);
        return FMT.format(p) + "đ";
    }
}
