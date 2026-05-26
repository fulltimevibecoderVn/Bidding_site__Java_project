package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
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
import com.bidvault.NETWORKING.ServerClient;
import javafx.concurrent.Task;

/**
 * Controller — Màn hình chi tiết sản phẩm đấu giá.
 *
 * <p>Tính năng chính:
 * <ul>
 *   <li>Hiển thị thông tin sản phẩm: tên, mô tả, người bán, thông số kỹ thuật.</li>
 *   <li>Giá realtime và đồng hồ đếm ngược HH:MM:SS bằng {@link Timeline}.</li>
 *   <li>Biểu đồ giá lịch sử dùng JavaFX {@link LineChart}.</li>
 *   <li>Danh sách 3–5 bid gần nhất.</li>
 *   <li>Bottom-sheet đặt giá với các nút quick-amount.</li>
 *   <li>Toggle theo dõi (★) và Auto-bid (⚡).</li>
 *   <li>Thay đổi giao diện theo trạng thái phiên: LIVE / OPEN / ENDED.</li>
 *   <li>Navigate sang {@link BiddingRoomController} khi người dùng nhấn "Đặt giá".</li>
 * </ul>
 */
public class ItemDetailController implements DashboardController, ShellAware {

    // ══ Model nội bộ ════════════════════════════════════════════

    /**
     * Trạng thái hiển thị của phiên đấu giá trên màn hình chi tiết.
     */
    public enum AuctionState {
        /** Phiên đang diễn ra — đang nhận bid. */
        LIVE,
        /** Phiên chưa bắt đầu — đang đếm ngược đến giờ mở. */
        OPEN,
        /** Phiên đã kết thúc. */
        ENDED
    }

    /**
     * Bản ghi một lượt đặt giá dùng để hiển thị trong danh sách lịch sử bid.
     */
    public static class BidEntry {
        /** Tên người dùng đã đặt giá. */
        public String username;
        /** Hai chữ cái viết tắt tên người dùng dùng cho avatar. */
        public String initials;
        /** Chuỗi thời gian tương đối ("2p trước", "vừa xong", …). */
        public String timeAgo;
        /** Màu nền avatar (CSS hex). */
        public String avatarBg;
        /** Màu chữ avatar (CSS hex). */
        public String avatarColor;
        /** Số tiền đặt giá (VND). */
        public long   amount;
        /** {@code true} nếu đây là bid cao nhất hiện tại. */
        public boolean isLeading;

        /**
         * Khởi tạo một bản ghi bid.
         *
         * @param username   tên người dùng
         * @param initials   hai chữ cái viết tắt cho avatar
         * @param timeAgo    thời gian tương đối
         * @param avatarBg   màu nền avatar
         * @param avatarColor màu chữ avatar
         * @param amount     số tiền đặt giá
         * @param isLeading  {@code true} nếu đây là bid dẫn đầu
         */
        public BidEntry(String username, String initials, String timeAgo,
                        String avatarBg, String avatarColor,
                        long amount, boolean isLeading) {
            this.username = username; this.initials = initials;
            this.timeAgo = timeAgo; this.avatarBg = avatarBg;
            this.avatarColor = avatarColor; this.amount = amount;
            this.isLeading = isLeading;
        }
    }

    /**
     * Dữ liệu đầy đủ của một phiên đấu giá truyền vào màn hình chi tiết.
     */
    public static class AuctionDetail {
        /** Mã định danh phiên đấu giá. */
        public String id;
        /** Tên sản phẩm. */
        public String name;
        /** Tên người bán. */
        public String sellerName;
        /** Hai chữ cái viết tắt tên người bán. */
        public String sellerInitials;
        /** ID người bán. */
        public String sellerId;
        /** Danh mục sản phẩm. */
        public String category;
        /** Mô tả chi tiết sản phẩm. */
        public String description;
        /** Tình trạng sản phẩm (ví dụ "99% like new"). */
        public String condition;
        /** Xuất xứ sản phẩm. */
        public String origin;
        /** Ngày đăng sản phẩm. */
        public java.time.LocalDate postedDate;
        /** Đánh giá người bán (0.0–5.0). */
        public double sellerRating;
        /** Giá hiện tại của phiên (VND). */
        public long   currentPrice;
        /** Giá khởi điểm (VND). */
        public long   startPrice;
        /** Mức bid tối thiểu mỗi lần (VND). */
        public long   minIncrement;
        /** Số lượt bid đã đặt. */
        public int    bidCount;
        /** Số giây còn lại đến khi kết thúc phiên. */
        public long   secondsRemaining;
        /** Trạng thái hiển thị của phiên. */
        public AuctionState state;
        /** Tên người thắng (chỉ có giá trị khi state == ENDED). */
        public String winner;
        /** Lịch sử các lượt bid, thứ tự mới nhất trước. */
        public List<BidEntry>          bidHistory   = new ArrayList<>();
        /** Lịch sử giá dưới dạng mảng {@code [sequenceIndex, price]}. */
        public List<long[]>            priceHistory = new ArrayList<>();
        /** Thông số kỹ thuật sản phẩm (key → value), duy trì thứ tự nhập. */
        public Map<String, String>     specs        = new LinkedHashMap<>();
    }

