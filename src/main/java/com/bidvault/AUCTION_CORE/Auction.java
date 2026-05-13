package com.bidvault.AUCTION_CORE; // Khai báo package chứa toàn bộ logic trung tâm của hệ thống đấu giá

import com.bidvault.abstract_base_cases.Entity; // Import Entity để kế thừa id, createdAt, updatedAt
import com.bidvault.EXCEPTIONS.AuctionClosedException; // Import exception khi phiên đã đóng
import com.bidvault.EXCEPTIONS.InvalidBidException;    // Import exception khi giá không hợp lệ

import java.time.LocalDateTime;    // Import kiểu ngày giờ hiện đại của Java
import java.util.ArrayList;        // Import ArrayList: danh sách động
import java.util.Collections;      // Import Collections: tạo unmodifiable list để bảo vệ dữ liệu
import java.util.List;             // Import interface List: kiểu tổng quát cho danh sách
import java.util.concurrent.CopyOnWriteArrayList; // Import thread-safe list cho danh sách observer
import java.util.concurrent.locks.ReentrantLock;  // Import khóa có thể tái nhập để đồng bộ bid

/**
 * Lớp Auction - trung tâm nghiệp vụ của toàn bộ hệ thống đấu giá.
 *
 * <p>Mỗi {@code Auction} đại diện cho một phiên đấu giá, bao gồm:</p>
 * <ul>
 *   <li>Quản lý vòng đời phiên: OPEN → RUNNING → FINISHED → PAID/CANCELED</li>
 *   <li>Nhận và kiểm tra giá đặt hợp lệ ({@link #placeBid(String, double)})</li>
 *   <li>Xử lý đồng thời (concurrency) với {@link ReentrantLock}</li>
 *   <li>Thông báo realtime cho tất cả Observer qua {@link com.bidvault.AUCTION_CORE.AuctionObserver}</li>
 *   <li>Anti-sniping: gia hạn phiên nếu có bid trong X giây cuối</li>
 * </ul>
 *
 * <p>Cây kế thừa:</p>
 * <pre>
 *   Entity → Auction
 * </pre>
 *
 * <p><b>Thread Safety:</b> {@code placeBid()} được bảo vệ bởi {@link ReentrantLock}
 * để tránh lost update và race condition khi nhiều Bidder đặt giá đồng thời.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see com.bidvault.AUCTION_CORE.BidTransaction
 * @see com.bidvault.AUCTION_CORE.AuctionObserver
 * @see AuctionStatus
 * @see AuctionManager
 */
public class Auction extends Entity { // Kế thừa Entity để có id, thời gian tạo/cập nhật

    /**
     * ID của sản phẩm ({@code Item}) đang được đấu giá trong phiên này.
     * Dùng String ID (không phải tham chiếu trực tiếp) để tránh circular reference khi serialize
     * và để phân tách rõ tầng dữ liệu.
     */
    private final String itemId; // ID sản phẩm đấu giá, bất biến

    /**
     * Giá cao nhất hiện tại của phiên đấu giá.
     *
     * <p>Khởi đầu bằng giá khởi điểm của {@code Item}. Được cập nhật mỗi khi có bid hợp lệ.
     * Được bảo vệ bởi {@link #bidLock} để tránh race condition.</p>
     *
     * <p>{@code volatile} đảm bảo mọi thread đọc giá trị mới nhất mà không cần lock
     * (chỉ ghi trong critical section).</p>
     */
    private volatile double currentPrice; // Giá hiện tại cao nhất; volatile để đọc không cần khóa

    /**
     * ID của Bidder đang dẫn đầu phiên (đặt giá cao nhất hợp lệ).
     * {@code null} nếu chưa có ai đặt giá.
     *
     * <p>{@code volatile} để đảm bảo mọi thread thấy giá trị mới nhất.</p>
     */
    private volatile String currentWinnerId; // ID người đang dẫn đầu; null nếu chưa có bid

