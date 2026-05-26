package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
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

/**
 * Controller — Màn hình kết quả phiên đấu giá dành cho Seller.
 *
 * <p>Hỗ trợ ba trạng thái kết quả:
 * <ul>
 *   <li>{@link ResultState#SOLD} — Đã bán thành công, hiển thị người thắng,
 *       thanh toán, biểu đồ giá và timeline.</li>
 *   <li>{@link ResultState#PENDING} — Chờ xác nhận thanh toán, giao diện tương
 *       tự SOLD nhưng chưa hoàn tất.</li>
 *   <li>{@link ResultState#CANCELED} — Phiên bị hủy, hiển thị lý do và thời
 *       điểm hủy.</li>
 * </ul>
 */
public class AuctionResultController implements DashboardController, ShellAware {

    /* ══ Model nội bộ ════════════════════════════ */

    /**
     * Trạng thái kết quả của phiên đấu giá.
     */
    public enum ResultState {
        /** Phiên đã bán thành công. */
        SOLD,
        /** Chờ xác nhận thanh toán. */
        PENDING,
        /** Phiên đã bị hủy. */
        CANCELED
    }

    /**
     * Dữ liệu một lượt đặt giá dùng để hiển thị top bidders.
     */
    public static class BidRecord {
        /** Tên đăng nhập của người đặt giá. */
        public String username;
        /** Chữ viết tắt hiển thị trong avatar. */
        public String initials;
        /** Màu nền avatar. */
        public String avatarBg;
        /** Màu chữ avatar. */
        public String avatarColor;
        /** Số tiền đặt giá. */
        public long   amount;
        /** Hạng của lượt đặt giá này (1 = người thắng). */
        public int    rank;

        /**
         * Khởi tạo một BidRecord đầy đủ thông tin.
         *
         * @param username   tên đăng nhập
         * @param initials   chữ viết tắt avatar
         * @param avatarBg   màu nền avatar
         * @param avatarColor màu chữ avatar
         * @param amount     số tiền đặt giá
         * @param rank       hạng (1-based)
         */
        public BidRecord(String username, String initials,
                         String avatarBg, String avatarColor,
                         long amount, int rank) {
            this.username = username; this.initials = initials;
            this.avatarBg = avatarBg; this.avatarColor = avatarColor;
            this.amount = amount; this.rank = rank;
        }
    }

    /**
     * Bước tiến trình thanh toán sau khi phiên kết thúc.
     */
    public enum PaymentStep {
        /** Chờ xác nhận đơn hàng. */
        CONFIRM,
        /** Đang chờ thanh toán. */
        PAYMENT,
        /** Đang giao hàng. */
        SHIPPING,
        /** Hoàn tất giao dịch. */
        DONE
    }

    /**
     * Toàn bộ dữ liệu cần thiết để render màn hình kết quả.
     */
    public static class ResultData {
        /** ID phiên đấu giá. */
        public String      auctionId;
        /** Tên sản phẩm. */
        public String      itemName;
        /** Tên người bán. */
        public String      sellerName;
        /** Giá bán cuối cùng. */
        public long        soldPrice;
        /** Giá khởi điểm. */
        public long        startPrice;
        /** Tổng số lượt đặt giá. */
        public int         bidCount;
        /** Số người tham gia phiên. */
        public int         participantCount;
        /** Thời lượng phiên dạng chuỗi, ví dụ "2g 04p". */
        public String      duration;
        /** Trạng thái kết quả phiên. */
        public ResultState state;
        /** Lý do hủy phiên (chỉ có khi state == CANCELED). */
        public String      cancelReason;
        /** Thời điểm hủy phiên dạng chuỗi. */
        public String      cancelTime;

        /** Tên đăng nhập người thắng. */
        public String winnerUsername;
        /** Chữ viết tắt avatar người thắng. */
        public String winnerInitials;
        /** Email người thắng. */
        public String winnerEmail;
        /** Số điện thoại người thắng (đã che một phần). */
        public String winnerPhone;
        /** Thành phố / địa chỉ người thắng. */
        public String winnerCity;
        /** Thông tin đánh giá người thắng. */
        public String winnerRating;
        /** Bước thanh toán hiện tại. */
        public PaymentStep paymentStep;
        /** Phương thức thanh toán. */
        public String      paymentMethod;

        /** Danh sách top bidders để hiển thị bên cạnh biểu đồ. */
        public List<BidRecord> topBidders   = new ArrayList<>();
        /** Lịch sử giá dạng [index, price] dùng để vẽ biểu đồ. */
        public List<long[]>    priceHistory = new ArrayList<>();
        /** Timeline sự kiện: [title, sub, time, state] với state là "done"/"active"/"idle". */
        public List<String[]>  timeline     = new ArrayList<>();
    }

    /* ══ FXML ════════════════════════════════════ */

    /** Nhãn hiển thị giờ hiện tại. */
    @FXML private Label  lblClock;
    /** Tiêu đề trang. */
    @FXML private Label  lblPageTitle;