    // ══ FXML fields ═════════════════════════════════════════════

    /** Nhãn hiển thị giờ hiện tại ở góc màn hình. */
    @FXML private Label  lblClock;
    /** Biểu tượng danh mục lớn (emoji) ở khu vực hero. */
    @FXML private Label  lblHeroIcon;
    /** Nhãn tên danh mục sản phẩm. */
    @FXML private Label  lblCategory;
    /** Hàng chấm điều hướng ảnh sản phẩm. */
    @FXML private HBox   dotRow;

    /** Tên sản phẩm đấu giá. */
    @FXML private Label  lblItemName;
    /** ID phiên và thời gian đăng. */
    @FXML private Label  lblItemId;
    /** Chữ cái viết tắt tên người bán trong avatar. */
    @FXML private Label  lblSellerInitial;
    /** Tên đầy đủ người bán. */
    @FXML private Label  lblSellerName;

    /** Tiêu đề nhãn giá (thay đổi theo trạng thái). */
    @FXML private Label  lblPriceLabel;
    /** Giá hiện tại (mobile layout). */
    @FXML private Label  lblPrice;
    /** Giá khởi điểm (mobile layout). */
    @FXML private Label  lblStartPrice;
    /** Số lượt bid. */
    @FXML private Label  lblBidCount;
    /** Nhãn key của đồng hồ ("Kết thúc sau" / "Bắt đầu sau" / "Đã kết thúc"). */
    @FXML private Label  lblTimerKey;
    /** Phần giờ của đồng hồ đếm ngược. */
    @FXML private Label  lblHours;
    /** Phần phút của đồng hồ đếm ngược. */
    @FXML private Label  lblMins;
    /** Phần giây của đồng hồ đếm ngược. */
    @FXML private Label  lblSecs;
    /** Thanh tiến trình thời gian còn lại. */
    @FXML private ProgressBar timerBar;

    /** Biểu đồ giá lịch sử. */
    @FXML private LineChart<String, Number> priceChart;
    /** Trục X của biểu đồ (theo lượt bid). */
    @FXML private CategoryAxis xAxis;
    /** Trục Y của biểu đồ (theo giá). */
    @FXML private NumberAxis   yAxis;
    /** Nút xem toàn bộ lịch sử giá. */
    @FXML private Button       rangeAll;
    /** Nút lọc biểu đồ 1 giờ gần nhất. */
    @FXML private Button       range1h;
    /** Nút lọc biểu đồ 30 phút gần nhất. */
    @FXML private Button       range30m;

    /** Danh sách các hàng bid lịch sử (mobile). */
    @FXML private VBox bidHistoryList;
    /** Nhãn nội dung mô tả sản phẩm. */
    @FXML private Label lblDescription;
    /** Container nội dung mô tả có thể ẩn/hiện. */
    @FXML private VBox  descContentBox;
    /** Nút bật/tắt hiển thị mô tả đầy đủ. */
    @FXML private Button btnToggleDesc;
    /** Lưới thông số kỹ thuật. */
    @FXML private GridPane specsGrid;

