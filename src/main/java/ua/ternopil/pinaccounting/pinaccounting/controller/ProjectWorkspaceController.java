package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.util.Duration;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.WorkAssignment;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;
import ua.ternopil.pinaccounting.pinaccounting.service.ProjectReportService;
import ua.ternopil.pinaccounting.pinaccounting.ui.ZoomPane;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class ProjectWorkspaceController {
    private static final double WORKER_COLUMN_WIDTH = 190;
    private static final double HORIZONTAL_BAR_HEIGHT = 18;
    private static final double TABLE_HEADER_HEIGHT = 52;
    private static final double CATEGORY_ROW_HEIGHT = 38;
    private static final double OPERATION_ROW_HEIGHT = 44;
    private static final double CATEGORY_SUBTOTAL_ROW_HEIGHT = 36;
    private static final double TABLE_FOOTER_HEIGHT = 46;

    @FXML private Label projectTitle;
    @FXML private ToggleButton overviewModeButton;
    @FXML private ToggleButton workerModeButton;
    @FXML private HBox workerModeControls;
    @FXML private ComboBox<Worker> workerModeComboBox;
    @FXML private Button addOperationButton;
    @FXML private Button addWorkerButton;
    @FXML private Button issueOperationButton;
    @FXML private VBox tableCard;
    @FXML private HBox tableHeader;
    @FXML private ScrollPane tableVerticalScroll;
    @FXML private HBox tableBody;
    @FXML private HBox tableFooter;
    @FXML private Label saveToast;

    private Project project;
    private PayrollData data;
    private PayrollCalculatorService calculator;
    private Stage owner;
    private Runnable backAction;
    private BooleanSupplier saveAction;
    private Supplier<Worker> createWorkerAction;
    private final Set<String> collapsedCategories = new LinkedHashSet<>();
    private final Set<UUID> pendingWorkerIds = new LinkedHashSet<>();
    private boolean unsavedChanges;
    private ScrollPane headerWorkerScroll;
    private ScrollPane bodyWorkerScroll;
    private ScrollPane footerWorkerScroll;
    private Popup workerPopup;
    private TextField workerSearchField;
    private VBox workerChoices;
    private Button popupAddButton;
    private double leftWidth = 600;
    private double centerWidth = 300;
    private double rightColumnWidth = 148;
    private double tableWorkerColumnWidth = WORKER_COLUMN_WIDTH;
    private boolean perWorkerMode;
    private double uiScale = 1.0;

    @FXML
    private void initialize() {
        workerModeComboBox.setCellFactory(list -> workerModeCell(false));
        workerModeComboBox.setButtonCell(workerModeCell(true));
        workerModeComboBox.setOnAction(event -> renderTable());
        workerModeComboBox.valueProperty().addListener((observable, previous, current) ->
                issueOperationButton.setDisable(current == null));
        tableCard.widthProperty().addListener((observable, previous, current) -> {
            if (project != null && Math.abs(current.doubleValue() - previous.doubleValue()) > 3) renderTable();
        });
    }

    private ListCell<Worker> workerModeCell(boolean buttonCell) {
        return new ListCell<>() {
            private final HBox content = new HBox(scaled(9));
            private final Label initials = new Label();
            private final Label fullName = new Label();

            {
                content.setAlignment(Pos.CENTER_LEFT);
                initials.getStyleClass().add("worker-mode-badge");
                fullName.getStyleClass().add("worker-mode-name");
                fullName.setMaxWidth(Double.MAX_VALUE);
                fullName.setTextOverrun(OverrunStyle.ELLIPSIS);
                HBox.setHgrow(fullName, Priority.ALWAYS);
                content.getChildren().addAll(initials, fullName);
                getStyleClass().add(buttonCell ? "worker-mode-button-cell" : "worker-mode-option");
            }

            @Override
            protected void updateItem(Worker worker, boolean empty) {
                super.updateItem(worker, empty);
                setText(null);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                if (worker == null) {
                    setGraphic(null);
                    if (buttonCell) setText("Оберіть працівника");
                    return;
                }
                Color accent = safeColor(worker.getAccentColor());
                initials.setText(UiFormatters.initials(worker.getFullName()));
                initials.setStyle("-fx-background-color: " + toHex(accent.interpolate(Color.WHITE, 0.82))
                        + "; -fx-text-fill: " + toHex(accent) + ";");
                fullName.setText(worker.getFullName());
                setGraphic(content);
            }
        };
    }

    public void configure(Project project, PayrollData data, PayrollCalculatorService calculator, Stage owner,
                          Runnable backAction, BooleanSupplier saveAction, Supplier<Worker> createWorkerAction) {
        this.project = project;
        this.data = data;
        this.calculator = calculator;
        this.owner = owner;
        this.backAction = backAction;
        this.saveAction = saveAction;
        this.createWorkerAction = createWorkerAction;
        if (owner.getScene().getRoot() instanceof ZoomPane zoomPane) {
            uiScale = zoomPane.getZoomFactor();
        }
        projectTitle.setText(project.getName());
        workerModeComboBox.setItems(FXCollections.observableArrayList(projectWorkers()));
        if (!workerModeComboBox.getItems().isEmpty()) workerModeComboBox.getSelectionModel().selectFirst();
        renderTable();
    }

    public void setUiScale(double scale) {
        double next = Math.max(0.60, Math.min(1.30, scale));
        if (Math.abs(uiScale - next) < 0.001) return;
        uiScale = next;
        workerModeComboBox.setCellFactory(list -> workerModeCell(false));
        workerModeComboBox.setButtonCell(workerModeCell(true));
        renderTable();
    }

    @FXML private void handleBack() { backAction.run(); }

    public boolean hasUnsavedChanges() {
        return unsavedChanges;
    }

    public void markSaved() {
        unsavedChanges = false;
    }

    public void markUnsavedChanges() {
        unsavedChanges = true;
    }

    @FXML
    private void handleSave() {
        if (saveAction.getAsBoolean()) {
            markSaved();
            saveToast.setVisible(true);
            saveToast.setManaged(true);
            PauseTransition pause = new PauseTransition(Duration.seconds(1.7));
            pause.setOnFinished(event -> {
                saveToast.setVisible(false);
                saveToast.setManaged(false);
            });
            pause.playFromStart();
        }
    }

    @FXML
    private void handleModeChange() {
        perWorkerMode = workerModeButton.isSelected();
        workerModeControls.setVisible(perWorkerMode);
        workerModeControls.setManaged(perWorkerMode);
        addOperationButton.setVisible(!perWorkerMode);
        addOperationButton.setManaged(!perWorkerMode);
        addWorkerButton.setVisible(!perWorkerMode);
        addWorkerButton.setManaged(!perWorkerMode);
        issueOperationButton.setVisible(perWorkerMode);
        issueOperationButton.setManaged(perWorkerMode);
        issueOperationButton.setDisable(workerModeComboBox.getValue() == null);
        renderTable();
    }

    @FXML
    private void handleAddOperation() {
        showOperationDialog(null);
    }

    private void showOperationDialog(Operation operationToEdit) {
        try {
            FXMLLoader loader = new FXMLLoader(ProjectWorkspaceController.class.getResource(
                    "/ua/ternopil/pinaccounting/pinaccounting/add-operation-dialog.fxml"));
            Parent dialog = loader.load();
            AddOperationDialogController controller = loader.getController();
            controller.configure(project.getCategories(), operationToEdit);
            ModalWindow.showAndWait(owner, dialog);
            if (!controller.isConfirmed()) return;
            Operation operation = controller.getOperation();
            if (operationToEdit == null) project.getOperations().add(operation);
            if (!project.getCategories().contains(operation.getCategoryName())) {
                project.getCategories().add(operation.getCategoryName());
            }
            unsavedChanges = true;
            renderTable();
        } catch (IOException exception) {
            showError("Не вдалося відкрити форму операції", exception);
        }
    }

    @FXML
    private void handleIssueOperation() {
        Worker worker = workerModeComboBox.getValue();
        if (worker == null) return;
        try {
            FXMLLoader loader = new FXMLLoader(ProjectWorkspaceController.class.getResource(
                    "/ua/ternopil/pinaccounting/pinaccounting/issue-operation-dialog.fxml"));
            Parent dialog = loader.load();
            IssueOperationDialogController controller = loader.getController();
            controller.configure(project, worker, calculator,
                    (operations, quantity) -> saveIssuedOperations(worker, operations, quantity));
            ModalWindow.showAndWait(owner, dialog);
        } catch (IOException exception) {
            showError("Не вдалося відкрити форму видачі операції", exception);
        }
    }

    private boolean saveIssuedOperations(Worker worker, List<Operation> operations, long quantity) {
        Map<UUID, WorkAssignment> previousAssignments = new LinkedHashMap<>();
        boolean hadUnsavedChanges = unsavedChanges;
        for (Operation operation : operations) {
            previousAssignments.put(operation.getId(), project.getAssignment(operation.getId(), worker.getId()));
            project.putAssignment(new WorkAssignment(operation.getId(), worker.getId(), quantity));
        }
        if (saveAction.getAsBoolean()) {
            unsavedChanges = false;
            renderTable();
            return true;
        }
        previousAssignments.forEach((operationId, previousAssignment) -> {
            String key = Project.assignmentKey(operationId, worker.getId());
            if (previousAssignment == null) project.getAssignments().remove(key);
            else project.putAssignment(previousAssignment);
        });
        unsavedChanges = hadUnsavedChanges;
        return false;
    }

    @FXML
    private void handleAddWorker() {
        if (workerPopup != null && workerPopup.isShowing()) {
            workerPopup.hide();
            return;
        }
        showWorkerPopover();
    }

    @FXML
    private void handleReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Зберегти звіт проєкту");
        chooser.setInitialFileName(safeFileName(project.getName()) + "-звіт.pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
        java.io.File selected = chooser.showSaveDialog(owner);
        if (selected == null) return;
        try {
            new ProjectReportService().write(project, workersById(), calculator, Path.of(selected.toURI()));
            Alert alert = new Alert(Alert.AlertType.INFORMATION, "PDF-звіт проєкту створено.");
            alert.initOwner(owner);
            alert.setHeaderText("Звіт готовий");
            alert.showAndWait();
        } catch (IOException exception) {
            showError("Не вдалося створити PDF-звіт", exception);
        }
    }

    private void renderTable() {
        if (project == null || tableCard == null) return;
        double oldHorizontal = bodyWorkerScroll == null ? 0 : bodyWorkerScroll.getHvalue();
        double oldVertical = tableVerticalScroll.getVvalue();
        List<Worker> visibleWorkers = selectedWorkersForTable();
        double fullWidth = Math.max(scaled(640), tableCard.getWidth() - scaled(18));
        rightColumnWidth = fullWidth < scaled(900) ? scaled(128) : scaled(148);
        double operationWidth = Math.max(scaled(220), Math.min(scaled(355), Math.round(fullWidth * 0.235 * uiScale)));
        double metricWidth = Math.max(scaled(120), Math.min(scaled(145), Math.round(fullWidth * 0.12 * uiScale)));
        double rateWidth = metricWidth;
        double unitPriceWidth = Math.max(scaled(100), Math.min(scaled(132), Math.round(fullWidth * 0.095 * uiScale)));
        leftWidth = operationWidth + metricWidth + rateWidth + unitPriceWidth;
        centerWidth = Math.max(scaled(120), Math.round(fullWidth - leftWidth - rightColumnWidth));
        Map<String, Double> leftColumns = new LinkedHashMap<>();
        leftColumns.put("operation", operationWidth);
        leftColumns.put("time", metricWidth);
        leftColumns.put("rate", rateWidth);
        leftColumns.put("price", unitPriceWidth);
        tableWorkerColumnWidth = visibleWorkers.isEmpty() ? scaled(WORKER_COLUMN_WIDTH)
                : Math.max(scaled(WORKER_COLUMN_WIDTH), Math.round(centerWidth / visibleWorkers.size()));
        boolean showWorkerHorizontalBar = !perWorkerMode && visibleWorkers.size() > 1
                && tableWorkerColumnWidth * visibleWorkers.size() > centerWidth + 1;

        VBox leftRows = new VBox(0);
        VBox centerRows = new VBox(0);
        VBox rightRows = new VBox(0);
        Map<String, List<Operation>> grouped = groupOperations();
        if (perWorkerMode) {
            Worker selectedWorker = workerModeComboBox.getValue();
            grouped.replaceAll((category, operations) -> operations.stream()
                    .filter(operation -> selectedWorker != null
                            && assignmentQuantity(operation.getId(), selectedWorker.getId()) > 0)
                    .toList());
            grouped.entrySet().removeIf(entry -> entry.getValue().isEmpty());
        }
        List<String> categories = orderedCategories().stream().filter(grouped::containsKey).toList();
        if (grouped.isEmpty()) {
            String message = perWorkerMode && workerModeComboBox.getValue() != null
                    ? "Для цього працівника ще немає призначених операцій."
                    : "Додайте першу операцію, щоб почати розрахунок.";
            leftRows.getChildren().add(emptyLeftRow(leftWidth, message));
            centerRows.getChildren().add(emptyCenterRow(Math.max(centerWidth,
                    tableWorkerColumnWidth * visibleWorkers.size())));
            rightRows.getChildren().add(emptyRightRow());
        } else {
            for (String category : categories) {
                if (!grouped.containsKey(category)) continue;
                leftRows.getChildren().add(categoryBand(category, leftWidth, true));
                centerRows.getChildren().add(categoryBand(category, Math.max(centerWidth,
                        tableWorkerColumnWidth * Math.max(1, visibleWorkers.size())), false));
                rightRows.getChildren().add(categoryBand("", rightColumnWidth, false));
                if (collapsedCategories.contains(category)) continue;
                for (Operation operation : grouped.get(category)) {
                    leftRows.getChildren().add(operationLeftRow(operation, leftColumns));
                    centerRows.getChildren().add(operationWorkerRow(operation, visibleWorkers));
                    rightRows.getChildren().add(operationRightCell(operation));
                }
                List<Operation> categoryOperations = grouped.get(category);
                leftRows.getChildren().add(categorySubtotalLeftRow(leftColumns, categoryOperations));
                centerRows.getChildren().add(categorySubtotalWorkerRow(visibleWorkers));
                rightRows.getChildren().add(categorySubtotalRightCell());
            }
        }
        if (showWorkerHorizontalBar) {
            leftRows.getChildren().add(spacer(scaled(HORIZONTAL_BAR_HEIGHT)));
            rightRows.getChildren().add(spacer(scaled(HORIZONTAL_BAR_HEIGHT)));
        }

        tableHeader.setSpacing(0);
        tableBody.setSpacing(0);
        tableFooter.setSpacing(0);
        VBox.setVgrow(tableHeader, Priority.NEVER);
        VBox.setVgrow(tableVerticalScroll, Priority.ALWAYS);
        VBox.setVgrow(tableFooter, Priority.NEVER);
        tableVerticalScroll.setMaxHeight(Double.MAX_VALUE);
        Parent leftHeader = createLeftHeader(leftColumns);
        ScrollPane centerHeader = makeHeaderWorkerScroll(visibleWorkers);
        Parent rightHeader = createRightHeader(perWorkerMode ? "Нараховано, ₴" : "Разом, шт.");
        tableHeader.getChildren().setAll(leftHeader, centerHeader, rightHeader);
        setComputedHeight(tableHeader, scaled(TABLE_HEADER_HEIGHT));
        setFixedWidth(leftRows, leftWidth);
        setFixedWidth(rightRows, rightColumnWidth);
        setComputedHeight(leftRows, scaled(OPERATION_ROW_HEIGHT));
        setComputedHeight(centerRows, scaled(OPERATION_ROW_HEIGHT));
        setComputedHeight(rightRows, scaled(OPERATION_ROW_HEIGHT));
        double centerRowsHeight = centerRows.getChildren().stream()
                .mapToDouble(node -> node.prefHeight(-1)).sum();
        ScrollPane bodyScroll = makeBodyWorkerScroll(centerRows, visibleWorkers, centerRowsHeight,
                showWorkerHorizontalBar);
        tableBody.getChildren().setAll(leftRows,
                bodyScroll,
                createRightRows(rightRows));
        setComputedHeight(tableBody, scaled(OPERATION_ROW_HEIGHT));
        tableFooter.getChildren().setAll(createFooterLabel(leftWidth), makeFooterWorkerScroll(visibleWorkers),
                createFooterTotal());
        setComputedHeight(tableFooter, scaled(TABLE_FOOTER_HEIGHT));
        ZoomPane.applyRenderingHints(tableCard);
        synchronizeHorizontalScroll();
        Platform.runLater(() -> {
            synchronizeHeaderHeights(leftHeader, centerHeader, rightHeader);
            synchronizeBodyRowHeights(leftRows, centerRows, rightRows, bodyScroll, showWorkerHorizontalBar);
            if (bodyWorkerScroll != null) bodyWorkerScroll.setHvalue(oldHorizontal);
            tableVerticalScroll.setVvalue(oldVertical);
        });
    }

    private List<Worker> selectedWorkersForTable() {
        if (perWorkerMode) {
            Worker selected = workerModeComboBox.getValue();
            if (selected != null && project.getWorkerIds().contains(selected.getId())) return List.of(selected);
            return List.of();
        }
        return projectWorkers();
    }

    private List<Worker> projectWorkers() {
        Map<UUID, Worker> all = workersById();
        return project.getWorkerIds().stream().filter(Objects::nonNull).distinct()
                .map(all::get).filter(Objects::nonNull).toList();
    }

    private Map<UUID, Worker> workersById() {
        return data.getWorkers().stream().filter(Objects::nonNull)
                .collect(Collectors.toMap(Worker::getId, worker -> worker, (first, ignored) -> first,
                        LinkedHashMap::new));
    }

    private Map<String, List<Operation>> groupOperations() {
        Map<String, List<Operation>> grouped = new LinkedHashMap<>();
        for (Operation operation : project.getOperations()) {
            if (operation == null) continue;
            String category = operation.getCategoryName() == null || operation.getCategoryName().isBlank()
                    ? "Без категорії" : operation.getCategoryName().trim();
            grouped.computeIfAbsent(category, ignored -> new ArrayList<>()).add(operation);
        }
        return grouped;
    }

    private List<String> orderedCategories() {
        Map<String, List<Operation>> grouped = groupOperations();
        List<String> ordered = new ArrayList<>();
        project.getCategories().stream().filter(Objects::nonNull).map(String::trim)
                .filter(grouped::containsKey).forEach(category -> {
                    if (!ordered.contains(category)) ordered.add(category);
                });
        grouped.keySet().forEach(category -> {
            if (!ordered.contains(category)) ordered.add(category);
        });
        return ordered;
    }

    private HBox createLeftHeader(Map<String, Double> columns) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("workspace-left-row");
        grid.setHgap(0);
        grid.setVgap(0);
        grid.setSnapToPixel(true);
        addColumnConstraints(grid, columns.values().stream().mapToDouble(Double::doubleValue).toArray());
        addHeaderCell(grid, "Операція", 0, columns.get("operation"), "");
        addHeaderCell(grid, "Норма часу,\nс/шт.", 1, columns.get("time"), "center");
        addHeaderCell(grid, "Ціна секунди,\n₴/с", 2, columns.get("rate"), "center");
        addHeaderCell(grid, "Розцінка,\n₴/шт.", 3, columns.get("price"), "center unit-price-cell");
        grid.setMinWidth(leftWidth);
        grid.setPrefWidth(leftWidth);
        grid.setMaxWidth(leftWidth);
        setComputedHeight(grid, scaled(TABLE_HEADER_HEIGHT));
        return headerWrap(grid);
    }

    private ScrollPane makeHeaderWorkerScroll(List<Worker> workers) {
        HBox content = new HBox(0);
        if (workers.isEmpty()) {
            content.getChildren().add(headerPlaceholder("Працівники проєкту", centerWidth));
        } else {
            for (Worker worker : workers) content.getChildren().add(workerHeaderCell(worker));
        }
        double contentWidth = Math.max(centerWidth, tableWorkerColumnWidth * workers.size());
        ScrollPane scroll = workerScroll(content, contentWidth, centerWidth, false, scaled(TABLE_HEADER_HEIGHT));
        setComputedHeight(scroll, scaled(TABLE_HEADER_HEIGHT));
        return scroll;
    }

    private ScrollPane makeBodyWorkerScroll(VBox rows, List<Worker> workers, double rowsHeight,
                                            boolean showHorizontalBar) {
        double contentWidth = Math.max(centerWidth, tableWorkerColumnWidth * Math.max(1, workers.size()));
        rows.setMinWidth(contentWidth);
        rows.setPrefWidth(contentWidth);
        rows.setMaxWidth(contentWidth);
        setComputedHeight(rows, scaled(OPERATION_ROW_HEIGHT));
        double bodyHeight = rowsHeight + (showHorizontalBar ? scaled(HORIZONTAL_BAR_HEIGHT) : 0);
        bodyWorkerScroll = workerScroll(rows, contentWidth, centerWidth, showHorizontalBar, bodyHeight);
        setComputedHeight(bodyWorkerScroll, scaled(OPERATION_ROW_HEIGHT));
        return bodyWorkerScroll;
    }

    private ScrollPane makeFooterWorkerScroll(List<Worker> workers) {
        HBox content = new HBox(0);
        if (!perWorkerMode && !workers.isEmpty()) {
            for (Worker worker : workers) {
                Label amount = tableCell(UiFormatters.money(calculator.calculateTotalWorkerPay(project, worker.getId())),
                        "workspace-footer-worker", tableWorkerColumnWidth, scaled(TABLE_FOOTER_HEIGHT));
                content.getChildren().add(amount);
            }
        }
        double contentWidth = Math.max(centerWidth, tableWorkerColumnWidth * workers.size());
        if (content.getChildren().isEmpty()) content.getChildren().add(spacer(contentWidth));
        return workerScroll(content, contentWidth, centerWidth, false, scaled(TABLE_FOOTER_HEIGHT));
    }

    private ScrollPane workerScroll(Parent content, double contentWidth, double viewWidth, boolean showBar,
                                   double viewportHeight) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToHeight(false);
        scroll.setFitToWidth(false);
        scroll.setPannable(true);
        scroll.setHbarPolicy(showBar ? ScrollPane.ScrollBarPolicy.AS_NEEDED : ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinWidth(viewWidth);
        scroll.setPrefWidth(viewWidth);
        scroll.setMaxWidth(viewWidth);
        setFixedHeight(scroll, viewportHeight);
        scroll.getStyleClass().add("workspace-horizontal-scroll");
        if (content instanceof Region region) {
            region.setMinWidth(contentWidth);
            region.setPrefWidth(contentWidth);
            region.setMaxWidth(contentWidth);
        }
        return scroll;
    }

    private void synchronizeHorizontalScroll() {
        headerWorkerScroll = (ScrollPane) tableHeader.getChildren().get(1);
        footerWorkerScroll = (ScrollPane) tableFooter.getChildren().get(1);
        if (bodyWorkerScroll == null) return;
        bodyWorkerScroll.hvalueProperty().addListener((observable, previous, current) -> {
            double value = current.doubleValue();
            if (headerWorkerScroll != null) headerWorkerScroll.setHvalue(value);
            if (footerWorkerScroll != null) footerWorkerScroll.setHvalue(value);
        });
        headerWorkerScroll.hvalueProperty().addListener((observable, previous, current) -> {
            if (bodyWorkerScroll != null) bodyWorkerScroll.setHvalue(current.doubleValue());
        });
        footerWorkerScroll.hvalueProperty().addListener((observable, previous, current) -> {
            if (bodyWorkerScroll != null) bodyWorkerScroll.setHvalue(current.doubleValue());
        });
    }

    private void synchronizeHeaderHeights(Parent leftHeader, ScrollPane centerHeader, Parent rightHeader) {
        if (!(leftHeader instanceof Region left) || !(rightHeader instanceof Region right)) return;
        left.applyCss();
        centerHeader.applyCss();
        right.applyCss();
        double target = Math.max(scaled(TABLE_HEADER_HEIGHT), Math.max(
                preferredHeight(left, leftWidth), Math.max(
                        preferredSectionHeight(centerHeader, centerWidth), preferredHeight(right, rightColumnWidth))));
        setSynchronizedHeight(left, target);
        setSynchronizedHeight(centerHeader, target);
        setSynchronizedHeight(right, target);
        tableHeader.requestLayout();
    }

    private void synchronizeBodyRowHeights(VBox leftRows, VBox centerRows, VBox rightRows,
                                           ScrollPane bodyScroll, boolean showHorizontalBar) {
        leftRows.applyCss();
        centerRows.applyCss();
        rightRows.applyCss();
        leftRows.layout();
        int rowsToSynchronize = Math.min(centerRows.getChildren().size(),
                Math.min(leftRows.getChildren().size(), rightRows.getChildren().size()));
        for (int i = 0; i < rowsToSynchronize; i++) {
            if (!(leftRows.getChildren().get(i) instanceof Region left)
                    || !(centerRows.getChildren().get(i) instanceof Region center)
                    || !(rightRows.getChildren().get(i) instanceof Region right)) continue;
            left.applyCss();
            center.applyCss();
            right.applyCss();
            double target = Math.max(preferredHeight(left, leftWidth), Math.max(
                    preferredHeight(center, centerWidth), preferredHeight(right, rightColumnWidth)));
            if (left.getHeight() > 0) target = Math.max(target, left.getHeight());
            target = Math.ceil(target);
            setSynchronizedHeight(left, target);
            setSynchronizedHeight(center, target);
            setSynchronizedHeight(right, target);

            double rowMinHeight = target;
            left.heightProperty().addListener((observable, previous, current) -> {
                if (current.doubleValue() <= 0) return;
                double height = Math.max(rowMinHeight, Math.ceil(current.doubleValue()));
                setSynchronizedHeight(left, height);
                setSynchronizedHeight(center, height);
                setSynchronizedHeight(right, height);
                updateBodyRowsHeight(centerRows, bodyScroll, showHorizontalBar);
            });
        }
        updateBodyRowsHeight(centerRows, bodyScroll, showHorizontalBar);
        leftRows.requestLayout();
        centerRows.requestLayout();
        rightRows.requestLayout();
        tableBody.requestLayout();
    }

    private double preferredSectionHeight(Region section, double width) {
        if (section instanceof ScrollPane scroll && scroll.getContent() instanceof Region content) {
            double contentWidth = content.prefWidth(-1);
            return preferredHeight(content, contentWidth > 0 ? contentWidth : width);
        }
        return preferredHeight(section, width);
    }

    private double preferredHeight(Region region, double width) {
        double minHeight = region.minHeight(width);
        double prefHeight = region.prefHeight(width);
        if (!Double.isFinite(minHeight) || minHeight < 0) minHeight = 0;
        if (!Double.isFinite(prefHeight) || prefHeight < 0) prefHeight = minHeight;
        return Math.ceil(Math.max(minHeight, prefHeight));
    }

    private void setSynchronizedHeight(Region region, double height) {
        setComputedHeight(region, height);
        if (region instanceof ScrollPane scroll && scroll.getContent() instanceof Region content) {
            setSynchronizedHeight(content, height);
        } else if (region instanceof Pane pane) {
            pane.getChildrenUnmodifiable().stream()
                    .filter(Node::isManaged)
                    .filter(Region.class::isInstance)
                    .map(Region.class::cast)
                    .forEach(child -> setSynchronizedHeight(child, height));
        }
    }

    private void updateBodyRowsHeight(VBox centerRows, ScrollPane bodyScroll, boolean showHorizontalBar) {
        double rowsHeight = centerRows.getChildren().stream()
                .filter(Region.class::isInstance)
                .map(Region.class::cast)
                .mapToDouble(region -> Math.max(region.minHeight(-1), region.prefHeight(-1)))
                .sum();
        setComputedHeight(centerRows, rowsHeight);
        setFixedHeight(bodyScroll, rowsHeight + (showHorizontalBar ? scaled(HORIZONTAL_BAR_HEIGHT) : 0));
    }

    private HBox headerWrap(Parent node) {
        HBox wrap = new HBox(node);
        wrap.setMinWidth(leftWidth);
        wrap.setPrefWidth(leftWidth);
        wrap.setMaxWidth(leftWidth);
        setComputedHeight(wrap, scaled(TABLE_HEADER_HEIGHT));
        return wrap;
    }

    private GridPane operationLeftRow(Operation operation, Map<String, Double> columns) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("workspace-left-row");
        grid.setHgap(0);
        grid.setVgap(0);
        grid.setSnapToPixel(true);
        addColumnConstraints(grid, columns.values().stream().mapToDouble(Double::doubleValue).toArray());
        Label name = dynamicTableCell(operation.getName(), "operation-name-cell",
                columns.get("operation"), scaled(OPERATION_ROW_HEIGHT));
        name.setAlignment(Pos.CENTER_LEFT);
        Label time = dynamicTableCell(Integer.toString(operation.getTimeSeconds()),
                "workspace-data-cell centered-cell", columns.get("time"), scaled(OPERATION_ROW_HEIGHT));
        Label rate = dynamicTableCell(UiFormatters.decimal(operation.getRatePerSecond()),
                "workspace-data-cell centered-cell", columns.get("rate"), scaled(OPERATION_ROW_HEIGHT));
        Label price = dynamicTableCell(UiFormatters.decimal(calculator.calculateUnitPrice(operation)),
                "workspace-data-cell centered-cell unit-price-cell", columns.get("price"),
                scaled(OPERATION_ROW_HEIGHT));
        makeOperationFieldEditable(name, operation, "Редагувати назву операції");
        makeOperationFieldEditable(time, operation, "Редагувати норму часу");
        makeOperationFieldEditable(rate, operation, "Редагувати ціну секунди");
        grid.add(name, 0, 0);
        grid.add(time, 1, 0);
        grid.add(rate, 2, 0);
        grid.add(price, 3, 0);
        setComputedHeight(grid, scaled(OPERATION_ROW_HEIGHT));
        grid.setMinWidth(leftWidth);
        grid.setPrefWidth(leftWidth);
        grid.setMaxWidth(leftWidth);
        return grid;
    }

    private void makeOperationFieldEditable(Label cell, Operation operation, String hint) {
        cell.getStyleClass().add("operation-editable");
        cell.setCursor(Cursor.HAND);
        cell.setTooltip(new Tooltip(hint + " — натисніть, щоб відкрити редагування."));
        cell.setOnMouseClicked(event -> showOperationDialog(operation));
    }

    private HBox operationWorkerRow(Operation operation, List<Worker> workers) {
        HBox row = new HBox(0);
        row.getStyleClass().add("workspace-center-row");
        if (workers.isEmpty()) {
            row.getChildren().add(dynamicTableCell("Додайте працівників до проєкту", "workspace-empty-cell",
                    Math.max(centerWidth, tableWorkerColumnWidth), scaled(OPERATION_ROW_HEIGHT)));
        } else {
            for (Worker worker : workers) {
                long quantity = assignmentQuantity(operation.getId(), worker.getId());
                Label value = tableLabel(quantity == 0 ? "—" : Long.toString(quantity),
                        "quantity-cell" + (quantity > 0 ? " quantity-filled" : ""));
                value.setMinWidth(tableWorkerColumnWidth);
                value.setPrefWidth(tableWorkerColumnWidth);
                value.setMaxWidth(tableWorkerColumnWidth);
                setComputedHeight(value, scaled(OPERATION_ROW_HEIGHT));
                value.setOnMouseClicked(event -> beginQuantityEdit(value, operation, worker, quantity));
                row.getChildren().add(value);
            }
        }
        setComputedHeight(row, scaled(OPERATION_ROW_HEIGHT));
        return row;
    }

    private GridPane categorySubtotalLeftRow(Map<String, Double> columns, List<Operation> operations) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("workspace-left-row");
        grid.setHgap(0);
        grid.setVgap(0);
        grid.setSnapToPixel(true);
        addColumnConstraints(grid, columns.values().stream().mapToDouble(Double::doubleValue).toArray());

        Label label = tableCell("Разом за категорією:", "category-subtotal-cell category-subtotal-label",
                columns.get("operation"), scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        label.setAlignment(Pos.CENTER_LEFT);
        Label time = tableCell("", "category-subtotal-cell", columns.get("time"),
                scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        Label rate = tableCell("", "category-subtotal-cell", columns.get("rate"),
                scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        BigDecimal total = categoryUnitPriceTotal(operations);
        Label price = tableCell(UiFormatters.decimal(total),
                "category-subtotal-cell category-subtotal-value centered-cell", columns.get("price"),
                scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        String breakdown = operations.stream().map(calculator::calculateUnitPrice)
                .map(UiFormatters::decimal).collect(Collectors.joining(" + "));
        if (!breakdown.isBlank()) {
            price.setTooltip(new Tooltip("Сума розцінок: " + breakdown + " = "
                    + UiFormatters.decimal(total) + " ₴/шт."));
        }

        grid.add(label, 0, 0);
        grid.add(time, 1, 0);
        grid.add(rate, 2, 0);
        grid.add(price, 3, 0);
        setFixedWidth(grid, leftWidth);
        setFixedHeight(grid, scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        return grid;
    }

    private HBox categorySubtotalWorkerRow(List<Worker> workers) {
        HBox row = new HBox(0);
        row.getStyleClass().add("workspace-center-row");
        if (workers.isEmpty()) {
            row.getChildren().add(tableCell("", "category-subtotal-cell",
                    Math.max(centerWidth, tableWorkerColumnWidth), scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT)));
        } else {
            for (int i = 0; i < workers.size(); i++) {
                row.getChildren().add(tableCell("", "category-subtotal-cell", tableWorkerColumnWidth,
                        scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT)));
            }
        }
        setFixedHeight(row, scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        return row;
    }

    private Label categorySubtotalRightCell() {
        return tableCell("", "category-subtotal-cell", rightColumnWidth,
                scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
    }

    private BigDecimal categoryUnitPriceTotal(List<Operation> operations) {
        return operations.stream().map(calculator::calculateUnitPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    private void beginQuantityEdit(Label cell, Operation operation, Worker worker, long current) {
        TextField editor = new TextField(current == 0 ? "" : Long.toString(current));
        editor.getStyleClass().add("quantity-editor");
        editor.setAlignment(Pos.CENTER);
        editor.setMinWidth(tableWorkerColumnWidth - scaled(32));
        editor.setPrefWidth(tableWorkerColumnWidth - scaled(32));
        editor.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d*") ? change : null));
        int index = cell.getParent() instanceof HBox parent ? parent.getChildren().indexOf(cell) : -1;
        if (!(cell.getParent() instanceof HBox row) || index < 0) return;
        row.getChildren().set(index, editor);
        editor.requestFocus();
        editor.selectAll();
        boolean[] committed = {false};
        Runnable commit = () -> {
            if (committed[0]) return;
            committed[0] = true;
            String text = editor.getText().trim();
            long quantity = 0;
            try {
                if (!text.isEmpty()) quantity = Long.parseLong(text);
            } catch (NumberFormatException exception) {
                showError("Кількість має бути цілим числом.", exception);
            }
            String key = Project.assignmentKey(operation.getId(), worker.getId());
            if (quantity <= 0) project.getAssignments().remove(key);
            else project.putAssignment(new WorkAssignment(operation.getId(), worker.getId(), quantity));
            if (quantity != current) unsavedChanges = true;
            renderTable();
        };
        editor.setOnAction(event -> commit.run());
        editor.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                committed[0] = true;
                renderTable();
            }
        });
        editor.focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            if (!isFocused) commit.run();
        });
    }

    private Label operationRightCell(Operation operation) {
        if (perWorkerMode) {
            Worker worker = workerModeComboBox.getValue();
            BigDecimal pay = worker == null ? BigDecimal.ZERO
                    : calculator.calculateRowWorkerPay(project, operation, worker.getId());
            long quantity = worker == null ? 0 : assignmentQuantity(operation.getId(), worker.getId());
            return dynamicTableCell(quantity == 0 ? "—" : UiFormatters.money(pay),
                    "workspace-right-row" + (quantity > 0 ? " emphasized-cell" : ""),
                    rightColumnWidth, scaled(OPERATION_ROW_HEIGHT));
        }
        long total = calculator.calculateTotalOperationQty(project, operation.getId());
        return dynamicTableCell(total == 0 ? "—" : Long.toString(total), "workspace-right-row emphasized-cell",
                rightColumnWidth, scaled(OPERATION_ROW_HEIGHT));
    }

    private long assignmentQuantity(UUID operationId, UUID workerId) {
        WorkAssignment assignment = project.getAssignment(operationId, workerId);
        return assignment == null ? 0 : assignment.getQuantity();
    }

    private HBox createRightHeader(String title) {
        Label label = dynamicTableCell(title, "workspace-header-cell centered-cell right-header-cell",
                rightColumnWidth, scaled(TABLE_HEADER_HEIGHT));
        HBox wrapper = new HBox(label);
        wrapper.setMinWidth(rightColumnWidth);
        wrapper.setPrefWidth(rightColumnWidth);
        wrapper.setMaxWidth(rightColumnWidth);
        setComputedHeight(wrapper, scaled(TABLE_HEADER_HEIGHT));
        return wrapper;
    }

    private VBox createRightRows(VBox rows) {
        rows.setMinWidth(rightColumnWidth);
        rows.setPrefWidth(rightColumnWidth);
        rows.setMaxWidth(rightColumnWidth);
        return rows;
    }

    private HBox createFooterLabel(double width) {
        Label label = tableCell("Нараховано, ₴", "workspace-footer-label", width,
                scaled(TABLE_FOOTER_HEIGHT));
        HBox wrapper = new HBox(label);
        wrapper.setMinWidth(width);
        wrapper.setPrefWidth(width);
        wrapper.setMaxWidth(width);
        setFixedHeight(wrapper, scaled(TABLE_FOOTER_HEIGHT));
        return wrapper;
    }

    private HBox createFooterTotal() {
        BigDecimal total = perWorkerMode && workerModeComboBox.getValue() != null
                ? calculator.calculateTotalWorkerPay(project, workerModeComboBox.getValue().getId())
                : calculator.calculateTotalProjectPay(project);
        Label label = tableCell(UiFormatters.money(total), "workspace-footer-total", rightColumnWidth,
                scaled(TABLE_FOOTER_HEIGHT));
        HBox wrapper = new HBox(label);
        wrapper.setMinWidth(rightColumnWidth);
        wrapper.setPrefWidth(rightColumnWidth);
        wrapper.setMaxWidth(rightColumnWidth);
        setFixedHeight(wrapper, scaled(TABLE_FOOTER_HEIGHT));
        return wrapper;
    }

    private Label workerHeaderCell(Worker worker) {
        HBox content = new HBox(scaled(10));
        content.setAlignment(Pos.CENTER_LEFT);
        content.setPadding(new Insets(0, scaled(12), 0, scaled(12)));
        Label badge = badge(worker, true);
        Label name = new Label(worker.getFullName());
        name.getStyleClass().add("worker-column-name");
        name.setWrapText(true);
        name.setTextOverrun(OverrunStyle.CLIP);
        name.setMinHeight(Region.USE_PREF_SIZE);
        name.setPrefHeight(Region.USE_COMPUTED_SIZE);
        name.setMaxHeight(Region.USE_COMPUTED_SIZE);
        name.setMaxWidth(tableWorkerColumnWidth - scaled(70));
        content.getChildren().addAll(badge, name);
        content.getStyleClass().add("worker-header-cell");
        setComputedHeight(content, scaled(TABLE_HEADER_HEIGHT));
        content.setMinWidth(tableWorkerColumnWidth);
        content.setPrefWidth(tableWorkerColumnWidth);
        content.setMaxWidth(tableWorkerColumnWidth);
        Tooltip.install(content, new Tooltip(worker.getFullName() + " · " +
                projectWorkerCategory(worker)));
        return asHeaderLabel(content);
    }

    private Label asHeaderLabel(HBox content) {
        Label holder = new Label();
        holder.setGraphic(content);
        holder.getStyleClass().add("workspace-worker-header-holder");
        holder.setMinWidth(tableWorkerColumnWidth);
        holder.setPrefWidth(tableWorkerColumnWidth);
        holder.setMaxWidth(tableWorkerColumnWidth);
        holder.setWrapText(true);
        holder.setTextOverrun(OverrunStyle.CLIP);
        setComputedHeight(holder, scaled(TABLE_HEADER_HEIGHT));
        return holder;
    }

    private Label badge(Worker worker, boolean large) {
        Label badge = new Label(UiFormatters.initials(worker.getFullName()));
        badge.getStyleClass().add(large ? "workspace-worker-badge-large" : "workspace-worker-badge");
        Color accent = safeColor(worker.getAccentColor());
        Color pastel = accent.interpolate(Color.WHITE, 0.82);
        badge.setStyle("-fx-background-color: " + toHex(pastel) + "; -fx-text-fill: " + toHex(accent) + ";");
        return badge;
    }

    private Label tableLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().addAll("workspace-data-cell");
        for (String style : styleClass.split(" ")) if (!style.isBlank()) label.getStyleClass().add(style);
        label.setAlignment(Pos.CENTER);
        label.setWrapText(true);
        label.setTextOverrun(OverrunStyle.CLIP);
        label.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        return label;
    }

    private Label tableCell(String text, String styleClass, double width, double height) {
        Label label = tableLabel(text, styleClass);
        label.setMinWidth(width);
        label.setPrefWidth(width);
        label.setMaxWidth(width);
        setFixedHeight(label, height);
        label.setWrapText(true);
        return label;
    }

    private Label dynamicTableCell(String text, String styleClass, double width, double minimumHeight) {
        Label label = tableLabel(text, styleClass);
        setFixedWidth(label, width);
        label.setPadding(new Insets(scaled(8), scaled(12), scaled(8), scaled(12)));
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.setPrefHeight(Region.USE_COMPUTED_SIZE);
        label.setMaxHeight(Region.USE_COMPUTED_SIZE);
        if (styleClass.contains("category-band")) label.setMinHeight(minimumHeight);
        return label;
    }

    private void addColumnConstraints(GridPane grid, double... widths) {
        for (double width : widths) {
            ColumnConstraints constraint = new ColumnConstraints(width, width, width);
            grid.getColumnConstraints().add(constraint);
        }
    }

    private void addHeaderCell(GridPane grid, String text, int column, double width, String extraStyle) {
        Label label = dynamicTableCell(text, "workspace-header-cell " + extraStyle, width,
                scaled(TABLE_HEADER_HEIGHT));
        grid.add(label, column, 0);
    }

    private Label headerPlaceholder(String text, double width) {
        return dynamicTableCell(text, "workspace-header-cell centered-cell", width,
                scaled(TABLE_HEADER_HEIGHT));
    }

    private Label categoryBand(String category, double width, boolean showName) {
        String arrow = collapsedCategories.contains(category) ? "›   " : "⌄   ";
        Label label = dynamicTableCell(showName ? arrow + category : "", "category-band", width,
                scaled(CATEGORY_ROW_HEIGHT));
        if (showName) {
            label.setAlignment(Pos.CENTER_LEFT);
            label.setOnMouseClicked(event -> {
                if (!collapsedCategories.add(category)) collapsedCategories.remove(category);
                renderTable();
            });
            label.setTooltip(new Tooltip("Згорнути або розгорнути категорію"));
        }
        return label;
    }

    private Label emptyLeftRow(double width, String message) {
        Label label = tableCell(message,
                "workspace-empty-cell left-empty-cell", width, scaled(116));
        label.setAlignment(Pos.CENTER_LEFT);
        return label;
    }

    private Label emptyCenterRow(double width) {
        return tableCell("", "workspace-empty-cell", width, scaled(116));
    }

    private Label emptyRightRow() {
        return tableCell("", "workspace-empty-cell", rightColumnWidth, scaled(116));
    }

    private Region spacer(double height) {
        Region region = new Region();
        region.setMinHeight(height);
        region.setPrefHeight(height);
        region.setMaxHeight(height);
        return region;
    }

    private Region spacer(double width, double height) {
        Region region = new Region();
        region.setMinWidth(width);
        region.setPrefWidth(width);
        region.setMaxWidth(width);
        region.setMinHeight(height);
        region.setPrefHeight(height);
        region.setMaxHeight(height);
        return region;
    }

    private double scaled(double basePixels) {
        return Math.max(1, Math.round(basePixels * uiScale));
    }

    private void setFixedHeight(Region region, double height) {
        region.setMinHeight(height);
        region.setPrefHeight(height);
        region.setMaxHeight(height);
    }

    private void setComputedHeight(Region region, double minimumHeight) {
        region.setMinHeight(minimumHeight);
        region.setPrefHeight(Region.USE_COMPUTED_SIZE);
        region.setMaxHeight(Region.USE_PREF_SIZE);
    }

    private void setFixedWidth(Region region, double width) {
        region.setMinWidth(width);
        region.setPrefWidth(width);
        region.setMaxWidth(width);
    }

    private void showWorkerPopover() {
        pendingWorkerIds.clear();
        workerPopup = new Popup();
        workerPopup.setAutoHide(true);
        workerPopup.setAutoFix(true);
        VBox popupContent = new VBox(scaled(14));
        popupContent.getStyleClass().add("worker-popover");
        popupContent.setMinWidth(scaled(380));
        popupContent.setPrefWidth(scaled(380));
        popupContent.setMaxWidth(scaled(380));
        popupContent.setMaxHeight(scaled(640));
        popupContent.setStyle("-fx-font-size: " + String.format(java.util.Locale.US, "%.2fpx;", 14.0 * uiScale));
        String scaledStylesheet = ZoomPane.scaledStylesheetUrl(uiScale);
        if (!scaledStylesheet.isBlank()) popupContent.getStylesheets().add(scaledStylesheet);
        Label title = new Label("Додати до проєкту");
        title.getStyleClass().add("popover-title");
        workerSearchField = new TextField();
        workerSearchField.setPromptText("Пошук за ім'ям");
        workerSearchField.getStyleClass().add("form-field");
        workerChoices = new VBox(scaled(5));
        ScrollPane choicesScroll = new ScrollPane(workerChoices);
        choicesScroll.setFitToWidth(true);
        choicesScroll.setPrefViewportHeight(scaled(300));
        choicesScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        choicesScroll.getStyleClass().add("popover-list-scroll");
        Button quickCreate = new Button("+ Створити нового працівника");
        quickCreate.getStyleClass().add("popover-quick-create");
        quickCreate.setMaxWidth(Double.MAX_VALUE);
        quickCreate.setOnAction(event -> handleQuickCreateWorker());
        popupAddButton = new Button("Додати до проєкту");
        popupAddButton.getStyleClass().add("primary-button");
        popupAddButton.setMaxWidth(Double.MAX_VALUE);
        popupAddButton.setOnAction(event -> applyWorkerSelection());
        popupContent.getChildren().addAll(title, workerSearchField, choicesScroll, quickCreate, popupAddButton);
        ZoomPane.applyRenderingHints(popupContent);
        workerSearchField.textProperty().addListener((observable, previous, current) -> renderWorkerChoices());
        renderWorkerChoices();
        workerPopup.getContent().setAll(popupContent);
        Point2D point = addWorkerButton.localToScreen(0, addWorkerButton.getHeight());
        if (point != null) workerPopup.show(addWorkerButton, point.getX(), point.getY());
    }

    private void renderWorkerChoices() {
        if (workerChoices == null || project == null) return;
        workerChoices.getChildren().clear();
        String query = workerSearchField == null || workerSearchField.getText() == null
                ? "" : workerSearchField.getText().trim().toLowerCase(java.util.Locale.ROOT);
        List<Worker> matches = data.getWorkers().stream().filter(Objects::nonNull)
                .filter(worker -> worker.getFullName().toLowerCase(java.util.Locale.ROOT).contains(query))
                .sorted(Comparator.comparing(Worker::getFullName, String.CASE_INSENSITIVE_ORDER)).toList();
        if (matches.isEmpty()) {
            Label empty = new Label(data.getWorkers().isEmpty()
                    ? "У довіднику ще немає працівників." : "За вашим запитом нікого не знайдено.");
            empty.getStyleClass().add("popover-empty");
            empty.setWrapText(true);
            workerChoices.getChildren().add(empty);
        }
        for (Worker worker : matches) workerChoices.getChildren().add(workerChoiceRow(worker));
        popupAddButton.setDisable(pendingWorkerIds.isEmpty());
    }

    private HBox workerChoiceRow(Worker worker) {
        boolean included = project.getWorkerIds().contains(worker.getId());
        boolean selected = pendingWorkerIds.contains(worker.getId());
        HBox row = new HBox(scaled(10));
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(scaled(10), scaled(8), scaled(10), scaled(8)));
        row.getStyleClass().add("popover-worker-row");
        if (selected) row.getStyleClass().add("popover-worker-selected");
        Label badge = badge(worker, false);
        VBox text = new VBox(scaled(2));
        HBox.setHgrow(text, Priority.ALWAYS);
        Label name = new Label(worker.getFullName());
        name.getStyleClass().add("popover-worker-name");
        Label position = new Label(project.getWorkerCategories().getOrDefault(worker.getId().toString(),
                worker.getPosition()));
        position.getStyleClass().add("popover-worker-position");
        text.getChildren().addAll(name, position);
        HBox actions = new HBox(scaled(5));
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setMinWidth(scaled(94));
        actions.setPrefWidth(scaled(94));
        actions.setMaxWidth(scaled(94));
        actions.getStyleClass().add("popover-row-actions");
        if (included) {
            Label status = new Label("У проєкті");
            status.getStyleClass().add("popover-already-added");
            Button removeButton = new Button();
            removeButton.getStyleClass().add("popover-remove-button");
            removeButton.setFocusTraversable(false);
            SVGPath icon = new SVGPath();
            icon.setContent("M5 2H11V3H14V4H2V3H5V2ZM4 5H12L11.4 14H4.6L4 5ZM6 6V12M10 6V12");
            icon.getStyleClass().add("popover-remove-icon");
            removeButton.setGraphic(icon);
            Tooltip.install(removeButton, new Tooltip("Видалити з проєкту"));
            removeButton.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> event.consume());
            removeButton.setOnAction(event -> {
                event.consume();
                if (confirmRemoveWorker(worker)) removeWorkerFromProject(worker);
            });
            actions.getChildren().addAll(status, removeButton);
        } else {
            Label check = new Label(selected ? "✓" : "");
            check.getStyleClass().add("popover-check");
            check.setMinWidth(scaled(22));
            actions.getChildren().add(check);
        }
        row.getChildren().addAll(badge, text, actions);
        if (!included) {
            row.setOnMouseClicked(event -> {
                if (!pendingWorkerIds.add(worker.getId())) pendingWorkerIds.remove(worker.getId());
                renderWorkerChoices();
            });
        }
        return row;
    }

    private boolean confirmRemoveWorker(Worker worker) {
        try {
            FXMLLoader loader = new FXMLLoader(ProjectWorkspaceController.class.getResource(
                    "/ua/ternopil/pinaccounting/pinaccounting/remove-worker-confirmation.fxml"));
            Parent dialog = loader.load();
            RemoveWorkerDialogController controller = loader.getController();
            controller.configure(worker.getFullName());
            ModalWindow.showAndWait(owner, dialog);
            return controller.isConfirmed();
        } catch (IOException exception) {
            showError("Не вдалося відкрити підтвердження видалення", exception);
            return false;
        }
    }

    private void removeWorkerFromProject(Worker worker) {
        UUID workerId = worker.getId();
        List<UUID> previousWorkerIds = new ArrayList<>(project.getWorkerIds());
        Map<String, WorkAssignment> previousAssignments = new LinkedHashMap<>(project.getAssignments());
        Map<String, String> previousWorkerCategories = new LinkedHashMap<>(project.getWorkerCategories());
        boolean hadUnsavedChanges = unsavedChanges;

        project.getWorkerIds().removeIf(workerId::equals);
        project.getAssignments().entrySet().removeIf(entry -> {
            WorkAssignment assignment = entry.getValue();
            return assignment == null
                    ? entry.getKey() != null && entry.getKey().endsWith("_" + workerId)
                    : workerId.equals(assignment.getWorkerId());
        });
        project.getWorkerCategories().remove(workerId.toString());

        if (!saveAction.getAsBoolean()) {
            project.setWorkerIds(previousWorkerIds);
            project.setAssignments(previousAssignments);
            project.setWorkerCategories(previousWorkerCategories);
            unsavedChanges = hadUnsavedChanges;
            return;
        }

        unsavedChanges = false;
        pendingWorkerIds.remove(workerId);
        Worker previouslySelected = workerModeComboBox.getValue();
        List<Worker> remainingWorkers = projectWorkers();
        workerModeComboBox.getSelectionModel().clearSelection();
        workerModeComboBox.setItems(FXCollections.observableArrayList(remainingWorkers));
        Worker nextSelected = previouslySelected != null && !workerId.equals(previouslySelected.getId())
                ? remainingWorkers.stream()
                    .filter(candidate -> candidate.getId().equals(previouslySelected.getId()))
                    .findFirst().orElse(null)
                : null;
        if (nextSelected != null) workerModeComboBox.getSelectionModel().select(nextSelected);
        else if (!remainingWorkers.isEmpty()) workerModeComboBox.getSelectionModel().selectFirst();
        renderWorkerChoices();
        renderTable();
    }

    private void handleQuickCreateWorker() {
        workerPopup.hide();
        Worker worker = createWorkerAction.get();
        if (worker != null) {
            pendingWorkerIds.add(worker.getId());
            unsavedChanges = true;
        }
        showWorkerPopover();
        if (worker != null) pendingWorkerIds.add(worker.getId());
        renderWorkerChoices();
    }

    private void applyWorkerSelection() {
        boolean changed = false;
        for (UUID workerId : pendingWorkerIds) {
            if (!project.getWorkerIds().contains(workerId)) {
                project.getWorkerIds().add(workerId);
                changed = true;
            }
        }
        if (changed) unsavedChanges = true;
        workerPopup.hide();
        pendingWorkerIds.clear();
        workerModeComboBox.setItems(FXCollections.observableArrayList(projectWorkers()));
        if (workerModeComboBox.getValue() == null && !workerModeComboBox.getItems().isEmpty()) {
            workerModeComboBox.getSelectionModel().selectFirst();
        }
        renderTable();
    }

    private String projectWorkerCategory(Worker worker) {
        return project.getWorkerCategories().getOrDefault(worker.getId().toString(), worker.getPosition());
    }

    private void showError(String message, Exception exception) {
        exception.printStackTrace();
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(owner);
        alert.setTitle("Помилка");
        alert.setHeaderText(message);
        alert.setContentText(exception.getMessage());
        alert.showAndWait();
    }

    private Color safeColor(String value) {
        try { return Color.web(value == null ? "#7B16F5" : value); }
        catch (IllegalArgumentException exception) { return Color.web("#7B16F5"); }
    }

    private String toHex(Color color) {
        return String.format("#%02X%02X%02X", Math.round(color.getRed() * 255),
                Math.round(color.getGreen() * 255), Math.round(color.getBlue() * 255));
    }

    private String safeFileName(String value) {
        return value.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
    }
}
