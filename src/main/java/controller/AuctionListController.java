package controller;

import com.bidding.AUCTION_CORE.Auction;
import com.bidding.AUCTION_CORE.AuctionManager;
import com.bidding.ITEM_HIERACHY.Electronics;
import com.bidding.ITEM_HIERACHY.Item;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;

public class AuctionListController {

    // ── Table ──
    @FXML private TableView<Auction> table;
    @FXML private TableColumn<Auction, String> colName;
    @FXML private TableColumn<Auction, String> colCategory;
    @FXML private TableColumn<Auction, Double> colPrice;
    @FXML private TableColumn<Auction, String> colStatus;
    @FXML private TableColumn<Auction, String> colEndTime;

    // ── Header ──
    @FXML private Label lblTotalAuctions;
    @FXML private Label lblActiveAuctions;
    @FXML private Label lblTotalBids;
    @FXML private Label lblStatusBar;
    @FXML private Label lblUserInfo;

    // ── Search ──
    @FXML private TextField searchField;

    // ── Data ──
    private ObservableList<Auction> allData;
    private FilteredList<Auction> filteredData;
    private AuctionManager manager;

    // ── Flag: chỉ tạo data 1 lần ──
    private static boolean dataInitialized = false;

    // ────────────────────────────────────────────
    // INITIALIZE
    // ────────────────────────────────────────────
    @FXML
    public void initialize() {
        manager = AuctionManager.getInstance();
        // Hiển thị thông tin user từ session
        var user = SessionManager.getInstance().getCurrentUser();
        if (user != null && lblUserInfo != null) {
            lblUserInfo.setText(user.getUsername() + " · " + user.getRole());
        }
        // Chỉ tạo item/auction lần đầu tiên
        if (!dataInitialized) {
            Item laptop = new Electronics("Laptop", 1000, new HashMap<>());
            Item phone  = new Electronics("Phone",   500, new HashMap<>());

            manager.addItem(laptop);
            manager.addItem(phone);

            Auction a1 = manager.createAuction(laptop, LocalDateTime.now().plusMinutes(5));
            Auction a2 = manager.createAuction(phone,  LocalDateTime.now().plusMinutes(5));

            a1.start();
            a2.start();

            dataInitialized = true;
        }

        setupColumns();
        loadTable();
        updateStats();

        // Double-click mở bid screen
        table.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                Auction selected = table.getSelectionModel().getSelectedItem();
                if (selected != null) openBidScreen(selected);
            }
        });

        if (lblStatusBar != null) lblStatusBar.setText("Ready — " + manager.getAllAuctions().size() + " auctions loaded");
    }

    // ────────────────────────────────────────────
    // SETUP COLUMNS
    // ────────────────────────────────────────────
    private void setupColumns() {
        colName.setCellValueFactory(cell -> {
            Item item = manager.getItem(cell.getValue().getItemId());
            return new SimpleStringProperty(item != null ? item.getName() : "Unknown");
        });

        colCategory.setCellValueFactory(cell -> {
            Item item = manager.getItem(cell.getValue().getItemId());
            if (item == null) return new SimpleStringProperty("—");
            // Lấy tên class đơn giản làm category
            return new SimpleStringProperty(item.getClass().getSimpleName());
        });

        colPrice.setCellValueFactory(new PropertyValueFactory<>("currentPrice"));

        colStatus.setCellValueFactory(cell -> {
            Auction a = cell.getValue();
            return new SimpleStringProperty(a.getStatus() != null ? a.getStatus().toString() : "—");
        });

        colEndTime.setCellValueFactory(cell -> {
            Auction a = cell.getValue();
            if (a.getEndTime() == null) return new SimpleStringProperty("—");
            String formatted = a.getEndTime().format(DateTimeFormatter.ofPattern("HH:mm dd/MM"));
            return new SimpleStringProperty(formatted);
        });
    }

    // ────────────────────────────────────────────
    // LOAD TABLE
    // ────────────────────────────────────────────
    private void loadTable() {
        allData = FXCollections.observableArrayList(manager.getAllAuctions());
        filteredData = new FilteredList<>(allData, a -> true);
        table.setItems(filteredData);
    }

    // ────────────────────────────────────────────
    // UPDATE STATS
    // ────────────────────────────────────────────
    private void updateStats() {
        long total  = manager.getAllAuctions().size();
        long active = manager.getAllAuctions().stream()
                .filter(a -> a.getStatus() != null && a.getStatus().toString().equalsIgnoreCase("RUNNING"))
                .count();

        if (lblTotalAuctions  != null) lblTotalAuctions.setText(String.valueOf(total));
        if (lblActiveAuctions != null) lblActiveAuctions.setText(String.valueOf(active));
        if (lblTotalBids      != null) lblTotalBids.setText("—");
    }

    // ────────────────────────────────────────────
    // SEARCH — gọi từ onKeyReleased="#onSearch"
    // ────────────────────────────────────────────
    @FXML
    public void onSearch(KeyEvent event) {
        String keyword = searchField.getText().trim().toLowerCase();
        filteredData.setPredicate(auction -> {
            if (keyword.isEmpty()) return true;
            Item item = manager.getItem(auction.getItemId());
            if (item == null) return false;
            return item.getName().toLowerCase().contains(keyword);
        });
        if (lblStatusBar != null)
            lblStatusBar.setText("Found " + filteredData.size() + " result(s)");
    }

    // ────────────────────────────────────────────
    // REFRESH — gọi từ onAction="#onRefresh"
    // ────────────────────────────────────────────
    @FXML
    public void onRefresh() {
        if (searchField != null) searchField.clear();
        loadTable();
        updateStats();
        if (lblStatusBar != null) lblStatusBar.setText("Refreshed — " + allData.size() + " auctions");
    }

    // ────────────────────────────────────────────
    // OPEN BID — gọi từ onAction="#onOpenBid" (nút Place Bid)
    // ────────────────────────────────────────────
    @FXML
    public void onOpenBid() {
        Auction selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            if (lblStatusBar != null) lblStatusBar.setText("⚠ Please select an auction first");
            return;
        }
        openBidScreen(selected);
    }

    // ────────────────────────────────────────────
    // LOGOUT — gọi từ onAction="#onLogout"
    // ────────────────────────────────────────────
    @FXML
    public void onLogout(ActionEvent event) {
        try {
            dataInitialized = false; // reset để lần sau login lại tạo data mới

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/login.fxml"));
            Parent root = loader.load();

            Scene scene = new Scene(root, 1200, 800);
            var css = getClass().getResource("/css/style.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());

            Stage stage = (Stage) table.getScene().getWindow();
            stage.setScene(scene);
            stage.show();

        } catch (Exception e) {
            System.err.println("❌ Logout error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ────────────────────────────────────────────
    // OPEN BID SCREEN (internal)
    // ────────────────────────────────────────────
    private void openBidScreen(Auction auction) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/bid.fxml"));
            Parent root = loader.load();

            BidController controller = loader.getController();
            controller.setAuction(auction);

            Scene scene = new Scene(root);
            var css = getClass().getResource("/css/style.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());

            Stage stage = new Stage();
            stage.setScene(scene);
            stage.setTitle("Place Bid — " + (manager.getItem(auction.getItemId()) != null
                    ? manager.getItem(auction.getItemId()).getName() : ""));
            stage.setMinWidth(520);
            stage.setMinHeight(640);

            // ── Khi đóng cửa sổ bid → refresh table để hiện giá mới ──
            stage.setOnHiding(e -> {
                allData.setAll(manager.getAllAuctions());
                updateStats();
                if (lblStatusBar != null) lblStatusBar.setText("Bid updated.");
            });

            stage.show();

        } catch (Exception e) {
            System.err.println("❌ Open bid error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}