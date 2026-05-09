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
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Controller cho màn hình danh sách phiên đấu giá.
 *
 * Dữ liệu dùng stub (hardcode) — thay bằng AuctionService sau.
 * Hỗ trợ:  filter theo danh mục  |  sort (mới nhất, sắp kết thúc, giá, bid)
 *           toggle theo dõi (★)   |  badge "Dẫn đầu / Bị vượt"
 */
public class AuctionListController implements DashboardController {

    /* ── FXML ── */
    @FXML private Label  lblClock;
    @FXML private Button tabAll, tabLive, tabWatch, tabElec, tabArt, tabVeh;
    @FXML private Button sortNew, sortEnd, sortPrice, sortBid;
    @FXML private HBox   urgentBanner;
    @FXML private Label  lblUrgent;
    @FXML private VBox   cardContainer;
    @FXML private VBox   emptyState;
    @FXML private VBox   navHome, navAuction, navMine, navProfile;

    /* ── State ── */
    private User   currentUser;
    private String activeFilter = "all";
    private String activeSort   = "new";

    /* ══════════════════════════════════════
       Stub auction data
    ══════════════════════════════════════ */
    private static class AuctionItem {
        String id, name, seller, category, statusStyle, statusLabel;
        String price, bidCount, timerLabel, myBid, myBidStatus;
        double timerRatio;   // 0.0–1.0  (cao = sắp hết)
        boolean watching, hasMyBid;
        int bidCountInt;
        long priceValue;

        AuctionItem(String id, String name, String seller, String cat,
                    String statusStyle, String statusLabel,
                    String price, long priceValue, int bidCnt, String timer,
                    double timerRatio, boolean watching,
                    boolean hasMyBid, String myBid, String myBidStatus) {
            this.id = id; this.name = name; this.seller = seller;
            this.category = cat; this.statusStyle = statusStyle;
            this.statusLabel = statusLabel; this.price = price;
            this.priceValue = priceValue; this.bidCountInt = bidCnt;
            this.bidCount = bidCnt + " lượt đặt giá";
            this.timerLabel = timer; this.timerRatio = timerRatio;
            this.watching = watching; this.hasMyBid = hasMyBid;
            this.myBid = myBid; this.myBidStatus = myBidStatus;
        }
    }

    private final List<AuctionItem> allItems = new ArrayList<>(List.of(
            new AuctionItem("1","MacBook Pro M3 14\"","tech_store_vn","elec",
                    "sp-live","● Live","32.500.000đ",32_500_000,47,"0g 18p",0.82,
                    true, true,"32.500.000đ","lead"),
            new AuctionItem("2","Tranh Bình Minh #7 — Nguyễn Trung","gallery_hcm","art",
                    "sp-live","● Live","8.200.000đ",8_200_000,23,"0g 26p",0.75,
                    false, true,"6.000.000đ","behind"),
            new AuctionItem("3","Honda Civic RS 2022","automart_hn","veh",
                    "sp-open","Mở","450.000.000đ",450_000_000,8,"6g 42p",0.28,
                    false, false,null,null),
            new AuctionItem("4","Sony Alpha A7 IV Body","camera_pro","elec",
                    "sp-live","● Live","22.100.000đ",22_100_000,31,"0g 07p",0.96,
                    false, false,null,null),
            new AuctionItem("5","Đồng hồ Seiko Presage SSA405","luxury_hn","elec",
                    "sp-open","Mở","9.800.000đ",9_800_000,14,"3g 15p",0.45,
                    true, false,null,null),
            new AuctionItem("6","Bình gốm Chu Đậu thế kỷ XV","antique_vn","art",
                    "sp-live","● Live","45.000.000đ",45_000_000,62,"1g 02p",0.63,
                    false, false,null,null)
    ));

