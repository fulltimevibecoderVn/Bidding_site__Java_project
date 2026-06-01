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

public class MyBidsController implements DashboardController, ShellAware {

    public enum BidStatus {

        LEADING,

        LOSING,

        WON,

        LOST,

        PENDING,

        DONE,

        OPEN
    }

    public static class BidRecord {

        public String    id;

        public String    itemName;

        public String    category;

        public String    sellerName;

        public String    thumbIcon;

        public String    monthLabel;

        public String    dateLabel;

        public long      currentPrice;

        public long      myBid;

        public BidStatus status;

        public double    timerRatio;

        public String    timerLabel;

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

    @FXML private Label  lblClock;

    @FXML private Label  lblTotalBids;

    @FXML private Label  lblWonCount;

    @FXML private Label  lblLiveCount;

    @FXML private Label  lblLostCount;

    @FXML private Label  lblTotalSpent;

    @FXML private Button tabAll;

    @FXML private Button tabLive;

    @FXML private Button tabWon;

    @FXML private Button tabLost;

    @FXML private Button tabPending;

    @FXML private VBox   bidContainer;

    @FXML private VBox   emptyState;

    @FXML private VBox   navHome;

    @FXML private VBox   navAuction;

    @FXML private VBox   navMine;

    @FXML private VBox   navProfile;

    @FXML private Button tabMine;

    @FXML private Button tabLeading;

    @FXML private Button tabOutbid;

    @FXML private Button tabWonBtn;

    @FXML private Button tabAllBids;

    @FXML private VBox   tableRows;

    @FXML private VBox   summaryRows;

    @FXML private Label  lblSubtitle;

    @FXML private Label  lblBalance;

    @FXML private Label  lblRevenue;

    @FXML private VBox   balanceCard;

    @FXML private VBox   revenueCard;

    @FXML private javafx.scene.control.TextField txtSearch;

    @FXML private javafx.scene.control.ComboBox<String> cmbSort;

    @FXML private Label  colBidder;

    private User   currentUser;

    private MainShellController shell;

    private String activeFilter = "ALL";

    private String activeSort   = "date";

    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    private final AuctionService    auctionService = AuctionService.getInstance();

    private final AuctionRepository auctionRepo    = new AuctionRepository();

    private List<BidRecord> allBids = new ArrayList<>();

    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        loadData();
    }

    @FXML
    public void initialize() {
        if (lblClock != null) updateClock();
    }

    @FXML private void onReload() { loadData(); }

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

    @FXML private void onSearch() { renderList(); }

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

    private BidStatus mapStatus(com.bidvault.repository.AuctionRepository.BidRecord r) {
        return switch (r.status) {
            case "RUNNING" -> r.isLeading() ? BidStatus.LEADING : BidStatus.LOSING;

            case "FINISHED", "PAID" -> (r.myBid >= r.currentPrice) ? BidStatus.WON : BidStatus.LOST;
            case "CANCELED" -> BidStatus.LOST;
            default -> BidStatus.OPEN;
        };
    }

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
        if (lblClock != null)
            lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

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

    private void renderList() {
        if (tableRows != null) {
            renderDesktopTable();
            return;
        }
        if (bidContainer == null) return;
        renderMobileCards();
    }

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

    private String statusInlineStyle(BidStatus s) {
        return switch (s) {
            case LEADING -> "-fx-background-color: #EAF3DE; -fx-text-fill: #27500A;";
            case LOSING  -> "-fx-background-color: #FCEBEB; -fx-text-fill: #791F1F;";
            case WON, DONE -> "-fx-background-color: #E1F5EE; -fx-text-fill: #085041;";
            case LOST    -> "-fx-background-color: #FCEBEB; -fx-text-fill: #791F1F;";
            default      -> "-fx-background-color: #F1EFE8; -fx-text-fill: #444441;";
        };
    }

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

    @FXML private void onToggleSort() { renderList(); }

    @FXML private void onExplore()    { navigateTo("/fxml/Dashboard.fxml"); }

    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            if (n != null) n.getStyleClass().remove("nav-active");
        }
        if (active != null) active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavHome()    { if (navHome    != null) setActiveNav(navHome);    navigateTo("/fxml/Dashboard.fxml"); }

    @FXML private void onNavAuction() { if (navAuction != null) setActiveNav(navAuction); navigateTo("/fxml/AuctionList.fxml"); }

    @FXML private void onNavMine()    { if (navMine    != null) setActiveNav(navMine); }

    @FXML private void onNavProfile() { if (navProfile != null) setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }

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

    private Stage getStage() {
        try {
            if (lblClock != null && lblClock.getScene() != null) return (Stage) lblClock.getScene().getWindow();
            if (tableRows != null && tableRows.getScene() != null) return (Stage) tableRows.getScene().getWindow();
        } catch (Exception ignored) {}
        return null;
    }

    private void showInfo(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
        a.setHeaderText(null); a.setTitle("BidVault"); a.showAndWait();
    }

    private String formatPrice(long p) { return FMT.format(p) + "đ"; }

    private String formatShort(long p) {
        if (p >= 1_000_000_000L) return String.format("%.1f tỷ", p / 1_000_000_000.0);
        if (p >= 1_000_000L)     return String.format("%.1fM", p / 1_000_000.0);
        return FMT.format(p) + "đ";
    }

    private String priceLblText(BidRecord r) {
        return switch (r.status) {
            case WON, DONE -> "Giá bán";
            case LOST -> "Giá bán cuối";
            default -> "Giá hiện tại";
        };
    }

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
