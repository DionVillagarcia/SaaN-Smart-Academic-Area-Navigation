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
        try {
            Parent dashboard = FXMLLoader.load(getClass().getResource("/fxml/dashboard.fxml"));
            ((Node) event.getSource()).getScene().setRoot(dashboard);
        } catch (IOException | RuntimeException exception) {
            Throwable cause = exception;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Navigation error");
            alert.setHeaderText("The dashboard could not be opened");
            alert.setContentText(cause.getMessage() == null ? cause.toString() : cause.getMessage());
            alert.showAndWait();
        }
    }

    @FXML
    private void onHelp(ActionEvent event) throws IOException {
        Parent help = FXMLLoader.load(getClass().getResource("/fxml/help.fxml"));
        ((Node) event.getSource()).getScene().setRoot(help);
    }
}
