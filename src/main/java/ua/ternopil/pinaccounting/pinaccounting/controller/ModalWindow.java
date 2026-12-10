package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import ua.ternopil.pinaccounting.pinaccounting.ui.ZoomPane;

import java.net.URL;

final class ModalWindow {
    private ModalWindow() {
    }

    static void showAndWait(Stage owner, Parent content) {
        Stage modal = new Stage();
        modal.initStyle(StageStyle.TRANSPARENT);
        modal.initOwner(owner);
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setResizable(false);

        StackPane backdrop = new StackPane(content);
        StackPane.setAlignment(content, Pos.CENTER);
        backdrop.getStyleClass().add("modal-backdrop");
        ZoomPane zoomRoot = new ZoomPane(backdrop);
        zoomRoot.setStyle("-fx-background-color: transparent;");
        double zoomFactor = 1.0;
        if (owner.getScene().getRoot() instanceof ZoomPane ownerZoom) {
            zoomFactor = ownerZoom.getZoomFactor();
        }
        Scene ownerScene = owner.getScene();
        Scene modalScene = new Scene(zoomRoot, ownerScene.getWidth(), ownerScene.getHeight());
        modalScene.setFill(Color.TRANSPARENT);
        URL stylesheet = ModalWindow.class.getResource("/ua/ternopil/pinaccounting/pinaccounting/styles.css");
        if (stylesheet != null) {
            modalScene.getStylesheets().add(stylesheet.toExternalForm());
        }
        modal.setScene(modalScene);
        zoomRoot.setZoomFactor(zoomFactor);
        modal.setWidth(ownerScene.getWidth());
        modal.setHeight(ownerScene.getHeight());
        modal.setX(ownerScene.getWindow().getX() + ownerScene.getX());
        modal.setY(ownerScene.getWindow().getY() + ownerScene.getY());
        modal.showAndWait();
    }
}
