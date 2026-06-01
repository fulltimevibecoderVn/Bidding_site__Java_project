package com.bidvault.exception;

import java.io.Serial;

public class InvalidBidException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidBidException(String message) {
        super(message);
    }

    public InvalidBidException(String message, Throwable cause) {
        super(message, cause);
    }
}
