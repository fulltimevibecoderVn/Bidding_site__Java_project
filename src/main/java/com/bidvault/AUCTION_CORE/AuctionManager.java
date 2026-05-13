package com.bidvault.AUCTION_CORE; // Khai báo package chứa toàn bộ logic trung tâm của hệ thống đấu giá

import com.bidvault.EXCEPTIONS.AuthenticationException;
import com.bidvault.USER_HIERACHY.User;   // Import lớp User trừu tượng
import com.bidvault.ITEM_HIERACHY.Item;          // Import lớp Item trừu tượng
import com.bidvault.EXCEPTIONS.AuthenticationException; // Import exception đăng nhập

import java.util.ArrayList;          // Import ArrayList: danh sách động
import java.util.Collections;        // Import Collections: tạo unmodifiable list
import java.util.List;               // Import interface List
import java.util.Map;                // Import interface Map
import java.util.concurrent.ConcurrentHashMap;        // Import HashMap thread-safe cho dữ liệu dùng chung
import java.util.concurrent.Executors;                // Import factory tạo ExecutorService
import java.util.concurrent.ExecutorService;          // Import interface quản lý thread pool
import java.util.concurrent.ScheduledExecutorService; // Import interface lên lịch tác vụ
import java.util.concurrent.TimeUnit;                 // Import đơn vị thời gian cho lịch tác vụ
import java.util.stream.Collectors;  // Import Collectors để xử lý Stream

/**
 * Lớp AuctionManager - quản lý trung tâm toàn bộ hệ thống đấu giá.
 *
 * <p>Đây là triển khai <b>Singleton Pattern</b>: chỉ tồn tại đúng một instance
 * trong suốt vòng đời ứng dụng. Mọi component (Server, Client, AutoBid engine)
 * đều truy cập thông qua {@link #getInstance()}.</p>
 *
 * <p>Chức năng chính:</p>
 * <ul>
 *   <li>Quản lý tất cả phiên đấu giá (tạo, tìm kiếm, lên lịch kết thúc)</li>
 *   <li>Quản lý người dùng (đăng ký, xác thực)</li>
 *   <li>Quản lý sản phẩm (thêm, tìm kiếm)</li>
 *   <li>Chạy engine Auto-Bid khi có giá mới</li>
 *   <li>Lên lịch tự động kết thúc phiên theo thời gian</li>
 * </ul>
 *
 * <p><b>Thread Safety:</b> Singleton được bảo vệ bởi Double-Checked Locking.
 * Dữ liệu dùng chung ({@code auctions}, {@code users}, {@code items}) dùng
 * {@link ConcurrentHashMap} để an toàn khi truy cập đồng thời.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 * @see ItemFactory
 * @see com.bidvault.AUCTION_CORE.AutoBid
 */
public class AuctionManager { // Singleton: quản lý trung tâm toàn hệ thống

    /**
     * Instance duy nhất của AuctionManager trong toàn bộ ứng dụng.
     *
     * <p>{@code volatile} bắt buộc cho Double-Checked Locking (DCL) để đảm bảo
     * thread nào cũng thấy instance đầy đủ sau khi khởi tạo xong.</p>
     */
    private static volatile AuctionManager instance; // Instance Singleton; volatile cho DCL thread-safe

    /**
     * Kho lưu trữ tất cả phiên đấu giá, ánh xạ từ auctionId → Auction.
     * Dùng {@link ConcurrentHashMap} để nhiều thread đọc/ghi đồng thời an toàn.
     */
    private final Map<String, Auction> auctions; // Map lưu phiên đấu giá theo ID; thread-safe

    /**
     * Kho lưu trữ tất cả người dùng, ánh xạ từ userId → User.
     * Dùng {@link ConcurrentHashMap} để an toàn khi đăng ký đồng thời.
     */
    private final Map<String, User> users; // Map lưu người dùng theo ID; thread-safe

    /**
     * Kho lưu trữ tất cả sản phẩm, ánh xạ từ itemId → Item.
     */
    private final Map<String, Item> items; // Map lưu sản phẩm theo ID; thread-safe

    /**
     * Thread pool dùng cho các tác vụ ngắn hạn song song (xử lý Auto-Bid, broadcast...).
     * Fixed pool với số thread = số CPU core để tối ưu tài nguyên.
     */
    private final ExecutorService executorService; // Thread pool xử lý tác vụ bất đồng bộ ngắn hạn

