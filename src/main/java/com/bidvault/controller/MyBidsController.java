package com.bidvault.controller;

import com.bidvault.domain.user.User;
import com.bidvault.service.AuctionService;
import com.bidvault.dto.Auction;
import com.bidvault.repository.AuctionRepository;
import javafx.concurrent.Task;
import com.bidvault.controller.BiddingRoomController;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.text.NumberFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Controller cho màn hình lịch sử bid của người dùng (History.fxml / MyBids.fxml).
 * Hỗ trợ cả layout desktop (bảng) và layout mobile (card).
 * Tải dữ liệu bid từ {@link AuctionRepository} và render theo bộ lọc đang chọn.
 */
public class MyBidsController implements DashboardController, ShellAware {

    /**
     * Trạng thái của một lượt bid trong hệ thống.
     */
    public enum BidStatus {
        /** Đang dẫn đầu trong phiên đấu giá đang chạy. */
        LEADING,
        /** Bị vượt giá trong phiên đấu giá đang chạy. */
        LOSING,
        /** Đã thắng phiên đấu giá kết thúc. */
        WON,
        /** Thua phiên đấu giá kết thúc. */
        LOST,
        /** Đang chờ thanh toán. */
        PENDING,
        /** Đã hoàn tất giao dịch. */
        DONE,
        /** Phiên đấu giá ở trạng thái mở. */
        OPEN
    }

    /**
     * Đại diện cho một bản ghi bid hiển thị trên UI.
     */
    public static class BidRecord {

        /** Mã định danh phiên đấu giá. */
        public String    id;

        /** Tên sản phẩm được đấu giá. */
        public String    itemName;

        /** Danh mục sản phẩm. */
        public String    category;

        /** Tên người bán. */
        public String    sellerName;

        /** Icon biểu tượng danh mục sản phẩm. */
        public String    thumbIcon;

        /** Nhãn tháng để nhóm theo tháng (ví dụ: "THÁNG 5 · 2025"). */
        public String    monthLabel;

        /** Nhãn ngày hiển thị (ví dụ: "15/05"). */
        public String    dateLabel;

        /** Giá hiện tại của phiên đấu giá. */
        public long      currentPrice;

        /** Giá bid của người dùng. */
        public long      myBid;

        /** Trạng thái của bid. */
        public BidStatus status;

        /** Tỷ lệ thời gian còn lại (0.0 - 1.0) dùng cho progress bar. */
        public double    timerRatio;

        /** Văn bản hiển thị thời gian còn lại. */
        public String    timerLabel;

        /** Xác định phiên đang trong trạng thái trực tiếp (LEADING hoặc LOSING). */
        public boolean   isLive;

        /**
         * Tạo một bản ghi bid với đầy đủ thông tin.
         *
         * @param id           mã phiên đấu giá
         * @param itemName     tên sản phẩm
         * @param category     danh mục sản phẩm
         * @param sellerName   tên người bán
         * @param thumbIcon    icon danh mục
         * @param monthLabel   nhãn tháng
         * @param dateLabel    nhãn ngày
         * @param currentPrice giá hiện tại
         * @param myBid        giá bid của người dùng
         * @param status       trạng thái bid
         * @param timerRatio   tỷ lệ thời gian còn lại
         * @param timerLabel   văn bản thời gian còn lại
         */
        public BidRecord(String id, String itemName, String category, String sellerName,
                         String thumbIcon, String monthLabel, String dateLabel,
                         long currentPrice, long myBid,
                         BidStatus status, double timerRatio, String timerLabel) {
            this.id = id; this.itemName = itemName; this.category = category;
            this.sellerName = sellerName; this.thumbIcon = thumbIcon;
            this.monthLabel = monthLabel; this.dateLabel = dateLabel;
            this.currentPrice = currentPrice; this.myBid = myBid;
            this.status = status; this.timerRatio = timerRatio;
            this.timerLabel = timerLabel;
            this.isLive = (status == BidStatus.LEADING || status == BidStatus.LOSING);
        }
    }

    /** Nhãn đồng hồ thời gian thực (mobile layout). */
    @FXML private Label  lblClock;

    /** Nhãn tổng số lượt bid (mobile layout). */
    @FXML private Label  lblTotalBids;

    /** Nhãn số phiên thắng (mobile layout). */
    @FXML private Label  lblWonCount;

