package com.bidvault.exception;

import java.io.Serial;

public class ItemNotFoundException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    public ItemNotFoundException(String message) {
        super(message);
    }

    public ItemNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
