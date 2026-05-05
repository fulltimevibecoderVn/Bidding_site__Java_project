package com.bidding.DATA;

import com.bidding.AUCTION_CORE.Auction;        // Import lớp Auction để serialize/deserialize
import com.bidding.ITEM_HIERACHY.Item;           // Import lớp Item để serialize/deserialize
import com.bidding.USER_HIERACHY.User;           // Import lớp User để serialize/deserialize

import java.io.File;                             // Import File để thao tác với hệ thống file
import java.io.FileInputStream;                  // Import để đọc bytes từ file
import java.io.FileOutputStream;                 // Import để ghi bytes ra file
import java.io.IOException;                      // Import exception I/O chung
import java.io.ObjectInputStream;                // Import để deserialize object từ stream
import java.io.ObjectOutputStream;              // Import để serialize object ra stream
import java.util.ArrayList;                      // Import ArrayList để xây dựng kết quả trả về
import java.util.List;                           // Import interface List

/**
 * Lớp DataManager - chịu trách nhiệm toàn bộ việc lưu và tải dữ liệu của hệ thống.
 *
 * <p>Sử dụng <b>Java Serialization</b> để ghi đối tượng xuống file nhị phân
 * và đọc lại khi cần. Mỗi đối tượng được lưu thành một file riêng biệt, được đặt tên
 * theo {@code id} của đối tượng đó.</p>
 *
 * <p>Cấu trúc thư mục dữ liệu:</p>
 * <pre>
 *   dataDirectory/
 *     auctions/
 *       {auctionId}.dat
 *     users/
 *       {userId}.dat
 *     items/
 *       {itemId}.dat
 * </pre>
 *
 * <p>Vì {@link com.bidding.abstract_base_cases.Entity} đã implements {@code Serializable},
 * tất cả các lớp con ({@code Auction}, {@code User}, {@code Item}) đều có thể serialize
 * mà không cần thêm cấu hình.</p>
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see com.bidding.AUCTION_CORE.Auction
 * @see com.bidding.USER_HIERACHY.User
 * @see com.bidding.ITEM_HIERACHY.Item
 */
public class DataManager {

    // CONSTANTS

    /** Tên thư mục con chứa dữ liệu các phiên đấu giá */
    private static final String AUCTION_DIR = "auctions"; // Tên thư mục lưu auction

    /** Tên thư mục con chứa dữ liệu người dùng */
    private static final String USER_DIR = "users"; // Tên thư mục lưu user

    /** Tên thư mục con chứa dữ liệu sản phẩm */
    private static final String ITEM_DIR = "items"; // Tên thư mục lưu item

    /** Phần mở rộng cho file dữ liệu serialize */
    private static final String FILE_EXTENSION = ".dat"; // Đuôi file nhị phân

    // FIELDS

    /**
     * Đường dẫn tới thư mục gốc chứa toàn bộ dữ liệu hệ thống.
     * Ví dụ: {@code "data"} hoặc {@code "/var/bidding/data"}.
     */
    private final String dataDirectory; // Thư mục gốc lưu toàn bộ dữ liệu

    // CONSTRUCTOR

    /**
     * Khởi tạo DataManager và đảm bảo tất cả thư mục con cần thiết đã tồn tại.
     *
     * <p>Nếu thư mục chưa tồn tại, constructor sẽ tự động tạo.
     * Nếu không thể tạo thư mục, ném {@link IllegalStateException} ngay lập tức
     * để tránh lỗi âm thầm khi lưu dữ liệu sau này.</p>
     *
     * @param dataDirectory Đường dẫn thư mục gốc lưu dữ liệu. Không được null hoặc rỗng.
     * @throws IllegalArgumentException nếu {@code dataDirectory} null hoặc rỗng.
     * @throws IllegalStateException    nếu không thể tạo được thư mục dữ liệu.
     */
    public DataManager(String dataDirectory) { // Constructor nhận vào đường dẫn thư mục gốc
        if (dataDirectory == null || dataDirectory.isBlank()) { // Kiểm tra đầu vào
            throw new IllegalArgumentException("dataDirectory không được để trống!"); // Ném lỗi nếu null/rỗng
        }

        this.dataDirectory = dataDirectory; // Gán đường dẫn gốc
        initDirectories();                  // Tạo các thư mục con nếu chưa có
        System.out.println("[DataManager] Khởi tạo tại: " + dataDirectory); // Thông báo khởi tạo
    }