    /** Badge trạng thái phiên (desktop layout). */
    @FXML private Label  lblStatusBadge;
    /** Biểu tượng emoji sản phẩm (desktop layout). */
    @FXML private Label  lblItemEmoji;
    /** Giá hiện tại (desktop layout). */
    @FXML private Label  lblCurrentPrice;
    /** Giá khởi điểm (desktop layout). */
    @FXML private Label  lblPriceBase;
    /** Thời gian bắt đầu phiên (desktop). */
    @FXML private Label  lblStartTime;
    /** Thời gian kết thúc phiên (desktop). */
    @FXML private Label  lblEndTime;
    /** Mã phiên đấu giá hiển thị (desktop). */
    @FXML private Label  lblAuctionId;
    /** Nhãn hiển thị khi chưa có bid nào. */
    @FXML private Label  lblNoBids;
    /** Danh sách bid gần đây (desktop layout). */
    @FXML private VBox   recentBidsList;
    /** Nút "Đặt giá ngay" (desktop). */
    @FXML private Button btnBidNow;
    /** Nút báo trạng thái không khả dụng (desktop). */
    @FXML private Button btnNotAvail;

    /** Nút theo dõi phiên (★/☆). */
    @FXML private Button  btnWatch;
    /** Nút bật auto-bid. */
    @FXML private Button  btnAutoBid;
    /** Nút mở bottom-sheet đặt giá. */
    @FXML private Button  btnPlaceBid;
    /** Icon trong nút theo dõi. */
    @FXML private Label   lblWatchIcon;
    /** Placeholder nhãn ô nhập giá. */
    @FXML private Label   lblBidInputPh;
    /** Nhãn giá bid tối thiểu. */
    @FXML private Label   lblMinBid;

    /** Overlay bottom-sheet đặt giá. */
    @FXML private StackPane bidOverlay;
    /** Nhãn giá hiện tại trong bottom-sheet. */
    @FXML private Label     lblSheetCurrent;
    /** Nhãn thông báo lỗi trong bottom-sheet. */
    @FXML private Label     lblBidError;
    /** Ô nhập số tiền bid. */
    @FXML private TextField txtBidAmount;
    /** Nút bid nhanh mức 1 (min). */
    @FXML private Button    qBtn1;
    /** Nút bid nhanh mức 2 (min + 2 bước). */
    @FXML private Button    qBtn2;
    /** Nút bid nhanh mức 3 (min + 5 bước). */
    @FXML private Button    qBtn3;
    /** Nút xác nhận đặt giá trong bottom-sheet. */
    @FXML private Button    btnConfirmBid;

    // ══ State ═══════════════════════════════════════════════════

    /** Người dùng hiện tại đang đăng nhập. */
    private User          currentUser;
    /** Shell điều hướng màn hình chính. */
    private MainShellController shell;
    /** Dữ liệu phiên đấu giá đang hiển thị. */
    private AuctionDetail auction;
    /** Trạng thái theo dõi phiên đấu giá. */
    private boolean       watching    = false;
    /** Trạng thái bật/tắt auto-bid. */
    private boolean       autoBidOn   = false;
    /** Timeline đếm ngược thời gian còn lại của phiên. */
    private Timeline      countdownTimer;
    /** Số giây còn lại, cập nhật mỗi giây bởi {@link #countdownTimer}. */
    private long          secondsLeft;
    /** ID phiên đấu giá để navigate sang BiddingRoom khi đặt giá. */
    private String        auctionId   = null;
    /** Giá khởi điểm dùng khi truyền sang BiddingRoomController. */
    private long          auctionStartPrice = 0;

    /** Bộ định dạng số kiểu Việt Nam (dấu chấm phân cách hàng nghìn). */
    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    // ══ DashboardController / ShellAware ════════════════════════

    /** {@inheritDoc} */
    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    /** {@inheritDoc} */
    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    /**
     * Lưu ID phiên đấu giá và giá khởi điểm để navigate sang BiddingRoom khi bấm "Đặt giá".
     *
     * @param id         mã phiên đấu giá
     * @param startPrice giá khởi điểm của phiên
     */
    public void setAuctionId(String id, long startPrice) {
        this.auctionId = id;
        this.auctionStartPrice = startPrice;
    }

    /**
     * Gọi sau khi navigate để truyền dữ liệu phiên đấu giá vào màn hình.
     * Cập nhật UI trên JavaFX Application Thread qua {@link Platform#runLater}.
     *
     * @param data đối tượng {@link AuctionDetail} chứa toàn bộ thông tin phiên
     */
    public void setAuction(AuctionDetail data) {
        this.auction = data;
        Platform.runLater(this::populateUI);
    }

    // ══ initialize() ════════════════════════════════════════════