    /**
     * Thời điểm phiên bắt đầu nhận giá đặt (chuyển sang RUNNING).
     * Được gán khi gọi {@link #start()}.
     */
    private LocalDateTime startTime; // Thời gian bắt đầu thực tế của phiên, null nếu chưa start

    /**
     * Thời điểm phiên dự kiến kết thúc.
     * Có thể bị thay đổi bởi cơ chế Anti-sniping ({@link #extendTime(int)}).
     *
     * <p>{@code volatile} vì {@code extendTime()} có thể được gọi từ thread khác.</p>
     */
    private volatile LocalDateTime endTime; // Thời gian kết thúc dự kiến; volatile vì anti-sniping có thể thay đổi

    /**
     * Trạng thái hiện tại của phiên đấu giá.
     *
     * @see AuctionStatus
     */
    private volatile AuctionStatus status; // Trạng thái phiên; volatile để nhiều thread đọc được

    /**
     * Danh sách toàn bộ lịch sử đặt giá của phiên, theo thứ tự thời gian.
     * Dùng {@link ArrayList} vì chỉ thêm, không xóa giữa chừng.
     * Được bảo vệ bởi {@link #bidLock} khi ghi.
     */
    private final List<BidTransaction> bidHistory; // Lịch sử tất cả bid hợp lệ, chỉ ghi trong critical section

    /**
     * Danh sách các Observer đang theo dõi phiên đấu giá này.
     *
     * <p>Dùng {@link CopyOnWriteArrayList} vì:</p>
     * <ul>
     *   <li>Việc thông báo (iterate) xảy ra thường xuyên</li>
     *   <li>Việc thêm/xóa observer xảy ra ít hơn</li>
     *   <li>Thread-safe mà không cần khóa khi đọc</li>
     * </ul>
     */
    private final List<AuctionObserver> observers; // Danh sách observer; CopyOnWriteArrayList để thread-safe

    /**
     * Khóa độc quyền để đồng bộ hóa thao tác đặt giá.
     *
     * <p>Dùng {@link ReentrantLock} thay vì {@code synchronized} vì:</p>
     * <ul>
     *   <li>Cho phép tryLock() với timeout (tránh deadlock)</li>
     *   <li>Linh hoạt hơn, tường minh hơn</li>
     *   <li>Hỗ trợ fairness (ưu tiên thread chờ lâu nhất)</li>
     * </ul>
     */
    private final ReentrantLock bidLock; // Khóa bảo vệ critical section (placeBid)

    /**
     * Số giây phiên được gia hạn thêm mỗi lần Anti-sniping kích hoạt.
     *
     * <p>Nếu có bid trong vòng {@code ANTI_SNIPE_WINDOW_SECONDS} giây cuối,
     * phiên được gia hạn thêm {@code antiSnipingExtensionSeconds} giây.</p>
     *
     * <p>Mặc định: 60 giây. Admin/Seller có thể cấu hình qua constructor.</p>
     */
    private final int antiSnipingExtensionSeconds; // Số giây gia hạn mỗi lần anti-sniping kích hoạt

    /**
     * Cửa sổ thời gian (giây) cuối phiên để phát hiện "snipe" (bid chớp nhoáng).
     * Nếu có bid trong khoảng này trước khi kết thúc → gia hạn phiên.
     */
    private static final int ANTI_SNIPE_WINDOW_SECONDS = 30; // 30 giây cuối: phát hiện bid snipe

    /**
     * Constructor chính: tạo phiên đấu giá mới với cấu hình mặc định.
     *
     * <p>Anti-sniping extension mặc định: 60 giây.</p>
     *
     * @param itemId      ID sản phẩm đưa ra đấu giá, không được null
     * @param startPrice  Giá khởi điểm, phải > 0
     * @param endTime     Thời điểm kết thúc dự kiến, phải sau thời điểm hiện tại
     */