    // INITIALIZATION

    /**
     * Tạo các thư mục con {@code auctions/}, {@code users/}, {@code items/}
     * bên trong {@code dataDirectory} nếu chúng chưa tồn tại.
     *
     * @throws IllegalStateException nếu bất kỳ thư mục nào không thể được tạo.
     */
    private void initDirectories() { // Phương thức khởi tạo thư mục lưu trữ
        String[] subDirs = {AUCTION_DIR, USER_DIR, ITEM_DIR}; // Danh sách thư mục con cần có

        for (String subDir : subDirs) { // Duyệt qua từng thư mục cần tạo
            File dir = new File(dataDirectory, subDir); // Tạo đối tượng File đại diện thư mục

            if (!dir.exists() && !dir.mkdirs()) { // Nếu chưa tồn tại và không thể tạo
                throw new IllegalStateException( // Ném lỗi để báo không thể khởi tạo
                        "[DataManager] Không thể tạo thư mục: " + dir.getAbsolutePath()
                );
            }
        }
    }

    // AUCTION PERSISTENCE

    /**
     * Lưu một phiên đấu giá xuống file.
     *
     * <p>File được đặt tên theo {@code auction.getId()}, lưu tại thư mục {@code auctions/}.
     * Nếu file đã tồn tại (lần lưu trước), nó sẽ bị ghi đè.</p>
     *
     * @param auction Phiên đấu giá cần lưu. Không được null.
     * @throws IllegalArgumentException nếu {@code auction} hoặc id của nó là null.
     * @throws RuntimeException         nếu xảy ra lỗi I/O khi ghi file.
     */
    public void saveAuction(Auction auction) { // Lưu một auction xuống file
        validateNotNull(auction, "Auction"); // Kiểm tra không được null
        validateNotNull(auction.getId(), "Auction ID"); // Kiểm tra id không được null

        File file = buildFilePath(AUCTION_DIR, auction.getId()); // Xây dựng đường dẫn file
        serializeObject(auction, file); // Ghi đối tượng ra file
        System.out.println("[DataManager] Đã lưu auction: " + auction.getId()); // Thông báo
    }

    /**
     * Tải một phiên đấu giá từ file theo ID.
     *
     * @param id ID của phiên đấu giá cần tải.
     * @return Đối tượng {@link Auction} đã được khôi phục, hoặc {@code null} nếu không tìm thấy.
     */
    public Auction loadAuction(String id) { // Tải một auction từ file theo ID
        File file = buildFilePath(AUCTION_DIR, id); // Xây dựng đường dẫn file

        if (!file.exists()) { // Kiểm tra file có tồn tại không
            System.out.println("[DataManager] Không tìm thấy auction với id: " + id); // Thông báo
            return null; // Trả về null nếu không có file
        }

        return (Auction) deserializeObject(file); // Đọc và trả về đối tượng Auction
    }

    /**
     * Tải toàn bộ phiên đấu giá đang có trong thư mục {@code auctions/}.
     *
     * <p>Các file không hợp lệ (deserialize thất bại) sẽ bị bỏ qua và ghi log cảnh báo.</p>
     *
     * @return Danh sách tất cả {@link Auction} đọc được. Không bao giờ trả về {@code null}.
     */
    public List<Auction> loadAllAuctions() { // Tải toàn bộ auction từ thư mục
        List<Auction> result = new ArrayList<>(); // Danh sách kết quả
        File dir = new File(dataDirectory, AUCTION_DIR); // Thư mục chứa auction
        File[] files = dir.listFiles((d, name) -> name.endsWith(FILE_EXTENSION)); // Lọc file .dat

        if (files == null || files.length == 0) { // Không có file nào
            System.out.println("[DataManager] Không có auction nào được lưu."); // Thông báo
            return result; // Trả về danh sách rỗng
        }

        for (File file : files) { // Duyệt qua từng file
            Object obj = deserializeObject(file); // Deserialize đối tượng
            if (obj instanceof Auction) { // Kiểm tra kiểu đúng
                result.add((Auction) obj); // Thêm vào kết quả
            } else {
                System.out.println("[DataManager] Cảnh báo: file không hợp lệ: " + file.getName()); // Cảnh báo
            }
        }

        System.out.println("[DataManager] Đã tải " + result.size() + " auction."); // Tổng kết
        return result; // Trả về danh sách
    }