    /** Nhãn số phiên đang live (mobile layout). */
    @FXML private Label  lblLiveCount;

    /** Nhãn số phiên thua (mobile layout). */
    @FXML private Label  lblLostCount;

    /** Nhãn tổng chi tiêu (mobile layout). */
    @FXML private Label  lblTotalSpent;

    /** Nút tab "Tất cả" (mobile layout). */
    @FXML private Button tabAll;

    /** Nút tab "Đang live" (mobile layout). */
    @FXML private Button tabLive;

    /** Nút tab "Thắng" (mobile layout). */
    @FXML private Button tabWon;

    /** Nút tab "Thua" (mobile layout). */
    @FXML private Button tabLost;

    /** Nút tab "Chờ xử lý" (mobile layout). */
    @FXML private Button tabPending;

    /** Container chứa danh sách card bid (mobile layout). */
    @FXML private VBox   bidContainer;

    /** Vùng hiển thị khi danh sách trống. */
    @FXML private VBox   emptyState;

    /** Nút điều hướng trang chủ (mobile nav). */
    @FXML private VBox   navHome;

    /** Nút điều hướng danh sách đấu giá (mobile nav). */
    @FXML private VBox   navAuction;

    /** Nút điều hướng bid của tôi (mobile nav). */
    @FXML private VBox   navMine;

    /** Nút điều hướng hồ sơ (mobile nav). */
    @FXML private VBox   navProfile;

    /** Nút tab "Của tôi" (desktop layout). */
    @FXML private Button tabMine;

    /** Nút tab "Đang dẫn" (desktop layout). */
    @FXML private Button tabLeading;

    /** Nút tab "Bị vượt" (desktop layout). */
    @FXML private Button tabOutbid;

    /** Nút tab "Đã thắng" (desktop layout). */
    @FXML private Button tabWonBtn;

    /** Nút tab "Tất cả" (desktop layout). */
    @FXML private Button tabAllBids;

    /** Container chứa các hàng bảng (desktop layout). */
    @FXML private VBox   tableRows;

    /** Container chứa các hàng tóm tắt số liệu (desktop layout). */
    @FXML private VBox   summaryRows;

    /** Nhãn phụ đề màn hình (desktop layout). */
    @FXML private Label  lblSubtitle;

    /** Nhãn hiển thị số dư (desktop layout). */
    @FXML private Label  lblBalance;

    /** Nhãn hiển thị doanh thu (desktop layout). */
    @FXML private Label  lblRevenue;

    /** Card số dư (desktop layout). */
    @FXML private VBox   balanceCard;

    /** Card doanh thu (desktop layout). */
    @FXML private VBox   revenueCard;

    /** Ô tìm kiếm theo tên sản phẩm (desktop layout). */
    @FXML private javafx.scene.control.TextField txtSearch;

    /** Hộp chọn tiêu chí sắp xếp (desktop layout). */
    @FXML private javafx.scene.control.ComboBox<String> cmbSort;

    /** Nhãn cột "Bidder" trên bảng (desktop layout). */
    @FXML private Label  colBidder;

    /** Người dùng hiện đang đăng nhập. */
    private User   currentUser;

    /** Tham chiếu đến shell chính để điều hướng. */
    private MainShellController shell;

    /** Bộ lọc đang áp dụng: ALL / LIVE / LOST_LIVE / WON. */
    private String activeFilter = "ALL";

    /** Tiêu chí sắp xếp đang áp dụng. */
    private String activeSort   = "date";

    /** Bộ định dạng số theo locale Việt Nam. */
    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    /** Dịch vụ quản lý phiên đấu giá. */
    private final AuctionService    auctionService = AuctionService.getInstance();

    /** Repository truy xuất dữ liệu phiên đấu giá. */
    private final AuctionRepository auctionRepo    = new AuctionRepository();

    /** Danh sách toàn bộ bản ghi bid của người dùng hiện tại. */
    private List<BidRecord> allBids = new ArrayList<>();

