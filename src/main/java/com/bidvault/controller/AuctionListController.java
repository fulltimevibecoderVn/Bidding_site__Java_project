package com.bidvault.controller;

import com.bidvault.domain.user.User;
import com.bidvault.repository.ItemRepository;
import com.bidvault.repository.AuctionRepository;
import com.bidvault.service.AuctionService;
import com.bidvault.networking.ServerClient;
import com.bidvault.dto.Auction;
import com.bidvault.domain.item.ItemCategory;
import com.bidvault.util.UI;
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

/**
 * Controller — Màn hình danh sách đấu giá.
 *
 * <p>Tính năng:
 * <ul>
 *   <li>Tải danh sách phiên đấu giá từ server trên background thread.</li>
 *   <li>Lọc theo danh mục (Điện tử / Nghệ thuật / Xe) và trạng thái (Live / Watch).</li>
 *   <li>Sắp xếp theo mới nhất, kết thúc sớm nhất, giá và số bid.</li>
 *   <li>Tìm kiếm theo tên, người bán, danh mục.</li>
 *   <li>Điều hướng sang màn hình chi tiết sản phẩm (ItemDetail) khi bấm card.</li>
 *   <li>Chủ sản phẩm thấy nút Sửa và Xóa ngay trên card.</li>
 * </ul>
 */
public class AuctionListController implements DashboardController, ShellAware {

    /* ══ FXML ════════════════════════════════════ */

    /** Nhãn đồng hồ hệ thống. */
    @FXML private Label  lblClock;
    /** Tab lọc Tất cả. */
    @FXML private Button tabAll;
    /** Tab lọc Live. */
    @FXML private Button tabLive;
    /** Tab lọc Theo dõi. */
    @FXML private Button tabWatch;
    /** Tab lọc Điện tử. */
    @FXML private Button tabElec;
    /** Tab lọc Nghệ thuật. */
    @FXML private Button tabArt;
    /** Tab lọc Xe. */
    @FXML private Button tabVeh;
    /** Nút sắp xếp Mới nhất. */
    @FXML private Button sortNew;
    /** Nút sắp xếp Kết thúc sớm. */
    @FXML private Button sortEnd;
    /** Nút sắp xếp theo giá. */
    @FXML private Button sortPrice;
    /** Nút sắp xếp theo số bid. */
    @FXML private Button sortBid;
    /** Banner cảnh báo phiên kết thúc sớm. */
    @FXML private HBox   urgentBanner;
    /** Nội dung banner cảnh báo. */
    @FXML private Label  lblUrgent;
    /** VBox chứa danh sách card. */
    @FXML private VBox   cardContainer;
    /** Trạng thái rỗng khi không có phiên. */
    @FXML private VBox   emptyState;
    /** Tab điều hướng Trang chủ. */
    @FXML private VBox   navHome;
    /** Tab điều hướng Đấu giá. */
    @FXML private VBox   navAuction;
    /** Tab điều hướng Của tôi. */
    @FXML private VBox   navMine;
    /** Tab điều hướng Hồ sơ. */
    @FXML private VBox   navProfile;

    /* ══ State ════════════════════════════════════ */

    /** Người dùng hiện tại. */
    private User   currentUser;
    /** Shell điều hướng chứa màn hình này. */
    private MainShellController shell;
    /** Bộ lọc danh mục/trạng thái đang áp dụng. */
    private String activeFilter  = "all";
    /** Tiêu chí sắp xếp hiện tại. */
    private String activeSort    = "new";
    /** Từ khóa tìm kiếm hiện tại (lowercase). */
    private String searchKeyword = "";
    /** Service nghiệp vụ phiên đấu giá. */
    private final AuctionService    auctionService = AuctionService.getInstance();
    /** Client giao tiếp với server. */
    private final ServerClient      serverClient   = ServerClient.getInstance();
    /** Repository truy vấn item. */
    private final ItemRepository    itemRepo       = new ItemRepository();
    /** Repository truy vấn phiên đấu giá. */
    private final AuctionRepository auctionRepo    = new AuctionRepository();

    /* ══ Model nội bộ ════════════════════════════ */

