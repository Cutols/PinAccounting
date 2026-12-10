package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public class UnsavedChangesDialogController {
    @FXML private VBox dialogCard;
    @FXML private Label dialogTitle;
    @FXML private Label messageLabel;

    private Decision decision = Decision.CANCEL;

    @FXML
    private void initialize() {
        dialogCard.setMinHeight(Region.USE_PREF_SIZE);
        dialogCard.setPrefHeight(Region.USE_COMPUTED_SIZE);
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
    }

    public void configure(String title, String message) {
        dialogTitle.setText(title);
        messageLabel.setText(message);
    }

    @FXML
    private void handleSave() {
        decision = Decision.SAVE;
        close();
    }

    @FXML
    private void handleDiscard() {
        decision = Decision.DISCARD;
        close();
    }

    @FXML
    private void handleCancel() {
        decision = Decision.CANCEL;
        close();
    }

    private void close() {
        messageLabel.getScene().getWindow().hide();
    }

    public Decision getDecision() {
        return decision;
    }

    public enum Decision {
        SAVE,
        DISCARD,
        CANCEL
    }
}
