package ua.ternopil.pinaccounting.pinaccounting;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;
import ua.ternopil.pinaccounting.pinaccounting.controller.MainController;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.service.StorageService;
import ua.ternopil.pinaccounting.pinaccounting.service.UpdateService;
import ua.ternopil.pinaccounting.pinaccounting.ui.ZoomPane;

import java.io.IOException;

public class MainApp extends Application {
    private static final double WINDOW_WIDTH = 1280;
    private static final double WINDOW_HEIGHT = 800;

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
        stage.setScene(scene);
        Rectangle2D visualBounds = Screen.getPrimary().getVisualBounds();
        double availableWidth = Math.max(640, visualBounds.getWidth() - 40);
        double availableHeight = Math.max(480, visualBounds.getHeight() - 40);
        stage.setMinWidth(Math.min(960, availableWidth));
        stage.setMinHeight(Math.min(600, availableHeight));
        stage.setWidth(Math.min(WINDOW_WIDTH, availableWidth));
        stage.setHeight(Math.min(WINDOW_HEIGHT, availableHeight));
        stage.centerOnScreen();
        stage.setFullScreen(false);
        stage.setMaximized(true);
        stage.maximizedProperty().addListener((observable, wasMaximized, isMaximized) -> {
            if (!isMaximized) Platform.runLater(() -> fitRestoredWindow(stage));
        });
        UpdateService updateService = new UpdateService(controller::prepareForUpdaterRestart);
        controller.configure(stage, data, storageService, updateService);
        stage.show();
        updateService.checkForUpdatesAsync(stage);
    }

    public static void main(String[] args) {
        launch(args);
    }

    private void fitRestoredWindow(Stage stage) {
        Rectangle2D currentBounds = new Rectangle2D(stage.getX(), stage.getY(),
                Math.max(1, stage.getWidth()), Math.max(1, stage.getHeight()));
        var screens = Screen.getScreensForRectangle(currentBounds);
        Rectangle2D visualBounds = (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();
        double maxWidth = Math.max(stage.getMinWidth(), visualBounds.getWidth() - 40);
        double maxHeight = Math.max(stage.getMinHeight(), visualBounds.getHeight() - 40);
        double width = Math.min(stage.getWidth(), maxWidth);
        double height = Math.min(stage.getHeight(), maxHeight);
        stage.setWidth(width);
        stage.setHeight(height);
        double x = Math.max(visualBounds.getMinX() + 20,
                Math.min(stage.getX(), visualBounds.getMaxX() - width - 20));
        double y = Math.max(visualBounds.getMinY() + 20,
                Math.min(stage.getY(), visualBounds.getMaxY() - height - 20));
        stage.setX(x);
        stage.setY(y);
    }
}
