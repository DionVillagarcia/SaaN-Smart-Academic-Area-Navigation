package com.dion.SmartCampusNavigation.controller;

import java.io.IOException;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;

public class HomeController {
    @FXML
    private void onNavigate(ActionEvent event) throws IOException {
        Parent dashboard = FXMLLoader.load(getClass().getResource("/fxml/dashboard.fxml"));
        ((Node) event.getSource()).getScene().setRoot(dashboard);
    }

    @FXML
    private void onHelp(ActionEvent event) throws IOException {
        Parent help = FXMLLoader.load(getClass().getResource("/fxml/help.fxml"));
        ((Node) event.getSource()).getScene().setRoot(help);
    }
}