    /**
     * Khởi tạo controller: cập nhật đồng hồ và thiết lập biểu đồ.
     * Dữ liệu thật được truyền từ màn danh sách hoặc dashboard qua {@link #setAuction}.
     */
    @FXML
    public void initialize() {
        updateClock();
        setupChart();
    }

    /**
     * Xử lý sự kiện reload: gọi lại {@link #setCurrentUser} để tải lại dữ liệu.
     */
    @FXML
    private void onReload() {
        if (currentUser != null) setCurrentUser(currentUser);
    }

    // ── Clock ────────────────────────────────────────────────────

    /**
     * Cập nhật nhãn đồng hồ góc màn hình theo giờ hệ thống hiện tại.
     */
    private void updateClock() {
        if (lblClock != null) lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    // ── Stub data ────────────────────────────────────────────────

    /**
     * Tạo và hiển thị dữ liệu mẫu (stub) cho màn hình chi tiết.
     * Chỉ dùng trong giai đoạn phát triển và demo UI.
     */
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

        // Price history: index → price (triệu)
        long[] prices = {25,25,26,26,27,28,28,29,29,30,31,31,32,32,33};
        for (int i = 0; i < prices.length; i++) {
            d.priceHistory.add(new long[]{i, prices[i] * 1_000_000L});
        }

        auction = d;
        populateUI();
    }

    // ══ Populate UI ═════════════════════════════════════════════

    /**
     * Điền toàn bộ dữ liệu từ {@link #auction} lên các thành phần giao diện.
     * Gọi icon danh mục, cập nhật giá, khởi động đồng hồ, vẽ biểu đồ,
     * render lịch sử bid, thông số kỹ thuật và áp dụng UI theo trạng thái.
     */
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

    /**
     * Cập nhật nhãn giá và badge trạng thái theo {@link AuctionState} hiện tại.
     * LIVE → giá hiện tại, OPEN → giá khởi điểm, ENDED → giá bán cuối cùng.
     */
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

    /**
     * Áp dụng các thay đổi UI phụ thuộc trạng thái phiên và vai trò người dùng.
     * Seller/Admin thấy nút "Xem phòng đấu giá" thay vì "Đặt giá".
     */
    private void applyStateUI() {
        boolean isSeller = currentUser != null
                && currentUser.getRole() == com.bidvault.USER_HIERACHY.UserRole.SELLER;
        boolean isAdmin  = currentUser != null
                && currentUser.getRole() == com.bidvault.USER_HIERACHY.UserRole.ADMIN;

        switch (auction.state) {
            case LIVE -> {
                if (lblTimerKey != null) lblTimerKey.setText("Kết thúc sau");
                if (isSeller || isAdmin) {
                    // Seller/Admin: xem phòng đấu giá (không tự đặt giá)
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

    // ══ Countdown timer ═════════════════════════════════════════

    /**
     * Khởi động đồng hồ đếm ngược bằng {@link Timeline}.
     * Cập nhật nhãn giờ/phút/giây và {@link #timerBar} mỗi giây.
     * Khi hết giờ, dừng timer và chuyển trạng thái sang ENDED.
     * Thanh timer chuyển màu đỏ khẩn cấp khi còn dưới 5 phút.
     */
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

            // Urgent: đổi màu thanh timer khi < 5 phút
            if (secondsLeft <= 300 && timerBar != null) {
                timerBar.getStyleClass().add("timer-progress-urgent");
            }
        }));
        countdownTimer.setCycleCount(Timeline.INDEFINITE);
        countdownTimer.play();
    }

    // ══ Price chart ═════════════════════════════════════════════

    /**
     * Thiết lập cấu hình ban đầu cho {@link #priceChart}.
     * Tắt symbols, animation, legend; định dạng trục Y theo đơn vị K/M/tỷ.
     */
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

