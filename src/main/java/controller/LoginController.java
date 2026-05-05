package controller;

import com.bidding.DATA.UserRepository;
import com.bidding.USER_HIERACHY.User;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

public class LoginController {

    @FXML private TextField     usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label         lblError;

    @FXML
    public void onLogin(ActionEvent event) {
        if (lblError != null) lblError.setText("");

        String username = usernameField.getText().trim();
        String password = passwordField.getText().trim();

        if (username.isEmpty() || password.isEmpty()) {
            showError("Please enter username and password.");
            return;
        }

        // ── Xác thực với SQLite ──
        UserRepository userRepo = new UserRepository();
        User user = userRepo.login(username, password);

        if (user == null) {
            showError("Invalid username or password.");
            return;
        }

        // ── Lưu session ──
        SessionManager.getInstance().setCurrentUser(user);
        System.out.println("Logged in: " + user.getUsername() + " / " + user.getRole());

        navigateTo("/view/auction_list.fxml", event);
    }

    @FXML
    public void onGoRegister(ActionEvent event) {
        navigateTo("/view/register.fxml", event);
    }

    private void navigateTo(String path, ActionEvent event) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
            Parent root = loader.load();
            Scene scene = new Scene(root, 1200, 800);
            var css = getClass().getResource("/css/style.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());
            Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
            stage.setScene(scene);
            stage.show();
        } catch (Exception e) {
            System.err.println("Navigate error: " + e.getMessage());
            e.printStackTrace();
            showError("Failed to load screen.");
        }
    }

    private void showError(String msg) {
        if (lblError != null) lblError.setText(msg);
    }
}