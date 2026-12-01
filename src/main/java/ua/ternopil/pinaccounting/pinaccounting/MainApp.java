package ua.ternopil.pinaccounting.pinaccounting;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import ua.ternopil.pinaccounting.pinaccounting.controller.MainController;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.service.StorageService;

import java.io.IOException;

public class MainApp extends Application {
    private static final double WINDOW_WIDTH = 1080;
    private static final double WINDOW_HEIGHT = 720;

    @Override
    public void start(Stage stage) throws IOException {
        StorageService storageService = new StorageService();
        PayrollData data = storageService.load();

        FXMLLoader loader = new FXMLLoader(MainApp.class.getResource("main-view.fxml"));
        Parent root = loader.load();
        MainController controller = loader.getController();

        Scene scene = new Scene(root, WINDOW_WIDTH, WINDOW_HEIGHT);
        var stylesheet = MainApp.class.getResource("styles.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }
        stage.setTitle("Облік зарплати");
        stage.setResizable(false);
        stage.setMaximized(false);
        stage.setFullScreen(false);
        stage.setScene(scene);
        stage.setWidth(WINDOW_WIDTH);
        stage.setHeight(WINDOW_HEIGHT);
        stage.setMinWidth(WINDOW_WIDTH);
        stage.setMaxWidth(WINDOW_WIDTH);
        stage.setMinHeight(WINDOW_HEIGHT);
        stage.setMaxHeight(WINDOW_HEIGHT);
        stage.centerOnScreen();
        controller.configure(stage, data, storageService);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
