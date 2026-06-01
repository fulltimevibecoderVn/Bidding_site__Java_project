package com.bidvault.service;

import com.bidvault.domain.auction.Auction;
import com.bidvault.domain.auction.AuctionStatus;
import com.bidvault.repository.AuctionRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Scheduler chạy nền, tự động đóng phiên đấu giá khi hết giờ.
 *
 * <p><b>Vai trò:</b> "Đồng hồ báo thức" của hệ thống — mỗi 30 giây,
 * scheduler đánh thức và kiểm tra xem có phiên nào hết giờ chưa.
 * Nếu có, tự động kết thúc phiên đó (gọi finishAuction).</p>
 *
 * <p><b>Singleton Pattern với Double-Checked Locking:</b>
 * Chỉ 1 scheduler chạy toàn ứng dụng — không để 2 scheduler cùng
 * đóng 1 phiên gây conflict.</p>
 *
 * <p><b>Daemon Thread:</b> Thread scheduler được đánh dấu là daemon,
 * nghĩa là JVM sẽ tự tắt nó khi tất cả user thread kết thúc.
 * Không cần gọi stop() thủ công khi ứng dụng tắt.</p>
 *
 * <p><b>Luồng hoạt động:</b>
 * <pre>
 *   App.start() → AuctionScheduler.getInstance().start()
 *   ↓ (sau 5 giây delay)
 *   tick() mỗi 30 giây:
 *     → auctionRepo.findActive() (đọc DB, lấy phiên RUNNING)
 *     → Duyệt từng phiên: nếu endTime đã qua → finishAuction()
 *     → Fallback nếu finishAuction thất bại: auction.finish() + repo.update()
 * </pre>
 * </p>
 */
public class AuctionScheduler {

    /**
     * Instance duy nhất của Singleton.
     * {@code volatile} bắt buộc cho Double-Checked Locking đúng đắn:
     * ngăn CPU reorder lệnh gán trước khi constructor hoàn tất.
     */
    private static volatile AuctionScheduler instance;

    /**
     * Executor Service chạy task định kỳ trên một thread duy nhất.
     *
     * <p><b>Tại sao single thread?</b> Chỉ cần 1 thread để đóng phiên.
     * Nhiều thread hơn sẽ gây race condition (2 thread cùng đóng 1 phiên).
     * Single thread đảm bảo tick() chạy tuần tự, an toàn.</p>
     *
     * <p><b>ScheduledExecutorService:</b> Cho phép lập lịch task chạy
     * định kỳ (scheduleAtFixedRate). Thay thế cho Thread.sleep() trong
     * vòng lặp vô tận — robust hơn, không bị lệch thời gian.</p>
     */
    private final ScheduledExecutorService executor;

    /**
     * Repository đọc danh sách phiên từ DB.
     * Dùng riêng cho Scheduler để tránh conflict với AuctionService.
     */
    private final AuctionRepository auctionRepo;

    /**
     * Service xử lý nghiệp vụ kết thúc phiên và quản lý cache.
     * Scheduler ủy thác logic finish cho AuctionService để đảm bảo
     * cả cache lẫn DB đều được cập nhật nhất quán.
     */
    private final AuctionService auctionService;

