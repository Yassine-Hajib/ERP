package main;

import javafx.application.Application;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import navigation.SceneRouter;
import security.SessionManager;
import atlantafx.base.theme.PrimerLight;

/** ERP - JavaFX entry point. No dashboard is loaded before login. */
public class MainPanel extends Application {
    @Override
    public void start(Stage stage) throws Exception {
        Application.setUserAgentStylesheet(
                new PrimerLight().getUserAgentStylesheet()
        );

        var icon = getClass().getResource("/asset/icon.png");
        if (icon != null) stage.getIcons().add(new Image(icon.toExternalForm()));
        stage.setOnCloseRequest(e -> SessionManager.clear());
        SceneRouter.showLogin(stage);
        stage.show();
    }

    @Override
    public void stop() {
        SessionManager.clear();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
