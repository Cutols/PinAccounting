package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public class ProjectDeleteDialogController {
    @FXML
    private VBox dialogCard;
    @FXML
    private Label messageLabel;

    private boolean confirmed;

    @FXML
    private void initialize() {
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
    }

    public void configure(String projectName) {
        String name = projectName == null || projectName.isBlank() ? "Без назви" : projectName;
        messageLabel.setText("Ви дійсно хочете видалити проєкт «" + name + "»? "
                + "Усі дані про операції, кількості та нарахування в межах цього проєкту буде "
                + "безповоротно видалено. Працівники залишаться в загальному списку "
                + "«Співробітники».");
    }

    @FXML
    private void handleDelete() {
        confirmed = true;
        close();
    }

    @FXML
    private void handleCancel() {
        close();
    }

    private void close() {
        messageLabel.getScene().getWindow().hide();
    }

    public boolean isConfirmed() {
        return confirmed;
    }
}