    /**
     * Constructor dùng để TÁI TẠO Auction từ DB (có ID cụ thể).
     * Chỉ AuctionRepository được phép dùng constructor này.
     *
     * @param id         ID lấy từ DB
     * @param itemId     ID sản phẩm
     * @param startPrice Giá hiện tại (lấy từ DB)
     * @param endTime    Thời gian kết thúc
     */
    public Auction(String id, String itemId, double startPrice, LocalDateTime endTime) {
        this(itemId, startPrice, endTime, 60);
        this.id = id; // Ghi đè UUID tự sinh bằng ID thật từ DB
    }

    public Auction(String itemId, double startPrice, LocalDateTime endTime) { // Constructor mặc định: anti-snipe 60 giây
        this(itemId, startPrice, endTime, 60); // Gọi constructor đầy đủ với giá trị anti-snipe mặc định
    }

    /**
     * Constructor đầy đủ: tạo phiên đấu giá với cấu hình anti-sniping tùy chỉnh.
     *
     * @param itemId                      ID sản phẩm đưa ra đấu giá, không được null
     * @param startPrice                  Giá khởi điểm, phải > 0
     * @param endTime                     Thời điểm kết thúc dự kiến, phải sau hiện tại
     * @param antiSnipingExtensionSeconds Số giây gia hạn khi phát hiện snipe, >= 0
     */
    public Auction(String itemId, double startPrice, // Constructor đầy đủ: nhận cả cấu hình anti-snipe
                   LocalDateTime endTime, int antiSnipingExtensionSeconds) {
        super(); // Gọi Entity() để sinh UUID tự động và gán createdAt/updatedAt
        this.itemId = itemId;                                           // Gán ID sản phẩm
        this.currentPrice = startPrice;                                 // Giá hiện tại = giá khởi điểm ban đầu
        this.currentWinnerId = null;                                    // Chưa có ai đặt giá
        this.endTime = endTime;                                         // Gán thời gian kết thúc dự kiến
        this.startTime = null;                                          // Chưa bắt đầu, startTime chưa có
        this.status = AuctionStatus.OPEN;                               // Trạng thái ban đầu: OPEN
        this.bidHistory = new ArrayList<>();                            // Khởi tạo danh sách lịch sử bid rỗng
        this.observers = new CopyOnWriteArrayList<>();                  // Khởi tạo danh sách observer thread-safe
        this.bidLock = new ReentrantLock(true);                    // Tạo khóa có fairness (ưu tiên thread chờ lâu)
        this.antiSnipingExtensionSeconds = antiSnipingExtensionSeconds; // Gán số giây gia hạn anti-snipe
    }

