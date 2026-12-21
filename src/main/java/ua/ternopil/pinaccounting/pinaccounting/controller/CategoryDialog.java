package ua.ternopil.pinaccounting.pinaccounting.controller;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.service.CategoryService;

final class CategoryDialog {
    enum Action { CANCEL, SAVE, DELETE }
    record Result(Action action, String name) {}

    static Result edit(Stage owner, PayrollData data, CategoryService service,
                       CategoryService.CategorySummary summary) {
        VBox card = card(590);
        card.getChildren().add(title(summary.system() ? "Категорія" : "Редагувати категорію"));
        TextField name = new TextField(summary.name());
        name.getStyleClass().add("form-field");
        name.setEditable(!summary.system());
        card.getChildren().addAll(label("Назва категорії", "form-label"), name);
        if (summary.system()) {
            card.getChildren().add(wrapped("Системна категорія для перенесених операцій. Її не можна видалити або перейменувати."));
        }
        card.getChildren().add(label("Застосування у проєктах", "form-label"));
        VBox usages = new VBox(8);
        for (var usage : summary.projectUsages()) {
            Label entry = wrapped(usage.project().getName() + " · Операцій: " + usage.operationCount()
                    + " · Видано: " + usage.assignedOperationCount());
            usages.getChildren().add(entry);
        }
        if (usages.getChildren().isEmpty()) usages.getChildren().add(wrapped("Не використовується в проєктах"));
        ScrollPane scroll = new ScrollPane(usages);
        scroll.setFitToWidth(true);
        scroll.setMaxHeight(150);
        scroll.getStyleClass().add("table-scroll");
        scroll.setPrefViewportHeight(Math.min(135, Math.max(32, summary.projectUsages().size() * 38)));
        card.getChildren().add(scroll);
        Label error = wrapped("");
        error.setStyle("-fx-text-fill: #B42318;");
        error.setManaged(false);
        error.setVisible(false);
        card.getChildren().add(error);
        Result[] result = {new Result(Action.CANCEL, summary.name())};
        HBox actions = actions();
        Button delete = button("Видалити", "danger-solid-button");
        SVGPath trash = new SVGPath();
        trash.setContent("M6 7h12v2H6z M9 4h6v2H9z M8 10h8l-1 10H9z");
        trash.setStyle("-fx-fill: white;");
        delete.setGraphic(trash);
        delete.setOnAction(e -> { result[0] = new Result(Action.DELETE, summary.name()); close(card); });
        if (!summary.system()) actions.getChildren().add(delete);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        actions.getChildren().add(spacer);
        Button cancel = button("Скасувати", "outline-button");
        cancel.setOnAction(e -> close(card));
        actions.getChildren().add(cancel);
        if (!summary.system()) {
            Button save = button("Зберегти", "primary-button");
            save.setOnAction(e -> {
                String message = service.validateRename(data, summary.name(), name.getText());
                if (message != null) {
                    error.setText(message);
                    error.setManaged(true);
                    error.setVisible(true);
                    return;
                }
                result[0] = new Result(Action.SAVE, name.getText().trim());
                close(card);
            });
            actions.getChildren().add(save);
        }
        card.getChildren().add(actions);
        ModalWindow.showAndWait(owner, card);
        return result[0];
    }

    static boolean confirmDelete(Stage owner, CategoryService.CategorySummary summary) {
        VBox card = card(610);
        boolean assigned = summary.assignedOperationCount() > 0;
        card.getChildren().add(title(assigned ? "Категорія вже використовується в роботах" : "Видалення категорії"));
        String projects = String.join(", ", summary.projectNames());
        if (assigned) {
            Label warning = wrapped("Операції з категорії «" + summary.name() + "» уже видані працівникам. "
                    + "Проєктів: " + summary.projectCount() + " (" + projects + "), операцій: "
                    + summary.operationCount() + " (із них видано працівникам: "
                    + summary.assignedOperationCount() + ", зачеплено працівників: "
                    + summary.affectedWorkersCount() + ").");
            warning.setStyle("-fx-background-color: #FEF3C7; -fx-border-color: #F59E0B; "
                    + "-fx-text-fill: #92400E; -fx-background-radius: 8; -fx-border-radius: 8; -fx-padding: 14;");
            card.getChildren().addAll(warning, wrapped("Жодна операція чи зарплата не буде втрачена. "
                    + "Після підтвердження всі операції цієї категорії буде автоматично перенесено в категорію «Без категорії», "
                    + "а всі кількості та нарахування залишаться без змін."));
        } else if (summary.operationCount() > 0) {
            card.getChildren().add(wrapped("У категорії «" + summary.name() + "» є " + summary.operationCount()
                    + " операцій у " + summary.projectCount() + " проєктах (" + projects + "). "
                    + "Усі вони будуть автоматично перенесені в категорію «Без категорії». Продовжити?"));
        } else {
            card.getChildren().add(wrapped("Видалити категорію «" + summary.name() + "»?"));
        }
        boolean[] confirmed = {false};
        HBox actions = actions();
        actions.setAlignment(Pos.CENTER_RIGHT);
        Button cancel = button("Скасувати", "outline-button");
        cancel.setOnAction(e -> close(card));
        Button delete = button(assigned ? "Перенести в «Без категорії» та видалити" : "Видалити", "danger-solid-button");
        delete.setOnAction(e -> { confirmed[0] = true; close(card); });
        actions.getChildren().addAll(cancel, delete);
        card.getChildren().add(actions);
        ModalWindow.showAndWait(owner, card);
        return confirmed[0];
    }

    private static VBox card(double width) {
        VBox card = new VBox(16);
        card.getStyleClass().add("modal-card");
        card.setPrefWidth(width);
        card.setMaxWidth(Region.USE_PREF_SIZE);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        return card;
    }
    private static Label title(String text) { return label(text, "modal-title"); }
    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }
    private static Label wrapped(String text) {
        Label label = label(text, "unsaved-message");
        label.setWrapText(true);
        return label;
    }
    private static Button button(String text, String style) {
        Button button = new Button(text);
        button.getStyleClass().add(style);
        return button;
    }
    private static HBox actions() {
        HBox box = new HBox(10);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("modal-actions");
        return box;
    }
    private static void close(VBox card) { card.getScene().getWindow().hide(); }
}
