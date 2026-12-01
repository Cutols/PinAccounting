package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;

public class ProjectWorkspaceController {
    @FXML
    private Label projectTitle;
    @FXML
    private Label projectDate;
    @FXML
    private Label workerCount;
    @FXML
    private Label operationCount;
    @FXML
    private Label projectTotal;

    private Runnable backAction;

    public void configure(Project project, PayrollCalculatorService calculator, Runnable backAction) {
        this.backAction = backAction;
        projectTitle.setText(project.getName());
        projectDate.setText(project.getCreatedDate());
        workerCount.setText(Integer.toString((int) project.getWorkerIds().stream().distinct().count()));
        operationCount.setText(Integer.toString(project.getOperations().size()));
        projectTotal.setText(UiFormatters.money(calculator.calculateTotalProjectPay(project)));
    }

    @FXML
    private void handleBack() {
        backAction.run();
    }
}
