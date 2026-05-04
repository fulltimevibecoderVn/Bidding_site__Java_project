package com.bidvault.controller;

import com.bidvault.model.User;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Controller — Admin quản lý tất cả phiên đấu giá.
 *
 * Tính năng:
 *  - Stats 2×2: Live / Hôm nay / Tổng tháng / Cần xem xét
 *  - Filter: ALL | RUNNING | OPEN | FINISHED | FLAGGED | CANCELED
 *  - Sort: Mới nhất | Sắp hết | Giá cao | Nhiều bid | Bị báo cáo
 *  - Card mở rộng → chi tiết + hành động theo trạng thái
 *  - Confirm modal (bottom sheet) trước khi Dừng / Hủy / Xóa
 *  - Đồng hồ realtime
 */
public class AdminAuctionsController implements DashboardController {

    /* ══ FXML ══════════════════════════════════ */
    @FXML private Label  lblClock;
    @FXML private Label  lblLive, lblLiveSub, lblToday, lblRevenue;
    @FXML private Label  lblTotal, lblFlagged, lblFlaggedSub;

    @FXML private Button tabAll, tabLive, tabOpen, tabFinished, tabFlagged, tabCanceled;
    @FXML private Button sortNew, sortEnd, sortPrice, sortBid, sortFlagged;

    @FXML private VBox   cardContainer, emptyState;
    @FXML private VBox   navDash, navUsers, navAuctions, navReports;

    @FXML private StackPane modalOverlay;
    @FXML private Label     lblModalTitle, lblModalSub;
    @FXML private Button    btnModalConfirm;

    /* ══ State ══════════════════════════════════ */
    private User     currentUser;
    private String   activeFilter = "ALL";
    private String   activeSort   = "NEW";
    private Runnable pendingAction;
    private Timer    clockTimer;

    /* ══ AuctionRecord ══════════════════════════ */
    public enum AuctionStatus { RUNNING, OPEN, FINISHED, CANCELED }

    public static class AuctionRecord {
        public String id, name, sellerName, category;
        public String currentPrice, startPrice, timerLabel, startDate;
        public String winner, winnerBid, paymentStatus;
        public long   priceValue;
        public double timerRatio;
        public int    bidCount, viewers, watchers, reportCount;
        public AuctionStatus status;

        public AuctionRecord(String id, String name, String sellerName, String category,
                             String currentPrice, long priceValue, String startPrice,
                             String timerLabel, double timerRatio,
                             int bidCount, int viewers, int watchers, int reportCount,
                             AuctionStatus status, String startDate,
                             String winner, String winnerBid, String paymentStatus) {
            this.id = id; this.name = name; this.sellerName = sellerName;
            this.category = category; this.currentPrice = currentPrice;
            this.priceValue = priceValue; this.startPrice = startPrice;
            this.timerLabel = timerLabel; this.timerRatio = timerRatio;
            this.bidCount = bidCount; this.viewers = viewers;
            this.watchers = watchers; this.reportCount = reportCount;
            this.status = status; this.startDate = startDate;
            this.winner = winner; this.winnerBid = winnerBid;
            this.paymentStatus = paymentStatus;
        }

        public boolean isFlagged() { return reportCount > 0; }
    }