    /** {@inheritDoc} */
    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    /**
     * {@inheritDoc}
     * Lưu người dùng và tải dữ liệu bid.
     */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadData();
    }

    /**
     * Khởi tạo controller sau khi FXML được nạp và cập nhật đồng hồ nếu có.
     */
    @FXML
    public void initialize() {
        if (lblClock != null) updateClock();
    }

    /** Xử lý sự kiện tải lại dữ liệu. */
    @FXML private void onReload() { loadData(); }

    /**
     * Xử lý sự kiện chuyển tab trên desktop layout.
     * Xác định bộ lọc mới dựa trên nút được nhấn và render lại danh sách.
     *
     * @param e sự kiện action chứa nút nguồn
     */
    @FXML private void onTabChange(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();

        for (Button b : new Button[]{tabMine, tabLeading, tabOutbid, tabWonBtn, tabAllBids}) {
            if (b != null) b.getStyleClass().removeAll("screen-tab-active");
        }
        if (clicked != null) clicked.getStyleClass().add("screen-tab-active");

        if      (clicked == tabLeading) activeFilter = "LIVE";
        else if (clicked == tabOutbid)  activeFilter = "LOST_LIVE";
        else if (clicked == tabWonBtn)  activeFilter = "WON";
        else if (clicked == tabAllBids) activeFilter = "ALL";
        else                            activeFilter = "ALL";

        renderList();
    }

    /** Xử lý sự kiện tìm kiếm và render lại danh sách theo từ khóa. */
    @FXML private void onSearch() { renderList(); }

    /**
     * Tải danh sách bid của người dùng hiện tại từ database trên background thread.
     * Sau khi hoàn thành, refresh summary và render danh sách.
     */
    private void loadData() {
        if (currentUser == null) return;

        Task<List<BidRecord>> task = new Task<>() {
            @Override
            protected List<BidRecord> call() {
                List<BidRecord> result = new ArrayList<>();
                List<com.bidvault.repository.AuctionRepository.BidRecord> raw =
                        auctionRepo.findBidsByUser(currentUser.getId());

                for (com.bidvault.repository.AuctionRepository.BidRecord r : raw) {
                    BidStatus status = mapStatus(r);
                    double timerRatio = 0;
                    String timerLabel = "";
                    if ("RUNNING".equals(r.status)) {
                        com.bidvault.domain.auction.Auction auction = auctionRepo.findById(r.auctionId);
                        if (auction != null && auction.getEndTime() != null) {
                            java.time.Duration rem = java.time.Duration.between(
                                    java.time.LocalDateTime.now(), auction.getEndTime());
                            if (!rem.isNegative()) {
                                long h = rem.toHours(), m = rem.toMinutesPart();
                                timerLabel = h > 0 ? h + "g " + m + "p" : m + "p";
                                // Tính tỷ lệ thời gian đã trôi qua so với tổng 24 giờ
                                timerRatio = Math.max(0, Math.min(1, 1.0 - rem.toSeconds() / (24.0 * 3600)));
                            } else { timerLabel = "Kết thúc"; timerRatio = 1.0; }
                        }
                    }
                    result.add(new BidRecord(
                            r.auctionId, r.itemName, r.category, "—",
                            categoryIcon(r.category),
                            parseMonthLabel(r.timestamp), parseDateLabel(r.timestamp),
                            (long) r.currentPrice, (long) r.myBid,
                            status, timerRatio, timerLabel
                    ));
                }
                return result;
            }
        };

        task.setOnSucceeded(e -> {
            allBids = task.getValue();
            refreshSummary();
            renderList();
            refreshDesktopSummary();
        });
        task.setOnFailed(e -> System.err.println("[MyBids] loadData error: "
                + task.getException().getMessage()));
        new Thread(task, "mybids-load").start();
    }

    /**
     * Cập nhật panel tóm tắt số liệu trên desktop layout.
     * Hiển thị tổng bid, phiên thắng, đang dẫn, bị vượt và tổng chi tiêu.
     */
    private void refreshDesktopSummary() {
        if (summaryRows == null) return;
        Platform.runLater(() -> {
            long total  = allBids.size();
            long won    = allBids.stream().filter(b -> b.status == BidStatus.WON || b.status == BidStatus.DONE).count();
            long live   = allBids.stream().filter(b -> b.isLive).count();
            long losing = allBids.stream().filter(b -> b.status == BidStatus.LOSING).count();
            long spent  = allBids.stream()
                    .filter(b -> b.status == BidStatus.WON || b.status == BidStatus.DONE)
                    .mapToLong(b -> b.myBid).sum();

            summaryRows.getChildren().clear();
            addSummaryRow("Tổng lượt bid", String.valueOf(total));
            addSummaryRow("Phiên thắng", String.valueOf(won));
            addSummaryRow("Đang dẫn đầu", String.valueOf(live));
            addSummaryRow("Bị vượt giá", String.valueOf(losing));
            addSummaryRow("Tổng chi tiêu", formatShort(spent));
        });
    }

    /**
     * Thêm một hàng tóm tắt gồm key-value vào panel {@link #summaryRows}.
     *
     * @param key  nhãn mô tả
     * @param val  giá trị hiển thị
     */
    private void addSummaryRow(String key, String val) {
        if (summaryRows == null) return;
        HBox row = new HBox();
        row.setStyle("-fx-padding: 7 0; -fx-border-color: transparent transparent #F0EFEB transparent; -fx-border-width: 0 0 1 0;");
        row.setAlignment(Pos.CENTER_LEFT);
        Label k = new Label(key);
        k.setStyle("-fx-font-size: 12px; -fx-text-fill: #888880;");
        Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
        Label v = new Label(val);
        v.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #1A1A26;");
        row.getChildren().addAll(k, sp, v);
        summaryRows.getChildren().add(row);
    }

    /**
     * Chuyển đổi trạng thái bid từ dạng raw database sang enum {@link BidStatus}.
     *
     * @param r bản ghi bid thô từ database
     * @return trạng thái bid tương ứng
     */
    private BidStatus mapStatus(com.bidvault.repository.AuctionRepository.BidRecord r) {
        return switch (r.status) {
            case "RUNNING" -> r.isLeading() ? BidStatus.LEADING : BidStatus.LOSING;
            // isLeading() yêu cầu status == "RUNNING" nên không dùng được cho phiên FINISHED/PAID.
            // Thay bằng so sánh trực tiếp: nếu giá đặt của user >= giá hiện tại cuối cùng → thắng.
            case "FINISHED", "PAID" -> (r.myBid >= r.currentPrice) ? BidStatus.WON : BidStatus.LOST;
            case "CANCELED" -> BidStatus.LOST;
            default -> BidStatus.OPEN;
        };
    }

    /**
     * Phân tích chuỗi timestamp và trả về nhãn tháng dạng "THÁNG M · YYYY".
     *
     * @param timestamp chuỗi timestamp định dạng "YYYY-MM-DD ..."
     * @return nhãn tháng, hoặc "—" nếu không phân tích được
     */
    private String parseMonthLabel(String timestamp) {
        if (timestamp == null) return "—";
        try {
            String[] parts = timestamp.split("-");
            int month = Integer.parseInt(parts[1]);
            int year  = Integer.parseInt(parts[0]);
            String[] months = {"","THÁNG 1","THÁNG 2","THÁNG 3","THÁNG 4","THÁNG 5","THÁNG 6",
                    "THÁNG 7","THÁNG 8","THÁNG 9","THÁNG 10","THÁNG 11","THÁNG 12"};
            return months[month] + " · " + year;
        } catch (Exception e) { return "—"; }
    }

    /**
     * Phân tích chuỗi timestamp và trả về nhãn ngày dạng "DD/MM".
     *
     * @param timestamp chuỗi timestamp định dạng "YYYY-MM-DD ..."
     * @return nhãn ngày, hoặc "—" nếu không phân tích được
     */
    private String parseDateLabel(String timestamp) {
        if (timestamp == null) return "—";
        try {
            String[] parts = timestamp.split(" ")[0].split("-");
            return parts[2] + "/" + parts[1];
        } catch (Exception e) { return "—"; }
    }

    /**
     * Trả về icon emoji tương ứng với danh mục sản phẩm.
     *
     * @param cat tên danh mục (không phân biệt hoa thường)
     * @return chuỗi emoji icon
     */
    private String categoryIcon(String cat) {
        if (cat == null) return "📦";
        return switch (cat.toUpperCase()) {
            case "ELECTRONICS" -> "📱";
            case "ART"         -> "🖼";
            case "VEHICLE"     -> "🚗";
            default            -> "📦";
        };
    }

    /**
     * Cập nhật nhãn đồng hồ với giờ hiện tại.
     */
    private void updateClock() {
        if (lblClock != null)
            lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /**
     * Cập nhật các nhãn tóm tắt trên mobile layout.
     */
    private void refreshSummary() {
        if (lblTotalBids == null) return;
        long total  = allBids.size();
        long won    = allBids.stream().filter(b -> b.status == BidStatus.WON || b.status == BidStatus.DONE).count();
        long live   = allBids.stream().filter(b -> b.isLive).count();
        long losing = allBids.stream().filter(b -> b.status == BidStatus.LOSING).count();
        long spent  = allBids.stream()
                .filter(b -> b.status == BidStatus.WON || b.status == BidStatus.DONE)
                .mapToLong(b -> b.myBid).sum();
        lblTotalBids.setText(String.valueOf(total));
        lblWonCount.setText(String.valueOf(won));
        lblLiveCount.setText(String.valueOf(live));
        lblLostCount.setText(String.valueOf(losing));
        lblTotalSpent.setText(formatShort(spent));
    }

    /**
     * Xử lý sự kiện chọn tab lọc trên mobile layout.
     * Xác định bộ lọc mới và render lại danh sách.
     *
     * @param e sự kiện action chứa nút nguồn
     */
    @FXML private void onFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{tabAll, tabLive, tabWon, tabLost, tabPending}) {
            if (b != null) b.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabLive)    activeFilter = "LIVE";
        else if (clicked == tabWon)     activeFilter = "WON";
        else if (clicked == tabLost)    activeFilter = "LOST";
        else if (clicked == tabPending) activeFilter = "PENDING";
        else                            activeFilter = "ALL";

        renderList();
    }

    /**
     * Render danh sách bid theo layout phù hợp.
     * Ưu tiên desktop table nếu có {@link #tableRows}; ngược lại dùng mobile cards.
     */
    private void renderList() {
        if (tableRows != null) {
            renderDesktopTable();
            return;
        }
        if (bidContainer == null) return;
        renderMobileCards();
    }

    /**
     * Render bảng bid cho desktop layout.
     * Lọc theo {@link #activeFilter} và từ khóa tìm kiếm, sau đó xây dựng các hàng bảng.
     */
    private void renderDesktopTable() {
        String keyword = txtSearch != null ? txtSearch.getText().toLowerCase().trim() : "";

        List<BidRecord> filtered = allBids.stream()
                .filter(b -> switch (activeFilter) {
                    case "LIVE"      -> b.isLive && b.status == BidStatus.LEADING;
                    case "LOST_LIVE" -> b.status == BidStatus.LOSING;
                    case "WON"       -> b.status == BidStatus.WON || b.status == BidStatus.DONE;
                    default          -> true;
                })
                .filter(b -> keyword.isBlank() || b.itemName.toLowerCase().contains(keyword))
                .collect(Collectors.toList());

        tableRows.getChildren().clear();
        if (emptyState != null) { emptyState.setVisible(filtered.isEmpty()); emptyState.setManaged(filtered.isEmpty()); }

        for (BidRecord rec : filtered) {
            HBox row = new HBox();
            row.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: transparent transparent #F0EFEB transparent; -fx-border-width: 0 0 1 0; -fx-padding: 9 12;");
            row.setAlignment(Pos.CENTER_LEFT);

            VBox product = new VBox(2);
            HBox.setHgrow(product, Priority.ALWAYS);
            product.setMinWidth(220);
            Label pName = new Label(rec.itemName);
            pName.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #1A1A26;");
            Label pSub = new Label(rec.category + " · #" + rec.id);
            pSub.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #888880;");
            product.getChildren().addAll(pName, pSub);

            Label amount = new Label(formatPrice(rec.myBid));
            amount.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #E85D26; -fx-min-width: 130px;");

            Label time = new Label(rec.dateLabel);
            time.setStyle("-fx-font-size: 12px; -fx-text-fill: #888880; -fx-min-width: 150px;");

            Label status = new Label(statusText(rec.status));
            status.setStyle(statusInlineStyle(rec.status) + " -fx-background-radius: 20; -fx-padding: 3 10; -fx-font-size: 11px; -fx-font-weight: bold; -fx-min-width: 130px;");

            row.getChildren().addAll(product, amount, time, status);
            tableRows.getChildren().add(row);
        }
    }

    /**
     * Trả về inline CSS style cho badge trạng thái bid trên desktop table.
     *
     * @param s trạng thái bid
     * @return chuỗi CSS inline style (màu nền và màu chữ)
     */
    private String statusInlineStyle(BidStatus s) {
        return switch (s) {
            case LEADING -> "-fx-background-color: #EAF3DE; -fx-text-fill: #27500A;";
            case LOSING  -> "-fx-background-color: #FCEBEB; -fx-text-fill: #791F1F;";
            case WON, DONE -> "-fx-background-color: #E1F5EE; -fx-text-fill: #085041;";
            case LOST    -> "-fx-background-color: #FCEBEB; -fx-text-fill: #791F1F;";
            default      -> "-fx-background-color: #F1EFE8; -fx-text-fill: #444441;";
        };
    }

    /**
     * Render danh sách card bid cho mobile layout, nhóm theo tháng.
     */
    private void renderMobileCards() {
        List<BidRecord> filtered = allBids.stream()
                .filter(b -> switch (activeFilter) {
                    case "LIVE"    -> b.isLive;
                    case "WON"     -> b.status == BidStatus.WON || b.status == BidStatus.DONE;
                    case "LOST"    -> b.status == BidStatus.LOST;
                    case "PENDING" -> b.status == BidStatus.WON;
                    default        -> true;
                })
                .collect(Collectors.toList());

        bidContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        if (emptyState != null) { emptyState.setVisible(empty); emptyState.setManaged(empty); }
        if (empty) return;

        Map<String, List<BidRecord>> grouped = new LinkedHashMap<>();
        for (BidRecord b : filtered)
            grouped.computeIfAbsent(b.monthLabel, k -> new ArrayList<>()).add(b);

        for (Map.Entry<String, List<BidRecord>> entry : grouped.entrySet()) {
            Label monthHdr = new Label(entry.getKey());
            monthHdr.getStyleClass().add("month-header");
            bidContainer.getChildren().add(monthHdr);
            for (BidRecord rec : entry.getValue()) {
                VBox card = buildMobileCard(rec);
                VBox.setMargin(card, new javafx.geometry.Insets(0, 0, 7, 0));
                bidContainer.getChildren().add(card);
            }
        }
    }

    /**
     * Xây dựng một card bid cho mobile layout.
     *
     * @param rec bản ghi bid cần hiển thị
     * @return {@link VBox} card hoàn chỉnh
     */
    private VBox buildMobileCard(BidRecord rec) {
        VBox card = new VBox(0);
        card.getStyleClass().add("bid-card");
        if (rec.status == BidStatus.WON || rec.status == BidStatus.DONE) card.getStyleClass().add("bid-card-won");
        else if (rec.status == BidStatus.LOSING) card.getStyleClass().add("bid-card-losing");

        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.TOP_LEFT);

        VBox info = new VBox(3); HBox.setHgrow(info, Priority.ALWAYS); info.setMinWidth(0);
        Label name = new Label(rec.itemName); name.getStyleClass().add("item-name"); name.setMaxWidth(Double.MAX_VALUE);
        Label cat  = new Label(rec.category); cat.getStyleClass().add("item-cat");
        HBox priceRow = new HBox(4); priceRow.setAlignment(Pos.BASELINE_LEFT);
        Label pLbl = new Label(priceLblText(rec)); pLbl.getStyleClass().add("price-lbl");
        Label pVal = new Label(formatPrice(rec.currentPrice)); pVal.getStyleClass().add("price-val");
        priceRow.getChildren().addAll(pLbl, pVal);
        info.getChildren().addAll(name, cat, priceRow);

        VBox right = new VBox(4); right.setAlignment(Pos.TOP_RIGHT);
        Label pill = new Label(statusText(rec.status));
        pill.getStyleClass().addAll("status-pill", statusPillStyle(rec.status));
        Label date = new Label(rec.dateLabel); date.getStyleClass().add("item-date");
        right.getChildren().addAll(pill, date);

        topRow.getChildren().addAll(info, right);
        card.getChildren().add(topRow);
        return card;
    }

    /** Xử lý sự kiện thay đổi tiêu chí sắp xếp. */
    @FXML private void onToggleSort() { renderList(); }

    /** Xử lý sự kiện khám phá thêm phiên đấu giá (điều hướng về Dashboard). */
    @FXML private void onExplore()    { navigateTo("/fxml/Dashboard.fxml"); }

    /**
     * Cập nhật trạng thái active cho nav button được chọn trong mobile nav.
     *
     * @param active nút nav cần đánh dấu active
     */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            if (n != null) n.getStyleClass().remove("nav-active");
        }
        if (active != null) active.getStyleClass().add("nav-active");
    }

    /** Xử lý điều hướng về trang chủ (mobile nav). */
    @FXML private void onNavHome()    { if (navHome    != null) setActiveNav(navHome);    navigateTo("/fxml/Dashboard.fxml"); }

    /** Xử lý điều hướng đến danh sách đấu giá (mobile nav). */
    @FXML private void onNavAuction() { if (navAuction != null) setActiveNav(navAuction); navigateTo("/fxml/AuctionList.fxml"); }

    /** Xử lý điều hướng đến bid của tôi (mobile nav - đang ở màn hình này). */
    @FXML private void onNavMine()    { if (navMine    != null) setActiveNav(navMine); }

    /** Xử lý điều hướng đến hồ sơ (mobile nav). */
    @FXML private void onNavProfile() { if (navProfile != null) setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }

    /**
     * Điều hướng đến màn hình khác theo đường dẫn FXML.
     * Ưu tiên sử dụng shell nếu có; ngược lại tạo Scene mới với kích thước mobile.
     *
     * @param path đường dẫn tài nguyên FXML
     */
    private void navigateTo(String path) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null) dc.setCurrentUser(currentUser);
            if (shell != null) {
                if (ctrl instanceof ShellAware sa) sa.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
                return;
            }
            Stage stage = getStage();
            if (stage != null) stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /**
     * Lấy tham chiếu đến cửa sổ hiện tại thông qua bất kỳ node FXML nào có sẵn.
     *
     * @return đối tượng {@link Stage} hiện tại, hoặc {@code null} nếu không tìm thấy
     */
    private Stage getStage() {
        try {
            if (lblClock != null && lblClock.getScene() != null) return (Stage) lblClock.getScene().getWindow();
            if (tableRows != null && tableRows.getScene() != null) return (Stage) tableRows.getScene().getWindow();
        } catch (Exception ignored) {}
        return null;
    }

    /**
     * Hiển thị hộp thoại thông tin cho người dùng.
     *
     * @param msg nội dung thông báo cần hiển thị
     */
    private void showInfo(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
        a.setHeaderText(null); a.setTitle("BidVault"); a.showAndWait();
    }

    /**
     * Định dạng số tiền với ký hiệu "đ".
     *
     * @param p số tiền cần định dạng
     * @return chuỗi định dạng tiền tệ
     */
    private String formatPrice(long p) { return FMT.format(p) + "đ"; }

    /**
     * Định dạng số tiền dạng rút gọn (tỷ / triệu / đ).
     *
     * @param p số tiền cần định dạng
     * @return chuỗi định dạng rút gọn
     */
    private String formatShort(long p) {
        if (p >= 1_000_000_000L) return String.format("%.1f tỷ", p / 1_000_000_000.0);
        if (p >= 1_000_000L)     return String.format("%.1fM", p / 1_000_000.0);
        return FMT.format(p) + "đ";
    }

    /**
     * Trả về văn bản nhãn giá phù hợp với trạng thái bid.
     *
     * @param r bản ghi bid
     * @return văn bản nhãn giá
     */
    private String priceLblText(BidRecord r) {
        return switch (r.status) {
            case WON, DONE -> "Giá bán";
            case LOST -> "Giá bán cuối";
            default -> "Giá hiện tại";
        };
    }

    /**
     * Trả về văn bản hiển thị cho trạng thái bid.
     *
     * @param s trạng thái bid
     * @return chuỗi văn bản có emoji
     */
    private String statusText(BidStatus s) {
        return switch (s) {
            case LEADING -> "🥇 Dẫn đầu";
            case LOSING  -> "⚡ Bị vượt";
            case WON     -> "🏆 Đã thắng";
            case LOST    -> "✕ Thua";
            case PENDING -> "⏳ Chờ TT";
            case DONE    -> "✓ Hoàn tất";
            case OPEN    -> "Mở";
        };
    }

    /**
     * Trả về tên CSS class cho pill badge trạng thái bid.
     *
     * @param s trạng thái bid
     * @return tên CSS class
     */
    private String statusPillStyle(BidStatus s) {
        return switch (s) {
            case LEADING -> "sp-lead";
            case LOSING  -> "sp-lose";
            case WON     -> "sp-pending";
            case LOST    -> "sp-lose";
            case PENDING -> "sp-pending";
            case DONE    -> "sp-done";
            case OPEN    -> "sp-open";
        };
    }
}