    /**
     * DTO nội bộ ánh xạ từ {@link Auction} để render card.
     */
    private static class AuctionItem {
        /** ID phiên. */
        String id;
        /** Tên sản phẩm. */
        String name;
        /** Tên người bán. */
        String seller;
        /** Danh mục (elec/art/veh/other). */
        String category;
        /** CSS class trạng thái. */
        String statusStyle;
        /** Nhãn trạng thái hiển thị. */
        String statusLabel;
        /** Giá hiện tại định dạng chuỗi. */
        String price;
        /** Giá hiện tại dạng số để sắp xếp. */
        long   priceValue;
        /** Số lượt bid dạng chuỗi kèm đơn vị. */
        String bidCount;
        /** Nhãn thời gian còn lại. */
        String timerLabel;
        /** Từ khóa tìm kiếm mô tả. */
        String description;
        /** Tỷ lệ thời gian đã trôi qua (0.0–1.0). */
        double timerRatio;
        /** Đang theo dõi phiên này hay không. */
        boolean watching;
        /** Người dùng đã đặt bid trong phiên này hay chưa. */
        boolean hasMyBid;
        /** Số tiền bid của người dùng (nếu có). */
        String myBid;
        /** Trạng thái bid của người dùng ("lead"/"behind"). */
        String myBidStatus;
        /** Thời điểm kết thúc phiên. */
        LocalDateTime endTime;
        /** Giá khởi điểm. */
        long startPriceValue;
        /** ID người bán. */
        String sellerId;
        /** ID sản phẩm. */
        String itemId;
        /** Số lượt bid dạng số để sắp xếp. */
        int bidCountInt;

        /**
         * Khởi tạo AuctionItem với các trường cơ bản.
         *
         * @param id          ID phiên
         * @param name        tên sản phẩm
         * @param seller      tên người bán
         * @param cat         danh mục (elec/art/veh/other)
         * @param statusStyle CSS class trạng thái
         * @param statusLabel nhãn trạng thái
         * @param price       giá định dạng chuỗi
         * @param priceValue  giá dạng số
         * @param bidCnt      số lượt bid
         * @param timer       nhãn thời gian còn lại
         * @param timerRatio  tỷ lệ thời gian đã trôi qua
         * @param watching    đang theo dõi hay không
         * @param hasMyBid    có bid của người dùng hay không
         * @param myBid       số tiền bid của người dùng
         * @param myBidStatus trạng thái bid ("lead"/"behind")
         */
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

    /** Danh sách toàn bộ phiên đấu giá tải từ server. */
    private List<AuctionItem> allItems = new ArrayList<>();

    /* ══ DashboardController ════════════════════ */

    /** {@inheritDoc} */
    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
    }

    /** {@inheritDoc} */
    @Override
    public void setShell(MainShellController shell) {
        this.shell = shell;
    }

    /* ══ initialize() ════════════════════════════ */

    /**
     * Khởi tạo controller: cập nhật đồng hồ và tải dữ liệu lần đầu.
     */
    @FXML
    public void initialize() {
        updateClock();
        loadData();
    }

    /**
     * Tải lại danh sách phiên từ server.
     */
    @FXML
    private void onReload() {
        loadData();
    }

    /**
     * Cập nhật nhãn giờ hiện tại.
     */
    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /* ══ Load data ════════════════════════════════ */

