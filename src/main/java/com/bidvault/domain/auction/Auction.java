package com.bidvault.domain.auction;

import com.bidvault.domain.base.Entity;
import com.bidvault.exception.AuctionClosedException;
import com.bidvault.exception.InvalidBidException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Lớp Auction — trung tâm nghiệp vụ của toàn bộ hệ thống đấu giá.
 *
 * <p><b>Mục đích:</b> Đại diện cho một phiên đấu giá, quản lý toàn bộ vòng đời:
 * OPEN → RUNNING → FINISHED / CANCELED. Đây là lớp có logic phức tạp nhất
 * vì phải xử lý đồng thời nhiều Bidder đặt giá cùng lúc.</p>
 *
 * <p><b>Thread Safety (An toàn đa luồng):</b>
 * <ul>
 *   <li>{@code bidLock} — ReentrantLock(true) bảo vệ critical section trong placeBid()</li>
 *   <li>{@code volatile} — đảm bảo currentPrice, currentWinnerId, endTime, status
 *       được đọc giá trị mới nhất ngay cả khi không có lock</li>
 *   <li>{@code CopyOnWriteArrayList} — cho phép thêm/xóa Observer an toàn trong khi
 *       vòng lặp notifyObservers() đang chạy</li>
 * </ul>
 * </p>
 *
 * <p><b>Anti-sniping:</b>
 * Nếu có bid trong 30 giây cuối phiên → tự động gia hạn thêm 60 giây.
 * Ngăn chiến lược "bid vào giây cuối" để giành lợi thế không công bằng.</p>
 *
 * @see BidTransaction
 * @see AuctionObserver
 * @see AuctionStatus
 */
public class Auction extends Entity {

    /** ID sản phẩm (Item) đang được đấu giá. Bất biến sau khi tạo. */
    private final String itemId;

    /**
     * Giá cao nhất hiện tại (VNĐ). {@code volatile} vì nhiều thread đọc liên tục
     * để hiển thị lên UI mà không cần khóa — chỉ ghi trong bidLock.
     */
    private volatile double currentPrice;

    /**
     * ID của Bidder đang dẫn đầu. null nếu chưa có bid nào.
     * {@code volatile} — đảm bảo các thread khác đọc giá trị mới nhất ngay lập tức.
     */
    private volatile String currentWinnerId;

    /** Thời điểm phiên thực sự bắt đầu (khi gọi start()). null = chưa bắt đầu. */
    private LocalDateTime startTime;

    /**
     * Thời điểm dự kiến kết thúc phiên. {@code volatile} vì anti-sniping có thể
     * gia hạn thêm (endTime = endTime + N giây) trong khi UI thread đang đọc.
     */
    private volatile LocalDateTime endTime;

    /**
     * Trạng thái hiện tại của phiên. {@code volatile} vì AuctionScheduler (thread nền)
     * gọi finish() trong khi UI thread đang đọc status để hiển thị.
     */
    private volatile AuctionStatus status;

    /**
     * Lịch sử toàn bộ bid hợp lệ, sắp xếp theo thứ tự thời gian.
     * Chỉ được sửa trong critical section của bidLock → không cần concurrent collection.
     */
    private final List<BidTransaction> bidHistory;

    /**
     * Danh sách Observer đang lắng nghe sự kiện phiên này.
     * {@code CopyOnWriteArrayList} vì:
     * - ClientHandler (network thread) đăng ký/hủy đăng ký bất cứ lúc nào
     * - notifyObservers() lặp qua list trong khi network thread có thể đang thêm/xóa
     * - CopyOnWriteArrayList cho phép iterate an toàn mà không ConcurrentModificationException
     */
    private final List<AuctionObserver> observers;

    /**
     * Khóa đảm bảo chỉ một thread được đặt giá tại một thời điểm.
     * {@code ReentrantLock(true)} — fair lock: thread nào chờ lâu hơn được ưu tiên trước,
     * tránh starvation (một thread bị đẩy mãi xuống dù chờ lâu).
     */
    private final ReentrantLock bidLock;

    /**
     * Số giây gia hạn thêm mỗi lần anti-sniping kích hoạt.
     * Mặc định 60 giây, có thể tùy chỉnh qua constructor.
     */
    private final int antiSnipingExtensionSeconds;

