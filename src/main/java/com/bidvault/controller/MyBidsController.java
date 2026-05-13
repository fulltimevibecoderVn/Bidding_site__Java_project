package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
import com.bidvault.service.AuctionService;
import com.bidvault.model.Auction;
import com.bidvault.DATA.AuctionRepository;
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
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.text.NumberFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Controller — Lịch sử đấu giá của Bidder (MyBids).
 *
 * Tính năng:
 *  - Summary cards: Tổng bid / Đã thắng / Đang live / Bị vượt / Tổng chi
 *  - Filter theo trạng thái: ALL | LIVE | WON | LOST | PENDING
 *  - Nhóm theo tháng với month header
 *  - Mỗi card: thumb icon + badge + tên + giá + status pill + timer bar (nếu live)
 *  - Bottom row: bid của tôi + nút hành động nhanh (Vào phòng / Đặt lại / Thanh toán...)
 */
public class MyBidsController implements DashboardController {

    /* ══ Model nội bộ ════════════════════════════ */
    public enum BidStatus { LEADING, LOSING, WON, LOST, PENDING, DONE, OPEN }

    public static class BidRecord {
        public String    id, itemName, category, sellerName;
        public String    thumbIcon, monthLabel, dateLabel;
        public long      currentPrice, myBid;
        public BidStatus status;
        public double    timerRatio;      // 0.0–1.0 (cao = sắp hết giờ)
        public String    timerLabel;      // "0g 18p"
        public boolean   isLive;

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

    /* ══ FXML ════════════════════════════════════ */
    @FXML private Label  lblClock;

    // Summary cards
    @FXML private Label lblTotalBids, lblWonCount, lblLiveCount, lblLostCount, lblTotalSpent;

    // Filter
    @FXML private Button tabAll, tabLive, tabWon, tabLost, tabPending;

    // List
    @FXML private VBox bidContainer, emptyState;

    // Nav
    @FXML private VBox navHome, navAuction, navMine, navProfile;

    /* ══ State ════════════════════════════════════ */
    private User   currentUser;
    private String activeFilter = "ALL";

    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    private final AuctionService    auctionService = AuctionService.getInstance();
    private final AuctionRepository auctionRepo    = new AuctionRepository();

    private List<BidRecord> allBids = new ArrayList<>();

    /* ══ DashboardController ════════════════════ */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadData(); // Load data ngay sau khi biết user là ai
    }

    /* ══ initialize() ════════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        // Data load sau khi setCurrentUser() — xem setCurrentUser()
    }

    @FXML
    private void onReload() {
        loadData();
    }


    private void loadData() {
        if (currentUser == null) return;

        Task<List<BidRecord>> task = new Task<>() {
            @Override
            protected List<BidRecord> call() {
                List<BidRecord> result = new ArrayList<>();

                // Lấy tất cả bids của user từ DB
                List<com.bidvault.DATA.AuctionRepository.BidRecord> raw =
                        auctionRepo.findBidsByUser(currentUser.getId());

                for (com.bidvault.DATA.AuctionRepository.BidRecord r : raw) {
                    // Xác định BidStatus từ trạng thái phiên + vị trí của user
                    BidStatus status = mapStatus(r);

                    // Timer — chỉ tính khi phiên đang RUNNING
                    double timerRatio = 0;
                    String timerLabel = "";
                    if ("RUNNING".equals(r.status)) {
                        // Lấy endTime từ auction
                        com.bidvault.AUCTION_CORE.Auction auction =
                                auctionRepo.findById(r.auctionId);
                        if (auction != null && auction.getEndTime() != null) {
                            java.time.Duration rem = java.time.Duration.between(
                                    java.time.LocalDateTime.now(), auction.getEndTime());
                            if (!rem.isNegative()) {
                                long h = rem.toHours();
                                long m = rem.toMinutesPart();
                                timerLabel = h > 0 ? h + "g " + m + "p" : m + "p";
                                timerRatio = Math.max(0, Math.min(1,
                                        1.0 - rem.toSeconds() / (24.0 * 3600)));
                            } else {
                                timerLabel = "Kết thúc";
                                timerRatio = 1.0;
                            }
                        }
                    }

                    // Month label từ timestamp
                    String monthLabel = parseMonthLabel(r.timestamp);
                    String dateLabel  = parseDateLabel(r.timestamp);

                    // Icon theo category
                    String icon = categoryIcon(r.category);

                    result.add(new BidRecord(
                            r.auctionId,
                            r.itemName,
                            r.category,
                            "—",          // sellerName — TODO: join users
                            icon,
                            monthLabel,
                            dateLabel,
                            (long) r.currentPrice,
                            (long) r.myBid,
                            status,
                            timerRatio,
                            timerLabel
                    ));
                }
                return result;
            }
        };

        task.setOnSucceeded(e -> {
            allBids = task.getValue();
            refreshSummary();
            renderList();
        });

        task.setOnFailed(e -> {
            System.err.println("[MyBids] loadData error: "
                    + task.getException().getMessage());
            renderList();
        });

        new Thread(task, "mybids-load").start();
    }

    /** Map trạng thái DB → BidStatus cho UI */
    private BidStatus mapStatus(com.bidvault.DATA.AuctionRepository.BidRecord r) {
        return switch (r.status) {
            case "RUNNING" -> r.isLeading() ? BidStatus.LEADING : BidStatus.LOSING;
            case "FINISHED", "PAID" -> r.isLeading() ? BidStatus.WON : BidStatus.LOST;
            case "CANCELED" -> BidStatus.LOST;
            default -> BidStatus.OPEN;
        };
    }

