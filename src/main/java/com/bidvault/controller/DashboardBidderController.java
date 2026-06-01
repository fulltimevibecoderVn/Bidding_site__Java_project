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

/**
 * Controller — Dashboard chính dành cho Bidder (Dashboard.fxml hoặc DashboardBidder.fxml).
 *
 * <p><b>Vai trò:</b> Màn hình đầu tiên người dùng thấy sau khi đăng nhập với role Bidder.
 * Tổng hợp thông tin cá nhân, danh sách phiên đấu giá, lịch sử đặt giá và bộ lọc.</p>
 *
 * <p><b>Tính năng:</b>
 * <ul>
 *   <li>Thống kê cá nhân: số lần thắng, bid đang hoạt động, watchlist.</li>
 *   <li>Danh sách phiên đấu giá dạng card — hỗ trợ lọc theo danh mục và trạng thái.</li>
 *   <li>Lịch sử đặt giá gần nhất (5 lượt gần nhất).</li>
 *   <li>Tìm kiếm theo tên sản phẩm hoặc tên người bán.</li>
 *   <li>Sắp xếp: giá thấp → cao, cao → thấp, kết thúc sớm nhất, mới nhất.</li>
 *   <li>Đồng hồ hệ thống tự cập nhật mỗi 30 giây.</li>
 * </ul>
 * </p>
 *
 * <p><b>Hai layout:</b>
 * <ul>
 *   <li><b>Desktop:</b> FlowPane auctionGrid — card rộng 240px xếp dạng grid, hỗ trợ chip lọc</li>
 *   <li><b>Mobile (cũ):</b> HBox auctionCardRow — card cuộn ngang, tab lọc ở trên</li>
 * </ul>
 * Ưu tiên desktop nếu auctionGrid != null, fallback về HBox nếu không có.</p>
 *
 * <p><b>Luồng dữ liệu:</b>
 * setCurrentUser() → populateUI() → Task background → AuctionService → Platform.runLater() → render</p>
 */
public class DashboardBidderController implements DashboardController, ShellAware {

    /* ══ FXML — header ════════════════════════════ */

    /** Nhãn hiển thị giờ hiện tại dạng "H:mm" (ví dụ: "14:30") */
    @FXML private Label  lblClock;

    /** Lời chào theo buổi: "Chào buổi sáng/chiều/tối" */
    @FXML private Label  lblGreeting;

    /** Họ tên đầy đủ của người dùng trong header mobile */
    @FXML private Label  lblUsername;

    /** Vai trò người dùng: "Bidder" */
    @FXML private Label  lblRole;

    /** Chữ viết tắt avatar trong header mobile (ví dụ: "NA" cho Nguyễn An) */
    @FXML private Label  lblAvatar;

    /** Chấm tròn màu đỏ/cam — hiện khi có thông báo chưa đọc */
    @FXML private Circle notifDot;

    /* ══ FXML — banner live ═══════════════════════ */

    /** Số phiên đang LIVE trong banner nổi bật */
    @FXML private Label lblLiveCount;

    /** Số phiên sắp kết thúc trong banner */
    @FXML private Label lblEndingSoon;

    /* ══ FXML — thống kê cá nhân ══════════════════ */

    /** Tổng số lần người dùng đã thắng đấu giá */
    @FXML private Label lblWinCount;

    /** Số phiên người dùng đang có bid hoạt động */
    @FXML private Label lblActiveCount;

    /** Số sản phẩm đang theo dõi trong watchlist */
    @FXML private Label lblWatchCount;

    /** Cảnh báo về phiên đang theo dõi sắp kết thúc */
    @FXML private Label lblEndingAlert;

    /** Xu hướng thắng: "+2 tuần này" hoặc "Chưa có" */
    @FXML private Label lblWinTrend;

    /* ══ FXML — tab lọc danh mục (layout mobile cũ) ═══ */

    /** Tab Tất cả — chọn để bỏ lọc danh mục */
    @FXML private Button tabAll;
    /** Tab Điện tử */
    @FXML private Button tabElec;
    /** Tab Nghệ thuật */
    @FXML private Button tabArt;
    /** Tab Xe */
    @FXML private Button tabVeh;

    /* ══ FXML — danh sách (layout mobile cũ) ════ */

    /** HBox cuộn ngang chứa card phiên đấu giá — layout mobile */
    @FXML private HBox auctionCardRow;

    /** VBox chứa lịch sử 5 lượt đặt giá gần nhất */
    @FXML private VBox bidHistoryList;

    /* ══ FXML — layout desktop ═══════════════════ */

    /** FlowPane chứa card phiên dạng lưới — ưu tiên khi có */
    @FXML private javafx.scene.layout.FlowPane auctionGrid;

    /** VBox trạng thái rỗng — hiện khi không có phiên nào thỏa lọc */
    @FXML private VBox emptyState;

    /** Ô tìm kiếm — lọc theo tên sản phẩm hoặc tên người bán */
    @FXML private TextField txtSearch;

    /** Tên đầy đủ người dùng trong header desktop */
    @FXML private Label lblUserName;

    /** Chữ viết tắt avatar trong header desktop */
    @FXML private Label lblUserInitial;

    /** ComboBox sắp xếp: giá, thời gian, mới nhất */
    @FXML private javafx.scene.control.ComboBox<String> cmbSort;

    /** Chip lọc danh mục Điện tử — toggle: bấm lại để bỏ lọc */
    @FXML private Button chipElec;

    /** Chip lọc danh mục Nghệ thuật */
    @FXML private Button chipArt;

    /** Chip lọc danh mục Xe */
    @FXML private Button chipVeh;

    /** Chip lọc phiên đang chạy (RUNNING) */
    @FXML private Button chipRunning;

    /** Chip lọc phiên chưa mở (OPEN) */
    @FXML private Button chipOpen;

    /** Chip lọc phiên đã kết thúc (FINISHED) */
    @FXML private Button chipFinished;

    /** Nút xóa tất cả bộ lọc — chỉ hiện khi có filter đang áp dụng */
    @FXML private Button btnClearFilter;

    /** Nhãn "X phiên phù hợp" — cập nhật sau mỗi lần lọc */
    @FXML private Label lblCountHint;

    /* ══ FXML — nav bar dưới (layout mobile cũ) ═══════ */

