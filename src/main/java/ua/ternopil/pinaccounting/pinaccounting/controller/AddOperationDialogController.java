package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;

import java.math.BigDecimal;
import java.util.List;

public class AddOperationDialogController {
    @FXML private Label dialogTitle;
    @FXML private Button submitButton;
    @FXML private TextField operationNameField;
    @FXML private ComboBox<String> categoryComboBox;
    @FXML private TextField timeSecondsField;
    @FXML private TextField ratePerSecondField;
    @FXML private Label unitPricePreview;
    @FXML private Label errorLabel;

    private boolean confirmed;
    private Operation operation;
    private Operation editingOperation;

    @FXML
    private void initialize() {
        categoryComboBox.setEditable(true);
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
            operationNameField.setText(editingOperation.getName());
            categoryComboBox.getEditor().setText(editingOperation.getCategoryName());
            timeSecondsField.setText(Integer.toString(editingOperation.getTimeSeconds()));
            ratePerSecondField.setText(UiFormatters.decimal(editingOperation.getRatePerSecond()));
            updatePreview();
        }
    }

    private void updatePreview() {
        try {
            long seconds = Long.parseLong(timeSecondsField.getText().trim());
            BigDecimal rate = parseDecimal(ratePerSecondField.getText());
            if (seconds < 0 || rate.signum() < 0) throw new NumberFormatException();
            BigDecimal price = BigDecimal.valueOf(seconds).multiply(rate).setScale(2, java.math.RoundingMode.HALF_UP);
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
        if (seconds > Integer.MAX_VALUE) {
            showError("Норма часу завелика.");
            timeSecondsField.requestFocus();
            return;
        }
        if (editingOperation == null) {
            operation = new Operation(name, category, (int) seconds);
            operation.setRatePerSecond(rate);
        } else {
            editingOperation.setName(name);
            editingOperation.setCategoryName(category);
            editingOperation.setTimeSeconds((int) seconds);
            editingOperation.setRatePerSecond(rate);
            operation = editingOperation;
        }
        confirmed = true;
        close();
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

    private void close() {
        operationNameField.getScene().getWindow().hide();
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public Operation getOperation() {
        return operation;
    }
}