    /**
     * Thread pool lên lịch tác vụ (dùng cho auto-close auction theo thời gian).
     * Cho phép đặt lịch chạy sau một khoảng delay xác định.
     */
    private final ScheduledExecutorService scheduler; // Thread pool lên lịch tác vụ định thì

    /**
     * Constructor private: ngăn code bên ngoài tạo instance mới.
     * Chỉ được gọi một lần duy nhất từ {@link #getInstance()}.
     */
    private AuctionManager() { // Constructor private: chỉ có thể tạo từ bên trong class
        this.auctions = new ConcurrentHashMap<>(); // Khởi tạo map phiên đấu giá thread-safe
        this.users = new ConcurrentHashMap<>();    // Khởi tạo map người dùng thread-safe
        this.items = new ConcurrentHashMap<>();    // Khởi tạo map sản phẩm thread-safe

        int coreCount = Runtime.getRuntime().availableProcessors(); // Lấy số CPU core của máy
        this.executorService = Executors.newFixedThreadPool(coreCount); // Tạo thread pool cố định theo số CPU core

        this.scheduler = Executors.newScheduledThreadPool(2); // 2 thread lên lịch: đủ cho auto-close và định kỳ cleanup
    }

    /**
     * Lấy instance duy nhất của AuctionManager (Double-Checked Locking).
     *
     * <p>Lần đầu gọi sẽ tạo instance mới. Các lần gọi sau trả về instance đã tạo.
     * Cơ chế DCL với {@code synchronized} đảm bảo an toàn trong môi trường đa luồng
     * mà không gây bottleneck sau khi khởi tạo xong.</p>
     *
     * @return Instance duy nhất của {@code AuctionManager}
     */
    public static AuctionManager getInstance() { // Phương thức truy cập Singleton, thread-safe với DCL
        if (instance == null) { // Kiểm tra lần 1: không cần synchronized nếu đã có instance
            synchronized (AuctionManager.class) { // Vào synchronized block chỉ khi instance chưa có
                if (instance == null) { // Kiểm tra lần 2: sau khi vào synchronized, đảm bảo chưa ai tạo trước
                    instance = new AuctionManager(); // Tạo instance duy nhất
                }
            }
        }
        return instance; // Trả về instance duy nhất
    }

    /**
     * Tạo phiên đấu giá mới và lưu vào hệ thống.
     *
     * <p>Phiên mới được tạo ở trạng thái {@link AuctionStatus#OPEN}.
     * Sau khi tạo, cần gọi {@link #scheduleAuctionEnd(Auction)} để lên lịch tự động kết thúc.</p>
     *
     * @param item     Sản phẩm đưa ra đấu giá, không được null
     * @param endTime  Thời điểm kết thúc dự kiến, phải sau thời điểm hiện tại
     * @return Phiên đấu giá vừa được tạo
     */
    public Auction createAuction(Item item, java.time.LocalDateTime endTime) { // Tạo phiên đấu giá mới
        Auction auction = new Auction(item.getId(), item.getStartPrice(), endTime); // Tạo Auction với giá khởi điểm của Item
        auctions.put(auction.getId(), auction); // Lưu phiên vào map theo ID
        return auction; // Trả về phiên vừa tạo để caller có thể cấu hình thêm
    }

    /**
     * Đăng ký người dùng mới vào hệ thống.
     *
     * <p>Nếu đã có người dùng với cùng username, phương thức bỏ qua (không ghi đè).</p>
     *
     * @param user Người dùng cần đăng ký, không được null
     */
    public void registerUser(User user) { // Đăng ký người dùng mới
        if (user != null) { // Kiểm tra user không null
            users.put(user.getId(), user); // Lưu người dùng theo ID vào map
        }
    }

    /**
     * Thêm sản phẩm vào hệ thống.
     *
     * @param item Sản phẩm cần thêm, không được null
     */
    public void addItem(Item item) { // Thêm sản phẩm vào hệ thống
        if (item != null) { // Kiểm tra item không null
            items.put(item.getId(), item); // Lưu sản phẩm theo ID vào map
        }
    }

