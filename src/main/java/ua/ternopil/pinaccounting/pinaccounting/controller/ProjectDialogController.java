package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public class ProjectDialogController {
    @FXML
    private VBox dialogCard;
    @FXML
    private TextField projectNameField;
    @FXML
    private Label errorLabel;

    private boolean confirmed;
    private String projectName;

    @FXML
    private void initialize() {
        dialogCard.setMinHeight(Region.USE_PREF_SIZE);
        dialogCard.setPrefHeight(Region.USE_COMPUTED_SIZE);
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
    }

    @FXML
    private void handleCreate() {
        String value = projectNameField.getText() == null ? "" : projectNameField.getText().trim();
        if (value.isEmpty()) {
            errorLabel.setText("Введіть назву проєкту.");
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
            projectNameField.requestFocus();
            return;
        }
        projectName = value;
        confirmed = true;
        close();
    }

    @FXML
    private void handleCancel() {
        close();
    }

    private void close() {
        projectNameField.getScene().getWindow().hide();
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public String getProjectName() {
        return projectName;
    }
}