    /**
     * Đặt giá vào phiên đấu giá - đây là nghiệp vụ cốt lõi nhất của hệ thống.
     *
     * <p>Toàn bộ thao tác diễn ra trong một critical section được bảo vệ bởi
     * {@link ReentrantLock} để đảm bảo chính xác khi nhiều Bidder đặt giá đồng thời.</p>
     *
     * <p>Luồng xử lý:</p>
     * <ol>
     *   <li>Kiểm tra phiên đang RUNNING (nếu không → {@link AuctionClosedException})</li>
     *   <li>Kiểm tra amount > currentPrice (nếu không → {@link InvalidBidException})</li>
     *   <li>Kiểm tra không phải chính người đang dẫn đầu đặt lại</li>
     *   <li>Tạo {@link BidTransaction} mới, đánh dấu winning</li>
     *   <li>Cập nhật currentPrice, currentWinnerId</li>
     *   <li>Cập nhật trạng thái winning của bid cũ</li>
     *   <li>Kiểm tra Anti-sniping</li>
     *   <li>Thông báo cho tất cả Observer</li>
     * </ol>
     *
     * @param bidderId ID của Bidder đặt giá, không được null
     * @param amount   Số tiền muốn đặt
     * @return {@code true} nếu bid được chấp nhận thành công
     * @throws AuctionClosedException nếu phiên không ở trạng thái RUNNING
     * @throws InvalidBidException    nếu amount <= currentPrice hoặc bidderId không hợp lệ
     */
    public boolean placeBid(String bidderId, double amount) // Đặt giá: nghiệp vụ quan trọng nhất, thread-safe
            throws AuctionClosedException, InvalidBidException {

        bidLock.lock(); // Lấy khóa trước khi vào critical section; chỉ một thread được thực thi đoạn này
        try {
            if (status != AuctionStatus.RUNNING) { // Kiểm tra phiên có đang nhận giá không
                throw new AuctionClosedException( // Ném ngoại lệ nếu phiên không ở trạng thái RUNNING
                        "Phiên đấu giá " + getId() + " không ở trạng thái RUNNING. Trạng thái hiện tại: " + status
                );
            }

            if (bidderId == null || bidderId.isBlank()) { // Kiểm tra ID người đặt giá hợp lệ
                throw new InvalidBidException("ID người đặt giá không được null hoặc rỗng."); // Lỗi dữ liệu đầu vào
            }

            if (amount <= currentPrice) { // Kiểm tra giá đặt có cao hơn giá hiện tại không
                throw new InvalidBidException( // Ném ngoại lệ nếu giá không cao hơn
                        "Giá đặt " + amount + " phải lớn hơn giá hiện tại " + currentPrice
                );
            }

            if (bidderId.equals(currentWinnerId)) { // Kiểm tra người dẫn đầu có tự đặt lại không
                throw new InvalidBidException( // Ngăn người đang dẫn đầu đẩy giá lên mà không có đối thủ
                        "Người đang dẫn đầu không thể đặt giá tiếp cho đến khi có người khác vượt qua."
                );
            }

            double previousPrice = this.currentPrice; // Lưu giá cũ để tạo BidEvent sau

            BidTransaction newTransaction = new BidTransaction(getId(), bidderId, amount); // Tạo giao dịch mới
            newTransaction.setWinning(true); // Đánh dấu bid này đang dẫn đầu

            if (!bidHistory.isEmpty()) { // Nếu đã có bid trước đó
                BidTransaction previousWinner = findCurrentWinningTransaction(); // Tìm bid đang thắng hiện tại
                if (previousWinner != null) { // Nếu tìm thấy bid đang thắng cũ
                    previousWinner.setWinning(false); // Đánh dấu bid cũ không còn dẫn đầu nữa
                }
            }

            bidHistory.add(newTransaction); // Thêm giao dịch mới vào lịch sử phiên
            this.currentPrice = amount;     // Cập nhật giá hiện tại lên giá vừa đặt
            this.currentWinnerId = bidderId; // Cập nhật người dẫn đầu mới
            markUpdated(); // Đánh dấu phiên đã được cập nhật (từ Entity)

            checkAntiSniping(); // Kiểm tra và kích hoạt anti-sniping nếu bid trong gian cuối

            BidEvent event = new BidEvent(getId(), newTransaction, previousPrice, amount); // Tạo sự kiện thông báo
            notifyObservers(event); // Thông báo cho tất cả observer (giao diện, auto-bid engine, ...)

            return true; // Bid được chấp nhận thành công

        } finally {
            bidLock.unlock(); // LUÔN giải phóng khóa, dù có exception hay không
        }
    }

    /**
     * Bắt đầu phiên đấu giá: chuyển trạng thái từ OPEN sang RUNNING.
     *
     * <p>Sau khi gọi {@code start()}, phiên bắt đầu nhận giá đặt từ Bidder.
     * Phương thức này thường được gọi bởi {@link AuctionManager#scheduleAuctionEnd(Auction)}
     * theo lịch đã đặt, hoặc bởi Seller/Admin thủ công.</p>
     *
     * <p>Nếu phiên không ở trạng thái OPEN, phương thức bỏ qua (idempotent).</p>
     */
    public void start() { // Bắt đầu phiên đấu giá, chuyển OPEN -> RUNNING
        if (status != AuctionStatus.OPEN) { // Chỉ chuyển nếu đang OPEN
            return; // Bỏ qua nếu phiên đã ở trạng thái khác (tránh lỗi khi gọi trùng)
        }
        this.startTime = LocalDateTime.now(); // Ghi lại thời điểm thực sự bắt đầu
        this.status = AuctionStatus.RUNNING; // Chuyển sang RUNNING: bắt đầu nhận giá
        markUpdated(); // Đánh dấu phiên đã được cập nhật
        notifyStatusChange(AuctionStatus.RUNNING); // Thông báo tất cả observer về thay đổi trạng thái
    }

