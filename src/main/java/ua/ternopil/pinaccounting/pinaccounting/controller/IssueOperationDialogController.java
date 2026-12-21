package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;
import ua.ternopil.pinaccounting.pinaccounting.service.CategoryService;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

public class IssueOperationDialogController {
    @FXML private VBox dialogCard;
    @FXML private Label workerNameLabel;
    @FXML private ComboBox<String> categoryComboBox;
    @FXML private Button selectAllButton;
    @FXML private VBox operationList;
    @FXML private ScrollPane operationScrollPane;
    @FXML private TextField quantityField;
    @FXML private Label selectedOperationCountPreview;
    @FXML private Label unitPricePreview;
    @FXML private Label totalPayPreview;
    @FXML private Label errorLabel;
    @FXML private Button submitButton;

    private final Set<String> selectedOperationIds = new LinkedHashSet<>();
    private Project project;
    private Worker worker;
    private PayrollCalculatorService calculator;
    private BiPredicate<List<Operation>, Long> assignmentHandler;
    private List<Operation> visibleOperations = List.of();
    private boolean confirmed;

    @FXML
    private void initialize() {
        dialogCard.setMinHeight(Region.USE_PREF_SIZE);
        dialogCard.setPrefHeight(Region.USE_COMPUTED_SIZE);
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
        quantityField.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d*") ? change : null));
        quantityField.textProperty().addListener((observable, previous, current) -> {
            clearError();
            updatePreview();
        });
        categoryComboBox.valueProperty().addListener((observable, previous, current) -> refreshOperations());
        operationScrollPane.setFitToWidth(true);
        operationList.setFillWidth(true);
        updatePreview();
    }

    public void configure(Project project, Worker worker, PayrollCalculatorService calculator,
                          BiPredicate<List<Operation>, Long> assignmentHandler) {
        this.project = project;
        this.worker = worker;
        this.calculator = calculator;
        this.assignmentHandler = assignmentHandler;
        workerNameLabel.setText(worker.getFullName());

        Set<String> categories = new LinkedHashSet<>();
        if (project.getCategories() != null) {
            project.getCategories().stream().filter(value -> value != null && !value.isBlank())
                    .map(CategoryService::normalize).forEach(categories::add);
        }
        if (project.getOperations() != null) {
            project.getOperations().stream().filter(operation -> operation != null)
                    .map(this::normalizedCategory).forEach(categories::add);
        }
        categoryComboBox.getItems().setAll(categories);
        if (!categoryComboBox.getItems().isEmpty()) {
            categoryComboBox.getSelectionModel().selectFirst();
        }
        refreshOperations();
    }

    private void refreshOperations() {
        if (project == null || operationList == null) return;
        String category = categoryComboBox.getValue();
        visibleOperations = project.getOperations() == null || category == null
                ? List.of()
                : project.getOperations().stream()
                .filter(operation -> operation != null && category.equals(normalizedCategory(operation)))
                .toList();

        operationList.getChildren().clear();
        for (Operation operation : visibleOperations) {
            operationList.getChildren().add(createOperationRow(operation));
        }
        if (visibleOperations.isEmpty()) {
            Label emptyLabel = new Label("У цій категорії немає операцій");
            emptyLabel.getStyleClass().add("issue-operation-list-empty");
            operationList.getChildren().add(emptyLabel);
        }
        updateSelectAllButton();
        updatePreview();
    }