    // USER PERSISTENCE

    /**
     * Lưu một người dùng xuống file.
     *
     * <p>File được đặt tên theo {@code user.getId()}, lưu tại thư mục {@code users/}.</p>
     *
     * @param user Người dùng cần lưu. Không được null.
     * @throws IllegalArgumentException nếu {@code user} hoặc id của nó là null.
     * @throws RuntimeException         nếu xảy ra lỗi I/O khi ghi file.
     */
    public void saveUser(User user) { // Lưu một user xuống file
        validateNotNull(user, "User"); // Kiểm tra không được null
        validateNotNull(user.getId(), "User ID"); // Kiểm tra id không được null

        File file = buildFilePath(USER_DIR, user.getId()); // Xây dựng đường dẫn file
        serializeObject(user, file); // Ghi đối tượng ra file
        System.out.println("[DataManager] Đã lưu user: " + user.getUsername()); // Thông báo
    }

    /**
     * Tải một người dùng từ file theo ID.
     *
     * @param id ID của người dùng cần tải.
     * @return Đối tượng {@link User} đã được khôi phục, hoặc {@code null} nếu không tìm thấy.
     */
    public User loadUser(String id) { // Tải một user từ file theo ID
        File file = buildFilePath(USER_DIR, id); // Xây dựng đường dẫn file

        if (!file.exists()) { // Kiểm tra file có tồn tại không
            System.out.println("[DataManager] Không tìm thấy user với id: " + id); // Thông báo
            return null; // Trả về null nếu không có file
        }

        return (User) deserializeObject(file); // Đọc và trả về đối tượng User
    }

    /**
     * Tải toàn bộ người dùng đang có trong thư mục {@code users/}.
     *
     * @return Danh sách tất cả {@link User} đọc được. Không bao giờ trả về {@code null}.
     */
    public List<User> loadAllUsers() { // Tải toàn bộ user từ thư mục
        List<User> result = new ArrayList<>(); // Danh sách kết quả
        File dir = new File(dataDirectory, USER_DIR); // Thư mục chứa user
        File[] files = dir.listFiles((d, name) -> name.endsWith(FILE_EXTENSION)); // Lọc file .dat

        if (files == null || files.length == 0) { // Không có file nào
            System.out.println("[DataManager] Không có user nào được lưu."); // Thông báo
            return result; // Trả về danh sách rỗng
        }

        for (File file : files) { // Duyệt qua từng file
            Object obj = deserializeObject(file); // Deserialize đối tượng
            if (obj instanceof User) { // Kiểm tra kiểu đúng
                result.add((User) obj); // Thêm vào kết quả
            } else {
                System.out.println("[DataManager] Cảnh báo: file không hợp lệ: " + file.getName()); // Cảnh báo
            }
        }

        System.out.println("[DataManager] Đã tải " + result.size() + " user."); // Tổng kết
        return result; // Trả về danh sách
    }

    // ITEM PERSISTENCE

    /**
     * Lưu một sản phẩm xuống file.
     *
     * <p>File được đặt tên theo {@code item.getId()}, lưu tại thư mục {@code items/}.</p>
     *
     * @param item Sản phẩm cần lưu. Không được null.
     * @throws IllegalArgumentException nếu {@code item} hoặc id của nó là null.
     * @throws RuntimeException         nếu xảy ra lỗi I/O khi ghi file.
     */
    public void saveItem(Item item) { // Lưu một item xuống file
        validateNotNull(item, "Item"); // Kiểm tra không được null
        validateNotNull(item.getId(), "Item ID"); // Kiểm tra id không được null

        File file = buildFilePath(ITEM_DIR, item.getId()); // Xây dựng đường dẫn file
        serializeObject(item, file); // Ghi đối tượng ra file
        System.out.println("[DataManager] Đã lưu item: " + item.getId()); // Thông báo
    }

