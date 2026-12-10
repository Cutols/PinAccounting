package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Confirmation modal shown before permanently deleting an operation and its assignments.
 */
public class OperationDeleteDialogController {
    @FXML private VBox dialogCard;
    @FXML private Label messageLabel;

    private boolean confirmed;

    @FXML
    private void initialize() {
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
    }

    public void configure(String operationName) {
        String name = operationName == null || operationName.isBlank() ? "Без назви" : operationName.trim();
        messageLabel.setText("Ви дійсно хочете видалити операцію «" + name + "»? "
                + "Усі внесені кількості та нарахування за цією операцією для всіх працівників у проєкті буде "
                + "безповоротно видалено.");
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