    private HBox createOperationRow(Operation operation) {
        String operationId = operation.getId().toString();
        CheckBox checkBox = new CheckBox();
        checkBox.getStyleClass().add("issue-operation-checkbox");
        checkBox.setAccessibleText(operation.getName());
        checkBox.setSelected(selectedOperationIds.contains(operationId));

        Label operationName = new Label(operation.getName());
        operationName.getStyleClass().add("issue-operation-name");
        operationName.setWrapText(true);
        operationName.setTextOverrun(OverrunStyle.CLIP);
        operationName.setMinWidth(0);
        operationName.setMinHeight(Region.USE_PREF_SIZE);
        operationName.setPrefHeight(Region.USE_COMPUTED_SIZE);
        operationName.setMaxHeight(Region.USE_COMPUTED_SIZE);
        operationName.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(operationName, Priority.ALWAYS);

        Label status = createOperationStatus(operation);

        Label price = new Label(UiFormatters.decimal(calculator.calculateUnitPrice(operation)) + " ₴/шт.");
        price.getStyleClass().add("issue-operation-price");
        price.setWrapText(true);
        price.setTextOverrun(OverrunStyle.CLIP);
        price.setMinHeight(Region.USE_PREF_SIZE);
        price.setPrefHeight(Region.USE_COMPUTED_SIZE);
        price.setMaxHeight(Region.USE_COMPUTED_SIZE);

        HBox row = new HBox(9, checkBox, operationName);
        if (status != null) row.getChildren().add(status);
        row.getChildren().add(price);
        row.getStyleClass().add("issue-operation-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(38);
        row.setPrefHeight(Region.USE_COMPUTED_SIZE);
        row.setMaxHeight(Region.USE_COMPUTED_SIZE);
        updateRowSelectionStyle(row, checkBox.isSelected());

        checkBox.selectedProperty().addListener((observable, previous, selected) -> {
            if (selected) selectedOperationIds.add(operationId);
            else selectedOperationIds.remove(operationId);
            updateRowSelectionStyle(row, selected);
            updateSelectAllButton();
            updatePreview();
            clearError();
        });
        row.setOnMouseClicked(event -> {
            if (!(event.getTarget() instanceof Node target) || !isInside(target, checkBox)) {
                checkBox.setSelected(!checkBox.isSelected());
            }
        });
        return row;
    }

    private Label createOperationStatus(Operation operation) {
        boolean existsInProject = project != null && project.getOperations() != null
                && project.getOperations().stream().filter(candidate -> candidate != null)
                .anyMatch(candidate -> operation.getId().equals(candidate.getId()));
        if (!existsInProject) return null;

        var assignment = project.getAssignment(operation.getId(), worker.getId());
        long existingQuantity = assignment == null ? 0 : assignment.getQuantity();
        Label status = new Label(existingQuantity > 0
                ? "Вже видано: " + existingQuantity + " шт."
                : "У проєкті (0 шт.)");
        status.setWrapText(true);
        status.setTextOverrun(OverrunStyle.CLIP);
        status.setMinHeight(Region.USE_PREF_SIZE);
        status.setPrefHeight(Region.USE_COMPUTED_SIZE);
        status.setMaxHeight(Region.USE_COMPUTED_SIZE);
        status.getStyleClass().add("issue-operation-status");
        status.getStyleClass().add(existingQuantity > 0
                ? "issue-operation-status-issued" : "issue-operation-status-project");
        return status;
    }

    private boolean isInside(Node node, Node ancestor) {
        Node current = node;
        while (current != null) {
            if (current == ancestor) return true;
            current = current.getParent();
        }
        return false;
    }

    private void updateRowSelectionStyle(HBox row, boolean selected) {
        if (selected) {
            if (!row.getStyleClass().contains("issue-operation-row-selected")) {
                row.getStyleClass().add("issue-operation-row-selected");
            }
        } else {
            row.getStyleClass().remove("issue-operation-row-selected");
        }
    }

    @FXML
    private void handleSelectAll() {
        if (visibleOperations.isEmpty()) return;
        boolean allSelected = visibleOperations.stream()
                .allMatch(operation -> selectedOperationIds.contains(operation.getId().toString()));
        for (Operation operation : visibleOperations) {
            String operationId = operation.getId().toString();
            if (allSelected) selectedOperationIds.remove(operationId);
            else selectedOperationIds.add(operationId);
        }
        refreshOperations();
    }

    private void updateSelectAllButton() {
        if (selectAllButton == null) return;
        boolean allSelected = !visibleOperations.isEmpty() && visibleOperations.stream()
                .allMatch(operation -> selectedOperationIds.contains(operation.getId().toString()));
        selectAllButton.setText(allSelected ? "Зняти всі" : "Обрати всі");
        selectAllButton.setDisable(visibleOperations.isEmpty());
    }

    private List<Operation> selectedOperations() {
        if (project == null || project.getOperations() == null) return List.of();
        return project.getOperations().stream()
                .filter(operation -> operation != null && selectedOperationIds.contains(operation.getId().toString()))
                .toList();
    }

    private void updatePreview() {
        if (selectedOperationCountPreview == null || unitPricePreview == null || totalPayPreview == null) return;
        List<Operation> selected = selectedOperations();
        selectedOperationCountPreview.setText(selected.size() + " шт.");
        if (selected.isEmpty() || calculator == null) {
            unitPricePreview.setText("— ₴/шт.");
            totalPayPreview.setText("— ₴");
            updateSubmitButton(selected.size());
            return;
        }

        BigDecimal totalUnitPrice = selected.stream()
                .map(calculator::calculateUnitPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(UiFormatters.MONEY_SCALE, RoundingMode.HALF_UP);
        unitPricePreview.setText(UiFormatters.decimal(totalUnitPrice) + " ₴/шт.");
        Long quantity = parsedQuantity();
        if (quantity == null) {
            totalPayPreview.setText("— ₴");
        } else {
            BigDecimal total = totalUnitPrice.multiply(BigDecimal.valueOf(quantity))
                    .setScale(UiFormatters.MONEY_SCALE, RoundingMode.HALF_UP);
            totalPayPreview.setText(UiFormatters.money(total));
        }
        updateSubmitButton(selected.size());
    }

    private void updateSubmitButton(int selectedCount) {
        if (submitButton == null) return;
        submitButton.setText(selectedCount > 1
                ? "Видати операції (" + selectedCount + ")" : "Видати операцію");
        submitButton.setDisable(selectedCount == 0 || parsedQuantity() == null);
    }

    private Long parsedQuantity() {
        if (quantityField == null || quantityField.getText() == null || quantityField.getText().isBlank()) return null;
        try {
            long value = Long.parseLong(quantityField.getText().trim());
            return value > 0 ? value : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String normalizedCategory(Operation operation) {
        return CategoryService.normalize(operation.getCategoryName());
    }

    @FXML
    private void handleSubmit() {
        List<Operation> selected = new ArrayList<>(selectedOperations());
        if (selected.isEmpty()) {
            showError("Оберіть хоча б одну операцію.");
            return;
        }
        Long quantity = parsedQuantity();
        if (quantity == null) {
            showError("Вкажіть цілу кількість більшу за нуль.");
            quantityField.requestFocus();
            return;
        }
        if (assignmentHandler.test(selected, quantity)) {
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

    public boolean isConfirmed() {
        return confirmed;
    }
}