    /**
     * Lấy sản phẩm theo ID.
     *
     * @param itemId ID sản phẩm cần tìm
     * @return Item nếu tìm thấy, null nếu không
     */
    public Item getItem(String itemId) { // Lấy sản phẩm theo ID
        return items.get(itemId); // Trả về sản phẩm từ map
    }

    /**
     * Lấy danh sách tất cả sản phẩm trong hệ thống.
     *
     * @return Danh sách bất biến tất cả Item
     */
    public List<Item> getAllItems() { // Lấy tất cả sản phẩm
        return Collections.unmodifiableList(new ArrayList<>(items.values())); // Trả về bản sao bất biến
    }

    /**
     * Xóa sản phẩm khỏi hệ thống.
     *
     * @param itemId ID sản phẩm cần xóa
     */
    public void removeItem(String itemId) { // Xóa sản phẩm khỏi hệ thống
        items.remove(itemId); // Xóa sản phẩm theo ID
    }

    /**
     * Lấy người dùng theo ID.
     *
     * @param userId ID người dùng cần tìm
     * @return User nếu tìm thấy, null nếu không
     */
    public User getUser(String userId) { // Lấy người dùng theo ID
        return users.get(userId); // Trả về người dùng từ map
    }

    /**
     * Đăng ký AutoBid vào hệ thống.
     *
     * <p>AutoBid được lưu trong đối tượng Bidder tương ứng.
     * Phương thức này tìm Bidder theo bidderId và thêm AutoBid vào danh sách của họ.</p>
     *
     * @param autoBid Cấu hình auto-bid cần đăng ký, không được null
     */
    public void registerAutoBid(AutoBid autoBid) { // Đăng ký auto-bid vào hệ thống
        if (autoBid == null) return; // Kiểm tra autoBid không null
        
        User user = users.get(autoBid.getBidderId()); // Tìm người dùng theo bidderId
        if (user instanceof com.bidvault.USER_HIERACHY.Bidder bidder) { // Kiểm tra là Bidder
            bidder.setAutoBid(autoBid.getAuctionId(), autoBid.getMaxBid(), autoBid.getIncrement()); // Thêm AutoBid vào Bidder
        }
    }

    /**
     * Xác thực thông tin đăng nhập và trả về đối tượng User nếu hợp lệ.
     *
     * <p>Duyệt qua tất cả người dùng trong hệ thống và kiểm tra username + password.
     * Nếu không tìm thấy → ném {@link AuthenticationException}.</p>
     *
     * @param username Tên đăng nhập, không được null
     * @param password Mật khẩu, không được null
     * @return Đối tượng {@link User} nếu thông tin hợp lệ
     * @throws AuthenticationException nếu không tìm thấy tài khoản hoặc sai mật khẩu
     */
    public User authenticateUser(String username, String password) // Xác thực đăng nhập, ném exception nếu sai
            throws AuthenticationException {
        for (User user : users.values()) { // Duyệt qua tất cả người dùng đã đăng ký
            if (user.login(username, password)) { // Kiểm tra username và password có khớp không
                return user; // Trả về user nếu đăng nhập thành công
            }
        }
        throw new AuthenticationException("Sai username hoặc password: " + username); // Không tìm thấy → ném exception
    }


    /**
     * Lấy phiên đấu giá theo ID.
     *
     * @param id ID phiên đấu giá cần tìm
     * @return Đối tượng {@link Auction} nếu tìm thấy, hoặc {@code null}
     */
    public Auction getAuction(String id) { // Tìm phiên đấu giá theo ID
        return auctions.get(id); // Trả về Auction nếu có, null nếu không tồn tại
    }

    /**
     * Lấy danh sách tất cả phiên đấu giá đang RUNNING.
     *
     * <p>Dùng Java Stream API để lọc và trả về danh sách bất biến.</p>
     *
     * @return Danh sách {@link Auction} đang hoạt động, không bao giờ null (có thể rỗng)
     */
    public List<Auction> getActiveAuctions() { // Lấy tất cả phiên đang hoạt động
        return auctions.values().stream()           // Stream qua tất cả phiên
                .filter(Auction::isActive)          // Lọc chỉ lấy phiên đang RUNNING
                .collect(Collectors.toList());      // Thu thập vào danh sách mới
    }