    /* ══════════════════════════════════════
       DashboardController
    ══════════════════════════════════════ */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
    }

    /* ══════════════════════════════════════
       initialize()
    ══════════════════════════════════════ */
    @FXML
    public void initialize() {
        updateClock();
        renderList();

        // Đếm phiên sắp kết thúc (< 30 phút = ratio > 0.7)
        long urgent = allItems.stream().filter(a -> a.timerRatio > 0.7).count();
        lblUrgent.setText(urgent + " phiên kết thúc trong 30 phút");
        urgentBanner.setVisible(urgent > 0);
        urgentBanner.setManaged(urgent > 0);
    }

    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /* ══════════════════════════════════════
       Filter
    ══════════════════════════════════════ */
    @FXML
    private void onFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button tb : new Button[]{tabAll, tabLive, tabWatch, tabElec, tabArt, tabVeh}) {
            tb.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabLive)  activeFilter = "live";
        else if (clicked == tabWatch) activeFilter = "watch";
        else if (clicked == tabElec)  activeFilter = "elec";
        else if (clicked == tabArt)   activeFilter = "art";
        else if (clicked == tabVeh)   activeFilter = "veh";
        else                          activeFilter = "all";

        renderList();
    }

    /* ══════════════════════════════════════
       Sort
    ══════════════════════════════════════ */
    @FXML
    private void onSort(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button s : new Button[]{sortNew, sortEnd, sortPrice, sortBid}) {
            s.getStyleClass().remove("sort-on");
        }
        clicked.getStyleClass().add("sort-on");

        if      (clicked == sortEnd)   activeSort = "end";
        else if (clicked == sortPrice) activeSort = "price";
        else if (clicked == sortBid)   activeSort = "bid";
        else                           activeSort = "new";

        renderList();
    }

    /* ══════════════════════════════════════
       Render filtered + sorted list
    ══════════════════════════════════════ */
    private void renderList() {
        List<AuctionItem> filtered = allItems.stream()
                .filter(a -> switch (activeFilter) {
                    case "live"  -> a.statusStyle.contains("live");
                    case "watch" -> a.watching;
                    case "elec"  -> a.category.equals("elec");
                    case "art"   -> a.category.equals("art");
                    case "veh"   -> a.category.equals("veh");
                    default      -> true;
                })
                .sorted(switch (activeSort) {
                    case "end"   -> Comparator.comparingDouble((AuctionItem x) -> -x.timerRatio);
                    case "price" -> Comparator.comparingLong(x -> x.priceValue);
                    case "bid"   -> Comparator.comparingInt((AuctionItem x) -> -x.bidCountInt);
                    default      -> Comparator.comparingInt(x -> Integer.parseInt(x.id));
                })
                .collect(Collectors.toList());

        cardContainer.getChildren().clear();
        boolean empty = filtered.isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);

        for (AuctionItem item : filtered) {
            cardContainer.getChildren().add(buildCard(item));
        }
    }

    /* ══════════════════════════════════════
       Build card VBox
    ══════════════════════════════════════ */
    private VBox buildCard(AuctionItem item) {
        VBox card = new VBox(0);
        card.getStyleClass().add("auction-card");
        if (item.watching) card.getStyleClass().add("auction-card-watching");
        card.setOnMouseClicked(e -> openBiddingRoom(item));

        // ── Top row (thumb + info + right) ──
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

        Label seller = new Label("Người bán: " + item.seller);
        seller.getStyleClass().add("item-seller");

        HBox priceRow = new HBox(5);
        priceRow.setAlignment(Pos.BASELINE_LEFT);
        Label pLbl = new Label("Giá hiện tại");
        pLbl.getStyleClass().add("price-lbl");
        Label pVal = new Label(item.price);
        pVal.getStyleClass().add("price-val");
        priceRow.getChildren().addAll(pLbl, pVal);

        Label bidCnt = new Label(item.bidCount);
        bidCnt.getStyleClass().add("bid-count");

        info.getChildren().addAll(name, seller, priceRow, bidCnt);

        // Right column (watch + status)
        VBox right = new VBox(6);
        right.setAlignment(Pos.TOP_RIGHT);

        Button watchBtn = new Button(item.watching ? "★" : "☆");
        watchBtn.getStyleClass().add(item.watching ? "watch-btn watch-btn-on" : "watch-btn");
        watchBtn.setOnAction(e -> {
            e.consume();
            item.watching = !item.watching;
            if (item.watching) {
                card.getStyleClass().add("auction-card-watching");
                watchBtn.setText("★");
                watchBtn.getStyleClass().add("watch-btn-on");
            } else {
                card.getStyleClass().remove("auction-card-watching");
                watchBtn.setText("☆");
                watchBtn.getStyleClass().remove("watch-btn-on");
            }
        });

        Label statusPill = new Label(item.statusLabel);
        statusPill.getStyleClass().addAll("status-pill", item.statusStyle);

        right.getChildren().addAll(watchBtn, statusPill);

        topRow.getChildren().addAll(thumb, info, right);

        // ── Timer bar ──
        VBox timerSection = new VBox(3);
        timerSection.getStyleClass().add("timer-section");

        HBox timerTop = new HBox();
        timerTop.setAlignment(Pos.CENTER_LEFT);
        Label timerKey = new Label("Kết thúc sau");
        timerKey.getStyleClass().add("timer-key");
        Region timerSpacer = new Region();
        HBox.setHgrow(timerSpacer, Priority.ALWAYS);
        Label timerVal = new Label(item.timerLabel);
        timerVal.getStyleClass().add("timer-val");
        timerTop.getChildren().addAll(timerKey, timerSpacer, timerVal);

        HBox timerTrack = new HBox();
        timerTrack.getStyleClass().add("timer-track");
        HBox.setHgrow(timerTrack, Priority.ALWAYS);

        HBox fill = new HBox();
        fill.getStyleClass().add(item.timerRatio > 0.7 ? "tf-warn" : "tf-safe");
        fill.setMinWidth(0);
        // Will be sized on layout — use percentage via prefWidth binding trick
        fill.setPrefWidth(300 * item.timerRatio); // approximate

        timerTrack.getChildren().add(fill);
        timerSection.getChildren().addAll(timerTop, timerTrack);

        card.getChildren().addAll(topRow, timerSection);

        // ── My bid row (if user has bid) ──
        if (item.hasMyBid) {
            HBox myBidRow = new HBox();
            myBidRow.getStyleClass().add("mybid-row");
            myBidRow.setAlignment(Pos.CENTER_LEFT);

            Label myBidLbl = new Label("Bid của tôi: " + item.myBid);
            myBidLbl.getStyleClass().add("mybid-lbl");
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);

            boolean leading = "lead".equals(item.myBidStatus);
            Label myBidPos = new Label(leading ? "▲ Dẫn đầu" : "▼ Bị vượt");
            myBidPos.getStyleClass().add(leading ? "mybid-lead" : "mybid-behind");

            myBidRow.getChildren().addAll(myBidLbl, sp, myBidPos);
            card.getChildren().add(myBidRow);
        }

        return card;
    }

    /* ── Helper: category label & style ── */
    private String catLabel(String cat) {
        return switch (cat) { case "elec" -> "Điện tử"; case "art" -> "Nghệ thuật"; case "veh" -> "Xe"; default -> cat; };
    }
    private String catStyle(String cat) {
        return switch (cat) { case "elec" -> "cat-elec"; case "art" -> "cat-art"; case "veh" -> "cat-veh"; default -> "cat-elec"; };
    }

    /* ══════════════════════════════════════
       Navigation
    ══════════════════════════════════════ */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) n.getStyleClass().remove("nav-active");
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavHome()    { setActiveNav(navHome);    navigateTo("/fxml/Dashboard.fxml"); }
    @FXML private void onNavAuction() { setActiveNav(navAuction); }
    @FXML private void onNavMine()    { setActiveNav(navMine);    navigateTo("/fxml/MyBids.fxml"); }
    @FXML private void onNavProfile() { setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }

    @FXML private void onSearch()       { /* TODO: open search overlay */ }
    @FXML private void onToggleSort()   { /* TODO: show sort bottom sheet */ }
    @FXML private void onUrgentBanner() { activeFilter = "live"; renderList(); }

    private void openBiddingRoom(AuctionItem item) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/BiddingRoom.fxml"));
            Parent root = loader.load();

            BiddingRoomController controller = loader.getController();

            BiddingRoomController.RoomData data = new BiddingRoomController.RoomData();
            data.auctionId = item.id;
            data.itemName = item.name;
            data.currentPrice = item.priceValue;
            data.startPrice = item.priceValue;
            data.minIncrement = 100000;
            data.bidCount = item.bidCountInt;
            data.viewers = 5;
            data.secondsRemaining = 1800;
            data.state = BiddingRoomController.RoomState.LIVE;
            data.myUsername = currentUser != null ? currentUser.getUsername() : "guest";

            controller.setCurrentUser(currentUser);
            controller.setRoom(data);

            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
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
}