    /**
     * Cửa sổ thời gian (giây) cuối phiên để phát hiện bid snipe.
     * Mặc định 30 giây: bid trong 30s cuối → kích hoạt anti-sniping.
     * Hằng số static vì áp dụng đồng nhất cho mọi phiên đấu giá.
     */
    private static final int ANTI_SNIPE_WINDOW_SECONDS = 30;

    /**
     * Constructor tái tạo Auction từ DB với ID cụ thể.
     *
     * <p>Được {@code AuctionRepository.mapRow()} sử dụng khi load từ ResultSet.
     * Sau khi tạo, AuctionRepository còn gọi start()/finish()/cancel() tùy theo
     * cột {@code status} trong DB để đưa về đúng trạng thái.</p>
     *
     * @param id         UUID từ DB
     * @param itemId     ID sản phẩm liên kết
     * @param startPrice Giá khởi điểm (= currentPrice ban đầu)
     * @param endTime    Thời điểm kết thúc
     */
    public Auction(String id, String itemId, double startPrice, LocalDateTime endTime) {
        this(itemId, startPrice, endTime, 60); // Gọi constructor chính với antiSnipingExtension = 60s
        this.id = id; // Ghi đè UUID đã tự sinh bằng ID từ DB
    }

    /**
     * Tạo Auction mới với anti-sniping mặc định 60 giây.
     * Dùng khi Seller tạo phiên qua {@code AuctionService.createAuction()}.
     *
     * @param itemId     ID sản phẩm
     * @param startPrice Giá khởi điểm
     * @param endTime    Thời điểm kết thúc
     */
    public Auction(String itemId, double startPrice, LocalDateTime endTime) {
        this(itemId, startPrice, endTime, 60); // Mặc định gia hạn 60s khi anti-snipe kích hoạt
    }

    /**
     * Constructor chính — tạo Auction với cấu hình anti-sniping tùy chỉnh.
     *
     * @param itemId                      ID sản phẩm
     * @param startPrice                  Giá khởi điểm — currentPrice ban đầu
     * @param endTime                     Thời điểm kết thúc
     * @param antiSnipingExtensionSeconds Số giây gia hạn khi anti-sniping kích hoạt
     */
    public Auction(String itemId, double startPrice, LocalDateTime endTime, int antiSnipingExtensionSeconds) {
        super();                   // Entity() — tự sinh UUID, set createdAt, updatedAt
        this.itemId                       = itemId;
        this.currentPrice                = startPrice;   // Ban đầu = giá khởi điểm, chưa có bid
        this.currentWinnerId             = null;         // Chưa có ai dẫn đầu
        this.endTime                     = endTime;
        this.startTime                   = null;         // null = chưa bắt đầu
        this.status                      = AuctionStatus.OPEN; // Bắt đầu ở OPEN
        this.bidHistory                  = new ArrayList<>();   // Lịch sử rỗng
        this.observers                   = new CopyOnWriteArrayList<>(); // Thread-safe Observer list
        this.bidLock                     = new ReentrantLock(true);     // Fair lock
        this.antiSnipingExtensionSeconds = antiSnipingExtensionSeconds;
    }

