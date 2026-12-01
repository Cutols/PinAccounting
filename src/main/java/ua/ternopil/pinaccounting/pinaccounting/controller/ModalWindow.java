package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.net.URL;

final class ModalWindow {
    private ModalWindow() {
    }

    static void showAndWait(Stage owner, Parent content) {
        Stage modal = new Stage(StageStyle.TRANSPARENT);
        modal.initOwner(owner);
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setResizable(false);

        StackPane backdrop = new StackPane(content);
        backdrop.getStyleClass().add("modal-backdrop");
        Scene scene = new Scene(backdrop, owner.getScene().getWidth(), owner.getScene().getHeight(), Color.TRANSPARENT);
        URL stylesheet = ModalWindow.class.getResource("/ua/ternopil/pinaccounting/pinaccounting/styles.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }
        modal.setScene(scene);
        modal.setWidth(owner.getScene().getWidth());
        modal.setHeight(owner.getScene().getHeight());
        modal.setX(owner.getX() + (owner.getWidth() - modal.getWidth()) / 2);
        modal.setY(owner.getY() + (owner.getHeight() - modal.getHeight()) / 2);
        modal.showAndWait();
    }
}
