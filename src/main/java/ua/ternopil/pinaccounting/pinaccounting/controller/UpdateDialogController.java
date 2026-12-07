package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import ua.ternopil.pinaccounting.pinaccounting.service.UpdateService;

import java.io.IOException;
import java.nio.file.Path;

public class UpdateDialogController {
    private static final String FXML_PATH = "/ua/ternopil/pinaccounting/pinaccounting/update-dialog.fxml";
    private static final String DOWNLOAD_ERROR = "Не вдалося завантажити оновлення. Перевірте підключення до інтернету";
    private static final String SAVE_ERROR = "Не вдалося зберегти зміни перед оновленням.";

    @FXML private VBox dialogCard;
    @FXML private Label versionBadge;
    @FXML private Label releaseNotes;
    @FXML private VBox progressSection;
    @FXML private ProgressBar progressBar;
    @FXML private Label progressLabel;
    @FXML private Label errorLabel;
    @FXML private Button laterButton;
    @FXML private Button updateButton;
    @FXML private Button closeButton;

    private Stage owner;
    private UpdateService updateService;
    private UpdateService.ReleaseInfo release;

    @FXML
    private void initialize() {
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
        progressSection.setVisible(false);
        progressSection.setManaged(false);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    public static void show(Stage owner, UpdateService updateService, UpdateService.ReleaseInfo release) {
        try {
            FXMLLoader loader = new FXMLLoader(UpdateDialogController.class.getResource(FXML_PATH));
            Parent content = loader.load();
            UpdateDialogController controller = loader.getController();
            controller.configure(owner, updateService, release);
            ModalWindow.showAndWait(owner, content);
        } catch (IOException | RuntimeException ignored) {
            // An update prompt must never prevent the user from working.
        }
    }

    private void configure(Stage owner, UpdateService updateService, UpdateService.ReleaseInfo release) {
        this.owner = owner;
        this.updateService = updateService;
        this.release = release;
        versionBadge.setText("v" + release.version());
        releaseNotes.setText(release.notes());
    }

    @FXML
    private void handleLater() {
        closeDialog();
    }

    @FXML
    private void handleUpdate() {
        setBusy(true);
        errorLabel.setText("");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);

        Task<Path> task = updateService.createInstallerDownloadTask(release);
        progressBar.progressProperty().bind(task.progressProperty());
        progressLabel.textProperty().bind(task.messageProperty());
        task.setOnFailed(event -> showDownloadFailure());
        task.setOnCancelled(event -> showDownloadFailure());
        task.setOnSucceeded(event -> launchInstaller(task.getValue()));

        Thread downloadThread = new Thread(task, "pinaccounting-update-download");
        downloadThread.setDaemon(true);
        downloadThread.start();
    }

    private void launchInstaller(Path downloadedExe) {
        if (!updateService.prepareForInstallerRestart()) {
            showDownloadFailure(SAVE_ERROR);
            return;
        }
        try {
            new ProcessBuilder(downloadedExe.toFile().getAbsolutePath(), "/SILENT", "/CLOSEAPPLICATIONS",
                    "/RESTARTAPPLICATIONS").start();
            closeDialog();
            Platform.runLater(owner::close);
        } catch (IOException exception) {
            showDownloadFailure(DOWNLOAD_ERROR);
        }
    }

    private void showDownloadFailure() {
        showDownloadFailure(DOWNLOAD_ERROR);
    }

    private void showDownloadFailure(String message) {
        progressBar.progressProperty().unbind();
        progressLabel.textProperty().unbind();
        progressBar.setProgress(0);
        progressLabel.setText("0%");
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
        setBusy(false);
    }

    private void setBusy(boolean busy) {
        laterButton.setDisable(busy);
        updateButton.setDisable(busy);
        closeButton.setDisable(busy);
        progressSection.setVisible(busy);
        progressSection.setManaged(busy);
    }

    private void closeDialog() {
        if (dialogCard.getScene() != null) dialogCard.getScene().getWindow().hide();
    }
}
