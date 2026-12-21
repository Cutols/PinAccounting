package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.service.CategoryService;
import ua.ternopil.pinaccounting.pinaccounting.service.PayrollCalculatorService;
import java.util.function.Consumer;

public class CategoriesController {
    @FXML private VBox categoryRows;
    @FXML private VBox emptyState;
    @FXML private VBox tableBody;
    private Consumer<CategoryService.CategorySummary> editAction;

    public void configure(PayrollData data, PayrollCalculatorService calculator,
                          CategoryService service, Consumer<CategoryService.CategorySummary> editAction) {
        this.editAction = editAction;
        var summaries = service.summarizeCategories(data, calculator);
        categoryRows.getChildren().clear();
        summaries.forEach(summary -> categoryRows.getChildren().add(row(summary)));
        boolean empty = summaries.isEmpty();
        emptyState.setVisible(empty);
        emptyState.setManaged(empty);
        tableBody.setVisible(!empty);
        tableBody.setManaged(!empty);
    }

    private HBox row(CategoryService.CategorySummary summary) {
        HBox row = new HBox();
        row.getStyleClass().add("data-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(88);
        row.setPrefHeight(Region.USE_COMPUTED_SIZE);
        row.setOnMouseClicked(event -> editAction.accept(summary));
        Region accent = new Region();
        accent.getStyleClass().add("row-accent");
        accent.setStyle("-fx-background-color: " + (summary.system() ? "#94A3B8" : "#7B16F5") + ";");
        VBox primary = new VBox(3);
        HBox.setHgrow(primary, Priority.ALWAYS);
        primary.setMinWidth(0);
        Label title = new Label(summary.name() + (summary.system() ? "  ·  Системна" : ""));
        title.getStyleClass().add("row-title");
        title.setWrapText(true);
        String projects = summary.projectNames().isEmpty() ? "Не використовується в проєктах"
                : "Проєкти: " + String.join(", ", summary.projectNames());
        Label subtitle = new Label(projects);
        subtitle.getStyleClass().add("row-subtitle");
        subtitle.setWrapText(true);
        primary.getChildren().addAll(title, subtitle);
        Label projectsCount = cell(Integer.toString(summary.projectCount()), 105, false);
        Label operations = cell(Integer.toString(summary.operationCount()), 105, false);
        Label amount = cell(UiFormatters.money(summary.totalAccrued()), 210, true);
        Label arrow = new Label("›");
        arrow.getStyleClass().add("row-arrow");
        arrow.setMinWidth(24);
        row.getChildren().addAll(accent, primary, projectsCount, operations, amount, arrow);
        return row;
    }

    private Label cell(String text, double width, boolean amount) {
        Label label = new Label(text);
        label.getStyleClass().add(amount ? "row-amount" : "row-count");
        label.setMinWidth(width);
        label.setPrefWidth(width);
        label.setMaxWidth(width);
        label.setAlignment(Pos.CENTER);
        return label;
    }
}
