package com.bidvault.exception;

import java.io.Serial;

import com.bidvault.domain.auction.AuctionStatus;

public class AuctionClosedException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    public AuctionClosedException(String message) {
        super(message);
    }

    public AuctionClosedException(String message, Throwable cause) {
        super(message, cause);
    }
}
