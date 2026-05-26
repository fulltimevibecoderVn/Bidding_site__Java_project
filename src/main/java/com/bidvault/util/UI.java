package com.bidvault.util;

/**
 * Tập trung tất cả hằng số giao diện dùng chung trong toàn ứng dụng.
 * Khi cần thay màu hay ngưỡng thời gian, chỉ sửa ở đây — không tìm khắp nơi.
 */
public final class UI {

    private UI() {} // Không cho phép tạo instance — chỉ dùng các hằng static

    // ── Màu avatar bidder ──────────────────────────────────────────────
    // Dùng khi hiển thị lượt bid: "của tôi" màu xanh lá, "người khác" màu xanh dương

    /** Màu nền avatar của chính mình (xanh lá nhạt, semi-transparent) */
    public static final String AVATAR_BG_MINE   = "#3B6D1118";
    /** Màu nền avatar của người khác (xanh dương nhạt, semi-transparent) */
    public static final String AVATAR_BG_OTHER  = "#0C447C22";
    /** Màu chữ/viền avatar của chính mình (xanh lá) */
    public static final String AVATAR_FG_MINE   = "#97C459";
    /** Màu chữ/viền avatar của người khác (xanh dương) */
    public static final String AVATAR_FG_OTHER  = "#85B7EB";

    // ── Màu avatar khi vừa đặt giá thành công (highlight vàng) ────────
    public static final String AVATAR_BG_PLACED = "#EF9F2720";
    public static final String AVATAR_FG_PLACED = "#EF9F27";

    // ── Ngưỡng thời gian ───────────────────────────────────────────────
    /** % timerRatio — mốc "sắp kết thúc" (> 70% thời gian đã trôi qua) */
    public static final double TIMER_WARN_RATIO  = 0.7;
    /** % timerRatio — mốc "cảnh báo vừa" */
    public static final double TIMER_AMBER_RATIO = 0.4;

    // ── Giá trị mặc định ──────────────────────────────────────────────
    /**
     * Bước giá tối thiểu mặc định (100.000đ) — dùng khi DB không có cấu hình riêng.
     * Trong tương lai nên load từ bảng auction_config.
     */
    public static final long   DEFAULT_MIN_INCREMENT = 100_000L;
    /**
     * Thời gian mặc định còn lại (30 phút) khi phiên không có end_time trong DB.
     * Chỉ là fallback an toàn — không nên xảy ra với dữ liệu hợp lệ.
     */
    public static final long   DEFAULT_SECONDS_REMAINING = 1800L;
}
