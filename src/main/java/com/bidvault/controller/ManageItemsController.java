package com.bidvault.controller;

import com.bidvault.DATA.AuctionRepository;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.ITEM_HIERACHY.Electronics;
import com.bidvault.ITEM_HIERACHY.Item;
import com.bidvault.ITEM_HIERACHY.ItemCategory;
import com.bidvault.USER_HIERACHY.User;
import com.bidvault.service.AuctionService;
import com.bidvault.model.Auction;
import javafx.application.Platform;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
import javafx.stage.Stage;

import java.text.DecimalFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;
import java.util.stream.Collectors;

public class ManageItemsController implements DashboardController {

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

    /* ── State ──────────────────────────────── */
    private User   currentUser;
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
        public String id, itemId, name, category;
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
    }

    /* ══════════════════════════════════════════
       initialize()
    ══════════════════════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        startClock();
        loadData();
    }

    @FXML
    private void onReload() {
        loadData();
    }


    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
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

                // Lấy tất cả items của seller
                List<Item> items = itemRepo.findBySeller(currentUser.getId());

                for (Item item : items) {
                    SellerItem si = new SellerItem();
                    si.itemId   = item.getId();
                    si.name     = item.getName();
                    si.category = categoryShort(item.getCategory());

                    // Tìm auction tương ứng với item này
                    com.bidvault.AUCTION_CORE.Auction auction =
                            auctionRepo.findByItemId(item.getId());

                    if (auction == null) {
                        // Chưa có phiên = DRAFT
                        si.id          = item.getId().substring(0, 8);
                        si.auctionId   = null;
                        si.status      = ItemStatus.DRAFT;
                        si.priceLabel  = FMT.format((long) item.getStartPrice()) + "đ";
                        si.baseLabel   = "Chưa tạo phiên đấu giá";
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
                                && (auction.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.FINISHED
                                 || auction.getStatus() == com.bidvault.AUCTION_CORE.AuctionStatus.PAID);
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
            b.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabLive)     activeFilter = "RUNNING";
        else if (clicked == tabOpen)     activeFilter = "OPEN";
        else if (clicked == tabFinished) activeFilter = "FINISHED";
        else if (clicked == tabDraft)    activeFilter = "DRAFT";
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

        cardContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);

        for (SellerItem item : filtered) {
            cardContainer.getChildren().add(buildCard(item));
        }
    }

    /* ══════════════════════════════════════════
       Build card
    ══════════════════════════════════════════ */
    private VBox buildCard(SellerItem item) {
        VBox card = new VBox(0);
        card.getStyleClass().add("item-card");

        HBox topRow = new HBox(9);
        topRow.setAlignment(Pos.TOP_LEFT);

        StackPane thumb = new StackPane();
        thumb.getStyleClass().add("thumb-box");
        Label catBadge = new Label(catLabel(item.category));
        catBadge.getStyleClass().addAll("cat-badge", catStyle(item.category));
        thumb.getChildren().add(catBadge);
        thumb.setAlignment(Pos.BOTTOM_LEFT);

        VBox info = new VBox(3);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMinWidth(0);

        Label name = new Label(item.name);
        name.getStyleClass().add("item-name");
        name.setMaxWidth(Double.MAX_VALUE);

        Label idLbl = new Label("#" + item.id);
        idLbl.getStyleClass().add("item-id");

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

        info.getChildren().addAll(name, idLbl, priceRow, subLbl);

        VBox right = new VBox(6);
        right.setAlignment(Pos.TOP_RIGHT);
        Label statusPill = new Label(statusText(item.status));
        statusPill.getStyleClass().addAll("status-pill", statusStyle(item.status));
        Label chevron = new Label("▾");
        chevron.getStyleClass().add("chevron");
        right.getChildren().addAll(statusPill, chevron);

        topRow.getChildren().addAll(thumb, info, right);
        card.getChildren().add(topRow);

        if (!item.timerLabel.isBlank()) {
            card.getChildren().add(buildTimerBar(item));
        }

        if (item.status == ItemStatus.RUNNING || item.status == ItemStatus.FINISHED) {
            card.getChildren().add(buildMetaRow(item));
        }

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
        fill.getStyleClass().add(item.timerRatio > 0.7 ? "tf-red"
                : item.timerRatio > 0.4 ? "tf-amber" : "tf-green");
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
                Button btnEditTime = actionBtn("✏ Chỉnh sửa thời gian kết thúc", "ab-create");
                btnEditTime.setMaxWidth(Double.MAX_VALUE);
                btnEditTime.setOnAction(e -> doEditEndTime(item));

                Button btnStop = actionBtn("Dừng phiên đấu giá", "ab-stop");
                btnStop.setMaxWidth(Double.MAX_VALUE);
                btnStop.setOnAction(e -> showModal(
                        "Dừng phiên đấu giá?",
                        "Phiên \"" + item.name + "\" sẽ bị hủy.",
                        () -> doStop(item)));
                section.getChildren().addAll(btnEditTime, btnStop);
            }
            case OPEN -> {
                Button btnEditTime = actionBtn("✏ Chỉnh sửa thời gian kết thúc", "ab-create");
                btnEditTime.setMaxWidth(Double.MAX_VALUE);
                btnEditTime.setOnAction(e -> doEditEndTime(item));

                Button btnCancel = actionBtn("Hủy phiên", "ab-stop");
                btnCancel.setMaxWidth(Double.MAX_VALUE);
                btnCancel.setOnAction(e -> showModal(
                        "Hủy phiên đấu giá?",
                        "Sản phẩm sẽ trở về trạng thái nháp.",
                        () -> doCancel(item)));
                section.getChildren().addAll(btnEditTime, btnCancel);
            }
            case DRAFT -> {
                // Thêm item vào auction ngay
                Button btnLaunch = actionBtn("🚀 Tạo phiên đấu giá (24h)", "ab-create");
                btnLaunch.setMaxWidth(Double.MAX_VALUE);
                btnLaunch.setOnAction(e -> showModal(
                        "Tạo phiên đấu giá?",
                        "\"" + item.name + "\" sẽ bắt đầu ngay, kéo dài 24 giờ.",
                        () -> doLaunch(item)));

                Button btnDelete = actionBtn("Xóa sản phẩm", "ab-delete");
                btnDelete.setMaxWidth(Double.MAX_VALUE);
                btnDelete.setOnAction(e -> showModal(
                        "Xóa sản phẩm?",
                        "Hành động này không thể hoàn tác.",
                        () -> doDelete(item)));

                section.getChildren().addAll(btnLaunch, btnDelete);
            }
            case FINISHED, CANCELED -> {
                Label info = new Label(item.status == ItemStatus.FINISHED
                        ? "Phiên đã kết thúc." : "Phiên đã hủy.");
                info.getStyleClass().add("item-sub");
                section.getChildren().add(info);
            }
        }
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

        /** Dừng phiên RUNNING → CANCELED */
    private void doStop(SellerItem item) {
        if (item.auctionId == null) return;
        Task<Void> task = new Task<>() {
            @Override protected Void call() {
                com.bidvault.AUCTION_CORE.Auction auction = auctionRepo.findById(item.auctionId);
                if (auction != null) {
                    auction.cancel();
                    auctionRepo.update(auction);
                }
                return null;
            }
        };
        task.setOnSucceeded(e -> loadData());
        task.setOnFailed(e -> showAlert("Lỗi: " + task.getException().getMessage()));
        new Thread(task).start();
    }

    /** Hủy phiên OPEN → xóa auction, item về DRAFT */
    private void doCancel(SellerItem item) {
        if (item.auctionId == null) return;
        Task<Void> task = new Task<>() {
            @Override protected Void call() {
                com.bidvault.AUCTION_CORE.Auction auction = auctionRepo.findById(item.auctionId);
                if (auction != null) {
                    auction.cancel();
                    auctionRepo.update(auction);
                }
                return null;
            }
        };
        task.setOnSucceeded(e -> loadData());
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
            task.setOnSucceeded(e -> loadData());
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

    /* ══════════════════════════════════════════
       Thêm item mới (dialog đơn giản)
    ══════════════════════════════════════════ */
    @FXML
    private void onAddItem() {
        // Dialog nhập thông tin item mới
        Dialog<String[]> dialog = new Dialog<>();
        dialog.setTitle("Thêm sản phẩm mới");
        dialog.setHeaderText("Nhập thông tin sản phẩm");

        // Apply dark theme CSS
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/css/add-item-dialog.css").toExternalForm()
        );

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
                        case "Nghệ thuật" -> new com.bidvault.ITEM_HIERACHY.Art(
                                name, startPrice, brandVal);
                        case "Xe" -> new com.bidvault.ITEM_HIERACHY.Vehicle(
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

        // Apply dark theme CSS
        dialog.getDialogPane().getStylesheets().add(
                getClass().getResource("/css/add-item-dialog.css").toExternalForm()
        );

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
            btn.setStyle("-fx-font-size:11px; -fx-padding:3 8;");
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

    /* ── Action button helper ───────────────── */
    private Button actionBtn(String text, String style) {
        Button btn = new Button(text);
        btn.getStyleClass().addAll("action-btn", style);
        btn.setMaxWidth(Double.MAX_VALUE);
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
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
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
}
