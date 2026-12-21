package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import javafx.geometry.Pos;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.WorkAssignment;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;
import ua.ternopil.pinaccounting.pinaccounting.service.CategoryService;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;
import ua.ternopil.pinaccounting.pinaccounting.service.StorageService;
import ua.ternopil.pinaccounting.pinaccounting.service.UpdateService;
import ua.ternopil.pinaccounting.pinaccounting.ui.ZoomPane;

import java.io.IOException;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class MainController {
    private static final String FXML_BASE = "/ua/ternopil/pinaccounting/pinaccounting/";
    private static final String PURPLE = "#7B16F5";

    @FXML
    private StackPane contentHost;
    @FXML
    private Button homeNavButton;
    @FXML
    private Button employeesNavButton;
    @FXML
    private Button categoriesNavButton;
    @FXML
    private Button zoomIndicatorButton;

    private Stage stage;
    private ZoomPane zoomPane;
    private double zoomScale = 1.0;
    private PayrollData data;
    private StorageService storageService;
    private UpdateService updateService;
    private ProjectWorkspaceController activeWorkspace;
    private boolean closeApproved;
    private final PayrollCalculatorService calculator = new PayrollCalculatorService();
    private final CategoryService categoryService = new CategoryService();

    public void configure(Stage stage, PayrollData data, StorageService storageService) {
        configure(stage, data, storageService, new UpdateService(this::prepareForUpdaterRestart));
    }

    public void configure(Stage stage, PayrollData data, StorageService storageService, UpdateService updateService) {
        this.stage = stage;
        this.data = data;
        this.storageService = storageService;
        this.updateService = updateService;
        this.zoomPane = (ZoomPane) stage.getScene().getRoot();
        contentHost.setAlignment(Pos.TOP_LEFT);
        contentHost.setMinSize(0, 0);
        contentHost.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        stage.setOnCloseRequest(this::handleWindowCloseRequest);
        try {
            zoomScale = storageService.loadZoomScale();
        } catch (IOException | RuntimeException exception) {
            zoomScale = 1.0;
            showError("Не вдалося завантажити налаштування масштабу", exception);
        }
        updateZoomDisplay();
        installZoomShortcuts(stage.getScene());
        showHome();
    }

    public boolean prepareForUpdaterRestart() {
        if (activeWorkspace == null || !activeWorkspace.hasUnsavedChanges()) return true;
        if (!saveData()) return false;
        activeWorkspace.markSaved();
        return true;
    }

    @FXML
    private void handleZoomOut() {
        changeZoom(-10);
    }

    @FXML
    private void handleZoomIn() {
        changeZoom(10);
    }

    @FXML
    private void handleZoomReset() {
        setZoomScale(1.0, true);
    }

    private void changeZoom(int percentageDelta) {
        int currentPercent = (int) Math.round(zoomScale * 100);
        int nextPercent = Math.max(60, Math.min(130, currentPercent + percentageDelta));
        setZoomScale(nextPercent / 100.0, true);
    }

    private void setZoomScale(double scale, boolean persist) {
        int percentage = (int) Math.round(scale * 100);
        double boundedScale = Math.max(0.60, Math.min(1.30, percentage / 100.0));
        if (Math.abs(zoomScale - boundedScale) < 0.0001) return;
        zoomScale = boundedScale;
        updateZoomDisplay();
        if (persist) {
            try {
                storageService.saveZoomScale(zoomScale);
            } catch (IOException exception) {
                showError("Не вдалося зберегти масштаб інтерфейсу", exception);
            }
        }
    }

    private void updateZoomDisplay() {
        if (zoomPane != null) zoomPane.setZoomFactor(zoomScale);
        if (activeWorkspace != null) activeWorkspace.setUiScale(zoomScale);
        if (zoomIndicatorButton != null) {
            zoomIndicatorButton.setText((int) Math.round(zoomScale * 100) + "%");
        }
    }

    private void installZoomShortcuts(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (!event.isControlDown()) return;
            KeyCode code = event.getCode();
            if (code == KeyCode.PLUS || code == KeyCode.EQUALS || code == KeyCode.ADD) {
                changeZoom(10);
            } else if (code == KeyCode.MINUS || code == KeyCode.SUBTRACT) {
                changeZoom(-10);
            } else if (code == KeyCode.DIGIT0 || code == KeyCode.NUMPAD0) {
                setZoomScale(1.0, true);
            } else {
                return;
            }
            event.consume();
        });
        scene.addEventFilter(ScrollEvent.SCROLL, event -> {
            if (!event.isControlDown() || event.getDeltaY() == 0) return;
            changeZoom(event.getDeltaY() > 0 ? 10 : -10);
            event.consume();
        });
    }

    @FXML
    private void navigateHome() {
        navigateFromWorkspace(this::showHome);
    }

    @FXML
    private void navigateEmployees() {
        navigateFromWorkspace(this::showEmployees);
    }

    @FXML
    private void navigateCategories() {
        navigateFromWorkspace(this::showCategories);
    }

    private void showHome() {
        activeWorkspace = null;
        try {
            FXMLLoader loader = loadScreen("home-view.fxml");
            HomeController controller = loader.getController();
            controller.configure(data, calculator, this::createProject, this::openProject,
                    this::duplicateProject, this::deleteProject, this::checkForUpdatesManual);
            setActiveScreen((Parent) loader.getRoot());
            if (zoomPane != null) zoomPane.refreshRenderingHints();
            setActiveNavigation(homeNavButton);
        } catch (Exception exception) {
            showScreenError("Не вдалося відкрити головну сторінку", exception);
        }
    }

    private void checkForUpdatesManual(Consumer<UpdateService.CheckResult> onComplete) {
        if (updateService == null) return;
        updateService.checkForUpdatesAsync(result -> {
            if (result.status() == UpdateService.CheckStatus.UPDATE_AVAILABLE && result.release() != null) {
                updateService.showUpdateDialog(stage, result.release());
            }
            if (onComplete != null) onComplete.accept(result);
        });
    }

    private void showEmployees() {
        activeWorkspace = null;
        try {
            FXMLLoader loader = loadScreen("employees-view.fxml");
            EmployeesController controller = loader.getController();
            controller.configure(data, calculator, this::createWorker, this::editWorker);
            setActiveScreen((Parent) loader.getRoot());
            if (zoomPane != null) zoomPane.refreshRenderingHints();
            setActiveNavigation(employeesNavButton);
        } catch (Exception exception) {
            showScreenError("Не вдалося відкрити список співробітників", exception);
        }
    }

    private void showCategories() {
        activeWorkspace = null;
        try {
            FXMLLoader loader = loadScreen("categories-view.fxml");
            CategoriesController controller = loader.getController();
            controller.configure(data, calculator, categoryService, this::editCategory);
            setActiveScreen((Parent) loader.getRoot());
            if (zoomPane != null) zoomPane.refreshRenderingHints();
            setActiveNavigation(categoriesNavButton);
        } catch (Exception exception) {
            showScreenError("Не вдалося відкрити список категорій", exception);
        }
    }

    private void editCategory(CategoryService.CategorySummary summary) {
        CategoryDialog.Result result = CategoryDialog.edit(stage, data, categoryService, summary);
        if (result.action() == CategoryDialog.Action.CANCEL) return;
        try {
            if (result.action() == CategoryDialog.Action.DELETE) {
                if (!CategoryDialog.confirmDelete(stage, summary)) {
                    showCategories();
                    return;
                }
                categoryService.deleteCategory(data, summary.name(), storageService);
            } else {
                categoryService.renameCategory(data, summary.name(), result.name(), storageService);
            }
        } catch (IOException | RuntimeException exception) {
            showError("Не вдалося зберегти зміни категорії", exception);
        }
        showCategories();
    }

    private void openProject(Project project) {
        try {
            FXMLLoader loader = loadScreen("project-workspace-view.fxml");
            ProjectWorkspaceController controller = loader.getController();
            activeWorkspace = controller;
            controller.configure(project, data, calculator, stage,
                    () -> navigateFromWorkspace(this::showHome), this::saveData,
                    () -> createWorkerForProject(project));
            setActiveScreen((Parent) loader.getRoot());
            if (zoomPane != null) zoomPane.refreshRenderingHints();
            setActiveNavigation(null);
        } catch (Exception exception) {
            showScreenError("Не вдалося відкрити проєкт", exception);
        }
    }

    private FXMLLoader loadScreen(String fileName) throws IOException {
        FXMLLoader loader = new FXMLLoader(MainController.class.getResource(FXML_BASE + fileName));
        loader.load();
        return loader;
    }

    private void setActiveScreen(Parent screen) {
        if (screen instanceof Region region) {
            region.setMinSize(0, 0);
            region.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        }
        contentHost.getChildren().setAll(screen);
    }

    private void navigateFromWorkspace(Runnable destination) {
        ProjectWorkspaceController workspace = activeWorkspace;
        if (workspace == null || !workspace.hasUnsavedChanges()) {
            destination.run();
            return;
        }

        UnsavedChangesDialogController.Decision decision = showUnsavedChangesDialog(
                "Залишити проєкт?",
                "У проєкті є незбережені зміни. Зберегти їх перед виходом?");
        switch (decision) {
            case SAVE -> {
                if (saveData()) {
                    workspace.markSaved();
                    destination.run();
                }
            }
            case DISCARD -> {
                if (reloadSavedData()) destination.run();
            }
            case CANCEL -> { }
        }
    }

    private void handleWindowCloseRequest(WindowEvent event) {
        if (closeApproved || activeWorkspace == null || !activeWorkspace.hasUnsavedChanges()) return;

        event.consume();
        ProjectWorkspaceController workspace = activeWorkspace;
        UnsavedChangesDialogController.Decision decision = showUnsavedChangesDialog(
                "Закрити програму?",
                "У проєкті є незбережені зміни. Зберегти їх перед закриттям програми?");
        switch (decision) {
            case SAVE -> {
                if (saveData()) {
                    workspace.markSaved();
                    closeApproved = true;
                    stage.close();
                }
            }
            case DISCARD -> {
                closeApproved = true;
                stage.close();
            }
            case CANCEL -> { }
        }
    }

    private UnsavedChangesDialogController.Decision showUnsavedChangesDialog(String title, String message) {
        try {
            FXMLLoader loader = new FXMLLoader(MainController.class.getResource(
                    FXML_BASE + "unsaved-changes-dialog.fxml"));
            Parent dialog = loader.load();
            UnsavedChangesDialogController controller = loader.getController();
            controller.configure(title, message);
            ModalWindow.showAndWait(stage, dialog);
            return controller.getDecision();
        } catch (IOException exception) {
            showError("Не вдалося відкрити попередження про незбережені зміни", exception);
            return UnsavedChangesDialogController.Decision.CANCEL;
        }
    }

    private boolean reloadSavedData() {
        try {
            data = storageService.load();
            return true;
        } catch (IOException | RuntimeException exception) {
            showError("Не вдалося відновити збережені дані", exception);
            return false;
        }
    }

    private void setActiveNavigation(Button activeButton) {
        homeNavButton.getStyleClass().remove("nav-button-active");
        employeesNavButton.getStyleClass().remove("nav-button-active");
        if (categoriesNavButton != null) categoriesNavButton.getStyleClass().remove("nav-button-active");
        if (activeButton != null && !activeButton.getStyleClass().contains("nav-button-active")) {
            activeButton.getStyleClass().add("nav-button-active");
        }
    }

    private void createProject() {
        try {
            FXMLLoader loader = new FXMLLoader(MainController.class.getResource(FXML_BASE + "project-dialog.fxml"));
            Parent dialog = loader.load();
            ProjectDialogController controller = loader.getController();
            ModalWindow.showAndWait(stage, dialog);
            if (!controller.isConfirmed()) {
                return;
            }

            Project project = new Project(controller.getProjectName(), currentMonthYear());
            project.setAccentColor(PURPLE);
            data.getProjects().add(project);
            boolean saved = saveData();
            openProject(project);
            if (!saved && activeWorkspace != null) activeWorkspace.markUnsavedChanges();
        } catch (IOException exception) {
            showError("Не вдалося створити проєкт", exception);
        }
    }

    private void duplicateProject(Project source) {
        Project copy = deepCopyProject(source);
        data.getProjects().add(copy);
        if (!saveData()) data.getProjects().remove(copy);
        showHome();
    }

    private Project deepCopyProject(Project source) {
        Project copy = new Project(uniqueCopyName(source.getName()), currentMonthYear());
        copy.setId(UUID.randomUUID());
        copy.setAccentColor(source.getAccentColor());
        copy.setWorkerIds(source.getWorkerIds() == null
                ? new ArrayList<>() : new ArrayList<>(source.getWorkerIds()));
        copy.setCategories(source.getCategories() == null
                ? new ArrayList<>() : new ArrayList<>(source.getCategories()));

        Map<String, String> workerCategories = new LinkedHashMap<>();
        if (source.getWorkerCategories() != null) workerCategories.putAll(source.getWorkerCategories());
        copy.setWorkerCategories(workerCategories);

        Map<UUID, UUID> operationIds = new HashMap<>();
        List<Operation> operations = new ArrayList<>();
        if (source.getOperations() != null) {
            for (Operation operation : source.getOperations()) {
                if (operation == null) continue;
                UUID newOperationId = UUID.randomUUID();
                operationIds.put(operation.getId(), newOperationId);
                operations.add(new Operation(newOperationId, operation.getName(), operation.getCategoryName(),
                        operation.getTimeSeconds(), operation.getRatePerSecond()));
            }
        }
        copy.setOperations(operations);

        if (source.getAssignments() != null) {
            source.getAssignments().values().stream()
                    .filter(Objects::nonNull)
                    .forEach(assignment -> {
                        UUID newOperationId = operationIds.get(assignment.getOperationId());
                        if (newOperationId != null) {
                            copy.putAssignment(new WorkAssignment(newOperationId, assignment.getWorkerId(),
                                    assignment.getQuantity()));
                        }
                    });
        }
        return copy;
    }

    private String uniqueCopyName(String sourceName) {
        String baseName = sourceName == null ? "" : sourceName;
        String candidate = baseName + " (копія)";
        if (isProjectNameTaken(candidate)) return firstAvailableCopyName(baseName);
        return candidate;
    }

    private String firstAvailableCopyName(String baseName) {
        for (int number = 2; ; number++) {
            String candidate = baseName + " (копія " + number + ")";
            if (!isProjectNameTaken(candidate)) return candidate;
        }
    }

    private boolean isProjectNameTaken(String name) {
        return data.getProjects().stream().filter(Objects::nonNull)
                .anyMatch(project -> Objects.equals(project.getName(), name));
    }

    private void deleteProject(Project project) {
        if (!confirmProjectDeletion(project)) return;
        int index = data.getProjects().indexOf(project);
        if (index < 0) return;
        data.getProjects().remove(index);
        if (!saveData()) data.getProjects().add(index, project);
        showHome();
    }

    private boolean confirmProjectDeletion(Project project) {
        try {
            FXMLLoader loader = new FXMLLoader(MainController.class.getResource(
                    FXML_BASE + "project-delete-dialog.fxml"));
            Parent dialog = loader.load();
            ProjectDeleteDialogController controller = loader.getController();
            controller.configure(project.getName());
            ModalWindow.showAndWait(stage, dialog);
            return controller.isConfirmed();
        } catch (IOException exception) {
            showError("Не вдалося відкрити підтвердження видалення проєкту", exception);
            return false;
        }
    }

    private void createWorker() {
        showWorkerDialog(null);
    }

    private Worker createWorkerForProject(Project project) {
        try {
            FXMLLoader loader = new FXMLLoader(MainController.class.getResource(FXML_BASE + "employee-dialog.fxml"));
            Parent dialog = loader.load();
            EmployeeDialogController controller = loader.getController();
            List<String> positions = new ArrayList<>(availablePositions());
            project.getCategories().stream().filter(Objects::nonNull).map(String::trim)
                    .filter(value -> !value.isEmpty()).forEach(value -> {
                        if (!positions.contains(value)) positions.add(value);
                    });
            controller.configure(null, positions);
            ModalWindow.showAndWait(stage, dialog);
            if (!controller.isConfirmed()) return null;
            Worker worker = controller.toWorker();
            data.getWorkers().add(worker);
            return worker;
        } catch (IOException exception) {
            showError("Не вдалося створити співробітника", exception);
            return null;
        }
    }

    private void editWorker(Worker worker) {
        showWorkerDialog(worker);
    }

    private void showWorkerDialog(Worker existingWorker) {
        try {
            FXMLLoader loader = new FXMLLoader(MainController.class.getResource(FXML_BASE + "employee-dialog.fxml"));
            Parent dialog = loader.load();
            EmployeeDialogController controller = loader.getController();
            controller.configure(existingWorker, availablePositions());
            ModalWindow.showAndWait(stage, dialog);

            if (controller.isDeleteRequested() && existingWorker != null) {
                if (confirmDelete(existingWorker)) {
                    removeWorker(existingWorker.getId());
                    saveData();
                }
                showEmployees();
                return;
            }
            if (!controller.isConfirmed()) {
                return;
            }

            Worker updated = controller.toWorker();
            if (existingWorker == null) {
                data.getWorkers().add(updated);
            } else {
                int index = workerIndex(existingWorker.getId());
                if (index >= 0) {
                    data.getWorkers().set(index, updated);
                }
            }
            saveData();
            showEmployees();
        } catch (IOException exception) {
            showError("Не вдалося відкрити форму співробітника", exception);
        }
    }

    private int workerIndex(UUID workerId) {
        for (int i = 0; i < data.getWorkers().size(); i++) {
            if (Objects.equals(data.getWorkers().get(i).getId(), workerId)) {
                return i;
            }
        }
        return -1;
    }

    private void removeWorker(UUID workerId) {
        data.getWorkers().removeIf(worker -> Objects.equals(worker.getId(), workerId));
        for (Project project : data.getProjects()) {
            project.getWorkerIds().removeIf(id -> Objects.equals(id, workerId));
            project.getWorkerCategories().remove(workerId.toString());
            project.getAssignments().entrySet().removeIf(entry -> {
                WorkAssignment assignment = entry.getValue();
                return assignment == null || Objects.equals(assignment.getWorkerId(), workerId);
            });
        }
    }

    private List<String> availablePositions() {
        Stream<String> workerPositions = data.getWorkers().stream().map(Worker::getPosition);
        Stream<String> projectCategories = data.getProjects().stream()
                .flatMap(project -> project.getCategories().stream());
        return Stream.concat(workerPositions, projectCategories)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .collect(Collectors.collectingAndThen(Collectors.toCollection(LinkedHashSet::new), ArrayList::new));
    }

    private boolean confirmDelete(Worker worker) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Співробітника буде видалено з довідника та всіх проєктів.",
                ButtonType.CANCEL, ButtonType.OK);
        alert.initOwner(stage);
        alert.setTitle("Видалення співробітника");
        alert.setHeaderText("Видалити «" + worker.getFullName() + "»?");
        return alert.showAndWait().filter(ButtonType.OK::equals).isPresent();
    }

    private boolean saveData() {
        try {
            storageService.save(data);
            return true;
        } catch (IOException exception) {
            showError("Не вдалося зберегти дані", exception);
            return false;
        }
    }

    private void showError(String message, Exception exception) {
        exception.printStackTrace();
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(stage);
        alert.setTitle("Помилка");
        alert.setHeaderText(message);
        alert.setContentText(exception.getMessage());
        alert.showAndWait();
    }

    private void showScreenError(String message, Exception exception) {
        exception.printStackTrace();
        String details = exception.getMessage();
        Label error = new Label(details == null || details.isBlank() ? message : message + "\n" + details);
        error.getStyleClass().add("screen-error");
        error.setWrapText(true);
        contentHost.getChildren().setAll(error);
    }

    private String currentMonthYear() {
        Locale ukrainian = Locale.forLanguageTag("uk-UA");
        YearMonth currentMonth = YearMonth.now();
        String month = currentMonth.getMonth().getDisplayName(TextStyle.FULL, ukrainian);
        month = month.substring(0, 1).toUpperCase(ukrainian) + month.substring(1);
        return month + " " + currentMonth.getYear();
    }
}