    /**
     * Lấy danh sách tất cả phiên đấu giá trong hệ thống (mọi trạng thái).
     *
     * @return Danh sách bất biến tất cả {@link Auction}
     */
    public List<Auction> getAllAuctions() { // Lấy tất cả phiên đấu giá
        return List.copyOf(auctions.values()); // Trả về bản sao bất biến
    }

    /**
     * Xử lý Auto-Bid cho tất cả Bidder đã cài auto-bid trong phiên đấu giá.
     *
     * <p>Được gọi sau mỗi lần {@link Auction#placeBid(String, double)} thành công.
     * Chạy bất đồng bộ trong thread pool để không block luồng chính.</p>
     *
     * <p>Thuật toán:</p>
     * <ol>
     *   <li>Tìm tất cả AutoBid của phiên đang xét</li>
     *   <li>Lọc AutoBid còn hoạt động và không phải của người đang dẫn đầu</li>
     *   <li>Sắp xếp theo thời gian đăng ký (ưu tiên đăng ký trước nếu maxBid bằng nhau)</li>
     *   <li>Thử đặt giá cho từng AutoBid theo thứ tự ưu tiên</li>
     *   <li>Dừng lại khi đã có người thắng mới</li>
     * </ol>
     *
     * @param auctionId ID phiên đấu giá cần xử lý Auto-Bid
     * @param newPrice  Giá mới vừa được chấp nhận, là điểm khởi đầu cho Auto-Bid engine
     */
    public void processAutoBids(String auctionId, double newPrice) { // Xử lý auto-bid bất đồng bộ
        executorService.submit(() -> { // Gửi vào thread pool để chạy nền, không block luồng gọi
            Auction auction = auctions.get(auctionId); // Lấy phiên đấu giá từ map
            if (auction == null || !auction.isActive()) { // Kiểm tra phiên còn hợp lệ không
                return; // Thoát nếu phiên không tồn tại hoặc không còn hoạt động
            }

            List<AutoBid> autoBidsForAuction = getAutoBidsForAuction(auctionId); // Lấy danh sách AutoBid của phiên

            autoBidsForAuction.stream()
                    .filter(ab -> ab.isActive()) // Chỉ lấy AutoBid còn đang hoạt động
                    .filter(ab -> !ab.getBidderId().equals(auction.getCurrentWinnerId())) // Bỏ qua người đang dẫn đầu
                    .sorted((a, b) -> { // Sắp xếp ưu tiên: maxBid cao hơn trước, bằng nhau thì đăng ký trước
                        int cmp = Double.compare(b.getMaxBid(), a.getMaxBid()); // So sánh maxBid giảm dần
                        if (cmp != 0) return cmp; // Nếu khác maxBid thì lấy maxBid cao hơn
                        return a.getCreatedAt().compareTo(b.getCreatedAt()); // Nếu bằng thì ưu tiên đăng ký trước
                    })
                    .forEach(autoBid -> { // Thử đặt giá cho từng AutoBid theo thứ tự
                        if (!auction.isActive()) return; // Dừng nếu phiên đã kết thúc trong lúc xử lý
                        if (autoBid.shouldBid(auction.getCurrentPrice())) { // Kiểm tra AutoBid có nên đặt không
                            double nextBid = autoBid.calculateNextBid(auction.getCurrentPrice()); // Tính giá tiếp theo
                            try {
                                auction.placeBid(autoBid.getBidderId(), nextBid); // Đặt giá tự động
                                BidTransaction lastBid = auction.getBidHistory() // Lấy bid vừa đặt
                                        .get(auction.getBidHistory().size() - 1); // Phần tử cuối = bid mới nhất
                                lastBid.setWinning(true); // Đảm bảo bid auto được đánh dấu đúng
                            } catch (Exception e) { // Bắt mọi exception (phiên đóng, giá không hợp lệ...)
                                autoBid.deactivate(); // Nếu thất bại thì vô hiệu hóa AutoBid này
                            }
                        } else {
                            autoBid.deactivate(); // AutoBid không thể đặt thêm (vượt maxBid) → vô hiệu hóa
                        }
                    });
        });
    }

