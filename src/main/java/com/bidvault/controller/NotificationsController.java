package com.bidvault.controller;

import com.bidvault.domain.user.User;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

public class NotificationsController implements DashboardController, ShellAware {

    @FXML private Label lblSummary;
    @FXML private VBox  notificationList;
    @FXML private VBox  emptyState;

    private User currentUser;
    private MainShellController shell;

    @Override
    public void setCurrentUser(User user) {
        this.currentUser = user;
        render();
    }

    @Override
    public void setShell(MainShellController shell) { this.shell = shell; }

    @FXML
    public void initialize() { render(); }

    @FXML
    private void onRefresh() { render(); }

    @FXML
    private void onBackToAuctions() {
        if (shell != null) shell.loadScreen("/fxml/Dashboard.fxml");
    }

    private void render() {
        if (notificationList == null) return;

        notificationList.getChildren().clear();

        int total = MainShellController.NOTIF_LIST.size();

        if (lblSummary != null) {
            String name = currentUser != null ? currentUser.getUsername() : "người dùng";
            lblSummary.setText(total + " thông báo cho " + name);
        }

        boolean empty = MainShellController.NOTIF_LIST.isEmpty();
        if (emptyState != null) {
            emptyState.setVisible(empty);
            emptyState.setManaged(empty);
        }
        notificationList.setVisible(!empty);
        notificationList.setManaged(!empty);
        if (empty) return;

        for (MainShellController.NotifItem item : MainShellController.NOTIF_LIST) {
            notificationList.getChildren().add(buildRow(item));
        }
    }

    private HBox buildRow(MainShellController.NotifItem item) {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(12, 14, 12, 14));
        row.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e5e7eb; -fx-border-radius: 6;");

        VBox textBox = new VBox(3);
        Label message = new Label(item.message);
        message.setWrapText(true);
        message.setStyle("-fx-font-size: 13px; -fx-text-fill: #111827;");
        Label time = new Label(item.time);
        time.setStyle("-fx-font-size: 11px; -fx-text-fill: #6b7280;");
        textBox.getChildren().addAll(message, time);
        HBox.setHgrow(textBox, Priority.ALWAYS);

        row.getChildren().add(textBox);
        return row;
    }
}
