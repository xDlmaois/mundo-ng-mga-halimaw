package ui;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.beans.property.SimpleStringProperty;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.Function;

final class Ui {
    private Ui() {
    }

    static void applyTheme(Parent root) {
        var stylesheet = Ui.class.getResource("/ui/accounting.css");
        if (stylesheet == null) {
            throw new IllegalStateException("The accounting UI stylesheet is missing.");
        }
        root.getStylesheets().add(stylesheet.toExternalForm());
    }

    static VBox card(Node... content) {
        VBox card = new VBox(14, content);
        card.setPadding(new Insets(22));
        card.getStyleClass().add("app-card");
        return card;
    }

    static Label heading(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("section-heading");
        return label;
    }

    static Button primary(String text) {
        Button button = new Button(text);
        button.getStyleClass().addAll("action-button", "primary-button");
        return button;
    }

    static Button secondary(String text) {
        Button button = new Button(text);
        button.getStyleClass().addAll("action-button", "secondary-button");
        return button;
    }

    static Button danger(String text) {
        Button button = new Button(text);
        button.getStyleClass().addAll("action-button", "danger-button");
        return button;
    }

    static TextField field(String prompt) {
        TextField field = new TextField();
        field.setPromptText(prompt);
        field.setPrefHeight(36);
        field.getStyleClass().add("app-field");
        return field;
    }

    static <T> TableColumn<T, String> column(String title, double width, Function<T, String> value) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell ->
                new SimpleStringProperty(value.apply(cell.getValue())));
        return column;
    }

    static <T> TableView<T> table() {
        TableView<T> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getStyleClass().add("app-table");
        table.setPlaceholder(new Label("No records to display."));
        return table;
    }

    static String money(long cents) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(BigDecimal.valueOf(cents, 2));
    }

    static long cents(String input) {
        try {
            BigDecimal amount = new BigDecimal(input.trim().replace(",", ""));
            return amount.setScale(2, RoundingMode.UNNECESSARY)
                    .movePointRight(2).longValueExact();
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Enter a valid amount, for example 10,000.00.");
        }
    }

    static Label errorLabel() {
        Label label = new Label(" ");
        label.getStyleClass().add("error-label");
        label.setWrapText(true);
        return label;
    }

    static void fieldLabel(VBox box, String text, Node field) {
        Label label = new Label(text);
        label.getStyleClass().add("field-label");
        box.getChildren().addAll(label, field);
    }

}
