package com.dion.SmartCampusNavigation;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

/** Opens the window and loads main.fxml, which creates MainController and fills its @FXML fields. */
public class Main extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        // Leading "/" = start from the root of src/main/resources.
        // So this file must be at src/main/resources/fxml/main.fxml.
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main.fxml"));
        Parent root = loader.load();

        stage.setScene(new Scene(root, 1100, 700));
        stage.setTitle("Custom Map and Navigation System");
        stage.centerOnScreen();
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}