package ua.ternopil.pinaccounting.pinaccounting;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import ua.ternopil.pinaccounting.pinaccounting.controller.MainController;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.service.StorageService;
import ua.ternopil.pinaccounting.pinaccounting.service.UpdateService;
import ua.ternopil.pinaccounting.pinaccounting.ui.ZoomPane;

import java.io.IOException;

public class MainApp extends Application {
    private static final double WINDOW_WIDTH = 1280;
    private static final double WINDOW_HEIGHT = 820;

    @Override
    public void start(Stage stage) throws IOException {
        StorageService storageService = new StorageService();
        PayrollData data = storageService.load();

        FXMLLoader loader = new FXMLLoader(MainApp.class.getResource("main-view.fxml"));
        Parent root = loader.load();
        MainController controller = loader.getController();

        ZoomPane zoomPane = new ZoomPane((Region) root);
        Scene scene = new Scene(zoomPane, WINDOW_WIDTH, WINDOW_HEIGHT);
        var stylesheet = MainApp.class.getResource("styles.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }
        stage.setTitle("PinAccounting");
        var appIcon = MainApp.class.getResource("/icon.png");
        if (appIcon != null) {
            stage.getIcons().add(new Image(appIcon.toExternalForm()));
        }
        stage.setResizable(true);
        stage.setMaximized(true);
        stage.setFullScreen(false);
        stage.setScene(scene);
        stage.setMinWidth(880);
        stage.setMinHeight(620);
        controller.configure(stage, data, storageService);
        stage.show();
        UpdateService updateService = new UpdateService(controller::prepareForUpdaterRestart);
        updateService.checkForUpdatesAsync(stage);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
