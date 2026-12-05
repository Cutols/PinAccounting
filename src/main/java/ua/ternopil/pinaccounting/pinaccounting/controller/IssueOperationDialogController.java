package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.util.StringConverter;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

public class IssueOperationDialogController {
    @FXML private Label workerNameLabel;
    @FXML private ComboBox<String> categoryComboBox;
    @FXML private ComboBox<Operation> operationComboBox;
    @FXML private TextField quantityField;
    @FXML private Label unitPricePreview;
    @FXML private Label totalPayPreview;
    @FXML private Label errorLabel;

    private Project project;
    private Worker worker;
    private PayrollCalculatorService calculator;
    private BiPredicate<Operation, Long> assignmentHandler;
    private boolean confirmed;

    @FXML
    private void initialize() {
        quantityField.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d*") ? change : null));
        quantityField.textProperty().addListener((observable, previous, current) -> {
            clearError();
            updatePreview();
        });
        categoryComboBox.valueProperty().addListener((observable, previous, current) -> refreshOperations());
        operationComboBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Operation operation) {
                return operation == null ? "" : operationLabel(operation);
            }

            @Override
            public Operation fromString(String value) {
                return operationComboBox.getItems().stream()
                        .filter(operation -> operationLabel(operation).equals(value))
                        .findFirst().orElse(null);
            }
        });
        operationComboBox.setCellFactory(list -> operationCell());
        operationComboBox.setButtonCell(operationCell());
        operationComboBox.valueProperty().addListener((observable, previous, current) -> {
            populateCurrentQuantity(current);
            updatePreview();
            clearError();
        });
    }

    public void configure(Project project, Worker worker, PayrollCalculatorService calculator,
                          BiPredicate<Operation, Long> assignmentHandler) {
        this.project = project;
        this.worker = worker;
        this.calculator = calculator;
        this.assignmentHandler = assignmentHandler;
        workerNameLabel.setText(worker.getFullName());

        Set<String> categories = new LinkedHashSet<>();
        project.getCategories().stream().filter(value -> value != null && !value.isBlank())
                .map(String::trim).forEach(categories::add);
        project.getOperations().stream().filter(operation -> operation != null)
                .map(this::normalizedCategory).forEach(categories::add);
        categoryComboBox.getItems().setAll(categories);
        if (!categoryComboBox.getItems().isEmpty()) {
            categoryComboBox.getSelectionModel().selectFirst();
        }
        refreshOperations();
    }

    private ListCell<Operation> operationCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Operation operation, boolean empty) {
                super.updateItem(operation, empty);
                setText(empty || operation == null ? null : operationLabel(operation));
            }
        };
    }

    private void refreshOperations() {
        if (project == null || operationComboBox == null) return;
        String category = categoryComboBox.getValue();
        List<Operation> operations = project.getOperations().stream()
                .filter(operation -> operation != null && category != null
                        && category.equals(normalizedCategory(operation)))
                .toList();
        operationComboBox.getItems().setAll(operations);
        if (operations.isEmpty()) {
            quantityField.clear();
        } else {
            operationComboBox.getSelectionModel().selectFirst();
        }
        updatePreview();
    }

    private void populateCurrentQuantity(Operation operation) {
        if (operation == null || project == null || worker == null) {
            quantityField.clear();
            return;
        }
        var assignment = project.getAssignment(operation.getId(), worker.getId());
        quantityField.setText(assignment == null || assignment.getQuantity() <= 0
                ? "" : Long.toString(assignment.getQuantity()));
    }

    private void updatePreview() {
        if (calculator == null || operationComboBox == null) return;
        Operation operation = operationComboBox.getValue();
        if (operation == null) {
            unitPricePreview.setText("— ₴/шт.");
            totalPayPreview.setText("— ₴");
            return;
        }
        BigDecimal unitPrice = calculator.calculateUnitPrice(operation);
        unitPricePreview.setText(UiFormatters.decimal(unitPrice) + " ₴/шт.");
        try {
            String value = quantityField.getText().trim();
            long quantity = value.isEmpty() ? 0 : Long.parseLong(value);
            BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(quantity))
                    .setScale(2, RoundingMode.HALF_UP);
            totalPayPreview.setText(UiFormatters.money(total));
        } catch (NumberFormatException exception) {
            totalPayPreview.setText("— ₴");
        }
    }

    private String operationLabel(Operation operation) {
        return operation.getName() + " — " + UiFormatters.decimal(calculator.calculateUnitPrice(operation)) + " ₴/шт.";
    }

    private String normalizedCategory(Operation operation) {
        String value = operation.getCategoryName();
        return value == null || value.isBlank() ? "Без категорії" : value.trim();
    }

    @FXML
    private void handleSubmit() {
        Operation operation = operationComboBox.getValue();
        if (operation == null) {
            showError("Оберіть операцію.");
            operationComboBox.requestFocus();
            return;
        }
        long quantity;
        try {
            quantity = Long.parseLong(quantityField.getText().trim());
            if (quantity <= 0) throw new NumberFormatException();
        } catch (RuntimeException exception) {
            showError("Вкажіть цілу кількість більшу за нуль.");
            quantityField.requestFocus();
            return;
        }
        if (assignmentHandler.test(operation, quantity)) {
            confirmed = true;
            close();
        } else {
            showError("Не вдалося зберегти призначення. Перевірте з'єднання з файлом даних і спробуйте ще раз.");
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

    private void close() {
        workerNameLabel.getScene().getWindow().hide();
    }
}