    /* ══ Stub data ══════════════════════════════ */
    private final List<AuctionRecord> allAuctions = new ArrayList<>(List.of(
        new AuctionRecord("AUC-001", "MacBook Pro M3 14\" 512GB",
            "tech_store_vn", "elec",
            "32.500.000đ", 32_500_000, "25.000.000đ",
            "0g 18p", 0.82, 47, 12, 8, 2,
            AuctionStatus.RUNNING, "14/12 08:00",
            null, null, null),

        new AuctionRecord("AUC-002", "Tranh Bình Minh #7 — Nguyễn Trung",
            "gallery_hcm", "art",
            "8.200.000đ", 8_200_000, "5.000.000đ",
            "1g 02p", 0.62, 23, 7, 5, 0,
            AuctionStatus.RUNNING, "14/12 07:00",
            null, null, null),

        new AuctionRecord("AUC-003", "Honda Civic RS 2022 Full Option",
            "automart_hn", "veh",
            "450.000.000đ", 450_000_000, "450.000.000đ",
            "4g 22p", 0.35, 0, 0, 14, 0,
            AuctionStatus.OPEN, "15/12 14:00",
            null, null, null),

        new AuctionRecord("AUC-004", "Sony Alpha A7 IV Body",
            "camera_pro", "elec",
            "22.100.000đ", 22_100_000, "18.000.000đ",
            "", 0.0, 31, 0, 0, 0,
            AuctionStatus.FINISHED, "12/12 10:00",
            "buyer_sg", "22.100.000đ", "Chờ xác nhận"),

        new AuctionRecord("AUC-005", "Đồng hồ Seiko Presage SSA405J1",
            "luxury_hn", "elec",
            "9.800.000đ", 9_800_000, "8.000.000đ",
            "3g 15p", 0.45, 14, 4, 6, 1,
            AuctionStatus.RUNNING, "14/12 06:00",
            null, null, null),

        new AuctionRecord("AUC-006", "Bình gốm Chu Đậu thế kỷ XV",
            "antique_vn", "art",
            "45.000.000đ", 45_000_000, "30.000.000đ",
            "", 0.0, 62, 0, 0, 0,
            AuctionStatus.CANCELED, "10/12 09:00",
            null, null, null)
    ));