    private String parseMonthLabel(String timestamp) {
        if (timestamp == null) return "—";
        try {
            // Format DB: "2024-12-15 10:30:00"
            String[] parts = timestamp.split("-");
            int month = Integer.parseInt(parts[1]);
            int year  = Integer.parseInt(parts[0]);
            String[] months = {"", "THÁNG 1", "THÁNG 2", "THÁNG 3", "THÁNG 4",
                "THÁNG 5", "THÁNG 6", "THÁNG 7", "THÁNG 8",
                "THÁNG 9", "THÁNG 10", "THÁNG 11", "THÁNG 12"};
            return months[month] + " · " + year;
        } catch (Exception e) { return "—"; }
    }

    private String parseDateLabel(String timestamp) {
        if (timestamp == null) return "—";
        try {
            String[] parts = timestamp.split(" ")[0].split("-");
            return parts[2] + "/" + parts[1];
        } catch (Exception e) { return "—"; }
    }

    private String categoryIcon(String cat) {
        if (cat == null) return "📦";
        return switch (cat.toUpperCase()) {
            case "ELECTRONICS" -> "📱";
            case "ART"         -> "🖼";
            case "VEHICLE"     -> "🚗";
            default            -> "📦";
        };
    }

    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /* ══ Summary cards ════════════════════════════ */
    private void refreshSummary() {
        long total   = allBids.size();
        long won     = allBids.stream().filter(b -> b.status == BidStatus.WON || b.status == BidStatus.DONE).count();
        long live    = allBids.stream().filter(b -> b.isLive).count();
        long losing  = allBids.stream().filter(b -> b.status == BidStatus.LOSING).count();
        long spent   = allBids.stream()
            .filter(b -> b.status == BidStatus.WON || b.status == BidStatus.DONE)
            .mapToLong(b -> b.myBid).sum();

        lblTotalBids.setText(String.valueOf(total));
        lblWonCount.setText(String.valueOf(won));
        lblLiveCount.setText(String.valueOf(live));
        lblLostCount.setText(String.valueOf(losing));
        lblTotalSpent.setText(formatShort(spent));
    }

