package com.dion.SmartCampusNavigation;

import java.io.IOException;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;

public class HomeController {

    @FXML
    private void onNavigate(ActionEvent event) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/dashboard.fxml"));
        Parent dashboard = loader.load();
        ((Node) event.getSource()).getScene().setRoot(dashboard);
    }
}
