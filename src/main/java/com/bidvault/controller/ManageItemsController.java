package com.bidvault.controller;

import com.bidvault.repository.AuctionRepository;
import com.bidvault.repository.ItemRepository;
import com.bidvault.domain.item.Electronics;
import com.bidvault.util.UI;
import com.bidvault.domain.item.Item;
import com.bidvault.domain.item.ItemCategory;
import com.bidvault.domain.user.User;
import com.bidvault.domain.user.UserRole;
import com.bidvault.service.AuctionService;
import com.bidvault.dto.Auction;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.application.Platform;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.DatePicker;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

import java.text.DecimalFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;
import java.util.stream.Collectors;

public class ManageItemsController implements DashboardController, ShellAware {

    /* ── FXML — header ──────────────────────── */
    @FXML private Label  lblClock;
    @FXML private Label  lblTotal, lblLiveCount, lblSoldCount, lblCancelCount;
    @FXML private Label  lblRevenue, lblPending;

    /* ── FXML — filter ──────────────────────── */
    @FXML private Button tabAll, tabLive, tabOpen, tabFinished, tabDraft;

    /* ── FXML — list ────────────────────────── */
    @FXML private VBox cardContainer;
    @FXML private VBox emptyState;

    /* ── FXML — modal ───────────────────────── */
    @FXML private StackPane modalOverlay;
    @FXML private Label     lblModalTitle, lblModalSub;
    @FXML private Button    btnModalConfirm;

    /* ── FXML — nav ─────────────────────────── */
    @FXML private VBox navDash, navItems, navHistory, navProfile;

    /* ── FXML — new desktop ManageItems.fxml ── */
    @FXML private VBox   tableRows;
    @FXML private TextField txtSearch;
    @FXML private Button filterAll, filterRunning, filterOpen, filterFinished, filterCanceled;
    @FXML private TableView<SellerItem> itemTable;
    @FXML private TableColumn<SellerItem, String> colItemName, colSeller, colCategory, colStatus, colPrice, colBidCount, colTime;
    @FXML private TableColumn<SellerItem, SellerItem> colItemActions;
    @FXML private StackPane dialogOverlay;
    @FXML private Label  lblDialogTitle;
    @FXML private Button btnDialogSubmit;
    @FXML private TextField txtItemName, txtStartPrice, txtStartTime, txtEndTime;
    @FXML private DatePicker dpStartDate, dpEndDate;
    @FXML private ComboBox<String> cmbStartHour, cmbStartMinute, cmbEndHour, cmbEndMinute;
    @FXML private TextArea  txtDescription;
    @FXML private ComboBox<String> cmbCategory;
    @FXML private Label  lblItemError;

    /* ── State ──────────────────────────────── */
    private User   currentUser;
    private MainShellController shell;
    private String activeFilter = "ALL";
    private Runnable pendingAction;
    private Timer  clockTimer;

    private final AuctionService   auctionService = AuctionService.getInstance();
    private final ItemRepository   itemRepo       = new ItemRepository();
    private final AuctionRepository auctionRepo   = new AuctionRepository();

    private static final DecimalFormat FMT = new DecimalFormat("#,###");

    /* ── Inner DTO cho UI ───────────────────── */
    public enum ItemStatus { RUNNING, OPEN, FINISHED, CANCELED, DRAFT }

    public static class SellerItem {
        public String id, itemId, name, category, sellerName;
        public String priceLabel, baseLabel;
        public String timerLabel;
        public double timerRatio;
        public ItemStatus status;
        public int bidCount;
        public boolean hasWinner;
        public String winnerName;
        public double currentPriceRaw;

        // auctionId null = DRAFT (chưa có phiên)
        public String auctionId;
    }

    private List<SellerItem> allItems = new ArrayList<>();