    /**
     * Đặt giá vào phiên đấu giá — nghiệp vụ cốt lõi nhất, thread-safe.
     *
     * <p><b>Luồng xử lý:</b>
     * <pre>
     *   1. Khóa bidLock (chỉ 1 thread vào được tại một thời điểm)
     *   2. Kiểm tra phiên đang RUNNING
     *   3. Validate bidderId không rỗng
     *   4. Validate amount > currentPrice
     *   5. Kiểm tra bidder hiện tại không đang dẫn đầu (không bid tiếp khi đang thắng)
     *   6. Tạo BidTransaction mới, đánh dấu isWinning=true
     *   7. Hủy isWinning của bid cũ (nếu có)
     *   8. Thêm vào bidHistory, cập nhật currentPrice + currentWinnerId
     *   9. Kiểm tra anti-sniping (gia hạn nếu cần)
     *  10. Notify tất cả Observer (ClientHandler, AuctionService...)
     *  11. Mở khóa (trong finally — đảm bảo luôn mở dù có exception)
     * </pre>
     * </p>
     *
     * @param bidderId ID Bidder đặt giá — không được null/rỗng
     * @param amount   Số tiền muốn đặt (VNĐ)
     * @return {@code true} nếu bid được chấp nhận
     * @throws AuctionClosedException nếu phiên không ở trạng thái RUNNING
     * @throws InvalidBidException    nếu amount <= currentPrice, hoặc bidderId không hợp lệ,
     *                                 hoặc bidder đang là người dẫn đầu
     */
    public boolean placeBid(String bidderId, double amount)
            throws AuctionClosedException, InvalidBidException {
        bidLock.lock(); // === Bắt đầu critical section — chỉ 1 thread vào được ===
        try {
            // [1] Kiểm tra phiên đang RUNNING — không cho bid khi OPEN/FINISHED/CANCELED/PAID
            if (status != AuctionStatus.RUNNING)
                throw new AuctionClosedException("Phiên " + getId() + " không ở trạng thái RUNNING. Hiện tại: " + status);

            // [2] Validate bidderId — null/rỗng là bug của caller
            if (bidderId == null || bidderId.isBlank())
                throw new InvalidBidException("ID người đặt giá không được null hoặc rỗng.");

            // [3] Validate amount — phải cao hơn giá hiện tại để tạo ra cạnh tranh
            if (amount <= currentPrice)
                throw new InvalidBidException("Giá đặt " + amount + " phải lớn hơn giá hiện tại " + currentPrice);

            // [4] Người đang dẫn đầu không được bid thêm — không có ý nghĩa vì họ đã đang thắng
            if (bidderId.equals(currentWinnerId))
                throw new InvalidBidException("Người đang dẫn đầu không thể đặt giá tiếp cho đến khi có người khác vượt qua.");

            double previousPrice = this.currentPrice; // Lưu giá cũ để tạo BidEvent

            // [5] Tạo giao dịch bid mới — MANUAL vì người dùng tự đặt tay (AUTO sẽ dùng constructor khác)
            BidTransaction newTransaction = new BidTransaction(getId(), bidderId, amount);
            newTransaction.setWinning(true); // Đây là bid đang dẫn đầu

            // [6] Hủy trạng thái dẫn đầu của bid cũ (nếu có) — chỉ 1 bid được isWinning=true
            if (!bidHistory.isEmpty()) {
                BidTransaction previousWinner = findCurrentWinningTransaction(); // Tìm bid đang thắng
                if (previousWinner != null) previousWinner.setWinning(false);    // Đánh dấu không còn thắng
            }

            // [7] Lưu giao dịch mới + cập nhật trạng thái phiên
            bidHistory.add(newTransaction);
            this.currentPrice    = amount;    // Cập nhật giá mới nhất
            this.currentWinnerId = bidderId;  // Cập nhật người dẫn đầu
            markUpdated();                    // Ghi nhận thời điểm thay đổi

            // [8] Kiểm tra anti-sniping — nếu bid trong 30s cuối, gia hạn thêm 60s
            checkAntiSniping();

            // [9] Thông báo tất cả Observer: UI cập nhật giá, ClientHandler gửi push đến Client
            notifyObservers(new BidEvent(getId(), newTransaction, previousPrice, amount));
            return true;

        } finally {
            bidLock.unlock(); // === Luôn mở khóa dù có exception — tránh deadlock ===
        }
    }

    /**
     * Bắt đầu phiên đấu giá: chuyển OPEN → RUNNING.
     *
     * <p>Được {@code AuctionRepository.mapRow()} gọi khi load phiên có status=RUNNING từ DB,
     * và được {@code AuctionScheduler.tick()} gọi khi đến giờ mở phiên OPEN.</p>
     */
    public void start() {
        if (status != AuctionStatus.OPEN) return; // Chỉ start nếu đang OPEN
        this.startTime = LocalDateTime.now();      // Ghi nhận thời điểm bắt đầu thực tế
        this.status    = AuctionStatus.RUNNING;    // Chuyển sang trạng thái nhận giá
        markUpdated();
        notifyStatusChange(AuctionStatus.RUNNING); // Thông báo Observer (UI, ClientHandler)
    }

