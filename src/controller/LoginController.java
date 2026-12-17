package controller;

import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.animation.PauseTransition;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.Duration;
import model.User;
import navigation.SceneRouter;
import security.SessionManager;
import service.AuthService;

public final class LoginController {
    private static final Logger LOG = Logger.getLogger(LoginController.class.getName());
    private final AuthService auth = new AuthService();
    @FXML private TextField username;
    @FXML private PasswordField password;
    @FXML private Button loginButton;
    @FXML private Label statusLabel;
    @FXML private ProgressIndicator progress;

    @FXML
    private void onLogin() {
        if (loginButton.isDisabled()) return;
        String name = username.getText();
        char[] secret = password.getText().toCharArray();
        password.clear();
        if (name == null || name.isBlank() || secret.length == 0 || secret.length > 128) {
            Arrays.fill(secret, '\0');
            showStatus("Saisissez un identifiant et un mot de passe valides.");
            return;
        }
        setBusy(true);
        statusLabel.setVisible(false);
        statusLabel.setManaged(false);
        Task<Optional<User>> task = new Task<>() {
            @Override protected Optional<User> call() throws Exception {
                try { return auth.authenticate(name, secret); }
                finally { Arrays.fill(secret, '\0'); }
            }
        };
        task.setOnSucceeded(e -> {
            Optional<User> result = task.getValue();
            if (result.isEmpty()) {
                showStatus("Identifiant ou mot de passe incorrect, ou compte indisponible.");
                delayRelease();
                return;
            }
            SessionManager.open(result.get());
            Stage stage = (Stage) loginButton.getScene().getWindow();
            javafx.scene.Scene loginScene = stage.getScene();
            try {
                SceneRouter.showDashboard(stage);
            } catch (IOException | RuntimeException ex) {
                SessionManager.clear();
                LOG.log(Level.SEVERE, "Chargement du dashboard impossible.", ex);
                if (stage.getScene() != loginScene) {
                    try { SceneRouter.showLogin(stage); }
                    catch (IOException | RuntimeException routeError) { stage.close(); }
                    return;
                }
                showStatus("Impossible d'ouvrir l'application. Réessayez.");
                setBusy(false);
            }
        });
        task.setOnFailed(e -> {
            SessionManager.clear();
            // Do not log credentials, SQL bind values, or hash.
            Throwable failure = task.getException();
            LOG.warning("Authentification indisponible : " + failure.getClass().getSimpleName());
            showStatus("Connexion indisponible. Vérifiez la base Oracle et réessayez.");
            delayRelease();
        });
        task.setOnCancelled(e -> {
            Arrays.fill(secret, '\0');
            SessionManager.clear();
            setBusy(false);
        });
        Thread worker = new Thread(task, "erp-authentication");
        worker.setDaemon(true);
        worker.start();
    }

    private void showStatus(String message) {
        statusLabel.setText(message);
        statusLabel.setVisible(true);
        statusLabel.setManaged(true);
    }

    private void setBusy(boolean busy) {
        loginButton.setDisable(busy);
        username.setDisable(busy);
        password.setDisable(busy);
        progress.setVisible(busy);
        progress.setManaged(busy);
    }

    private void delayRelease() {
        progress.setVisible(false);
        progress.setManaged(false);
        PauseTransition delay = new PauseTransition(Duration.seconds(1));
        delay.setOnFinished(e -> {
            setBusy(false);
            password.requestFocus();
        });
        delay.play();
    }
}
