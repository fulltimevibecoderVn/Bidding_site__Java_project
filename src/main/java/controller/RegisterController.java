package controller;

import com.bidding.DATA.UserRepository;
import com.bidding.USER_HIERACHY.User;
import com.bidding.USER_HIERACHY.UserRole;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;

public class RegisterController {

    @FXML private TextField     usernameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private TextField     emailField;
    @FXML private TextField     fullNameField;
    @FXML private ComboBox<String> roleCombo;
    @FXML private Label         lblError;
    @FXML private Label         lblSuccess;

    private final UserRepository userRepo = new UserRepository();

    @FXML
    public void initialize() {
        roleCombo.getItems().addAll("Bidder", "Seller", "Admin");
        roleCombo.getSelectionModel().selectFirst();
    }

    @FXML
    public void onRegister(ActionEvent event) {
        lblError.setText("");
        lblSuccess.setText("");

        String username = usernameField.getText().trim();
        String password = passwordField.getText().trim();
        String confirm  = confirmPasswordField.getText().trim();
        String email    = emailField.getText().trim();
        String fullName = fullNameField.getText().trim();
        String roleStr  = roleCombo.getValue();

        // Validate
        if (username.isEmpty() || password.isEmpty()) {
            showError("Username and password are required.");
            return;
        }
        if (username.length() < 3) {
            showError("Username must be at least 3 characters.");
            return;
        }
        if (password.length() < 6) {
            showError("Password must be at least 6 characters.");
            return;
        }
        if (!password.equals(confirm)) {
            showError("Passwords do not match.");
            return;
        }

        UserRole role = switch (roleStr) {
            case "Seller" -> UserRole.SELLER;
            case "Admin"  -> UserRole.ADMIN;
            default       -> UserRole.BIDDER;
        };

        User newUser = userRepo.register(username, password, email, fullName, role);

        if (newUser == null) {
            showError("Username already exists. Please choose another.");
            return;
        }

        lblSuccess.setText("Account created! You can now sign in.");
        lblSuccess.setStyle("-fx-text-fill: #4ade80;");

        // Tự động về login sau 1.5s
        javafx.animation.PauseTransition pause = new javafx.animation.PauseTransition(
                javafx.util.Duration.seconds(1.5));
        pause.setOnFinished(e -> goToLogin(event));
        pause.play();
    }

    @FXML
    public void onGoLogin(ActionEvent event) {
        goToLogin(event);
    }

    private void goToLogin(ActionEvent event) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/login.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root, 1200, 800);
            var css = getClass().getResource("/css/style.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());

            Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
            stage.setScene(scene);
            stage.show();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void showError(String msg) {
        lblError.setText(msg);
    }
}