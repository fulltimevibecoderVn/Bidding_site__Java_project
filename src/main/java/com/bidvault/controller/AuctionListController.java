package com.bidvault.controller;

import com.bidvault.USER_HIERACHY.User;
import com.bidvault.DATA.ItemRepository;
import com.bidvault.DATA.AuctionRepository;
import com.bidvault.service.AuctionService;
import com.bidvault.NETWORKING.ServerClient;
import com.bidvault.model.Auction;
import com.bidvault.ITEM_HIERACHY.ItemCategory;
import javafx.application.Platform;
import javafx.concurrent.Task;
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
import java.time.LocalDateTime;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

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
    private String activeFilter  = "all";
    private String activeSort    = "new";
    private String searchKeyword = "";
    private final AuctionService    auctionService = AuctionService.getInstance();
    private final ServerClient      serverClient   = ServerClient.getInstance();
    private final ItemRepository    itemRepo       = new ItemRepository();
    private final AuctionRepository auctionRepo    = new AuctionRepository();

    /* ── Inner model cho UI ── */
    private static class AuctionItem {
        String id, name, seller, category, statusStyle, statusLabel;
        String price, bidCount, timerLabel, myBid, myBidStatus;
        String description;   // mô tả sản phẩm
        double timerRatio;
        boolean watching, hasMyBid;
        LocalDateTime endTime;
        long startPriceValue;
        String sellerId;
        String itemId;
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

    // Dữ liệu thật từ DB
    private List<AuctionItem> allItems = new ArrayList<>();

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
        loadData();
    }

    @FXML
    private void onReload() {
        loadData();
    }


    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /** Load data từ DB trên background thread, sau đó render */
    private void loadData() {
        Task<List<Auction>> task = new Task<>() {
            @Override
            protected List<Auction> call() {
                // Gọi qua ServerClient: tự động dùng Socket nếu có Server, local nếu không
                return serverClient.getAllAuctions();
            }
        };

        task.setOnSucceeded(e -> {
            allItems.clear();
            for (Auction a : task.getValue()) {
                allItems.add(toAuctionItem(a));
            }
            renderList();

            long urgent = allItems.stream().filter(ai -> ai.timerRatio > 0.7).count();
            lblUrgent.setText(urgent + " phiên kết thúc trong 30 phút");
            urgentBanner.setVisible(urgent > 0);
            urgentBanner.setManaged(urgent > 0);
        });

        task.setOnFailed(e -> {
            System.err.println("[AuctionList] Load failed: " + task.getException().getMessage());
            renderList();
        });

        new Thread(task, "auction-list-load").start();
    }

    /** Chuyển model.Auction DTO → AuctionItem để render */
    private AuctionItem toAuctionItem(Auction a) {
        String cat = "other";
        if (a.getCategory() == ItemCategory.ELECTRONICS) cat = "elec";
        else if (a.getCategory() == ItemCategory.ART)    cat = "art";
        else if (a.getCategory() == ItemCategory.VEHICLE) cat = "veh";

        AuctionItem ai = new AuctionItem(
                a.getId(),
                a.getItemName(),
                a.getSellerName() != null ? a.getSellerName() : "—",
                cat,
                a.getStatusStyle(),
                a.getStatusLabel(),
                a.formatCurrentPrice(),
                (long) a.getCurrentPriceRaw(),
                a.getBidCount(),
                a.formatTimeRemaining(),
                a.getTimeRemainingRatio(),
                false,
                false,
                null,
                null
        );
        ai.endTime = a.getEndTime();
        ai.startPriceValue = (long) a.getStartPrice();
        ai.sellerId = a.getSellerId();
        ai.itemId   = a.getItemId();
        ai.description = a.getItemDescription();
        return ai;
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
                .filter(a -> searchKeyword.isBlank()
                        || a.name.toLowerCase().contains(searchKeyword)
                        || a.seller.toLowerCase().contains(searchKeyword)
                        || a.category.toLowerCase().contains(searchKeyword))
                .sorted(switch (activeSort) {
                    case "end"   -> Comparator.comparingDouble((AuctionItem x) -> -x.timerRatio);
                    case "price" -> Comparator.comparingLong((AuctionItem x) -> x.priceValue);
                    case "bid"   -> Comparator.comparingInt((AuctionItem x) -> -x.bidCountInt);
                    default      -> Comparator.comparingInt(x -> allItems.indexOf(x));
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

        // Seller không được đặt giá cho sản phẩm của chính mình
        boolean isOwner = currentUser != null
                && item.sellerId != null
                && item.sellerId.equals(currentUser.getId());

        if (isOwner) {
            card.getStyleClass().add("auction-card-owner"); // style riêng cho sản phẩm của mình
        }

        card.setOnMouseClicked(e -> {
            openBiddingRoom(item);
        });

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
        fill.setPrefWidth(300 * item.timerRatio);

        timerTrack.getChildren().add(fill);
        timerSection.getChildren().addAll(timerTop, timerTrack);

        card.getChildren().addAll(topRow, timerSection);

        // Nếu user là chủ sản phẩm — hiện nút Edit và Delete
        if (isOwner) {
            HBox ownerRow = new HBox(8);
            ownerRow.getStyleClass().add("owner-action-row");
            ownerRow.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);

            Button btnEdit = new Button("Sửa sản phẩm");
            btnEdit.getStyleClass().add("owner-btn-edit");
            btnEdit.setOnAction(e -> {
                e.consume();
                showEditDialog(item);
            });

            Button btnDel = new Button("Xóa");
            btnDel.getStyleClass().add("owner-btn-del");
            btnDel.setOnAction(e -> {
                e.consume();
                showDeleteConfirm(item);
            });

            ownerRow.getChildren().addAll(btnEdit, btnDel);
            card.getChildren().add(ownerRow);
        }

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

    /* ── Helper ── */
    private String catLabel(String cat) {
        return switch (cat) {
            case "elec" -> "Điện tử";
            case "art"  -> "Nghệ thuật";
            case "veh"  -> "Xe";
            default     -> cat;
        };
    }
    private String catStyle(String cat) {
        return switch (cat) {
            case "elec" -> "cat-elec";
            case "art"  -> "cat-art";
            case "veh"  -> "cat-veh";
            default     -> "cat-elec";
        };
    }

    /* ══════════════════════════════════════
       Navigation
    ══════════════════════════════════════ */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    @FXML private void onNavHome()    { setActiveNav(navHome);    navigateTo("/fxml/Dashboard.fxml"); }
    @FXML private void onNavAuction() { setActiveNav(navAuction); }
    @FXML private void onNavMine()    {
        setActiveNav(navMine);
        // Seller → màn hình quản lý sản phẩm; Bidder/Admin → lịch sử đấu giá
        boolean isSeller = currentUser != null
                && currentUser.getRole() == com.bidvault.USER_HIERACHY.UserRole.SELLER;
        navigateTo(isSeller ? "/fxml/ManageItems.fxml" : "/fxml/MyBids.fxml");
    }
    @FXML private void onNavProfile() { setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }

    @FXML private void onSearch() {
        javafx.scene.control.TextInputDialog dialog =
                new javafx.scene.control.TextInputDialog(searchKeyword);
        dialog.setTitle("Tìm kiếm");
        dialog.setHeaderText(null);
        dialog.setContentText("Tìm theo tên hoặc danh mục:");
        dialog.showAndWait().ifPresent(kw -> {
            searchKeyword = kw.trim().toLowerCase();
            renderList();
        });
    }

    @FXML private void onToggleSort() { /* sort handled by onSort buttons */ }
    @FXML private void onUrgentBanner() { activeFilter = "live"; renderList(); }

    private void openBiddingRoom(AuctionItem item) {
        // Navigate qua ItemDetail trước (xem thông tin sản phẩm + giá)
        // ItemDetail sẽ navigate sang BiddingRoom khi bấm "Đặt giá"
        openItemDetail(item);
    }

    /** Mở màn hình chi tiết sản phẩm (ItemDetail) */
    private void openItemDetail(AuctionItem item) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/ItemDetail.fxml"));
            Parent root = loader.load();

            ItemDetailController ctrl = loader.getController();
            ctrl.setCurrentUser(currentUser);
            // Truyền auctionId để ctrl có thể navigate sang BiddingRoom
            ctrl.setAuctionId(item.id, item.startPriceValue);

            // Xây dựng AuctionDetail từ AuctionItem
            ItemDetailController.AuctionDetail detail = new ItemDetailController.AuctionDetail();
            detail.id          = item.id;
            detail.name        = item.name;
            detail.sellerName  = item.seller;
            detail.sellerInitials = item.seller != null && item.seller.length() >= 2
                    ? item.seller.substring(0, 2).toUpperCase() : "??";
            detail.sellerRating = 4.8;
            detail.category    = item.category.equals("elec") ? "Điện tử"
                                : item.category.equals("art")  ? "Nghệ thuật"
                                : item.category.equals("veh")  ? "Xe" : "Khác";
            detail.description = item.description != null ? item.description : "";
            detail.currentPrice  = item.priceValue;
            detail.startPrice    = item.startPriceValue > 0 ? item.startPriceValue : item.priceValue;
            detail.minIncrement  = 100_000L;
            detail.bidCount      = item.bidCountInt;
            if (item.endTime != null) {
                java.time.Duration rem = java.time.Duration.between(
                        java.time.LocalDateTime.now(), item.endTime);
                detail.secondsRemaining = Math.max(0, rem.toSeconds());
            } else {
                detail.secondsRemaining = 1800;
            }
            detail.state = item.statusStyle.contains("live")
                    ? ItemDetailController.AuctionState.LIVE
                    : ItemDetailController.AuctionState.OPEN;

            // Load bid history từ DB
            java.util.List<com.bidvault.DATA.AuctionRepository.BidHistoryEntry> bids =
                    auctionRepo.findBidsByAuction(item.id);
            String myUser = currentUser != null ? currentUser.getUsername() : "";
            for (com.bidvault.DATA.AuctionRepository.BidHistoryEntry b : bids) {
                boolean isMine = b.username.equals(myUser);
                detail.bidHistory.add(new ItemDetailController.BidEntry(
                        b.username, b.initials(),
                        b.formatTime(),
                        isMine ? "#3B6D1118" : "#0C447C22",
                        isMine ? "#97C459"   : "#85B7EB",
                        (long) b.amount,
                        !detail.bidHistory.isEmpty() ? false : true   // leading = first entry
                ));
            }

            ctrl.setAuction(detail);

            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void openBiddingRoomDirect(AuctionItem item) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/BiddingRoom.fxml"));
            Parent root = loader.load();

            BiddingRoomController controller = loader.getController();
            controller.setCurrentUser(currentUser);

            BiddingRoomController.RoomData data = new BiddingRoomController.RoomData();
            data.auctionId        = item.id;
            data.itemName         = item.name;
            data.currentPrice     = item.priceValue;
            data.startPrice       = item.startPriceValue > 0 ? item.startPriceValue : item.priceValue;
            data.minIncrement     = 100_000;
            data.bidCount         = item.bidCountInt;
            data.viewers          = 5;
            data.myUsername       = currentUser != null ? currentUser.getUsername() : "guest";
            data.itemDescription  = item.description != null ? item.description : "";

            if (item.endTime != null) {
                Duration remaining = Duration.between(LocalDateTime.now(), item.endTime);
                data.secondsRemaining = Math.max(0, remaining.toSeconds());
            } else {
                data.secondsRemaining = 1800;
            }
            data.state = item.statusStyle.contains("live")
                    ? BiddingRoomController.RoomState.LIVE
                    : BiddingRoomController.RoomState.OPEN;

            java.util.List<com.bidvault.DATA.AuctionRepository.BidHistoryEntry> bids =
                    auctionRepo.findBidsByAuction(item.id);
            String myUser = currentUser != null ? currentUser.getUsername() : "";
            for (com.bidvault.DATA.AuctionRepository.BidHistoryEntry b : bids) {
                boolean isMine = b.username.equals(myUser);
                data.bidHistory.add(new BiddingRoomController.BidEntry(
                        b.username, b.initials(),
                        isMine ? "#3B6D1118" : "#0C447C22",
                        isMine ? "#97C459"   : "#85B7EB",
                        (long) b.amount, b.formatTime(), isMine
                ));
            }
            controller.setRoom(data);

            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));

        } catch (Exception e) {
            e.printStackTrace();
        }
    }


    /** Dialog sửa tên, giá sản phẩm và thời gian kết thúc phiên */
    private void showEditDialog(AuctionItem item) {
        javafx.scene.control.Dialog<Object[]> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Sửa sản phẩm");
        dialog.setHeaderText(item.name);

        // Apply dark theme CSS
        try {
            java.net.URL cssUrl = getClass().getResource("/css/add-item-dialog.css");
            if (cssUrl != null) dialog.getDialogPane().getStylesheets().add(cssUrl.toExternalForm());
        } catch (Exception ignored) {}

        dialog.getDialogPane().getButtonTypes().addAll(
                javafx.scene.control.ButtonType.OK,
                javafx.scene.control.ButtonType.CANCEL);

        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(10); grid.setVgap(12);
        grid.setPadding(new javafx.geometry.Insets(16));

        javafx.scene.control.TextField tfName  = new javafx.scene.control.TextField(item.name);
        tfName.setPrefWidth(220);
        javafx.scene.control.TextField tfPrice = new javafx.scene.control.TextField(
                String.valueOf(item.startPriceValue));

        // End time fields
        java.time.LocalDateTime currentEndTime = item.endTime != null
                ? item.endTime : java.time.LocalDateTime.now().plusDays(1);
        javafx.scene.control.DatePicker dpEnd = new javafx.scene.control.DatePicker(
                currentEndTime.toLocalDate());
        javafx.scene.control.TextField tfEndH = new javafx.scene.control.TextField(
                String.format("%02d", currentEndTime.getHour()));
        javafx.scene.control.TextField tfEndM = new javafx.scene.control.TextField(
                String.format("%02d", currentEndTime.getMinute()));
        tfEndH.setPrefWidth(48); tfEndM.setPrefWidth(48);

        javafx.scene.layout.HBox endTimeRow = new javafx.scene.layout.HBox(6,
                dpEnd,
                new javafx.scene.control.Label("lúc"),
                tfEndH,
                new javafx.scene.control.Label(":"),
                tfEndM);
        endTimeRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        int row = 0;
        grid.add(new javafx.scene.control.Label("Tên sản phẩm:"), 0, row);
        grid.add(tfName,  1, row++);
        grid.add(new javafx.scene.control.Label("Giá khởi điểm:"), 0, row);
        grid.add(tfPrice, 1, row++);
        if (item.id != null) {   // Có phiên đấu giá → cho phép chỉnh thời gian
            grid.add(new javafx.scene.control.Label("Kết thúc lúc:"), 0, row);
            grid.add(endTimeRow, 1, row++);
        }

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(380);

        dialog.setResultConverter(btn -> {
            if (btn != javafx.scene.control.ButtonType.OK) return null;
            // [0]=name, [1]=price, [2]=endTime or null
            java.time.LocalDateTime endDT = null;
            if (item.id != null && dpEnd.getValue() != null) {
                try {
                    int h = Integer.parseInt(tfEndH.getText().trim());
                    int m = Integer.parseInt(tfEndM.getText().trim());
                    endDT = java.time.LocalDateTime.of(dpEnd.getValue(), java.time.LocalTime.of(h, m));
                } catch (Exception ignored) {}
            }
            return new Object[]{tfName.getText().trim(), tfPrice.getText().trim(), endDT};
        });

        dialog.showAndWait().ifPresent(result -> {
            String newName  = (String) result[0];
            String newPrice = (String) result[1];
            java.time.LocalDateTime newEndTime = (java.time.LocalDateTime) result[2];

            if (newName == null || newName.isBlank()) return;

            // Validate end time
            if (newEndTime != null && !newEndTime.isAfter(java.time.LocalDateTime.now())) {
                javafx.scene.control.Alert err = new javafx.scene.control.Alert(
                        javafx.scene.control.Alert.AlertType.ERROR,
                        "Thời gian kết thúc phải sau thời điểm hiện tại.",
                        javafx.scene.control.ButtonType.OK);
                err.setHeaderText(null);
                err.showAndWait();
                return;
            }

            final java.time.LocalDateTime finalEndTime = newEndTime;
            javafx.concurrent.Task<Void> task = new javafx.concurrent.Task<>() {
                @Override protected Void call() {
                    // Cập nhật item
                    com.bidvault.ITEM_HIERACHY.Item dbItem = itemRepo.findById(item.itemId);
                    if (dbItem != null) {
                        dbItem.setName(newName);
                        try {
                            double price = Double.parseDouble(newPrice.replaceAll("[^0-9]", ""));
                            dbItem.setStartPrice(price);
                        } catch (NumberFormatException ignored) {}
                        itemRepo.update(dbItem);
                    }
                    // Cập nhật thời gian kết thúc phiên
                    if (finalEndTime != null && item.id != null) {
                        auctionRepo.updateEndTime(item.id, finalEndTime);
                    }
                    return null;
                }
            };
            task.setOnSucceeded(e -> loadData());
            task.setOnFailed(e -> javafx.application.Platform.runLater(() -> {
                javafx.scene.control.Alert err = new javafx.scene.control.Alert(
                        javafx.scene.control.Alert.AlertType.ERROR,
                        "Lỗi: " + (task.getException() != null ? task.getException().getMessage() : ""),
                        javafx.scene.control.ButtonType.OK);
                err.setHeaderText(null);
                err.showAndWait();
            }));
            new Thread(task, "item-edit").start();
        });
    }

    /** Confirm xoa san pham */
    private void showDeleteConfirm(AuctionItem item) {
        String msg = "Xoa \"" + item.name + "\"?"
                + System.lineSeparator()
                + "Hanh dong nay se xoa phien dau gia va toan bo bids.";
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION,
                msg,
                javafx.scene.control.ButtonType.OK,
                javafx.scene.control.ButtonType.CANCEL);
        alert.setHeaderText(null);
        alert.showAndWait().ifPresent(btn -> {
            if (btn == javafx.scene.control.ButtonType.OK) {
                javafx.concurrent.Task<Void> task = new javafx.concurrent.Task<>() {
                    @Override protected Void call() {
                        auctionRepo.delete(item.id);
                        itemRepo.delete(item.itemId);
                        return null;
                    }
                };
                task.setOnSucceeded(e -> loadData());
                new Thread(task, "item-delete").start();
            }
        });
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
