package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.animation.PauseTransition;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;
import ua.ternopil.pinaccounting.pinaccounting.service.UpdateService;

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
    @FXML
    private Label versionLabel;
    @FXML
    private Label updateStatusLabel;
    @FXML
    private Button checkUpdatesButton;

    private PayrollData data;
    private PayrollCalculatorService calculator;
    private Runnable createProjectAction;
    private Consumer<Project> openProjectAction;
    private Consumer<Project> duplicateProjectAction;
    private Consumer<Project> deleteProjectAction;
    private Consumer<Consumer<UpdateService.CheckResult>> checkUpdatesAction;
    private PauseTransition statusHideDelay;

    @FXML
    private void initialize() {
        projectNameHeading.setMaxWidth(Double.MAX_VALUE);
        versionLabel.setText("v" + UpdateService.CURRENT_VERSION);
    }

    public void configure(PayrollData data, PayrollCalculatorService calculator,
                          Runnable createProjectAction, Consumer<Project> openProjectAction,
                          Consumer<Project> duplicateProjectAction, Consumer<Project> deleteProjectAction) {
        configure(data, calculator, createProjectAction, openProjectAction,
                duplicateProjectAction, deleteProjectAction, null);
    }

    public void configure(PayrollData data, PayrollCalculatorService calculator,
                          Runnable createProjectAction, Consumer<Project> openProjectAction,
                          Consumer<Project> duplicateProjectAction, Consumer<Project> deleteProjectAction,
                          Consumer<Consumer<UpdateService.CheckResult>> checkUpdatesAction) {
        this.data = data;
        this.calculator = calculator;
        this.createProjectAction = createProjectAction;
        this.openProjectAction = openProjectAction;
        this.duplicateProjectAction = duplicateProjectAction;
        this.deleteProjectAction = deleteProjectAction;
        this.checkUpdatesAction = checkUpdatesAction;
        renderProjects();
    }

    @FXML
    private void handleCreateProject() {
        createProjectAction.run();
    }

    @FXML
    private void handleCheckUpdates() {
        if (checkUpdatesAction == null || checkUpdatesButton.isDisabled()) return;
        if (statusHideDelay != null) statusHideDelay.stop();
        updateStatusLabel.setVisible(false);
        updateStatusLabel.setManaged(false);
        checkUpdatesButton.setDisable(true);
        checkUpdatesButton.setText("Перевірка…");
        checkUpdatesAction.accept(result -> {
            checkUpdatesButton.setDisable(false);
            checkUpdatesButton.setText("Оновити");
            if (result == null) return;
            switch (result.status()) {
                case UPDATE_AVAILABLE -> {
                    // Update dialog opens from MainController.
                }
                case UP_TO_DATE -> showUpdateStatus("Актуальна версія", false);
                case FAILED -> showUpdateStatus("Не вдалося перевірити", true);
            }
        });
    }

    private void showUpdateStatus(String text, boolean error) {
        updateStatusLabel.getStyleClass().removeAll("home-update-status-ok", "home-update-status-error");
        updateStatusLabel.getStyleClass().add(error ? "home-update-status-error" : "home-update-status-ok");
        updateStatusLabel.setText(text);
        updateStatusLabel.setVisible(true);
        updateStatusLabel.setManaged(true);
        if (statusHideDelay != null) statusHideDelay.stop();
        statusHideDelay = new PauseTransition(Duration.seconds(3.5));
        statusHideDelay.setOnFinished(event -> {
            updateStatusLabel.setVisible(false);
            updateStatusLabel.setManaged(false);
        });
        statusHideDelay.playFromStart();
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
        row.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                openProjectAction.accept(project);
            }
        });
        row.setOnContextMenuRequested(event -> {
            createProjectContextMenu(project).show(row, event.getScreenX(), event.getScreenY());
            event.consume();
        });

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

    private ContextMenu createProjectContextMenu(Project project) {
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("project-context-menu");

        MenuItem duplicateItem = contextMenuItem(
                "Дублювати проєкт",
                "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z",
                false);
        duplicateItem.setOnAction(event -> duplicateProjectAction.accept(project));

        MenuItem deleteItem = contextMenuItem(
                "Видалити проєкт",
                "M16 9v10H8V9h8m-1.5-6h-5l-1 1H5v2h14V4h-3.5l-1-1zM18 7H6v12c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7z",
                true);
        deleteItem.setOnAction(event -> deleteProjectAction.accept(project));
        menu.getItems().setAll(duplicateItem, deleteItem);
        return menu;
    }

    private MenuItem contextMenuItem(String text, String path, boolean destructive) {
        SVGPath icon = new SVGPath();
        icon.setContent(path);
        icon.getStyleClass().add("project-menu-icon");
        icon.setStyle("-fx-fill: " + (destructive ? "#EF4444" : "#374151") + ";");
        icon.setScaleX(0.68);
        icon.setScaleY(0.68);

        StackPane iconBox = new StackPane(icon);
        iconBox.setMinSize(16, 16);
        iconBox.setPrefSize(16, 16);
        iconBox.setMaxSize(16, 16);

        Label label = new Label(text);
        label.getStyleClass().add("project-context-menu-label");
        if (destructive) label.getStyleClass().add("project-context-menu-danger-label");
        HBox graphic = new HBox(9, iconBox, label);
        graphic.setAlignment(Pos.CENTER_LEFT);

        MenuItem item = new MenuItem();
        item.setGraphic(graphic);
        if (destructive) item.getStyleClass().add("delete-project-menu-item");
        return item;
    }

    private String safeColor(String color, String fallback) {
        return color != null && color.matches("#[0-9A-Fa-f]{6}") ? color : fallback;
    }
}
