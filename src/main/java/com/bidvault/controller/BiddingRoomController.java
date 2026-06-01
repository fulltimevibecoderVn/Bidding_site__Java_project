package com.bidvault.controller;

import com.bidvault.controller.MainShellController;

import com.bidvault.domain.user.User;
import com.bidvault.service.AuctionService;
import com.bidvault.networking.ServerClient;
import com.bidvault.networking.Message;
import com.bidvault.networking.MessageType;
import com.bidvault.networking.Response;
import com.bidvault.util.UI;
import java.util.function.Consumer;
import javafx.concurrent.Task;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.text.NumberFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Controller phòng đấu giá realtime (BiddingRoom.fxml).
 *
 * <p><b>Vai trò:</b> Màn hình trung tâm của ứng dụng — nơi diễn ra toàn bộ quá trình đấu giá.
 * Quản lý đồng hồ đếm ngược, giá realtime, biểu đồ giá, leaderboard,
 * live feed bid, anti-snipe, auto-bid và luồng đặt giá qua ServerClient.</p>
 *
 * <p><b>Luồng dữ liệu:</b>
 * <ol>
 *   <li>DashboardBidderController.openBiddingRoom() tạo RoomData từ dto.Auction</li>
 *   <li>setRoom(data) được gọi → đăng ký messageListener với ServerClient → populateUI()</li>
 *   <li>Server push BID_UPDATE → handleServerMessage() → applyBidToUI() cập nhật realtime</li>
 *   <li>User nhấn "Đặt giá" → onConfirmBid() → placeBid() → Task gọi serverClient.placeBidResponse()</li>
 *   <li>Server xác nhận → applyAcceptedBidToUI() đồng bộ UI theo giá server</li>
 * </ol>
 * </p>
 *
 * <p><b>Anti-snipe:</b> Nếu ai đặt giá trong SNIPE_THRESHOLD giây cuối,
 * server tự động gia hạn thêm SNIPE_EXTEND giây (logic nằm trong AuctionService.placeBid()).
 * Controller chỉ hiển thị banner cảnh báo khi sắp chạm ngưỡng.</p>
 *
 * <p><b>Memory leak prevention:</b> messageListener phải được gỡ khỏi ServerClient
 * trong onBack() — nếu không, listener sẽ tiếp tục nhận message sau khi màn hình đã đóng,
 * gây NPE và rò rỉ bộ nhớ.</p>
 */
public class BiddingRoomController implements DashboardController, ShellAware {

    /* ══ Hằng số ════════════════════════════════ */

    /** Ngưỡng thời gian còn lại (giây) để kích hoạt banner anti-snipe.
     *  Khi đồng hồ còn ≤ 120 giây, banner "Cảnh báo anti-snipe" xuất hiện. */
    private static final long SNIPE_THRESHOLD = 120;

    /** Số giây gia hạn phiên khi có bid trong khoảng SNIPE_THRESHOLD cuối.
     *  Server thực hiện gia hạn; controller chỉ reset snipeBannerShown khi cần. */
    private static final long SNIPE_EXTEND    = 180;

    /** Số lượt bid tối đa hiển thị trong live feed.
     *  Khi vượt quá, hàng cũ nhất ở đáy bị xóa để list không vô tận. */
    private static final int  MAX_FEED_ITEMS  = 30;

    /** Số vị trí hiển thị trong bảng xếp hạng người đặt giá (leaderboard).
     *  Chỉ top 4 người có giá cao nhất được hiển thị. */
    private static final int  LEADERBOARD_SIZE = 4;

    /* ══ Model nội bộ ════════════════════════════ */

    /**
     * Trạng thái phòng đấu giá tại thời điểm hiện tại.
     * <ul>
     *   <li>LIVE: Phiên đang chạy, đặt giá được</li>
     *   <li>OPEN: Phiên chưa bắt đầu (giờ mở trong tương lai)</li>
     *   <li>ENDED: Phiên đã kết thúc, không đặt giá nữa</li>
     * </ul>
     */
    public enum RoomState { LIVE, OPEN, ENDED }

    /**
     * Thông tin một lượt đặt giá — dùng để render live feed và leaderboard.
     * Là inner class public static để DashboardBidderController có thể tạo BidEntry
     * khi điền lịch sử bid từ DB vào RoomData.bidHistory.
     */
    public static class BidEntry {
        /** Tên đăng nhập người đặt giá */
        public String username;
        /** Chữ viết tắt 2 ký tự cho avatar (ví dụ: "NA") */
        public String initials;
        /** Màu nền avatar (hex code) — khác nhau cho mine vs other */
        public String avatarBg;
        /** Màu chữ avatar (hex code) */
        public String avatarColor;
        /** Số tiền đặt giá (VND) */
        public long   amount;
        /** Chuỗi thời gian tương đối: "vừa xong", "1p", "5p", v.v. */
        public String timeAgo;
        /** true nếu đây là bid của người dùng hiện tại — để tô highlight khác */
        public boolean isMine;

        public BidEntry(String username, String initials,
                        String avatarBg, String avatarColor,
                        long amount, String timeAgo, boolean isMine) {
            this.username = username; this.initials = initials;
            this.avatarBg = avatarBg; this.avatarColor = avatarColor;
            this.amount = amount; this.timeAgo = timeAgo; this.isMine = isMine;
        }
    }

    /**
     * Dữ liệu đầy đủ của một phòng đấu giá — được truyền vào qua setRoom().
     * Là "Model" của màn hình BiddingRoom, chứa toàn bộ state cần thiết để render UI.
     *
     * <p>Tại sao dùng inner class thay vì dto.Auction trực tiếp?
     * dto.Auction là DTO truyền qua network, không có bidHistory đầy đủ.
     * RoomData là view-model phong phú hơn, được tổng hợp từ nhiều nguồn
     * (dto.Auction + AuctionRepository.findBidsByAuction()).</p>
     */
    public static class RoomData {
        /** ID phiên đấu giá (ví dụ: "AUC-2024-001") */
        public String     auctionId;
        /** Tên sản phẩm đang đấu giá */
        public String     itemName;
        /** Tên người bán */
        public String     sellerName;
        /** ID người bán — dùng để xác định seller ownership */
        public String     sellerId;
        /** Mô tả chi tiết sản phẩm */
        public String     itemDescription = "";
        /** Giá hiện tại cao nhất (VND) */
        public long       currentPrice;
        /** Giá khởi điểm (VND) — không đổi trong suốt phiên */
        public long       startPrice;
        /** Mức tăng tối thiểu mỗi lần đặt giá (VND) */
        public long       minIncrement;
        /** Tổng số lượt đặt giá trong phiên */
        public int        bidCount;
        /** Số người đang xem phiên */
        public int        viewers;
        /** Số giây còn lại đến khi kết thúc phiên */
        public long       secondsRemaining;
        /** Trạng thái hiện tại của phiên */
        public RoomState  state;
        /** Username của người dùng hiện tại — dùng để đánh dấu bid của mình */
        public String     myUsername;
        /** Lịch sử đặt giá theo thứ tự mới nhất trước — dùng cho feed và leaderboard */
        public List<BidEntry>    bidHistory   = new ArrayList<>();
        /** Danh sách điểm lịch sử giá cho biểu đồ: mỗi phần tử là [index, price] */
        public List<long[]>      priceHistory = new ArrayList<>();
        /** true nếu auto-bid đang được bật cho người dùng này */
        public boolean autoBidEnabled = false;
        /** Giá tối đa người dùng chấp nhận trả trong auto-bid */
        public long    autoBidMax     = 0;
        /** Bước tăng giá tự động mỗi lần auto-bid kích hoạt */
        public long    autoBidStep    = 0;
    }

    /* ══ FXML — thanh trên cùng ═════════════════ */

    /** Nhãn đồng hồ hệ thống góc trên (ví dụ: "14:30") */
    @FXML private Label  lblClock;
    /** Tên sản phẩm đang đấu giá (tiêu đề màn hình) */
    @FXML private Label  lblAuctionName;
    /** ID phiên và tên người bán (dưới tiêu đề) */
    @FXML private Label  lblAuctionId;
    /** Badge "LIVE" màu đỏ — ẩn khi phiên không LIVE */
    @FXML private HBox   livePill;

    /* ══ FXML — khối giá chính ══════════════════ */

    /** Giá hiện tại lớn — phần tử nổi bật nhất màn hình */
    @FXML private Label  lblCurrentPrice;
    /** Chênh lệch so với giá khởi điểm (ví dụ: "▲ +7.500.000đ so với khởi điểm") */
    @FXML private Label  lblPriceChange;
    /** Thông tin khởi điểm + tổng số bid */
    @FXML private Label  lblPriceBase;

    /* ══ FXML — thống kê phiên ══════════════════ */

    /** Đồng hồ đếm ngược dạng HH:MM:SS */
    @FXML private Label  lblTimer;
    /** Tổng số lượt đặt giá trong phiên */
    @FXML private Label  lblBidCount;
    /** Số người đang xem phiên */
    @FXML private Label  lblViewers;

    /* ══ FXML — biểu đồ giá ════════════════════ */

    /** Biểu đồ đường thể hiện lịch sử giá theo thời gian */
    @FXML private LineChart<String, Number> priceChart;
    /** Trục X (thời gian / index bid) */
    @FXML private CategoryAxis xAxis;
    /** Trục Y (giá VND) — được format theo K/M/tỷ */
    @FXML private NumberAxis   yAxis;
    /** Nút lọc biểu đồ: toàn bộ lịch sử */
    @FXML private Button rangeAll;
    /** Nút lọc biểu đồ: 1 giờ gần nhất */
    @FXML private Button range1h;
    /** Nút lọc biểu đồ: 30 phút gần nhất */
    @FXML private Button range30m;
    /** Badge hiển thị số người đang xem (góc biểu đồ) */
    @FXML private Label  lblViewersBadge;

    /* ══ FXML — leaderboard ════════════════════ */

    /** GridPane 2 cột chứa các card leaderboard — top 4 người đặt giá cao nhất */
    @FXML private GridPane leaderGrid;

    /* ══ FXML — anti-snipe và thanh hành động ══ */

