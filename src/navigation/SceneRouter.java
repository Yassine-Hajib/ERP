package navigation;

import java.io.IOException;
import java.net.URL;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import security.SessionManager;

/** Centralized top-level navigation. The dashboard requires a session. */
public final class SceneRouter {
    private SceneRouter() {}

    public static void showLogin(Stage stage) throws IOException {
        SessionManager.clear();
        Parent root = load("/view/LoginView.fxml");
        stage.setMaximized(false);
        stage.setMinWidth(820);
        stage.setMinHeight(460);
        stage.setScene(new Scene(root));
        stage.setTitle("ERP — Connexion");
        stage.sizeToScene();
        stage.centerOnScreen();
    }

    public static void showDashboard(Stage stage) throws IOException {
        SessionManager.requireAuthenticated();
        Parent root = load("/view/MainPanelView.fxml");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(new Scene(root));
        stage.setTitle("ERP — Gestion commerciale");
        stage.sizeToScene();
        stage.centerOnScreen();
    }

    private static Parent load(String path) throws IOException {
        URL url = SceneRouter.class.getResource(path);
        if (url == null) throw new IOException("Interface introuvable : " + path);
        return FXMLLoader.load(url);
    }
}
