package com.dion.SmartCampusNavigation.controller;

import java.io.IOException;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;

public class HomeController {
    @FXML
    private void onNavigate(ActionEvent event) {
        loadView(event, "/fxml/dashboard.fxml", "The dashboard could not be opened");
    }

    @FXML
    private void onAbout(ActionEvent event) {
        loadView(event, "/fxml/about.fxml", "The about page could not be opened");
    }

    @FXML
    private void onHome(ActionEvent event) {
        loadView(event, "/fxml/main.fxml", "The home screen could not be opened");
    }

    private void loadView(ActionEvent event, String resource, String errorHeader) {
        try {
            Parent view = FXMLLoader.load(getClass().getResource(resource));
            ((Node) event.getSource()).getScene().setRoot(view);
        } catch (IOException | RuntimeException exception) {
            Throwable cause = exception;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Navigation error");
            alert.setHeaderText(errorHeader);
            alert.setContentText(cause.getMessage() == null ? cause.toString() : cause.getMessage());
            alert.showAndWait();
        }
    }
}