    /**
     * Kết thúc phiên đấu giá: chuyển trạng thái từ RUNNING sang FINISHED.
     *
     * <p>Sau khi gọi {@code finish()}:</p>
     * <ul>
     *   <li>Phiên không nhận giá đặt mới nữa</li>
     *   <li>Người thắng được xác định qua {@link #getCurrentWinnerId()}</li>
     *   <li>Hệ thống chờ xử lý thanh toán → chuyển sang PAID hoặc CANCELED</li>
     * </ul>
     *
     * <p>Thường được gọi tự động bởi {@link AuctionManager} theo lịch ({@code ScheduledExecutorService}).</p>
     */
    public void finish() { // Kết thúc phiên đấu giá, chuyển RUNNING -> FINISHED
        bidLock.lock(); // Lấy khóa để đảm bảo không có bid nào đang xử lý đồng thời
        try {
            if (status != AuctionStatus.RUNNING) { // Chỉ kết thúc nếu đang RUNNING
                return; // Bỏ qua nếu trạng thái không hợp lệ (đã finish hoặc cancel)
            }
            this.status = AuctionStatus.FINISHED; // Chuyển sang FINISHED: ngừng nhận giá
            markUpdated(); // Đánh dấu phiên đã được cập nhật
            notifyStatusChange(AuctionStatus.FINISHED); // Thông báo observer về kết thúc phiên
        } finally {
            bidLock.unlock(); // Giải phóng khóa dù có exception hay không
        }
    }

    /**
     * Hủy phiên đấu giá: chuyển sang trạng thái CANCELED.
     *
     * <p>Phiên có thể bị hủy khi:</p>
     * <ul>
     *   <li>Seller thu hồi sản phẩm</li>
     *   <li>Admin can thiệp do vi phạm</li>
     *   <li>Không có ai đặt giá sau khi hết thời gian</li>
     * </ul>
     *
     * <p>Có thể hủy từ trạng thái OPEN hoặc RUNNING. Không thể hủy khi FINISHED hoặc PAID.</p>
     */
    public void cancel() { // Hủy phiên đấu giá
        bidLock.lock(); // Lấy khóa để đảm bảo tính nhất quán khi hủy
        try {
            if (status == AuctionStatus.FINISHED || status == AuctionStatus.PAID) { // Không thể hủy nếu đã xong
                return; // Bỏ qua vì phiên đã hoàn tất, không thể hoàn tác
            }
            this.status = AuctionStatus.CANCELED; // Chuyển sang CANCELED
            markUpdated(); // Đánh dấu phiên đã được cập nhật
            notifyStatusChange(AuctionStatus.CANCELED); // Thông báo observer về hủy phiên
        } finally {
            bidLock.unlock(); // Giải phóng khóa
        }
    }

    /**
     * Gia hạn thêm thời gian cho phiên đấu giá (cơ chế Anti-sniping).
     *
     * <p>Được gọi tự động bởi {@link #checkAntiSniping()} khi phát hiện bid trong
     * {@link #ANTI_SNIPE_WINDOW_SECONDS} giây cuối trước khi kết thúc.</p>
     *
     * <p>Ví dụ: phiên kết thúc lúc 20:00:00, có bid lúc 19:59:50 →
     * {@code extendTime(60)} → phiên kết thúc mới: 20:01:00.</p>
     *
     * @param seconds Số giây cần gia hạn thêm, phải > 0
     */
    public void extendTime(int seconds) { // Gia hạn thêm giây cho phiên (anti-sniping)
        if (seconds <= 0) { // Kiểm tra số giây hợp lệ
            return; // Bỏ qua nếu số giây gia hạn không dương
        }
        this.endTime = this.endTime.plusSeconds(seconds); // Cộng thêm số giây vào thời gian kết thúc
        markUpdated(); // Đánh dấu phiên đã được cập nhật
        notifyExtension(seconds); // Thông báo observer để cập nhật đồng hồ đếm ngược trên giao diện
    }

