package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.collections.FXCollections;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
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
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.Border;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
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
import ua.ternopil.pinaccounting.pinaccounting.service.CategoryService;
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
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class ProjectWorkspaceController {
    private static final double WORKER_COLUMN_WIDTH = 190;
    private static final double GRID_LINE_WIDTH = 1.5;
    private static final double TABLE_HEADER_HEIGHT = 52;
    private static final double CATEGORY_ROW_HEIGHT = 38;
    private static final double OPERATION_ROW_HEIGHT = 44;
    private static final double CATEGORY_SUBTOTAL_ROW_HEIGHT = 36;
    private static final double TABLE_FOOTER_HEIGHT = 46;

    @FXML private StackPane workspaceRoot;
    @FXML private VBox workspaceLayout;
    @FXML private HBox workspaceHeadingRow;
    @FXML private HBox workspaceToolbar;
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
    @FXML private ListView<TableRow> tableBody;
    @FXML private HBox horizontalTrack;
    @FXML private Region trackIndent;
    @FXML private ScrollBar horizontalBar;
    @FXML private HBox tableFooter;
    @FXML private Label saveToast;
    @FXML private HBox undoToast;
    @FXML private Label undoToastLabel;
    @FXML private Button undoToastButton;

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
    private ScrollPane footerWorkerScroll;
    private Popup workerPopup;
    private TextField workerSearchField;
    private VBox workerChoices;
    private Button popupAddButton;
    private double leftWidth = 600;
    private double workerContentWidth;
    private final DoubleProperty verticalBarWidth = new SimpleDoubleProperty();
    private final DoubleProperty workerViewportWidth = new SimpleDoubleProperty();
    private double rightColumnWidth = 148;
    private double[] workerWidths;
    private double lastAvailableWidth = Double.NaN;
    private double lastScaleFactor = Double.NaN;
    private boolean lastVbarVisible;
    private boolean isUpdatingLayout;
    private boolean dataChanged;
    private long dataRevision;
    private List<Worker> visibleWorkers = List.of();
    // VirtualFlow owns and recycles cells. Keep no strong reference to discarded skins or cells.
    private final Set<WorkspaceCell> liveCells = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private final Map<UUID, BigDecimal> workerTotals = new LinkedHashMap<>();
    private final Map<UUID, Long> operationQuantities = new LinkedHashMap<>();
    private BigDecimal projectTotal;
    private final Map<String, Double> leftColumns = new LinkedHashMap<>();
    private enum RowType { CATEGORY, OPERATION, SUBTOTAL, EMPTY }
    private record TableRow(RowType type, String category, Operation operation, List<Operation> operations) {}

    private boolean widthUpdatePending;
    private boolean perWorkerMode;
    private double uiScale = 1.0;
    private double panStartX;
    private double panStartY;
    private double panLastY;
    private double panStartHvalue;
    private boolean panCandidate;
    private boolean isPanning;
    private boolean suppressNextClick;

    private boolean isFillDragging = false;
    private boolean fillDragCancelled;
    private boolean suppressNextFillClick;
    private FillColumn fillDragColumn;
    private int fillSourceRowIndex = -1;
    private int fillTargetRowIndex = -1;
    private Operation fillSourceOperation;
    private String fillPreviewValue = "";
    private Popup fillBadgePopup;
    private Label fillBadgeLabel;
    private AnimationTimer fillAutoScrollTimer;
    private double lastFillDragSceneY;
    private FillUndoSnapshot lastFillUndo;
    private PauseTransition saveToastTransition;
    private PauseTransition undoToastTransition;

    private enum FillColumnKind { TIME_SECONDS, RATE_PER_SECOND, WORKER_QUANTITY }
    private record FillColumn(FillColumnKind kind, UUID workerId) {
        static FillColumn timeSeconds() { return new FillColumn(FillColumnKind.TIME_SECONDS, null); }
        static FillColumn ratePerSecond() { return new FillColumn(FillColumnKind.RATE_PER_SECOND, null); }
        static FillColumn workerQuantity(UUID workerId) { return new FillColumn(FillColumnKind.WORKER_QUANTITY, workerId); }
    }
    private record FillCellBackup(
            Operation operation,
            int previousTimeSeconds,
            BigDecimal previousRatePerSecond,
            WorkAssignment previousAssignment) {}
    private record FillUndoSnapshot(FillColumn column, List<FillCellBackup> entries) {}

    @FXML
    private void initialize() {
        workspaceRoot.setAlignment(Pos.TOP_LEFT);
        allowWidthCompression(workspaceRoot);
        allowWidthCompression(workspaceLayout);
        allowWidthCompression(workspaceHeadingRow);
        allowWidthCompression(workspaceToolbar);
        VBox.setVgrow(workspaceHeadingRow, Priority.NEVER);
        VBox.setVgrow(workspaceToolbar, Priority.NEVER);
        tableBody.setCellFactory(list -> new WorkspaceCell());
        tableBody.setSelectionModel(null);
        tableBody.skinProperty().addListener((obs, old, skin) -> {
            verticalBarWidth.unbind();
            verticalBarWidth.set(0);
            if (skin != null && tableBody.lookup(".scroll-bar:vertical") instanceof ScrollBar bar) {
                verticalBarWidth.bind(Bindings.when(bar.visibleProperty()).then(bar.widthProperty()).otherwise(0));
            }
        });
        horizontalTrack.managedProperty().bind(horizontalTrack.visibleProperty());
        horizontalBar.minWidthProperty().bind(workerViewportWidth);
        horizontalBar.prefWidthProperty().bind(workerViewportWidth);
        horizontalBar.maxWidthProperty().bind(workerViewportWidth);
        installTableNavigationHandlers();
        tableBody.setMinHeight(0);
        VBox.setVgrow(tableCard, Priority.ALWAYS);
        allowWidthCompression(tableCard);
        allowWidthCompression(tableHeader);
        allowWidthCompression(tableBody);
        allowWidthCompression(tableFooter);
        tableCard.setSnapToPixel(true);
        Rectangle tableClip = new Rectangle();
        tableClip.setArcWidth(20);
        tableClip.setArcHeight(20);
        tableClip.widthProperty().bind(tableCard.widthProperty());
        tableClip.heightProperty().bind(tableCard.heightProperty());
        tableCard.setClip(tableClip);
        workerModeComboBox.setCellFactory(list -> workerModeCell(false));
        workerModeComboBox.setButtonCell(workerModeCell(true));
        workerModeComboBox.setOnAction(event -> renderTable());
        workerModeComboBox.valueProperty().addListener((observable, previous, current) ->
                issueOperationButton.setDisable(current == null));
        tableCard.widthProperty().addListener(obs -> scheduleWidthUpdate());
        tableCard.insetsProperty().addListener(obs -> scheduleWidthUpdate());
        verticalBarWidth.addListener(obs -> scheduleWidthUpdate());
        installFillKeyboardHandlers();
    }

    private void installFillKeyboardHandlers() {
        EventHandler<KeyEvent> sceneKeyFilter = event -> {
            if (isFillDragging && event.getCode() == KeyCode.ESCAPE) {
                cancelFillDrag();
                event.consume();
                return;
            }
            if (!isFillDragging
                    && event.isControlDown()
                    && !event.isShiftDown()
                    && !event.isAltDown()
                    && event.getCode() == KeyCode.Z
                    && lastFillUndo != null
                    && !(workspaceRoot.getScene() != null
                            && workspaceRoot.getScene().getFocusOwner() instanceof TextInputControl)) {
                undoLastAutofill();
                event.consume();
            }
        };
        workspaceRoot.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) oldScene.removeEventFilter(KeyEvent.KEY_PRESSED, sceneKeyFilter);
            if (newScene != null) newScene.addEventFilter(KeyEvent.KEY_PRESSED, sceneKeyFilter);
        });
    }

    private void installTableNavigationHandlers() {
        tableCard.addEventFilter(ScrollEvent.SCROLL, event -> {
            if (event.isControlDown()) return;
            double dx = event.getDeltaX();
            boolean shiftWheel = event.isShiftDown() && event.getDeltaY() != 0;
            if (dx == 0 && shiftWheel) dx = event.getDeltaY();
            if (dx != 0 && horizontalScrollMaxOffset() > 0.5) {
                scrollHorizontallyByPixels(dx);
                if (isInsideHeaderOrFooterScroll(event.getTarget())
                        || shiftWheel
                        || Math.abs(event.getDeltaY()) < 0.01) {
                    event.consume();
                }
            }
        });

        tableBody.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (isFillDragging
                    || isInsideFillHandle(event.getTarget())
                    || event.getButton() != MouseButton.PRIMARY
                    || isInsideInteractiveControl(event.getTarget())) {
                panCandidate = false;
                return;
            }
            panCandidate = true;
            isPanning = false;
            suppressNextClick = false;
            panStartX = event.getSceneX();
            panStartY = event.getSceneY();
            panLastY = panStartY;
            panStartHvalue = horizontalBar.getValue();
        });

        tableBody.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            if (isFillDragging || !panCandidate) return;
            double dx = event.getSceneX() - panStartX;
            double dy = event.getSceneY() - panStartY;
            if (!isPanning) {
                if (Math.hypot(dx, dy) <= 4.0) return;
                isPanning = true;
                if (!tableBody.getStyleClass().contains("table-panning")) {
                    tableBody.getStyleClass().add("table-panning");
                }
            }
            double maxOffset = horizontalScrollMaxOffset();
            if (maxOffset > 0.5) {
                horizontalBar.setValue(Math.clamp(panStartHvalue - dx / maxOffset, 0.0, 1.0));
            }
            double stepY = event.getSceneY() - panLastY;
            panLastY = event.getSceneY();
            if (Math.abs(stepY) > 0 && tableBody.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
                flow.scrollPixels(-stepY);
            }
            event.consume();
        });

        tableBody.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (isFillDragging) {
                panCandidate = false;
                return;
            }
            if (!panCandidate) return;
            panCandidate = false;
            tableBody.getStyleClass().remove("table-panning");
            if (isPanning) {
                isPanning = false;
                suppressNextClick = true;
                event.consume();
            }
        });

        tableBody.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> {
            if (suppressNextFillClick) {
                suppressNextFillClick = false;
                event.consume();
                return;
            }
            if (suppressNextClick) {
                suppressNextClick = false;
                event.consume();
            }
        });
    }

    private double horizontalScrollMaxOffset() {
        double viewport = workerViewportWidth.get() > 0 ? workerViewportWidth.get() : horizontalBar.getWidth();
        return Math.max(0, workerContentWidth - viewport);
    }

    private void scrollHorizontallyByPixels(double deltaPixels) {
        double maxOffset = horizontalScrollMaxOffset();
        if (maxOffset <= 0.5) return;
        horizontalBar.setValue(Math.clamp(horizontalBar.getValue() - deltaPixels / maxOffset, 0.0, 1.0));
    }

    private boolean isInsideFillHandle(Object target) {
        if (!(target instanceof Node node)) return false;
        Node current = node;
        while (current != null && current != tableBody) {
            if (Boolean.TRUE.equals(current.getProperties().get("fillHandleHitZone"))) {
                return true;
            }
            current = current.getParent();
        }
        return false;
    }

    private boolean isInsideInteractiveControl(Object target) {
        if (!(target instanceof Node node)) return false;
        Node current = node;
        while (current != null && current != tableBody) {
            if (current instanceof ScrollBar || current instanceof TextInputControl) return true;
            current = current.getParent();
        }
        return false;
    }

    private boolean isInsideHeaderOrFooterScroll(Object target) {
        if (!(target instanceof Node node)) return false;
        Node current = node;
        while (current != null && current != tableCard) {
            if (current == headerWorkerScroll || current == footerWorkerScroll) return true;
            current = current.getParent();
        }
        return false;
    }

    private double availableInnerWidth() {
        return tableCard.getWidth() - tableCard.snappedLeftInset() - tableCard.snappedRightInset()
                - verticalBarWidth.get();
    }

    private void scheduleWidthUpdate() {
        if (widthUpdatePending || project == null) return;
        widthUpdatePending = true;
        Platform.runLater(() -> {
            widthUpdatePending = false;
            if (isUpdatingLayout || project == null) return;
            double width = availableInnerWidth();
            boolean barVisible = verticalBarWidth.get() > 0;
            if (!dataChanged && Math.abs(width - lastAvailableWidth) < 1
                    && uiScale == lastScaleFactor && barVisible == lastVbarVisible) return;
            isUpdatingLayout = true;
            try {
                lastAvailableWidth = width;
                lastScaleFactor = uiScale;
                lastVbarVisible = barVisible;
                if (dataChanged) {
                    dataRevision++;
                    workerTotals.clear();
                    operationQuantities.clear();
                    projectTotal = null;
                }
                dataChanged = false;
                updateTable();
            } finally {
                isUpdatingLayout = false;
            }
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
        scheduleWidthUpdate();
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
            showSaveToast("Збережено");
        }
    }

    @FXML
    private void handleUndoAutofill() {
        undoLastAutofill();
    }

    @FXML
    private void handleModeChange() {
        if (isFillDragging) cancelFillDrag();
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
            Set<String> availableCategories = new LinkedHashSet<>();
            project.getCategories().stream().filter(Objects::nonNull)
                    .filter(value -> !value.isBlank())
                    .map(CategoryService::normalize).forEach(availableCategories::add);
            project.getOperations().stream().filter(Objects::nonNull)
                    .map(operation -> CategoryService.normalize(operation.getCategoryName()))
                    .forEach(availableCategories::add);
            controller.configure(new ArrayList<>(availableCategories), operationToEdit);
            ModalWindow.showAndWait(owner, dialog);
            if (controller.isDeleted() && operationToEdit != null) {
                deleteOperation(operationToEdit);
                return;
            }
            if (!controller.isConfirmed()) return;
            Operation operation = controller.getOperation();
            if (operationToEdit == null) project.getOperations().add(operation);
            if (!project.getCategories().contains(operation.getCategoryName())) {
                project.getCategories().add(operation.getCategoryName());
            }
            unsavedChanges = true;
            clearUndoHistory();
            renderTable();
        } catch (IOException exception) {
            showError("Не вдалося відкрити форму операції", exception);
        }
    }

    private void deleteOperation(Operation operation) {
        UUID operationId = operation.getId();
        List<Operation> previousOperations = new ArrayList<>(project.getOperations());
        Map<String, WorkAssignment> previousAssignments = new LinkedHashMap<>(project.getAssignments());
        boolean hadUnsavedChanges = unsavedChanges;

        project.getOperations().removeIf(candidate -> candidate != null
                && (candidate == operation || (operationId != null && operationId.equals(candidate.getId()))));
        if (operationId != null) {
            project.getAssignments().entrySet().removeIf(entry -> {
                WorkAssignment assignment = entry.getValue();
                return assignment == null
                        ? entry.getKey() != null && entry.getKey().startsWith(operationId + "_")
                        : operationId.equals(assignment.getOperationId());
            });
        }

        if (!saveAction.getAsBoolean()) {
            project.setOperations(previousOperations);
            project.setAssignments(previousAssignments);
            unsavedChanges = hadUnsavedChanges;
            return;
        }

        unsavedChanges = false;
        clearUndoHistory();
        renderTable();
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
            clearUndoHistory();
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
        dataChanged = true;
        scheduleWidthUpdate();
    }

    private void updateTable() {
        visibleWorkers = selectedWorkersForTable();
        double fullWidth = lastAvailableWidth + verticalBarWidth.get();
        double colOpWidth = tableCard.snapSizeX(Math.clamp(Math.round(fullWidth * 0.235 * uiScale), scaled(220), scaled(355)));
        double colNormWidth = tableCard.snapSizeX(Math.clamp(Math.round(fullWidth * 0.12 * uiScale), scaled(120), scaled(145)));
        double colRateWidth = tableCard.snapSizeX(Math.clamp(Math.round(fullWidth * 0.105 * uiScale), scaled(116), scaled(152)));
        rightColumnWidth = tableCard.snapSizeX(fullWidth < scaled(900) ? scaled(142) : scaled(160));
        int count = Math.max(1, visibleWorkers.size());
        double workerBase = tableCard.snapSizeX(scaled(WORKER_COLUMN_WIDTH));
        double fixedWidth = 2 * colNormWidth + colRateWidth + rightColumnWidth + 2 * tableCard.snapSizeX(GRID_LINE_WIDTH);
        double extra = Math.max(0, lastAvailableWidth - fixedWidth - colOpWidth - count * workerBase);
        double operationExtra = tableCard.snapPositionX(extra * (perWorkerMode ? 0.55 : 0.40));
        colOpWidth += operationExtra;
        leftWidth = colOpWidth + 2 * colNormWidth + colRateWidth;
        workerContentWidth = tableCard.snapPositionX(count * workerBase + extra - operationExtra);
        workerWidths = new double[count];
        // Round shared boundaries so adjacent columns absorb any remainder exactly once.
        double renderScale = tableCard.getScene() != null && tableCard.getScene().getWindow() != null
                ? tableCard.getScene().getWindow().getRenderScaleX() : 1;
        long workerPixels = Math.round(workerContentWidth * renderScale);
        long previousEdge = 0;
        for (int i = 0; i < count; i++) {
            long edge = Math.round((double) workerPixels * (i + 1) / count);
            workerWidths[i] = (edge - previousEdge) / renderScale;
            previousEdge = edge;
        }
        leftColumns.put("operation", colOpWidth);
        leftColumns.put("time", colNormWidth);
        leftColumns.put("rate", colNormWidth);
        leftColumns.put("price", colRateWidth);

        List<TableRow> rows = new ArrayList<>();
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
            rows.add(new TableRow(RowType.EMPTY, "", null, List.of()));
        } else {
            for (String category : categories) {
                rows.add(new TableRow(RowType.CATEGORY, category, null, List.of()));
                if (collapsedCategories.contains(category)) continue;
                for (Operation operation : grouped.get(category)) {
                    rows.add(new TableRow(RowType.OPERATION, category, operation, List.of()));
                }
                rows.add(new TableRow(RowType.SUBTOTAL, category, null, grouped.get(category)));
            }
        }

        double horizontal = horizontalBar.getValue();
        if (headerWorkerScroll != null) {
            horizontalBar.valueProperty().unbindBidirectional(headerWorkerScroll.hvalueProperty());
            horizontalBar.valueProperty().unbindBidirectional(footerWorkerScroll.hvalueProperty());
        }
        Parent leftHeader = createLeftHeader(leftColumns);
        ScrollPane centerHeader = makeHeaderWorkerScroll(visibleWorkers);
        Parent rightHeader = createRightHeader(perWorkerMode ? "Нараховано, ₴" : "Разом, шт.");
        tableHeader.getChildren().setAll(leftHeader, tableGridDivider(), centerHeader,
                tableGridDivider(), rightHeader, tableGutter("workspace-header-gutter"));
        setComputedHeight(tableHeader, scaled(TABLE_HEADER_HEIGHT));
        ScrollPane centerFooter = makeFooterWorkerScroll(visibleWorkers);
        matchViewportWidth(centerFooter, centerHeader);
        tableFooter.getChildren().setAll(createFooterLabel(leftColumns), tableGridDivider(),
                centerFooter, tableGridDivider(), createFooterTotal(), tableGutter("workspace-footer-gutter"));
        setComputedHeight(tableFooter, scaled(TABLE_FOOTER_HEIGHT));
        headerWorkerScroll = centerHeader;
        workerViewportWidth.bind(centerHeader.widthProperty());
        footerWorkerScroll = centerFooter;
        centerHeader.setHvalue(horizontal);
        centerFooter.setHvalue(horizontal);
        horizontalBar.valueProperty().bindBidirectional(centerHeader.hvalueProperty());
        horizontalBar.valueProperty().bindBidirectional(centerFooter.hvalueProperty());
        setFixedWidth(trackIndent, leftWidth + tableCard.snapSizeX(GRID_LINE_WIDTH));
        double viewport = Math.max(0, lastAvailableWidth - leftWidth - rightColumnWidth
                - 2 * tableCard.snapSizeX(GRID_LINE_WIDTH));
        double overflow = workerContentWidth - viewport;
        boolean canScrollHorizontally = overflow > 0.5;
        horizontalTrack.setVisible(canScrollHorizontally);
        if (!canScrollHorizontally) {
            horizontalBar.setValue(0);
        }
        double scrollable = Math.max(1, overflow);
        horizontalBar.setVisibleAmount(Math.clamp(viewport / Math.max(1, workerContentWidth), 0.08, 1.0));
        horizontalBar.setUnitIncrement(scaled(32) / scrollable);
        horizontalBar.setBlockIncrement(Math.clamp(viewport / scrollable, 0.1, 1.0));
        synchronizeHeaderHeights(leftHeader, centerHeader, rightHeader);
        if (!tableBody.getItems().equals(rows)) tableBody.getItems().setAll(rows);
        for (WorkspaceCell cell : List.copyOf(liveCells)) {
            if (!cell.isEmpty() && cell.getItem() != null) cell.drawRow(cell.getItem());
        }
        tableBody.requestLayout();
    }

    private final class WorkspaceCell extends ListCell<TableRow> {
        private TableRow displayed;
        private long revision;
        private GridPane operationFields;
        private HBox quantities;
        private Region operationTotal;
        WorkspaceCell() {
            liveCells.add(this);
            indexProperty().addListener((obs, oldIdx, newIdx) -> refreshFillVisuals());
        }
        @Override protected double computePrefWidth(double height) { return 0; }

        @Override protected void updateItem(TableRow item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                displayed = null;
                operationFields = null;
                quantities = null;
                operationTotal = null;
                setGraphic(null);
                return;
            }
            drawRow(item);
        }

        private void drawRow(TableRow item) {
            if (item.type() == RowType.OPERATION && item.equals(displayed) && revision == dataRevision) {
                resizeOperation();
                refreshFillVisuals();
                return;
            }
            displayed = item;
            revision = dataRevision;
            Region left;
            Region center;
            Region right;
            switch (item.type()) {
                case OPERATION -> {
                    left = operationFields = operationLeftRow(item.operation(), leftColumns, this::getIndex);
                    center = quantities = operationWorkerRow(item.operation(), visibleWorkers, this::getIndex);
                    right = operationTotal = operationRightCell(item.operation());
                }
                case CATEGORY -> {
                    operationFields = null;
                    quantities = null;
                    operationTotal = null;
                    left = categoryBand(item.category(), leftWidth, true, "first-column-cell left-section-edge-cell");
                    center = categoryBand("", workerContentWidth, false, "scroll-section-edge-cell");
                    right = categoryBand("", rightColumnWidth, false, "right-section-edge-cell");
                }
                case SUBTOTAL -> {
                    operationFields = null;
                    quantities = null;
                    operationTotal = null;
                    left = categorySubtotalLeftRow(leftColumns, item.operations());
                    center = categorySubtotalWorkerRow(visibleWorkers);
                    right = categorySubtotalRightCell();
                }
                case EMPTY -> {
                    operationFields = null;
                    quantities = null;
                    operationTotal = null;
                    left = emptyLeftRow(leftWidth, perWorkerMode && workerModeComboBox.getValue() != null
                            ? "Для цього працівника ще немає призначених операцій."
                            : "Додайте першу операцію, щоб почати розрахунок.");
                    center = emptyCenterRow(workerContentWidth);
                    right = emptyRightRow();
                }
                default -> throw new IllegalStateException();
            }
            // One HBox measures the tallest section and lays all three out in the same pulse.
            for (Region section : List.of(left, center, right)) {
                section.setMaxHeight(Double.MAX_VALUE);
                if (section instanceof Pane pane) {
                    for (Node child : pane.getChildren())
                        if (child instanceof Region cell) cell.setMaxHeight(Double.MAX_VALUE);
                }
            }
            StackPane viewport = new StackPane(center);
            viewport.setAlignment(Pos.CENTER_LEFT);
            viewport.minWidthProperty().bind(workerViewportWidth);
            viewport.prefWidthProperty().bind(workerViewportWidth);
            viewport.maxWidthProperty().bind(workerViewportWidth);
            Rectangle clip = new Rectangle();
            clip.widthProperty().bind(viewport.widthProperty());
            clip.heightProperty().bind(viewport.heightProperty());
            viewport.setClip(clip);
            center.translateXProperty().bind(Bindings.createDoubleBinding(
                    () -> -tableCard.snapPositionX(horizontalBar.getValue()
                            * Math.max(0, center.getPrefWidth() - viewport.getWidth())),
                    horizontalBar.valueProperty(), viewport.widthProperty(), center.prefWidthProperty()));
            setGraphic(new HBox(left, tableGridDivider(), viewport, tableGridDivider(), right));
            refreshFillVisuals();
        }

        private void resizeOperation() {
            Insets padding = new Insets(scaled(8), scaled(12), scaled(8), scaled(12));
            int i = 0;
            for (double width : leftColumns.values()) {
                ColumnConstraints column = operationFields.getColumnConstraints().get(i);
                column.setMinWidth(width);
                column.setPrefWidth(width);
                column.setMaxWidth(width);
                Region field = (Region) operationFields.getChildren().get(i++);
                setFixedWidth(field, width);
                if (field instanceof FillCell fillCell) {
                    fillCell.setContentWidth(width);
                    fillCell.setCellPadding(padding);
                } else {
                    field.setPadding(padding);
                }
            }
            double height = scaled(OPERATION_ROW_HEIGHT);
            setFixedWidth(operationFields, leftWidth);
            operationFields.setMinHeight(height);
            setFixedWidth(operationTotal, rightColumnWidth);
            operationTotal.setPadding(padding);
            setFixedWidth(quantities, workerContentWidth);
            quantities.setMinHeight(height);
            for (int j = 0; j < quantities.getChildren().size(); j++) {
                Region value = (Region) quantities.getChildren().get(j);
                setFixedWidth(value, workerWidths[j]);
                value.setMinHeight(height);
                if (value instanceof FillCell fillCell) {
                    fillCell.setContentWidth(workerWidths[j]);
                    fillCell.setContentMinHeight(height);
                }
            }
        }

        private void refreshFillVisuals() {
            if (operationFields != null) {
                for (Node child : operationFields.getChildren()) {
                    if (child instanceof FillCell fillCell) fillCell.updateVisualState();
                }
            }
            if (quantities != null) {
                for (Node child : quantities.getChildren()) {
                    if (child instanceof FillCell fillCell) fillCell.updateVisualState();
                }
            }
        }

        private FillCell fillCellFor(FillColumn column) {
            if (column == null) return null;
            if (column.kind() == FillColumnKind.TIME_SECONDS && operationFields != null
                    && operationFields.getChildren().size() > 1
                    && operationFields.getChildren().get(1) instanceof FillCell cell) {
                return cell;
            }
            if (column.kind() == FillColumnKind.RATE_PER_SECOND && operationFields != null
                    && operationFields.getChildren().size() > 2
                    && operationFields.getChildren().get(2) instanceof FillCell cell) {
                return cell;
            }
            if (column.kind() == FillColumnKind.WORKER_QUANTITY && quantities != null) {
                for (Node child : quantities.getChildren()) {
                    if (child instanceof FillCell cell && Objects.equals(column, cell.column)) {
                        return cell;
                    }
                }
            }
            return null;
        }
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
            String category = CategoryService.normalize(operation.getCategoryName());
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
        grid.setPadding(Insets.EMPTY);
        grid.setSnapToPixel(true);
        addColumnConstraints(grid, columns.values().stream().mapToDouble(Double::doubleValue).toArray());
        addSingleRowConstraints(grid);
        addHeaderCell(grid, "Операція", 0, columns.get("operation"), "first-column-cell");
        addHeaderCell(grid, "Норма часу,\nс/шт.", 1, columns.get("time"), "center");
        addHeaderCell(grid, "Ціна секунди,\n₴/с", 2, columns.get("rate"), "center");
        addHeaderCell(grid, "Розцінка,\n₴/шт.", 3, columns.get("price"),
                "center unit-price-cell left-section-edge-cell");
        setFixedWidth(grid, leftWidth);
        setComputedHeight(grid, scaled(TABLE_HEADER_HEIGHT));
        return headerWrap(grid);
    }

    private ScrollPane makeHeaderWorkerScroll(List<Worker> workers) {
        HBox content = new HBox(0);
        if (workers.isEmpty()) {
            Label placeholder = headerPlaceholder("Працівники проєкту", workerContentWidth);
            placeholder.getStyleClass().add("scroll-section-edge-cell");
            content.getChildren().add(placeholder);
        } else {
            for (int i = 0; i < workers.size(); i++) {
                Label headerCell = workerHeaderCell(workers.get(i), workerWidths[i]);
                if (i == workers.size() - 1) headerCell.getStyleClass().add("scroll-section-edge-cell");
                content.getChildren().add(headerCell);
            }
        }
        ScrollPane scroll = workerScroll(content, false);
        setComputedHeight(scroll, scaled(TABLE_HEADER_HEIGHT));
        return scroll;
    }

    private ScrollPane makeFooterWorkerScroll(List<Worker> workers) {
        HBox content = new HBox(0);
        if (!workers.isEmpty()) {
            for (int i = 0; i < workers.size(); i++) {
                Worker worker = workers.get(i);
                String amountText = perWorkerMode ? "" : UiFormatters.money(workerTotal(worker.getId()));
                Label amount = tableCell(amountText,
                        "workspace-footer-worker table-bottom-edge-cell"
                                + (i == workers.size() - 1 ? " scroll-section-edge-cell" : ""),
                        workerWidths[i], scaled(TABLE_FOOTER_HEIGHT));
                content.getChildren().add(amount);
            }
        }
        if (content.getChildren().isEmpty()) {
            content.getChildren().add(tableCell("", "workspace-footer-worker table-bottom-edge-cell "
                    + "scroll-section-edge-cell", workerContentWidth,
                    scaled(TABLE_FOOTER_HEIGHT)));
        }
        ScrollPane scroll = workerScroll(content, false);
        setFixedHeight(scroll, scaled(TABLE_FOOTER_HEIGHT));
        return scroll;
    }

    private ScrollPane workerScroll(Region content, boolean showBar) {
        ScrollPane scroll = new ScrollPane(content);
        configureScrollPane(scroll);
        scroll.setFitToHeight(true);
        scroll.setFitToWidth(false);
        scroll.setPannable(true);
        scroll.setHbarPolicy(showBar ? ScrollPane.ScrollBarPolicy.AS_NEEDED : ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinWidth(0);
        scroll.setPrefWidth(workerContentWidth);
        scroll.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(scroll, Priority.ALWAYS);
        scroll.getStyleClass().add("workspace-horizontal-scroll");
        if (content instanceof HBox hbox) {
            configureHorizontalSection(hbox);
        }
        setFixedWidth(content, workerContentWidth);
        content.setSnapToPixel(true);
        return scroll;
    }

    private void matchViewportWidth(ScrollPane section, ScrollPane header) {
        // Reuse the laid-out width so each band lands on the same device pixel at fractional DPI.
        section.minWidthProperty().bind(header.widthProperty());
        section.prefWidthProperty().bind(header.widthProperty());
        section.maxWidthProperty().bind(header.widthProperty());
    }

    private void synchronizeHeaderHeights(Parent leftHeader, ScrollPane centerHeader, Parent rightHeader) {
        if (!(leftHeader instanceof Region left) || !(rightHeader instanceof Region right)) return;
        tableHeader.applyCss();
        double target = Math.max(scaled(TABLE_HEADER_HEIGHT), Math.max(
                preferredHeight(left, leftWidth), Math.max(
                        preferredSectionHeight(centerHeader, workerContentWidth), preferredHeight(right, rightColumnWidth))));
        setSynchronizedHeight(left, target);
        setSynchronizedHeight(centerHeader, target);
        setSynchronizedHeight(right, target);
        // VBox may shrink a row down to its minimum when the body needs to scroll.
        // Reserve the measured header height so its centered cells stay inside the frame.
        setFixedHeight(tableHeader, target);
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
        if (Math.abs(region.getMinHeight() - height) > 0.5) setComputedHeight(region, height);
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

    private HBox headerWrap(Parent node) {
        HBox wrap = new HBox(node);
        configureHorizontalSection(wrap);
        setFixedWidth(wrap, leftWidth);
        setComputedHeight(wrap, scaled(TABLE_HEADER_HEIGHT));
        return wrap;
    }

    private GridPane operationLeftRow(Operation operation, Map<String, Double> columns, IntSupplier rowIndexSupplier) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("workspace-left-row");
        grid.setHgap(0);
        grid.setVgap(0);
        grid.setPadding(Insets.EMPTY);
        grid.setSnapToPixel(true);
        addColumnConstraints(grid, columns.values().stream().mapToDouble(Double::doubleValue).toArray());
        addSingleRowConstraints(grid);
        Label name = dynamicTableCell(operation.getName(), "operation-name-cell first-column-cell",
                columns.get("operation"), scaled(OPERATION_ROW_HEIGHT));
        name.setAlignment(Pos.CENTER_LEFT);
        Label time = dynamicTableCell(Integer.toString(operation.getTimeSeconds()),
                "workspace-data-cell centered-cell", columns.get("time"), scaled(OPERATION_ROW_HEIGHT));
        Label rate = dynamicTableCell(UiFormatters.decimal(operation.getRatePerSecond()),
                "workspace-data-cell centered-cell", columns.get("rate"), scaled(OPERATION_ROW_HEIGHT));
        Label price = dynamicTableCell(UiFormatters.decimal(calculator.calculateUnitPrice(operation)),
                "workspace-data-cell centered-cell unit-price-cell left-section-edge-cell", columns.get("price"),
                scaled(OPERATION_ROW_HEIGHT));
        makeOperationFieldEditable(name, operation, "Редагувати назву операції");
        configureOperationEditableVisuals(time, "Редагувати норму часу");
        configureOperationEditableVisuals(rate, "Редагувати ціну секунди");
        FillCell timeCell = new FillCell(time, FillColumn.timeSeconds(), operation, rowIndexSupplier,
                () -> showOperationDialog(operation));
        setFixedWidth(timeCell, columns.get("time"));
        FillCell rateCell = new FillCell(rate, FillColumn.ratePerSecond(), operation, rowIndexSupplier,
                () -> showOperationDialog(operation));
        setFixedWidth(rateCell, columns.get("rate"));
        grid.add(name, 0, 0);
        grid.add(timeCell, 1, 0);
        grid.add(rateCell, 2, 0);
        grid.add(price, 3, 0);
        setComputedHeight(grid, scaled(OPERATION_ROW_HEIGHT));
        setFixedWidth(grid, leftWidth);
        return grid;
    }

    private void makeOperationFieldEditable(Label cell, Operation operation, String hint) {
        configureOperationEditableVisuals(cell, hint);
        cell.setOnMouseClicked(event -> showOperationDialog(operation));
    }

    private void configureOperationEditableVisuals(Label cell, String hint) {
        cell.getStyleClass().add("operation-editable");
        cell.setCursor(Cursor.HAND);
        cell.setTooltip(new Tooltip(hint + " — натисніть, щоб відкрити редагування."));
    }

    private HBox operationWorkerRow(Operation operation, List<Worker> workers, IntSupplier rowIndexSupplier) {
        HBox row = new HBox(0);
        configureHorizontalSection(row);
        row.getStyleClass().add("workspace-center-row");
        if (workers.isEmpty()) {
            row.getChildren().add(dynamicTableCell("Додайте працівників до проєкту", "workspace-empty-cell",
                    workerContentWidth, scaled(OPERATION_ROW_HEIGHT)));
            row.getChildren().get(0).getStyleClass().add("scroll-section-edge-cell");
        } else {
            for (int i = 0; i < workers.size(); i++) {
                Worker worker = workers.get(i);
                long quantity = assignmentQuantity(operation.getId(), worker.getId());
                Label value = tableLabel(quantity == 0 ? "—" : Long.toString(quantity),
                        "quantity-cell" + (quantity > 0 ? " quantity-filled" : "")
                                + (i == workers.size() - 1 ? " scroll-section-edge-cell" : ""));
                setFixedWidth(value, workerWidths[i]);
                setComputedHeight(value, scaled(OPERATION_ROW_HEIGHT));
                FillCell quantityCell = new FillCell(value, FillColumn.workerQuantity(worker.getId()),
                        operation, rowIndexSupplier, null);
                quantityCell.setEditAction(() -> beginQuantityEdit(quantityCell, operation, worker, quantity));
                setFixedWidth(quantityCell, workerWidths[i]);
                setComputedHeight(quantityCell, scaled(OPERATION_ROW_HEIGHT));
                row.getChildren().add(quantityCell);
            }
        }
        setFixedWidth(row, workerContentWidth);
        setComputedHeight(row, scaled(OPERATION_ROW_HEIGHT));
        return row;
    }

    private GridPane categorySubtotalLeftRow(Map<String, Double> columns, List<Operation> operations) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("workspace-left-row");
        grid.setHgap(0);
        grid.setVgap(0);
        grid.setPadding(Insets.EMPTY);
        grid.setSnapToPixel(true);
        addColumnConstraints(grid, columns.values().stream().mapToDouble(Double::doubleValue).toArray());
        addSingleRowConstraints(grid);

        Label label = tableCell("Разом за категорією:",
                "category-subtotal-cell category-subtotal-label first-column-cell",
                columns.get("operation"), scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        label.setAlignment(Pos.CENTER_LEFT);
        Label time = tableCell("", "category-subtotal-cell", columns.get("time"),
                scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        Label rate = tableCell("", "category-subtotal-cell", columns.get("rate"),
                scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        BigDecimal total = categoryUnitPriceTotal(operations);
        Label price = tableCell(UiFormatters.decimal(total),
                "category-subtotal-cell category-subtotal-value centered-cell left-section-edge-cell",
                columns.get("price"),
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
        configureHorizontalSection(row);
        row.getStyleClass().add("workspace-center-row");
        if (workers.isEmpty()) {
            row.getChildren().add(tableCell("", "category-subtotal-cell",
                    workerContentWidth, scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT)));
            row.getChildren().get(0).getStyleClass().add("scroll-section-edge-cell");
        } else {
            for (int i = 0; i < workers.size(); i++) {
                Label cell = tableCell("", "category-subtotal-cell"
                                + (i == workers.size() - 1 ? " scroll-section-edge-cell" : ""),
                        workerWidths[i], scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
                row.getChildren().add(cell);
            }
        }
        setFixedWidth(row, workerContentWidth);
        setFixedHeight(row, scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
        return row;
    }

    private Label categorySubtotalRightCell() {
        return tableCell("", "category-subtotal-cell right-section-edge-cell", rightColumnWidth,
                scaled(CATEGORY_SUBTOTAL_ROW_HEIGHT));
    }

    private BigDecimal categoryUnitPriceTotal(List<Operation> operations) {
        return operations.stream().map(calculator::calculateUnitPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(UiFormatters.MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private void beginQuantityEdit(Region cell, Operation operation, Worker worker, long current) {
        TextField editor = new TextField(current == 0 ? "" : Long.toString(current));
        editor.getStyleClass().add("quantity-editor");
        editor.setAlignment(Pos.CENTER);
        setFixedWidth(editor, cell.getPrefWidth());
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
            if (quantity != current) {
                unsavedChanges = true;
                clearUndoHistory();
            }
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
                    "workspace-right-row right-section-edge-cell"
                            + (quantity > 0 ? " emphasized-cell" : ""),
                    rightColumnWidth, scaled(OPERATION_ROW_HEIGHT));
        }
        long total = operationQuantities.computeIfAbsent(operation.getId(),
                id -> calculator.calculateTotalOperationQty(project, id));
        return dynamicTableCell(total == 0 ? "—" : Long.toString(total),
                "workspace-right-row emphasized-cell right-section-edge-cell",
                rightColumnWidth, scaled(OPERATION_ROW_HEIGHT));
    }

    private long assignmentQuantity(UUID operationId, UUID workerId) {
        WorkAssignment assignment = project.getAssignment(operationId, workerId);
        return assignment == null ? 0 : assignment.getQuantity();
    }

    private HBox createRightHeader(String title) {
        Label label = dynamicTableCell(title,
                "workspace-header-cell centered-cell right-header-cell right-section-edge-cell",
                rightColumnWidth, scaled(TABLE_HEADER_HEIGHT));
        HBox wrapper = new HBox(label);
        configureHorizontalSection(wrapper);
        setFixedWidth(wrapper, rightColumnWidth);
        setComputedHeight(wrapper, scaled(TABLE_HEADER_HEIGHT));
        return wrapper;
    }

    private HBox createFooterLabel(Map<String, Double> columns) {
        double labelWidth = columns.get("operation") + columns.get("time") + columns.get("rate");
        double priceWidth = columns.get("price");
        Label label = tableCell("Нараховано, ₴", "workspace-footer-label table-bottom-edge-cell",
                labelWidth, scaled(TABLE_FOOTER_HEIGHT));
        label.setAlignment(Pos.CENTER_LEFT);
        BigDecimal totalUnitPrice = projectUnitPriceTotal();
        String formattedTotalUnitPrice = UiFormatters.decimal(totalUnitPrice) + " ₴";
        Label unitPriceTotal = tableCell(formattedTotalUnitPrice,
                "workspace-footer-unit-price left-section-edge-cell table-bottom-edge-cell",
                priceWidth, scaled(TABLE_FOOTER_HEIGHT));
        unitPriceTotal.setTooltip(new Tooltip("Сума розцінок усіх операцій проєкту: "
                + formattedTotalUnitPrice));
        HBox wrapper = new HBox(0, label, unitPriceTotal);
        configureHorizontalSection(wrapper);
        setFixedWidth(wrapper, leftWidth);
        setFixedHeight(wrapper, scaled(TABLE_FOOTER_HEIGHT));
        return wrapper;
    }

    private BigDecimal projectUnitPriceTotal() {
        if (project == null || project.getOperations() == null) {
            return BigDecimal.ZERO.setScale(UiFormatters.MONEY_SCALE, RoundingMode.HALF_UP);
        }
        return project.getOperations().stream()
                .filter(Objects::nonNull)
                .map(calculator::calculateUnitPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(UiFormatters.MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal workerTotal(UUID id) {
        return workerTotals.computeIfAbsent(id, key -> calculator.calculateTotalWorkerPay(project, key));
    }

    private HBox createFooterTotal() {
        if (!perWorkerMode && projectTotal == null) {
            projectTotal = calculator.calculateTotalProjectPay(project);
        }
        BigDecimal total = perWorkerMode && workerModeComboBox.getValue() != null
                ? workerTotal(workerModeComboBox.getValue().getId())
                : perWorkerMode ? BigDecimal.ZERO : projectTotal;
        Label label = tableCell(UiFormatters.money(total),
                "workspace-footer-total right-section-edge-cell table-bottom-edge-cell", rightColumnWidth,
                scaled(TABLE_FOOTER_HEIGHT));
        HBox wrapper = new HBox(label);
        configureHorizontalSection(wrapper);
        setFixedWidth(wrapper, rightColumnWidth);
        setFixedHeight(wrapper, scaled(TABLE_FOOTER_HEIGHT));
        return wrapper;
    }

    private Label workerHeaderCell(Worker worker, double width) {
        HBox content = new HBox(scaled(10));
        content.setAlignment(Pos.CENTER_LEFT);
        content.setPadding(new Insets(0, scaled(12), 0, scaled(12)));
        content.setSnapToPixel(true);
        Label badge = badge(worker, true);
        Label name = new Label(worker.getFullName());
        name.getStyleClass().add("worker-column-name");
        name.setWrapText(true);
        name.setTextOverrun(OverrunStyle.CLIP);
        name.setMinHeight(Region.USE_PREF_SIZE);
        name.setPrefHeight(Region.USE_COMPUTED_SIZE);
        name.setMaxHeight(Region.USE_COMPUTED_SIZE);
        name.setMaxWidth(width - scaled(70));
        content.getChildren().addAll(badge, name);
        content.getStyleClass().add("worker-header-cell");
        setComputedHeight(content, scaled(TABLE_HEADER_HEIGHT));
        setFixedWidth(content, width);
        Tooltip.install(content, new Tooltip(worker.getFullName() + " · " +
                projectWorkerCategory(worker)));
        return asHeaderLabel(content);
    }

    private Label asHeaderLabel(HBox content) {
        Label holder = new Label();
        holder.setGraphic(content);
        holder.getStyleClass().add("workspace-worker-header-holder");
        setFixedWidth(holder, content.getPrefWidth());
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
        setFixedWidth(label, width);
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

    private void addSingleRowConstraints(GridPane grid) {
        RowConstraints row = new RowConstraints();
        row.setMinHeight(Region.USE_COMPUTED_SIZE);
        row.setPrefHeight(Region.USE_COMPUTED_SIZE);
        row.setMaxHeight(Double.MAX_VALUE);
        row.setVgrow(Priority.ALWAYS);
        row.setFillHeight(true);
        grid.getRowConstraints().add(row);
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

    private Label categoryBand(String category, double width, boolean showName, String edgeStyles) {
        String arrow = collapsedCategories.contains(category) ? "›   " : "⌄   ";
        Label label = dynamicTableCell(showName ? arrow + category : "", "category-band " + edgeStyles, width,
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
                "workspace-empty-cell left-empty-cell left-section-edge-cell", width, scaled(116));
        label.setAlignment(Pos.CENTER_LEFT);
        return label;
    }

    private Label emptyCenterRow(double width) {
        return tableCell("", "workspace-empty-cell scroll-section-edge-cell", width, scaled(116));
    }

    private Label emptyRightRow() {
        return tableCell("", "workspace-empty-cell right-section-edge-cell", rightColumnWidth,
                scaled(116));
    }

    private double scaled(double basePixels) {
        return Math.max(1, Math.round(basePixels * uiScale));
    }

    private Region tableGridDivider() {
        Region divider = new Region();
        divider.getStyleClass().add("workspace-grid-divider");
        divider.setMinWidth(GRID_LINE_WIDTH);
        divider.setPrefWidth(GRID_LINE_WIDTH);
        divider.setMaxWidth(GRID_LINE_WIDTH);
        divider.setMinHeight(0);
        divider.setPrefHeight(Region.USE_COMPUTED_SIZE);
        divider.setMaxHeight(Double.MAX_VALUE);
        divider.setSnapToPixel(true);
        return divider;
    }

    private Region tableGutter(String styleClass) {
        Region gutter = new Region();
        gutter.getStyleClass().add(styleClass);
        gutter.minWidthProperty().bind(verticalBarWidth);
        gutter.prefWidthProperty().bind(verticalBarWidth);
        gutter.maxWidthProperty().bind(verticalBarWidth);
        gutter.setMinHeight(0);
        gutter.setMaxHeight(Double.MAX_VALUE);
        gutter.setSnapToPixel(true);
        return gutter;
    }

    private void configureHorizontalSection(HBox section) {
        section.setSpacing(0);
        section.setPadding(Insets.EMPTY);
        section.setSnapToPixel(true);
        section.setMinWidth(0);
        section.setMaxWidth(Double.MAX_VALUE);
    }

    private void configureScrollPane(ScrollPane scroll) {
        scroll.setPadding(Insets.EMPTY);
        scroll.setMinWidth(0);
        scroll.setMaxWidth(Double.MAX_VALUE);
        scroll.setBackground(Background.EMPTY);
        scroll.setBorder(Border.EMPTY);
        scroll.setSnapToPixel(true);
        scroll.setStyle("-fx-padding: 0; -fx-background-insets: 0; -fx-border-width: 0; "
                + "-fx-border-insets: 0; -fx-border-color: transparent; -fx-background-color: transparent;");
    }

    private void allowWidthCompression(Region region) {
        region.setMinWidth(0);
        region.setMaxWidth(Double.MAX_VALUE);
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
        clearUndoHistory();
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
            clearUndoHistory();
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
        if (changed) {
            unsavedChanges = true;
            clearUndoHistory();
        }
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

    private void startFillDrag(FillColumn column, Operation sourceOperation, int sourceRowIndex, MouseEvent event) {
        isFillDragging = true;
        fillDragCancelled = false;
        suppressNextFillClick = false;
        fillDragColumn = column;
        fillSourceOperation = sourceOperation;
        fillSourceRowIndex = sourceRowIndex;
        fillTargetRowIndex = sourceRowIndex;
        fillPreviewValue = formatSourcePreviewValue(column, sourceOperation);
        lastFillDragSceneY = event.getSceneY();
        refreshAllFillVisuals();
        showFillBadge(event.getScreenX(), event.getScreenY());
        startFillAutoScroll();
    }

    private void updateFillDrag(MouseEvent event) {
        lastFillDragSceneY = event.getSceneY();
        int nextTarget = findTargetRowIndex(lastFillDragSceneY);
        if (nextTarget != fillTargetRowIndex) {
            fillTargetRowIndex = nextTarget;
            refreshAllFillVisuals();
        }
        updateFillBadge(event.getScreenX(), event.getScreenY());
    }

    private void cancelFillDrag() {
        stopFillAutoScroll();
        hideFillBadge();
        isFillDragging = false;
        fillDragCancelled = true;
        fillDragColumn = null;
        fillSourceOperation = null;
        fillSourceRowIndex = -1;
        fillTargetRowIndex = -1;
        refreshAllFillVisuals();
    }

    private void finishFillDrag() {
        FillColumn column = fillDragColumn;
        Operation sourceOperation = fillSourceOperation;
        int sourceIndex = fillSourceRowIndex;
        int targetIndex = fillTargetRowIndex;
        List<Operation> operations = collectOperationsInFillRange();

        stopFillAutoScroll();
        hideFillBadge();
        isFillDragging = false;
        fillDragCancelled = false;
        fillDragColumn = null;
        fillSourceOperation = null;
        fillSourceRowIndex = -1;
        fillTargetRowIndex = -1;
        suppressNextFillClick = true;
        Platform.runLater(() -> suppressNextFillClick = false);
        refreshAllFillVisuals();

        if (column == null || sourceOperation == null || sourceIndex == targetIndex || operations.size() <= 1) {
            return;
        }
        applyFillRange(column, sourceOperation, operations);
    }

    private void applyFillRange(FillColumn column, Operation sourceOperation, List<Operation> operations) {
        int sourceTime = sourceOperation.getTimeSeconds();
        BigDecimal sourceRate = sourceOperation.getRatePerSecond() == null
                ? BigDecimal.ZERO : sourceOperation.getRatePerSecond();
        long sourceQuantity = column.kind() == FillColumnKind.WORKER_QUANTITY
                ? assignmentQuantity(sourceOperation.getId(), column.workerId()) : 0;

        List<FillCellBackup> backups = new ArrayList<>();
        boolean anyModified = false;

        for (Operation target : operations) {
            if (target == sourceOperation) continue;
            if (column.kind() == FillColumnKind.TIME_SECONDS) {
                int prevTime = target.getTimeSeconds();
                backups.add(new FillCellBackup(target, prevTime, target.getRatePerSecond(), null));
                if (prevTime != sourceTime) {
                    target.setTimeSeconds(sourceTime);
                    anyModified = true;
                }
            } else if (column.kind() == FillColumnKind.RATE_PER_SECOND) {
                BigDecimal prevRate = target.getRatePerSecond();
                backups.add(new FillCellBackup(target, target.getTimeSeconds(), prevRate, null));
                if (prevRate == null || prevRate.compareTo(sourceRate) != 0) {
                    target.setRatePerSecond(sourceRate);
                    anyModified = true;
                }
            } else if (column.kind() == FillColumnKind.WORKER_QUANTITY) {
                UUID workerId = column.workerId();
                WorkAssignment prev = project.getAssignment(target.getId(), workerId);
                WorkAssignment prevCopy = prev == null ? null
                        : new WorkAssignment(prev.getOperationId(), prev.getWorkerId(), prev.getQuantity());
                backups.add(new FillCellBackup(target, target.getTimeSeconds(), target.getRatePerSecond(), prevCopy));
                long prevQty = prev == null ? 0 : prev.getQuantity();
                String key = Project.assignmentKey(target.getId(), workerId);
                if (sourceQuantity <= 0) {
                    if (prev != null) {
                        project.getAssignments().remove(key);
                        anyModified = true;
                    }
                } else if (prevQty != sourceQuantity) {
                    project.putAssignment(new WorkAssignment(target.getId(), workerId, sourceQuantity));
                    anyModified = true;
                }
            }
        }

        if (!anyModified || backups.isEmpty()) return;

        boolean hadUnsavedChanges = unsavedChanges;
        if (!saveAction.getAsBoolean()) {
            restoreFillBackup(column, backups);
            unsavedChanges = hadUnsavedChanges;
            return;
        }

        unsavedChanges = false;
        lastFillUndo = new FillUndoSnapshot(column, backups);
        renderTable();
        showUndoToast(backups.size());
    }

    private void undoLastAutofill() {
        FillUndoSnapshot snapshot = lastFillUndo;
        if (snapshot == null || snapshot.entries().isEmpty()) return;

        List<FillCellBackup> redoSnapshot = captureCurrentState(snapshot.column(), snapshot.entries());
        restoreFillBackup(snapshot.column(), snapshot.entries());

        if (!saveAction.getAsBoolean()) {
            restoreFillBackup(snapshot.column(), redoSnapshot);
            return;
        }

        lastFillUndo = null;
        unsavedChanges = false;
        hideUndoToast();
        renderTable();
        showSaveToast("Автозаповнення скасовано");
    }

    private List<FillCellBackup> captureCurrentState(FillColumn column, List<FillCellBackup> targets) {
        List<FillCellBackup> current = new ArrayList<>(targets.size());
        for (FillCellBackup entry : targets) {
            Operation op = entry.operation();
            WorkAssignment assignmentCopy = null;
            if (column.kind() == FillColumnKind.WORKER_QUANTITY) {
                WorkAssignment existing = project.getAssignment(op.getId(), column.workerId());
                if (existing != null) {
                    assignmentCopy = new WorkAssignment(
                            existing.getOperationId(), existing.getWorkerId(), existing.getQuantity());
                }
            }
            current.add(new FillCellBackup(op, op.getTimeSeconds(), op.getRatePerSecond(), assignmentCopy));
        }
        return current;
    }

    private void restoreFillBackup(FillColumn column, List<FillCellBackup> backups) {
        for (FillCellBackup backup : backups) {
            Operation target = backup.operation();
            if (column.kind() == FillColumnKind.TIME_SECONDS) {
                target.setTimeSeconds(backup.previousTimeSeconds());
            } else if (column.kind() == FillColumnKind.RATE_PER_SECOND) {
                target.setRatePerSecond(backup.previousRatePerSecond());
            } else if (column.kind() == FillColumnKind.WORKER_QUANTITY) {
                UUID workerId = column.workerId();
                String key = Project.assignmentKey(target.getId(), workerId);
                if (backup.previousAssignment() == null) {
                    project.getAssignments().remove(key);
                } else {
                    project.putAssignment(new WorkAssignment(
                            target.getId(), workerId, backup.previousAssignment().getQuantity()));
                }
            }
        }
    }

    private int findTargetRowIndex(double sceneY) {
        List<TableRow> items = tableBody.getItems();
        if (items == null || items.isEmpty()) return fillSourceRowIndex;

        Bounds bodyBounds = tableBody.localToScene(tableBody.getBoundsInLocal());
        List<WorkspaceCell> visibleCells = new ArrayList<>();
        for (WorkspaceCell cell : List.copyOf(liveCells)) {
            if (cell.isEmpty() || cell.getItem() == null || !cell.isVisible()) continue;
            int index = cell.getIndex();
            if (index < 0 || index >= items.size()) continue;
            if (cell.getScene() == null || cell.getParent() == null || !cell.getParent().isVisible()) continue;
            Bounds bounds = rowTargetBounds(cell);
            if (bounds == null || bounds.getHeight() <= 0) continue;
            if (bodyBounds != null && (bounds.getMaxY() < bodyBounds.getMinY() - 2
                    || bounds.getMinY() > bodyBounds.getMaxY() + 2)) {
                continue;
            }
            visibleCells.add(cell);
        }

        if (visibleCells.isEmpty()) return fillSourceRowIndex;
        visibleCells.sort(Comparator.comparingInt(ListCell::getIndex));

        for (WorkspaceCell cell : visibleCells) {
            Bounds bounds = rowTargetBounds(cell);
            if (bounds != null && sceneY >= bounds.getMinY() && sceneY <= bounds.getMaxY()) {
                return cell.getIndex();
            }
        }

        Bounds firstBounds = rowTargetBounds(visibleCells.get(0));
        if (firstBounds != null && sceneY < firstBounds.getMinY()) {
            return visibleCells.get(0).getIndex();
        }
        Bounds lastBounds = rowTargetBounds(visibleCells.get(visibleCells.size() - 1));
        if (lastBounds != null && sceneY > lastBounds.getMaxY()) {
            return visibleCells.get(visibleCells.size() - 1).getIndex();
        }

        WorkspaceCell closest = visibleCells.get(0);
        double bestDistance = Double.MAX_VALUE;
        for (WorkspaceCell cell : visibleCells) {
            Bounds bounds = rowTargetBounds(cell);
            if (bounds == null) continue;
            double center = (bounds.getMinY() + bounds.getMaxY()) / 2.0;
            double distance = Math.abs(sceneY - center);
            if (distance < bestDistance) {
                bestDistance = distance;
                closest = cell;
            }
        }
        return closest.getIndex();
    }

    private Bounds rowTargetBounds(WorkspaceCell cell) {
        if (cell.getItem() != null && cell.getItem().type() == RowType.OPERATION) {
            FillCell columnCell = cell.fillCellFor(fillDragColumn);
            if (columnCell != null && columnCell.getScene() != null) {
                return columnCell.localToScene(columnCell.getBoundsInLocal());
            }
        }
        return cell.localToScene(cell.getBoundsInLocal());
    }

    private List<Operation> collectOperationsInFillRange() {
        List<TableRow> items = tableBody.getItems();
        if (items == null || items.isEmpty() || fillSourceRowIndex < 0 || fillTargetRowIndex < 0) {
            return List.of();
        }
        int min = Math.max(0, Math.min(fillSourceRowIndex, fillTargetRowIndex));
        int max = Math.min(items.size() - 1, Math.max(fillSourceRowIndex, fillTargetRowIndex));
        List<Operation> operations = new ArrayList<>();
        for (int i = min; i <= max; i++) {
            TableRow row = items.get(i);
            if (row != null && row.type() == RowType.OPERATION && row.operation() != null) {
                operations.add(row.operation());
            }
        }
        return operations;
    }

    private void refreshAllFillVisuals() {
        for (WorkspaceCell cell : List.copyOf(liveCells)) {
            if (!cell.isEmpty() && cell.getItem() != null) {
                cell.refreshFillVisuals();
            }
        }
    }

    private String formatSourcePreviewValue(FillColumn column, Operation operation) {
        return switch (column.kind()) {
            case TIME_SECONDS -> Integer.toString(operation.getTimeSeconds());
            case RATE_PER_SECOND -> UiFormatters.decimal(operation.getRatePerSecond());
            case WORKER_QUANTITY -> {
                long qty = assignmentQuantity(operation.getId(), column.workerId());
                yield qty <= 0 ? "—" : Long.toString(qty);
            }
        };
    }

    private void showFillBadge(double screenX, double screenY) {
        if (fillBadgePopup == null) {
            fillBadgeLabel = new Label();
            fillBadgeLabel.getStyleClass().add("fill-drag-badge");
            fillBadgeLabel.setMouseTransparent(true);
            fillBadgePopup = new Popup();
            fillBadgePopup.setAutoHide(false);
            fillBadgePopup.setConsumeAutoHidingEvents(false);
            fillBadgePopup.getContent().setAll(fillBadgeLabel);
        }
        String scaledStylesheet = ZoomPane.scaledStylesheetUrl(uiScale);
        if (!scaledStylesheet.isBlank()) {
            fillBadgeLabel.getStylesheets().setAll(scaledStylesheet);
        }
        updateFillBadge(screenX, screenY);
        if (!fillBadgePopup.isShowing() && owner != null) {
            fillBadgePopup.show(owner, screenX + 16, screenY + 18);
        }
    }

    private void updateFillBadge(double screenX, double screenY) {
        if (fillBadgePopup == null || fillBadgeLabel == null) return;
        updateFillBadgeText();
        fillBadgePopup.setX(screenX + 16);
        fillBadgePopup.setY(screenY + 18);
    }

    private void updateFillBadgeText() {
        if (fillBadgeLabel == null) return;
        int count = collectOperationsInFillRange().size();
        fillBadgeLabel.setText(count <= 1
                ? fillPreviewValue
                : fillPreviewValue + " → " + formatRowCount(count));
    }

    private void hideFillBadge() {
        if (fillBadgePopup != null && fillBadgePopup.isShowing()) {
            fillBadgePopup.hide();
        }
    }

    private void startFillAutoScroll() {
        stopFillAutoScroll();
        fillAutoScrollTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (!isFillDragging) return;
                Bounds bodyBounds = tableBody.localToScene(tableBody.getBoundsInLocal());
                if (bodyBounds == null) return;
                double edgeZone = scaled(28);
                double scrollDelta = 0;
                if (lastFillDragSceneY < bodyBounds.getMinY() + edgeZone) {
                    double ratio = Math.clamp((bodyBounds.getMinY() + edgeZone - lastFillDragSceneY) / edgeZone,
                            0.2, 2.0);
                    scrollDelta = -scaled(10) * ratio;
                } else if (lastFillDragSceneY > bodyBounds.getMaxY() - edgeZone) {
                    double ratio = Math.clamp((lastFillDragSceneY - (bodyBounds.getMaxY() - edgeZone)) / edgeZone,
                            0.2, 2.0);
                    scrollDelta = scaled(10) * ratio;
                }
                if (Math.abs(scrollDelta) > 0.1
                        && tableBody.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
                    flow.scrollPixels(scrollDelta);
                    int nextTarget = findTargetRowIndex(lastFillDragSceneY);
                    if (nextTarget != fillTargetRowIndex) {
                        fillTargetRowIndex = nextTarget;
                        refreshAllFillVisuals();
                        updateFillBadgeText();
                    }
                }
            }
        };
        fillAutoScrollTimer.start();
    }

    private void stopFillAutoScroll() {
        if (fillAutoScrollTimer != null) {
            fillAutoScrollTimer.stop();
            fillAutoScrollTimer = null;
        }
    }

    private void showSaveToast(String message) {
        hideUndoToast();
        if (saveToastTransition != null) saveToastTransition.stop();
        saveToast.setText(message);
        saveToast.setVisible(true);
        saveToast.setManaged(true);
        saveToastTransition = new PauseTransition(Duration.seconds(1.7));
        saveToastTransition.setOnFinished(event -> {
            saveToast.setVisible(false);
            saveToast.setManaged(false);
        });
        saveToastTransition.playFromStart();
    }

    private void showUndoToast(int changedRowsCount) {
        if (saveToastTransition != null) saveToastTransition.stop();
        saveToast.setVisible(false);
        saveToast.setManaged(false);
        if (undoToast == null || undoToastLabel == null) return;
        if (undoToastTransition != null) undoToastTransition.stop();
        undoToastLabel.setText("Автозаповнено " + formatRowCount(changedRowsCount));
        undoToast.setVisible(true);
        undoToast.setManaged(true);
        undoToastTransition = new PauseTransition(Duration.seconds(6.0));
        undoToastTransition.setOnFinished(event -> hideUndoToast());
        undoToastTransition.playFromStart();
    }

    private void hideUndoToast() {
        if (undoToastTransition != null) undoToastTransition.stop();
        if (undoToast != null) {
            undoToast.setVisible(false);
            undoToast.setManaged(false);
        }
    }

    private void clearUndoHistory() {
        lastFillUndo = null;
        hideUndoToast();
    }

    private String formatRowCount(int count) {
        int abs = Math.abs(count);
        int mod100 = abs % 100;
        int mod10 = abs % 10;
        if (mod100 >= 11 && mod100 <= 19) return abs + " рядків";
        if (mod10 == 1) return abs + " рядок";
        if (mod10 >= 2 && mod10 <= 4) return abs + " рядки";
        return abs + " рядків";
    }

    private static void setStyleClass(Node node, String styleClass, boolean present) {
        if (present) {
            if (!node.getStyleClass().contains(styleClass)) node.getStyleClass().add(styleClass);
        } else {
            node.getStyleClass().remove(styleClass);
        }
    }

    private final class FillCell extends StackPane {
        private final Label label;
        private final FillColumn column;
        private final StackPane hitZone;
        private Runnable editAction;
        private final IntSupplier rowIndexSupplier;

        FillCell(Label label, FillColumn column, Operation operation, IntSupplier rowIndexSupplier, Runnable editAction) {
            this.label = label;
            this.column = column;
            this.rowIndexSupplier = rowIndexSupplier;
            this.editAction = editAction;

            setPadding(Insets.EMPTY);
            setSnapToPixel(true);
            setMinHeight(Region.USE_PREF_SIZE);
            setPrefHeight(Region.USE_COMPUTED_SIZE);
            setMaxHeight(Region.USE_COMPUTED_SIZE);
            label.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

            Region handleDot = new Region();
            handleDot.getStyleClass().add("fill-handle-dot");
            handleDot.setMinSize(7, 7);
            handleDot.setPrefSize(7, 7);
            handleDot.setMaxSize(7, 7);
            handleDot.setMouseTransparent(true);

            hitZone = new StackPane(handleDot);
            hitZone.setManaged(false);
            hitZone.setMinSize(14, 14);
            hitZone.setPrefSize(14, 14);
            hitZone.setMaxSize(14, 14);
            hitZone.setCursor(Cursor.CROSSHAIR);
            hitZone.setVisible(false);
            hitZone.getProperties().put("fillHandleHitZone", Boolean.TRUE);
            StackPane.setAlignment(handleDot, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(handleDot, new Insets(0, 1.5, 1.5, 0));

            getChildren().addAll(label, hitZone);

            hoverProperty().addListener((obs, oldHovered, hovered) -> updateVisualState());
            setOnMouseClicked(event -> {
                if (event.getButton() != MouseButton.PRIMARY) return;
                if (isFillDragging || suppressNextFillClick || isInsideFillHandle(event.getTarget())) return;
                if (this.editAction != null) this.editAction.run();
            });

            hitZone.setOnMousePressed(event -> {
                if (event.getButton() != MouseButton.PRIMARY) return;
                event.consume();
                int rowIndex = this.rowIndexSupplier.getAsInt();
                if (rowIndex < 0) return;
                startFillDrag(column, operation, rowIndex, event);
            });
            hitZone.setOnMouseDragged(event -> {
                event.consume();
                if (!isFillDragging || fillDragCancelled) return;
                updateFillDrag(event);
            });
            hitZone.setOnMouseReleased(event -> {
                event.consume();
                if (fillDragCancelled) {
                    fillDragCancelled = false;
                    suppressNextFillClick = true;
                    Platform.runLater(() -> suppressNextFillClick = false);
                    return;
                }
                if (!isFillDragging) return;
                finishFillDrag();
            });
            hitZone.setOnMouseClicked(MouseEvent::consume);
        }

        void setEditAction(Runnable editAction) {
            this.editAction = editAction;
        }

        void setContentWidth(double width) {
            setFixedWidth(label, width);
        }

        void setContentMinHeight(double height) {
            label.setMinHeight(height);
        }

        void setCellPadding(Insets padding) {
            label.setPadding(padding);
        }

        void updateVisualState() {
            int rowIndex = rowIndexSupplier.getAsInt();
            boolean activeColumn = isFillDragging && Objects.equals(column, fillDragColumn);
            int min = Math.min(fillSourceRowIndex, fillTargetRowIndex);
            int max = Math.max(fillSourceRowIndex, fillTargetRowIndex);
            boolean isSource = activeColumn && rowIndex >= 0 && rowIndex == fillSourceRowIndex;
            boolean inRange = activeColumn && rowIndex >= 0 && rowIndex >= min && rowIndex <= max;
            boolean hovered = !isFillDragging && isHover();

            setStyleClass(label, "fill-cell-drag-source", isSource);
            setStyleClass(label, "fill-cell-drag-target", inRange && !isSource);
            setStyleClass(label, "fill-cell-hover", hovered && !inRange);
            hitZone.setVisible(isSource || hovered);
        }

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            double hitSize = 14.0;
            double x = Math.max(0, getWidth() - hitSize);
            double y = Math.max(0, getHeight() - hitSize);
            hitZone.resizeRelocate(x, y, hitSize, hitSize);
        }
    }
}
