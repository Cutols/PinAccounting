package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.WorkAssignment;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;
import ua.ternopil.pinaccounting.pinaccounting.service.StorageService;

import java.io.IOException;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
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

    private Stage stage;
    private PayrollData data;
    private StorageService storageService;
    private final PayrollCalculatorService calculator = new PayrollCalculatorService();

    public void configure(Stage stage, PayrollData data, StorageService storageService) {
        this.stage = stage;
        this.data = data;
        this.storageService = storageService;
        showHome();
    }

    @FXML
    private void navigateHome() {
        showHome();
    }

    @FXML
    private void navigateEmployees() {
        showEmployees();
    }

    private void showHome() {
        try {
            FXMLLoader loader = loadScreen("home-view.fxml");
            HomeController controller = loader.getController();
            controller.configure(data, calculator, this::createProject, this::openProject);
            contentHost.getChildren().setAll((Parent) loader.getRoot());
            setActiveNavigation(homeNavButton);
        } catch (Exception exception) {
            showScreenError("Не вдалося відкрити головну сторінку", exception);
        }
    }

    private void showEmployees() {
        try {
            FXMLLoader loader = loadScreen("employees-view.fxml");
            EmployeesController controller = loader.getController();
            controller.configure(data, calculator, this::createWorker, this::editWorker);
            contentHost.getChildren().setAll((Parent) loader.getRoot());
            setActiveNavigation(employeesNavButton);
        } catch (Exception exception) {
            showScreenError("Не вдалося відкрити список співробітників", exception);
        }
    }

    private void openProject(Project project) {
        try {
            FXMLLoader loader = loadScreen("project-workspace-view.fxml");
            ProjectWorkspaceController controller = loader.getController();
            controller.configure(project, calculator, this::showHome);
            contentHost.getChildren().setAll((Parent) loader.getRoot());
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

    private void setActiveNavigation(Button activeButton) {
        homeNavButton.getStyleClass().remove("nav-button-active");
        employeesNavButton.getStyleClass().remove("nav-button-active");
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
            saveData();
            openProject(project);
        } catch (IOException exception) {
            showError("Не вдалося створити проєкт", exception);
        }
    }

    private void createWorker() {
        showWorkerDialog(null);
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

    private void saveData() {
        try {
            storageService.save(data);
        } catch (IOException exception) {
            showError("Не вдалося зберегти дані", exception);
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
