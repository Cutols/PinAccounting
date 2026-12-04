package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

public class HomeController {
    @FXML
    private VBox projectRows;
    @FXML
    private VBox emptyState;
    @FXML
    private HBox tableHeader;
    @FXML
    private Label projectNameHeading;
    @FXML
    private Separator tableDivider;
    @FXML
    private ScrollPane rowsScrollPane;
    @FXML
    private Button createProjectButton;
    @FXML
    private Button emptyCreateButton;

    private PayrollData data;
    private PayrollCalculatorService calculator;
    private Runnable createProjectAction;
    private Consumer<Project> openProjectAction;

    @FXML
    private void initialize() {
        projectNameHeading.setMaxWidth(Double.MAX_VALUE);
    }

    public void configure(PayrollData data, PayrollCalculatorService calculator,
                          Runnable createProjectAction, Consumer<Project> openProjectAction) {
        this.data = data;
        this.calculator = calculator;
        this.createProjectAction = createProjectAction;
        this.openProjectAction = openProjectAction;
        renderProjects();
    }

    @FXML
    private void handleCreateProject() {
        createProjectAction.run();
    }

    private void renderProjects() {
        projectRows.getChildren().clear();
        List<Project> recentProjects = new ArrayList<>(data.getProjects());
        recentProjects.sort(Comparator.comparingInt(data.getProjects()::indexOf).reversed());
        for (Project project : recentProjects) {
            projectRows.getChildren().add(createProjectRow(project));
        }
        boolean hasProjects = !recentProjects.isEmpty();
        emptyState.setVisible(!hasProjects);
        emptyState.setManaged(!hasProjects);
        tableHeader.setVisible(hasProjects);
        tableHeader.setManaged(hasProjects);
        tableDivider.setVisible(hasProjects);
        tableDivider.setManaged(hasProjects);
        rowsScrollPane.setVisible(hasProjects);
        rowsScrollPane.setManaged(hasProjects);
    }

    private HBox createProjectRow(Project project) {
        HBox row = new HBox(22);
        row.getStyleClass().add("data-row");
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        row.setOnMouseClicked(event -> openProjectAction.accept(project));

        Region accent = new Region();
        accent.getStyleClass().add("row-accent");
        accent.setStyle("-fx-background-color: " + safeColor(project.getAccentColor(), "#7B16F5") + ";");

        VBox nameBlock = new VBox(3);
        nameBlock.getStyleClass().add("row-primary");
        nameBlock.setMinWidth(0);
        nameBlock.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(nameBlock, javafx.scene.layout.Priority.ALWAYS);
        Label name = new Label(project.getName());
        name.getStyleClass().add("row-title");
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        name.setTextOverrun(OverrunStyle.ELLIPSIS);
        Label date = new Label(project.getCreatedDate());
        date.getStyleClass().add("row-subtitle");
        date.setMinWidth(0);
        date.setMaxWidth(Double.MAX_VALUE);
        date.setTextOverrun(OverrunStyle.ELLIPSIS);
        nameBlock.getChildren().addAll(name, date);

        Label workerCount = new Label(Integer.toString((int) project.getWorkerIds().stream().distinct().count()));
        workerCount.getStyleClass().add("row-count");
        workerCount.setMinWidth(142);
        workerCount.setPrefWidth(142);
        workerCount.setMaxWidth(142);
        workerCount.setAlignment(javafx.geometry.Pos.CENTER);

        Label total = new Label(UiFormatters.money(calculator.calculateTotalProjectPay(project)));
        total.getStyleClass().add("row-amount");
        total.setMinWidth(235);
        total.setPrefWidth(235);
        total.setMaxWidth(235);
        total.setAlignment(javafx.geometry.Pos.CENTER);

        Label arrow = new Label("›");
        arrow.getStyleClass().add("row-arrow");
        arrow.setMinWidth(24);
        arrow.setPrefWidth(24);
        arrow.setMaxWidth(24);
        arrow.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        row.getChildren().addAll(accent, nameBlock, workerCount, total, arrow);
        return row;
    }

    private String safeColor(String color, String fallback) {
        return color != null && color.matches("#[0-9A-Fa-f]{6}") ? color : fallback;
    }
}