    /** Banner cảnh báo anti-snipe — xuất hiện khi còn ≤ SNIPE_THRESHOLD giây */
    @FXML private HBox  snipeBanner;
    /** Thanh hành động của Bidder (nút Đặt giá, Auto-bid) */
    @FXML private HBox   bidBar;
    /** Thanh hành động của Seller (nút Kết thúc, Hủy phiên) */
    @FXML private HBox   sellerBar;
    /** Nút kết thúc phiên — chỉ dành cho Seller/Admin */
    @FXML private Button btnEndAuction;
    /** Nút hủy phiên — chỉ dành cho Seller/Admin */
    @FXML private Button btnCancelAuction;
    /** Nội dung cảnh báo anti-snipe */
    @FXML private Label lblSnipeMsg;

    /* ══ FXML — panel thông tin phiên (desktop) ═ */

    /** Chấm live động bên cạnh badge LIVE */
    @FXML private Label  liveDot;
    /** Nhãn danh mục sản phẩm (Điện tử / Nghệ thuật / Xe) */
    @FXML private Label  lblCategoryBadge;
    /** Panel thông tin dành cho Bidder */
    @FXML private VBox   bidderPanel;
    /** Panel thông tin dành cho Seller */
    @FXML private VBox   sellerPanel;
    /** Panel cấu hình auto-bid */
    @FXML private VBox   autoBidConfig;
    /** Nhãn lỗi đặt giá — ẩn khi không có lỗi */
    @FXML private Label  lblBidError;
    /** Gợi ý giá tối thiểu (ví dụ: "Tối thiểu: 33.000.000đ") */
    @FXML private Label  lblMinBid;
    /** VBox chứa danh sách leaderboard dạng list */
    @FXML private VBox   leaderList;
    /** Tên người bán trong panel thông tin phiên */
    @FXML private Label  lblSeller;
    /** Danh mục sản phẩm trong panel thông tin phiên */
    @FXML private Label  lblCategory;
    /** Giá khởi điểm trong panel thông tin phiên */
    @FXML private Label  lblStartPrice;
    /** Thời gian còn lại trong panel thông tin phiên */
    @FXML private Label  lblEndTime;

    /* ══ FXML — live feed ══════════════════════ */

    /** VBox chứa các hàng live feed — mỗi hàng là 1 bid vừa xảy ra */
    @FXML private VBox  feedList;
    /** Nhãn tổng số bid (ví dụ: "47 bid") */
    @FXML private Label lblFeedCount;

    /* ══ FXML — mô tả sản phẩm ════════════════ */

    /** Text mô tả chi tiết sản phẩm */
    @FXML private Label  lblItemDescription;
    /** VBox chứa mô tả — có thể thu gọn/mở rộng */
    @FXML private VBox   descContentBox;
    /** Nút "Xem thêm" / "Thu gọn" toggle mô tả */
    @FXML private Button btnToggleDesc;

    /* ══ FXML — thanh đặt giá phía dưới ═══════ */

    /** Nút bật/tắt auto-bid */
    @FXML private Button  btnAutoBid;
    /** Nút mở overlay đặt giá */
    @FXML private Button  btnPlaceBid;
    /** Hiển thị giá tối thiểu trong thanh đặt giá */
    @FXML private Label   lblBidVal;
    /** Gợi ý giá tối thiểu trong thanh dưới */
    @FXML private Label   lblMinHint;

    /* ══ FXML — overlay sheet đặt giá ═════════ */

    /** Overlay bán trong (backdrop) chứa sheet đặt giá — click ngoài để đóng */
    @FXML private StackPane bidSheetOverlay;
    /** Tiêu đề sheet đặt giá */
    @FXML private Label     lblSheetTitle;
    /** Thông tin giá hiện tại và tối thiểu trong sheet */
    @FXML private Label     lblSheetInfo;
    /** Thông báo lỗi trong sheet đặt giá */
    @FXML private Label     lblBidErr;
    /** Ô nhập số tiền đặt giá */
    @FXML private TextField txtBid;
    /** Nút quick-bid mức 1 (giá tối thiểu) */
    @FXML private Button    qb1;
    /** Nút quick-bid mức 2 (tối thiểu + 2 bước) */
    @FXML private Button    qb2;
    /** Nút quick-bid mức 3 (tối thiểu + 5 bước) */
    @FXML private Button    qb3;

    /* ══ FXML — overlay sheet auto-bid ════════ */

    /** Overlay backdrop của sheet cấu hình auto-bid */
    @FXML private StackPane autoBidOverlay;
    /** Ô nhập giá tối đa chấp nhận trả trong auto-bid */
    @FXML private TextField txtMaxBid;
    /** Ô nhập bước tăng giá tự động */
    @FXML private TextField txtIncrement;
    /** Thông báo lỗi trong sheet auto-bid */
    @FXML private Label     lblAutoErr;

    /* ══ State ════════════════════════════════════ */

    /** Người dùng đang đăng nhập — dùng để xác định quyền và highlight bid của mình */
    private User     currentUser;

    /** Tham chiếu đến shell để điều hướng về Dashboard khi nhấn Back */
    private MainShellController shell;

    /** Dữ liệu phòng đấu giá hiện tại — nguồn gốc của mọi render trong màn hình này */
    private RoomData room;

    /** Service nghiệp vụ đấu giá (kết thúc/hủy phiên) */
    private final AuctionService auctionService = AuctionService.getInstance();

    /** Proxy mạng — gửi request đặt giá, nhận push message từ server */
    private final ServerClient   serverClient   = ServerClient.getInstance();

    /**
     * Consumer nhận tin push từ ServerClient mỗi khi có sự kiện.
     * Lưu reference để có thể gỡ (removeMessageListener) khi rời màn hình.
     * Nếu không lưu và gỡ, listener sẽ còn sống ngay cả khi controller đã bị GC,
     * gây memory leak và NullPointerException khi cố truy cập room/currentUser.
     */
    private Consumer<Message> messageListener;

    /**
     * Timeline JavaFX đếm ngược thời gian — chạy trên JavaFX Application Thread.
     * Dùng Timeline thay vì Thread/Timer để có thể update UI trực tiếp mà không cần
     * Platform.runLater() cho mỗi tick nhỏ (nhưng vẫn cần cho một số update cụ thể).
     */
    private Timeline countdownTimer;

    /** Flag: banner anti-snipe đã được hiển thị chưa trong lần đếm ngược hiện tại */
    private boolean  snipeBannerShown = false;

    /** Index tăng dần cho mỗi điểm trên biểu đồ — trục X của LineChart */
    private long     chartPointIndex  = 0;

    /** Formatter số theo chuẩn Việt Nam: 32.500.000 (dùng dấu chấm ngăn cách) */
    private static final NumberFormat FMT = NumberFormat.getInstance(new Locale("vi", "VN"));

    /* ══ DashboardController ════════════════════ */

    /**
     * {@inheritDoc}
     * Lưu user reference — setRoom() sẽ dùng để gán myUsername và xác định quyền.
     */
    @Override
    public void setCurrentUser(User user) { this.currentUser = user; }

    /**
     * {@inheritDoc}
     * Lưu shell reference — onBack() sẽ gọi shell.loadScreen("/fxml/Dashboard.fxml").
     */
    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    /**
     * Nhận dữ liệu phòng đấu giá từ màn hình trước và khởi động render UI.
     *
     * <p><b>Thứ tự quan trọng:</b>
     * <ol>
     *   <li>Lưu data vào this.room</li>
     *   <li>Tạo messageListener (lambda gọi handleServerMessage)</li>
     *   <li>Đăng ký với ServerClient để nhận push BID_UPDATE</li>
     *   <li>Gọi Platform.runLater(populateUI) để render trên JavaFX thread</li>
     * </ol>
     * </p>
     *
     * <p>Tại sao đăng ký listener tại đây thay vì initialize()?
     * Vì tại initialize() chưa có room.auctionId để lọc message.
     * handleServerMessage() kiểm tra updatedAuction.getAuctionId().equals(room.auctionId)
     * để chỉ xử lý message của phiên này, bỏ qua phiên khác.</p>
     *
     * @param data RoomData được tạo bởi DashboardBidderController.openBiddingRoom()
     */
    public void setRoom(RoomData data) {
        this.room = data; // Lưu model vào field — tất cả phương thức render dùng this.room

        System.out.println("[BiddingRoom] setRoom — auctionId=" + data.auctionId
                + " currentUser=" + (currentUser != null ? currentUser.getId() : "NULL"));

        // Tạo Consumer<Message> bằng method reference — gọn hơn lambda và cho phép removeMessageListener sau
        messageListener = this::handleServerMessage;
        // Đăng ký vào danh sách CopyOnWriteArrayList trong ServerClient
        serverClient.addMessageListener(messageListener);

        // populateUI() phải chạy trên JavaFX Application Thread vì nó cập nhật UI
        Platform.runLater(this::populateUI);
    }