    /** Icon kết quả (🏆 hoặc ❌). */
    @FXML private Label  lblResultIcon;
    /** Nhãn trạng thái kết quả. */
    @FXML private Label  lblResultStatus;
    /** Giá bán cuối. */
    @FXML private Label  lblSoldPrice;
    /** Tên sản phẩm và ID phiên. */
    @FXML private Label  lblItemSub;
    /** Badge hiển thị lợi nhuận so với giá khởi điểm. */
    @FXML private HBox   profitBadge;
    /** Nhãn nội dung badge lợi nhuận. */
    @FXML private Label  lblProfit;

    /** Số lượt bid. */
    @FXML private Label  lblBidCount;
    /** Số người tham gia. */
    @FXML private Label  lblParticipants;
    /** Thời lượng phiên. */
    @FXML private Label  lblDuration;

    /** Section hiển thị khi phiên đã bán / chờ thanh toán. */
    @FXML private VBox soldSection;
    /** Section hiển thị khi phiên bị hủy. */
    @FXML private VBox canceledSection;

    /** Card thông tin người thắng. */
    @FXML private VBox     winnerCard;
    /** Chữ viết tắt avatar người thắng. */
    @FXML private Label    lblWinnerInitial;
    /** Tên người thắng. */
    @FXML private Label    lblWinnerName;
    /** Rating người thắng. */
    @FXML private Label    lblWinnerRating;
    /** Grid chi tiết liên hệ người thắng. */
    @FXML private GridPane winnerInfoGrid;

    /** Số tiền thanh toán. */
    @FXML private Label       lblPayAmount;
    /** Phương thức thanh toán. */
    @FXML private Label       lblPayMethod;
    /** Nhãn trạng thái bước thanh toán hiện tại. */
    @FXML private Label       lblPayStatus;
    /** Thanh tiến trình thanh toán. */
    @FXML private ProgressBar payProgress;
    /** Hàng các bước thanh toán dạng dot. */
    @FXML private HBox        payStepRow;
    /** Nút xác nhận đã nhận hàng / đã giao hàng. */
    @FXML private Button      btnConfirmReceived;

    /** Biểu đồ giá lịch sử. */
    @FXML private LineChart<String, Number> bidChart;
    /** Trục X của biểu đồ. */
    @FXML private CategoryAxis xAxis;
    /** Trục Y của biểu đồ. */
    @FXML private NumberAxis   yAxis;
    /** Danh sách top bidders dưới biểu đồ. */
    @FXML private VBox         topBidderList;

    /** VBox chứa timeline sự kiện phiên. */
    @FXML private VBox timelineBox;

    /** Nhãn lý do hủy phiên. */
    @FXML private Label lblCancelReason;
    /** Nhãn thời điểm hủy phiên. */
    @FXML private Label lblCancelTime;

    /* ══ State ════════════════════════════════════ */

    /** Người dùng hiện tại. */
    private User       currentUser;
    /** Shell điều hướng chứa màn hình này. */
    private MainShellController shell;
    /** Dữ liệu kết quả phiên đấu giá. */
    private ResultData data;

    /** Formatter số tiền theo locale Việt Nam. */
    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    /** Nhãn các bước thanh toán hiển thị trên UI. */
    private static final String[] PAY_STEP_LABELS = {"Xác nhận", "Thanh toán", "Giao hàng", "Hoàn tất"};
    /** Giá trị ProgressBar tương ứng với từng bước thanh toán. */
    private static final double[] PAY_STEP_PROGRESS = {0.15, 0.4, 0.7, 1.0};

    /* ══ DashboardController ════════════════════ */

    /** {@inheritDoc} */
    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    /** {@inheritDoc} */
    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    /**
     * Nhận dữ liệu kết quả phiên và kích hoạt render UI trên JavaFX thread.
     *
     * @param result dữ liệu kết quả cần hiển thị
     */
    public void setResultData(ResultData result) {
        this.data = result;
        Platform.runLater(this::populateUI);
    }

    /* ══ initialize() ════════════════════════════ */

    /**
     * Khởi tạo controller: cập nhật đồng hồ và cấu hình biểu đồ.
     * Dữ liệu thật được truyền vào qua {@link #setResultData(ResultData)}.
     */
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

    /**
     * Tải lại giao diện từ dữ liệu người dùng hiện tại.
     */
    @FXML
    private void onReload() {
        if (currentUser != null) setCurrentUser(currentUser);
    }

    /**
     * Cập nhật nhãn giờ hiện tại.
     */
    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /* ══ Stub data ════════════════════════════════ */

    /**
     * Điền dữ liệu giả vào {@code data} và gọi {@link #populateUI()} để test UI offline.
     */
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

    /* ══ Populate UI ══════════════════════════════ */

    /**
     * Điền toàn bộ thông tin từ {@code data} lên giao diện.
     * Phân nhánh theo {@link ResultState}.
     */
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

    /* ── SOLD / PENDING ─────────────────────────── */

    /**
     * Render giao diện khi phiên đã bán hoặc chờ thanh toán:
     * hiển thị hero, badge lợi nhuận, thông tin người thắng,
     * biểu đồ giá, top bidders và timeline.
     */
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

