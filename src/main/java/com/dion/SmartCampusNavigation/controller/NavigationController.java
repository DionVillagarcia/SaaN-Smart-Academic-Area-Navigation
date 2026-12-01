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
    private void onDashboard(ActionEvent event) throws IOException {
        navigate(event, "/fxml/dashboard.fxml");
    }

    @FXML
    private void onDijkstra(ActionEvent event) throws IOException {
        navigate(event, "/fxml/DijkstraAlgo.fxml");
    }

    @FXML
    private void onBfs(ActionEvent event) throws IOException {
        navigate(event, "/fxml/BFSAlgo.fxml");
    }

    @FXML
    private void onDfs(ActionEvent event) throws IOException {
        navigate(event, "/fxml/DFSAlgo.fxml");
    }

    @FXML
    private void onHelp(ActionEvent event) throws IOException {
        navigate(event, "/fxml/help.fxml");
    }

    @FXML
    private void onSettings(ActionEvent event) throws IOException {
        navigate(event, "/fxml/settings.fxml");
    }

    private static void navigate(ActionEvent event, String resource) throws IOException {
        Parent page = FXMLLoader.load(NavigationController.class.getResource(resource));
        ((Node) event.getSource()).getScene().setRoot(page);
    }
}