    /**
     * Xử lý tin push nhận từ server — cập nhật UI khi có bid mới hoặc trạng thái thay đổi.
     *
     * <p><b>Lọc theo auctionId:</b> ServerClient broadcast tất cả message đến mọi listener.
     * Phòng có thể đang xem phiên A nhưng nhận message của phiên B — phải check
     * updatedAuction.getAuctionId().equals(room.auctionId) để bỏ qua.</p>
     *
     * <p><b>Phân loại bid:</b> isMyBid = true khi senderId khớp với ID hoặc username
     * của currentUser. Bid của mình đã được xử lý bởi applyAcceptedBidToUI() sau khi
     * server confirm — nếu xử lý lại ở đây sẽ hiện trùng trong feed.</p>
     *
     * <p><b>Thread safety:</b> Phương thức này chạy trên luồng ServerClient push-listener.
     * Mọi thao tác UI phải được bọc trong Platform.runLater().</p>
     *
     * @param msg Message push từ server (BID_UPDATE hoặc AUCTION_STATUS_CHANGE)
     */
    private void handleServerMessage(Message msg) {
        if (msg.getType() == MessageType.BID_UPDATE) {
            // Payload của BID_UPDATE là dto.Auction chứa giá mới nhất
            if (msg.getPayload() instanceof com.bidvault.dto.Auction updatedAuction) {
                // Lọc: bỏ qua nếu message không thuộc phiên đang xem
                if (!updatedAuction.getAuctionId().equals(room.auctionId)) return;

                long newPrice = (long) updatedAuction.getCurrentPriceRaw(); // Giá mới từ server
                String bidderId = msg.getSenderId(); // ID hoặc username người vừa đặt giá

                // Kiểm tra bid có phải của mình không (để tránh render trùng)
                boolean isMyBid = currentUser != null
                        && (currentUser.getId().equals(bidderId)
                        || currentUser.getUsername().equals(bidderId));

                // Tên hiển thị trong feed — dùng senderId làm tên nếu không resolve được
                String bidderName = msg.getSenderId() != null ? msg.getSenderId() : "Bidder";
                Platform.runLater(() -> {
                    room.currentPrice = newPrice; // Cập nhật giá trong model
                    if (!isMyBid) {
                        // Lấy 2 ký tự đầu làm initials cho avatar
                        String init = bidderName.substring(0, Math.min(2, bidderName.length())).toUpperCase();
                        BidEntry entry = new BidEntry(
                                bidderName, init, UI.AVATAR_BG_OTHER, UI.AVATAR_FG_OTHER,
                                newPrice, "vừa xong", false); // isMine=false vì không phải mình
                        applyBidToUI(newPrice, entry); // Cập nhật giá, feed, leaderboard, biểu đồ
                        // Push thông báo vào NOTIF_LIST — xuất hiện ở bell icon shell
                        MainShellController.pushNotification(
                                bidderName + " vừa đặt " + String.format("%,.0f₫", (double) newPrice)
                                        + " trong phiên [" + room.itemName + "]");
                    }
                    System.out.println("[BiddingRoom] Realtime: " + bidderName + " đặt " + newPrice);
                });
            }
        } else if (msg.getType() == MessageType.AUCTION_STATUS_CHANGE) {
            // Phiên thay đổi trạng thái (kết thúc, hủy, v.v.) — có thể update room.state
            Platform.runLater(() -> {
                System.out.println("[BiddingRoom] Trạng thái phiên thay đổi: " + msg.getPayload());
            });
        }
    }

    /* ══ initialize() ════════════════════════════ */

    /**
     * Được JavaFX gọi sau khi inject tất cả @FXML fields.
     * Khởi động đồng hồ hệ thống và cấu hình biểu đồ giá.
     * Dữ liệu phòng chưa có ở bước này — setRoom() sẽ gọi populateUI() sau.
     */
    @FXML
    public void initialize() {
        updateClock();  // Hiển thị giờ ngay lập tức
        setupChart();   // Cấu hình trục Y với formatter K/M/tỷ
    }

    /**
     * Reload: vẽ lại toàn bộ UI từ dữ liệu room hiện tại.
     * Hữu ích khi muốn refresh sau một thao tác mà không cần đi về Dashboard.
     */
    @FXML
    private void onReload() {
        if (room != null) Platform.runLater(this::populateUI); // Phải trên JavaFX thread vì update UI
    }

    /* ── Đồng hồ hệ thống ──────────────────────── */

    /** Cập nhật nhãn giờ hệ thống dạng "H:mm" (không padding giờ đơn) */
    private void updateClock() {
        lblClock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm")));
    }

    /* ══ Dữ liệu stub (dùng để test UI offline) ══════════════════════ */

    /**
     * Điền dữ liệu giả vào room để test giao diện mà không cần server hoặc DB.
     * Được gọi thủ công trong IDE khi cần kiểm tra layout. Không dùng trong production.
     */
    private void loadStubData() {
        RoomData d = new RoomData();
        d.auctionId     = "AUC-2024-001";
        d.itemName      = "MacBook Pro M3 14\" 512GB";
        d.sellerName    = "tech_store_vn";
        // Mô tả dài để test wrap text và toggle "Xem thêm"
        d.itemDescription = "MacBook Pro 14\" chip M3, RAM 16GB, SSD 512GB màu Space Black. "
                + "Mua tháng 3/2024, còn bảo hành Apple Care đến 3/2026. "
                + "Máy 99%, không trầy xước, đầy đủ phụ kiện gốc.";
        d.currentPrice  = 32_500_000L;
        d.startPrice    = 25_000_000L;
        d.minIncrement  = 500_000L;  // Tối thiểu 500K mỗi lần đặt thêm
        d.bidCount      = 47;
        d.viewers       = 12;
        d.secondsRemaining = 1122L;  // ~18 phút 42 giây
        d.state         = RoomState.LIVE;
        d.myUsername    = currentUser != null ? currentUser.getUsername() : "nguyen_a";

        // Tạo 15 điểm lịch sử giá để test biểu đồ
        long[] pts = {25, 25, 26, 26, 27, 28, 28, 29, 29, 30, 31, 31, 32, 32, 33};
        for (long p : pts) {
            d.priceHistory.add(new long[]{chartPointIndex++, p * 1_000_000L}); // Đơn vị triệu đồng
        }

        room = d;
        populateUI(); // Render ngay với dữ liệu stub
    }

    /* ══ Render toàn bộ UI từ room ══════════════════════════════════ */

    /**
     * Điền tất cả thành phần UI từ dữ liệu room.
     * Được gọi sau setRoom() và mỗi khi cần refresh toàn bộ màn hình.
     *
     * <p><b>Thứ tự render:</b>
     * <ol>
     *   <li>Header: tên phiên, ID, người bán</li>
     *   <li>Khối giá: refreshPriceHero()</li>
     *   <li>Thống kê: số bid, người xem, badge</li>
     *   <li>Info panel: seller, category, startPrice, thời gian</li>
     *   <li>Đồng hồ: startCountdown()</li>
     *   <li>Biểu đồ: renderChart()</li>
     *   <li>Leaderboard: renderLeaderboard()</li>
     *   <li>Feed: thêm từng BidEntry vào feedList</li>
     *   <li>Mô tả: lblItemDescription</li>
     *   <li>Hint giá tối thiểu: refreshMinHint()</li>
     *   <li>State UI: ẩn/hiện bidBar vs sellerBar, enable/disable nút</li>
     * </ol>
     * </p>
     */
    private void populateUI() {
        if (room == null) return; // Guard: không có dữ liệu thì không render

        // Header: tên phiên và ID/seller
        lblAuctionName.setText(room.itemName);
        lblAuctionId.setText("#" + room.auctionId + " · " + room.sellerName);

        // Khối giá lớn: giá hiện tại + chênh lệch
        refreshPriceHero();

        // Thống kê: số bid và số người xem
        lblBidCount.setText(String.valueOf(room.bidCount));
        lblViewers.setText(String.valueOf(room.viewers));
        lblViewersBadge.setText("● " + room.viewers + " người xem"); // Badge trên biểu đồ

        // Info panel bên phải (null-safe vì có thể không có trong layout mobile)
        if (lblSeller != null) lblSeller.setText(room.sellerName != null && !room.sellerName.isBlank() ? room.sellerName : "-");
        if (lblCategory != null) lblCategory.setText(resolveCategoryLabel()); // Truy vấn DB để lấy category
        if (lblStartPrice != null) lblStartPrice.setText(formatPrice(room.startPrice));
        // Hiển thị "Còn X giờ Y phút" nếu còn thời gian, "Đã kết thúc" nếu không
        if (lblEndTime != null) lblEndTime.setText(room.secondsRemaining > 0 ? "Còn " + formatDuration(room.secondsRemaining) : "Đã kết thúc");

        // Đồng hồ đếm ngược: dừng timer cũ (nếu có) rồi tạo mới
        startCountdown(room.secondsRemaining);

        // Biểu đồ giá: vẽ toàn bộ lịch sử từ priceHistory
        renderChart(room.priceHistory);

        // Leaderboard: top 4 người đặt giá cao nhất
        renderLeaderboard();

        // Feed: thêm toàn bộ lịch sử bid vào feedList (isNew=false vì là dữ liệu cũ)
        room.bidHistory.forEach(b -> addFeedItem(b, false));
        lblFeedCount.setText(room.bidCount + " bid"); // Cập nhật counter

        // Mô tả sản phẩm — dùng text mặc định nếu trống
        if (lblItemDescription != null) {
            String desc = (room.itemDescription != null && !room.itemDescription.isBlank())
                    ? room.itemDescription : "Chưa có mô tả sản phẩm.";
            lblItemDescription.setText(desc);
        }

        refreshMinHint(); // Cập nhật gợi ý giá tối thiểu và các nút quick-bid
        applyStateUI();   // Ẩn/hiện bidBar vs sellerBar, enable/disable nút theo role và state
    }

    /**
     * Truy vấn DB để lấy nhãn danh mục sản phẩm của phiên đang xem.
     * Chuỗi hai bước: Auction → Item.category.
     *
     * <p>Tại sao không lưu category trong RoomData?
     * dto.Auction không có field category trực tiếp — phải resolve qua ItemRepository.
     * Truy vấn này nhẹ (tìm theo PK) và xảy ra một lần khi load màn hình.</p>
     *
     * @return "Điện tử", "Nghệ thuật", "Xe", hoặc "-" nếu không tìm được
     */
    private String resolveCategoryLabel() {
        if (room == null || room.auctionId == null) return "-";
        try {
            // Bước 1: Lấy Auction domain object từ DB (không phải dto.Auction)
            var auction = new com.bidvault.repository.AuctionRepository().findById(room.auctionId);
            if (auction == null) return "-";
            // Bước 2: Lấy Item để đọc category
            var item = new com.bidvault.repository.ItemRepository().findById(auction.getItemId());
            if (item == null || item.getCategory() == null) return "-";
            // Bước 3: Map ItemCategory enum sang chuỗi tiếng Việt
            return switch (item.getCategory()) {
                case ELECTRONICS -> "Điện tử";
                case ART -> "Nghệ thuật";
                case VEHICLE -> "Xe";
                default -> "Khác";
            };
        } catch (Exception ignored) {
            return "-"; // Không crash UI nếu DB lỗi
        }
    }

