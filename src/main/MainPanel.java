package main;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.util.Objects;

/**
 * Adapted for ERP - Java 25
 */
public class MainPanel extends Application {

    @Override
    public void start(Stage stage) throws Exception {

        Parent root = FXMLLoader.load(
                Objects.requireNonNull(
                        getClass().getResource("/view/MainPanelView.fxml")
                )
        );

        Scene scene = new Scene(root);

        stage.setScene(scene);
        stage.setTitle("ERP - Gestion commerciale");

        var icon = getClass().getResource("/asset/icon.png");

        if (icon != null) {
            stage.getIcons().add(
                    new Image(icon.toExternalForm())
            );
        }

        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}