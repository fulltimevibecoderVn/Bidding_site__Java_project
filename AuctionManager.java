import java.time.LocalDateTime; // dùng để xử lý thời gian kết thúc auction
import java.util.*; // dùng cho Map, List, UUID
import java.util.concurrent.*; // dùng cho thread pool và concurrent map

class AuctionManager { // class quản lý toàn bộ hệ thống đấu giá

    private static volatile AuctionManager instance; // instance duy nhất (Singleton, volatile để thread-safe)
    /*
    volatile: đảm bảo tính nhất quán của biến instance giữa các thread
    AE mình chỉ muốn có 1 AuctionManager duy nhất trong suốt quá trình -> Dùng Singleton
    */

    private Map<String, Auction> auctions; // lưu danh sách auction theo id
    private Map<String, User> users; // lưu danh sách user theo id
    private Map<String, Item> items; // lưu danh sách item theo id

    private ExecutorService executorService; // thread pool xử lý task bất đồng bộ (auto bid,...)
    private ScheduledExecutorService scheduler; // thread pool để schedule task theo thời gian

    private AuctionManager() { // constructor private để không cho new từ ngoài (Singleton)

        auctions = new ConcurrentHashMap<>(); // khởi tạo map thread-safe cho auction
        users = new ConcurrentHashMap<>(); // khởi tạo map thread-safe cho user
        items = new ConcurrentHashMap<>(); // khởi tạo map thread-safe cho item
/*
ConcurrentHashMap: là một HashMap thread-safe, có thể được sử dụng bởi nhiều thread cùng lúc mà không gây ra lỗi
*/
        executorService = Executors.newFixedThreadPool(10); // tạo pool 10 thread cho xử lý async
        scheduler = Executors.newScheduledThreadPool(5); // tạo pool 5 thread cho scheduling
    }

    public static AuctionManager getInstance() { //lấy instance duy nhất
        if (instance == null) { // kiểm tra lần 1 (tránh lock không cần thiết)
            synchronized (AuctionManager.class) { // lock class để đảm bảo thread-safe
                if (instance == null) { // kiểm tra lần 2 (double-check)
                    instance = new AuctionManager(); // tạo instance nếu chưa có
                }
            }
        }
        return instance; // trả về instance
    }

    public void registerUser(User user) { // đăng ký user mới
        if (user == null) throw new IllegalArgumentException("User is null"); // kiểm tra null
        users.put(user.getId(), user); // lưu user vào map
    }

    public User authenticateUser(String username, String password) { // xác thực user
        for (User user : users.values()) { // duyệt tất cả user
            if (user.getUsername().equals(username)) { // so sánh username
                if (user.login(username, password)) { // gọi hàm login để check password
                    return user; // trả về user nếu đúng
                }
            }
        }
        return null; // trả về null nếu không tìm thấy
    }

    public void addItem(Item item) { // thêm item vào hệ thống
        if (item == null) throw new IllegalArgumentException("Item is null"); // kiểm tra null
        items.put(item.getId(), item); // lưu item vào map
    }

    public Auction createAuction(Item item, LocalDateTime endTime) { // tạo auction mới
        if (item == null) throw new IllegalArgumentException("Item is null"); // kiểm tra null

        Auction auction = new Auction(UUID.randomUUID().toString(), item.getId(), endTime); // tạo auction với id random

        auctions.put(auction.getId(), auction); // lưu auction vào map

        scheduleAuctionEnd(auction); // lên lịch kết thúc auction

        return auction; // trả về auction vừa tạo
    }

    public Auction getAuction(String id) { // lấy auction theo id
        return auctions.get(id); // trả về auction từ map
    }

    public List<Auction> getActiveAuctions() { // lấy danh sách auction đang hoạt động
        List<Auction> result = new ArrayList<>(); // tạo list kết quả

        for (Auction auction : auctions.values()) { // duyệt tất cả auction
            if (auction.isActive()) { // kiểm tra auction còn active
                result.add(auction); // thêm vào kết quả
            }
        }

        return result; // trả về list
    }

    public void processAutoBids(String auctionId, double newPrice) { // xử lý auto bid
        Auction auction = auctions.get(auctionId); // lấy auction theo id
        if (auction == null) return; // nếu không tồn tại thì thoát

        executorService.submit(() -> { // submit task vào thread pool
            // xử lý auto bid (placeholder)
            // thực tế: duyệt AutoBid và gọi auction.placeBid(...)
        });
    }

    public void scheduleAuctionEnd(Auction auction) { // lên lịch kết thúc auction
        long delay = java.time.Duration.between(LocalDateTime.now(), auction.getEndTime()).toMillis(); // tính thời gian delay

        if (delay <= 0) { // nếu đã quá thời gian
            auction.finish(); // kết thúc ngay
            return; // thoát
        }

        scheduler.schedule(() -> { // schedule task
            auction.finish(); // khi tới giờ thì kết thúc auction
        }, delay, TimeUnit.MILLISECONDS); // delay tính bằng milliseconds
    }

    public void shutdown() { // tắt hệ thống thread pool
        executorService.shutdown(); // shutdown executor
        scheduler.shutdown(); // shutdown scheduler
    }
}