    /**
     * Kiểm tra phiên đấu giá có đang hoạt động không.
     *
     * @return {@code true} nếu trạng thái là RUNNING
     */
    public boolean isActive() { // Kiểm tra nhanh phiên có đang nhận giá không
        return status == AuctionStatus.RUNNING; // Chỉ RUNNING mới được coi là đang hoạt động
    }

    /**
     * Đăng ký một Observer mới để nhận thông báo sự kiện của phiên này.
     *
     * <p>Phương thức thread-safe nhờ {@link CopyOnWriteArrayList}.</p>
     *
     * @param observer Observer muốn đăng ký, không được null
     */
    public void addObserver(AuctionObserver observer) { // Đăng ký observer vào danh sách theo dõi
        if (observer != null && !observers.contains(observer)) { // Kiểm tra không null và chưa có trong danh sách
            observers.add(observer); // Thêm observer vào danh sách
        }
    }

    /**
     * Hủy đăng ký một Observer, ngừng nhận thông báo từ phiên này.
     *
     * @param observer Observer muốn hủy đăng ký
     */
    public void removeObserver(AuctionObserver observer) { // Hủy đăng ký observer
        observers.remove(observer); // Xóa observer khỏi danh sách theo dõi
    }

    /**
     * Thông báo cho tất cả Observer về một sự kiện đặt giá mới.
     *
     * <p>Được gọi từ {@link #placeBid(String, double)} sau khi bid hợp lệ được chấp nhận.</p>
     *
     * <p>Lặp qua danh sách observer an toàn nhờ {@link CopyOnWriteArrayList}:
     * snapshot tại thời điểm gọi, không bị ảnh hưởng nếu observer được thêm/xóa đồng thời.</p>
     *
     * @param event Sự kiện chứa đầy đủ thông tin về bid vừa xảy ra
     */
    public void notifyObservers(BidEvent event) { // Thông báo tất cả observer về bid mới
        for (AuctionObserver observer : observers) { // Duyệt qua tất cả observer đang đăng ký
            try {
                observer.onBidPlaced(event); // Gọi callback của từng observer; try-catch để lỗi 1 observer không làm hỏng phần còn lại
            } catch (Exception e) { // Bắt mọi ngoại lệ từ observer để không làm crash phiên
                System.err.println("Lỗi khi thông báo observer " + observer.getClass().getSimpleName() // In tên class bị lỗi
                        + ": " + e.getMessage()); // In thông điệp lỗi để debug
            }
        }
    }

    /**
     * Kiểm tra và kích hoạt cơ chế Anti-sniping nếu cần.
     *
     * <p>Được gọi trong {@link #placeBid(String, double)} sau khi chấp nhận bid.
     * Nếu bid xảy ra trong {@link #ANTI_SNIPE_WINDOW_SECONDS} giây cuối trước {@code endTime},
     * phiên được tự động gia hạn thêm {@link #antiSnipingExtensionSeconds} giây.</p>
     *
     * <p>Phải được gọi trong critical section (khi đang giữ {@link #bidLock}).</p>
     */
    private void checkAntiSniping() { // Kiểm tra anti-sniping, chỉ gọi trong critical section
        LocalDateTime now = LocalDateTime.now(); // Lấy thời điểm hiện tại để so sánh
        LocalDateTime antiSnipeThreshold = endTime.minusSeconds(ANTI_SNIPE_WINDOW_SECONDS); // Tính ngưỡng anti-snipe

        if (now.isAfter(antiSnipeThreshold) && now.isBefore(endTime)) { // Bid xảy ra trong cửa sổ anti-snipe
            extendTime(antiSnipingExtensionSeconds); // Gia hạn phiên thêm số giây đã cấu hình
        }
    }

