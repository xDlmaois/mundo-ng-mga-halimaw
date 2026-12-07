import data.Database;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import service.AccountingService;
import service.AuthService;
import ui.LoginWindow;
import ui.MainWindow;

public class Main extends Application {
    private Stage stage;
    private AuthService authService;
    private AccountingService accountingService;

    @Override
    public void start(Stage primaryStage) throws Exception {
        stage = primaryStage;
        var icon = Main.class.getResource("/ui/finledger.png");
        if (icon == null) {
            throw new IllegalStateException("The application icon is missing.");
        }
        stage.getIcons().add(new Image(icon.toExternalForm()));
        Database database = new Database();
        authService = new AuthService(database);
        accountingService = new AccountingService(database);
        showLogin();
    }

    private void showLogin() {
        LoginWindow login = new LoginWindow(stage, authService, user -> showMain(user));
        stage.setTitle("GOATED");
        stage.setScene(new Scene(login.createView(), 700, 840));
        stage.setMinWidth(600);
        stage.setMinHeight(700);
        stage.show();
    }

    private void showMain(model.User user) {
        MainWindow main = new MainWindow(stage, user, accountingService, this::showLogin);
        stage.setTitle("GOATED");
        stage.setScene(new Scene(main.createView(), 1480, 820));
        stage.setMinWidth(1100);
        stage.setMinHeight(700);
        stage.centerOnScreen();
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