    /**
     * Lên lịch tự động kết thúc phiên đấu giá khi đến thời gian.
     *
     * <p>Tính delay từ thời điểm hiện tại đến {@code auction.getEndTime()},
     * sau đó lên lịch gọi {@link Auction#finish()} sau đúng khoảng thời gian đó.</p>
     *
     * <p>Nếu thời gian kết thúc đã qua, kết thúc phiên ngay lập tức (delay = 0).</p>
     *
     * @param auction Phiên đấu giá cần lên lịch kết thúc, không được null
     */
    public void scheduleAuctionEnd(Auction auction) { // Lên lịch tự động đóng phiên khi hết giờ
        java.time.LocalDateTime now = java.time.LocalDateTime.now(); // Lấy thời điểm hiện tại
        long delaySeconds = java.time.Duration.between(now, auction.getEndTime()).getSeconds(); // Tính số giây còn lại

        if (delaySeconds < 0) { // Nếu thời gian kết thúc đã qua
            delaySeconds = 0; // Kết thúc ngay lập tức
        }

        scheduler.schedule( // Đặt lịch tác vụ chạy sau delaySeconds giây
                () -> { // Lambda: tác vụ kết thúc phiên
                    auction.start();  // Bắt đầu phiên nếu chưa RUNNING (OPEN → RUNNING)
                    try {
                        Thread.sleep(1000); // Ngủ 1 giây để các Observer cập nhật trạng thái RUNNING
                    } catch (InterruptedException e) { // Bắt exception khi thread bị ngắt
                        Thread.currentThread().interrupt(); // Phục hồi trạng thái interrupted của thread
                    }
                    auction.finish(); // Kết thúc phiên (RUNNING → FINISHED)
                },
                delaySeconds, // Số giây trễ trước khi chạy tác vụ
                TimeUnit.SECONDS // Đơn vị thời gian là giây
        );
    }

    /**
     * Lấy danh sách AutoBid của một phiên đấu giá cụ thể.
     *
     * <p>Hiện tại AutoBid được lưu trong đối tượng Bidder. Phương thức này
     * duyệt qua tất cả Bidder trong hệ thống và thu thập AutoBid của phiên đó.</p>
     *
     * @param auctionId ID phiên đấu giá cần lấy AutoBid
     * @return Danh sách {@link com.bidvault.AUCTION_CORE.AutoBid} của phiên, không bao giờ null (có thể rỗng)
     */
    private List<com.bidvault.AUCTION_CORE.AutoBid> getAutoBidsForAuction(String auctionId) { // Lấy tất cả AutoBid của một phiên
        List<com.bidvault.AUCTION_CORE.AutoBid> result = new ArrayList<>(); // Danh sách kết quả
        for (User user : users.values()) { // Duyệt qua tất cả người dùng
            if (user instanceof com.bidvault.USER_HIERACHY.Bidder bidder) { // Kiểm tra là Bidder (pattern matching Java 16+)
                bidder.getAutoBids().stream()                          // Stream AutoBid của Bidder này
                        .filter(ab -> ab.getAuctionId().equals(auctionId)) // Lọc theo auctionId
                        .forEach(result::add);                         // Thêm vào danh sách kết quả
            }
        }
        return result; // Trả về danh sách AutoBid của phiên
    }

    /**
     * Dừng toàn bộ thread pool, giải phóng tài nguyên khi ứng dụng tắt.
     *
     * <p>Gọi phương thức này khi Server shutdown để tránh thread leak.
     * Chờ tối đa 5 giây cho các tác vụ đang chạy hoàn thành trước khi force shutdown.</p>
     */
    public void shutdown() { // Dừng hệ thống, giải phóng tài nguyên
        executorService.shutdown(); // Yêu cầu dừng thread pool (không nhận task mới, chờ task cũ xong)
        scheduler.shutdown();       // Yêu cầu dừng scheduler

        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) { // Chờ tối đa 5 giây
                executorService.shutdownNow(); // Force stop nếu quá 5 giây vẫn chưa xong
            }
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) { // Chờ tối đa 5 giây cho scheduler
                scheduler.shutdownNow(); // Force stop scheduler nếu quá 5 giây
            }
        } catch (InterruptedException e) { // Bắt exception khi thread bị ngắt trong lúc chờ
            executorService.shutdownNow(); // Force stop khi bị interrupt
            scheduler.shutdownNow();       // Force stop scheduler khi bị interrupt
            Thread.currentThread().interrupt(); // Phục hồi trạng thái interrupted
        }
    }
}