    /**
     * Thông báo cho tất cả Observer về sự thay đổi trạng thái phiên.
     *
     * @param newStatus Trạng thái mới của phiên
     */
    private void notifyStatusChange(AuctionStatus newStatus) { // Thông báo observer khi trạng thái phiên thay đổi
        for (AuctionObserver observer : observers) { // Duyệt qua tất cả observer
            try {
                observer.onAuctionStatusChanged(this, newStatus); // Gọi callback thay đổi trạng thái
            } catch (Exception e) { // Bắt lỗi từ observer để không làm hỏng luồng chính
                System.err.println("Lỗi khi thông báo thay đổi trạng thái cho observer: " + e.getMessage()); // Log lỗi
            }
        }
    }

    /**
     * Thông báo cho tất cả Observer về việc phiên được gia hạn.
     *
     * @param extraSeconds Số giây phiên vừa được gia hạn thêm
     */
    private void notifyExtension(int extraSeconds) { // Thông báo observer khi phiên được gia hạn (anti-sniping)
        for (AuctionObserver observer : observers) { // Duyệt qua tất cả observer
            try {
                observer.onAuctionExtended(this, extraSeconds); // Gọi callback gia hạn phiên
            } catch (Exception e) { // Bắt lỗi từ observer để không làm hỏng luồng chính
                System.err.println("Lỗi khi thông báo gia hạn cho observer: " + e.getMessage()); // Log lỗi
            }
        }
    }

    /**
     * Tìm giao dịch đang dẫn đầu hiện tại trong lịch sử bid.
     *
     * <p>Duyệt ngược từ cuối danh sách vì bid mới nhất thường là bid thắng,
     * tối ưu hóa hiệu năng trong trường hợp phổ biến.</p>
     *
     * @return {@link BidTransaction} đang có {@code isWinning() == true}, hoặc {@code null} nếu chưa có bid
     */
    private BidTransaction findCurrentWinningTransaction() { // Tìm giao dịch đang dẫn đầu trong lịch sử
        for (int i = bidHistory.size() - 1; i >= 0; i--) { // Duyệt ngược từ bid mới nhất
            if (bidHistory.get(i).isWinning()) { // Kiểm tra bid này có đang thắng không
                return bidHistory.get(i); // Trả về ngay khi tìm thấy
            }
        }
        return null; // Không có bid nào đang thắng (chưa có bid)
    }

    /**
     * Lấy ID sản phẩm đang được đấu giá trong phiên này.
     *
     * @return Chuỗi ID sản phẩm, không bao giờ null
     */
    public String getItemId() { // Getter: trả về ID sản phẩm
        return itemId; // Trả về ID sản phẩm đang đấu giá
    }

    /**
     * Lấy giá cao nhất hiện tại của phiên đấu giá.
     *
     * <p>Vì {@code volatile}, có thể đọc an toàn từ mọi thread mà không cần khóa.</p>
     *
     * @return Giá hiện tại, luôn >= giá khởi điểm
     */
    public double getCurrentPrice() { // Getter: trả về giá hiện tại (thread-safe đọc)
        return currentPrice; // Trả về giá cao nhất hiện tại
    }

    /**
     * Lấy ID của Bidder đang dẫn đầu phiên.
     *
     * @return ID Bidder đang thắng, hoặc {@code null} nếu chưa có ai đặt giá
     */
    public String getCurrentWinnerId() { // Getter: trả về ID người đang dẫn đầu
        return currentWinnerId; // Trả về ID người đặt giá cao nhất, hoặc null
    }

    /** Dùng khi restore auction từ DB — set lại currentWinnerId đã lưu. */
    public void setCurrentWinnerId(String winnerId) {
        this.currentWinnerId = winnerId;
    }

    /**
     * Lấy thời điểm phiên thực sự bắt đầu (chuyển sang RUNNING).
     *
     * @return {@link LocalDateTime} lúc start, hoặc {@code null} nếu chưa bắt đầu
     */
    public LocalDateTime getStartTime() { // Getter: trả về thời gian bắt đầu thực tế
        return startTime; // Trả về thời gian bắt đầu, null nếu chưa start
    }

