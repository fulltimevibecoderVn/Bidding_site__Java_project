package controller;

import com.bidding.USER_HIERACHY.User;

/**
 * SessionManager — Singleton lưu user đang đăng nhập.
 * Dùng để truyền thông tin user giữa các màn hình mà không cần pass qua constructor.
 */
public class SessionManager {

    private static SessionManager instance;
    private User currentUser;

    private SessionManager() {}

    public static SessionManager getInstance() {
        if (instance == null) {
            instance = new SessionManager();
        }
        return instance;
    }

    public void setCurrentUser(User user) {
        this.currentUser = user;
        System.out.println("[Session] Logged in as: "
                + user.getUsername() + " (" + user.getRole() + ")");
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public void clear() {
        System.out.println("[Session] Logged out: "
                + (currentUser != null ? currentUser.getUsername() : "—"));
        currentUser = null;
    }

    public boolean isLoggedIn() {
        return currentUser != null;
    }
}