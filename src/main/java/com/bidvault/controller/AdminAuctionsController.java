package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
import com.bidvault.controller.BiddingRoomController;
import com.bidvault.DATA.AuctionRepository;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.DATA.UserRepository;
import com.bidvault.ITEM_HIERACHY.ItemCategory;
import javafx.concurrent.Task;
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
    private String   searchKeyword = "";

    private final AuctionRepository auctionRepo = new AuctionRepository();
    private final ItemRepository    itemRepo    = new ItemRepository();
    private final UserRepository    userRepo    = new UserRepository();

    /* ══ AuctionRecord ══════════════════════════ */
    public enum UIAuctionStatus { RUNNING, OPEN, FINISHED, CANCELED }

    public static class AuctionRecord {
        public String id, name, sellerName, category;
        public String currentPrice, startPrice, timerLabel, startDate;
        public String winner, winnerBid, paymentStatus;
        public long   priceValue;
        public double timerRatio;
        public int    bidCount, viewers, watchers, reportCount;
        public UIAuctionStatus status;

        public AuctionRecord(String id, String name, String sellerName, String category,
                             String currentPrice, long priceValue, String startPrice,
                             String timerLabel, double timerRatio,
                             int bidCount, int viewers, int watchers, int reportCount,
                             UIAuctionStatus status, String startDate,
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
    private List<AuctionRecord> allAuctions = new ArrayList<>();

    /* ══ DashboardController ════════════════════ */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadData();
    }

    /* ══ initialize() ═══════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        startClock();
    }

    @FXML
    private void onReload() {
        loadData();
    }


    /* ══ Load data từ DB ════════════════════════ */
    private void loadData() {
        Task<List<AuctionRecord>> task = new Task<>() {
            @Override
            protected List<AuctionRecord> call() {
                List<AuctionRecord> result = new ArrayList<>();

                List<com.bidvault.AUCTION_CORE.Auction> auctions = auctionRepo.findAll();

                for (com.bidvault.AUCTION_CORE.Auction a : auctions) {
                    com.bidvault.ITEM_HIERACHY.Item item = itemRepo.findById(a.getItemId());
                    if (item == null) continue;

                    String cat = "elec";
                    if (item.getCategory() == ItemCategory.ART)     cat = "art";
                    else if (item.getCategory() == ItemCategory.VEHICLE) cat = "veh";

                    // Timer
                    String timerLabel = "";
                    double timerRatio = 0;
                    if (a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.RUNNING && a.getEndTime() != null) {
                        java.time.Duration rem = java.time.Duration.between(
                                java.time.LocalDateTime.now(), a.getEndTime());
                        if (!rem.isNegative()) {
                            long h = rem.toHours(), m = rem.toMinutesPart();
                            timerLabel = h > 0 ? h + "g " + m + "p" : m + "p";
                            timerRatio = Math.max(0, Math.min(1,
                                    1.0 - rem.toSeconds() / (24.0 * 3600)));
                        } else { timerLabel = "Kết thúc"; timerRatio = 1.0; }
                    }

                    // Map domain AuctionStatus -> UIAuctionStatus
                    UIAuctionStatus uiStatus = switch (a.getStatus()) {
                        case RUNNING  -> UIAuctionStatus.RUNNING;
                        case OPEN     -> UIAuctionStatus.OPEN;
                        case FINISHED, PAID -> UIAuctionStatus.FINISHED;
                        case CANCELED -> UIAuctionStatus.CANCELED;
                    };

                    // Giá format
                    java.text.DecimalFormat fmt = new java.text.DecimalFormat("#,###");
                    String currentPriceFmt = fmt.format((long) a.getCurrentPrice()) + "đ";
                    String startPriceFmt  = fmt.format((long) item.getStartPrice()) + "đ";

                    // Winner
                    String winner = null, winnerBid = null, payStatus = null;
                    if (uiStatus == UIAuctionStatus.FINISHED
                            && a.getCurrentWinnerId() != null) {
                        com.bidvault.USER_HIERACHY.User w =
                                userRepo.findById(a.getCurrentWinnerId());
                        winner    = w != null ? w.getUsername() : a.getCurrentWinnerId();
                        winnerBid = currentPriceFmt;
                        payStatus = "Chờ xác nhận";
                    }

                    // Seller name
                    com.bidvault.USER_HIERACHY.User seller = userRepo.findById(item.getSellerId());
                    String sellerName = seller != null ? seller.getUsername() : item.getSellerId();

                    // Số bid
                    int bidCount = a.getBidHistory().size();

                    result.add(new AuctionRecord(
                            a.getId(), item.getName(), sellerName, cat,
                            currentPriceFmt, (long) a.getCurrentPrice(), startPriceFmt,
                            timerLabel, timerRatio,
                            bidCount, 0, 0, 0,
                            uiStatus,
                            a.getEndTime() != null ? a.getEndTime().toString() : "—",
                            winner, winnerBid, payStatus
                    ));
                }
                return result;
            }
        };

        task.setOnSucceeded(e -> {
            allAuctions = task.getValue();
            refreshStats();
            renderList();
        });
        task.setOnFailed(e ->
            System.err.println("[AdminAuctions] loadData error: "
                    + task.getException().getMessage()));

        new Thread(task, "admin-load").start();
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
        long live     = allAuctions.stream().filter(a -> a.status == UIAuctionStatus.RUNNING).count();
        long today    = allAuctions.stream().filter(a -> a.status == UIAuctionStatus.FINISHED).count();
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
                case "RUNNING"  -> a.status == UIAuctionStatus.RUNNING;
                case "OPEN"     -> a.status == UIAuctionStatus.OPEN;
                case "FINISHED" -> a.status == UIAuctionStatus.FINISHED;
                case "FLAGGED"  -> a.isFlagged();
                case "CANCELED" -> a.status == UIAuctionStatus.CANCELED;
                default         -> true;
            })
            .filter(a -> searchKeyword.isBlank()
                    || a.name.toLowerCase().contains(searchKeyword)
                    || a.sellerName.toLowerCase().contains(searchKeyword)
                    || a.id.toLowerCase().contains(searchKeyword))
            .sorted(switch (activeSort) {
                case "END"     -> Comparator.comparingDouble((AuctionRecord x) -> -x.timerRatio);
                case "PRICE"   -> Comparator.comparingLong((AuctionRecord x)  -> -x.priceValue);
                case "BID"     -> Comparator.comparingInt((AuctionRecord x)   -> -x.bidCount);
                case "FLAGGED" -> Comparator.comparingInt((AuctionRecord x)   -> -x.reportCount);
                default        -> Comparator.comparingInt(x -> allAuctions.indexOf(x));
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
        String keyTxt = a.status == UIAuctionStatus.OPEN ? "Bắt đầu sau" : "Kết thúc sau";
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

        if (a.status == UIAuctionStatus.FINISHED && a.winner != null) {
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

        if (a.status == UIAuctionStatus.RUNNING) {
            addRow(section, "Người dẫn đầu", "bidder_hn (" + a.currentPrice + ")", "detail-val-ok", false);
            if (a.isFlagged())
                addRow(section, "Lý do báo cáo", "Sản phẩm không đúng mô tả", "detail-val-warn", false);
            addRow(section, "Báo cáo", a.reportCount > 0 ? a.reportCount + " báo cáo" : "Không có",
                   a.reportCount > 0 ? "detail-val-warn" : "detail-val-ok", true);
        } else if (a.status == UIAuctionStatus.FINISHED) {
            addRow(section, "Người thắng",    a.winner,           "detail-val-ok",   false);
            addRow(section, "Giá bán cuối",   a.winnerBid,        "detail-val-ok",   false);
            addRow(section, "Thanh toán",     a.paymentStatus,    "detail-val-amb",  true);
        } else if (a.status == UIAuctionStatus.OPEN) {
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
        btnView.setOnAction(e -> {
            e.consume();
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/BiddingRoom.fxml"));
                Parent root = loader.load();
                BiddingRoomController ctrl = loader.getController();
                ctrl.setCurrentUser(currentUser);

                BiddingRoomController.RoomData data = new BiddingRoomController.RoomData();
                data.auctionId    = a.id;
                data.itemName     = a.name;
                data.currentPrice = a.priceValue;
                data.startPrice   = a.priceValue;
                data.minIncrement = 100_000L;
                data.bidCount     = a.bidCount;
                data.viewers      = a.viewers;
                data.myUsername   = currentUser != null ? currentUser.getUsername() : "admin";
                data.secondsRemaining = 0;
                data.state = a.status == UIAuctionStatus.RUNNING
                        ? BiddingRoomController.RoomState.LIVE
                        : BiddingRoomController.RoomState.OPEN;
                ctrl.setRoom(data);

                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, 390, 844));
            } catch (Exception ex) { ex.printStackTrace(); }
        });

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
                Button btnDel = actBtn("Xóa vĩnh viễn", "ab-delete");
                HBox.setHgrow(btnDel, Priority.ALWAYS);
                btnDel.setOnAction(e -> { e.consume(); showModal(
                    "Xóa vĩnh viễn?",
                    "Phiên #" + a.id + " và " + a.bidCount + " bids sẽ bị xóa hoàn toàn.",
                    "danger", "Xóa vĩnh viễn",
                    () -> doDelete(a)); });
                row.getChildren().addAll(btnView, btnExtend, btnStop, btnDel);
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
                // CANCELED hoặc trạng thái khác — vẫn cho phép xóa vĩnh viễn
                Button btnDel = actBtn("Xóa vĩnh viễn", "ab-delete");
                HBox.setHgrow(btnView, Priority.ALWAYS);
                HBox.setHgrow(btnDel,  Priority.ALWAYS);
                btnDel.setOnAction(e -> { e.consume(); showModal(
                    "Xóa vĩnh viễn?",
                    "Phiên #" + a.id + " và toàn bộ bids sẽ bị xóa hoàn toàn.",
                    "danger", "Xóa vĩnh viễn",
                    () -> doDelete(a)); });
                row.getChildren().addAll(btnView, btnDel);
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
        // Gia hạn thêm 10 phút trong DB
        Task<Void> t = new Task<>() {
            @Override protected Void call() {
                com.bidvault.AUCTION_CORE.Auction auction = auctionRepo.findById(a.id);
                if (auction != null) {
                    auction.setStartTime(auction.getEndTime()); // trick: giữ endTime hiện tại
                    // Extend thêm 10 phút
                    try {
                        java.lang.reflect.Field f = auction.getClass().getDeclaredField("endTime");
                        f.setAccessible(true);
                        java.time.LocalDateTime newEnd = ((java.time.LocalDateTime)f.get(auction))
                                .plusMinutes(10);
                        f.set(auction, newEnd);
                    } catch (Exception ignored) {}
                    auctionRepo.update(auction);
                }
                return null;
            }
        };
        t.setOnSucceeded(e -> loadData());
        new Thread(t).start();
    }

    private void doStop(AuctionRecord a) {
        Task<Void> t = new Task<>() {
            @Override protected Void call() {
                com.bidvault.AUCTION_CORE.Auction auction = auctionRepo.findById(a.id);
                if (auction != null) { auction.cancel(); auctionRepo.update(auction); }
                return null;
            }
        };
        t.setOnSucceeded(e -> loadData());
        new Thread(t).start();
    }

    private void doCancel(AuctionRecord a) {
        Task<Void> t = new Task<>() {
            @Override protected Void call() {
                com.bidvault.AUCTION_CORE.Auction auction = auctionRepo.findById(a.id);
                if (auction != null) { auction.cancel(); auctionRepo.update(auction); }
                return null;
            }
        };
        t.setOnSucceeded(e -> loadData());
        new Thread(t).start();
    }

    private void doDelete(AuctionRecord a) {
        Task<Void> t = new Task<>() {
            @Override protected Void call() {
                auctionRepo.delete(a.id);
                return null;
            }
        };
        t.setOnSucceeded(e -> loadData());
        t.setOnFailed(e -> System.err.println("[Admin] doDelete error: "
                + t.getException().getMessage()));
        new Thread(t).start();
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
    @FXML private void onSearch() {
        javafx.scene.control.TextInputDialog dialog =
                new javafx.scene.control.TextInputDialog(searchKeyword);
        dialog.setTitle("Tìm kiếm");
        dialog.setHeaderText(null);
        dialog.setContentText("Tìm ID, tên sản phẩm, người bán:");
        dialog.showAndWait().ifPresent(kw -> {
            searchKeyword = kw.trim().toLowerCase();
            renderList();
        });
    }
    @FXML private void onToggleSort() {
        // Sort chips hiển thị ngay dưới search bar — bấm trực tiếp vào chip để sort
        showInfo("Dùng các nút sắp xếp phía trên danh sách:\n• Mới nhất  • Sắp hết  • Giá cao  • Nhiều bid");
    }

    /* ══ Navigation ══════════════════════════════ */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navDash, navUsers, navAuctions, navReports}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavProfile()  { setActiveNav(navDash);     navigateTo("/fxml/UserManagement.fxml"); }
    @FXML private void onNavDash()     { setActiveNav(navDash);     navigateTo("/fxml/UserManagement.fxml"); }
    @FXML private void onNavUsers()    { setActiveNav(navUsers);    navigateTo("/fxml/UserManagement.fxml"); }
    @FXML private void onNavAuctions() { setActiveNav(navAuctions); }
    @FXML private void onNavReports()  { setActiveNav(navReports);  navigateTo("/fxml/Profile.fxml"); }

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
    private String statusText(UIAuctionStatus s) {
        return switch (s) { case RUNNING -> "● Live"; case OPEN -> "Sắp mở"; case FINISHED -> "Đã bán"; case CANCELED -> "Đã hủy"; };
    }
    private String statusStyle(UIAuctionStatus s) {
        return switch (s) { case RUNNING -> "sp-run"; case OPEN -> "sp-open"; case FINISHED -> "sp-fin"; case CANCELED -> "sp-can"; };
    }
    private String priceLblText(AuctionRecord a) {
        return switch (a.status) { case RUNNING -> "Hiện tại"; case OPEN -> "Khởi điểm"; case FINISHED -> "Giá bán"; case CANCELED -> "Giá cuối"; };
    }
    private String bidInfoText(AuctionRecord a) {
        if (a.status == UIAuctionStatus.OPEN) return "Bắt đầu: " + a.startDate;
        if (a.bidCount > 0) return a.bidCount + " lượt bid";
        if (a.status == UIAuctionStatus.FINISHED) return "Kết thúc · " + a.bidCount + " bid";
        return "Chưa có bid";
    }

    private void showInfo(String msg) {
        javafx.scene.control.Alert a = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.INFORMATION, msg,
                javafx.scene.control.ButtonType.OK);
        a.setHeaderText(null); a.setTitle("BidVault"); a.showAndWait();
    }


    /** Dashboard: tóm tắt thống kê hệ thống */
    private void showDashboard() {
        com.bidvault.DATA.AuctionRepository aRepo = new com.bidvault.DATA.AuctionRepository();
        com.bidvault.DATA.UserRepository    uRepo = new com.bidvault.DATA.UserRepository();
        com.bidvault.DATA.ItemRepository    iRepo = new com.bidvault.DATA.ItemRepository();

        javafx.concurrent.Task<String> task = new javafx.concurrent.Task<>() {
            @Override protected String call() {
                long totalUsers    = uRepo.findAll().size();
                long totalAuctions = aRepo.findAll().size();
                long liveAuctions  = aRepo.findActive().size();
                long totalItems    = iRepo.findAll().size();

                long totalBids = aRepo.findAll().stream()
                        .mapToLong(a -> a.getBidHistory().size()).sum();

                double totalRevenue = aRepo.findAll().stream()
                        .filter(a -> a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.FINISHED
                                  || a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.PAID)
                        .mapToDouble(com.bidvault.AUCTION_CORE.Auction::getCurrentPrice).sum();

                java.text.DecimalFormat fmt = new java.text.DecimalFormat("#,###");
                StringBuilder sb = new StringBuilder();
                sb.append("=== TONG QUAN HE THONG ===").append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("Nguoi dung:      ").append(totalUsers).append(System.lineSeparator());
                sb.append("San pham:        ").append(totalItems).append(System.lineSeparator());
                sb.append("Phien dau gia:   ").append(totalAuctions).append(System.lineSeparator());
                sb.append("  - Dang live:   ").append(liveAuctions).append(System.lineSeparator());
                sb.append("Tong luot bid:   ").append(totalBids).append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("Doanh thu DG:    ").append(fmt.format((long)totalRevenue)).append("d");
                return sb.toString();
            }
        };

        task.setOnSucceeded(e -> {
            javafx.scene.control.Dialog<Void> dlg = new javafx.scene.control.Dialog<>();
            dlg.setTitle("Dashboard");
            dlg.setHeaderText("Thong ke tong hop");
            dlg.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
            javafx.scene.control.TextArea ta = new javafx.scene.control.TextArea(task.getValue());
            ta.setEditable(false);
            ta.setWrapText(false);
            ta.setStyle("-fx-font-family: monospace; -fx-font-size: 13px;");
            ta.setPrefRowCount(14);
            ta.setPrefColumnCount(32);
            dlg.getDialogPane().setContent(ta);
            dlg.showAndWait();
        });

        new Thread(task, "dashboard-stats").start();
    }

    /** Báo cáo: thống kê chi tiết */
    private void showReports() {
        com.bidvault.DATA.AuctionRepository aRepo = new com.bidvault.DATA.AuctionRepository();
        com.bidvault.DATA.UserRepository    uRepo = new com.bidvault.DATA.UserRepository();

        javafx.concurrent.Task<String> task = new javafx.concurrent.Task<>() {
            @Override protected String call() {
                var auctions = aRepo.findAll();
                var users    = uRepo.findAll();

                long running  = auctions.stream().filter(a -> a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.RUNNING).count();
                long finished = auctions.stream().filter(a -> a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.FINISHED
                                                           || a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.PAID).count();
                long canceled = auctions.stream().filter(a -> a.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.CANCELED).count();
                long banned   = users.stream().filter(com.bidvault.USER_HIERACHY.User::isBanned).count();
                long bidders  = users.stream().filter(u -> u.getRole() == com.bidvault.USER_HIERACHY.UserRole.BIDDER).count();
                long sellers  = users.stream().filter(u -> u.getRole() == com.bidvault.USER_HIERACHY.UserRole.SELLER).count();

                double totalBid = auctions.stream().mapToDouble(com.bidvault.AUCTION_CORE.Auction::getCurrentPrice).sum();
                java.text.DecimalFormat fmt = new java.text.DecimalFormat("#,###");

                StringBuilder sb = new StringBuilder();
                sb.append("=== BAO CAO HE THONG ===").append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("PHIEN DAU GIA:").append(System.lineSeparator());
                sb.append("  Dang live:   ").append(running).append(System.lineSeparator());
                sb.append("  Ket thuc:    ").append(finished).append(System.lineSeparator());
                sb.append("  Da huy:      ").append(canceled).append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("NGUOI DUNG:").append(System.lineSeparator());
                sb.append("  Bidder:      ").append(bidders).append(System.lineSeparator());
                sb.append("  Seller:      ").append(sellers).append(System.lineSeparator());
                sb.append("  Bi khoa:     ").append(banned).append(System.lineSeparator());
                sb.append(System.lineSeparator());
                sb.append("GIAO DICH:").append(System.lineSeparator());
                sb.append("  Tong gia tri:").append(fmt.format((long)totalBid)).append("d");
                return sb.toString();
            }
        };

        task.setOnSucceeded(e -> {
            javafx.scene.control.Dialog<Void> dlg = new javafx.scene.control.Dialog<>();
            dlg.setTitle("Bao cao");
            dlg.setHeaderText("Thong ke chi tiet");
            dlg.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
            javafx.scene.control.TextArea ta = new javafx.scene.control.TextArea(task.getValue());
            ta.setEditable(false);
            ta.setWrapText(false);
            ta.setStyle("-fx-font-family: monospace; -fx-font-size: 13px;");
            ta.setPrefRowCount(14);
            ta.setPrefColumnCount(32);
            dlg.getDialogPane().setContent(ta);
            dlg.showAndWait();
        });

        new Thread(task, "reports-stats").start();
    }

    public void onClose() { if (clockTimer != null) clockTimer.cancel(); }
}
