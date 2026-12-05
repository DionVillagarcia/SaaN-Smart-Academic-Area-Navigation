package com.dion.SmartCampusNavigation.controller;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;

import java.io.IOException;

/** Shared navigation handlers for the non-dashboard pages. */
public class NavigationController {
    @FXML
    private void onHome(ActionEvent event) throws IOException {
        navigate(event, "/fxml/main.fxml");
    }

    @FXML
    private void onDashboard(ActionEvent event) throws IOException {
        navigate(event, "/fxml/dashboard.fxml");
    }

    @FXML
    private void onAlgorithm(ActionEvent event) throws IOException {
        navigate(event, "/fxml/algorithms.fxml");
    }

    private static void navigate(ActionEvent event, String resource) throws IOException {
        Parent page = FXMLLoader.load(NavigationController.class.getResource(resource));
        ((Node) event.getSource()).getScene().setRoot(page);
    }
}
