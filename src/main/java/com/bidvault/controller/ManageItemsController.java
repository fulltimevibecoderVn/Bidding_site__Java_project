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
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;
import java.util.stream.Collectors;

/**
 * Controller — Seller quản lý sản phẩm đấu giá.
 *
 * Tính năng:
 *  - Hiển thị stats (tổng / live / đã bán / hủy)
 *  - Filter theo trạng thái: ALL | RUNNING | OPEN | FINISHED | DRAFT
 *  - Mỗi card bấm để mở/đóng panel hành động (Sửa / Xem / Dừng / Xóa...)
 *  - Confirm modal (bottom sheet) trước khi thực hiện hành động nguy hiểm
 *  - Đồng hồ realtime
 */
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
    private Runnable pendingAction;   // hành động chờ confirm
    private Timer  clockTimer;

    /* ══════════════════════════════════════════
       SellerItem — model nội bộ
    ══════════════════════════════════════════ */
    public enum ItemStatus { RUNNING, OPEN, FINISHED, CANCELED, DRAFT }

    public static class SellerItem {
        public String id, name, category, priceLabel, baseLabel, subInfo;
        public String timerLabel;
        public double timerRatio;   // 0.0–1.0  (cao = % thời gian đã trôi qua)
        public ItemStatus status;
        public int  bidCount, viewers, watchers;
        public boolean hasWinner;
        public String  winnerName;

        public SellerItem(String id, String name, String cat,
                          String priceLabel, String baseLabel, String subInfo,
                          String timerLabel, double timerRatio,
                          ItemStatus status,
                          int bidCount, int viewers, int watchers,
                          boolean hasWinner, String winnerName) {
            this.id = id; this.name = name; this.category = cat;
            this.priceLabel = priceLabel; this.baseLabel = baseLabel;
            this.subInfo = subInfo; this.timerLabel = timerLabel;
            this.timerRatio = timerRatio; this.status = status;
            this.bidCount = bidCount; this.viewers = viewers;
            this.watchers = watchers; this.hasWinner = hasWinner;
            this.winnerName = winnerName;
        }
    }

    /* ── Stub data ───────────────────────────── */
    private final List<SellerItem> allItems = new ArrayList<>(List.of(
            new SellerItem("SP001","MacBook Pro M3 14\"","elec",
                    "32.500.000đ","Khởi điểm: 25.000.000đ · 47 bid","",
                    "0g 18p",0.82, ItemStatus.RUNNING, 47,3,5,false,null),

            new SellerItem("SP002","Tranh Bình Minh #7","art",
                    "8.200.000đ","Khởi điểm: 5.000.000đ · 23 bid","",
                    "1g 02p",0.62, ItemStatus.RUNNING, 23,7,2,false,null),

            new SellerItem("SP003","Honda Civic RS 2022","veh",
                    "480.000.000đ","Khởi điểm: 450M · 62 bid","",
                    "",0.0, ItemStatus.FINISHED, 62,0,0,true,"buyer_hn"),

            new SellerItem("SP004","Sony Alpha A7 IV","elec",
                    "18.000.000đ","Khởi điểm · Bắt đầu: 15/12 14:00","",
                    "4g 22p",0.35, ItemStatus.OPEN, 0,0,0,false,null),

            new SellerItem("SP005","Đồng hồ Seiko Presage","elec",
                    "9.500.000đ","Chưa thiết lập thời gian","",
                    "",0.0, ItemStatus.DRAFT, 0,0,0,false,null)
    ));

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
        long total    = allItems.size();
        long live     = allItems.stream().filter(i -> i.status == ItemStatus.RUNNING).count();
        long sold     = allItems.stream().filter(i -> i.status == ItemStatus.FINISHED).count();
        long canceled = allItems.stream().filter(i -> i.status == ItemStatus.CANCELED).count();

        lblTotal.setText(String.valueOf(total));
        lblLiveCount.setText(String.valueOf(live));
        lblSoldCount.setText(String.valueOf(sold));
        lblCancelCount.setText(String.valueOf(canceled));

        // doanh thu stub
        long revenue = allItems.stream()
                .filter(i -> i.status == ItemStatus.RUNNING || i.status == ItemStatus.FINISHED)
                .mapToLong(i -> parsePriceStub(i.priceLabel))
                .sum();
        lblRevenue.setText("▲ " + formatShort(revenue));
        lblPending.setText(sold > 0 ? "Chờ thanh toán" : "");
    }

    private long parsePriceStub(String label) {
        // đơn giản: lấy số đầu tiên (triệu đồng)
        try {
            String digits = label.replaceAll("[^0-9.]", "");
            return (long)(Double.parseDouble(digits.split("\\.")[0]));
        } catch (Exception e) { return 0; }
    }

    private String formatShort(long val) {
        if (val >= 1_000) return val / 1_000 + " tỷ";
        return val + " M";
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
                .filter(i -> "ALL".equals(activeFilter) ||
                        i.status.name().equals(activeFilter))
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
       Build one item card
    ══════════════════════════════════════════ */
    private VBox buildCard(SellerItem item) {
        VBox card = new VBox(0);
        card.getStyleClass().add("item-card");

        // ── Top row ──────────────────────────
        HBox topRow = new HBox(9);
        topRow.setAlignment(Pos.TOP_LEFT);

        // Thumbnail placeholder
        StackPane thumb = new StackPane();
        thumb.getStyleClass().add("thumb-box");
        Label catBadge = new Label(catLabel(item.category));
        catBadge.getStyleClass().addAll("cat-badge", catStyle(item.category));
        thumb.getChildren().add(catBadge);
        thumb.setAlignment(Pos.BOTTOM_LEFT);

        // Info column
        VBox info = new VBox(3);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMinWidth(0);

        Label name = new Label(item.name);
        name.getStyleClass().add("item-name");
        name.setMaxWidth(Double.MAX_VALUE);

        Label idLbl = new Label("#" + item.id);
        idLbl.getStyleClass().add("item-id");

        // price row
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

        // Right: status + chevron
        VBox right = new VBox(6);
        right.setAlignment(Pos.TOP_RIGHT);

        Label statusPill = new Label(statusText(item.status));
        statusPill.getStyleClass().addAll("status-pill", statusStyle(item.status));

        Label chevron = new Label("▾");
        chevron.getStyleClass().add("chevron");

        right.getChildren().addAll(statusPill, chevron);
        topRow.getChildren().addAll(thumb, info, right);

        // ── Timer bar (nếu có) ───────────────
        card.getChildren().add(topRow);

        if (!item.timerLabel.isBlank()) {
            VBox timerSection = buildTimerBar(item);
            card.getChildren().add(timerSection);
        }

        // ── Meta row (viewers / bids / watchers) ──
        if (item.status == ItemStatus.RUNNING || item.status == ItemStatus.FINISHED) {
            HBox metaRow = buildMetaRow(item);
            card.getChildren().add(metaRow);
        }

        // ── Expanded action panel (ẩn mặc định) ──
        VBox expSection = buildActionPanel(item, card);
        expSection.setVisible(false);
        expSection.setManaged(false);
        card.getChildren().add(expSection);

        // Toggle expand khi bấm card
        card.setOnMouseClicked(e -> {
            boolean showing = expSection.isVisible();
            expSection.setVisible(!showing);
            expSection.setManaged(!showing);
            chevron.setText(showing ? "▾" : "▴");
        });

        return card;
    }

    /* ── Timer bar ──────────────────────────── */
    private VBox buildTimerBar(SellerItem item) {
        VBox section = new VBox(3);
        section.getStyleClass().add("timer-section");

        HBox top = new HBox();
        top.setAlignment(Pos.CENTER_LEFT);
        String keyText = item.status == ItemStatus.OPEN ? "Bắt đầu sau" : "Kết thúc sau";
        Label key = new Label(keyText);
        key.getStyleClass().add("timer-key");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label val = new Label(item.timerLabel);
        val.getStyleClass().add("timer-val");
        top.getChildren().addAll(key, sp, val);

        // Track + fill
        HBox track = new HBox();
        track.getStyleClass().add("timer-track");
        HBox.setHgrow(track, Priority.ALWAYS);

        HBox fill = new HBox();
        String fillStyle = item.timerRatio > 0.7 ? "tf-red"
                : item.timerRatio > 0.4 ? "tf-amber"
                  : "tf-green";
        fill.getStyleClass().add(fillStyle);
        fill.setMinWidth(0);
        fill.setPrefWidth(340 * item.timerRatio);
        track.getChildren().add(fill);

        section.getChildren().addAll(top, track);
        return section;
    }

    /* ── Meta row ───────────────────────────── */
    private HBox buildMetaRow(SellerItem item) {
        HBox row = new HBox(10);
        row.getStyleClass().add("meta-row");
        row.setAlignment(Pos.CENTER_LEFT);

        if (item.status == ItemStatus.FINISHED && item.hasWinner) {
            Label winner = new Label("✓ Người thắng: " + item.winnerName);
            winner.getStyleClass().add("meta-val-accent");
            Label pay = new Label("• Chờ TT");
            pay.getStyleClass().add("meta-val-warn");
            row.getChildren().addAll(winner, pay);
        } else {
            if (item.viewers > 0) {
                Label v = new Label("👁 " + item.viewers + " xem");
                v.getStyleClass().add("meta-val");
                row.getChildren().add(v);
            }
            if (item.bidCount > 0) {
                Label b = new Label("⟳ " + item.bidCount + " bid");
                b.getStyleClass().add("meta-val");
                row.getChildren().add(b);
            }
            if (item.watchers > 0) {
                Label w = new Label("★ " + item.watchers + " theo dõi");
                w.getStyleClass().add("meta-val");
                row.getChildren().add(w);
            }
        }
        return row;
    }

    /* ── Action panel (expanded) ─────────────── */
    private VBox buildActionPanel(SellerItem item, VBox card) {
        VBox section = new VBox(6);
        section.getStyleClass().add("exp-section");

        switch (item.status) {

            case RUNNING -> {
                HBox row1 = new HBox(6);
                row1.setAlignment(Pos.CENTER_LEFT);
                Button btnView   = actionBtn("Xem phiên",  "ab-view");
                Button btnExtend = actionBtn("Gia hạn",    "ab-extend");
                HBox.setHgrow(btnView,   Priority.ALWAYS);
                HBox.setHgrow(btnExtend, Priority.ALWAYS);
                btnView.setOnAction(e -> navigateTo("/fxml/BiddingRoom.fxml"));
                btnExtend.setOnAction(e -> showModal(
                        "Gia hạn phiên?",
                        "Phiên sẽ được kéo dài thêm 10 phút.",
                        () -> doExtend(item)));
                row1.getChildren().addAll(btnView, btnExtend);

                Button btnStop = actionBtn("Dừng phiên đấu giá", "ab-stop");
                btnStop.setMaxWidth(Double.MAX_VALUE);
                btnStop.setOnAction(e -> showModal(
                        "Dừng phiên đấu giá?",
                        "Phiên sẽ bị hủy. Các bid đã đặt sẽ không có hiệu lực.",
                        () -> doStopItem(item, card)));

                section.getChildren().addAll(row1, btnStop);
            }

            case OPEN -> {
                HBox row1 = new HBox(6);
                row1.setAlignment(Pos.CENTER_LEFT);
                Button btnEdit  = actionBtn("Chỉnh sửa", "ab-edit");
                Button btnCancel = actionBtn("Hủy phiên", "ab-stop");
                HBox.setHgrow(btnEdit,   Priority.ALWAYS);
                HBox.setHgrow(btnCancel, Priority.ALWAYS);
                btnEdit.setOnAction(e -> navigateTo("/fxml/ItemForm.fxml"));
                btnCancel.setOnAction(e -> showModal(
                        "Hủy phiên đấu giá?",
                        "Sản phẩm sẽ trở về trạng thái nháp.",
                        () -> doCancelItem(item, card)));
                row1.getChildren().addAll(btnEdit, btnCancel);
                section.getChildren().add(row1);
            }

            case FINISHED -> {
                HBox row1 = new HBox(6);
                row1.setAlignment(Pos.CENTER_LEFT);
                Button btnResult = actionBtn("Xem kết quả", "ab-view");
                Button btnCreate = actionBtn("Tạo lại",     "ab-create");
                HBox.setHgrow(btnResult, Priority.ALWAYS);
                HBox.setHgrow(btnCreate, Priority.ALWAYS);
                btnResult.setOnAction(e -> navigateTo("/fxml/AuctionResult.fxml"));
                btnCreate.setOnAction(e -> navigateTo("/fxml/ItemForm.fxml"));
                row1.getChildren().addAll(btnResult, btnCreate);
                section.getChildren().add(row1);
            }

            case DRAFT -> {
                HBox row1 = new HBox(6);
                row1.setAlignment(Pos.CENTER_LEFT);
                Button btnEdit   = actionBtn("Hoàn thiện", "ab-edit");
                Button btnDelete = actionBtn("Xóa",        "ab-delete");
                HBox.setHgrow(btnEdit,   Priority.ALWAYS);
                HBox.setHgrow(btnDelete, Priority.ALWAYS);
                btnEdit.setOnAction(e -> navigateTo("/fxml/ItemForm.fxml"));
                btnDelete.setOnAction(e -> showModal(
                        "Xóa sản phẩm?",
                        "Hành động này không thể hoàn tác.",
                        () -> doDeleteItem(item, card)));
                row1.getChildren().addAll(btnEdit, btnDelete);
                section.getChildren().add(row1);
            }

            default -> {}
        }

        return section;
    }

    /* ── Action button helper ───────────────── */
    private Button actionBtn(String text, String style) {
        Button btn = new Button(text);
        btn.getStyleClass().addAll("action-btn", style);
        btn.setMaxWidth(Double.MAX_VALUE);
        return btn;
    }

    /* ══════════════════════════════════════════
       Business actions (stub)
    ══════════════════════════════════════════ */
    private void doExtend(SellerItem item) {
        // TODO: gọi server để gia hạn phiên
        item.timerLabel = "0g 28p"; // cập nhật stub
        renderList();
    }

    private void doStopItem(SellerItem item, VBox card) {
        // TODO: gọi server
        item.status = ItemStatus.CANCELED;
        refreshStats();
        renderList();
    }

    private void doCancelItem(SellerItem item, VBox card) {
        item.status = ItemStatus.DRAFT;
        item.timerLabel = "";
        refreshStats();
        renderList();
    }

    private void doDeleteItem(SellerItem item, VBox card) {
        allItems.remove(item);
        refreshStats();
        renderList();
    }

    /* ══════════════════════════════════════════
       Modal helpers
    ══════════════════════════════════════════ */
    private void showModal(String title, String sub, Runnable onConfirm) {
        lblModalTitle.setText(title);
        lblModalSub.setText(sub);
        pendingAction = onConfirm;
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
    }

    @FXML
    private void onModalConfirm() {
        hideModal();
        if (pendingAction != null) {
            pendingAction.run();
            pendingAction = null;
        }
    }

    @FXML
    private void onModalCancel() { hideModal(); }

    @FXML
    private void onOverlayClick(javafx.scene.input.MouseEvent e) {
        // chỉ đóng khi bấm vào vùng tối bên ngoài sheet
        if (e.getTarget() == modalOverlay) hideModal();
    }

    private void hideModal() {
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
    }

    /* ══════════════════════════════════════════
       Add item
    ══════════════════════════════════════════ */
    @FXML
    private void onAddItem() { navigateTo("/fxml/ItemForm.fxml"); }

    /* ══════════════════════════════════════════
       Navigation
    ══════════════════════════════════════════ */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navDash, navItems, navHistory, navProfile}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavDash()    { setActiveNav(navDash);    navigateTo("/fxml/Dashboard.fxml"); }
    @FXML private void onNavItems()   { setActiveNav(navItems); }
    @FXML private void onNavHistory() { setActiveNav(navHistory); navigateTo("/fxml/SellerHistory.fxml"); }
    @FXML private void onNavProfile() { setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }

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
            case "elec" -> "Điện tử";
            case "art"  -> "Nghệ thuật";
            case "veh"  -> "Xe";
            default     -> "Nháp";
        };
    }
    private String catStyle(String cat) {
        return switch (cat) {
            case "elec" -> "cat-elec";
            case "art"  -> "cat-art";
            case "veh"  -> "cat-veh";
            default     -> "cat-draft";
        };
    }
    private String statusText(ItemStatus s) {
        return switch (s) {
            case RUNNING  -> "● Live";
            case OPEN     -> "Sắp mở";
            case FINISHED -> "Đã bán";
            case CANCELED -> "Đã hủy";
            case DRAFT    -> "Nháp";
        };
    }
    private String statusStyle(ItemStatus s) {
        return switch (s) {
            case RUNNING  -> "sp-run";
            case OPEN     -> "sp-open";
            case FINISHED -> "sp-fin";
            case CANCELED -> "sp-can";
            case DRAFT    -> "sp-dft";
        };
    }
    private String priceLblText(SellerItem item) {
        return switch (item.status) {
            case RUNNING  -> "Hiện tại";
            case OPEN     -> "Khởi điểm";
            case FINISHED -> "Giá bán";
            case CANCELED -> "Giá cuối";
            case DRAFT    -> "Dự kiến";
        };
    }

    public void onClose() {
        if (clockTimer != null) clockTimer.cancel();
    }
}