    /**
     * Kết thúc phiên: chuyển RUNNING → FINISHED.
     *
     * <p>Được gọi bởi {@code AuctionScheduler.tick()} khi hết giờ,
     * hoặc Seller nhấn "Kết thúc phiên" trong ManageItemsController.</p>
     */
    public void finish() {
        bidLock.lock(); // Lock để ngăn bid mới trong khi đang finish
        try {
            if (status != AuctionStatus.RUNNING) return; // Chỉ finish nếu đang RUNNING
            this.status = AuctionStatus.FINISHED;
            markUpdated();
            notifyStatusChange(AuctionStatus.FINISHED);
        } finally {
            bidLock.unlock();
        }
    }

    /**
     * Hủy phiên đấu giá — từ OPEN hoặc RUNNING sang CANCELED.
     *
     * <p>Không thể hủy phiên đã FINISHED hoặc PAID.
     * Được gọi khi Admin hoặc Seller nhấn "Hủy phiên".</p>
     */
    public void cancel() {
        bidLock.lock(); // Lock để ngăn bid mới trong khi đang cancel
        try {
            // Không thể hủy phiên đã hoàn thành hoặc thanh toán xong
            if (status == AuctionStatus.FINISHED || status == AuctionStatus.PAID) return;
            this.status = AuctionStatus.CANCELED;
            markUpdated();
            notifyStatusChange(AuctionStatus.CANCELED);
        } finally {
            bidLock.unlock();
        }
    }

    /**
     * Gia hạn thêm thời gian cho phiên (Anti-sniping mechanism).
     *
     * <p>Được gọi bởi {@link #checkAntiSniping()} tự động, hoặc Admin có thể gọi thủ công.</p>
     *
     * @param seconds Số giây gia hạn — phải > 0, sẽ bỏ qua nếu <= 0
     */
    public void extendTime(int seconds) {
        if (seconds <= 0) return; // Không gia hạn âm hoặc 0
        this.endTime = this.endTime.plusSeconds(seconds); // Đẩy thời gian kết thúc ra xa hơn
        markUpdated();
        notifyExtension(seconds); // Thông báo Observer về việc gia hạn
    }

    /** @return {@code true} nếu phiên đang nhận giá (RUNNING). */
    public boolean isActive() { return status == AuctionStatus.RUNNING; }

    /**
     * Đăng ký Observer để nhận thông báo sự kiện của phiên.
     * Không đăng ký trùng: kiểm tra {@code contains()} trước khi {@code add()}.
     *
     * @param observer Observer muốn đăng ký — null sẽ bị bỏ qua
     */
    public void addObserver(AuctionObserver observer) {
        if (observer != null && !observers.contains(observer)) observers.add(observer);
    }

    /**
     * Hủy đăng ký Observer (khi ClientHandler ngắt kết nối hoặc đổi phiên).
     */
    public void removeObserver(AuctionObserver observer) { observers.remove(observer); }

