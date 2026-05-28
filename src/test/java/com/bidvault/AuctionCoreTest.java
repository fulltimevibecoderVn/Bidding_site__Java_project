package com.bidvault;

import com.bidvault.domain.auction.*;
import com.bidvault.exception.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class AuctionCoreTest {

    private Auction auction;

    @BeforeEach
    void setUp() {
        auction = new Auction("item-001", 1_000_000, LocalDateTime.now().plusHours(1));
    }

    @Test @DisplayName("Phiên mới tạo → OPEN")
    void newAuctionIsOpen() {
        assertEquals(AuctionStatus.OPEN, auction.getStatus());
    }

    @Test @DisplayName("start() → RUNNING")
    void startChangesToRunning() {
        auction.start();
        assertEquals(AuctionStatus.RUNNING, auction.getStatus());
    }

    @Test @DisplayName("finish() sau start() → FINISHED")
    void finishAfterStart() {
        auction.start(); auction.finish();
        assertEquals(AuctionStatus.FINISHED, auction.getStatus());
    }

    @Test @DisplayName("cancel() → CANCELED")
    void cancelChangesToCanceled() {
        auction.start(); auction.cancel();
        assertEquals(AuctionStatus.CANCELED, auction.getStatus());
    }

    @Test @DisplayName("Không thể start() khi đã FINISHED")
    void cannotStartAfterFinished() {
        auction.start(); auction.finish(); auction.start();
        assertEquals(AuctionStatus.FINISHED, auction.getStatus());
    }

    @Test @DisplayName("Bid cao hơn giá hiện tại → thành công")
    void validBidSucceeds() throws Exception {
        auction.start();
        assertTrue(auction.placeBid("b1", 1_500_000));
        assertEquals(1_500_000, auction.getCurrentPrice());
        assertEquals("b1", auction.getCurrentWinnerId());
    }

    @Test @DisplayName("Nhiều bid liên tiếp tăng dần → giá tăng theo")
    void multipleBidsIncreasesPrice() throws Exception {
        auction.start();
        auction.placeBid("b1", 1_500_000);
        auction.placeBid("b2", 2_000_000);
        auction.placeBid("b3", 3_000_000);
        assertEquals(3_000_000, auction.getCurrentPrice());
        assertEquals("b3", auction.getCurrentWinnerId());
    }

    @Test @DisplayName("bidHistory ghi nhận đúng số lượt bid")
    void bidHistoryTracked() throws Exception {
        auction.start();
        auction.placeBid("b1", 1_500_000);
        auction.placeBid("b2", 2_000_000);
        assertEquals(2, auction.getBidHistory().size());
    }

    @Test @DisplayName("Bid thấp hơn giá hiện tại → InvalidBidException")
    void bidBelowCurrentPriceThrows() {
        auction.start();
        assertThrows(InvalidBidException.class, () -> auction.placeBid("b1", 500_000));
    }

    @Test @DisplayName("Bid bằng giá hiện tại → InvalidBidException")
    void bidEqualCurrentPriceThrows() {
        auction.start();
        assertThrows(InvalidBidException.class, () -> auction.placeBid("b1", 1_000_000));
    }

    @Test @DisplayName("Người đang dẫn đầu bid lại → InvalidBidException")
    void leadingBidderCannotRebid() throws Exception {
        auction.start();
        auction.placeBid("b1", 1_500_000);
        assertThrows(InvalidBidException.class, () -> auction.placeBid("b1", 2_000_000));
    }

    @Test @DisplayName("Bid khi phiên FINISHED → AuctionClosedException")
    void bidOnFinishedAuctionThrows() throws Exception {
        auction.start(); auction.finish();
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("b1", 1_500_000));
    }

    @Test @DisplayName("Bid khi phiên CANCELED → AuctionClosedException")
    void bidOnCanceledAuctionThrows() {
        auction.cancel();
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("b1", 1_500_000));
    }

    @Test @DisplayName("Bid khi phiên chưa start (OPEN) → AuctionClosedException")
    void bidOnOpenAuctionThrows() {
        assertThrows(AuctionClosedException.class, () -> auction.placeBid("b1", 1_500_000));
    }

    @Test @DisplayName("Bid trong 30s cuối → endTime được gia hạn")
    void antiSnipingExtendsEndTime() throws Exception {
        // plusSeconds(10) đảm bảo nằm trong ANTI_SNIPE_WINDOW_SECONDS=30
        Auction snipe = new Auction("item-snipe", 1_000_000,
                LocalDateTime.now().plusSeconds(10));
        snipe.start();
        LocalDateTime before = snipe.getEndTime();
        snipe.placeBid("b1", 1_500_000);
        assertTrue(snipe.getEndTime().isAfter(before), "Anti-snipe phải gia hạn endTime");
    }

    @Test @DisplayName("Observer được notify khi có bid mới")
    void observerNotifiedOnBid() throws Exception {
        auction.start();
        boolean[] notified = {false};
        auction.addObserver(new AuctionObserver() {
            public void onBidPlaced(BidEvent e)                              { notified[0] = true; }
            public void onAuctionStatusChanged(Auction a, AuctionStatus s)   {}
            public void onAuctionExtended(Auction a, int sec)                {}
        });
        auction.placeBid("b1", 1_500_000);
        assertTrue(notified[0]);
    }

    @Test @DisplayName("Observer nhận đúng thông tin bid")
    void observerReceivesCorrectBidInfo() throws Exception {
        auction.start();
        BidEvent[] received = {null};
        auction.addObserver(new AuctionObserver() {
            public void onBidPlaced(BidEvent e)                              { received[0] = e; }
            public void onAuctionStatusChanged(Auction a, AuctionStatus s)   {}
            public void onAuctionExtended(Auction a, int sec)                {}
        });
        auction.placeBid("b1", 2_000_000);
        assertNotNull(received[0]);
        assertEquals("b1", received[0].getTransaction().getBidderId());
        assertEquals(2_000_000, received[0].getNewPrice(), 0.01);
    }
}