    /**
     * Constructor private — ngăn tạo AuctionScheduler từ bên ngoài (Singleton).
     *
     * <p>Tạo executor với lambda factory: mỗi thread được đặt tên "auction-scheduler"
     * (dễ debug trong thread dump) và được set làm daemon thread.</p>
     */
    private AuctionScheduler() {
        this.auctionRepo    = new AuctionRepository();       // Kết nối DB để đọc phiên
        this.auctionService = AuctionService.getInstance();  // Service xử lý finish

        // Tạo single-thread executor với custom thread factory
        // Lambda r -> { ... } là ThreadFactory — được gọi mỗi khi executor cần tạo thread mới
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "auction-scheduler"); // Đặt tên thread để dễ debug
            t.setDaemon(true); // Daemon: JVM tự tắt thread này khi app đóng — không cần stop() thủ công
            return t;
        });
    }

    /**
     * Trả về instance duy nhất của {@code AuctionScheduler} theo Double-Checked Locking.
     *
     * <p><b>Tại sao 2 lần check null?</b>
     * Lần 1 (không lock): nhanh, tránh synchronized khi instance đã có.
     * Lần 2 (trong lock): an toàn khi 2 thread đều qua lần 1 lúc instance chưa có.</p>
     *
     * @return instance singleton đã được khởi tạo
     */
    public static AuctionScheduler getInstance() {
        if (instance == null) {                           // Lần 1: kiểm tra nhanh không lock
            synchronized (AuctionScheduler.class) {       // Lock class để chỉ 1 thread tạo instance
                if (instance == null) {                   // Lần 2: kiểm tra lại trong lock (thread-safe)
                    instance = new AuctionScheduler();    // Tạo instance duy nhất
                }
            }
        }
        return instance; // Trả về instance đã sẵn có
    }

    /**
     * Bắt đầu chạy scheduler với lịch cố định.
     *
     * <p><b>scheduleAtFixedRate(task, delay, period, unit):</b>
     * <ul>
     *   <li>{@code this::tick} — method reference, task cần chạy định kỳ</li>
     *   <li>{@code 5} — delay ban đầu: chờ 5 giây trước lần chạy đầu tiên
     *       (cho phép ứng dụng init xong trước khi scheduler bắt đầu)</li>
     *   <li>{@code 30} — period: chạy lại mỗi 30 giây</li>
     *   <li>{@code TimeUnit.SECONDS} — đơn vị thời gian</li>
     * </ul>
     * </p>
     *
     * <p><b>Gọi ở đâu:</b> App.start() sau khi seed dữ liệu và mở cửa sổ login.</p>
     */
    public void start() {
        // Đặt lịch: chạy tick() sau 5 giây, rồi lặp lại mỗi 30 giây
        executor.scheduleAtFixedRate(this::tick, 5, 30, TimeUnit.SECONDS);
        System.out.println("[Scheduler] Đã khởi động — kiểm tra phiên mỗi 30 giây.");
    }

    /**
     * Một lần "tick" — đơn vị công việc định kỳ của scheduler.
     *
     * <p><b>Luồng xử lý trong mỗi tick:</b>
     * <ol>
     *   <li>Đọc tất cả phiên RUNNING từ DB (findActive)</li>
     *   <li>Lấy thời điểm hiện tại (now)</li>
     *   <li>Duyệt từng phiên, bỏ qua nếu không phải RUNNING hoặc không có endTime</li>
     *   <li>Nếu now > endTime → phiên hết giờ → gọi finishAuction()</li>
     *   <li>Nếu finishAuction() thất bại (phiên không trong cache) → fallback trực tiếp</li>
     * </ol>
     * </p>
     *
     * <p><b>Xử lý lỗi:</b> Bọc toàn bộ trong try-catch bên ngoài để đảm bảo
     * exception không làm dừng scheduler (executor sẽ tiếp tục lần tick tiếp theo).</p>
     */
    private void tick() {
        try {
            // [1] Đọc tất cả phiên RUNNING từ DB — snapshot tại thời điểm này
            List<Auction> active = auctionRepo.findActive();
            LocalDateTime now    = LocalDateTime.now(); // Thời điểm hiện tại để so sánh endTime
            int closed = 0; // Đếm số phiên đã đóng trong lần tick này (để log)

            for (Auction dbAuction : active) {
                // [2] Bỏ qua phiên không phải RUNNING (đã finish/cancel trước đó)
                // findActive() có thể trả về phiên vừa được kết thúc bởi thread khác
                if (dbAuction.getStatus() != AuctionStatus.RUNNING) continue;

                // [3] Bỏ qua phiên không có endTime (phiên thủ công không tự kết thúc)
                if (dbAuction.getEndTime() == null) continue;

                // [4] Kiểm tra xem phiên đã hết giờ chưa
                // now.isAfter(endTime): true nếu thời điểm hiện tại SAU endTime
                if (now.isAfter(dbAuction.getEndTime())) {

                    // [5] Ưu tiên gọi finishAuction() qua service:
                    //     - Cập nhật Auction object trong auctionCache (domain object)
                    //     - Cập nhật DB (repo.update)
                    //     - Thông báo cho tất cả observers (ClientHandler)
                    try {
                        auctionService.finishAuction(dbAuction.getId());

                    } catch (Exception e) {
                        // [6] Fallback: finishAuction thất bại vì phiên không có trong cache
                        //     (đã evict, hoặc chưa từng được load vào cache)
                        //     → Tự gọi finish() trên object đọc từ DB + cập nhật DB trực tiếp
                        dbAuction.finish();                           // Chuyển trạng thái RUNNING → FINISHED
                        auctionRepo.update(dbAuction);                // Ghi trạng thái mới vào DB
                        auctionService.evictFromCache(dbAuction.getId()); // Xóa khỏi cache nếu còn sót
                    }

                    closed++; // Tăng bộ đếm phiên đã đóng
                    System.out.println("[Scheduler] Đã đóng phiên: " + dbAuction.getId()
                            + " | Giá: " + dbAuction.getCurrentPrice());
                }
            }

            // [7] Log tổng kết nếu có đóng phiên trong lần tick này
            if (closed > 0) {
                System.out.println("[Scheduler] Đã đóng " + closed + " phiên.");
            }
            // Nếu closed == 0 (không có phiên nào hết giờ) → không log để tránh spam

        } catch (Exception e) {
            // Bẫy exception toàn bộ tick() — tuyệt đối không để exception dừng scheduler
            // ScheduledExecutorService sẽ tự chạy tick() tiếp theo sau 30 giây
            System.err.println("[Scheduler] Lỗi khi tick: " + e.getMessage());
        }
    }

    /**
     * Dừng scheduler gracefully, hủy các task đang chờ.
     *
     * <p>Với daemon thread, phương thức này không bắt buộc phải gọi —
     * JVM tự tắt daemon khi app đóng. Tuy nhiên nên gọi trong unit test
     * hoặc khi muốn kiểm soát chính xác thời điểm tắt.</p>
     */
    public void stop() {
        executor.shutdown(); // Hủy lịch định kỳ, đợi task đang chạy hoàn thành
    }
}
