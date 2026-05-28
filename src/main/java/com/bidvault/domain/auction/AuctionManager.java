package com.bidvault.domain.auction;

import com.bidvault.exception.AuthenticationException;
import com.bidvault.domain.user.User;
import com.bidvault.domain.item.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Lớp quản lý trung tâm toàn bộ hệ thống đấu giá (Singleton Pattern).
 *
 * @author Nhóm sinh viên
 * @version 1.0
 * @see Auction
 * @see AutoBid
 */
public class AuctionManager {

    private static volatile AuctionManager instance;

    private final Map<String, Auction> auctions;
    private final Map<String, User> users;
    private final Map<String, Item> items;
    private final ExecutorService executorService;
    private final ScheduledExecutorService scheduler;

    private AuctionManager() {
        this.auctions = new ConcurrentHashMap<>();
        this.users    = new ConcurrentHashMap<>();
        this.items    = new ConcurrentHashMap<>();

        int coreCount = Runtime.getRuntime().availableProcessors();
        this.executorService = Executors.newFixedThreadPool(coreCount);
        this.scheduler = Executors.newScheduledThreadPool(2);
    }

    public static AuctionManager getInstance() {
        if (instance == null) {
            synchronized (AuctionManager.class) {
                if (instance == null) {
                    instance = new AuctionManager();
                }
            }
        }
        return instance;
    }

    public Auction createAuction(Item item, java.time.LocalDateTime endTime) {
        Auction auction = new Auction(item.getId(), item.getStartPrice(), endTime);
        auctions.put(auction.getId(), auction);
        return auction;
    }

    public void registerUser(User user) {
        if (user != null) {
            users.put(user.getId(), user);
        }
    }

    public void addItem(Item item) {
        if (item != null) {
            items.put(item.getId(), item);
        }
    }

    public Item getItem(String itemId) { return items.get(itemId); }

    public List<Item> getAllItems() {
        return Collections.unmodifiableList(new ArrayList<>(items.values()));
    }

    public void removeItem(String itemId) { items.remove(itemId); }

    public User getUser(String userId) { return users.get(userId); }

    public void registerAutoBid(AutoBid autoBid) {
        if (autoBid == null) return;

        User user = users.get(autoBid.getBidderId());
        if (user instanceof com.bidvault.domain.user.Bidder bidder) {
            bidder.setAutoBid(autoBid.getAuctionId(), autoBid.getMaxBid(), autoBid.getIncrement());
        }
    }

    public User authenticateUser(String username, String password) throws AuthenticationException {
        for (User user : users.values()) {
            if (user.login(username, password)) {
                return user;
            }
        }
        throw new AuthenticationException("Sai username hoặc password: " + username);
    }

    public Auction getAuction(String id) { return auctions.get(id); }

    public List<Auction> getActiveAuctions() {
        return auctions.values().stream()
                .filter(Auction::isActive)
                .collect(Collectors.toList());
    }

    public List<Auction> getAllAuctions() { return List.copyOf(auctions.values()); }

    public void processAutoBids(String auctionId, double newPrice) {
        executorService.submit(() -> {
            Auction auction = auctions.get(auctionId);
            if (auction == null || !auction.isActive()) return;

            List<AutoBid> autoBidsForAuction = getAutoBidsForAuction(auctionId);

            autoBidsForAuction.stream()
                    .filter(ab -> ab.isActive())
                    .filter(ab -> !ab.getBidderId().equals(auction.getCurrentWinnerId()))
                    .sorted((a, b) -> {
                        int cmp = Double.compare(b.getMaxBid(), a.getMaxBid());
                        if (cmp != 0) return cmp;
                        return a.getCreatedAt().compareTo(b.getCreatedAt());
                    })
                    .forEach(autoBid -> {
                        if (!auction.isActive()) return;
                        if (autoBid.shouldBid(auction.getCurrentPrice())) {
                            double nextBid = autoBid.calculateNextBid(auction.getCurrentPrice());
                            try {
                                auction.placeBid(autoBid.getBidderId(), nextBid);
                                BidTransaction lastBid = auction.getBidHistory()
                                        .get(auction.getBidHistory().size() - 1);
                                lastBid.setWinning(true);
                            } catch (Exception e) {
                                autoBid.deactivate();
                            }
                        } else {
                            autoBid.deactivate();
                        }
                    });
        });
    }

    public void scheduleAuctionEnd(Auction auction) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        long delaySeconds = java.time.Duration.between(now, auction.getEndTime()).getSeconds();

        if (delaySeconds < 0) delaySeconds = 0;

        scheduler.schedule(
                () -> {
                    auction.start();
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    auction.finish();
                },
                delaySeconds,
                TimeUnit.SECONDS
        );
    }

    private List<AutoBid> getAutoBidsForAuction(String auctionId) {
        List<AutoBid> result = new ArrayList<>();
        for (User user : users.values()) {
            if (user instanceof com.bidvault.domain.user.Bidder bidder) {
                bidder.getAutoBids().stream()
                        .filter(ab -> ab.getAuctionId().equals(auctionId))
                        .forEach(result::add);
            }
        }
        return result;
    }

    public void shutdown() {
        executorService.shutdown();
        scheduler.shutdown();

        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
