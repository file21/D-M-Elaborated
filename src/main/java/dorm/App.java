package dorm;

import dorm.dao.DaoFactory;
import dorm.service.DatabaseDormService;
import dorm.ui.LoginViewDb;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
/**
 * JavaFX entry point that wires repositories into the service and opens the first screen.
 * <ul>
 * <li>Creates DatabaseDormService using DaoFactory</li>
 * <li>Starts LoginViewDb on primary Stage</li>
 * </ul>
 */


public class App extends Application {
    @Override
    public void start(Stage stage) {
        DatabaseDormService service = new DatabaseDormService(
            DaoFactory.createUserRepository(),
            DaoFactory.createStudentRepository(),
            DaoFactory.createApplicationRepository(),
            DaoFactory.createAnnouncementRepository(),
            DaoFactory.createMessageRepository()
        );
        
        LoginViewDb loginView = new LoginViewDb(service, stage);

        Scene scene = new Scene(loginView.getRoot(), 1200, 700);
        stage.setTitle("Dormitory Management System");
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