    /**
     * Set startTime thủ công — dùng khi Seller lên lịch phiên trong tương lai.
     * Không ảnh hưởng đến status; chỉ lưu thông tin để DB ghi lại.
     */
    public void setStartTime(LocalDateTime time) {
        this.startTime = time;
    }

    /**
     * Lấy thời điểm phiên dự kiến kết thúc (có thể đã bị gia hạn bởi anti-sniping).
     *
     * @return {@link LocalDateTime} thời điểm kết thúc hiện tại
     */
    public LocalDateTime getEndTime() { // Getter: trả về thời gian kết thúc (có thể đã gia hạn)
        return endTime; // Trả về thời gian kết thúc, có thể đã được extend
    }

    /**
     * Lấy trạng thái hiện tại của phiên đấu giá.
     *
     * @return {@link AuctionStatus} trạng thái hiện tại
     */
    public AuctionStatus getStatus() { // Getter: trả về trạng thái phiên
        return status; // Trả về trạng thái hiện tại (OPEN, RUNNING, FINISHED, PAID, CANCELED)
    }

    /**
     * Lấy toàn bộ lịch sử đặt giá của phiên dưới dạng danh sách bất biến.
     *
     * <p>Trả về unmodifiable list để ngăn code bên ngoài sửa trực tiếp danh sách nội bộ
     * (bảo vệ tính đóng gói - Encapsulation).</p>
     *
     * @return Danh sách {@link BidTransaction} theo thứ tự thời gian, không bao giờ null
     */
    public List<BidTransaction> getBidHistory() { // Getter: trả về lịch sử bid bảo vệ bởi unmodifiable wrapper
        return Collections.unmodifiableList(bidHistory); // Bọc bằng unmodifiableList để tránh sửa từ bên ngoài
    }

    /**
     * In thông tin tổng quan của phiên đấu giá ra console.
     *
     * <p>Hiển thị: id, itemId, giá hiện tại, người dẫn đầu, trạng thái, thời gian kết thúc,
     * số lượng bid đã thực hiện.</p>
     */
    @Override // Bắt buộc override vì Entity khai báo abstract printInfo()
    public void printInfo() { // In thông tin phiên đấu giá ra console
        System.out.println("Auction{"); // Bắt đầu in thông tin
        System.out.println("  id             = " + getId()); // In ID phiên
        System.out.println("  itemId         = " + itemId); // In ID sản phẩm
        System.out.printf( "  currentPrice   = %.2f%n", currentPrice); // In giá hiện tại
        System.out.println("  currentWinner  = " + (currentWinnerId != null ? currentWinnerId : "Chưa có")); // In người dẫn đầu
        System.out.println("  status         = " + status); // In trạng thái phiên
        System.out.println("  endTime        = " + endTime); // In thời gian kết thúc
        System.out.println("  totalBids      = " + bidHistory.size()); // In tổng số bid đã đặt
        System.out.println("}"); // Kết thúc in thông tin
    }

    /**
     * Trả về chuỗi mô tả ngắn gọn phiên đấu giá, hữu ích khi debug.
     *
     * @return Chuỗi dạng {@code "Auction{id='...', status=..., currentPrice=..., currentWinnerId='...'}"}
     */
    @Override // Ghi đè toString() từ Object
    public String toString() { // Phương thức mô tả ngắn gọn phiên đấu giá
        return "Auction{" +                                              // Bắt đầu chuỗi
                "id='" + getId() + '\'' +                                // Thêm ID phiên
                ", status=" + status +                                   // Thêm trạng thái
                ", currentPrice=" + currentPrice +                       // Thêm giá hiện tại
                ", currentWinnerId='" + currentWinnerId + '\'' +         // Thêm người dẫn đầu
                ", endTime=" + endTime +                                 // Thêm thời gian kết thúc
                '}';                                                     // Kết thúc chuỗi
    }
}