    /**
     * Thông báo tất cả Observer về bid mới.
     * Mỗi Observer được gọi trong try-catch riêng để lỗi của 1 Observer
     * không ngăn các Observer khác nhận được thông báo.
     *
     * @param event Thông tin về bid vừa xảy ra
     */
    public void notifyObservers(BidEvent event) {
        for (AuctionObserver observer : observers) { // CopyOnWriteArrayList — an toàn khi iterate
            try {
                observer.onBidPlaced(event); // Gọi callback của từng Observer
            } catch (Exception e) {
                // Log lỗi nhưng không throw — không để 1 Observer bị lỗi hỏng cả chuỗi
                System.err.println("Lỗi khi thông báo observer " + observer.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
    }

    /**
     * Kiểm tra và kích hoạt anti-sniping nếu bid xảy ra trong cửa sổ cuối phiên.
     *
     * <p><b>Logic:</b> Nếu thời điểm bid nằm trong khoảng
     * [endTime - 30s, endTime] → gia hạn thêm 60s.
     * Điều này ngăn chiến lược bid vào giây cuối.</p>
     */
    private void checkAntiSniping() {
        LocalDateTime now = LocalDateTime.now();
        // Mốc bắt đầu cửa sổ anti-snipe (30s trước khi kết thúc)
        LocalDateTime antiSnipeThreshold = endTime.minusSeconds(ANTI_SNIPE_WINDOW_SECONDS);

        // Chỉ gia hạn nếu bid xảy ra trong cửa sổ [threshold, endTime)
        if (now.isAfter(antiSnipeThreshold) && now.isBefore(endTime))
            extendTime(antiSnipingExtensionSeconds); // Gia hạn thêm (mặc định 60s)
    }

    /**
     * Thông báo Observer về thay đổi trạng thái phiên.
     * Mỗi Observer được wrap trong try-catch riêng để an toàn.
     */
    private void notifyStatusChange(AuctionStatus newStatus) {
        for (AuctionObserver observer : observers) {
            try {
                observer.onAuctionStatusChanged(this, newStatus);
            } catch (Exception e) {
                System.err.println("Lỗi khi thông báo thay đổi trạng thái: " + e.getMessage());
            }
        }
    }

    /**
     * Thông báo Observer về việc phiên được gia hạn (anti-sniping hoặc thủ công).
     */
    private void notifyExtension(int extraSeconds) {
        for (AuctionObserver observer : observers) {
            try {
                observer.onAuctionExtended(this, extraSeconds);
            } catch (Exception e) {
                System.err.println("Lỗi khi thông báo gia hạn: " + e.getMessage());
            }
        }
    }

    /**
     * Tìm giao dịch đang dẫn đầu trong lịch sử bid.
     * Duyệt ngược từ cuối (bid mới nhất) để tìm nhanh hơn.
     *
     * @return BidTransaction đang isWinning=true, hoặc null nếu bidHistory rỗng
     */
    private BidTransaction findCurrentWinningTransaction() {
        // Duyệt ngược từ phần tử cuối (bid mới nhất) — bid mới nhất có xác suất cao là đang thắng
        for (int i = bidHistory.size() - 1; i >= 0; i--) {
            if (bidHistory.get(i).isWinning()) return bidHistory.get(i);
        }
        return null; // Không tìm thấy (chưa có bid, hoặc dữ liệu bất nhất)
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    /** @return ID sản phẩm đang được đấu giá. */
    public String getItemId() { return itemId; }

    /** @return Giá cao nhất hiện tại (VNĐ). */
    public double getCurrentPrice() { return currentPrice; }

    /** @return ID Bidder đang dẫn đầu, hoặc {@code null} nếu chưa có bid. */
    public String getCurrentWinnerId() { return currentWinnerId; }

    /**
     * Khôi phục currentWinnerId khi tái tạo Auction từ DB.
     * Chỉ AuctionRepository được gọi setter này.
     */
    public void setCurrentWinnerId(String winnerId) { this.currentWinnerId = winnerId; }

    /** @return Thời điểm phiên thực sự bắt đầu (null nếu chưa gọi start()). */
    public LocalDateTime getStartTime() { return startTime; }

    /** Gán startTime thủ công — dùng khi tái tạo từ DB. */
    public void setStartTime(LocalDateTime time) { this.startTime = time; }

    /** @return Thời điểm kết thúc phiên (có thể bị gia hạn bởi anti-sniping). */
    public LocalDateTime getEndTime() { return endTime; }

    /** @return Trạng thái hiện tại: OPEN / RUNNING / FINISHED / PAID / CANCELED. */
    public AuctionStatus getStatus() { return status; }

    /**
     * @return Lịch sử toàn bộ bid hợp lệ theo thứ tự thời gian — danh sách read-only.
     * Wrap bằng Collections.unmodifiableList để tránh caller sửa ngoài ý muốn.
     */
    public List<BidTransaction> getBidHistory() { return Collections.unmodifiableList(bidHistory); }

    /** In thông tin tổng quan phiên đấu giá ra console. */
    @Override
    public void printInfo() {
        System.out.println("Auction{");
        System.out.println("  id           = " + getId());
        System.out.println("  itemId       = " + itemId);
        System.out.printf( "  currentPrice = %.2f%n", currentPrice);
        System.out.println("  winner       = " + (currentWinnerId != null ? currentWinnerId : "Chưa có"));
        System.out.println("  status       = " + status);
        System.out.println("  endTime      = " + endTime);
        System.out.println("  totalBids    = " + bidHistory.size());
        System.out.println("}");
    }

    /** @return Chuỗi tóm tắt Auction{id, status, currentPrice, winner}. */
    @Override
    public String toString() {
        return "Auction{id='" + getId() + "', status=" + status
                + ", currentPrice=" + currentPrice + ", winner='" + currentWinnerId + "'}";
    }
}
