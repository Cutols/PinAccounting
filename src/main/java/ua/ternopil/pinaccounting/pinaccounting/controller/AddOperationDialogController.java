package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.service.CategoryService;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public class AddOperationDialogController {
    @FXML private VBox dialogCard;
    @FXML private Label dialogTitle;
    @FXML private Button deleteButton;
    @FXML private Button submitButton;
    @FXML private TextField operationNameField;
    @FXML private ComboBox<String> categoryComboBox;
    @FXML private TextField timeSecondsField;
    @FXML private TextField ratePerSecondField;
    @FXML private Label unitPricePreview;
    @FXML private Label errorLabel;

    private boolean confirmed;
    private boolean deleted;
    private Operation operation;
    private Operation editingOperation;

    @FXML
    private void initialize() {
        dialogCard.setMinHeight(Region.USE_PREF_SIZE);
        dialogCard.setPrefHeight(Region.USE_COMPUTED_SIZE);
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
        categoryComboBox.setEditable(true);
        timeSecondsField.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d*") ? change : null));
        ratePerSecondField.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d*([.,]\\d{0,3})?") ? change : null));
        timeSecondsField.textProperty().addListener((observable, previous, current) -> updatePreview());
        ratePerSecondField.textProperty().addListener((observable, previous, current) -> updatePreview());
        operationNameField.textProperty().addListener((observable, previous, current) -> clearError());
        categoryComboBox.getEditor().textProperty().addListener((observable, previous, current) -> clearError());
        updatePreview();
    }

    public void configure(List<String> categories, Operation operationToEdit) {
        categoryComboBox.getItems().setAll(categories);
        editingOperation = operationToEdit;
        if (editingOperation != null) {
            dialogTitle.setText("Редагувати операцію");
            submitButton.setText("Зберегти зміни");
            deleteButton.setVisible(true);
            deleteButton.setManaged(true);
            operationNameField.setText(editingOperation.getName());
            categoryComboBox.getEditor().setText(CategoryService.normalize(editingOperation.getCategoryName()));
            timeSecondsField.setText(Integer.toString(editingOperation.getTimeSeconds()));
            ratePerSecondField.setText(UiFormatters.editableDecimal(editingOperation.getRatePerSecond()));
            updatePreview();
        } else {
            deleteButton.setVisible(false);
            deleteButton.setManaged(false);
        }
    }

    private void updatePreview() {
        try {
            long seconds = Long.parseLong(timeSecondsField.getText().trim());
            BigDecimal rate = parseDecimal(ratePerSecondField.getText());
            if (seconds < 0 || rate.signum() < 0) throw new NumberFormatException();
            BigDecimal price = BigDecimal.valueOf(seconds).multiply(rate)
                    .setScale(UiFormatters.MONEY_SCALE, RoundingMode.HALF_UP);
            unitPricePreview.setText(UiFormatters.decimal(price) + " ₴/шт.");
        } catch (RuntimeException exception) {
            unitPricePreview.setText("— ₴/шт.");
        }
    }

    @FXML
    private void handleAdd() {
        String name = value(operationNameField.getText());
        String category = value(categoryComboBox.getEditor().getText());
        String timeValue = value(timeSecondsField.getText());
        BigDecimal rate;
        long seconds;
        try {
            seconds = Long.parseLong(timeValue);
            rate = parseDecimal(ratePerSecondField.getText());
            if (seconds <= 0 || rate.signum() < 0) throw new NumberFormatException();
        } catch (RuntimeException exception) {
            showError("Вкажіть ціле додатне значення часу та невід’ємну ціну секунди.");
            timeSecondsField.requestFocus();
            return;
        }
        if (name.isEmpty()) {
            showError("Введіть назву операції.");
            operationNameField.requestFocus();
            return;
        }
        if (category.isEmpty()) {
            showError("Оберіть або введіть категорію.");
            categoryComboBox.getEditor().requestFocus();
            return;
        }
        category = CategoryService.normalize(category);
        if (seconds > Integer.MAX_VALUE) {
            showError("Норма часу завелика.");
            timeSecondsField.requestFocus();
            return;
        }
        if (editingOperation == null) {
            operation = new Operation(name, category, (int) seconds);
            operation.setRatePerSecond(normalizedRate(rate));
        } else {
            editingOperation.setName(name);
            editingOperation.setCategoryName(category);
            editingOperation.setTimeSeconds((int) seconds);
            editingOperation.setRatePerSecond(normalizedRate(rate));
            operation = editingOperation;
        }
        confirmed = true;
        close();
    }

    @FXML
    private void handleDelete() {
        if (editingOperation == null || !confirmDelete()) return;
        deleted = true;
        close();
    }

    private boolean confirmDelete() {
        try {
            FXMLLoader loader = new FXMLLoader(AddOperationDialogController.class.getResource(
                    "/ua/ternopil/pinaccounting/pinaccounting/operation-delete-dialog.fxml"));
            Parent dialog = loader.load();
            OperationDeleteDialogController controller = loader.getController();
            controller.configure(editingOperation.getName());
            Stage dialogStage = (Stage) deleteButton.getScene().getWindow();
            ModalWindow.showAndWait(dialogStage, dialog);
            return controller.isConfirmed();
        } catch (IOException exception) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Не вдалося відкрити підтвердження видалення.");
            alert.initOwner(deleteButton.getScene().getWindow());
            alert.setHeaderText("Помилка");
            alert.showAndWait();
            return false;
        }
    }

    @FXML
    private void handleCancel() {
        close();
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void clearError() {
        if (errorLabel != null && errorLabel.isVisible()) {
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        }
    }

    private static String value(String value) {
        return value == null ? "" : value.trim();
    }

    private static BigDecimal parseDecimal(String value) {
        String normalized = value(value).replace(" ", "").replace(',', '.');
        return new BigDecimal(normalized);
    }

    private static BigDecimal normalizedRate(BigDecimal rate) {
        BigDecimal scaled = rate.setScale(UiFormatters.MONEY_SCALE, RoundingMode.HALF_UP).stripTrailingZeros();
        return scaled.scale() < 0 ? scaled.setScale(0) : scaled;
    }

    private void close() {
        operationNameField.getScene().getWindow().hide();
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public Operation getOperation() {
        return operation;
    }
}