    /**
     * Xây dựng GridPane chi tiết liên hệ người thắng (email, SĐT, địa chỉ).
     */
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

    /* ── Payment status ─────────────────────────── */

    /**
     * Cập nhật ProgressBar, nhãn trạng thái và dãy dot bước thanh toán.
     */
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

    /* ── Chart ──────────────────────────────────── */

    /**
     * Cấu hình biểu đồ: tắt animation, tắt legend, ẩn tick mark trục.
     */
    private void setupChart() {
        bidChart.setCreateSymbols(false);
        bidChart.setAnimated(false);
        bidChart.setLegendVisible(false);
        yAxis.setForceZeroInRange(false);
        yAxis.setTickMarkVisible(false); yAxis.setMinorTickVisible(false); yAxis.setTickLabelsVisible(false);
        xAxis.setTickMarkVisible(false); xAxis.setTickLabelsVisible(false);
    }

    /**
     * Vẽ biểu đồ giá từ {@code data.priceHistory} và tô màu đường kẻ.
     */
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

    /* ── Top bidders ────────────────────────────── */

    /**
     * Hiển thị danh sách top bidders từ {@code data.topBidders}.
     */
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

    /* ── Timeline ───────────────────────────────── */

    /**
     * Vẽ timeline sự kiện phiên từ {@code data.timeline}.
     * Mỗi phần tử là mảng [title, sub, time, state] với state là "done"/"active"/"idle".
     */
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

    /* ── CANCELED ───────────────────────────────── */

    /**
     * Render giao diện khi phiên bị hủy: hiện lý do và thời điểm hủy.
     */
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

    /* ══ Action handlers ══════════════════════════ */

    /**
     * Xác nhận thanh toán hoặc xác nhận đã giao hàng, tùy thuộc vào bước hiện tại.
     */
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

    /**
     * Đánh dấu trạng thái "Đang giao hàng" khi seller xác nhận đã xuất hàng.
     */
    @FXML private void onMarkShipped() {
        if (data.paymentStep == PaymentStep.PAYMENT || data.paymentStep == PaymentStep.CONFIRM) {
            data.paymentStep = PaymentStep.SHIPPING;
            renderPaymentStatus();
        }
    }

    /**
     * Hiển thị thông báo nhắn tin người thắng (chưa triển khai).
     */
    @FXML private void onMessageWinner() { showInfo("Chưa có thông tin liên hệ để nhắn tin."); }

    /**
     * Hiển thị số điện thoại người thắng.
     */
    @FXML private void onCallWinner() {
        String phone = (data != null && data.winnerPhone != null && !data.winnerPhone.isBlank())
                ? data.winnerPhone : "Chưa có số điện thoại";
        showInfo("Liên hệ: " + phone);
    }

    /**
     * Điều hướng sang màn hình đăng sản phẩm mới để tái đấu giá.
     */
    @FXML
    private void onRepost() {
        navigateTo("/fxml/ItemForm.fxml");
    }

    /**
     * Sao chép liên kết phiên đấu giá.
     */
    @FXML private void onShare() { showInfo("Đã sao chép liên kết phiên đấu giá!"); }

    /* ══ Navigation ══════════════════════════════ */

    /**
     * Quay về màn hình quản lý sản phẩm.
     */
    @FXML
    private void onBack() { navigateTo("/fxml/ManageItems.fxml"); }

    /**
     * Điều hướng đến màn hình FXML chỉ định, truyền user và shell nếu cần.
     *
     * @param path đường dẫn FXML (bắt đầu bằng "/fxml/")
     */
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

    /* ══ Helpers ══════════════════════════════════ */

    /**
     * Ẩn hoặc hiện một Node trong layout (setVisible + setManaged).
     *
     * @param n node cần thay đổi
     * @param v {@code true} để hiện, {@code false} để ẩn
     */
    private void show(javafx.scene.Node n, boolean v) { n.setVisible(v); n.setManaged(v); }

    /**
     * Hiển thị hộp thoại thông tin đơn giản.
     *
     * @param msg nội dung thông báo
     */
    private void showInfo(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
        a.setHeaderText(null); a.setTitle("BidVault"); a.showAndWait();
    }

    /**
     * Định dạng giá tiền đầy đủ theo locale Việt Nam.
     *
     * @param p giá tiền (VNĐ)
     * @return chuỗi định dạng hoặc "—" nếu p &le; 0
     */
    private String formatPrice(long p) {
        return p > 0 ? FMT.format(p) + "đ" : "—";
    }

    /**
     * Định dạng giá tiền dạng rút gọn: tỷ / M / đ.
     *
     * @param p giá tiền (VNĐ)
     * @return chuỗi rút gọn
     */
    private String formatShort(long p) {
        if (p >= 1_000_000_000L) return String.format("%.1f tỷ", p / 1_000_000_000.0);
        if (p >= 1_000_000L)     return String.format("%.1fM", p / 1_000_000.0);
        return FMT.format(p) + "đ";
    }
}
