package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;

import java.util.Comparator;
import java.util.function.Consumer;

public class EmployeesController {
    @FXML
    private VBox employeeRows;
    @FXML
    private VBox emptyState;
    @FXML
    private HBox tableHeader;
    @FXML
    private Separator tableDivider;
    @FXML
    private ScrollPane rowsScrollPane;
    @FXML
    private Button addEmployeeButton;
    @FXML
    private Button emptyAddButton;

    private PayrollData data;
    private PayrollCalculatorService calculator;
    private Runnable addEmployeeAction;
    private Consumer<Worker> editEmployeeAction;

    public void configure(PayrollData data, PayrollCalculatorService calculator,
                          Runnable addEmployeeAction, Consumer<Worker> editEmployeeAction) {
        this.data = data;
        this.calculator = calculator;
        this.addEmployeeAction = addEmployeeAction;
        this.editEmployeeAction = editEmployeeAction;
        renderEmployees();
    }

    @FXML
    private void handleAddEmployee() {
        addEmployeeAction.run();
    }

    private void renderEmployees() {
        employeeRows.getChildren().clear();
        data.getWorkers().stream()
                .sorted(Comparator.comparing(Worker::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(this::createEmployeeRow)
                .forEach(employeeRows.getChildren()::add);
        boolean hasEmployees = !data.getWorkers().isEmpty();
        emptyState.setVisible(!hasEmployees);
        emptyState.setManaged(!hasEmployees);
        tableHeader.setVisible(hasEmployees);
        tableHeader.setManaged(hasEmployees);
        tableDivider.setVisible(hasEmployees);
        tableDivider.setManaged(hasEmployees);
        rowsScrollPane.setVisible(hasEmployees);
        rowsScrollPane.setManaged(hasEmployees);
    }

    private HBox createEmployeeRow(Worker worker) {
        HBox row = new HBox(22);
        row.getStyleClass().add("data-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setOnMouseClicked(event -> editEmployeeAction.accept(worker));

        Region accent = new Region();
        accent.getStyleClass().add("row-accent");
        accent.setStyle("-fx-background-color: " + safeColor(worker.getAccentColor()) + ";");

        VBox nameBlock = new VBox(3);
        nameBlock.getStyleClass().add("row-primary");
        HBox.setHgrow(nameBlock, Priority.ALWAYS);
        Label name = new Label(worker.getFullName());
        name.getStyleClass().add("row-title");
        Label position = new Label(worker.getPosition());
        position.getStyleClass().add("row-subtitle");
        nameBlock.getChildren().addAll(name, position);

        PayrollCalculatorService.WorkerStatistics statistics =
                calculator.calculateWorkerStatistics(worker.getId(), data.getProjects());
        Label projectCount = new Label(Integer.toString(statistics.projectCount()));
        projectCount.getStyleClass().add("row-count");
        projectCount.setMinWidth(142);
        projectCount.setPrefWidth(142);
        projectCount.setAlignment(Pos.CENTER);

        Label total = new Label(UiFormatters.money(statistics.totalAccrued()));
        total.getStyleClass().add("row-amount");
        total.setMinWidth(235);
        total.setPrefWidth(235);
        total.setAlignment(Pos.CENTER);

        Label arrow = new Label("›");
        arrow.getStyleClass().add("row-arrow");
        arrow.setMinWidth(24);
        arrow.setAlignment(Pos.CENTER_RIGHT);
        row.getChildren().addAll(accent, nameBlock, projectCount, total, arrow);
        return row;
    }

    private String safeColor(String color) {
        return color != null && color.matches("#[0-9A-Fa-f]{6}") ? color : "#7B16F5";
    }
}