    /** Tab điều hướng Trang chủ */
    @FXML private VBox navHome;
    /** Tab điều hướng Đấu giá */
    @FXML private VBox navAuction;
    /** Tab điều hướng Của tôi (MyBids) */
    @FXML private VBox navMine;
    /** Tab điều hướng Hồ sơ */
    @FXML private VBox navProfile;

    /* ══ State ════════════════════════════════════ */

    /** Người dùng đang đăng nhập — được inject qua setCurrentUser() */
    private User currentUser;

    /** Shell điều hướng — dùng để load screen vào contentPane */
    private MainShellController shell;

    /**
     * Timer Java dùng cho đồng hồ — cập nhật nhãn giờ mỗi 30 giây.
     * Dùng java.util.Timer (không phải JavaFX Timeline) vì chỉ cần update định kỳ,
     * không cần precision cao. Timer được set daemon=true để tự dừng khi app đóng.
     */
    private Timer clockTimer;

    /** Repository truy vấn phiên đấu giá trực tiếp từ DB — dùng trong openBiddingRoom() */
    private final AuctionRepository auctionRepo = new AuctionRepository();

    /** Service nghiệp vụ — cung cấp getLiveAuctions(), getMyRecentBids(), v.v. */
    private final AuctionService auctionService = AuctionService.getInstance();

    /**
     * Bộ lọc danh mục đang áp dụng.
     * Giá trị: "all" (không lọc), "cat-elec", "cat-art", "cat-veh".
     * Tương ứng với dto.Auction.getCategoryFilterKey().
     */
    private String activeCatFilter = "all";

    /**
     * Bộ lọc trạng thái phiên đang áp dụng.
     * Giá trị: "all", "live" (RUNNING), "open", "finished".
     * Mặc định "live" để hiện phiên đang chạy khi mở dashboard.
     */
    private String activeStatusFilter = "live";

    /** Từ khóa tìm kiếm hiện tại (đã lowercase để so sánh không phân biệt hoa thường) */
    private String searchKeyword = "";

    /* ══ DashboardController ════════════════════ */