    /**
     * Vẽ lại biểu đồ giá với tập dữ liệu lịch sử truyền vào.
     * Sau khi thêm series, áp dụng style màu vàng BidVault cho đường kẻ.
     *
     * @param history danh sách điểm dữ liệu dạng {@code [sequenceIndex, price]}
     */
    private void renderChart(List<long[]> history) {
        if (priceChart == null) return;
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

    // ══ Bid history ═════════════════════════════════════════════

    /**
     * Render danh sách các lượt bid vào {@link #bidHistoryList}.
     * Xóa toàn bộ trẻ hiện tại và tạo lại từng hàng.
     *
     * @param bids danh sách {@link BidEntry} cần hiển thị
     */
    private void renderBidHistory(List<BidEntry> bids) {
        if (bidHistoryList == null) return;
        bidHistoryList.getChildren().clear();
        for (int i = 0; i < bids.size(); i++) {
            bidHistoryList.getChildren().add(
                    buildBidRow(bids.get(i), i == bids.size() - 1)
            );
        }
    }

    /**
     * Xây dựng một hàng hiển thị thông tin bid trong danh sách lịch sử.
     *
     * @param bid    dữ liệu lượt bid cần hiển thị
     * @param isLast {@code true} nếu đây là phần tử cuối cùng (dùng style khác)
     * @return {@link HBox} chứa avatar, tên, thời gian, số tiền và badge trạng thái
     */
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

    // ══ Specs grid ══════════════════════════════════════════════

    /**
     * Render lưới thông số kỹ thuật vào {@link #specsGrid}.
     * Bố cục 2 cột, mỗi ô gồm nhãn key và nhãn value.
     *
     * @param specs map thông số (key → value) theo thứ tự nhập
     */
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

    // ══ Toggle watch ════════════════════════════════════════════

    /**
     * Bật/tắt trạng thái theo dõi phiên đấu giá.
     * Cập nhật icon (★/☆) và style của {@link #btnWatch}.
     */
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

    // ══ Toggle auto-bid ═════════════════════════════════════════

    /**
     * Bật/tắt chế độ auto-bid.
     * Cập nhật style của {@link #btnAutoBid} và icon bên trong.
     */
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

    // ══ Range buttons ═══════════════════════════════════════════

    /**
     * Lọc và vẽ lại biểu đồ theo khoảng thời gian được chọn.
     * "30m" → 30% điểm cuối, "1h" → 60% điểm cuối, "Tất cả" → toàn bộ.
     *
     * @param e sự kiện action từ một trong các nút {@link #rangeAll}, {@link #range1h}, {@link #range30m}
     */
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

    // ══ Bid sheet ═══════════════════════════════════════════════

    /**
     * Mở bottom-sheet nhập giá nếu phiên đang LIVE.
     * Xóa nội dung ô nhập và ẩn thông báo lỗi trước đó.
     */
    @FXML
    private void onOpenBidInput() {
        if (auction == null || auction.state != AuctionState.LIVE) return;
        if (txtBidAmount != null) txtBidAmount.clear();
        if (lblBidError  != null) { lblBidError.setVisible(false); lblBidError.setManaged(false); }
        if (bidOverlay   != null) { bidOverlay.setVisible(true);   bidOverlay.setManaged(true); }
    }

    /**
     * Xử lý sự kiện nhấn nút "Đặt giá".
     * Nếu có {@link #auctionId} hợp lệ, navigate sang BiddingRoom;
     * ngược lại mở bottom-sheet nhập giá.
     */
    @FXML private void onPlaceBid() {
        if (auctionId != null && !auctionId.isBlank()) {
            navigateToBiddingRoom();
        } else {
            onOpenBidInput();
        }
    }

    /**
     * Navigate sang màn hình {@link BiddingRoomController} với dữ liệu từ phiên hiện tại.
     * Dừng đồng hồ đếm ngược trước khi rời màn hình, sao chép bid history và price history.
     */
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

            // Sao chép bid history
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

    /**
     * Xử lý sự kiện chọn một nút bid nhanh.
     * Điền giá trị tương ứng (lưu trong UserData) vào {@link #txtBidAmount}.
     *
     * @param e sự kiện action từ một trong các nút qBtn1/qBtn2/qBtn3
     */
    @FXML
    private void onQuickBid(javafx.event.ActionEvent e) {
        Button btn = (Button) e.getSource();
        Object data = btn.getUserData();
        if (data instanceof Long amt) {
            txtBidAmount.setText(String.valueOf(amt));
        }
    }

    /**
     * Xác nhận đặt giá từ bottom-sheet.
     * Thực hiện optimistic update ngay lập tức trên UI, sau đó gọi server
     * trong background thread qua {@link ServerClient#placeBid}.
     * Kiểm tra hợp lệ: số tiền phải ≥ giá hiện tại + minIncrement.
     */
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

        // Optimistic update — cập nhật UI ngay lập tức trước khi chờ server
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

        // Gọi server trong background (không block UI)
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

    /**
     * Hủy đặt giá và đóng bottom-sheet.
     */
    @FXML private void onCancelBid() { hideBidSheet(); }

    /**
     * Đóng bottom-sheet khi người dùng click vào vùng overlay bên ngoài.
     *
     * @param e sự kiện mouse click
     */
    @FXML
    private void onOverlayClick(MouseEvent e) {
        if (e.getTarget() == bidOverlay) hideBidSheet();
    }

    /**
     * Ẩn bottom-sheet đặt giá.
     */
    private void hideBidSheet() {
        if (bidOverlay != null) { bidOverlay.setVisible(false); bidOverlay.setManaged(false); }
    }

    /**
     * Hiển thị thông báo lỗi trong bottom-sheet đặt giá.
     *
     * @param msg nội dung thông báo lỗi
     */
    private void showBidError(String msg) {
        if (lblBidError == null) return;
        lblBidError.setText(msg);
        lblBidError.setVisible(true);
        lblBidError.setManaged(true);
    }

    // ══ View all bids ════════════════════════════════════════════

    /**
     * Navigate sang màn hình MyBids để xem toàn bộ lịch sử bid.
     * Dừng đồng hồ đếm ngược trước khi rời màn hình.
     */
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

    /**
     * Hiển thị thông tin người bán trong dialog Alert đơn giản.
     */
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

    /**
     * Sao chép thông tin phiên đấu giá vào clipboard hệ thống và thông báo cho người dùng.
     */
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

    // ══ Toggle description expand/collapse ═══════════════════════

    /**
     * Bật/tắt hiển thị đầy đủ mô tả sản phẩm.
     * Cập nhật text nút giữa "Xem thêm" và "Thu gọn".
     */
    @FXML
    private void onToggleDescription() {
        if (descContentBox == null || btnToggleDesc == null) return;
        boolean visible = descContentBox.isVisible();
        descContentBox.setVisible(!visible);
        descContentBox.setManaged(!visible);
        btnToggleDesc.setText(visible ? "Xem thêm" : "Thu gọn");
    }

    /**
     * Quay lại màn hình danh sách phiên đấu giá.
     * Dừng đồng hồ đếm ngược trước khi rời màn hình.
     */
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

    // ══ Helpers ═════════════════════════════════════════════════

    /**
     * Định dạng số tiền với đơn vị "đ" theo locale Việt Nam.
     *
     * @param price số tiền cần định dạng (VND)
     * @return chuỗi định dạng, ví dụ "32.500.000đ"
     */
    private String formatPrice(long price) {
        return FMT.format(price) + "đ";
    }

    /**
     * Định dạng số tiền rút gọn (M/tỷ) cho hiển thị không gian hẹp.
     *
     * @param price số tiền cần định dạng (VND)
     * @return chuỗi rút gọn, ví dụ "32.5M", "1 tỷ"
     */
    private String formatShort(long price) {
        if (price >= 1_000_000_000) return (price / 1_000_000_000) + " tỷ";
        if (price >= 1_000_000)     return (price / 1_000_000) + "." + ((price % 1_000_000) / 100_000) + "M";
        return FMT.format(price) + "đ";
    }

    /**
     * Trả về emoji biểu tượng tương ứng với danh mục sản phẩm.
     *
     * @param cat tên danh mục (Việt hoặc code ngắn: "elec", "art", "veh")
     * @return emoji icon, mặc định "📦" nếu không khớp
     */
    private String categoryIcon(String cat) {
        if (cat == null) return "📦";
        return switch (cat.toLowerCase()) {
            case "điện tử", "elec" -> "🖥";
            case "nghệ thuật", "art" -> "🖼";
            case "xe", "veh"        -> "🚗";
            default                 -> "📦";
        };
    }

    /**
     * Dọn dẹp tài nguyên khi màn hình bị đóng.
     * Dừng đồng hồ đếm ngược để tránh memory leak.
     */
    public void onClose() {
        if (countdownTimer != null) countdownTimer.stop();
    }

    /**
     * Xử lý sự kiện nhấn nút "Đặt giá ngay" (desktop layout).
     * Hành vi giống {@link #onPlaceBid()}.
     */
    @FXML private void onBidNow() {
        if (auctionId != null && !auctionId.isBlank()) {
            navigateToBiddingRoom();
        } else {
            onOpenBidInput();
        }
    }
}
