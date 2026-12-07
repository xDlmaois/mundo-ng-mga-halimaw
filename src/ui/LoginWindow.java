package ui;

import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import model.User;
import service.AuthService;

public final class LoginWindow {
    private final Stage stage;
    private final AuthService auth;
    private final Consumer<User> onLogin;

    public LoginWindow(Stage stage, AuthService auth, Consumer<User> onLogin) {
        this.stage = stage;
        this.auth = auth;
        this.onLogin = onLogin;
    }

    public BorderPane createView() {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("app-root");
        Ui.applyTheme(root);
        VBox brand = new VBox(10);
        brand.getStyleClass().add("login-brand");
        brand.setPadding(new Insets(36, 40, 42, 40));
        brand.setPrefHeight(220);
        Label title = new Label("GOATED Accounting System");
        title.getStyleClass().add("login-brand-title");
        Label subtitle = new Label("Enterprise Ledger & Financial Management");
        subtitle.getStyleClass().add("login-brand-subtitle");
        brand.getChildren().addAll(title, subtitle);
        root.setTop(brand);

        TabPane modes = new TabPane();
        modes.getStyleClass().add("auth-tabs");
        modes.getTabs().addAll(loginTab(), signupTab());
        modes.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        modes.setPrefHeight(470);
        VBox card = Ui.card(modes);
        card.getStyleClass().add("login-card");
        card.setMaxWidth(640);
        VBox centered = new VBox(card);
        centered.setAlignment(Pos.CENTER);
        centered.setPadding(new Insets(30, 38, 38, 38));
        root.setCenter(centered);
        stage.setResizable(true);
        return root;
    }

    private Tab loginTab() {
        Tab tab = new Tab("Login");
        VBox form = new VBox(12);
        form.getStyleClass().add("auth-form");
        TextField username = Ui.field("Username");
        PasswordField password = new PasswordField();
        password.setPromptText("Password");
        password.setPrefHeight(42);
        password.getStyleClass().add("app-field");
        TextField visiblePassword = Ui.field("Password");
        visiblePassword.textProperty().bindBidirectional(password.textProperty());
        password.setMaxWidth(Double.MAX_VALUE);
        visiblePassword.setMaxWidth(Double.MAX_VALUE);
        CheckBox showPassword = new CheckBox("Show password");
        showPassword.getStyleClass().add("show-password");
        password.visibleProperty().bind(showPassword.selectedProperty().not());
        password.managedProperty().bind(password.visibleProperty());
        visiblePassword.visibleProperty().bind(showPassword.selectedProperty());
        visiblePassword.managedProperty().bind(visiblePassword.visibleProperty());
        StackPane passwordInput = new StackPane(password, visiblePassword);
        passwordInput.setMaxWidth(Double.MAX_VALUE);
        Label error = Ui.errorLabel();
        Button submit = Ui.primary("Sign In");
        submit.setMaxWidth(Double.MAX_VALUE);
        submit.getStyleClass().add("login-submit");
        submit.setOnAction(event -> {
            char[] chars = password.getText().toCharArray();
            try {
                User user = auth.login(username.getText(), chars);
                if (user == null) {
                    error.setText("Incorrect username or password.");
                    return;
                }
                error.setText(" ");
                onLogin.accept(user);
            } catch (Exception exception) {
                error.setText(exception.getMessage());
            } finally {
                java.util.Arrays.fill(chars, '\0');
                password.clear();
            }
        });
        Ui.fieldLabel(form, "USERNAME", username);
        Ui.fieldLabel(form, "PASSWORD", passwordInput);
        form.getChildren().addAll(showPassword, error, submit);
        tab.setContent(form);
        return tab;
    }

    private Tab signupTab() {
        Tab tab = new Tab("Sign Up");
        VBox form = new VBox(10);
        form.getStyleClass().add("auth-form");
        TextField fullName = Ui.field("Full name");
        TextField username = Ui.field("Username");
        PasswordField password = new PasswordField();
        password.setPromptText("At least 8 characters");
        password.setPrefHeight(42);
        password.getStyleClass().add("app-field");
        PasswordField confirmation = new PasswordField();
        confirmation.setPromptText("Confirm password");
        confirmation.setPrefHeight(42);
        confirmation.getStyleClass().add("app-field");
        Label error = Ui.errorLabel();
        Button submit = Ui.primary("Create Account");
        submit.setMaxWidth(Double.MAX_VALUE);
        submit.setOnAction(event -> {
            char[] chars = password.getText().toCharArray();
            char[] confirm = confirmation.getText().toCharArray();
            try {
                User user = auth.register(fullName.getText(), username.getText(), chars, confirm);
                onLogin.accept(user);
            } catch (Exception exception) {
                error.setText(exception.getMessage() == null
                        ? "Account could not be created." : exception.getMessage());
            } finally {
                java.util.Arrays.fill(chars, '\0');
                java.util.Arrays.fill(confirm, '\0');
                password.clear();
                confirmation.clear();
            }
        });
        Ui.fieldLabel(form, "FULL NAME", fullName);
        Ui.fieldLabel(form, "USERNAME", username);
        Ui.fieldLabel(form, "PASSWORD", password);
        Ui.fieldLabel(form, "CONFIRM PASSWORD", confirmation);
        form.getChildren().addAll(error, submit);
        tab.setContent(form);
        return tab;
    }
}