    /**
     * {@inheritDoc}
     * Lưu user, sau đó gọi populateUI() trên JavaFX thread để cập nhật header và tải dữ liệu.
     */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        Platform.runLater(this::populateUI); // Phải trên JavaFX thread vì update UI
    }

    /**
     * {@inheritDoc}
     * Lưu shell để navigateTo() và openBiddingRoom() có thể load màn hình vào contentPane.
     */
    @Override
    public void setShell(MainShellController shell) {
        this.shell = shell;
    }

    /* ══ initialize() ════════════════════════════ */

    /**
     * Được JavaFX gọi sau khi inject tất cả @FXML fields.
     * Khởi động đồng hồ, cấu hình ComboBox sắp xếp và ẩn nút Clear Filter.
     * currentUser chưa có ở bước này — populateUI() sẽ gọi sau qua setCurrentUser().
     */
    @FXML
    public void initialize() {
        startClock(); // Hiển thị giờ ngay và lên lịch cập nhật mỗi 30 giây

        if (cmbSort != null) {
            // Thêm options sắp xếp vào ComboBox
            cmbSort.getItems().addAll("Giá thấp → cao", "Giá cao → thấp", "Kết thúc sớm nhất", "Mới nhất");
            cmbSort.setPromptText("Sắp xếp…"); // Placeholder khi chưa chọn
        }
        // Ẩn nút Clear Filter ban đầu (không có filter nào đang active)
        if (btnClearFilter != null) { btnClearFilter.setVisible(false); btnClearFilter.setManaged(false); }
    }

    /**
     * Reload: tải lại dữ liệu từ server (nút reload trên header).
     * Gọi lại setCurrentUser() với user hiện tại để trigger populateUI().
     */
    @FXML
    private void onReload() {
        if (currentUser != null) setCurrentUser(currentUser); // Re-inject để trigger populateUI
    }

    /* ══ Đồng hồ ═════════════════════════════════ */

    /**
     * Khởi động Timer cập nhật đồng hồ và lời chào mỗi 30 giây.
     * Gọi updateClock() ngay lần đầu để hiển thị giờ không cần chờ 30 giây.
     * Timer daemon=true — tự dừng khi JVM shutdown, không cần cancel thủ công.
     */
    private void startClock() {
        updateClock(); // Cập nhật ngay khi load màn hình
        clockTimer = new Timer(true); // true = daemon timer, không block JVM shutdown
        // Lên lịch cập nhật mỗi 30 giây (delay đầu 30s, period 30s)
        clockTimer.scheduleAtFixedRate(new TimerTask() {
            @Override public void run() {
                Platform.runLater(() -> updateClock()); // Phải trên JavaFX thread để update UI
            }
        }, 30_000, 30_000); // delay=30s, period=30s
    }

    /**
     * Cập nhật nhãn giờ và lời chào theo buổi trong ngày.
     * Chạy trên JavaFX thread (được gọi từ Platform.runLater()).
     * Lời chào: sáng (0-11h), chiều (12-17h), tối (18-23h).
     */
    private void updateClock() {
        if (lblClock    != null) lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
        if (lblGreeting != null) {
            int hour = LocalTime.now().getHour();
            lblGreeting.setText(hour < 12 ? "Chào buổi sáng" :
                    hour < 18 ? "Chào buổi chiều" : "Chào buổi tối");
        }
    }

    /* ══ Populate UI ══════════════════════════════ */

    /**
     * Điền thông tin người dùng lên header, sau đó tải dữ liệu từ server trên background thread.
     *
     * <p><b>Tại sao dùng Task thay vì gọi trực tiếp?</b>
     * AuctionService.getLiveAuctions() có thể gọi DB hoặc network (qua ServerClient).
     * Gọi trực tiếp trên JavaFX thread sẽ block UI, làm app đứng hình trong khi chờ.
     * Task chạy call() trên background thread, callback setOnSucceeded chạy trên JavaFX thread.</p>
     */
    private void populateUI() {
        if (currentUser != null) {
            // Cập nhật header với thông tin người dùng (mobile và desktop header)
            if (lblUsername    != null) lblUsername.setText(currentUser.getFullName());
            if (lblAvatar      != null) lblAvatar.setText(getInitials(currentUser.getFullName())); // "NA"
            if (lblRole        != null) lblRole.setText("Bidder");
            if (lblUserName    != null) lblUserName.setText(currentUser.getFullName()); // Desktop header
            if (lblUserInitial != null) lblUserInitial.setText(getInitials(currentUser.getFullName()));
        }

        // Task: tải dữ liệu từ service trên background thread
        Task<Void> load = new Task<>() {
            @Override protected Void call() {
                // Tải dữ liệu — có thể hit DB hoặc network
                List<Auction> live   = auctionService.getLiveAuctions(50);              // Tối đa 50 phiên
                List<BidRecord> bids = auctionService.getMyRecentBids(currentUser.getId(), 5); // 5 bid gần nhất
                int wins   = auctionService.getWinCount(currentUser.getId());           // Tổng số thắng
                int active = auctionService.getActiveBidCount(currentUser.getId());     // Bid đang active
                int watch  = auctionService.getWatchlistCount(currentUser.getId());     // Watchlist count

                // Cập nhật UI trên JavaFX thread sau khi có dữ liệu
                Platform.runLater(() -> {
                    updateStats(wins, active, watch);            // Cập nhật 3 ô thống kê
                    renderAuctionCards(live);                    // Render card phiên
                    if (bidHistoryList != null) renderBidHistory(bids); // Render lịch sử bid
                });
                return null; // Task<Void> phải return null
            }
        };
        new Thread(load, "dashboard-load").start(); // Đặt tên thread để debug dễ
    }

    /**
     * Cập nhật 3 ô thống kê cá nhân trên dashboard.
     * Null-safe: kiểm tra từng label trước khi setText (phòng khi layout khác nhau).
     *
     * @param wins   tổng số lần thắng đấu giá
     * @param active số bid đang hoạt động (trong phiên chưa kết thúc)
     * @param watch  số sản phẩm đang theo dõi
     */
    private void updateStats(int wins, int active, int watch) {
        if (lblWinCount    != null) lblWinCount.setText(String.valueOf(wins));
        if (lblActiveCount != null) lblActiveCount.setText(String.valueOf(active));
        if (lblWatchCount  != null) lblWatchCount.setText(String.valueOf(watch));
    }

    /* ══ Render danh sách phiên ══════════════════ */

    /**
     * Render danh sách card phiên đấu giá theo layout ưu tiên.
     *
     * <p><b>Ưu tiên desktop:</b> Nếu auctionGrid != null, dùng FlowPane với card rộng 240px.
     * Nếu không (layout mobile), dùng HBox auctionCardRow cuộn ngang.</p>
     *
     * <p><b>Empty state:</b> Khi list rỗng, hiện emptyState VBox với thông báo "Không tìm thấy phiên nào".
     * setManaged(false) khi ẩn để không chiếm không gian layout.</p>
     *
     * @param auctions danh sách phiên cần hiển thị (đã lọc nếu cần)
     */
    private void renderAuctionCards(List<Auction> auctions) {
        if (auctionGrid != null) {
            // Layout desktop: FlowPane
            auctionGrid.getChildren().clear(); // Xóa card cũ
            for (Auction a : auctions) {
                auctionGrid.getChildren().add(buildDesktopCard(a)); // Thêm card mới
            }
            // Hiện/ẩn empty state
            if (emptyState != null) {
                emptyState.setVisible(auctions.isEmpty());
                emptyState.setManaged(auctions.isEmpty()); // Chiếm/không chiếm không gian
            }
            return; // Đã render desktop, không cần render mobile
        }
        if (auctionCardRow != null) {
            // Layout mobile: HBox cuộn ngang (fallback)
            auctionCardRow.getChildren().clear();
            for (Auction a : auctions) {
                auctionCardRow.getChildren().add(buildAuctionCard(a));
            }
        }
    }

    /**
     * Xây dựng card phiên đấu giá dạng desktop (rộng 240px, có hình emoji placeholder).
     *
     * <p><b>Layout card:</b>
     * <pre>
     *   ┌─────────────────────┐
     *   │  💻 [Điện tử badge] │  ← StackPane imgBox (140px)
     *   ├─────────────────────┤
     *   │  Tên sản phẩm       │
     *   │  Người bán: xxx     │
     *   │  Giá hiện tại: 32M  │
     *   │  📊 47 lượt  ⏱ 18p │  ← HBox bottom
     *   └─────────────────────┘
     * </pre>
     * </p>
     *
     * <p><b>Emoji theo danh mục:</b>
     * cat-elec=💻, cat-art=🎨, cat-veh=🚗, mặc định=📦</p>
     *
     * @param auction dữ liệu phiên cần render
     * @return VBox card hoàn chỉnh, đã gắn sự kiện click → openBiddingRoom()
     */
    private VBox buildDesktopCard(Auction auction) {
        VBox card = new VBox(0); // Spacing 0 vì imgBox và info đã tự padding
        card.getStyleClass().addAll("auction-card-d"); // CSS class cho card desktop
        card.setPrefWidth(240); card.setMaxWidth(240); // Chiều rộng cố định 240px
        card.setOnMouseClicked(e -> openBiddingRoom(auction)); // Click → vào phòng đấu giá

        // Phần hình ảnh: StackPane với nền xám và emoji lớn 48px
        StackPane imgBox = new StackPane();
        imgBox.setMinHeight(140); imgBox.setMaxHeight(140); // Chiều cao cố định
        imgBox.setStyle("-fx-background-color: #e2e8f0; -fx-background-radius: 12 12 0 0;"); // Bo góc trên
        // Chọn emoji theo danh mục sản phẩm
        String emoji = switch (auction.getCategoryStyle()) {
            case "cat-elec" -> "💻";  // Điện tử
            case "cat-art"  -> "🎨";  // Nghệ thuật
            case "cat-veh"  -> "🚗";  // Xe
            default         -> "📦";  // Danh mục khác
        };
        Label catEmoji = new Label(emoji);
        catEmoji.setStyle("-fx-font-size: 48px;"); // Emoji to ở giữa
        // Badge danh mục góc trên trái
        Label catBadge = new Label(auction.getCategoryLabel()); // "Điện tử", "Nghệ thuật", "Xe"
        catBadge.setStyle("-fx-background-color: #2563eb; -fx-text-fill: white; " +
                "-fx-background-radius: 4; -fx-padding: 2 8; -fx-font-size: 11px; -fx-font-weight: bold;");
        StackPane.setAlignment(catBadge, javafx.geometry.Pos.TOP_LEFT); // Căn góc trên trái
        StackPane.setMargin(catBadge, new javafx.geometry.Insets(10, 0, 0, 10)); // Margin trong
        imgBox.getChildren().addAll(catEmoji, catBadge);

        // Phần thông tin: tên, người bán, giá, số bid, timer
        VBox info = new VBox(6); // Spacing 6px giữa các dòng
        info.setStyle("-fx-padding: 14 14 14 14;"); // Padding tất cả 4 cạnh

        // Tên sản phẩm — có thể xuống dòng nếu quá dài
        Label name = new Label(auction.getItemName());
        name.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #0f172a;");
        name.setWrapText(true); // Cho phép xuống dòng

        // Tên người bán (màu xám nhạt)
        Label desc = new Label(auction.getSellerName() != null ? "Người bán: " + auction.getSellerName() : "");
        desc.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748b;");

        // Hàng giá: nhãn "Giá hiện tại:" + giá xanh lá
        HBox priceRow = new HBox(6);
        priceRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label priceLbl = new Label("Giá hiện tại:");
        priceLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748b;"); // Nhãn xám nhạt
        Label priceVal = new Label(auction.formatCurrentPrice()); // "32.500.000đ"
        priceVal.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #16a34a;"); // Xanh lá
        priceRow.getChildren().addAll(priceLbl, priceVal);

        // Xác định có "gấp" không — timer đỏ nếu đã qua 60% thời gian
        String timeStr = auction.formatTimeRemaining(); // "18p", "2g 5p", v.v.
        boolean urgent = auction.getTimeRemainingRatio() > 0.6; // > 60% đã trôi qua → gấp
        Label bidLbl = new Label("📊 " + auction.getBidCount() + " lượt đấu"); // Số bid
        bidLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748b;");
        Label timerLbl = new Label("⏱ " + timeStr); // Thời gian còn lại
        timerLbl.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: "
                + (urgent ? "#dc2626;" : "#2563eb;")); // Đỏ nếu gấp, xanh nếu không

        // Hàng bottom: số bid bên trái, spacer giãn, timer bên phải
        HBox bottom = new HBox(8);
        bottom.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        bottom.getChildren().addAll(bidLbl,
                new javafx.scene.layout.Region() {{ HBox.setHgrow(this, javafx.scene.layout.Priority.ALWAYS); }}, // Spacer
                timerLbl);

        info.getChildren().addAll(name, desc, priceRow, bottom);
        card.getChildren().addAll(imgBox, info);
        return card;
    }

    /**
     * Xây dựng card phiên đấu giá dạng mobile (layout nhỏ gọn, cuộn ngang).
     * Dùng CSS class thay vì inline style để dễ override qua stylesheet.
     *
     * @param auction dữ liệu phiên cần render
     * @return VBox card hoàn chỉnh, đã gắn sự kiện click → openBiddingRoom()
     */
    private VBox buildAuctionCard(Auction auction) {
        VBox card = new VBox(4); // Spacing 4px
        card.getStyleClass().add("auction-card"); // CSS class chung cho card mobile
        card.setOnMouseClicked(e -> openBiddingRoom(auction));

        // Ô hình ảnh placeholder (không có ảnh thật, chỉ là màu nền + badge)
        StackPane imgBox = new StackPane();
        imgBox.getStyleClass().add("card-img-box");
        imgBox.setMinHeight(64); imgBox.setMaxHeight(64);

        // Badge danh mục góc trên trái
        Label catBadge = new Label(auction.getCategoryLabel());
        catBadge.getStyleClass().addAll("card-cat-badge", auction.getCategoryStyle()); // "cat-elec" etc
        StackPane.setAlignment(catBadge, javafx.geometry.Pos.TOP_LEFT);
        imgBox.getChildren().add(catBadge);

        // Tên sản phẩm — giới hạn 112px để không vỡ layout cuộn ngang
        Label name = new Label(auction.getItemName());
        name.getStyleClass().add("card-item-name");
        name.setMaxWidth(112);

        // Giá: nhãn + số
        Label priceLbl = new Label("Giá hiện tại");
        priceLbl.getStyleClass().add("card-price-lbl");
        Label price = new Label(auction.formatCurrentPrice());
        price.getStyleClass().add("card-price");

        // Thanh tiến trình thời gian còn lại
        HBox timerRow = buildTimerBar(auction);

        card.getChildren().addAll(imgBox, name, priceLbl, price, timerRow);
        return card;
    }

    /**
     * Xây dựng thanh tiến trình thời gian còn lại của phiên đấu giá.
     *
     * <p><b>Cách tính:</b> ratio = thời gian đã trôi qua / tổng thời gian.
     * Fill width = 112px * (1 - ratio) — càng gần kết thúc thì thanh càng ngắn.
     * Fill màu đỏ nếu urgent (ratio > 0.6), xanh nếu bình thường.</p>
     *
     * @param auction dữ liệu phiên để tính ratio thời gian
     * @return HBox gồm thanh progress và nhãn thời gian còn lại
     */
    private HBox buildTimerBar(Auction auction) {
        HBox row = new HBox(4);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        double ratio = auction.getTimeRemainingRatio(); // 0.0 (mới bắt đầu) → 1.0 (kết thúc)
        boolean urgent = ratio > 0.6; // Đã qua hơn 60% thời gian → cảnh báo đỏ

        // Track: vùng xám (nền thanh tiến trình)
        HBox track = new HBox();
        track.getStyleClass().add("timer-track");
        HBox.setHgrow(track, Priority.ALWAYS); // Chiếm hết chiều rộng còn lại

        // Fill: phần màu thể hiện thời gian còn lại (ngược: ít ratio → fill rộng)
        HBox fill = new HBox();
        fill.getStyleClass().add(urgent ? "timer-fill-urgent" : "timer-fill-normal"); // Đỏ hoặc xanh
        fill.setMinWidth(0);
        fill.setPrefWidth(112 * (1 - ratio)); // 112px = max width của card; ít thời gian → fill hẹp

        track.getChildren().add(fill);

        // Nhãn thời gian rút gọn
        Label time = new Label(auction.formatTimeRemaining()); // "18p", "2g 5p", "Đã kết thúc"
        time.getStyleClass().add("card-timer-txt");

        row.getChildren().addAll(track, time);
        return row;
    }

    /* ══ Lịch sử đặt giá ════════════════════════ */

    /**
     * Render danh sách 5 lượt đặt giá gần nhất của người dùng.
     * Xóa list cũ rồi thêm từng hàng mới (không dùng ListView để dễ custom style).
     *
     * @param bids danh sách BidRecord từ AuctionService.getMyRecentBids()
     */
    private void renderBidHistory(List<BidRecord> bids) {
        bidHistoryList.getChildren().clear(); // Xóa lịch sử cũ
        for (BidRecord bid : bids) {
            bidHistoryList.getChildren().add(buildBidItem(bid)); // Thêm từng hàng
        }
    }

    /**
     * Xây dựng một dòng trong danh sách lịch sử đặt giá.
     *
     * <p><b>Layout hàng:</b>
     * <pre>
     *   [Avatar] [Tên sản phẩm    ] [Số tiền  ]
     *            [Status text     ] [Status pill]
     * </pre>
     * </p>
     *
     * <p>Click vào hàng → openBiddingRoom() với phiên của bid đó.</p>
     *
     * @param bid thông tin lượt đặt giá
     * @return HBox hàng hoàn chỉnh
     */
    private HBox buildBidItem(BidRecord bid) {
        HBox row = new HBox(10); // Spacing 10px giữa avatar, info, right
        row.getStyleClass().add("bid-item"); // CSS class chung
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        // Click vào hàng để vào phòng đấu giá của lượt bid này
        row.setOnMouseClicked(e -> openBiddingRoom(bid.getAuction()));

        // Avatar ô vuông với màu theo danh mục
        StackPane av = new StackPane();
        av.getStyleClass().addAll("bid-avatar", bid.getCategoryAvStyle()); // "av-elec", "av-art", v.v.
        Label avLbl = new Label(bid.getItemInitial()); // Ký tự đầu tên sản phẩm
        avLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
        av.getChildren().add(avLbl);

        // Cột giữa: tên sản phẩm + subtext (loại phiên, thời gian)
        VBox info = new VBox(2); // Spacing 2px giữa 2 dòng
        HBox.setHgrow(info, Priority.ALWAYS); // Chiếm hết không gian giữa avatar và right
        Label name = new Label(bid.getItemName());
        name.getStyleClass().add("bid-item-name");
        name.setMaxWidth(120); // Giới hạn để không đẩy right sang ngoài
        Label sub = new Label(bid.getSubtext()); // "Phiên #xxx · 14:30"
        sub.getStyleClass().add("bid-item-sub");
        info.getChildren().addAll(name, sub);

        // Cột phải: số tiền + status pill
        VBox right = new VBox(2);
        right.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        Label amt = new Label(bid.formatAmount()); // "32.500.000đ"
        amt.getStyleClass().add("bid-amount");
        Label status = new Label(bid.getStatusLabel()); // "Dẫn đầu", "Bị vượt", "Thắng", "Thua"
        status.getStyleClass().addAll("status-pill", bid.getStatusStyle()); // "pill-lead", "pill-lost", v.v.
        right.getChildren().addAll(amt, status);

        row.getChildren().addAll(av, info, right);
        return row;
    }

    /* ══ Bộ lọc chip ═════════════════════════════ */

    /**
     * Xử lý bấm chip lọc — hỗ trợ cả chip danh mục và chip trạng thái.
     *
     * <p><b>Toggle logic:</b> Bấm chip đang active → bỏ lọc (về "all").
     * Bấm chip khác → set filter mới, bỏ active chip cũ trong nhóm đó.
     * Hai nhóm chip độc lập: danh mục và trạng thái — có thể kết hợp cả hai.</p>
     *
     * <p><b>Cập nhật nút Clear Filter:</b> Hiện khi có ít nhất một filter active.</p>
     *
     * <p><b>Kết quả:</b> Gọi applyFilters() để re-query và render lại.</p>
     *
     * @param e sự kiện action từ chip button được bấm
     */
    @FXML
    private void onFilterTab(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();

        // Phân loại chip theo nhóm
        boolean isCatChip    = clicked == chipElec || clicked == chipArt || clicked == chipVeh;
        boolean isStatusChip = clicked == chipRunning || clicked == chipOpen || clicked == chipFinished;

        if (isCatChip) {
            // Chip danh mục: xác định key lọc tương ứng
            String newCat = clicked == chipElec ? "cat-elec"
                    : clicked == chipArt  ? "cat-art" : "cat-veh";
            if (activeCatFilter.equals(newCat)) {
                // Toggle off: bấm lại chip đang active → bỏ lọc
                activeCatFilter = "all";
                clicked.getStyleClass().remove("filter-chip-ah-on"); // Bỏ active style
            } else {
                // Toggle on: bật chip mới, tắt chip cũ trong nhóm danh mục
                activeCatFilter = newCat;
                // Xóa active style khỏi tất cả chip danh mục trước
                for (Button b : new Button[]{chipElec, chipArt, chipVeh}) {
                    if (b != null) b.getStyleClass().remove("filter-chip-ah-on");
                }
                clicked.getStyleClass().add("filter-chip-ah-on"); // Apply active style cho chip được chọn
            }
        } else if (isStatusChip) {
            // Chip trạng thái: xác định key lọc tương ứng
            String newStatus = clicked == chipRunning ? "live"
                    : clicked == chipOpen    ? "open" : "finished";
            if (activeStatusFilter.equals(newStatus)) {
                // Toggle off: bỏ lọc trạng thái
                activeStatusFilter = "all";
                clicked.getStyleClass().remove("filter-chip-ah-on");
            } else {
                // Toggle on: bật chip mới, tắt chip cũ trong nhóm trạng thái
                activeStatusFilter = newStatus;
                for (Button b : new Button[]{chipRunning, chipOpen, chipFinished}) {
                    if (b != null) b.getStyleClass().remove("filter-chip-ah-on");
                }
                clicked.getStyleClass().add("filter-chip-ah-on");
            }
        }

        // Cập nhật visibility của nút Clear Filter
        boolean hasFilter = !activeCatFilter.equals("all") || !activeStatusFilter.equals("all")
                || !searchKeyword.isBlank();
        if (btnClearFilter != null) {
            btnClearFilter.setVisible(hasFilter);
            btnClearFilter.setManaged(hasFilter); // Không chiếm space khi ẩn
        }

        applyFilters(); // Re-query và render danh sách mới
    }

    /**
     * Lọc danh sách phiên trên background thread, sau đó cập nhật UI.
     *
     * <p><b>Luồng:</b>
     * <ol>
     *   <li>Capture state lọc hiện tại vào final variables (để lambda capture được)</li>
     *   <li>Task.call(): getLiveAuctions(100) → stream filter theo cat/status/keyword</li>
     *   <li>setOnSucceeded: renderAuctionCards() + cập nhật lblCountHint trên JavaFX thread</li>
     * </ol>
     * </p>
     *
     * <p><b>Tại sao getLiveAuctions(100) trong applyFilters?</b>
     * Lọc client-side trên 100 phiên đã tải, không cần query DB riêng mỗi lần filter.
     * Đủ nhanh cho lượng dữ liệu thực tế và giảm số lần hit DB.</p>
     */
    private void applyFilters() {
        // Capture state hiện tại vào final variables để Task lambda có thể dùng
        final String cat    = activeCatFilter;
        final String status = activeStatusFilter;
        final String kw     = searchKeyword;

        Task<List<Auction>> task = new Task<>() {
            @Override protected List<Auction> call() {
                // Lấy tối đa 100 phiên rồi lọc client-side
                return auctionService.getLiveAuctions(100).stream()
                        // Lọc theo danh mục: "all" = không lọc, ngược lại so khớp categoryFilterKey
                        .filter(a -> cat.equals("all") || cat.equals(a.getCategoryFilterKey()))
                        // Lọc theo trạng thái
                        .filter(a -> {
                            if (status.equals("all"))      return true;           // Không lọc
                            if (status.equals("live"))     return a.isLive();     // Đang chạy
                            if (status.equals("open"))     return !a.isLive() && !a.isFinished(); // Chưa mở
                            if (status.equals("finished")) return a.isFinished(); // Đã kết thúc
                            return true;
                        })
                        // Lọc theo từ khóa tìm kiếm (lowercase, so khớp tên phiên hoặc tên người bán)
                        .filter(a -> kw.isBlank()
                                || a.getItemName().toLowerCase().contains(kw)
                                || (a.getSellerName() != null && a.getSellerName().toLowerCase().contains(kw)))
                        .toList();
            }
        };
        task.setOnSucceeded(ev -> {
            List<Auction> result = task.getValue();
            javafx.application.Platform.runLater(() -> {
                renderAuctionCards(result); // Render kết quả đã lọc
                if (lblCountHint != null) lblCountHint.setText(result.size() + " phiên phù hợp"); // Cập nhật counter
            });
        });
        new Thread(task, "filter-auctions").start();
    }

    /* ══ Navigation bar dưới (layout mobile cũ) ════════ */

    /**
     * Đặt tab điều hướng được chọn và xóa active style khỏi các tab khác.
     * Chỉ có một tab active trong cùng một lúc.
     *
     * @param active VBox tab được bấm — sẽ được thêm "nav-active" class
     */
    private void setActiveNav(VBox active) {
        // Xóa active style khỏi tất cả tab
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active"); // Apply active style cho tab được chọn
    }

    /** Tab Trang chủ — không điều hướng, chỉ đổi active state */
    @FXML private void onNavHome()      { setActiveNav(navHome); }
    /** Tab Đấu giá — điều hướng sang AuctionList.fxml */
    @FXML private void onNavAuction()   { setActiveNav(navAuction); navigateTo("/fxml/AuctionList.fxml"); }
    /** Tab Của tôi — điều hướng sang MyBids.fxml */
    @FXML private void onNavMine()      { setActiveNav(navMine);    navigateTo("/fxml/MyBids.fxml"); }
    /** Tab Hồ sơ — điều hướng sang Profile.fxml */
    @FXML private void onNavProfile()   { setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }
    /** Nút Dashboard (desktop nav) — reload Dashboard */
    @FXML private void onNavAuctions()  { navigateTo("/fxml/Dashboard.fxml"); }
    /** Nút Bid của tôi (desktop nav) */
    @FXML private void onNavMyBids()    { navigateTo("/fxml/MyBids.fxml"); }

    /**
     * Đăng xuất và quay về màn hình đăng nhập.
     * Tạo Scene mới với kích thước cố định 900x620 (kích thước login).
     */
    @FXML private void onLogout() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Login.fxml"));
            Parent root = loader.load();
            Stage stage = (Stage) lblClock.getScene().getWindow(); // Lấy Stage từ bất kỳ node nào
            stage.setScene(new Scene(root, 900, 620)); // Về kích thước login
            stage.setMinWidth(900); stage.setMinHeight(620);
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /**
     * Xử lý tìm kiếm từ ô txtSearch hoặc nút Search.
     * Nếu có ô search (desktop layout) → lọc tại chỗ.
     * Nếu không có (mobile layout) → điều hướng sang AuctionList.fxml.
     */
    @FXML private void onSearch() {
        if (txtSearch != null) {
            // Desktop: lấy từ khóa và áp dụng filter client-side
            searchKeyword = txtSearch.getText().trim().toLowerCase();
            boolean hasFilter = !activeCatFilter.equals("all") || !activeStatusFilter.equals("all")
                    || !searchKeyword.isBlank();
            if (btnClearFilter != null) { btnClearFilter.setVisible(hasFilter); btnClearFilter.setManaged(hasFilter); }
            applyFilters();
        } else {
            // Mobile: chuyển sang màn hình tìm kiếm chuyên dụng
            navigateTo("/fxml/AuctionList.fxml");
        }
    }

    /**
     * Mở màn hình thông báo.
     * Ưu tiên dùng shell để giữ sidebar (SPA pattern).
     * Fallback: hiện Alert dialog đơn giản.
     */
    @FXML private void onNotification() {
        if (shell != null) {
            shell.loadScreen("/fxml/Notifications.fxml"); // Load vào contentPane của shell
        } else {
            // Fallback: đếm thông báo và hiện dialog
            int count = MainShellController.NOTIF_LIST.size();
            String msg = count == 0 ? "Chưa có thông báo nào" : "Bạn có " + count + " thông báo";
            new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.INFORMATION, msg,
                    javafx.scene.control.ButtonType.OK)
                    .show();
        }
    }

    /** Điều hướng sang hồ sơ cá nhân */
    @FXML private void onProfile()         { navigateTo("/fxml/Profile.fxml"); }
    /** Điều hướng sang danh sách tất cả phiên */
    @FXML private void onViewAllAuctions() { navigateTo("/fxml/AuctionList.fxml"); }
    /** Điều hướng sang lịch sử đặt giá */
    @FXML private void onViewHistory()     { navigateTo("/fxml/MyBids.fxml"); }
    /** Tính năng chưa triển khai: xem phiên đã thắng */
    @FXML private void onMyWins()          {}
    /** Tính năng chưa triển khai: xem bid đang active */
    @FXML private void onActiveBids()      {}
    /** Tính năng chưa triển khai: xem watchlist */
    @FXML private void onWatchlist()       {}

    /**
     * Trigger applyFilters khi người dùng thay đổi lựa chọn sắp xếp.
     * Hiện tại applyFilters() không dùng cmbSort.getValue() để sort —
     * sắp xếp theo thứ tự DB mặc định. TODO: implement sort theo cmbSort.
     */
    @FXML
    private void onSortChange() {
        applyFilters(); // Re-filter với cùng bộ lọc nhưng có thể sort khác
    }

    /**
     * Xóa toàn bộ bộ lọc và trở về trạng thái mặc định.
     * Mặc định: lọc phiên "live" và "open" (không lọc danh mục, không có từ khóa).
     */
    @FXML
    private void onClearFilter() {
        activeCatFilter    = "all"; // Bỏ lọc danh mục
        activeStatusFilter = "all"; // Bỏ lọc trạng thái
        searchKeyword      = "";    // Xóa từ khóa
        if (txtSearch    != null) txtSearch.clear(); // Xóa ô tìm kiếm
        if (btnClearFilter != null) { btnClearFilter.setVisible(false); btnClearFilter.setManaged(false); }
        // Bỏ active style khỏi tất cả chip
        for (Button b : new Button[]{chipElec, chipArt, chipVeh, chipRunning, chipOpen, chipFinished}) {
            if (b != null) b.getStyleClass().remove("filter-chip-ah-on");
        }
        // Apply default: chip Live và Open active
        if (chipRunning != null) chipRunning.getStyleClass().add("filter-chip-ah-on");
        if (chipOpen    != null) chipOpen.getStyleClass().add("filter-chip-ah-on");
        applyFilters(); // Re-render với filter mặc định
    }

    /* ══ Mở chi tiết phiên ═══════════════════════ */

    /**
     * Mở màn hình ItemDetail (chi tiết phiên đấu giá) cho phiên được chọn.
     *
     * <p><b>Bước thực hiện:</b>
     * <ol>
     *   <li>Load ItemDetail.fxml</li>
     *   <li>Set user và auctionId cho controller</li>
     *   <li>Tạo AuctionDetail từ dto.Auction</li>
     *   <li>Nếu thiếu description → truy vấn thêm từ ItemRepository</li>
     *   <li>Load bid history từ AuctionRepository.findBidsByAuction()</li>
     *   <li>Chuyển sang màn hình qua shell hoặc Stage.setScene()</li>
     * </ol>
     * </p>
     *
     * <p><b>Tại sao load thêm description từ DB?</b>
     * dto.Auction từ getLiveAuctions() không luôn có itemDescription đầy đủ
     * (có thể bị null hoặc blank để giảm payload mạng).
     * ItemRepository.findById() lấy Item domain object có đầy đủ description.</p>
     *
     * @param auction phiên được chọn (click trên card)
     */
    private void openBiddingRoom(Auction auction) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/ItemDetail.fxml")
            );
            Parent root = loader.load();

            ItemDetailController ctrl = loader.getController();
            ctrl.setCurrentUser(currentUser);
            ctrl.setAuctionId(auction.getAuctionId(), (long) auction.getStartPrice()); // Truyền ID và giá khởi điểm

            // Tạo AuctionDetail — view model của ItemDetailController
            ItemDetailController.AuctionDetail detail = new ItemDetailController.AuctionDetail();
            detail.id          = auction.getAuctionId();
            detail.name        = auction.getItemName();
            detail.sellerName  = auction.getSellerName() != null ? auction.getSellerName() : "—";
            // Tạo initials từ tên seller (tối thiểu 2 ký tự)
            detail.sellerInitials = detail.sellerName.length() >= 2
                    ? detail.sellerName.substring(0, 2).toUpperCase() : "??";
            detail.category    = auction.getCategoryLabel(); // "Điện tử", "Nghệ thuật", "Xe"
            detail.description = auction.getItemDescription(); // Có thể null

            // Bổ sung description từ DB nếu thiếu
            if (detail.description == null || detail.description.isBlank()) {
                var dbAuction = auctionRepo.findById(auction.getAuctionId()); // Tìm domain Auction
                if (dbAuction != null) {
                    var item = new com.bidvault.repository.ItemRepository().findById(dbAuction.getItemId());
                    if (item != null && item.getDescription() != null) {
                        detail.description = item.getDescription(); // Lấy description từ Item
                    }
                }
            }

            detail.currentPrice  = (long) auction.getCurrentPriceRaw(); // Giá hiện tại (VND)
            detail.startPrice    = (long) auction.getStartPrice();        // Giá khởi điểm
            detail.minIncrement  = UI.DEFAULT_MIN_INCREMENT;              // Hằng số mặc định 500K
            detail.bidCount      = auction.getBidCount();

            // Tính số giây còn lại từ endTime
            if (auction.getEndTime() != null) {
                java.time.Duration rem = java.time.Duration.between(
                        java.time.LocalDateTime.now(), auction.getEndTime());
                detail.secondsRemaining = Math.max(0, rem.toSeconds()); // Không âm
            } else {
                detail.secondsRemaining = 86400L; // Mặc định 24h nếu không có endTime
            }
            // Xác định state: LIVE nếu auction.isLive(), OPEN nếu không
            detail.state = auction.isLive()
                    ? ItemDetailController.AuctionState.LIVE
                    : ItemDetailController.AuctionState.OPEN;

            // Load bid history từ DB — thêm màu avatar theo người dùng
            java.util.List<AuctionRepository.BidHistoryEntry> bids =
                    auctionRepo.findBidsByAuction(detail.id); // Lấy danh sách bid từ DB
            String myUser2 = currentUser != null ? currentUser.getUsername() : "";
            for (AuctionRepository.BidHistoryEntry b : bids) {
                boolean isMine2 = b.username.equals(myUser2); // Có phải bid của mình không?
                detail.bidHistory.add(new ItemDetailController.BidEntry(
                        b.username, b.initials(),       // Tên + initials
                        b.formatTime(),                  // Thời gian định dạng
                        isMine2 ? UI.AVATAR_BG_MINE : UI.AVATAR_BG_OTHER, // Màu nền avatar
                        isMine2 ? UI.AVATAR_FG_MINE : UI.AVATAR_FG_OTHER, // Màu chữ avatar
                        (long) b.amount,                 // Số tiền đặt giá
                        detail.bidHistory.isEmpty()      // isHighest: true nếu là bid đầu tiên trong list
                ));
            }

            ctrl.setAuction(detail); // Inject AuctionDetail vào ItemDetailController để render

            // Điều hướng: ưu tiên shell (SPA), fallback về Stage.setScene()
            if (shell != null) {
                ctrl.setShell(shell);                                   // Inject shell reference
                shell.getContentPane().getChildren().setAll(root);      // Thay nội dung contentPane
            } else {
                // Standalone mode (không có shell): tạo Scene mới với kích thước window hiện tại
                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight()));
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    /* ══ Dialog hồ sơ popup ══════════════════════ */

    /**
     * Hiển thị hồ sơ cá nhân người dùng trong Dialog đơn giản.
     * Dùng GridPane 2 cột (key: value) để trình bày thông tin.
     * Chỉ dùng khi không có màn hình Profile riêng.
     */
    private void showProfilePopup() {
        if (currentUser == null) return;

        javafx.scene.control.Dialog<Void> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Ho so ca nhan");
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);

        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(16); // Khoảng cách cột
        grid.setVgap(10); // Khoảng cách hàng
        grid.setPadding(new javafx.geometry.Insets(20)); // Padding trong dialog

        // Thêm từng dòng thông tin (key: value)
        int row = 0;
        addProfileRow(grid, row++, "Ho ten",   currentUser.getFullName() != null ? currentUser.getFullName() : "—");
        addProfileRow(grid, row++, "Username", "@" + currentUser.getUsername());
        addProfileRow(grid, row++, "Email",    currentUser.getEmail()    != null ? currentUser.getEmail()    : "—");
        addProfileRow(grid, row,   "Vai tro",  currentUser.getRole().name()); // BIDDER, SELLER, ADMIN

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(320);
        dialog.showAndWait(); // Modal dialog — chặn đến khi người dùng đóng
    }

    /**
     * Thêm một dòng nhãn-giá trị vào GridPane của dialog hồ sơ.
     *
     * @param grid  GridPane đích
     * @param row   chỉ số hàng (0-based)
     * @param key   nhãn mô tả (ví dụ: "Ho ten")
     * @param value giá trị hiển thị (ví dụ: "Nguyễn Văn An")
     */
    private void addProfileRow(javafx.scene.layout.GridPane grid, int row, String key, String value) {
        javafx.scene.control.Label k = new javafx.scene.control.Label(key + ":");
        k.setStyle("-fx-font-weight: bold; -fx-text-fill: #888;"); // Nhãn xám đậm
        javafx.scene.control.Label v = new javafx.scene.control.Label(value);
        grid.add(k, 0, row); // Cột 0: nhãn
        grid.add(v, 1, row); // Cột 1: giá trị
    }

    /* ══ Navigation ═════════════════════════════ */

    /**
     * Điều hướng sang màn hình FXML chỉ định.
     * Ưu tiên shell (SPA: giữ sidebar, chỉ đổi contentPane).
     * Fallback: tạo Scene mới kích thước 390x844 (mobile).
     *
     * <p>Pattern inject: kiểm tra DashboardController và ShellAware trước khi inject.</p>
     *
     * @param fxmlPath đường dẫn FXML, ví dụ "/fxml/Profile.fxml"
     */
    private void navigateTo(String fxmlPath) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            // Inject currentUser vào controller nếu implement DashboardController
            if (ctrl instanceof DashboardController dc) {
                dc.setCurrentUser(currentUser);
            }
            if (shell != null) {
                // SPA pattern: inject shell vào sub-controller, load vào contentPane
                if (ctrl instanceof ShellAware sa) sa.setShell(shell);
                shell.getContentPane().getChildren().setAll(root); // Thay nội dung giữ sidebar
                return;
            }
            // Fallback standalone: tạo Scene mới (mobile kích thước)
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    /* ══ Helpers ═════════════════════════════════ */

    /**
     * Lấy chữ viết tắt từ họ tên đầy đủ.
     * Logic: lấy ký tự đầu của từ đầu và từ cuối.
     * Ví dụ: "Nguyễn Văn An" → ["Nguyễn","Văn","An"] → "NA".
     * Tên đơn: "An" → "AN" (2 ký tự đầu).
     *
     * @param name họ tên đầy đủ
     * @return chuỗi 1-2 ký tự viết hoa, hoặc "?" nếu name null/blank
     */
    private String getInitials(String name) {
        if (name == null || name.isBlank()) return "?"; // Guard
        String[] parts = name.trim().split("\\s+"); // Tách theo khoảng trắng (1 hoặc nhiều)
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(); // Tên đơn
        return (parts[0].charAt(0) + "" + parts[parts.length - 1].charAt(0)).toUpperCase(); // Đầu + cuối
    }

    /**
     * Dọn dẹp clockTimer khi màn hình bị đóng.
     * Gọi trong onBack() hoặc khi MainShellController thay màn hình khác.
     */
    public void onClose() {
        if (clockTimer != null) clockTimer.cancel(); // Hủy timer để tránh TimerTask chạy sau khi màn hình đóng
    }
}