    /**
     * Chuyển số giây thành chuỗi thân thiện: "2g 5p" hoặc "18p".
     *
     * @param seconds số giây cần format
     * @return chuỗi dạng "Xg Yp" nếu ≥ 1 giờ, "Yp" nếu < 1 giờ
     */
    private String formatDuration(long seconds) {
        long h = seconds / 3600;          // Số giờ nguyên
        long m = (seconds % 3600) / 60;  // Số phút còn lại
        return h > 0 ? h + "g " + m + "p" : m + "p"; // "2g 5p" hoặc "18p"
    }

    /* ── Khối giá chính ─────────────────────────── */

    /**
     * Cập nhật khối giá chính: giá hiện tại lớn, mức chênh lệch, và thông tin khởi điểm.
     * Được gọi mỗi khi có bid mới (từ mình hoặc người khác).
     */
    private void refreshPriceHero() {
        lblCurrentPrice.setText(formatPrice(room.currentPrice)); // Giá lớn ở giữa
        long delta = room.currentPrice - room.startPrice;        // Chênh lệch so với khởi điểm
        lblPriceChange.setText("▲ +" + formatPrice(delta) + " so với khởi điểm"); // Mũi tên lên
        lblPriceBase.setText("Khởi điểm: " + formatPrice(room.startPrice)
                + " · " + room.bidCount + " lượt bid"); // Tóm tắt ở dòng nhỏ
    }

    /**
     * Cập nhật gợi ý giá tối thiểu và các nút quick-bid theo giá hiện tại.
     * Được gọi sau mỗi bid thành công để reflect giá mới.
     */
    private void refreshMinHint() {
        long minBid = room.currentPrice + room.minIncrement; // Giá tối thiểu = hiện tại + increment
        lblMinHint.setText("≥ " + formatShort(minBid));     // "≥ 33M" ở thanh dưới
        lblBidVal.setText(formatShort(minBid));              // Giá gợi ý điền sẵn
        updateQuickButtons();                                // Cập nhật 3 nút quick-bid
    }

    /**
     * Ẩn/hiện và enable/disable các thành phần UI theo vai trò (bidder/seller) và trạng thái phiên.
     *
     * <p><b>Logic phân quyền:</b>
     * <ul>
     *   <li>isSeller = true nếu user có role SELLER hoặc là chủ phiên (sellerId khớp userId)</li>
     *   <li>Seller thấy sellerBar (Kết thúc/Hủy), Bidder thấy bidBar (Đặt giá/Auto-bid)</li>
     * </ul>
     * </p>
     *
     * <p><b>State ENDED:</b> Tất cả nút bị disable, giá đổi style sang "ended" màu xám.</p>
     */
    private void applyStateUI() {
        // Xác định có phải chủ phiên không bằng cách so sánh sellerId với user.getId()
        boolean isAuctionOwner = currentUser != null && room != null
                && room.sellerId != null
                && room.sellerId.equals(currentUser.getId());
        // isSeller = có role SELLER hoặc là chủ phiên này (Admin cũng có thể kết thúc phiên)
        boolean isSeller = (currentUser != null
                && currentUser.getRole() == com.bidvault.domain.user.UserRole.SELLER)
                || isAuctionOwner;

        if (isSeller) {
            // Ẩn thanh đặt giá (Bidder), hiện thanh Seller
            if (bidBar    != null) { bidBar.setVisible(false);    bidBar.setManaged(false); }
            if (sellerBar != null) { sellerBar.setVisible(true);  sellerBar.setManaged(true); }
            boolean notLive = room.state != RoomState.LIVE; // Chỉ cho phép khi phiên LIVE
            if (btnEndAuction    != null) btnEndAuction.setDisable(notLive);
            if (btnCancelAuction != null) btnCancelAuction.setDisable(notLive);
        } else {
            // Ẩn thanh Seller, hiện thanh Bidder
            if (bidBar    != null) { bidBar.setVisible(true);     bidBar.setManaged(true); }
            if (sellerBar != null) { sellerBar.setVisible(false); sellerBar.setManaged(false); }
        }

        // Cập nhật nút và badge LIVE theo trạng thái phiên
        switch (room.state) {
            case LIVE -> {
                btnPlaceBid.setDisable(isSeller);       // Seller không đặt giá trong phiên của mình
                btnPlaceBid.setText(isSeller ? "Đang chạy" : "Đặt giá");
                livePill.setVisible(true);              // Badge LIVE đỏ
                livePill.setManaged(true);
            }
            case OPEN -> {
                btnPlaceBid.setDisable(true);           // Chưa thể đặt giá khi phiên chưa mở
                btnPlaceBid.setText("Chưa mở");
                livePill.setVisible(false);             // Ẩn badge LIVE
                livePill.setManaged(false);
            }
            case ENDED -> {
                btnPlaceBid.setDisable(true);           // Không thể đặt giá khi phiên kết thúc
                btnPlaceBid.setText("Đã kết thúc");
                btnAutoBid.setDisable(true);            // Tắt luôn auto-bid
                livePill.setVisible(false);
                livePill.setManaged(false);
                if (btnEndAuction    != null) btnEndAuction.setDisable(true);
                if (btnCancelAuction != null) btnCancelAuction.setDisable(true);
                // Đổi style giá sang màu xám thay vì xanh lá
                lblCurrentPrice.getStyleClass().remove("ph-price");
                lblCurrentPrice.getStyleClass().add("ph-price-ended");
            }
        }
    }

    /* ══ Đồng hồ đếm ngược ═══════════════════════ */