    /* ══════════════════════════════════════════
       DashboardController
    ══════════════════════════════════════════ */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadData();
    }

    @Override
    public void setShell(MainShellController shell) {
        this.shell = shell;
    }

    /* ══════════════════════════════════════════
       initialize()
    ══════════════════════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        startClock();
        setupTable();
        setupDateTimeControls();
        loadData();
    }

    @FXML
    private void onReload() {
        loadData();
    }


    private void updateClock() {
        if (lblClock != null) lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }
    private void startClock() {
        clockTimer = new Timer(true);
        clockTimer.scheduleAtFixedRate(new TimerTask() {
            @Override public void run() { Platform.runLater(() -> updateClock()); }
        }, 60_000, 60_000);
    }

    /* ══════════════════════════════════════════
       Load data từ DB
    ══════════════════════════════════════════ */
    private void loadData() {
        if (currentUser == null) return;

        Task<List<SellerItem>> task = new Task<>() {
            @Override
            protected List<SellerItem> call() {
                List<SellerItem> result = new ArrayList<>();

                List<Item> items = currentUser.getRole() == UserRole.ADMIN
                        ? itemRepo.findAll()
                        : itemRepo.findBySeller(currentUser.getId());

                for (Item item : items) {
                    SellerItem si = new SellerItem();
                    si.itemId   = item.getId();
                    si.name     = item.getName();
                    si.category = categoryShort(item.getCategory());
                    User seller = new com.bidvault.repository.UserRepository().findById(item.getSellerId());
                    si.sellerName = seller != null
                            ? (seller.getFullName() != null && !seller.getFullName().isBlank() ? seller.getFullName() : seller.getUsername())
                            : item.getSellerId();

                    // Tìm auction tương ứng với item này
                    com.bidvault.domain.auction.Auction auction =
                            auctionRepo.findByItemId(item.getId());

                    if (auction == null) {
                        // Chưa có phiên = DRAFT
                        si.id          = item.getId().substring(0, 8);
                        si.auctionId   = null;
                        si.status      = ItemStatus.OPEN;
                        si.priceLabel  = FMT.format((long) item.getStartPrice()) + "đ";
                        si.baseLabel   = "Chưa có phiên";
                        si.timerLabel  = "";
                        si.timerRatio  = 0;
                        si.bidCount    = 0;
                        si.hasWinner   = false;
                    } else {
                        si.id          = auction.getId().substring(0, 8);
                        si.auctionId   = auction.getId();
                        si.currentPriceRaw = auction.getCurrentPrice();
                        si.bidCount    = auction.getBidHistory().size();
                        si.priceLabel  = FMT.format((long) auction.getCurrentPrice()) + "đ";
                        si.baseLabel   = "Khởi điểm: " + FMT.format((long) item.getStartPrice())
                                + "đ · " + si.bidCount + " bid";
                        si.hasWinner   = auction.getCurrentWinnerId() != null
                                && (auction.getStatus() == com.bidvault.domain.auction.AuctionStatus.FINISHED
                                || auction.getStatus() == com.bidvault.domain.auction.AuctionStatus.PAID);
                        si.winnerName  = auction.getCurrentWinnerId();

                        // Map AuctionStatus → ItemStatus
                        si.status = switch (auction.getStatus()) {
                            case RUNNING  -> ItemStatus.RUNNING;
                            case OPEN     -> ItemStatus.OPEN;
                            case FINISHED, PAID -> ItemStatus.FINISHED;
                            case CANCELED -> ItemStatus.CANCELED;
                        };

                        // Timer
                        if (auction.getEndTime() != null && si.status == ItemStatus.RUNNING) {
                            java.time.Duration rem = java.time.Duration.between(
                                    java.time.LocalDateTime.now(), auction.getEndTime());
                            if (!rem.isNegative()) {
                                long h = rem.toHours();
                                long m = rem.toMinutesPart();
                                si.timerLabel = h > 0 ? h + "g " + m + "p" : m + "p";
                                // ratio: % thời gian đã trôi qua so với 24h
                                double totalSec = 24.0 * 3600;
                                double remSec   = rem.toSeconds();
                                si.timerRatio = Math.max(0, Math.min(1, 1.0 - remSec / totalSec));
                            } else {
                                si.timerLabel = "Kết thúc";
                                si.timerRatio = 1.0;
                            }
                        } else {
                            si.timerLabel = "";
                            si.timerRatio = 0;
                        }
                    }

                    result.add(si);
                }
                return result;
            }
        };

        task.setOnSucceeded(e -> {
            allItems = task.getValue();
            refreshStats();
            renderList();
        });

        task.setOnFailed(e -> {
            System.err.println("[ManageItems] loadData error: "
                    + task.getException().getMessage());
            renderList();
        });

        new Thread(task, "manage-items-load").start();
    }

    private String categoryShort(ItemCategory cat) {
        if (cat == null) return "other";
        return switch (cat) {
            case ELECTRONICS -> "elec";
            case ART         -> "art";
            case VEHICLE     -> "veh";
            default          -> "other";
        };
    }

    /* ── Stats ──────────────────────────────── */
    private void refreshStats() {
        long total    = allItems.size();
        long live     = allItems.stream().filter(i -> i.status == ItemStatus.RUNNING).count();
        long sold     = allItems.stream().filter(i -> i.status == ItemStatus.FINISHED).count();
        long canceled = allItems.stream().filter(i -> i.status == ItemStatus.CANCELED).count();

        lblTotal.setText(String.valueOf(total));
        lblLiveCount.setText(String.valueOf(live));
        lblSoldCount.setText(String.valueOf(sold));
        lblCancelCount.setText(String.valueOf(canceled));

        long revenue = allItems.stream()
                .filter(i -> i.status == ItemStatus.RUNNING || i.status == ItemStatus.FINISHED)
                .mapToLong(i -> (long) i.currentPriceRaw)
                .sum();
        lblRevenue.setText("▲ " + formatShort(revenue));
        lblPending.setText(sold > 0 ? "Chờ thanh toán" : "");
    }

    /* ══════════════════════════════════════════
       Filter
    ══════════════════════════════════════════ */
    @FXML
    private void onFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button b : new Button[]{tabAll, tabLive, tabOpen, tabFinished, tabDraft}) {
            if (b != null) b.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabLive)     activeFilter = "RUNNING";
        else if (clicked == tabOpen)     activeFilter = "OPEN";
        else if (clicked == tabFinished) activeFilter = "FINISHED";
        else                             activeFilter = "ALL";

        renderList();
    }

    /* ══════════════════════════════════════════
       Render list
    ══════════════════════════════════════════ */
    private void renderList() {
        List<SellerItem> filtered = allItems.stream()
                .filter(i -> "ALL".equals(activeFilter) || i.status.name().equals(activeFilter))
                .collect(Collectors.toList());

        if (cardContainer != null) cardContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);

        if (itemTable != null) {
            itemTable.setItems(FXCollections.observableArrayList(filtered));
        } else if (cardContainer != null) {
            for (SellerItem item : filtered) {
                cardContainer.getChildren().add(buildCard(item));
            }
        }
    }

    private void setupTable() {
        if (itemTable == null) return;
        colItemName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name));
        colSeller.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().sellerName));
        colCategory.setCellValueFactory(c -> new SimpleStringProperty(catLabel(c.getValue().category)));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(statusText(c.getValue().status)));
        colPrice.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().priceLabel));
        colBidCount.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().bidCount)));
        colTime.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().timerLabel == null || c.getValue().timerLabel.isBlank() ? "-" : c.getValue().timerLabel));
        colItemActions.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colItemActions.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(SellerItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); return; }

                HBox actions = new HBox(4);
                actions.setAlignment(Pos.CENTER_LEFT);

                // ── Nút chỉnh sửa thông tin sản phẩm (RUNNING / OPEN / DRAFT) ──
                if (item.status == ItemStatus.RUNNING
                        || item.status == ItemStatus.OPEN
                        || item.status == ItemStatus.DRAFT) {
                    Button btnEdit = makeActionBtn("✏", "#e0f2fe", "#0369a1",
                            "Chỉnh sửa thông tin sản phẩm");
                    btnEdit.setOnAction(e -> doEditInfo(item));
                    actions.getChildren().add(btnEdit);
                }

                // ── Nút chỉnh sửa thời gian kết thúc (RUNNING / OPEN) ──
                if (item.status == ItemStatus.RUNNING || item.status == ItemStatus.OPEN) {
                    Button btnTime = makeActionBtn("🕐", "#f0fdf4", "#166534",
                            "Chỉnh sửa thời gian kết thúc");
                    btnTime.setOnAction(e -> doEditEndTime(item));
                    actions.getChildren().add(btnTime);
                }

                // ── Nút theo trạng thái ──
                switch (item.status) {
                    case RUNNING -> {
                        String hint = item.bidCount > 0
                                ? "Người thắng: " + (item.winnerName != null ? item.winnerName : "—")
                                  + " · " + item.priceLabel
                                : "Chưa có lượt đặt giá nào.";

                        Button btnFinish = makeActionBtn("🏁", "#fef3c7", "#92400e",
                                "Kết thúc phiên ngay (người dẫn đầu thắng)");
                        btnFinish.setOnAction(e -> showModal(
                                "Kết thúc phiên đấu giá?",
                                "\"" + item.name + "\" sẽ kết thúc ngay.\n" + hint,
                                () -> doFinish(item)));

                        Button btnStop = makeActionBtn("⏹", "#fee2e2", "#b91c1c",
                                "Dừng và hủy phiên (không có người thắng)");
                        btnStop.setOnAction(e -> showModal(
                                "Dừng phiên đấu giá?",
                                "Phiên \"" + item.name + "\" sẽ bị hủy. Không có người thắng.",
                                () -> doStop(item)));

                        actions.getChildren().addAll(btnFinish, btnStop);
                    }
                    case OPEN -> {
                        Button btnCancel = makeActionBtn("⏹", "#fee2e2", "#b91c1c",
                                "Hủy phiên đấu giá");
                        btnCancel.setOnAction(e -> showModal(
                                "Hủy phiên đấu giá?",
                                "Phiên \"" + item.name + "\" sẽ bị hủy, sản phẩm về nháp.",
                                () -> doCancel(item)));
                        actions.getChildren().add(btnCancel);
                    }
                    case DRAFT -> {
                        Button btnLaunch = makeActionBtn("🚀", "#dcfce7", "#166534",
                                "Tạo phiên đấu giá");
                        btnLaunch.setOnAction(e -> showModal(
                                "Tạo phiên đấu giá?",
                                "Chọn thời gian bắt đầu và kết thúc cho \"" + item.name + "\".",
                                () -> doLaunch(item)));
                        actions.getChildren().add(btnLaunch);
                    }
                    default -> {}
                }

                // ── Nút xóa (luôn có mặt) ──
                Button btnDelete = makeActionBtn("🗑", "#fee2e2", "#b91c1c",
                        "Xóa sản phẩm và phiên đấu giá");
                btnDelete.setOnAction(e -> showModal(
                        "Xóa sản phẩm?",
                        "Xóa \"" + item.name + "\" và phiên đấu giá liên quan.",
                        () -> doDeleteWithAuction(item)));
                actions.getChildren().add(btnDelete);

                setGraphic(actions);
            }
        });
    }

    private void setupDateTimeControls() {
        if (dpStartDate != null) dpStartDate.setValue(LocalDate.now());
        if (dpEndDate != null) dpEndDate.setValue(LocalDate.now().plusDays(1));
        List<String> hours = new ArrayList<>();
        for (int i = 0; i < 24; i++) hours.add(String.format("%02d", i));
        List<String> minutes = new ArrayList<>();
        for (int i = 0; i < 60; i += 5) minutes.add(String.format("%02d", i));
        for (ComboBox<String> cb : new ComboBox[]{cmbStartHour, cmbEndHour}) {
            if (cb != null) { cb.setItems(FXCollections.observableArrayList(hours)); cb.setValue("08"); }
        }
        for (ComboBox<String> cb : new ComboBox[]{cmbStartMinute, cmbEndMinute}) {
            if (cb != null) { cb.setItems(FXCollections.observableArrayList(minutes)); cb.setValue("00"); }
        }
    }

    /* ══════════════════════════════════════════
       Build card
    ══════════════════════════════════════════ */
    private VBox buildCard(SellerItem item) {
        VBox card = new VBox(0);
        card.getStyleClass().add("item-card");

        // ── Top row: badge | info | status + chevron ─────────────
        HBox topRow = new HBox(9);
        topRow.setAlignment(Pos.CENTER_LEFT);
        topRow.setPadding(new Insets(10, 12, 10, 12));

        StackPane thumb = new StackPane();
        thumb.getStyleClass().add("thumb-box");
        Label catBadge = new Label(catLabel(item.category));
        catBadge.getStyleClass().addAll("cat-badge", catStyle(item.category));
        thumb.getChildren().add(catBadge);
        thumb.setAlignment(Pos.BOTTOM_LEFT);

        VBox info = new VBox(2);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMinWidth(0);

        Label name = new Label(item.name);
        name.getStyleClass().add("item-name");
        name.setMaxWidth(Double.MAX_VALUE);

        HBox priceRow = new HBox(4);
        priceRow.setAlignment(Pos.BASELINE_LEFT);
        Label pLbl = new Label(priceLblText(item));
        pLbl.getStyleClass().add("price-lbl");
        Label pVal = new Label(item.priceLabel);
        pVal.getStyleClass().add(item.status == ItemStatus.DRAFT ? "price-draft" : "price-val");
        priceRow.getChildren().addAll(pLbl, pVal);

        Label subLbl = new Label(item.baseLabel);
        subLbl.getStyleClass().add("item-sub");
        subLbl.setMaxWidth(Double.MAX_VALUE);

        info.getChildren().addAll(name, priceRow, subLbl);

        Label statusPill = new Label(statusText(item.status));
        statusPill.getStyleClass().addAll("status-pill", statusStyle(item.status));

        Label chevron = new Label("▾");
        chevron.getStyleClass().add("chevron");

        topRow.getChildren().addAll(thumb, info, statusPill);

        // ── Nút dừng phiên — chỉ hiện khi đang RUNNING ──────────
        if (item.status == ItemStatus.RUNNING) {
            Button btnFinish = new Button("🏁 Kết thúc");
            btnFinish.setStyle("-fx-background-color: #fef3c7; -fx-text-fill: #92400e; "
                    + "-fx-padding: 6 10; -fx-background-radius: 6; -fx-cursor: hand;");
            btnFinish.setOnAction(e -> {
                e.consume();
                String hint = item.bidCount > 0
                        ? "Người thắng: " + (item.winnerName != null ? item.winnerName : "—") + " · " + item.priceLabel
                        : "Chưa có lượt đặt giá.";
                showModal("Kết thúc phiên đấu giá?",
                        "\"" + item.name + "\" sẽ kết thúc ngay.\n" + hint,
                        () -> doFinish(item));
            });

            Button btnStop = new Button("⏹ Dừng");
            btnStop.setStyle("-fx-background-color: #fee2e2; -fx-text-fill: #b91c1c; "
                    + "-fx-padding: 6 10; -fx-background-radius: 6; -fx-cursor: hand;");
            btnStop.setOnAction(e -> {
                e.consume();
                showModal("Dừng phiên đấu giá?",
                        "Phiên \"" + item.name + "\" sẽ bị hủy. Không có người thắng.",
                        () -> doStop(item));
            });

            topRow.getChildren().addAll(btnFinish, btnStop);
        }

        topRow.getChildren().add(chevron);
        card.getChildren().add(topRow);

        // ── Timer bar ─────────────────────────────────────────────
        if (item.timerLabel != null && !item.timerLabel.isBlank()) {
            card.getChildren().add(buildTimerBar(item));
        }

        // ── Meta row (bid count / winner) ─────────────────────────
        if (item.status == ItemStatus.RUNNING || item.status == ItemStatus.FINISHED) {
            card.getChildren().add(buildMetaRow(item));
        }

        // ── Panel mở rộng: edit + xóa (bấm card để mở) ───────────
        VBox expSection = buildActionPanel(item);
        expSection.setVisible(false);
        expSection.setManaged(false);
        card.getChildren().add(expSection);

        card.setOnMouseClicked(e -> {
            boolean showing = expSection.isVisible();
            expSection.setVisible(!showing);
            expSection.setManaged(!showing);
            chevron.setText(showing ? "▾" : "▴");
        });

        return card;
    }

    private VBox buildTimerBar(SellerItem item) {
        VBox section = new VBox(3);
        section.getStyleClass().add("timer-section");
        HBox top = new HBox();
        top.setAlignment(Pos.CENTER_LEFT);
        Label key = new Label(item.status == ItemStatus.OPEN ? "Bắt đầu sau" : "Kết thúc sau");
        key.getStyleClass().add("timer-key");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label val = new Label(item.timerLabel);
        val.getStyleClass().add("timer-val");
        top.getChildren().addAll(key, sp, val);
        HBox track = new HBox();
        track.getStyleClass().add("timer-track");
        HBox fill = new HBox();
        fill.getStyleClass().add(item.timerRatio > UI.TIMER_WARN_RATIO ? "tf-red"
                : item.timerRatio > UI.TIMER_AMBER_RATIO ? "tf-amber" : "tf-green");
        fill.setMinWidth(0);
        fill.setPrefWidth(340 * item.timerRatio);
        track.getChildren().add(fill);
        section.getChildren().addAll(top, track);
        return section;
    }

    private HBox buildMetaRow(SellerItem item) {
        HBox row = new HBox(10);
        row.getStyleClass().add("meta-row");
        row.setAlignment(Pos.CENTER_LEFT);
        if (item.status == ItemStatus.FINISHED && item.hasWinner) {
            Label w = new Label("✓ Người thắng: " + (item.winnerName != null ? item.winnerName : "—"));
            w.getStyleClass().add("meta-val-accent");
            row.getChildren().add(w);
        } else if (item.bidCount > 0) {
            Label b = new Label("⟳ " + item.bidCount + " bid");
            b.getStyleClass().add("meta-val");
            row.getChildren().add(b);
        }
        return row;
    }

    /* ══════════════════════════════════════════
       Action panel
    ══════════════════════════════════════════ */
    private VBox buildActionPanel(SellerItem item) {
        VBox section = new VBox(6);
        section.getStyleClass().add("exp-section");

        switch (item.status) {
            case RUNNING -> {
                // ── Chỉnh sửa sản phẩm ─────────────────────────
                Button btnEdit = actionBtn("✏  Chỉnh sửa sản phẩm", "ab-create");
                btnEdit.setOnAction(e -> { e.consume(); doEditInfo(item); });

                Button btnEditTime = actionBtn("🕐  Chỉnh sửa thời gian kết thúc", "ab-create");
                btnEditTime.setOnAction(e -> { e.consume(); doEditEndTime(item); });

                // ── Kết thúc phiên (FINISHED — giữ người thắng) ─
                String winnerHint = item.bidCount > 0
                        ? "Người thắng hiện tại: " + (item.winnerName != null ? item.winnerName : "—") + " · " + item.priceLabel
                        : "Chưa có lượt đặt giá nào.";
                Button btnFinish = actionBtn("🏁  Kết thúc phiên ngay", "ab-stop");
                btnFinish.setStyle("-fx-background-color: #fef3c7; -fx-text-fill: #92400e;");
                btnFinish.setOnAction(e -> { e.consume(); showModal(
                        "Kết thúc phiên đấu giá?",
                        "Phiên \"" + item.name + "\" sẽ kết thúc ngay.\n" + winnerHint,
                        () -> doFinish(item)); });

                // ── Hủy phiên (CANCELED — không có người thắng) ─
                Button btnCancel = actionBtn("⏹  Hủy phiên (không có người thắng)", "ab-delete");
                btnCancel.setOnAction(e -> { e.consume(); showModal(
                        "Hủy phiên đấu giá?",
                        "Phiên \"" + item.name + "\" sẽ bị hủy. Mọi lượt đặt giá đều bị xóa.",
                        () -> doStop(item)); });

                Button btnDelete = actionBtn("🗑  Xóa sản phẩm", "ab-delete");
                btnDelete.setOnAction(e -> { e.consume(); showModal(
                        "Xóa sản phẩm?",
                        "Phiên đang chạy sẽ bị hủy và sản phẩm bị xóa vĩnh viễn.",
                        () -> doDeleteWithAuction(item)); });

                section.getChildren().addAll(btnEdit, btnEditTime, btnFinish, btnCancel, btnDelete);
            }
            case OPEN -> {
                Button btnEdit = actionBtn("✏  Chỉnh sửa sản phẩm", "ab-create");
                btnEdit.setOnAction(e -> { e.consume(); doEditInfo(item); });

                Button btnEditTime = actionBtn("🕐  Chỉnh sửa thời gian kết thúc", "ab-create");
                btnEditTime.setOnAction(e -> { e.consume(); doEditEndTime(item); });

                Button btnCancel = actionBtn("⏹  Hủy phiên đấu giá", "ab-stop");
                btnCancel.setOnAction(e -> { e.consume(); showModal(
                        "Hủy phiên đấu giá?",
                        "Phiên \"" + item.name + "\" sẽ bị hủy, sản phẩm trở về nháp.",
                        () -> doCancel(item)); });

                Button btnDelete = actionBtn("🗑  Xóa sản phẩm", "ab-delete");
                btnDelete.setOnAction(e -> { e.consume(); showModal(
                        "Xóa sản phẩm?",
                        "Phiên sẽ bị hủy và sản phẩm bị xóa vĩnh viễn.",
                        () -> doDeleteWithAuction(item)); });

                section.getChildren().addAll(btnEdit, btnEditTime, btnCancel, btnDelete);
            }
            case DRAFT -> {
                Button btnEdit = actionBtn("✏  Chỉnh sửa sản phẩm", "ab-create");
                btnEdit.setOnAction(e -> { e.consume(); doEditInfo(item); });

                Button btnLaunch = actionBtn("🚀  Tạo phiên đấu giá", "ab-create");
                btnLaunch.setStyle("-fx-background-color: #dcfce7; -fx-text-fill: #166534;");
                btnLaunch.setOnAction(e -> { e.consume(); showModal(
                        "Tạo phiên đấu giá?",
                        "Chọn thời gian bắt đầu và kết thúc cho \"" + item.name + "\".",
                        () -> doLaunch(item)); });

                Button btnDelete = actionBtn("🗑  Xóa sản phẩm", "ab-delete");
                btnDelete.setOnAction(e -> { e.consume(); showModal(
                        "Xóa sản phẩm?",
                        "\"" + item.name + "\" sẽ bị xóa vĩnh viễn.",
                        () -> doDelete(item)); });

                section.getChildren().addAll(btnEdit, btnLaunch, btnDelete);
            }
            case FINISHED, CANCELED -> {
                String infoTxt = item.status == ItemStatus.FINISHED
                        ? (item.hasWinner ? "✓ Người thắng: " + item.winnerName + " — " + item.priceLabel
                                          : "Phiên kết thúc — không có lượt đặt giá.")
                        : "Phiên đã bị hủy.";
                Label info = new Label(infoTxt);
                info.getStyleClass().add("item-sub");
                info.setWrapText(true);

                Button btnDelete = actionBtn("🗑  Xóa sản phẩm", "ab-delete");
                btnDelete.setOnAction(e -> { e.consume(); showModal(
                        "Xóa sản phẩm?",
                        "Xóa \"" + item.name + "\" và toàn bộ lịch sử đấu giá.",
                        () -> doDeleteWithAuction(item)); });

                section.getChildren().addAll(info, btnDelete);
            }
        }

        // Căn chỉnh chiều rộng cho tất cả button
        section.getChildren().forEach(node -> {
            if (node instanceof Button btn) btn.setMaxWidth(Double.MAX_VALUE);
        });

        return section;
    }

    /* ══════════════════════════════════════════
       Business actions — gọi DB thật
    ══════════════════════════════════════════ */

    /** Mở dialog chỉnh sửa thời gian kết thúc phiên */
    private void doEditEndTime(SellerItem item) {
        if (item.auctionId == null) return;

        // Tạo dialog đơn giản với DatePicker + TextField giờ/phút
        javafx.scene.control.Dialog<LocalDateTime> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Chỉnh sửa thời gian kết thúc");
        dialog.setHeaderText("Phiên: " + item.name);

        javafx.scene.control.ButtonType btnOk =
                new javafx.scene.control.ButtonType("Lưu", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnOk, javafx.scene.control.ButtonType.CANCEL);

        javafx.scene.control.DatePicker dpEnd = new javafx.scene.control.DatePicker(LocalDate.now());
        javafx.scene.control.TextField  tfH   = new javafx.scene.control.TextField("23");
        javafx.scene.control.TextField  tfM   = new javafx.scene.control.TextField("59");
        tfH.setPrefWidth(50); tfM.setPrefWidth(50);

        javafx.scene.layout.HBox timeRow = new javafx.scene.layout.HBox(6,
                new javafx.scene.control.Label("Giờ:"), tfH,
                new javafx.scene.control.Label("Phút:"), tfM);
        timeRow.setAlignment(Pos.CENTER_LEFT);

        javafx.scene.layout.VBox box = new javafx.scene.layout.VBox(10,
                new javafx.scene.control.Label("Ngày kết thúc:"), dpEnd,
                new javafx.scene.control.Label("Thời gian:"), timeRow);
        box.setPadding(new Insets(16));

        dialog.getDialogPane().setContent(box);
        dialog.setResultConverter(btn -> {
            if (btn == btnOk) {
                try {
                    int h = Integer.parseInt(tfH.getText().trim());
                    int m = Integer.parseInt(tfM.getText().trim());
                    return LocalDateTime.of(dpEnd.getValue(), LocalTime.of(h, m));
                } catch (Exception e) { return null; }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(newEndTime -> {
            if (newEndTime.isBefore(LocalDateTime.now())) {
                showAlert("Thời gian kết thúc phải sau thời điểm hiện tại.");
                return;
            }
            Task<Void> task = new Task<>() {
                @Override protected Void call() {
                    boolean ok = auctionRepo.updateEndTime(item.auctionId, newEndTime);
                    if (!ok) throw new RuntimeException("Cập nhật thất bại");
                    return null;
                }
            };
            task.setOnSucceeded(e -> {
                loadData();
                showAlert("✅ Đã cập nhật thời gian kết thúc phiên!");
            });
            task.setOnFailed(e -> Platform.runLater(() ->
                    showAlert("Lỗi: " + task.getException().getMessage())));
            new Thread(task, "edit-endtime").start();
        });
    }

    /**
     * Kết thúc phiên RUNNING → FINISHED.
     * Người đặt giá cao nhất hiện tại trở thành người thắng.
     * Khác với doStop() (cancel — không có người thắng).
     */
    private void doFinish(SellerItem item) {
        if (item.auctionId == null) return;
        Task<Void> task = new Task<>() {
            @Override protected Void call() {
                com.bidvault.domain.auction.Auction auction = auctionRepo.findById(item.auctionId);
                if (auction == null) throw new RuntimeException("Không tìm thấy phiên đấu giá");
                auction.finish();          // RUNNING → FINISHED, giữ currentWinnerId
                auctionRepo.update(auction);
                return null;
            }
        };
        task.setOnSucceeded(e -> {
            String winnerMsg = item.bidCount > 0
                    ? " Người thắng: " + item.winnerName
                    : " Không có lượt đặt giá.";
            // Thông báo khi kết thúc phiên từ màn hình quản lý
            MainShellController.pushNotification(
                    "🏁 Phiên \"" + item.name + "\" đã kết thúc." + winnerMsg);
            loadData();
            showAlert("✅ Phiên đấu giá đã kết thúc." + winnerMsg);
        });
        task.setOnFailed(e -> showAlert("Lỗi: " + task.getException().getMessage()));
        new Thread(task, "finish-auction").start();
    }

    /** Dừng phiên RUNNING → CANCELED */
    private void doStop(SellerItem item) {
        if (item.auctionId == null) return;
        Task<Void> task = new Task<>() {
            @Override protected Void call() {
                com.bidvault.domain.auction.Auction auction = auctionRepo.findById(item.auctionId);
                if (auction != null) {
                    auction.cancel();
                    auctionRepo.update(auction);
                }
                return null;
            }
        };
        task.setOnSucceeded(e -> {
            // Thông báo khi dừng phiên đang chạy
            MainShellController.pushNotification(
                    "❌ Phiên \"" + item.name + "\" đã bị dừng và hủy.");
            loadData();
        });
        task.setOnFailed(e -> showAlert("Lỗi: " + task.getException().getMessage()));
        new Thread(task).start();
    }

    /** Hủy phiên OPEN → xóa auction, item về DRAFT */
    private void doCancel(SellerItem item) {
        if (item.auctionId == null) return;
        Task<Void> task = new Task<>() {
            @Override protected Void call() {
                com.bidvault.domain.auction.Auction auction = auctionRepo.findById(item.auctionId);
                if (auction != null) {
                    auction.cancel();
                    auctionRepo.update(auction);
                }
                return null;
            }
        };
        task.setOnSucceeded(e -> {
            // Thông báo khi hủy phiên đang ở OPEN
            MainShellController.pushNotification(
                    "❌ Phiên \"" + item.name + "\" đã bị hủy.");
            loadData();
        });
        task.setOnFailed(e -> showAlert("Lỗi: " + task.getException().getMessage()));
        new Thread(task).start();
    }

    /** Mở dialog chọn thời gian → tạo phiên đấu giá */
    private void doLaunch(SellerItem item) {
        showScheduleDialog(item.name, (startDT, endDT) -> {
            Task<Void> task = new Task<>() {
                @Override protected Void call() {
                    Auction created = auctionService.createAuction(item.itemId, startDT, endDT);
                    if (created == null) throw new RuntimeException("Tạo phiên thất bại");
                    return null;
                }
            };
            task.setOnSucceeded(e -> {
                // Thông báo khi tạo phiên đấu giá mới
                MainShellController.pushNotification(
                        "🚀 Phiên đấu giá mới cho \"" + item.name + "\" đã được tạo.");
                loadData();
            });
            task.setOnFailed(e -> Platform.runLater(() ->
                    showAlert("Lỗi: " + task.getException().getMessage())));
            new Thread(task).start();
        });
    }

    /** Xóa item DRAFT khỏi DB */
    private void doDelete(SellerItem item) {
        Task<Void> task = new Task<>() {
            @Override protected Void call() {
                itemRepo.delete(item.itemId);
                return null;
            }
        };
        task.setOnSucceeded(e -> loadData());
        task.setOnFailed(e -> showAlert("Lỗi: " + task.getException().getMessage()));
        new Thread(task).start();
    }

    /** Xóa item kèm auction (RUNNING/OPEN/FINISHED/CANCELED) */
    private void doDeleteWithAuction(SellerItem item) {
        Task<Void> task = new Task<>() {
            @Override protected Void call() {
                // Hủy phiên trước nếu đang chạy
                if (item.auctionId != null) {
                    com.bidvault.domain.auction.Auction auction =
                            auctionRepo.findById(item.auctionId);
                    if (auction != null && auction.isActive()) {
                        auction.cancel();
                        auctionRepo.update(auction);
                    }
                    auctionRepo.delete(item.auctionId);
                }
                itemRepo.delete(item.itemId);
                return null;
            }
        };
        task.setOnSucceeded(e -> loadData());
        task.setOnFailed(e -> showAlert("Lỗi: " + task.getException().getMessage()));
        new Thread(task).start();
    }

    /**
     * Dialog tổng hợp chỉnh sửa sản phẩm: tên, giá khởi điểm, mô tả,
     * thời gian bắt đầu (chỉ phiên OPEN) và thời gian kết thúc (RUNNING/OPEN).
     */
    private void doEditInfo(SellerItem item) {
        // Lấy thông tin gốc từ DB (startPrice thật, không phải giá auction)
        com.bidvault.domain.item.Item dbItem = itemRepo.findById(item.itemId);
        if (dbItem == null) { showAlert("Không tìm thấy sản phẩm trong cơ sở dữ liệu."); return; }

        String currentDesc = dbItem.getDescription() != null ? dbItem.getDescription() : "";
        long   startPrice  = (long) dbItem.getStartPrice();

        // Đọc thời gian hiện tại của phiên từ DB
        LocalDateTime curStartTime = null;
        LocalDateTime curEndTime   = null;
        if (item.auctionId != null) {
            curStartTime = auctionRepo.getStartTime(item.auctionId);
            com.bidvault.domain.auction.Auction auc = auctionRepo.findById(item.auctionId);
            if (auc != null) curEndTime = auc.getEndTime();
        }
        final LocalDateTime finalCurStart = curStartTime;
        final LocalDateTime finalCurEnd   = curEndTime;

        Dialog<String[]> dialog = new Dialog<>();
        dialog.setTitle("Chỉnh sửa sản phẩm");
        dialog.setHeaderText(item.name);

        ButtonType btnOk = new ButtonType("Lưu thay đổi", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnOk, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(12); grid.setVgap(12);
        grid.setPadding(new Insets(16));

        // ── Tên sản phẩm ──────────────────────────
        TextField tfName = new TextField(item.name);
        tfName.setPrefWidth(280);
        tfName.setPromptText("Tên sản phẩm");

        // ── Giá khởi điểm ─────────────────────────
        TextField tfPrice = new TextField(String.valueOf(startPrice));
        tfPrice.setPromptText("VD: 500000");
        Label notePrice = new Label("Chỉ thay đổi được khi chưa có lượt đặt giá.");
        notePrice.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        if (item.bidCount > 0) tfPrice.setDisable(true);

        // ── Mô tả ─────────────────────────────────
        TextArea tfDesc = new TextArea(currentDesc);
        tfDesc.setPrefRowCount(3);
        tfDesc.setWrapText(true);
        tfDesc.setPrefWidth(280);
        tfDesc.setPromptText("Mô tả chi tiết sản phẩm...");

        int row = 0;
        grid.add(new Label("Tên sản phẩm:"),  0, row); grid.add(tfName,  1, row++);
        grid.add(new Label("Giá khởi điểm:"), 0, row); grid.add(tfPrice, 1, row++);
        grid.add(notePrice,                    1, row++);
        grid.add(new Label("Mô tả:"),          0, row); grid.add(tfDesc,  1, row++);

        // ── Thời gian bắt đầu (chỉ phiên OPEN) ───
        DatePicker dpStartDate = null; TextField tfStartH = null, tfStartM = null;
        if (item.auctionId != null && item.status == ItemStatus.OPEN) {
            LocalDate initDate = finalCurStart != null
                    ? finalCurStart.toLocalDate() : LocalDate.now();
            String initH = finalCurStart != null
                    ? String.format("%02d", finalCurStart.getHour()) : "08";
            String initM = finalCurStart != null
                    ? String.format("%02d", finalCurStart.getMinute()) : "00";

            dpStartDate = new DatePicker(initDate);
            tfStartH = new TextField(initH); tfStartH.setPrefWidth(48); tfStartH.setMaxWidth(48);
            tfStartM = new TextField(initM); tfStartM.setPrefWidth(48); tfStartM.setMaxWidth(48);

            HBox startRow = new HBox(6, dpStartDate,
                    new Label("lúc"), tfStartH, new Label(":"), tfStartM);
            startRow.setAlignment(Pos.CENTER_LEFT);

            grid.add(new Label("Bắt đầu:"), 0, row); grid.add(startRow, 1, row++);
        }

        // ── Thời gian kết thúc (RUNNING hoặc OPEN) ──
        DatePicker dpEndDate = null; TextField tfEndH = null, tfEndM = null;
        if (item.auctionId != null
                && (item.status == ItemStatus.RUNNING || item.status == ItemStatus.OPEN)) {
            LocalDate initDate = finalCurEnd != null
                    ? finalCurEnd.toLocalDate() : LocalDate.now().plusDays(1);
            String initH = finalCurEnd != null
                    ? String.format("%02d", finalCurEnd.getHour()) : "23";
            String initM = finalCurEnd != null
                    ? String.format("%02d", finalCurEnd.getMinute()) : "59";

            dpEndDate = new DatePicker(initDate);
            tfEndH = new TextField(initH); tfEndH.setPrefWidth(48); tfEndH.setMaxWidth(48);
            tfEndM = new TextField(initM); tfEndM.setPrefWidth(48); tfEndM.setMaxWidth(48);

            HBox endRow = new HBox(6, dpEndDate,
                    new Label("lúc"), tfEndH, new Label(":"), tfEndM);
            endRow.setAlignment(Pos.CENTER_LEFT);

            grid.add(new Label("Kết thúc:"), 0, row); grid.add(endRow, 1, row++);
        }

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(480);

        // Capture tham chiếu để dùng trong lambda (phải là effectively final)
        final DatePicker fDpStart = dpStartDate;
        final TextField  fTfSH   = tfStartH,  fTfSM = tfStartM;
        final DatePicker fDpEnd   = dpEndDate;
        final TextField  fTfEH   = tfEndH,    fTfEM = tfEndM;

        dialog.setResultConverter(btn -> {
            if (btn != btnOk) return null;
            // index 0=name, 1=price, 2=desc, 3=startDT(nullable), 4=endDT(nullable)
            String startDT = "";
            if (fDpStart != null && fTfSH != null && fTfSM != null) {
                startDT = fDpStart.getValue() + "T"
                        + fTfSH.getText().trim() + ":" + fTfSM.getText().trim();
            }
            String endDT = "";
            if (fDpEnd != null && fTfEH != null && fTfEM != null) {
                endDT = fDpEnd.getValue() + "T"
                        + fTfEH.getText().trim() + ":" + fTfEM.getText().trim();
            }
            return new String[]{
                    tfName.getText().trim(),
                    tfPrice.getText().trim(),
                    tfDesc.getText().trim(),
                    startDT,
                    endDT
            };
        });

        dialog.showAndWait().ifPresent(result -> {
            String newName   = result[0];
            String newPrice  = result[1];
            String newDesc   = result[2];
            String startDTRaw = result[3];
            String endDTRaw   = result[4];

            if (newName.isBlank()) { showAlert("Tên sản phẩm không được để trống."); return; }

            // Parse start/end times nếu có
            LocalDateTime newStart = null, newEnd = null;
            try {
                if (!startDTRaw.isBlank()) {
                    String[] parts = startDTRaw.split("T");
                    String[] hm    = parts[1].split(":");
                    newStart = LocalDateTime.of(LocalDate.parse(parts[0]),
                            LocalTime.of(Integer.parseInt(hm[0]), Integer.parseInt(hm[1])));
                }
                if (!endDTRaw.isBlank()) {
                    String[] parts = endDTRaw.split("T");
                    String[] hm    = parts[1].split(":");
                    newEnd = LocalDateTime.of(LocalDate.parse(parts[0]),
                            LocalTime.of(Integer.parseInt(hm[0]), Integer.parseInt(hm[1])));
                }
            } catch (Exception ex) {
                showAlert("Thời gian không hợp lệ. Vui lòng kiểm tra lại."); return;
            }
            if (newEnd != null && newEnd.isBefore(LocalDateTime.now())) {
                showAlert("Thời gian kết thúc phải sau thời điểm hiện tại."); return;
            }
            if (newStart != null && newEnd != null && !newEnd.isAfter(newStart)) {
                showAlert("Thời gian kết thúc phải sau thời gian bắt đầu."); return;
            }

            final LocalDateTime finalNewStart = newStart;
            final LocalDateTime finalNewEnd   = newEnd;

            Task<Void> task = new Task<>() {
                @Override protected Void call() {
                    // Cập nhật thông tin item
                    com.bidvault.domain.item.Item it = itemRepo.findById(item.itemId);
                    if (it == null) throw new RuntimeException("Không tìm thấy sản phẩm");
                    it.setName(newName);
                    it.setDescription(newDesc);
                    if (item.bidCount == 0 && !newPrice.isBlank()) {
                        try {
                            double p = Double.parseDouble(newPrice.replaceAll("[^0-9]", ""));
                            if (p > 0) it.setStartPrice(p);
                        } catch (NumberFormatException ignored) {}
                    }
                    itemRepo.update(it);

                    // Cập nhật thời gian nếu có phiên
                    if (item.auctionId != null) {
                        if (finalNewStart != null)
                            auctionRepo.updateStartTime(item.auctionId, finalNewStart);
                        if (finalNewEnd != null)
                            auctionRepo.updateEndTime(item.auctionId, finalNewEnd);
                    }
                    return null;
                }
            };
            task.setOnSucceeded(e -> {
                loadData();
                showAlert("✅ Đã cập nhật thông tin sản phẩm!");
            });
            task.setOnFailed(e -> showAlert("Lỗi: " + task.getException().getMessage()));
            new Thread(task, "edit-item-info").start();
        });
    }

    /* ══════════════════════════════════════════
       Thêm item mới (dialog đơn giản)
    ══════════════════════════════════════════ */
    @FXML

    private void onAddItem() {
        // Show FXML dialog overlay if available
        if (dialogOverlay != null) {
            if (lblDialogTitle  != null) lblDialogTitle.setText("Thêm sản phẩm đấu giá");
            if (btnDialogSubmit != null) btnDialogSubmit.setText("Tạo phiên đấu giá");
            if (txtItemName     != null) txtItemName.clear();
            if (txtDescription  != null) txtDescription.clear();
            if (txtStartPrice   != null) txtStartPrice.clear();
            if (txtStartTime    != null) txtStartTime.clear();
            if (txtEndTime      != null) txtEndTime.clear();
            setupDateTimeControls();
            if (cmbCategory     != null && cmbCategory.getItems().isEmpty())
                cmbCategory.getItems().addAll("Điện tử", "Nghệ thuật", "Xe cộ");
            if (lblItemError    != null) { lblItemError.setVisible(false); lblItemError.setManaged(false); }
            dialogOverlay.setVisible(true);
            dialogOverlay.setManaged(true);
            return;
        }
        // Fallback: old Java Dialog
        onAddItemLegacy();
    }

    private void onAddItemLegacy() {
        // Dialog nhập thông tin item mới
        Dialog<String[]> dialog = new Dialog<>();
        dialog.setTitle("Thêm sản phẩm mới");
        dialog.setHeaderText("Nhập thông tin sản phẩm");

        ButtonType btnOk = new ButtonType("Thêm & Tạo phiên", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnOk, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new javafx.geometry.Insets(16));

        TextField tfName  = new TextField();  tfName.setPromptText("Tên sản phẩm");
        TextField tfPrice = new TextField();  tfPrice.setPromptText("Giá khởi điểm (VNĐ)");
        TextField tfBrand = new TextField();  tfBrand.setPromptText("Thương hiệu / Tác giả / Hãng xe");
        TextArea  tfDesc  = new TextArea();
        tfDesc.setPromptText("Mô tả chi tiết sản phẩm (tình trạng, xuất xứ, phụ kiện kèm theo...)");
        tfDesc.setPrefRowCount(3);
        tfDesc.setWrapText(true);

        ComboBox<String> cbCat = new ComboBox<>();
        cbCat.getItems().addAll("Điện tử", "Nghệ thuật", "Xe");
        cbCat.setValue("Điện tử");

        // Date/time fields
        DatePicker dpStart = new DatePicker(LocalDate.now());
        DatePicker dpEnd   = new DatePicker(LocalDate.now().plusDays(1));
        TextField  tfStartH = new TextField("08"); tfStartH.setPrefWidth(40); tfStartH.setPromptText("HH");
        TextField  tfStartM = new TextField("00"); tfStartM.setPrefWidth(40); tfStartM.setPromptText("MM");
        TextField  tfEndH   = new TextField("08"); tfEndH.setPrefWidth(40);   tfEndH.setPromptText("HH");
        TextField  tfEndM   = new TextField("00"); tfEndM.setPrefWidth(40);   tfEndM.setPromptText("MM");

        HBox startRow = new HBox(4, dpStart, new Label("lúc"), tfStartH, new Label(":"), tfStartM);
        HBox endRow   = new HBox(4, dpEnd,   new Label("lúc"), tfEndH,   new Label(":"), tfEndM);

        grid.add(new Label("Tên:"),        0, 0); grid.add(tfName,   1, 0);
        grid.add(new Label("Danh mục:"),   0, 1); grid.add(cbCat,    1, 1);
        grid.add(new Label("Giá KĐ:"),     0, 2); grid.add(tfPrice,  1, 2);
        grid.add(new Label("Thương hiệu:"),0, 3); grid.add(tfBrand,  1, 3);
        grid.add(new Label("Mô tả:"),      0, 4); grid.add(tfDesc,   1, 4);
        grid.add(new Label("Bắt đầu:"),    0, 5); grid.add(startRow, 1, 5);
        grid.add(new Label("Kết thúc:"),   0, 6); grid.add(endRow,   1, 6);

        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(btn -> {
            if (btn == btnOk) {
                return new String[]{
                        tfName.getText().trim(),
                        cbCat.getValue(),
                        tfPrice.getText().trim(),
                        tfBrand.getText().trim(),      // index 3 = brand
                        tfDesc.getText().trim()        // index 4 = description
                };
            }
            return null;
        });

        // Mảng capture startTime/endTime từ bên trong lambda
        final LocalDateTime[] capturedStart = {LocalDateTime.now()};
        final LocalDateTime[] capturedEnd   = {LocalDateTime.now().plusHours(24)};

        dialog.showAndWait().ifPresent(result -> {
            String name  = result[0];
            String cat   = result[1];
            String price = result[2];
            String brand = result[3];                          // Thương hiệu / hãng xe / tác giả
            String desc  = result.length > 4 ? result[4] : ""; // Mô tả chi tiết

            if (name.isBlank() || price.isBlank()) {
                showAlert("Vui lòng nhập tên và giá sản phẩm.");
                return;
            }

            // Parse start/end time từ fields
            try {
                int sH = Integer.parseInt(tfStartH.getText().trim());
                int sM = Integer.parseInt(tfStartM.getText().trim());
                int eH = Integer.parseInt(tfEndH.getText().trim());
                int eM = Integer.parseInt(tfEndM.getText().trim());
                capturedStart[0] = LocalDateTime.of(dpStart.getValue(), LocalTime.of(sH, sM));
                capturedEnd[0]   = LocalDateTime.of(dpEnd.getValue(),   LocalTime.of(eH, eM));
                if (!capturedEnd[0].isAfter(capturedStart[0])) {
                    showAlert("Thời gian kết thúc phải sau thời gian bắt đầu.");
                    return;
                }
            } catch (Exception ex) {
                showAlert("Thời gian không hợp lệ. Dùng định dạng HH và MM.");
                return;
            }

            double startPrice;
            try {
                startPrice = Double.parseDouble(price.replaceAll("[^0-9]", ""));
            } catch (NumberFormatException e) {
                showAlert("Giá không hợp lệ.");
                return;
            }

            if (currentUser == null) { showAlert("Chưa đăng nhập."); return; }

            // Ghép brand vào constructor (subclass dùng brand/artist/make)
            // và lưu mô tả đầy đủ riêng qua setDescription()
            String brandVal = brand.isBlank() ? "N/A" : brand;

            Task<Void> task = new Task<>() {
                @Override protected Void call() throws Exception {
                    // Tạo item đúng subclass theo category
                    Item item = switch (cat) {
                        case "Nghệ thuật" -> new com.bidvault.domain.item.Art(
                                name, startPrice, brandVal);
                        case "Xe" -> new com.bidvault.domain.item.Vehicle(
                                name, startPrice, brandVal);
                        default -> new Electronics(
                                name, startPrice, brandVal);
                    };
                    item.setSellerId(currentUser.getId());
                    // Lưu mô tả đầy đủ (ưu tiên desc, fallback về brand)
                    item.setDescription(desc.isBlank() ? brandVal : desc);

                    Item saved = itemRepo.save(item);
                    if (saved == null) throw new RuntimeException("Lưu sản phẩm thất bại");

                    // Tạo phiên đấu giá (startTime/endTime đã được capture từ dialog)
                    Auction auction = auctionService.createAuction(
                            saved.getId(), capturedStart[0], capturedEnd[0]);
                    if (auction == null) throw new RuntimeException("Tạo phiên thất bại");

                    return null;
                }
            };

            task.setOnSucceeded(e -> {
                loadData();
                showAlert("✅ Đã thêm sản phẩm và tạo phiên đấu giá 24h!");
            });
            task.setOnFailed(e -> Platform.runLater(() ->
                    showAlert("Lỗi: " + task.getException().getMessage())));
            new Thread(task, "add-item").start();
        });
    }

    /* ── Modal confirm ──────────────────────── */
    private void showModal(String title, String sub, Runnable onConfirm) {
        lblModalTitle.setText(title);
        lblModalSub.setText(sub);
        pendingAction = onConfirm;
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
    }


    /* ══════════════════════════════════════════
       Dialog lên lịch phiên đấu giá
    ══════════════════════════════════════════ */
    @FunctionalInterface
    interface ScheduleCallback {
        void onConfirm(LocalDateTime start, LocalDateTime end);
    }

    private void showScheduleDialog(String itemName, ScheduleCallback callback) {
        Dialog<LocalDateTime[]> dialog = new Dialog<>();
        dialog.setTitle("Lên lịch phiên đấu giá");
        dialog.setHeaderText("Sản phẩm: " + itemName);

        ButtonType btnOk = new ButtonType("Tạo phiên", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnOk, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(12);
        grid.setPadding(new Insets(16));

        LocalDate today = LocalDate.now();
        DatePicker dpStart = new DatePicker(today);
        DatePicker dpEnd   = new DatePicker(today.plusDays(1));

        int nowH = LocalTime.now().getHour();
        int nowM = LocalTime.now().getMinute();
        TextField tfSH = new TextField(String.format("%02d", nowH));
        TextField tfSM = new TextField(String.format("%02d", nowM));
        TextField tfEH = new TextField(String.format("%02d", nowH));
        TextField tfEM = new TextField(String.format("%02d", nowM));
        for (TextField tf : new TextField[]{tfSH, tfSM, tfEH, tfEM}) {
            tf.setPrefWidth(48); tf.setMaxWidth(48);
        }

        HBox startRow = new HBox(4, dpStart, new Label("lúc"), tfSH, new Label(":"), tfSM);
        HBox endRow   = new HBox(4, dpEnd,   new Label("lúc"), tfEH, new Label(":"), tfEM);
        startRow.setAlignment(Pos.CENTER_LEFT);
        endRow.setAlignment(Pos.CENTER_LEFT);

        // Nút shortcut
        HBox shortcuts = new HBox(8);
        shortcuts.setAlignment(Pos.CENTER_LEFT);
        for (int[] dur : new int[][]{{1},{6},{24},{72}}) {
            int hours = dur[0];
            String label = hours < 24 ? hours + "g" : (hours/24) + " ngày";
            Button btn = new Button(label);
            btn.setOnAction(e -> {
                try {
                    int sH = Integer.parseInt(tfSH.getText().trim());
                    int sM = Integer.parseInt(tfSM.getText().trim());
                    LocalDateTime end = LocalDateTime.of(
                            dpStart.getValue(), LocalTime.of(sH, sM)).plusHours(hours);
                    dpEnd.setValue(end.toLocalDate());
                    tfEH.setText(String.format("%02d", end.getHour()));
                    tfEM.setText(String.format("%02d", end.getMinute()));
                } catch (Exception ignored) {}
            });
            shortcuts.getChildren().add(btn);
        }

        grid.add(new Label("Bắt đầu:"),  0, 0); grid.add(startRow,  1, 0);
        grid.add(new Label("Kết thúc:"), 0, 1); grid.add(endRow,    1, 1);
        grid.add(new Label("Nhanh:"),    0, 2); grid.add(shortcuts, 1, 2);

        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(btn -> {
            if (btn != btnOk) return null;
            try {
                LocalDateTime s = LocalDateTime.of(dpStart.getValue(),
                        LocalTime.of(Integer.parseInt(tfSH.getText().trim()),
                                Integer.parseInt(tfSM.getText().trim())));
                LocalDateTime e = LocalDateTime.of(dpEnd.getValue(),
                        LocalTime.of(Integer.parseInt(tfEH.getText().trim()),
                                Integer.parseInt(tfEM.getText().trim())));
                return new LocalDateTime[]{s, e};
            } catch (Exception ex) { return null; }
        });

        dialog.showAndWait().ifPresent(times -> {
            if (times == null) { showAlert("Thời gian không hợp lệ."); return; }
            if (!times[1].isAfter(times[0])) {
                showAlert("Thời gian kết thúc phải sau thời gian bắt đầu."); return;
            }
            callback.onConfirm(times[0], times[1]);
        });
    }

    @FXML private void onModalConfirm() {
        hideModal();
        if (pendingAction != null) { pendingAction.run(); pendingAction = null; }
    }
    @FXML private void onModalCancel() { hideModal(); }
    @FXML private void onOverlayClick(javafx.scene.input.MouseEvent e) {
        if (e.getTarget() == modalOverlay) hideModal();
    }
    private void hideModal() {
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
    }

    /* ── Alert helper ───────────────────────── */
    private void showAlert(String msg) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
            alert.setHeaderText(null);
            alert.showAndWait();
        });
    }

    /* ── Action button helper (mobile card) ────────────────── */
    private Button actionBtn(String text, String style) {
        Button btn = new Button(text);
        btn.getStyleClass().addAll("action-btn", style);
        btn.setMaxWidth(Double.MAX_VALUE);
        return btn;
    }

    /**
     * Tạo nút hành động nhỏ dùng trong cột Actions của TableView desktop.
     * Tooltip hiển thị mô tả đầy đủ khi hover.
     *
     * @param icon     ký tự / emoji hiển thị trên nút
     * @param bgColor  màu nền (hex CSS)
     * @param fgColor  màu chữ (hex CSS)
     * @param tooltip  mô tả hiển thị khi hover
     */
    private Button makeActionBtn(String icon, String bgColor, String fgColor, String tooltip) {
        Button btn = new Button(icon);
        btn.setStyle("-fx-background-color: " + bgColor + "; -fx-text-fill: " + fgColor
                + "; -fx-padding: 3 7; -fx-background-radius: 4; -fx-cursor: hand;");
        btn.setTooltip(new Tooltip(tooltip));
        return btn;
    }

    /* ── Navigation ─────────────────────────── */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navDash, navItems, navHistory, navProfile}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }
    @FXML private void onNavDash()    { setActiveNav(navDash); navigateTo("/fxml/Dashboard.fxml"); }
    @FXML private void onNavItems()   { setActiveNav(navItems); }
    @FXML private void onNavHistory() { setActiveNav(navHistory); }
    @FXML private void onNavProfile() { setActiveNav(navProfile); }

    private void navigateTo(String fxmlPath) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null) {
                dc.setCurrentUser(currentUser);
            }
            // Lấy Stage từ bất kỳ node nào có sẵn (lblClock có thể null nếu load từ Profile.fxml)
            Stage stage = null;
            if (lblClock != null && lblClock.getScene() != null)
                stage = (Stage) lblClock.getScene().getWindow();
            else if (tableRows != null && tableRows.getScene() != null)
                stage = (Stage) tableRows.getScene().getWindow();
            else if (dialogOverlay != null && dialogOverlay.getScene() != null)
                stage = (Stage) dialogOverlay.getScene().getWindow();
            if (shell != null) {
                shell.loadScreen(fxmlPath);
            } else if (stage != null) {
                stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight()));
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    /* ── Label helpers ──────────────────────── */
    private String catLabel(String cat) {
        return switch (cat) {
            case "elec" -> "Điện tử"; case "art" -> "NT"; case "veh" -> "Xe"; default -> "Khác";
        };
    }
    private String catStyle(String cat) {
        return switch (cat) {
            case "elec" -> "cat-elec"; case "art" -> "cat-art"; case "veh" -> "cat-veh"; default -> "cat-draft";
        };
    }
    private String statusText(ItemStatus s) {
        return switch (s) {
            case RUNNING -> "● Live"; case OPEN -> "Sắp mở"; case FINISHED -> "Đã bán";
            case CANCELED -> "Đã hủy"; case DRAFT -> "Nháp";
        };
    }
    private String statusStyle(ItemStatus s) {
        return switch (s) {
            case RUNNING -> "sp-run"; case OPEN -> "sp-open"; case FINISHED -> "sp-fin";
            case CANCELED -> "sp-can"; case DRAFT -> "sp-dft";
        };
    }
    private String priceLblText(SellerItem item) {
        return switch (item.status) {
            case RUNNING -> "Hiện tại"; case OPEN -> "Khởi điểm"; case FINISHED -> "Giá bán";
            case CANCELED -> "Giá cuối"; case DRAFT -> "Dự kiến";
        };
    }
    private String formatShort(long val) {
        if (val >= 1_000_000_000L) return String.format("%.1f tỷ", val / 1_000_000_000.0);
        if (val >= 1_000_000L)     return String.format("%.1fM", val / 1_000_000.0);
        return FMT.format(val) + "đ";
    }

    public void onClose() { if (clockTimer != null) clockTimer.cancel(); }

    // ── Methods for new desktop ManageItems.fxml ──

    @FXML private void onSearch() {
        renderList();
    }

    @FXML
    private void onTabSwitch(javafx.event.ActionEvent e) {
        // Tab switch trong Profile.fxml (Thông tin / Bảo mật / Hoạt động)
        // Placeholder — mở rộng sau để show/hide từng section
    }

    @FXML private void onCloseDialog() {        if (dialogOverlay != null) { dialogOverlay.setVisible(false); dialogOverlay.setManaged(false); }
    }

    @FXML private void onDialogClick(javafx.scene.input.MouseEvent e) {
        // Stop propagation so clicking inside dialog doesn't close it
    }

    @FXML private void onSubmitItem() {
        if (txtItemName == null || txtItemName.getText().isBlank()) {
            if (lblItemError != null) { lblItemError.setText("Vui lòng nhập tên sản phẩm"); lblItemError.setVisible(true); lblItemError.setManaged(true); }
            return;
        }
        // Reuse existing onAddItem logic via dialog
        String name  = txtItemName.getText().trim();
        String desc  = txtDescription != null ? txtDescription.getText().trim() : "";
        String cat   = cmbCategory != null && cmbCategory.getValue() != null ? cmbCategory.getValue() : "Electronics";
        double price = 0;
        try { price = Double.parseDouble(txtStartPrice.getText().trim().replaceAll("[^0-9]", "")); }
        catch (Exception ignored) {}

        final double finalPrice = price;
        final String finalName  = name;
        final String finalDesc  = desc;
        final String finalCat   = cat;

        javafx.concurrent.Task<Void> task = new javafx.concurrent.Task<>() {
            @Override protected Void call() throws Exception {
                com.bidvault.domain.item.Item item = switch (finalCat) {
                    case "Art", "Nghệ thuật" -> new com.bidvault.domain.item.Art(finalName, finalPrice, finalDesc.isBlank() ? "N/A" : finalDesc);
                    case "Vehicle", "Xe cộ", "Xe" -> new com.bidvault.domain.item.Vehicle(finalName, finalPrice, finalDesc.isBlank() ? "N/A" : finalDesc);
                    default -> new com.bidvault.domain.item.Electronics(finalName, finalPrice, finalDesc.isBlank() ? "N/A" : finalDesc);
                };
                item.setSellerId(currentUser.getId());
                item.setDescription(finalDesc);
                itemRepo.save(item);

                // Create auction
                java.time.LocalDateTime start = readDateTime(dpStartDate, cmbStartHour, cmbStartMinute);
                java.time.LocalDateTime end = readDateTime(dpEndDate, cmbEndHour, cmbEndMinute);
                if (!end.isAfter(start)) throw new RuntimeException("Thời gian kết thúc phải sau thời gian bắt đầu");

                auctionService.createAuction(item.getId(), start, end);
                return null;
            }
        };
        task.setOnSucceeded(e -> {
            onCloseDialog();
            loadData();
        });
        task.setOnFailed(e -> {
            if (lblItemError != null) {
                lblItemError.setText(task.getException().getMessage());
                lblItemError.setVisible(true); lblItemError.setManaged(true);
            }
        });
        new Thread(task, "submit-item").start();
    }

    private LocalDateTime readDateTime(DatePicker datePicker, ComboBox<String> hourBox, ComboBox<String> minuteBox) {
        LocalDate date = datePicker != null && datePicker.getValue() != null ? datePicker.getValue() : LocalDate.now();
        int hour = hourBox != null && hourBox.getValue() != null ? Integer.parseInt(hourBox.getValue()) : 8;
        int minute = minuteBox != null && minuteBox.getValue() != null ? Integer.parseInt(minuteBox.getValue()) : 0;
        return LocalDateTime.of(date, LocalTime.of(hour, minute));
    }



    private void renderDesktopTable() {
        if (tableRows == null) return;
        tableRows.getChildren().clear();
        // Render will be populated by loadData via renderList
    }

}