    /**
     * Tải một sản phẩm từ file theo ID.
     *
     * @param id ID của sản phẩm cần tải.
     * @return Đối tượng {@link Item} đã được khôi phục, hoặc {@code null} nếu không tìm thấy.
     */
    public Item loadItem(String id) { // Tải một item từ file theo ID
        File file = buildFilePath(ITEM_DIR, id); // Xây dựng đường dẫn file

        if (!file.exists()) { // Kiểm tra file có tồn tại không
            System.out.println("[DataManager] Không tìm thấy item với id: " + id); // Thông báo
            return null; // Trả về null nếu không có file
        }

        return (Item) deserializeObject(file); // Đọc và trả về đối tượng Item
    }

    /**
     * Tải toàn bộ sản phẩm đang có trong thư mục {@code items/}.
     *
     * @return Danh sách tất cả {@link Item} đọc được. Không bao giờ trả về {@code null}.
     */
    public List<Item> loadAllItems() { // Tải toàn bộ item từ thư mục
        List<Item> result = new ArrayList<>(); // Danh sách kết quả
        File dir = new File(dataDirectory, ITEM_DIR); // Thư mục chứa item
        File[] files = dir.listFiles((d, name) -> name.endsWith(FILE_EXTENSION)); // Lọc file .dat

        if (files == null || files.length == 0) { // Không có file nào
            System.out.println("[DataManager] Không có item nào được lưu."); // Thông báo
            return result; // Trả về danh sách rỗng
        }

        for (File file : files) { // Duyệt qua từng file
            Object obj = deserializeObject(file); // Deserialize đối tượng
            if (obj instanceof Item) { // Kiểm tra kiểu đúng
                result.add((Item) obj); // Thêm vào kết quả
            } else {
                System.out.println("[DataManager] Cảnh báo: file không hợp lệ: " + file.getName()); // Cảnh báo
            }
        }

        System.out.println("[DataManager] Đã tải " + result.size() + " item."); // Tổng kết
        return result; // Trả về danh sách
    }

    // DELETE OPERATIONS

    /**
     * Xóa file dữ liệu của một phiên đấu giá khỏi đĩa.
     *
     * @param id ID của phiên đấu giá cần xóa.
     * @return {@code true} nếu xóa thành công hoặc file không tồn tại, {@code false} nếu xóa thất bại.
     */
    public boolean deleteAuction(String id) { // Xóa file auction theo ID
        return deleteFile(buildFilePath(AUCTION_DIR, id)); // Gọi phương thức xóa file chung
    }

    /**
     * Xóa file dữ liệu của một người dùng khỏi đĩa.
     *
     * @param id ID của người dùng cần xóa.
     * @return {@code true} nếu xóa thành công hoặc file không tồn tại, {@code false} nếu xóa thất bại.
     */
    public boolean deleteUser(String id) { // Xóa file user theo ID
        return deleteFile(buildFilePath(USER_DIR, id)); // Gọi phương thức xóa file chung
    }

    /**
     * Xóa file dữ liệu của một sản phẩm khỏi đĩa.
     *
     * @param id ID của sản phẩm cần xóa.
     * @return {@code true} nếu xóa thành công hoặc file không tồn tại, {@code false} nếu xóa thất bại.
     */
    public boolean deleteItem(String id) { // Xóa file item theo ID
        return deleteFile(buildFilePath(ITEM_DIR, id)); // Gọi phương thức xóa file chung
    }

    // PRIVATE UTILITIES

