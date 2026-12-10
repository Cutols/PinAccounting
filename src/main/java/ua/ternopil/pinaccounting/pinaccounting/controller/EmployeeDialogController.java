package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class EmployeeDialogController {
    private static final List<PaletteColor> PALETTE = List.of(
            new PaletteColor("Фіолетовий", "#7B16F5", "#F0E4FF"),
            new PaletteColor("М'ятний", "#00B7A8", "#DDF8F3"),
            new PaletteColor("Бурштиновий", "#FFA600", "#FFF2D8"),
            new PaletteColor("Блакитний", "#2F6DFF", "#E2ECFF"),
            new PaletteColor("Кораловий", "#EF5B5B", "#FFE8E6"),
            new PaletteColor("Рожевий", "#D94F9B", "#FBE7F2"),
            new PaletteColor("Зелений", "#488A62", "#E6F4E9")
    );

    @FXML
    private VBox dialogCard;
    @FXML
    private Label dialogTitle;
    @FXML
    private TextField fullNameField;
    @FXML
    private ComboBox<String> positionComboBox;
    @FXML
    private Label initialsBadge;
    @FXML
    private HBox paletteContainer;
    @FXML
    private Label errorLabel;
    @FXML
    private Button deleteButton;
    @FXML
    private Button saveButton;

    private Worker existingWorker;
    private String selectedColor = PALETTE.getFirst().accent();
    private boolean confirmed;
    private boolean deleteRequested;

    @FXML
    private void initialize() {
        dialogCard.setMinHeight(Region.USE_PREF_SIZE);
        dialogCard.setPrefHeight(Region.USE_COMPUTED_SIZE);
        dialogCard.setMaxHeight(Region.USE_PREF_SIZE);
        dialogCard.setMaxWidth(Region.USE_PREF_SIZE);
        fullNameField.textProperty().addListener((observable, previous, current) -> {
            updateInitials();
            updateErrorState();
        });
        positionComboBox.setEditable(true);
        positionComboBox.valueProperty().addListener((observable, previous, current) -> updateErrorState());
        positionComboBox.getEditor().textProperty().addListener((observable, previous, current) -> updateErrorState());
        for (PaletteColor color : PALETTE) {
            Button swatch = new Button();
            swatch.getStyleClass().add("color-swatch");
            swatch.setAccessibleText(color.name());
            swatch.setStyle("-fx-background-color: " + color.accent() + ";");
            swatch.setOnAction(event -> selectColor(color));
            paletteContainer.getChildren().add(swatch);
        }
        selectColor(PALETTE.getFirst());
    }

    public void configure(Worker worker, List<String> existingPositions) {
        existingWorker = worker;
        positionComboBox.getItems().setAll(existingPositions);
        if (worker == null) {
            dialogTitle.setText("Додати співробітника");
            saveButton.setText("Додати співробітника");
            deleteButton.setVisible(false);
            deleteButton.setManaged(false);
            fullNameField.clear();
            positionComboBox.getEditor().clear();
            selectColor(randomColor());
        } else {
            dialogTitle.setText("Редагувати співробітника");
            saveButton.setText("Зберегти зміни");
            deleteButton.setVisible(true);
            deleteButton.setManaged(true);
            fullNameField.setText(worker.getFullName());
            positionComboBox.setValue(worker.getPosition());
            positionComboBox.getEditor().setText(worker.getPosition());
            selectColor(findColor(worker.getAccentColor()));
        }
        updateInitials();
    }

    @FXML
    private void handleSave() {
        String name = fullNameField.getText() == null ? "" : fullNameField.getText().trim();
        String position = positionComboBox.getEditor().getText() == null
                ? "" : positionComboBox.getEditor().getText().trim();
        if (name.isEmpty() || position.isEmpty()) {
            errorLabel.setText(name.isEmpty() ? "Введіть ПІБ співробітника." : "Оберіть або введіть посаду.");
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
            (name.isEmpty() ? fullNameField : positionComboBox.getEditor()).requestFocus();
            return;
        }
        confirmed = true;
        close();
    }

    @FXML
    private void handleDelete() {
        deleteRequested = true;
        close();
    }

    @FXML
    private void handleCancel() {
        close();
    }

    private void selectColor(PaletteColor color) {
        selectedColor = color.accent();
        int i = 0;
        for (var node : paletteContainer.getChildren()) {
            node.getStyleClass().remove("color-swatch-selected");
            if (PALETTE.get(i++).equals(color)) {
                node.getStyleClass().add("color-swatch-selected");
            }
        }
        initialsBadge.setStyle("-fx-background-color: " + color.pastel()
                + "; -fx-text-fill: " + color.accent() + ";");
    }

    private PaletteColor findColor(String accent) {
        return PALETTE.stream().filter(color -> color.accent().equalsIgnoreCase(accent == null ? "" : accent))
                .findFirst().orElse(PALETTE.getFirst());
    }

    private PaletteColor randomColor() {
        return PALETTE.get(ThreadLocalRandom.current().nextInt(PALETTE.size()));
    }

    private void updateInitials() {
        initialsBadge.setText(UiFormatters.initials(fullNameField.getText()));
    }

    private void updateErrorState() {
        if (errorLabel != null && errorLabel.isVisible()) {
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        }
    }

    private void close() {
        fullNameField.getScene().getWindow().hide();
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public boolean isDeleteRequested() {
        return deleteRequested;
    }

    public Worker toWorker() {
        String name = fullNameField.getText().trim();
        String position = positionComboBox.getEditor().getText().trim();
        Worker worker = existingWorker == null
                ? new Worker(name, position)
                : new Worker(existingWorker.getId(), name, position);
        worker.setAccentColor(selectedColor);
        return worker;
    }

    private record PaletteColor(String name, String accent, String pastel) {
    }
}