    /* ══ Filter ══════════════════════════════════ */
    @FXML
    private void onFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{tabAll, tabLive, tabWon, tabLost, tabPending}) {
            b.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabLive)    activeFilter = "LIVE";
        else if (clicked == tabWon)     activeFilter = "WON";
        else if (clicked == tabLost)    activeFilter = "LOST";
        else if (clicked == tabPending) activeFilter = "PENDING";
        else                            activeFilter = "ALL";

        renderList();
    }

    /* ══ Render list ══════════════════════════════ */
    private void renderList() {
        List<BidRecord> filtered = allBids.stream()
            .filter(b -> switch (activeFilter) {
                case "LIVE"    -> b.isLive;
                case "WON"     -> b.status == BidStatus.WON || b.status == BidStatus.DONE;
                case "LOST"    -> b.status == BidStatus.LOST;
                case "PENDING" -> b.status == BidStatus.WON; // Đã thắng nhưng chưa thanh toán
                default        -> true;
            })
            .collect(Collectors.toList());

        bidContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        emptyState.setVisible(empty); emptyState.setManaged(empty);
        if (empty) return;

        // Group by month
        Map<String, List<BidRecord>> grouped = new LinkedHashMap<>();
        for (BidRecord b : filtered) {
            grouped.computeIfAbsent(b.monthLabel, k -> new ArrayList<>()).add(b);
        }

        for (Map.Entry<String, List<BidRecord>> entry : grouped.entrySet()) {
            // Month header
            Label monthHdr = new Label(entry.getKey());
            monthHdr.getStyleClass().add("month-header");
            bidContainer.getChildren().add(monthHdr);

            // Cards
            for (BidRecord rec : entry.getValue()) {
                VBox card = buildCard(rec);
                VBox.setMargin(card, new javafx.geometry.Insets(0, 0, 7, 0));
                bidContainer.getChildren().add(card);
            }
        }
    }

    /* ══ Build one bid card ══════════════════════ */
    private VBox buildCard(BidRecord rec) {
        VBox card = new VBox(0);
        card.getStyleClass().add("bid-card");
        if (rec.status == BidStatus.WON || rec.status == BidStatus.DONE)
            card.getStyleClass().add("bid-card-won");
        else if (rec.status == BidStatus.LOSING)
            card.getStyleClass().add("bid-card-losing");

        card.setOnMouseClicked(e -> onCardClick(rec));

        /* ── Top row ── */
        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.TOP_LEFT);

        // Thumbnail + badge
        StackPane thumb = buildThumb(rec);

        // Info
        VBox info = new VBox(3);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMinWidth(0);

        Label name = new Label(rec.itemName);
        name.getStyleClass().add("item-name"); name.setMaxWidth(Double.MAX_VALUE);

        Label cat = new Label(rec.category + " · " + rec.sellerName);
        cat.getStyleClass().add("item-cat");

        HBox priceRow = new HBox(4); priceRow.setAlignment(Pos.BASELINE_LEFT);
        Label pLbl = new Label(priceLblText(rec)); pLbl.getStyleClass().add("price-lbl");
        Label pVal = new Label(formatPrice(rec.currentPrice));
        pVal.getStyleClass().add(priceValStyle(rec));
        priceRow.getChildren().addAll(pLbl, pVal);

        info.getChildren().addAll(name, cat, priceRow);

        // Right: status pill + date
        VBox right = new VBox(4); right.setAlignment(Pos.TOP_RIGHT);
        Label pill = new Label(statusText(rec.status));
        pill.getStyleClass().addAll("status-pill", statusPillStyle(rec.status));
        Label date = new Label(rec.dateLabel); date.getStyleClass().add("item-date");
        right.getChildren().addAll(pill, date);

        topRow.getChildren().addAll(thumb, info, right);
        card.getChildren().add(topRow);

        /* ── Timer bar (live only) ── */
        if (rec.isLive && !rec.timerLabel.isBlank()) {
            VBox timerBox = buildTimerBar(rec);
            card.getChildren().add(timerBox);
        }

        /* ── Bottom row ── */
        HBox bottomRow = buildBottomRow(rec);
        card.getChildren().add(bottomRow);

        return card;
    }

    /* ── Thumbnail + badge ──────────────────────── */
    private StackPane buildThumb(BidRecord rec) {
        StackPane thumb = new StackPane();
        thumb.getStyleClass().add("thumb-box");

        Label icon = new Label(rec.thumbIcon);
        icon.getStyleClass().add("thumb-icon");
        thumb.getChildren().add(icon);
        thumb.setAlignment(Pos.CENTER);

        // Badge bottom-right
        Label badge = new Label(badgeText(rec.status));
        badge.getStyleClass().addAll("thumb-badge", badgeStyle(rec.status));
        StackPane.setAlignment(badge, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(badge, new javafx.geometry.Insets(0, -4, -4, 0));
        thumb.getChildren().add(badge);

        return thumb;
    }

    /* ── Timer bar ──────────────────────────────── */
    private VBox buildTimerBar(BidRecord rec) {
        VBox box = new VBox(3); box.getStyleClass().add("timer-mini");

        HBox top = new HBox();
        top.setAlignment(Pos.CENTER_LEFT);
        Label key = new Label("Kết thúc sau"); key.getStyleClass().add("timer-key");
        Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
        Label val = new Label(rec.timerLabel); val.getStyleClass().add("timer-val");
        top.getChildren().addAll(key, sp, val);

        HBox track = new HBox();
        track.getStyleClass().add("timer-track");
        HBox.setHgrow(track, Priority.ALWAYS);

        HBox fill = new HBox();
        String fillStyle = rec.timerRatio > 0.7 ? "tf-red"
                         : rec.timerRatio > 0.4 ? "tf-amber" : "tf-green";
        fill.getStyleClass().add(fillStyle);
        fill.setMinWidth(0);
        fill.setPrefWidth(340 * rec.timerRatio);
        track.getChildren().add(fill);

        box.getChildren().addAll(top, track);
        return box;
    }

    /* ── Bottom row ─────────────────────────────── */
    private HBox buildBottomRow(BidRecord rec) {
        HBox row = new HBox(6);
        row.getStyleClass().add("bottom-row");
        row.setAlignment(Pos.CENTER_LEFT);

        // Left info
        Label brLbl = new Label("Bid của tôi:"); brLbl.getStyleClass().add("br-label");
        Label brVal = new Label(formatShort(rec.myBid));
        brVal.getStyleClass().add(brValueStyle(rec.status));

        Region spacer = new Region(); HBox.setHgrow(spacer, Priority.ALWAYS);

        // Quick action button
        Hyperlink action = new Hyperlink(actionText(rec.status));
        action.getStyleClass().add("action-link");
        action.setOnAction(e -> onActionClick(rec));

        row.getChildren().addAll(brLbl, brVal, spacer, action);

        // For won/done: show result text instead
        if (rec.status == BidStatus.WON || rec.status == BidStatus.DONE) {
            row.getChildren().clear();
            Label resLbl = new Label("Trạng thái:"); resLbl.getStyleClass().add("br-label");
            Label resVal = new Label(rec.status == BidStatus.WON ? "Chờ thanh toán" : "Đã nhận hàng");
            resVal.getStyleClass().add(rec.status == BidStatus.WON ? "br-val-pend" : "br-val-won");
            Region sp2 = new Region(); HBox.setHgrow(sp2, Priority.ALWAYS);
            Hyperlink act2 = new Hyperlink(actionText(rec.status));
            act2.getStyleClass().add("action-link");
            act2.setOnAction(e -> onActionClick(rec));
            row.getChildren().addAll(resLbl, resVal, sp2, act2);
        }

        return row;
    }

    /* ══ Card & action click ══════════════════════ */
    private void onCardClick(BidRecord rec) {
        if (rec.isLive) openBiddingRoom(rec);
        else            navigateTo("/fxml/ItemDetail.fxml");
    }

    private void openBiddingRoom(BidRecord rec) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/BiddingRoom.fxml"));
            Parent root = loader.load();
            BiddingRoomController ctrl = loader.getController();
            ctrl.setCurrentUser(currentUser);

            BiddingRoomController.RoomData data = new BiddingRoomController.RoomData();
            data.auctionId    = rec.id;
            data.itemName     = rec.itemName;
            data.currentPrice = rec.currentPrice;
            data.startPrice   = rec.currentPrice;
            data.minIncrement = 100_000L;
            data.bidCount     = 0;
            data.viewers      = 1;
            data.myUsername   = currentUser != null ? currentUser.getUsername() : "guest";

            com.bidvault.AUCTION_CORE.Auction auction = auctionRepo.findById(rec.id);
            if (auction != null && auction.getEndTime() != null) {
                java.time.Duration rem = java.time.Duration.between(
                        java.time.LocalDateTime.now(), auction.getEndTime());
                data.secondsRemaining = Math.max(0, rem.toSeconds());
            } else {
                data.secondsRemaining = 86400L;
            }
            data.state = BiddingRoomController.RoomState.LIVE;
            // Load bid history thật từ DB
            java.util.List<AuctionRepository.BidHistoryEntry> bids =
                    auctionRepo.findBidsByAuction(data.auctionId);
            String myUser2 = currentUser != null ? currentUser.getUsername() : "";
            java.text.DecimalFormat fmt2 = new java.text.DecimalFormat("#,###");
            for (AuctionRepository.BidHistoryEntry b : bids) {
                boolean isMine2 = b.username.equals(myUser2);
                data.bidHistory.add(new BiddingRoomController.BidEntry(
                        b.username, b.initials(),
                        isMine2 ? "#3B6D1118" : "#0C447C22",
                        isMine2 ? "#97C459"   : "#85B7EB",
                        (long) b.amount, b.formatTime(), isMine2
                ));
            }
            ctrl.setRoom(data);

            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    private void onActionClick(BidRecord rec) {
        switch (rec.status) {
            case LEADING  -> openBiddingRoom(rec);
            case LOSING   -> openBiddingRoom(rec);
            case WON      -> showInfo("Tính năng thanh toán — sắp ra mắt");
            case DONE     -> showInfo("Tính năng đánh giá — sắp ra mắt");
            case LOST     -> navigateTo("/fxml/ItemDetail.fxml");
            default       -> navigateTo("/fxml/ItemDetail.fxml");
        }
    }

    /* ══ Action handlers ══════════════════════════ */
    @FXML private void onToggleSort() { /* TODO: sort sheet */ }
    @FXML private void onExplore()    { navigateTo("/fxml/AuctionList.fxml"); }

    /* ══ Navigation ══════════════════════════════ */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavHome()    { setActiveNav(navHome);    navigateTo("/fxml/Dashboard.fxml"); }
    @FXML private void onNavAuction() { setActiveNav(navAuction); navigateTo("/fxml/AuctionList.fxml"); }
    @FXML private void onNavMine()    { setActiveNav(navMine); }
    @FXML private void onNavProfile() { setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }


    /** Hien thong tin ca nhan nguoi dung dang dang nhap */
    private void showProfilePopup() {
        if (currentUser == null) return;

        javafx.scene.control.Dialog<Void> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Ho so ca nhan");
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);

        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(16);
        grid.setVgap(10);
        grid.setPadding(new javafx.geometry.Insets(20));

        int row = 0;
        addProfileRow(grid, row++, "Ho ten",   currentUser.getFullName() != null ? currentUser.getFullName() : "—");
        addProfileRow(grid, row++, "Username", "@" + currentUser.getUsername());
        addProfileRow(grid, row++, "Email",    currentUser.getEmail()    != null ? currentUser.getEmail()    : "—");
        addProfileRow(grid, row,   "Vai tro",  currentUser.getRole().name());

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(320);
        dialog.showAndWait();
    }

    private void addProfileRow(javafx.scene.layout.GridPane grid, int row, String key, String value) {
        javafx.scene.control.Label k = new javafx.scene.control.Label(key + ":");
        k.setStyle("-fx-font-weight: bold; -fx-text-fill: #888;");
        javafx.scene.control.Label v = new javafx.scene.control.Label(value);
        grid.add(k, 0, row);
        grid.add(v, 1, row);
    }

    private void navigateTo(String path) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null)
                dc.setCurrentUser(currentUser);
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /* ══ Helpers ══════════════════════════════════ */
    private void showInfo(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
        a.setHeaderText(null); a.setTitle("BidVault"); a.showAndWait();
    }

    private String formatPrice(long p) { return FMT.format(p) + "đ"; }
    private String formatShort(long p) {
        if (p >= 1_000_000_000L) return String.format("%.1f tỷ", p / 1_000_000_000.0);
        if (p >= 1_000_000L)     return String.format("%.1fM",   p / 1_000_000.0);
        return FMT.format(p) + "đ";
    }

    private String priceLblText(BidRecord r) {
        return switch (r.status) {
            case WON, DONE -> "Giá bán";
            case LOST      -> "Giá bán cuối";
            default        -> "Giá hiện tại";
        };
    }

    private String priceValStyle(BidRecord r) {
        return switch (r.status) {
            case WON, DONE -> "price-won";
            case LOST      -> "price-lost";
            default        -> "price-val";
        };
    }

    private String statusText(BidStatus s) {
        return switch (s) {
            case LEADING -> "● Dẫn đầu";
            case LOSING  -> "▼ Bị vượt";
            case WON     -> "✓ Đã thắng";
            case LOST    -> "✕ Thua";
            case PENDING -> "⏳ Chờ TT";
            case DONE    -> "✓ Hoàn tất";
            case OPEN    -> "Mở";
        };
    }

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

    private String badgeText(BidStatus s) {
        return switch (s) {
            case LEADING -> "★";
            case LOSING  -> "!";
            case WON, DONE -> "✓";
            case LOST    -> "✕";
            default      -> "○";
        };
    }

    private String badgeStyle(BidStatus s) {
        return switch (s) {
            case LEADING -> "badge-lead";
            case LOSING  -> "badge-lose";
            case WON, DONE -> "badge-won";
            case LOST    -> "badge-lose";
            default      -> "badge-open";
        };
    }

    private String brValueStyle(BidStatus s) {
        return switch (s) {
            case LEADING  -> "br-val-won";
            case LOSING   -> "br-val-lose";
            case LOST     -> "br-val-lose";
            default       -> "br-value";
        };
    }

    private String actionText(BidStatus s) {
        return switch (s) {
            case LEADING -> "Vào phòng →";
            case LOSING  -> "Đặt lại →";
            case WON     -> "Thanh toán →";
            case LOST    -> "Xem lại →";
            case DONE    -> "Đánh giá →";
            default      -> "Xem chi tiết →";
        };
    }
}
