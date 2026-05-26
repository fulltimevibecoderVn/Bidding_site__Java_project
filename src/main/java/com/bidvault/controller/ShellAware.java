package com.bidvault.controller;

/**
 * Interface đánh dấu rằng một controller cần tham chiếu đến {@link MainShellController}.
 * Các controller được nhúng vào màn hình chính sẽ implement interface này để nhận shell.
 */
public interface ShellAware {

    /**
     * Thiết lập tham chiếu đến {@link MainShellController} chứa controller này.
     *
     * @param shell controller shell chính của ứng dụng
     */
    void setShell(MainShellController shell);
}