    /**
     * Khởi động Timeline JavaFX đếm ngược từ totalSecs đến 0.
     *
     * <p><b>Tại sao dùng Timeline thay vì Thread/Timer?</b>
     * Timeline chạy trên JavaFX Application Thread, nên có thể update UI trực tiếp
     * trong callback KeyFrame mà không cần Platform.runLater() (nhưng một số operation
     * vẫn wrap vì cần đảm bảo chạy sau khi các update khác hoàn thành).</p>
     *
     * <p><b>Anti-snipe display:</b> Khi secsLeft ≤ SNIPE_THRESHOLD và chưa hiện banner,
     * snipeBanner xuất hiện với nội dung giải thích cơ chế gia hạn.</p>
     *
     * <p><b>Color coding timer:</b>
     * <ul>
     *   <li>≤ 5 phút: đỏ (#E24B4A) — khẩn cấp cao</li>
     *   <li>≤ 10 phút: vàng (#EF9F27) — cảnh báo</li>
     *   <li>Còn lại: trắng ngà (#f0ede8) — bình thường</li>
     * </ul>
     * </p>
     *
     * @param totalSecs số giây còn lại của phiên
     */
    private void startCountdown(long totalSecs) {
        if (countdownTimer != null) countdownTimer.stop(); // Dừng timer cũ để tránh chạy song song
        long[] secsLeft = {totalSecs}; // Mảng 1 phần tử để lambda có thể modify

        // KeyFrame: mỗi giây thực hiện một tick đếm ngược
        countdownTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (secsLeft[0] <= 0) {
                // Hết giờ: dừng timer, cập nhật state sang ENDED
                countdownTimer.stop();
                room.state = RoomState.ENDED;
                Platform.runLater(() -> {
                    lblTimer.setText("00:00:00");
                    applyStateUI(); // Disable nút, đổi style giá sang xám
                });
                return;
            }
            secsLeft[0]--; // Giảm 1 giây
            // Tính HH:MM:SS từ số giây
            long h = secsLeft[0] / 3600;
            long m = (secsLeft[0] % 3600) / 60;
            long s = secsLeft[0] % 60;
            String display = String.format("%02d:%02d:%02d", h, m, s); // Padding 2 chữ số

            // Chọn màu timer theo mức độ khẩn cấp
            String timerStyle = secsLeft[0] <= 300       // ≤ 5 phút
                    ? "-fx-text-fill: #E24B4A;"          // Đỏ
                    : secsLeft[0] <= 600                 // ≤ 10 phút
                    ? "-fx-text-fill: #EF9F27;"          // Vàng cam
                    : "-fx-text-fill: #f0ede8;";         // Trắng ngà (bình thường)

            Platform.runLater(() -> {
                lblTimer.setText(display);
                lblTimer.setStyle(timerStyle); // Apply màu theo mức độ khẩn cấp

                // Kiểm tra ngưỡng anti-snipe: hiện banner nếu chưa hiện
                if (secsLeft[0] <= SNIPE_THRESHOLD && !snipeBannerShown) {
                    snipeBannerShown = true; // Đánh dấu đã hiện để không hiện lại
                    lblSnipeMsg.setText(
                            "Anti-snipe: Nếu có bid trong " + (SNIPE_THRESHOLD / 60) +
                                    " phút cuối, phiên sẽ tự động gia hạn " + (SNIPE_EXTEND / 60) + " phút.");
                    snipeBanner.setVisible(true);  // Xuất hiện banner
                    snipeBanner.setManaged(true);  // Chiếm không gian layout
                }
            });
        }));
        countdownTimer.setCycleCount(Timeline.INDEFINITE); // Chạy vô hạn cho đến khi stop() được gọi
        countdownTimer.play(); // Bắt đầu đếm ngược
    }

    /**
     * Gia hạn thời gian nếu có bid xuất hiện trong SNIPE_THRESHOLD giây cuối.
     * Server là nguồn thật sự gia hạn — phương thức này chỉ cập nhật đồng hồ client-side.
     * Được gọi trong placeBid() nếu bid thành công trong khoảng thời gian cuối.
     *
     * @param secsLeft mảng chứa số giây còn lại (được thay đổi trực tiếp)
     */
    private void extendIfSnipe(long[] secsLeft) {
        if (room.state == RoomState.LIVE && secsLeft[0] <= SNIPE_THRESHOLD) {
            secsLeft[0] += SNIPE_EXTEND; // Gia hạn thêm SNIPE_EXTEND giây
            snipeBannerShown = false;    // Reset để banner xuất hiện lại sau khi gia hạn
        }
    }

    /* ══ Biểu đồ giá ═════════════════════════════ */

    /**
     * Cấu hình biểu đồ lần đầu: tắt animation, ẩn legend, format trục Y theo K/M/tỷ.
     *
     * <p><b>Tắt animated:</b> Animation mặc định của JavaFX chart rất chậm khi có nhiều điểm.
     * Tắt để biểu đồ update ngay lập tức khi nhận bid mới.</p>
     *
     * <p><b>forceZeroInRange=false:</b> Không ép trục Y bắt đầu từ 0.
     * Giá phiên đấu giá thường trong khoảng hẹp (ví dụ: 25M-33M),
     * nên cần hiển thị rõ biến động nhỏ thay vì bị "flatten" khi 0 ở đáy.</p>
     */
    private void setupChart() {
        priceChart.setCreateSymbols(false);  // Không hiện chấm tròn tại mỗi điểm data
        priceChart.setAnimated(false);       // Tắt animation để update nhanh
        priceChart.setLegendVisible(false);  // Ẩn legend (chỉ có 1 series nên không cần)

        yAxis.setForceZeroInRange(false);    // Trục Y bắt đầu từ giá thấp nhất, không phải 0
        yAxis.setTickMarkVisible(true);
        yAxis.setMinorTickVisible(false);    // Ẩn sub-tick để gọn hơn
        yAxis.setTickLabelsVisible(true);
        // Formatter tùy chỉnh: 32500000 → "32.5M", 1500000000 → "1.5tỷ"
        yAxis.setTickLabelFormatter(new javafx.util.StringConverter<Number>() {
            @Override public String toString(Number n) {
                long v = n.longValue();
                if (v >= 1_000_000_000L) return String.format("%.1ftỷ", v / 1_000_000_000.0); // Tỷ
                if (v >= 1_000_000L)     return String.format("%.1fM",   v / 1_000_000.0);     // Triệu
                if (v >= 1_000L)         return String.format("%.0fK",   v / 1_000.0);         // Nghìn
                return String.valueOf(v); // Nhỏ hơn nghìn: hiển thị nguyên
            }
            @Override public Number fromString(String s) { return 0; } // Không dùng (read-only axis)
        });

        xAxis.setLabel("Lượt bid");
        xAxis.setTickMarkVisible(false);    // Ẩn dấu tick trên trục X
        xAxis.setTickLabelsVisible(false);  // Ẩn nhãn số bid (quá nhiều = rối)
    }

    /** Series dữ liệu hiện tại trên biểu đồ — được cập nhật khi có bid mới */
    private XYChart.Series<String, Number> chartSeries;

    /**
     * Vẽ lại toàn bộ biểu đồ từ danh sách điểm lịch sử giá.
     * Xóa series cũ và tạo series mới để tránh trùng lặp.
     * Sau khi add series, apply style màu cam cho đường biểu đồ.
     *
     * @param history danh sách [index, price] theo thứ tự tăng dần của index
     */
    private void renderChart(List<long[]> history) {
        priceChart.getData().clear(); // Xóa tất cả series cũ
        chartSeries = new XYChart.Series<>(); // Tạo series mới
        for (long[] pt : history) {
            chartSeries.getData().add(
                    new XYChart.Data<>(String.valueOf(pt[0]), pt[1]) // X=index (String), Y=giá (Number)
            );
        }
        priceChart.getData().add(chartSeries); // Thêm series vào biểu đồ

        // Apply style màu cam sau khi add vào chart (getNode() chỉ khả dụng sau khi add)
        Platform.runLater(() -> {
            if (chartSeries.getNode() != null) {
                chartSeries.getNode().setStyle(
                        "-fx-stroke: #EF9F27; -fx-stroke-width: 2;" // Đường cam, độ dày 2px
                );
            }
        });
    }

    /**
     * Thêm một điểm giá mới vào cuối biểu đồ khi có bid mới.
     * Tự động xóa điểm cũ nhất nếu vượt quá 50 điểm (tránh biểu đồ quá dày).
     *
     * @param price giá của bid mới nhất
     */
    private void addChartPoint(long price) {
        if (chartSeries == null) return; // Guard: chart chưa được init
        chartSeries.getData().add(
                new XYChart.Data<>(String.valueOf(chartPointIndex++), price) // index tăng dần
        );
        if (chartSeries.getData().size() > 50) {
            chartSeries.getData().remove(0); // Xóa điểm cũ nhất để giữ tối đa 50 điểm
        }
    }

    /* ══ Leaderboard ══════════════════════════════ */

    /**
     * Vẽ lại bảng xếp hạng top LEADERBOARD_SIZE người đặt giá cao nhất.
     * Sắp xếp descending theo amount, lấy top 4, mỗi người một card 2-cột.
     */
    private void renderLeaderboard() {
        leaderGrid.getChildren().clear(); // Xóa tất cả card cũ

        // Lấy top 4 người đặt giá cao nhất từ bidHistory
        List<BidEntry> top = room.bidHistory.stream()
                .sorted((a, b) -> Long.compare(b.amount, a.amount)) // Sắp xếp giảm dần theo giá
                .limit(LEADERBOARD_SIZE)                             // Chỉ lấy top 4
                .toList();

        for (int i = 0; i < top.size(); i++) {
            BidEntry entry = top.get(i);
            VBox card = buildLeaderCard(i + 1, entry); // Hạng bắt đầu từ 1
            // Xếp vào GridPane: 2 cột — cột 0 cho rank lẻ (0,2), cột 1 cho rank chẵn (1,3)
            leaderGrid.add(card, i % 2, i / 2);
            GridPane.setHgrow(card, Priority.ALWAYS); // Card chiếm hết chiều rộng cột
        }
    }

    /**
     * Tạo một card leaderboard cho một người đặt giá.
     * Style khác nhau cho hạng 1 (nền vàng), bid của mình (nền xanh), và các hạng khác.
     *
     * @param rank thứ hạng (1-4)
     * @param entry thông tin người đặt giá
     * @return VBox card hoàn chỉnh
     */
    private VBox buildLeaderCard(int rank, BidEntry entry) {
        VBox card = new VBox(3); // Spacing 3px giữa các dòng trong card
        // Style class phụ thuộc vào hạng và có phải bid của mình không
        String cardStyle = "leader-card";
        if (rank == 1) cardStyle += " leader-card-first"; // Hạng 1: nền vàng
        else if (entry.isMine) cardStyle += " leader-card-me"; // Bid của mình: nền xanh
        card.getStyleClass().addAll(cardStyle.split(" ")); // Tách chuỗi thành nhiều class

        // Hàng hạng: số hạng + badge (★ cho hạng 1, "Tôi" cho mình, không có cho khác)
        HBox rankRow = new HBox(4);
        rankRow.setAlignment(Pos.CENTER_LEFT);
        Label rankLbl = new Label("#" + rank); // "#1", "#2", v.v.
        rankLbl.getStyleClass().add("lc-rank");

        if (rank == 1) {
            Label badge = new Label("★"); // Ngôi sao vàng cho người dẫn đầu
            badge.getStyleClass().addAll("rank-badge", "rb-lead");
            rankRow.getChildren().addAll(rankLbl, badge);
        } else if (entry.isMine) {
            Label badge = new Label("Tôi"); // Badge "Tôi" xanh cho bid của mình
            badge.getStyleClass().addAll("rank-badge", "rb-me");
            rankRow.getChildren().addAll(rankLbl, badge);
        } else {
            rankRow.getChildren().add(rankLbl); // Chỉ số hạng, không có badge
        }

        // Tên người đặt giá — append " (bạn)" nếu là mình
        Label nameLbl = new Label(entry.isMine
                ? entry.username + " (bạn)" : entry.username);
        nameLbl.getStyleClass().add("lc-name");
        nameLbl.setMaxWidth(Double.MAX_VALUE); // Cho phép text giãn rộng

        // Giá đặt — màu khác nhau cho hạng 1, mình, và các hạng sau
        Label priceLbl = new Label(formatPrice(entry.amount));
        String priceStyle = rank == 1 ? "lc-price"             // Vàng
                : entry.isMine ? "lc-price-me" : "lc-price-behind"; // Xanh hoặc xám
        priceLbl.getStyleClass().add(priceStyle);

        // Thời gian đặt giá tương đối
        Label timeLbl = new Label(entry.timeAgo);
        timeLbl.getStyleClass().add("lc-time");

        card.getChildren().addAll(rankRow, nameLbl, priceLbl, timeLbl);
        return card;
    }

    /* ══ Live feed ════════════════════════════════ */

    /**
     * Thêm một hàng bid vào đầu danh sách live feed.
     * Bid mới nhất luôn ở trên cùng (insert ở index 0).
     * Khi vượt MAX_FEED_ITEMS, hàng cuối cùng bị xóa.
     *
     * @param entry thông tin bid cần hiển thị
     * @param isNew true nếu là bid mới realtime (có animation highlight), false nếu là lịch sử cũ
     */
    private void addFeedItem(BidEntry entry, boolean isNew) {
        HBox row = new HBox(8); // Spacing 8px giữa avatar, tên, thời gian, số tiền
        row.setAlignment(Pos.CENTER_LEFT);
        // Style: bid mới từ người khác có highlight, bid của mình có style khác
        String rowStyle = "feed-item";
        if (isNew && !entry.isMine) rowStyle += " feed-item-new"; // Highlight xanh nhạt
        else if (entry.isMine)      rowStyle += " feed-item-mine"; // Highlight cam nhạt
        row.getStyleClass().addAll(rowStyle.split(" "));

        // Avatar ô vuông 24x24 với chữ viết tắt
        StackPane av = new StackPane();
        av.getStyleClass().add("feed-av");
        av.setStyle("-fx-background-color: " + entry.avatarBg + "; -fx-background-radius: 7;");
        av.setMinSize(24, 24); av.setMaxSize(24, 24); // Kích thước cố định
        Label avLbl = new Label(entry.initials); // "NA", "TV", v.v.
        avLbl.setStyle("-fx-text-fill: " + entry.avatarColor + "; -fx-font-size: 9px; -fx-font-weight: bold;");
        av.getChildren().add(avLbl);
        av.setAlignment(Pos.CENTER); // Căn giữa chữ trong ô

        // Tên người đặt giá — append " (bạn)" nếu là mình
        Label uname = new Label(entry.isMine ? entry.username + " (bạn)" : entry.username);
        uname.getStyleClass().add("feed-username");
        HBox.setHgrow(uname, Priority.ALWAYS); // Chiếm phần giữa, đẩy số tiền sang phải

        // Thời gian tương đối (nhỏ, màu xám)
        Label time = new Label(entry.timeAgo);
        time.getStyleClass().add("feed-time");

        // Số tiền (bên phải cùng, màu đậm)
        Label amt = new Label(formatShort(entry.amount)); // Dạng rút gọn: "32.5M"
        amt.getStyleClass().add("feed-amount");

        row.getChildren().addAll(av, uname, time, amt);

        // Thêm vào đầu feed và giới hạn số lượng
        Platform.runLater(() -> {
            feedList.getChildren().add(0, row); // Index 0 = đầu danh sách (mới nhất lên trên)
            if (feedList.getChildren().size() > MAX_FEED_ITEMS) {
                feedList.getChildren().remove(feedList.getChildren().size() - 1); // Xóa hàng cũ nhất
            }
        });
    }

    /* ══ Bộ lọc phạm vi biểu đồ ══════════════════ */

    /**
     * Xử lý click vào nút lọc biểu đồ: All / 1h / 30m.
     * Toggle active style trên nút, rồi lọc priceHistory theo phạm vi và vẽ lại.
     *
     * <p><b>Cách lọc theo thời gian:</b>
     * priceHistory không có timestamp thực — chỉ có index.
     * Ước lượng theo tỷ lệ: 30m ≈ 30% điểm cuối, 1h ≈ 60% điểm cuối.
     * Đây là xấp xỉ, phù hợp cho hiển thị UI không cần chính xác tuyệt đối.</p>
     *
     * @param e sự kiện action từ nút được bấm
     */
    @FXML
    private void onRange(javafx.event.ActionEvent e) {
        Button clicked = (Button) e.getSource(); // Nút nào được bấm
        // Xóa active style khỏi tất cả nút trước
        for (Button b : new Button[]{rangeAll, range1h, range30m}) {
            b.getStyleClass().remove("rb-on");
        }
        clicked.getStyleClass().add("rb-on"); // Apply active style cho nút được chọn

        if (room == null || room.priceHistory.isEmpty()) return;

        java.util.List<long[]> filtered;
        int totalPoints = room.priceHistory.size();

        if (clicked == range30m) {
            // Lấy 30% điểm cuối ≈ 30 phút gần nhất
            int keep = Math.max(1, totalPoints * 30 / 100); // Tối thiểu 1 điểm
            filtered = room.priceHistory.subList(totalPoints - keep, totalPoints);
        } else if (clicked == range1h) {
            // Lấy 60% điểm cuối ≈ 1 giờ gần nhất
            int keep = Math.max(1, totalPoints * 60 / 100);
            filtered = room.priceHistory.subList(totalPoints - keep, totalPoints);
        } else {
            filtered = room.priceHistory; // All: toàn bộ lịch sử
        }

        renderChart(new java.util.ArrayList<>(filtered)); // Copy list để tránh ConcurrentModificationException
    }

    /* ══ Auto-bid ══════════════════════════════════ */

    /**
     * Toggle auto-bid: nếu chưa bật thì mở sheet cấu hình, nếu đang bật thì tắt ngay.
     */
    @FXML
    private void onToggleAutoBid() {
        if (!room.autoBidEnabled) {
            // Chưa bật: reset form và mở overlay cấu hình
            txtMaxBid.clear();
            txtIncrement.setText(String.valueOf(room.minIncrement)); // Mặc định = minIncrement
            lblAutoErr.setVisible(false);
            lblAutoErr.setManaged(false);
            autoBidOverlay.setVisible(true);
            autoBidOverlay.setManaged(true);
        } else {
            // Đang bật: tắt ngay (không cần confirm vì không có side-effect nghiêm trọng)
            room.autoBidEnabled = false;
            updateAutoBidBtn(); // Cập nhật icon nút từ "on" sang "off"
        }
    }

    /**
     * Xác nhận cấu hình auto-bid: validate input, lưu DB qua serverClient, cập nhật nút.
     *
     * <p><b>Validation:</b>
     * <ul>
     *   <li>max ≥ giá hiện tại + minIncrement (phải đặt được ít nhất 1 lần)</li>
     *   <li>step ≥ minIncrement (mỗi bước auto-bid phải hợp lệ)</li>
     * </ul>
     * </p>
     *
     * <p><b>Lưu DB:</b> Gọi serverClient.saveAutoBid() trên background thread
     * để không block UI. Kết quả lưu không ảnh hưởng đến trạng thái local
     * (nếu server lỗi, auto-bid vẫn enabled locally cho session hiện tại).</p>
     */
    @FXML
    private void onConfirmAuto() {
        // Loại bỏ ký tự không phải số trước khi parse (người dùng có thể nhập "33.000.000")
        String maxRaw  = txtMaxBid.getText().trim().replaceAll("[^0-9]", "");
        String stepRaw = txtIncrement.getText().trim().replaceAll("[^0-9]", "");

        if (maxRaw.isBlank() || stepRaw.isBlank()) {
            showAutoErr("Vui lòng nhập đầy đủ thông tin"); return;
        }
        long max  = Long.parseLong(maxRaw);
        long step = Long.parseLong(stepRaw);

        // Validate: max phải đủ để đặt ít nhất một lần ngay bây giờ
        long minBid = room.currentPrice + room.minIncrement;
        if (max < minBid) {
            showAutoErr("Giá tối đa phải ≥ " + formatPrice(minBid)); return;
        }
        // Validate: step phải ≥ mức tối thiểu của phiên
        if (step < room.minIncrement) {
            showAutoErr("Bước giá tối thiểu: " + formatPrice(room.minIncrement)); return;
        }

        // Cập nhật state local
        room.autoBidEnabled = true;
        room.autoBidMax     = max;
        room.autoBidStep    = step;

        // Lưu DB trên background thread (không cần đợi kết quả để update UI)
        if (room.auctionId != null && currentUser != null) {
            final long finalMax  = max;  // Phải final để lambda capture
            final long finalStep = step; // Phải final để lambda capture
            new Thread(() -> {
                // saveAutoBid() gọi serverClient.sendRequest(SET_AUTO_BID) → server → AutoBidRepository
                boolean ok = serverClient.saveAutoBid(
                        room.auctionId, currentUser.getId(),
                        (double) finalMax, (double) finalStep);
                System.out.println("[BiddingRoom] Auto-bid saved: " + ok
                        + " max=" + finalMax + " step=" + finalStep);
            }, "save-autobid").start(); // Thread daemon không cần thiết vì task ngắn
        }

        updateAutoBidBtn(); // Đổi icon nút sang "on"
        hideAutoSheet();    // Đóng overlay
    }

    /** Đóng overlay auto-bid mà không lưu bất kỳ thay đổi nào */
    @FXML private void onCancelAuto() { hideAutoSheet(); }

    /**
     * Đóng overlay khi người dùng click vào vùng nền bên ngoài sheet.
     * Chỉ đóng khi click đúng vào backdrop, không phải vào card sheet bên trong.
     *
     * @param e sự kiện click chuột
     */
    @FXML private void onAutoOverlayClick(MouseEvent e) {
        if (e.getTarget() == autoBidOverlay) hideAutoSheet(); // Chỉ đóng khi click đúng backdrop
    }

    /** Ẩn overlay auto-bid */
    private void hideAutoSheet() {
        autoBidOverlay.setVisible(false);
        autoBidOverlay.setManaged(false); // Không chiếm không gian layout khi ẩn
    }

    /** Hiển thị lỗi trong sheet auto-bid */
    private void showAutoErr(String msg) {
        lblAutoErr.setText(msg);
        lblAutoErr.setVisible(true);
        lblAutoErr.setManaged(true); // Chiếm không gian để hiển thị
    }

    /**
     * Cập nhật icon và style của nút auto-bid theo trạng thái bật/tắt.
     * Nút "on" có màu cam, nút "off" màu trắng.
     */
    private void updateAutoBidBtn() {
        Label icon = (Label) btnAutoBid.getGraphic(); // Lấy icon label từ nút
        if (room.autoBidEnabled) {
            btnAutoBid.getStyleClass().add("auto-btn-on");     // Nền cam
            icon.getStyleClass().removeAll("auto-icon");
            icon.getStyleClass().add("auto-icon-on");          // Icon màu trắng
        } else {
            btnAutoBid.getStyleClass().remove("auto-btn-on");  // Bỏ nền cam
            icon.getStyleClass().removeAll("auto-icon-on");
            icon.getStyleClass().add("auto-icon");             // Icon màu xám
        }
    }

    /* ══ Sheet đặt giá ════════════════════════════ */

    /**
     * Mở overlay nhập giá thủ công.
     * Chỉ hoạt động khi phiên đang LIVE — guard state trước khi mở.
     */
    @FXML
    private void onOpenBidSheet() {
        System.out.println("[DEBUG] onOpenBidSheet called, state=" + (room != null ? room.state : "room=NULL"));
        if (room.state != RoomState.LIVE) { System.out.println("[DEBUG] BLOCKED: state not LIVE"); return; }
        txtBid.clear(); // Xóa giá cũ nếu có
        lblBidErr.setVisible(false);
        lblBidErr.setManaged(false);
        long minBid = room.currentPrice + room.minIncrement; // Tính giá tối thiểu
        lblSheetTitle.setText("Đặt giá");
        // Hiển thị giá hiện tại và tối thiểu để người dùng tham khảo
        lblSheetInfo.setText("Giá hiện tại: " + formatPrice(room.currentPrice)
                + "\nTối thiểu: " + formatPrice(minBid));
        updateQuickButtons(); // Refresh 3 nút quick-bid theo giá hiện tại
        bidSheetOverlay.setVisible(true);
        bidSheetOverlay.setManaged(true);
    }

    /**
     * Tính và gán nhãn cho 3 nút quick-bid.
     * Mức 1 = tối thiểu, mức 2 = tối thiểu + 2 bước, mức 3 = tối thiểu + 5 bước.
     * UserData của nút lưu giá trị long để onClick có thể lấy và điền vào txtBid.
     */
    private void updateQuickButtons() {
        long minBid = room.currentPrice + room.minIncrement; // Giá tối thiểu
        long[] quicks = {
                minBid,                          // Mức 1: đúng tối thiểu
                minBid + room.minIncrement * 2,  // Mức 2: tối thiểu + 2 increment
                minBid + room.minIncrement * 5   // Mức 3: tối thiểu + 5 increment
        };
        // Nhãn rút gọn + lưu giá trị vào UserData để onQuick() có thể đọc
        qb1.setText(formatShort(quicks[0])); qb1.setUserData(quicks[0]);
        qb2.setText(formatShort(quicks[1])); qb2.setUserData(quicks[1]);
        qb3.setText(formatShort(quicks[2])); qb3.setUserData(quicks[2]);
    }

    /**
     * Điền giá được chọn từ nút quick-bid vào ô txtBid.
     * UserData của nút chứa giá trị Long đã được set trong updateQuickButtons().
     *
     * @param e sự kiện action từ nút qb1/qb2/qb3
     */
    @FXML
    private void onQuick(javafx.event.ActionEvent e) {
        Button btn = (Button) e.getSource();
        if (btn.getUserData() instanceof Long amt) {
            txtBid.setText(String.valueOf(amt)); // Điền số nguyên, không format
        }
    }

    /** Alias cho FXML mới — onPlaceBid trong FXML mới gọi onOpenBidSheet() */
    @FXML
    private void onPlaceBid() { onOpenBidSheet(); }

    /** Alias cho FXML mới — onQuickBid trong FXML mới tương đương onQuick() */
    @FXML
    private void onQuickBid(javafx.event.ActionEvent e) { onQuick(e); }

    /**
     * Validate input và xác nhận đặt giá.
     *
     * <p><b>Validation:</b>
     * <ul>
     *   <li>txtBid không được trống</li>
     *   <li>Phải parse được thành Long</li>
     *   <li>Phải ≥ giá hiện tại + minIncrement</li>
     * </ul>
     * </p>
     *
     * <p>Nếu hợp lệ: đóng sheet, gọi placeBid(amount, true) để gửi lên server.</p>
     */
    @FXML
    private void onConfirmBid() {
        System.out.println("[DEBUG] onConfirmBid called");
        // Loại bỏ ký tự không phải số (dấu chấm, khoảng trắng người dùng có thể nhập)
        String raw = txtBid.getText().trim().replaceAll("[^0-9]", "");
        if (raw.isBlank()) { showBidErr("Vui lòng nhập số tiền"); return; }

        long amount;
        try { amount = Long.parseLong(raw); }
        catch (NumberFormatException ex) { showBidErr("Số tiền không hợp lệ"); return; }

        // Validate giá tối thiểu
        long minBid = room.currentPrice + room.minIncrement;
        if (amount < minBid) {
            showBidErr("Giá đặt phải ≥ " + formatPrice(minBid)); return;
        }

        System.out.println("[DEBUG] Calling placeBid amount=" + amount);
        hideBidSheet(); // Đóng sheet trước để UX mượt mà
        placeBid(amount, true); // isMine=true vì người dùng tự đặt
    }

    /** Đóng overlay đặt giá mà không gửi bid */
    @FXML private void onCancelBid() { hideBidSheet(); }

    /**
     * Đóng overlay khi click vào backdrop (vùng mờ bên ngoài card).
     * Check e.getTarget() == bidSheetOverlay để không đóng khi click vào card bên trong.
     *
     * @param e sự kiện click chuột
     */
    @FXML private void onOverlayClick(MouseEvent e) {
        if (e.getTarget() == bidSheetOverlay) hideBidSheet(); // Chỉ đóng khi click backdrop
    }

    /** Ẩn overlay đặt giá */
    private void hideBidSheet() {
        bidSheetOverlay.setVisible(false);
        bidSheetOverlay.setManaged(false);
    }

    /** Hiển thị thông báo lỗi trong sheet đặt giá */
    private void showBidErr(String msg) {
        lblBidErr.setText(msg);
        lblBidErr.setVisible(true);
        lblBidErr.setManaged(true);
    }

    /* ══ Đặt giá (optimistic update) ═════════════ */

    /**
     * Thực hiện đặt giá — đây là phương thức trung tâm của màn hình đấu giá.
     *
     * <p><b>Hai chế độ:</b>
     * <ol>
     *   <li><b>isMine=true:</b> Gửi lên server qua Task background thread.
     *     Chờ server confirm rồi gọi applyAcceptedBidToUI() với giá đã được server chấp nhận.
     *     Không cập nhật UI ngay (non-optimistic) — đợi server confirm để tránh hiển thị giá sai.</li>
     *   <li><b>isMine=false:</b> Bid đến từ push message của người khác.
     *     Cập nhật UI trực tiếp (đã được xác nhận bởi server khi broadcast).</li>
     * </ol>
     * </p>
     *
     * <p><b>Tại sao không optimistic update cho bid của mình?</b>
     * Server có thể từ chối (giá đã bị vượt bởi người khác trong khoảng thời gian network lag).
     * Nếu optimistic update rồi rollback sẽ làm UX xấu hơn không update.</p>
     *
     * @param amount số tiền muốn đặt giá (VND)
     * @param isMine true nếu bid do người dùng hiện tại thực hiện
     */
    public void placeBid(long amount, boolean isMine) {
        String myName = (currentUser != null) ? currentUser.getUsername() : "";
        String name   = isMine ? myName : "Bidder"; // Tên trong feed
        String init   = name.substring(0, Math.min(2, name.length())).toUpperCase(); // Initials

        // Tạo BidEntry với màu avatar phù hợp: cam cho mình, xám cho người khác
        BidEntry entry = new BidEntry(
                name, init,
                isMine ? UI.AVATAR_BG_MINE : UI.AVATAR_BG_OTHER,
                isMine ? UI.AVATAR_FG_MINE : UI.AVATAR_FG_OTHER,
                amount, "vừa xong", isMine
        );

        System.out.println("[BiddingRoom] placeBid called — amount=" + amount
                + " isMine=" + isMine
                + " auctionId=" + (room != null ? room.auctionId : "NULL")
                + " currentUser=" + (currentUser != null ? currentUser.getId() : "NULL"));

        if (isMine && room.auctionId != null && currentUser != null) {
            // Bid của mình: gửi lên server trên background thread
            System.out.println("[BiddingRoom] Starting DB task...");
            Task<Response> task = new Task<>() {
                @Override
                protected Response call() {
                    // placeBidResponse() gọi serverClient.sendRequest(PLACE_BID) → TCP → server
                    return serverClient.placeBidResponse(
                            room.auctionId,
                            currentUser.getId(),
                            (double) amount // Server nhận double để tương thích với phiên khác
                    );
                }
            };

            task.setOnSucceeded(e -> {
                Response response = task.getValue();
                if (response != null && response.isSuccess()) {
                    if (response.getData() instanceof com.bidvault.dto.Auction updated) {
                        // Server trả về Auction mới nhất — dùng giá server để đảm bảo chính xác
                        long acceptedPrice = (long) updated.getCurrentPriceRaw();
                        entry.amount = acceptedPrice; // Cập nhật entry với giá server
                        syncRoomFromAuction(updated);  // Đồng bộ room.currentPrice, bidCount, state
                        applyAcceptedBidToUI(entry);   // Cập nhật UI với giá đã confirmed
                        // Thông báo thành công vào bell icon
                        MainShellController.pushNotification(
                                "✅ Đặt giá " + String.format("%,.0f₫", (double) acceptedPrice)
                                        + " thành công trong phiên [" + room.itemName + "]");
                    } else {
                        // Server thành công nhưng không trả về dto.Auction — dùng giá client-side
                        room.currentPrice = amount;
                        applyBidToUI(amount, entry);
                        MainShellController.pushNotification(
                                "✅ Đặt giá " + String.format("%,.0f₫", (double) amount)
                                        + " thành công trong phiên [" + room.itemName + "]");
                    }
                } else {
                    // Server từ chối: hiển thị lỗi trong overlay
                    String message = response != null && response.getMessage() != null
                            ? response.getMessage()
                            : "Đặt giá thất bại. Vui lòng thử lại.";
                    showBidFailure(message); // Mở lại overlay với thông báo lỗi
                }
            });

            task.setOnFailed(e -> {
                // Network lỗi hoặc exception: hiển thị thông báo lỗi
                Throwable ex = task.getException();
                String msg = (ex != null && ex.getMessage() != null)
                        ? ex.getMessage()
                        : "Lỗi không xác định";
                showBidFailure(msg);
            });

            new Thread(task, "place-bid").start(); // Thread đặt tên để debug dễ

        } else {
            // Bid của người khác (isMine=false): cập nhật UI trực tiếp
            applyBidToUI(amount, entry);
        }
    }

    /**
     * Cập nhật giá, lịch sử bid, biểu đồ và feed sau khi nhận bid mới.
     * Dùng cho cả bid của người khác (push) và fallback khi server không trả về Auction.
     *
     * @param amount giá mới
     * @param entry thông tin bid để thêm vào feed và leaderboard
     */
    private void applyBidToUI(long amount, BidEntry entry) {
        room.currentPrice = amount;        // Cập nhật giá trong model
        room.bidCount++;                   // Tăng đếm bid
        room.bidHistory.add(0, entry);    // Thêm vào đầu danh sách (mới nhất trước)

        // Cập nhật timeAgo: bid cũ từ "vừa xong" → "1p" (vì có bid mới hơn)
        for (int i = 1; i < room.bidHistory.size(); i++) {
            BidEntry old = room.bidHistory.get(i);
            if (old.timeAgo.equals("vừa xong")) old.timeAgo = "1p"; // Đơn giản hóa
        }

        // Thêm điểm giá mới vào lịch sử biểu đồ
        room.priceHistory.add(new long[]{chartPointIndex, amount});
        addChartPoint(amount); // Thêm điểm vào LineChart trực tiếp (không vẽ lại toàn bộ)

        // Cập nhật tất cả UI component liên quan trên JavaFX thread
        Platform.runLater(() -> {
            refreshPriceHero();     // Giá lớn + chênh lệch
            refreshMinHint();       // Gợi ý tối thiểu + quick-bid buttons
            renderLeaderboard();    // Top 4 leaderboard
            addFeedItem(entry, true); // Thêm vào đầu feed (isNew=true → highlight)
            lblBidCount.setText(String.valueOf(room.bidCount)); // Cập nhật counter
            lblFeedCount.setText(room.bidCount + " bid");
        });
    }

    /**
     * Đồng bộ trạng thái room từ đối tượng Auction được server trả về sau bid.
     * Đảm bảo room.currentPrice và room.state khớp với nguồn thật sự (server/DB).
     *
     * @param updated dto.Auction từ Response.getData() sau PLACE_BID thành công
     */
    private void syncRoomFromAuction(com.bidvault.dto.Auction updated) {
        room.currentPrice = (long) updated.getCurrentPriceRaw(); // Giá chính thức từ server
        room.bidCount = updated.getBidCount();                    // Cập nhật số bid từ server
        if (updated.getStatus() != null) {
            // Chuyển AuctionStatus enum sang RoomState enum
            room.state = switch (updated.getStatus()) {
                case RUNNING -> RoomState.LIVE;   // Phiên đang chạy
                case OPEN    -> RoomState.OPEN;   // Phiên chưa mở
                default      -> RoomState.ENDED;  // FINISHED, CANCELLED, v.v.
            };
        }
    }

    /**
     * Cập nhật UI sau khi server xác nhận bid của người dùng hiện tại thành công.
     * Khác với applyBidToUI(): không bọc trong Platform.runLater() vì đã chạy trên
     * JavaFX thread (được gọi từ task.setOnSucceeded()).
     *
     * @param entry thông tin bid đã được confirm, với entry.amount = giá server chấp nhận
     */
    private void applyAcceptedBidToUI(BidEntry entry) {
        room.bidHistory.add(0, entry); // Thêm vào đầu lịch sử
        // Cập nhật timeAgo của các bid cũ
        for (int i = 1; i < room.bidHistory.size(); i++) {
            BidEntry old = room.bidHistory.get(i);
            if (old.timeAgo.equals("vừa xong")) old.timeAgo = "1p";
        }

        // Thêm điểm biểu đồ với giá đã confirmed từ server
        room.priceHistory.add(new long[]{chartPointIndex, room.currentPrice});
        addChartPoint(room.currentPrice);

        // Cập nhật UI trực tiếp (không cần Platform.runLater vì đây là JavaFX callback)
        refreshPriceHero();
        refreshMinHint();
        renderLeaderboard();
        addFeedItem(entry, true);
        lblBidCount.setText(String.valueOf(room.bidCount));
        lblFeedCount.setText(room.bidCount + " bid");
    }

    /**
     * Hiển thị thông báo lỗi đặt giá — mở lại overlay với thông báo lỗi.
     * Người dùng có thể sửa giá hoặc hủy.
     *
     * @param message nội dung lỗi từ server hoặc exception
     */
    private void showBidFailure(String message) {
        Platform.runLater(() -> {
            lblBidErr.setText(message);
            lblBidErr.setVisible(true);
            lblBidErr.setManaged(true);
            // Mở lại overlay để người dùng thấy lỗi (đã đóng trước khi gửi)
            bidSheetOverlay.setVisible(true);
            bidSheetOverlay.setManaged(true);
        });
    }

    /* ══ Điều hướng ══════════════════════════════ */

    /**
     * Toggle hiển thị mô tả sản phẩm: thu gọn ↔ mở rộng.
     */
    @FXML
    private void onToggleDescription() {
        if (descContentBox == null || btnToggleDesc == null) return;
        boolean visible = descContentBox.isVisible(); // Đang hiện hay đang ẩn?
        descContentBox.setVisible(!visible);          // Đảo trạng thái
        descContentBox.setManaged(!visible);          // Cập nhật layout (chiếm/không chiếm space)
        btnToggleDesc.setText(visible ? "Xem thêm" : "Thu gọn"); // Đổi text nút
    }

    /**
     * Kết thúc phiên đấu giá với người dẫn đầu hiện tại là người thắng.
     * Chỉ dành cho Seller (và Admin). Hiện dialog xác nhận trước khi thực hiện.
     */
    @FXML
    private void onEndAuction() {
        if (room == null || room.auctionId == null) return;

        // Dialog xác nhận để tránh bấm nhầm
        javafx.scene.control.Alert confirm = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Kết thúc phiên");
        confirm.setHeaderText("Kết thúc phiên: " + room.itemName + "?");
        confirm.setContentText("Người đang dẫn đầu sẽ là người thắng cuộc.");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == javafx.scene.control.ButtonType.OK) {
                new Thread(() -> {
                    try {
                        // finishAuction() → AuctionService → set FINISHED, xác định winner
                        AuctionService.getInstance().finishAuction(room.auctionId);
                        javafx.application.Platform.runLater(() -> {
                            room.state = RoomState.ENDED; // Cập nhật state local
                            applyStateUI();               // Disable tất cả nút
                            MainShellController.pushNotification(
                                    "🏁 Phiên đấu giá [" + room.itemName + "] đã kết thúc.");
                            // Thông báo thành công
                            javafx.scene.control.Alert done = new javafx.scene.control.Alert(
                                    javafx.scene.control.Alert.AlertType.INFORMATION,
                                    "Phiên đấu giá đã kết thúc.");
                            done.showAndWait();
                        });
                    } catch (Exception e) {
                        javafx.application.Platform.runLater(() ->
                                new javafx.scene.control.Alert(
                                        javafx.scene.control.Alert.AlertType.ERROR,
                                        "Lỗi: " + e.getMessage()).showAndWait()
                        );
                    }
                }, "end-auction").start();
            }
        });
    }

    /**
     * Hủy phiên đấu giá — không có người thắng, không có giao dịch.
     * Chỉ dành cho Seller (và Admin). Hiện dialog xác nhận trước khi thực hiện.
     */
    @FXML
    private void onCancelAuction() {
        if (room == null || room.auctionId == null) return;

        javafx.scene.control.Alert confirm = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Dừng phiên");
        confirm.setHeaderText("Dừng phiên: " + room.itemName + "?");
        confirm.setContentText("Phiên sẽ bị hủy — không có người thắng, không có giao dịch nào.");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == javafx.scene.control.ButtonType.OK) {
                new Thread(() -> {
                    try {
                        // cancelAuction() → AuctionService → set CANCELLED, không có winner
                        AuctionService.getInstance().cancelAuction(room.auctionId);
                        javafx.application.Platform.runLater(() -> {
                            room.state = RoomState.ENDED;
                            applyStateUI();
                            MainShellController.pushNotification(
                                    "❌ Phiên đấu giá [" + room.itemName + "] đã bị dừng và hủy.");
                            new javafx.scene.control.Alert(
                                    javafx.scene.control.Alert.AlertType.INFORMATION,
                                    "Phiên đấu giá đã bị dừng.").showAndWait();
                        });
                    } catch (Exception e) {
                        javafx.application.Platform.runLater(() ->
                                new javafx.scene.control.Alert(
                                        javafx.scene.control.Alert.AlertType.ERROR,
                                        "Lỗi: " + e.getMessage()).showAndWait()
                        );
                    }
                }, "cancel-auction").start();
            }
        });
    }

    /**
     * Gỡ listener realtime, dừng timer và quay về Dashboard.
     *
     * <p><b>Cleanup quan trọng:</b>
     * <ol>
     *   <li>Gỡ messageListener khỏi ServerClient — tránh memory leak và NPE</li>
     *   <li>Dừng countdownTimer — tránh Timeline tiếp tục chạy sau khi màn hình đóng</li>
     *   <li>Điều hướng: ưu tiên shell.loadScreen(), fallback về Stage.setScene()</li>
     * </ol>
     * </p>
     */
    @FXML
    private void onBack() {
        // Bước 1: Gỡ listener realtime để tránh memory leak
        if (messageListener != null) {
            serverClient.removeMessageListener(messageListener); // Xóa khỏi CopyOnWriteArrayList
            messageListener = null; // Null để GC có thể thu hồi
        }
        stopAll(); // Bước 2: Dừng countdownTimer

        // Bước 3: Điều hướng về Dashboard
        try {
            if (shell != null) {
                // Ưu tiên: dùng shell để load Dashboard vào contentPane (SPA pattern)
                shell.loadScreen("/fxml/Dashboard.fxml");
            } else {
                // Fallback: tải Dashboard như một scene mới (standalone mode, không có shell)
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/Dashboard.fxml"));
                Parent root = loader.load();
                Object ctrl = loader.getController();
                if (ctrl instanceof DashboardController dc && currentUser != null) dc.setCurrentUser(currentUser);
                Stage stage = (Stage) lblClock.getScene().getWindow();
                stage.setScene(new Scene(root, stage.getWidth(), stage.getHeight())); // Giữ kích thước window
            }
        } catch (Exception ex) { ex.printStackTrace(); }
    }

    /** Dừng tất cả animation đang chạy — gọi trước khi rời màn hình */
    private void stopAll() {
        if (countdownTimer != null) countdownTimer.stop(); // Dừng Timeline đếm ngược
    }

    /** Gọi khi cửa sổ đóng hoàn toàn — giải phóng tài nguyên */
    public void onClose() { stopAll(); }

    /* ══ Hàm tiện ích ════════════════════════════ */

    /**
     * Định dạng giá theo locale Việt Nam với hậu tố "đ".
     * Ví dụ: 32500000 → "32.500.000đ" (dùng dấu chấm phân cách)
     *
     * @param price số tiền VND
     * @return chuỗi định dạng đẹp
     */
    private String formatPrice(long price) {
        return FMT.format(price) + "đ"; // FMT dùng Locale("vi","VN") → dấu chấm ngăn cách
    }

    /**
     * Định dạng giá dạng rút gọn để hiển thị trong không gian hẹp.
     * <ul>
     *   <li>≥ 1 tỷ: "1.5tỷ"</li>
     *   <li>≥ 1 triệu: "32.5M"</li>
     *   <li>Khác: "500.000đ"</li>
     * </ul>
     *
     * @param price số tiền VND
     * @return chuỗi rút gọn
     */
    private String formatShort(long price) {
        if (price >= 1_000_000_000L) {
            double v = price / 1_000_000_000.0;
            return String.format("%.1f tỷ", v); // Ví dụ: "1.5 tỷ"
        }
        if (price >= 1_000_000L) {
            double v = price / 1_000_000.0;
            return String.format("%.1fM", v);   // Ví dụ: "32.5M"
        }
        return FMT.format(price) + "đ";         // Ví dụ: "500.000đ"
    }
}