    /* ══ DashboardController ════════════════════ */
    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    /* ══ initialize() ═══════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        startClock();
        refreshStats();
        renderList();
    }

    /* ── Clock ──────────────────────────────── */
    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }
    private void startClock() {
        clockTimer = new Timer(true);
        clockTimer.scheduleAtFixedRate(new TimerTask() {
            @Override public void run() { Platform.runLater(() -> updateClock()); }
        }, 60_000, 60_000);
    }

    /* ── Stats ──────────────────────────────── */
    private void refreshStats() {
        long live     = allAuctions.stream().filter(a -> a.status == AuctionStatus.RUNNING).count();
        long today    = allAuctions.stream().filter(a -> a.status == AuctionStatus.FINISHED).count();
        long total    = allAuctions.size();
        long flagged  = allAuctions.stream().filter(AuctionRecord::isFlagged).count();

        lblLive.setText(String.valueOf(live));
        lblLiveSub.setText("▲ +" + (live / 2) + " giờ qua");
        lblToday.setText(String.valueOf(today));
        lblRevenue.setText(today > 0 ? "340M doanh thu" : "");
        lblTotal.setText(String.valueOf(total));
        lblFlagged.setText(String.valueOf(flagged));
    }

    /* ══ Filter ══════════════════════════════════ */
    @FXML
    private void onFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{tabAll, tabLive, tabOpen, tabFinished, tabFlagged, tabCanceled}) {
            b.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabLive)     activeFilter = "RUNNING";
        else if (clicked == tabOpen)     activeFilter = "OPEN";
        else if (clicked == tabFinished) activeFilter = "FINISHED";
        else if (clicked == tabFlagged)  activeFilter = "FLAGGED";
        else if (clicked == tabCanceled) activeFilter = "CANCELED";
        else                             activeFilter = "ALL";

        renderList();
    }

    /* ══ Sort ════════════════════════════════════ */
    @FXML
    private void onSort(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{sortNew, sortEnd, sortPrice, sortBid, sortFlagged}) {
            b.getStyleClass().remove("sort-on");
        }
        clicked.getStyleClass().add("sort-on");

        if      (clicked == sortEnd)     activeSort = "END";
        else if (clicked == sortPrice)   activeSort = "PRICE";
        else if (clicked == sortBid)     activeSort = "BID";
        else if (clicked == sortFlagged) activeSort = "FLAGGED";
        else                             activeSort = "NEW";

        renderList();
    }

    /* ══ Render list ════════════════════════════ */
    private void renderList() {
        List<AuctionRecord> filtered = allAuctions.stream()
            .filter(a -> switch (activeFilter) {
                case "RUNNING"  -> a.status == AuctionStatus.RUNNING;
                case "OPEN"     -> a.status == AuctionStatus.OPEN;
                case "FINISHED" -> a.status == AuctionStatus.FINISHED;
                case "FLAGGED"  -> a.isFlagged();
                case "CANCELED" -> a.status == AuctionStatus.CANCELED;
                default         -> true;
            })
            .sorted(switch (activeSort) {
                case "END"     -> Comparator.comparingDouble((AuctionRecord x) -> -x.timerRatio);
                case "PRICE"   -> Comparator.comparingLong((AuctionRecord x)  -> -x.priceValue);
                case "BID"     -> Comparator.comparingInt((AuctionRecord x)   -> -x.bidCount);
                case "FLAGGED" -> Comparator.comparingInt((AuctionRecord x)   -> -x.reportCount);
                default        -> Comparator.comparingInt(x -> Integer.parseInt(x.id.replace("AUC-", "")));
            })
            .collect(Collectors.toList());

        cardContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);

        for (AuctionRecord a : filtered) {
            cardContainer.getChildren().add(buildCard(a));
        }
    }

    /* ══ Build card ══════════════════════════════ */
    private VBox buildCard(AuctionRecord auction) {
        VBox card = new VBox(0);
        card.getStyleClass().add("auction-card");
        if (auction.isFlagged()) card.getStyleClass().add("auction-card-flagged");

        /* ── Top row ── */
        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.TOP_LEFT);

        // Thumbnail
        StackPane thumb = new StackPane();
        thumb.getStyleClass().add("thumb-box");
        Label catBadge = new Label(catLabel(auction.category));
        catBadge.getStyleClass().addAll("cat-badge", catStyle(auction.category));
        thumb.setAlignment(Pos.BOTTOM_LEFT);
        thumb.getChildren().add(catBadge);

        // Info
        VBox info = new VBox(3);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMinWidth(0);

        Label name = new Label(auction.name);
        name.getStyleClass().add("item-name");
        name.setMaxWidth(Double.MAX_VALUE);

        Label seller = new Label("Người bán: " + auction.sellerName + " · #" + auction.id);
        seller.getStyleClass().add("item-seller");

        HBox priceRow = new HBox(4);
        priceRow.setAlignment(Pos.BASELINE_LEFT);
        Label pLbl = new Label(priceLblText(auction));
        pLbl.getStyleClass().add("price-lbl");
        Label pVal = new Label(auction.currentPrice);
        pVal.getStyleClass().add("price-val");
        priceRow.getChildren().addAll(pLbl, pVal);

        Label bidInfo = new Label(bidInfoText(auction));
        bidInfo.getStyleClass().add("bid-info");

        info.getChildren().addAll(name, seller, priceRow, bidInfo);

        // Right
        VBox right = new VBox(5);
        right.setAlignment(Pos.TOP_RIGHT);
        Label statusPill = new Label(statusText(auction.status));
        statusPill.getStyleClass().addAll("status-pill", statusStyle(auction.status));
        Label chevron = new Label("▾");
        chevron.getStyleClass().add("chevron");
        right.getChildren().addAll(statusPill, chevron);

        topRow.getChildren().addAll(thumb, info, right);
        card.getChildren().add(topRow);

        /* ── Timer bar ── */
        if (!auction.timerLabel.isBlank()) {
            card.getChildren().add(buildTimerBar(auction));
        }

        /* ── Meta row ── */
        card.getChildren().add(buildMetaRow(auction));

        /* ── Expand section ── */
        VBox expSection = buildDetailSection(auction, card);
        expSection.setVisible(false);
        expSection.setManaged(false);
        card.getChildren().add(expSection);

        // Toggle
        card.setOnMouseClicked(e -> {
            boolean showing = expSection.isVisible();
            expSection.setVisible(!showing);
            expSection.setManaged(!showing);
            chevron.setText(showing ? "▾" : "▴");
        });

        return card;
    }

    /* ── Timer bar ─────────────────────────── */
    private VBox buildTimerBar(AuctionRecord a) {
        VBox section = new VBox(3);
        section.getStyleClass().add("timer-section");

        HBox top = new HBox();
        top.setAlignment(Pos.CENTER_LEFT);
        String keyTxt = a.status == AuctionStatus.OPEN ? "Bắt đầu sau" : "Kết thúc sau";
        Label key = new Label(keyTxt); key.getStyleClass().add("timer-key");
        Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
        Label val = new Label(a.timerLabel); val.getStyleClass().add("timer-val");
        top.getChildren().addAll(key, sp, val);

        HBox track = new HBox();
        track.getStyleClass().add("timer-track");
        HBox.setHgrow(track, Priority.ALWAYS);

        HBox fill = new HBox();
        String fillStyle = a.timerRatio > 0.7 ? "tf-red"
                         : a.timerRatio > 0.4 ? "tf-amber" : "tf-green";
        fill.getStyleClass().add(fillStyle);
        fill.setMinWidth(0);
        fill.setPrefWidth(340 * a.timerRatio);
        track.getChildren().add(fill);

        section.getChildren().addAll(top, track);
        return section;
    }

    /* ── Meta row ──────────────────────────── */
    private HBox buildMetaRow(AuctionRecord a) {
        HBox row = new HBox(8);
        row.getStyleClass().add("meta-row");
        row.setAlignment(Pos.CENTER_LEFT);

        if (a.status == AuctionStatus.FINISHED && a.winner != null) {
            Label w = new Label("✓ Người thắng: " + a.winner);
            w.getStyleClass().add("meta-val-ok");
            Label p = new Label("• " + (a.paymentStatus != null ? a.paymentStatus : ""));
            p.getStyleClass().add("meta-val-amb");
            row.getChildren().addAll(w, p);
        } else {
            if (a.viewers > 0) {
                Label v = new Label("👁 " + a.viewers + " xem");
                v.getStyleClass().add("meta-val"); row.getChildren().add(v);
            }
            if (a.bidCount > 0) {
                Label b = new Label("⟳ " + a.bidCount + " bid");
                b.getStyleClass().add("meta-val"); row.getChildren().add(b);
            }
            if (a.watchers > 0) {
                Label w = new Label("★ " + a.watchers);
                w.getStyleClass().add("meta-val"); row.getChildren().add(w);
            }
            if (a.isFlagged()) {
                Label f = new Label("⚑ " + a.reportCount + " báo cáo");
                f.getStyleClass().add("flag-badge"); row.getChildren().add(f);
            }
        }
        return row;
    }

    /* ── Detail section ─────────────────────── */
    private VBox buildDetailSection(AuctionRecord a, VBox card) {
        VBox section = new VBox(0);
        section.getStyleClass().add("detail-section");

        addRow(section, "Auction ID",      "#" + a.id,          "detail-val",      false);
        addRow(section, "Người bán",       a.sellerName,         "detail-val",      false);
        addRow(section, "Giá khởi điểm",  a.startPrice,         "detail-val",      false);
        addRow(section, "Bắt đầu",        a.startDate,           "detail-val",      false);

        if (a.status == AuctionStatus.RUNNING) {
            addRow(section, "Người dẫn đầu", "bidder_hn (" + a.currentPrice + ")", "detail-val-ok", false);
            if (a.isFlagged())
                addRow(section, "Lý do báo cáo", "Sản phẩm không đúng mô tả", "detail-val-warn", false);
            addRow(section, "Báo cáo", a.reportCount > 0 ? a.reportCount + " báo cáo" : "Không có",
                   a.reportCount > 0 ? "detail-val-warn" : "detail-val-ok", true);
        } else if (a.status == AuctionStatus.FINISHED) {
            addRow(section, "Người thắng",    a.winner,           "detail-val-ok",   false);
            addRow(section, "Giá bán cuối",   a.winnerBid,        "detail-val-ok",   false);
            addRow(section, "Thanh toán",     a.paymentStatus,    "detail-val-amb",  true);
        } else if (a.status == AuctionStatus.OPEN) {
            addRow(section, "Thời lượng", "24 giờ",              "detail-val",      false);
            addRow(section, "Kết thúc dự kiến", "Tính từ start", "detail-val",      true);
        } else {
            addRow(section, "Trạng thái", "Đã hủy",              "detail-val-warn", true);
        }

        section.getChildren().add(buildActionRow(a, card));
        return section;
    }

    private void addRow(VBox parent, String key, String value, String valStyle, boolean isLast) {
        HBox row = new HBox();
        row.getStyleClass().add(isLast ? "detail-row-last" : "detail-row");
        row.setAlignment(Pos.CENTER_LEFT);
        Label k = new Label(key);   k.getStyleClass().add("detail-key");
        Region sp = new Region();   HBox.setHgrow(sp, Priority.ALWAYS);
        Label v = new Label(value != null ? value : "—"); v.getStyleClass().add(valStyle);
        row.getChildren().addAll(k, sp, v);
        parent.getChildren().add(row);
    }

    /* ── Action row ─────────────────────────── */
    private HBox buildActionRow(AuctionRecord a, VBox card) {
        HBox row = new HBox(6);
        row.getStyleClass().add("action-row");

        Button btnView = actBtn("Xem chi tiết", "ab-view");
        btnView.setOnAction(e -> { e.consume(); /* TODO: navigate to auction detail */ });

        switch (a.status) {
            case RUNNING -> {
                Button btnExtend = actBtn("Gia hạn",  "ab-extend");
                Button btnStop   = actBtn("Dừng phiên", "ab-stop");
                HBox.setHgrow(btnView,   Priority.ALWAYS);
                HBox.setHgrow(btnExtend, Priority.ALWAYS);
                HBox.setHgrow(btnStop,   Priority.ALWAYS);
                btnExtend.setOnAction(e -> { e.consume(); showModal(
                    "Gia hạn phiên?",
                    "Phiên #" + a.id + " sẽ được kéo dài thêm 10 phút.",
                    "warn", "Gia hạn",
                    () -> doExtend(a)); });
                btnStop.setOnAction(e -> { e.consume(); showModal(
                    "Dừng phiên đấu giá?",
                    "Phiên #" + a.id + " đang có " + a.bidCount + " bid. Tất cả sẽ bị hủy.",
                    "danger", "Dừng phiên",
                    () -> doStop(a)); });
                row.getChildren().addAll(btnView, btnExtend, btnStop);
            }
            case OPEN -> {
                Button btnEdit   = actBtn("Chỉnh sửa", "ab-edit");
                Button btnCancel = actBtn("Hủy phiên",  "ab-stop");
                HBox.setHgrow(btnView,   Priority.ALWAYS);
                HBox.setHgrow(btnEdit,   Priority.ALWAYS);
                HBox.setHgrow(btnCancel, Priority.ALWAYS);
                btnEdit.setOnAction(e -> { e.consume(); /* TODO: open edit form */ });
                btnCancel.setOnAction(e -> { e.consume(); showModal(
                    "Hủy phiên đấu giá?",
                    "Phiên #" + a.id + " sẽ bị hủy trước khi bắt đầu.",
                    "danger", "Hủy phiên",
                    () -> doCancel(a)); });
                row.getChildren().addAll(btnView, btnEdit, btnCancel);
            }
            case FINISHED -> {
                Button btnDelete = actBtn("Xóa", "ab-delete");
                HBox.setHgrow(btnView,   Priority.ALWAYS);
                HBox.setHgrow(btnDelete, Priority.ALWAYS);
                btnDelete.setOnAction(e -> { e.consume(); showModal(
                    "Xóa phiên đấu giá?",
                    "Dữ liệu phiên #" + a.id + " sẽ bị xóa vĩnh viễn. Không thể hoàn tác.",
                    "danger", "Xóa vĩnh viễn",
                    () -> doDelete(a)); });
                row.getChildren().addAll(btnView, btnDelete);
            }
            default -> {
                HBox.setHgrow(btnView, Priority.ALWAYS);
                row.getChildren().add(btnView);
            }
        }
        return row;
    }

    private Button actBtn(String text, String style) {
        Button b = new Button(text);
        b.getStyleClass().addAll("act-btn", style);
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    /* ══ Business actions ════════════════════════ */
    private void doExtend(AuctionRecord a) {
        a.timerLabel = "+" + a.timerLabel;
        renderList();
    }

    private void doStop(AuctionRecord a) {
        a.status = AuctionStatus.CANCELED;
        a.timerLabel = "";
        refreshStats(); renderList();
    }

    private void doCancel(AuctionRecord a) {
        a.status = AuctionStatus.CANCELED;
        a.timerLabel = "";
        refreshStats(); renderList();
    }

    private void doDelete(AuctionRecord a) {
        allAuctions.remove(a);
        refreshStats(); renderList();
    }

    /* ══ Modal ═══════════════════════════════════ */
    private void showModal(String title, String sub, String type, String btnText, Runnable onConfirm) {
        lblModalTitle.setText(title);
        lblModalSub.setText(sub);
        pendingAction = onConfirm;

        btnModalConfirm.getStyleClass()
            .removeAll("modal-confirm-danger", "modal-confirm-warn");
        btnModalConfirm.getStyleClass().add(
            "danger".equals(type) ? "modal-confirm-danger" : "modal-confirm-warn");
        btnModalConfirm.setText(btnText);

        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
    }

    @FXML private void onModalConfirm() {
        hideModal();
        if (pendingAction != null) { pendingAction.run(); pendingAction = null; }
    }
    @FXML private void onModalCancel() { hideModal(); }
    @FXML private void onOverlayClick(MouseEvent e) {
        if (e.getTarget() == modalOverlay) hideModal();
    }
    private void hideModal() {
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
    }

    /* ══ Top bar handlers ════════════════════════ */
    @FXML private void onSearch()     { /* TODO: search overlay */ }
    @FXML private void onToggleSort() { /* TODO: sort sheet     */ }

    /* ══ Navigation ══════════════════════════════ */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navDash, navUsers, navAuctions, navReports}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavDash()     { setActiveNav(navDash);     navigateTo("/fxml/AdminDashboard.fxml"); }
    @FXML private void onNavUsers()    { setActiveNav(navUsers);    navigateTo("/fxml/UserManagement.fxml"); }
    @FXML private void onNavAuctions() { setActiveNav(navAuctions); }
    @FXML private void onNavReports()  { setActiveNav(navReports);  navigateTo("/fxml/AdminReports.fxml"); }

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

    /* ══ Label helpers ════════════════════════════ */
    private String catLabel(String cat) {
        return switch (cat) { case "elec" -> "Điện tử"; case "art" -> "Nghệ thuật"; case "veh" -> "Xe"; default -> cat; };
    }
    private String catStyle(String cat) {
        return switch (cat) { case "elec" -> "cat-elec"; case "art" -> "cat-art"; case "veh" -> "cat-veh"; default -> "cat-elec"; };
    }
    private String statusText(AuctionStatus s) {
        return switch (s) { case RUNNING -> "● Live"; case OPEN -> "Sắp mở"; case FINISHED -> "Đã bán"; case CANCELED -> "Đã hủy"; };
    }
    private String statusStyle(AuctionStatus s) {
        return switch (s) { case RUNNING -> "sp-run"; case OPEN -> "sp-open"; case FINISHED -> "sp-fin"; case CANCELED -> "sp-can"; };
    }
    private String priceLblText(AuctionRecord a) {
        return switch (a.status) { case RUNNING -> "Hiện tại"; case OPEN -> "Khởi điểm"; case FINISHED -> "Giá bán"; case CANCELED -> "Giá cuối"; };
    }
    private String bidInfoText(AuctionRecord a) {
        if (a.status == AuctionStatus.OPEN) return "Bắt đầu: " + a.startDate;
        if (a.bidCount > 0) return a.bidCount + " lượt bid";
        if (a.status == AuctionStatus.FINISHED) return "Kết thúc · " + a.bidCount + " bid";
        return "Chưa có bid";
    }

    public void onClose() { if (clockTimer != null) clockTimer.cancel(); }
}