    /**
     * Tải danh sách phiên từ server trên background thread,
     * sau đó chuyển đổi sang {@link AuctionItem} và render.
     */
    private void loadData() {
        Task<List<Auction>> task = new Task<>() {
            @Override
            protected List<Auction> call() {
                return serverClient.getAllAuctions();
            }
        };

        task.setOnSucceeded(e -> {
            allItems.clear();
            for (Auction a : task.getValue()) {
                allItems.add(toAuctionItem(a));
            }
            renderList();

            long urgent = allItems.stream().filter(ai -> ai.timerRatio > UI.TIMER_WARN_RATIO).count();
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

    /**
     * Chuyển đổi từ {@link Auction} DTO sang {@link AuctionItem} để render.
     *
     * @param a đối tượng Auction từ server
     * @return AuctionItem tương ứng
     */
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

    /* ══ Filter & Sort ════════════════════════════ */

    /**
     * Xử lý bấm tab lọc danh mục / trạng thái.
     *
     * @param e sự kiện action từ button tab
     */
    @FXML
    private void onFilter(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource();
        for (Button tb : new Button[]{tabAll, tabLive, tabWatch, tabElec, tabArt, tabVeh}) {
            tb.getStyleClass().remove("ftab-on");
        }
        clicked.getStyleClass().add("ftab-on");

        if      (clicked == tabLive)  activeFilter = "live";
        else if (clicked == tabWatch) activeFilter = "all";
        else if (clicked == tabElec)  activeFilter = "elec";
        else if (clicked == tabArt)   activeFilter = "art";
        else if (clicked == tabVeh)   activeFilter = "veh";
        else                          activeFilter = "all";

        renderList();
    }

    /**
     * Xử lý bấm nút sắp xếp.
     *
     * @param e sự kiện action từ button sort
     */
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

    /* ══ Render list ══════════════════════════════ */

    /**
     * Lọc, sắp xếp và render toàn bộ danh sách card phiên đấu giá.
     */
    private void renderList() {
        List<AuctionItem> filtered = allItems.stream()
                .filter(a -> switch (activeFilter) {
                    case "live"  -> a.statusStyle.contains("live");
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

    /* ══ Build card ═══════════════════════════════ */

    /**
     * Xây dựng VBox card cho một phiên đấu giá.
     * Chủ sản phẩm thấy thêm hàng nút Sửa và Xóa.
     *
     * @param item AuctionItem cần hiển thị
     * @return VBox card hoàn chỉnh
     */
    private VBox buildCard(AuctionItem item) {
        VBox card = new VBox(0);
        card.getStyleClass().add("auction-card");
        boolean isOwner = currentUser != null
                && item.sellerId != null
                && item.sellerId.equals(currentUser.getId());

        if (isOwner) {
            card.getStyleClass().add("auction-card-owner");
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

        Label statusPill = new Label(item.statusLabel);
        statusPill.getStyleClass().addAll("status-pill", item.statusStyle);

        right.getChildren().add(statusPill);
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
        fill.getStyleClass().add(item.timerRatio > UI.TIMER_WARN_RATIO ? "tf-warn" : "tf-safe");
        fill.setMinWidth(0);
        fill.setPrefWidth(300 * item.timerRatio);

        timerTrack.getChildren().add(fill);
        timerSection.getChildren().addAll(timerTop, timerTrack);

        card.getChildren().addAll(topRow, timerSection);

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

    /* ══ Helpers nhãn danh mục ════════════════════ */

    /**
     * Trả về nhãn tiếng Việt của danh mục.
     *
     * @param cat mã danh mục (elec/art/veh)
     * @return chuỗi nhãn
     */
    private String catLabel(String cat) {
        return switch (cat) {
            case "elec" -> "Điện tử";
            case "art"  -> "Nghệ thuật";
            case "veh"  -> "Xe";
            default     -> cat;
        };
    }

    /**
     * Trả về CSS class tương ứng với danh mục.
     *
     * @param cat mã danh mục
     * @return CSS class
     */
    private String catStyle(String cat) {
        return switch (cat) {
            case "elec" -> "cat-elec";
            case "art"  -> "cat-art";
            case "veh"  -> "cat-veh";
            default     -> "cat-elec";
        };
    }

    /* ══ Navigation bar ══════════════════════════ */

    /**
     * Đặt tab điều hướng được chọn và xóa active khỏi các tab còn lại.
     *
     * @param active VBox tab được bấm
     */
    private void setActiveNav(VBox active) {
        for (VBox n : new VBox[]{navHome, navAuction, navMine, navProfile}) {
            n.getStyleClass().remove("nav-active");
        }
        active.getStyleClass().add("nav-active");
    }

    /** Điều hướng về Dashboard. */
    @FXML private void onNavHome()    { setActiveNav(navHome);    navigateTo("/fxml/Dashboard.fxml"); }
    /** Đang ở trang này. */
    @FXML private void onNavAuction() { setActiveNav(navAuction); }
    /**
     * Điều hướng đến trang Quản lý sản phẩm (Seller) hoặc Lịch sử bid (Bidder/Admin).
     */
    @FXML private void onNavMine()    {
        setActiveNav(navMine);
        boolean isSeller = currentUser != null
                && currentUser.getRole() == com.bidvault.domain.user.UserRole.SELLER;
        navigateTo(isSeller ? "/fxml/ManageItems.fxml" : "/fxml/MyBids.fxml");
    }
    /** Điều hướng sang hồ sơ cá nhân. */
    @FXML private void onNavProfile() { setActiveNav(navProfile); navigateTo("/fxml/Profile.fxml"); }

    /**
     * Mở hộp thoại tìm kiếm theo tên hoặc danh mục.
     */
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

    /** Placeholder toggle sắp xếp (không dùng hiện tại). */
    @FXML private void onToggleSort() { }
    /** Khi bấm banner khẩn cấp, lọc chỉ hiển thị phiên đang live. */
    @FXML private void onUrgentBanner() { activeFilter = "live"; renderList(); }

    /* ══ Mở chi tiết phiên ═══════════════════════ */

    /**
     * Điều hướng sang màn hình ItemDetail cho phiên được chọn.
     *
     * @param item phiên được bấm
     */
    private void openBiddingRoom(AuctionItem item) {
        openItemDetail(item);
    }

    /**
     * Tải màn hình ItemDetail, điền dữ liệu phiên và lịch sử bid,
     * sau đó hiển thị qua shell hoặc Stage.
     *
     * @param item phiên cần hiển thị chi tiết
     */
    private void openItemDetail(AuctionItem item) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/ItemDetail.fxml"));
            Parent root = loader.load();

            ItemDetailController ctrl = loader.getController();
            ctrl.setCurrentUser(currentUser);
            ctrl.setAuctionId(item.id, item.startPriceValue);

            ItemDetailController.AuctionDetail detail = new ItemDetailController.AuctionDetail();
            detail.id          = item.id;
            detail.name        = item.name;
            detail.sellerName  = item.seller;
            detail.sellerInitials = item.seller != null && item.seller.length() >= 2
                    ? item.seller.substring(0, 2).toUpperCase() : "??";
            detail.category    = item.category.equals("elec") ? "Điện tử"
                                : item.category.equals("art")  ? "Nghệ thuật"
                                : item.category.equals("veh")  ? "Xe" : "Khác";
            detail.description = item.description != null ? item.description : "";
            detail.currentPrice  = item.priceValue;
            detail.startPrice    = item.startPriceValue > 0 ? item.startPriceValue : item.priceValue;
            detail.minIncrement  = UI.DEFAULT_MIN_INCREMENT;
            detail.bidCount      = item.bidCountInt;
            if (item.endTime != null) {
                java.time.Duration rem = java.time.Duration.between(
                        java.time.LocalDateTime.now(), item.endTime);
                detail.secondsRemaining = Math.max(0, rem.toSeconds());
            } else {
                detail.secondsRemaining = UI.DEFAULT_SECONDS_REMAINING;
            }
            detail.state = item.statusStyle.contains("live")
                    ? ItemDetailController.AuctionState.LIVE
                    : ItemDetailController.AuctionState.OPEN;

            // Tải lịch sử bid, sắp xếp theo thời gian để vẽ priceHistory
            java.util.List<com.bidvault.repository.AuctionRepository.BidHistoryEntry> bids =
                    auctionRepo.findBidsByAuction(item.id);
            String myUser = currentUser != null ? currentUser.getUsername() : "";
            java.util.List<com.bidvault.repository.AuctionRepository.BidHistoryEntry> bidsByTime =
                    new java.util.ArrayList<>(bids);
            bidsByTime.sort(java.util.Comparator.comparing(
                    b -> (b.timestamp != null ? b.timestamp : "")));

            for (int i = 0; i < bidsByTime.size(); i++) {
                com.bidvault.repository.AuctionRepository.BidHistoryEntry b = bidsByTime.get(i);
                detail.priceHistory.add(new long[]{i, (long) b.amount});
            }
            for (com.bidvault.repository.AuctionRepository.BidHistoryEntry b : bids) {
                boolean isMine = b.username.equals(myUser);
                detail.bidHistory.add(new ItemDetailController.BidEntry(
                        b.username, b.initials(),
                        b.formatTime(),
                        isMine ? UI.AVATAR_BG_MINE : UI.AVATAR_BG_OTHER,
                        isMine ? UI.AVATAR_FG_MINE : UI.AVATAR_FG_OTHER,
                        (long) b.amount,
                        !detail.bidHistory.isEmpty() ? false : true
                ));
            }
            detail.sellerId = item.sellerId;

            ctrl.setAuction(detail);

            if (shell != null) {
                ctrl.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
            } else {
                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, 390, 844));
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Điều hướng trực tiếp vào BiddingRoom, bỏ qua màn hình ItemDetail.
     * Phương thức dự phòng, không dùng trong luồng chính.
     *
     * @param item phiên cần mở
     */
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
            data.minIncrement     = UI.DEFAULT_MIN_INCREMENT;
            data.bidCount         = item.bidCountInt;
            data.viewers          = 0;
            data.myUsername       = currentUser != null ? currentUser.getUsername() : "";
            data.itemDescription  = item.description != null ? item.description : "";

            if (item.endTime != null) {
                Duration remaining = Duration.between(LocalDateTime.now(), item.endTime);
                data.secondsRemaining = Math.max(0, remaining.toSeconds());
            } else {
                data.secondsRemaining = UI.DEFAULT_SECONDS_REMAINING;
            }
            data.state = item.statusStyle.contains("live")
                    ? BiddingRoomController.RoomState.LIVE
                    : BiddingRoomController.RoomState.OPEN;

            // Tải lịch sử bid, sắp xếp theo thời gian để build priceHistory
            java.util.List<com.bidvault.repository.AuctionRepository.BidHistoryEntry> bids =
                    auctionRepo.findBidsByAuction(item.id);
            String myUser = currentUser != null ? currentUser.getUsername() : "";
            java.util.List<com.bidvault.repository.AuctionRepository.BidHistoryEntry> bidsByTime =
                    new java.util.ArrayList<>(bids);
            bidsByTime.sort(java.util.Comparator.comparing(
                    b -> (b.timestamp != null ? b.timestamp : "")));
            for (int i = 0; i < bidsByTime.size(); i++) {
                data.priceHistory.add(new long[]{i, (long) bidsByTime.get(i).amount});
            }
            for (com.bidvault.repository.AuctionRepository.BidHistoryEntry b : bids) {
                boolean isMine = b.username.equals(myUser);
                data.bidHistory.add(new BiddingRoomController.BidEntry(
                        b.username, b.initials(),
                        isMine ? UI.AVATAR_BG_MINE : UI.AVATAR_BG_OTHER,
                        isMine ? UI.AVATAR_FG_MINE : UI.AVATAR_FG_OTHER,
                        (long) b.amount, b.formatTime(), isMine
                ));
            }
            data.sellerId = item.sellerId;
            controller.setRoom(data);

            if (shell != null) {
                controller.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
            } else {
                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, 390, 844));
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /* ══ Dialog Sửa sản phẩm ════════════════════ */

    /**
     * Hiển thị dialog cho phép chủ sản phẩm sửa tên, giá khởi điểm
     * và thời gian kết thúc phiên.
     *
     * @param item sản phẩm cần chỉnh sửa
     */
    private void showEditDialog(AuctionItem item) {
        javafx.scene.control.Dialog<Object[]> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Sửa sản phẩm");
        dialog.setHeaderText(item.name);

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
        if (item.id != null) {
            grid.add(new javafx.scene.control.Label("Kết thúc lúc:"), 0, row);
            grid.add(endTimeRow, 1, row++);
        }

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setMinWidth(380);

        dialog.setResultConverter(btn -> {
            if (btn != javafx.scene.control.ButtonType.OK) return null;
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
                    com.bidvault.domain.item.Item dbItem = itemRepo.findById(item.itemId);
                    if (dbItem != null) {
                        dbItem.setName(newName);
                        try {
                            double price = Double.parseDouble(newPrice.replaceAll("[^0-9]", ""));
                            dbItem.setStartPrice(price);
                        } catch (NumberFormatException ignored) {}
                        itemRepo.update(dbItem);
                    }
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

    /**
     * Hiển thị dialog xác nhận trước khi xóa sản phẩm và phiên đấu giá liên quan.
     *
     * @param item sản phẩm cần xóa
     */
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

    /* ══ Navigation ════════════════════════════════ */

    /**
     * Điều hướng sang màn hình FXML chỉ định, truyền user và shell nếu cần.
     *
     * @param fxmlPath đường dẫn FXML (bắt đầu bằng "/fxml/")
     */
    private void navigateTo(String fxmlPath) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Parent root = loader.load();
            Object ctrl = loader.getController();
            if (ctrl instanceof DashboardController dc && currentUser != null) {
                dc.setCurrentUser(currentUser);
            }
            if (shell != null) {
                if (ctrl instanceof ShellAware sa) sa.setShell(shell);
                shell.getContentPane().getChildren().setAll(root);
                return;
            }
            Stage stage = (Stage) lblClock.getScene().getWindow();
            stage.setScene(new Scene(root, 390, 844));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }
}