    /**
     * Xây dựng đối tượng {@link File} cho một entity cụ thể dựa trên thư mục con và ID.
     *
     * <p>Ví dụ: {@code buildFilePath("auctions", "abc-123")} trả về
     * {@code File("data/auctions/abc-123.dat")}.</p>
     *
     * @param subDir Thư mục con (ví dụ: {@code "auctions"}).
     * @param id     ID của entity (dùng làm tên file).
     * @return Đối tượng {@link File} đại diện cho đường dẫn đầy đủ.
     */
    private File buildFilePath(String subDir, String id) { // Xây dựng đường dẫn file từ thư mục con và id
        return new File(dataDirectory + File.separator + subDir, id + FILE_EXTENSION); // Ghép đường dẫn
    }

    /**
     * Serialize một đối tượng ra file nhị phân bằng {@link ObjectOutputStream}.
     *
     * <p>Nếu file cha chưa tồn tại, tự động tạo các thư mục trung gian.
     * Nếu file đã tồn tại, nội dung cũ sẽ bị ghi đè hoàn toàn.</p>
     *
     * @param obj  Đối tượng cần ghi. Phải implements {@code Serializable}.
     * @param file File đích để ghi dữ liệu.
     * @throws RuntimeException nếu xảy ra lỗi I/O trong quá trình ghi.
     */
    private void serializeObject(Object obj, File file) { // Ghi đối tượng ra file nhị phân
        try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(file))) { // Mở stream ghi
            oos.writeObject(obj); // Serialize đối tượng vào file
        } catch (IOException e) { // Bắt lỗi I/O
            throw new RuntimeException( // Ném lại dưới dạng RuntimeException để caller xử lý
                    "[DataManager] Lỗi khi ghi file: " + file.getAbsolutePath(), e
            );
        }
    }

    /**
     * Deserialize một đối tượng từ file nhị phân bằng {@link ObjectInputStream}.
     *
     * <p>Nếu file không tồn tại hoặc bị hỏng, trả về {@code null} và in cảnh báo.</p>
     *
     * @param file File nguồn cần đọc dữ liệu.
     * @return Đối tượng đã được đọc, hoặc {@code null} nếu có lỗi.
     */
    private Object deserializeObject(File file) { // Đọc đối tượng từ file nhị phân
        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(file))) { // Mở stream đọc
            return ois.readObject(); // Deserialize và trả về đối tượng
        } catch (IOException | ClassNotFoundException e) { // Bắt lỗi I/O hoặc class không tìm thấy
            System.out.println("[DataManager] Lỗi khi đọc file: " + file.getName() + " - " + e.getMessage()); // Cảnh báo
            return null; // Trả về null thay vì crash toàn bộ hệ thống
        }
    }

    /**
     * Xóa một file khỏi hệ thống.
     *
     * @param file File cần xóa.
     * @return {@code true} nếu xóa thành công hoặc file không tồn tại (không cần xóa).
     */
    private boolean deleteFile(File file) { // Xóa file khỏi đĩa
        if (!file.exists()) { // Nếu file không tồn tại
            return true; // Coi như đã xóa thành công
        }

        boolean deleted = file.delete(); // Thực hiện xóa file

        if (deleted) { // Xóa thành công
            System.out.println("[DataManager] Đã xóa file: " + file.getName()); // Thông báo
        } else { // Xóa thất bại
            System.out.println("[DataManager] Không thể xóa file: " + file.getAbsolutePath()); // Cảnh báo
        }

        return deleted; // Trả về kết quả
    }

    /**
     * Kiểm tra một đối tượng không được null, ném lỗi với thông điệp rõ ràng nếu vi phạm.
     *
     * @param obj      Đối tượng cần kiểm tra.
     * @param fieldName Tên trường (dùng trong thông điệp lỗi).
     * @throws IllegalArgumentException nếu {@code obj} là null.
     */
    private void validateNotNull(Object obj, String fieldName) { // Kiểm tra null với thông điệp có ý nghĩa
        if (obj == null) { // Nếu null
            throw new IllegalArgumentException("[DataManager] " + fieldName + " không được null!"); // Ném lỗi
        }
    }

    // GETTER

    /**
     * Lấy đường dẫn thư mục gốc đang được sử dụng bởi DataManager này.
     *
     * @return Chuỗi đường dẫn thư mục gốc.
     */
    public String getDataDirectory() { // Getter cho dataDirectory
        return dataDirectory; // Trả về đường dẫn gốc
    }
}