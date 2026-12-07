package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public class RemoveWorkerDialogController {
    @FXML private VBox dialogCard;
    @FXML private Label confirmationMessage;

    private boolean confirmed;

    @FXML
    private void initialize() {
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
    }

    public void configure(String workerName) {
        confirmationMessage.setText("Ви дійсно хочете видалити працівника " + workerName
                + " саме з цього проєкту? Усі його кількості по операціях у межах цього проєкту буде очищено. "
                + "Із загального списку «Співробітники» працівник не видаляється.");
    }

    @FXML
    private void handleConfirm() {
        confirmed = true;
        close();
    }

    @FXML
    private void handleCancel() {
        close();
    }

    private void close() {
        confirmationMessage.getScene().getWindow().hide();
    }

    public boolean isConfirmed() {
        return confirmed;
    }
}
