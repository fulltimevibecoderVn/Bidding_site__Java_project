package controller;

import com.bidding.AUCTION_CORE.Auction;
import com.bidding.AUCTION_CORE.AuctionManager;
import com.bidding.ITEM_HIERACHY.Item;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

public class BidController {

    private Auction auction;

    @FXML private Label     lblName;
    @FXML private Label     lblPrice;
    @FXML private Label     lblMessage;   // status / error
    @FXML private TextField txtBid;

    // Gọi từ AuctionListController sau khi load FXML
    public void setAuction(Auction auction) {
        this.auction = auction;

        Item item = AuctionManager.getInstance().getItem(auction.getItemId());
        lblName.setText(item != null ? item.getName() : "Unknown");
        lblPrice.setText(String.format("%.2f", auction.getCurrentPrice()));
        if (lblMessage != null) lblMessage.setText("");
    }

    @FXML
    public void onPlaceBid() {
        if (lblMessage != null) lblMessage.setText("");

        String raw = txtBid.getText().trim();
        if (raw.isEmpty()) {
            showError("Please enter a bid amount.");
            return;
        }

        try {
            double amount = Double.parseDouble(raw);
            auction.placeBid("user1", amount);

            // Cập nhật giá sau khi bid thành công
            lblPrice.setText(String.format("%.2f", auction.getCurrentPrice()));
            txtBid.clear();
            showSuccess("Bid placed: $" + String.format("%.2f", amount));

        } catch (NumberFormatException e) {
            showError("Invalid amount. Please enter a number.");
        } catch (Exception e) {
            showError(e.getMessage());
        }
    }

    @FXML
    public void onCancel() {
        // Đóng cửa sổ bid
        Stage stage = (Stage) txtBid.getScene().getWindow();
        stage.close();
    }

    private void showError(String msg) {
        if (lblMessage == null) return;
        lblMessage.setText("⚠ " + msg);
        lblMessage.setStyle("-fx-text-fill: #ff6b6b; -fx-font-size: 13px; -fx-padding: 8 0 0 0;");
    }

    private void showSuccess(String msg) {
        if (lblMessage == null) return;
        lblMessage.setText("✓ " + msg);
        lblMessage.setStyle("-fx-text-fill: #4ade80; -fx-font-size: 13px; -fx-padding: 8 0 0 0;");
    }
}