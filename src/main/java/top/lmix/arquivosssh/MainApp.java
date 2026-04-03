package top.lmix.arquivosssh;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Stage;
import top.lmix.arquivosssh.controller.ConnectionManagerController;
import top.lmix.arquivosssh.controller.RemoteEditorController;
import top.lmix.arquivosssh.controller.SftpBrowserController;
import top.lmix.arquivosssh.model.AppInfo;
import top.lmix.arquivosssh.model.ConnectionProfile;
import top.lmix.arquivosssh.service.AppSettingsStore;
import top.lmix.arquivosssh.service.ConnectionStore;
import top.lmix.arquivosssh.service.DatabaseManager;
import top.lmix.arquivosssh.service.SnippetStore;
import top.lmix.arquivosssh.service.SshSftpService;
import top.lmix.arquivosssh.util.DialogUtils;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

public class MainApp extends Application {

    private final DatabaseManager databaseManager = new DatabaseManager();
    private final ConnectionStore connectionStore = new ConnectionStore(databaseManager);
    private final AppSettingsStore settingsStore = new AppSettingsStore(databaseManager);
    private final SnippetStore snippetStore = new SnippetStore(databaseManager);
    private final ExecutorService executor = Executors.newCachedThreadPool(runnable -> {
        Thread worker = new Thread(runnable, "arquivosssh-worker");
        worker.setDaemon(true);
        return worker;
    });
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2, runnable -> {
        Thread worker = new Thread(runnable, "arquivosssh-scheduler");
        worker.setDaemon(true);
        return worker;
    });

    private Stage primaryStage;
    private SshSftpService activeSftpService;
    private SftpBrowserController activeBrowserController;
    private String baseStylesheet;
    private String lightStylesheet;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        this.primaryStage.setMinWidth(1040);
        this.primaryStage.setMinHeight(720);
        try {
            initializeInfrastructure();
            showConnectionManager();
        } catch (Exception exception) {
            DialogUtils.showError("Erro ao iniciar aplicacao", exception);
            Platform.exit();
        }
    }

    public void showConnectionManager() {
        disposeBrowserController();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/top/lmix/arquivosssh/connection-manager-view.fxml"));
            Parent root = loader.load();
            ConnectionManagerController controller = loader.getController();
            controller.init(this, connectionStore);
            setScene(root, AppInfo.APP_NAME + " - Gerenciador de Conexoes", 1100, 760);
            activeSftpService = null;
        } catch (IOException exception) {
            throw new IllegalStateException("Nao foi possivel carregar a tela inicial.", exception);
        }
    }

    public void showSftpBrowser(ConnectionProfile profile, SshSftpService sftpService) {
        disposeBrowserController();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/top/lmix/arquivosssh/sftp-browser-view.fxml"));
            Parent root = loader.load();
            SftpBrowserController controller = loader.getController();
            controller.init(this, profile, sftpService);
            activeSftpService = sftpService;
            activeBrowserController = controller;
            setScene(root, AppInfo.APP_NAME + " - " + profile.shortLabel(), 1440, 920);
        } catch (IOException exception) {
            sftpService.disconnect();
            DialogUtils.showError("Erro de interface", exception);
        }
    }

    public void openRemoteEditor(SshSftpService sftpService, String remoteFilePath, Path tempFile, Runnable onAfterSave) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/top/lmix/arquivosssh/remote-editor-view.fxml"));
            Parent root = loader.load();
            Stage stage = new Stage();
            stage.initOwner(primaryStage);
            stage.initModality(Modality.NONE);
            stage.setTitle("Editor remoto - " + remoteFilePath);
            Scene scene = new Scene(root, 1080, 760);
            applyStyles(scene);
            stage.setScene(scene);
            RemoteEditorController controller = loader.getController();
            controller.init(this, stage, sftpService, remoteFilePath, tempFile, onAfterSave);
            stage.show();
        } catch (IOException exception) {
            DialogUtils.showError("Erro ao abrir editor", exception);
        }
    }

    public void showAboutDialog() {
        DialogUtils.showInfo("Sobre", AppInfo.aboutText());
    }

    public void exitApplication() {
        Platform.exit();
    }

    public Stage getPrimaryStage() {
        return primaryStage;
    }

    public ExecutorService getExecutor() {
        return executor;
    }

    public ScheduledExecutorService getScheduler() {
        return scheduler;
    }

    public AppSettingsStore getSettingsStore() {
        return settingsStore;
    }

    public SnippetStore getSnippetStore() {
        return snippetStore;
    }

    private void setScene(Parent root, String title, double width, double height) {
        Scene scene = new Scene(root, width, height);
        applyStyles(scene);
        primaryStage.setTitle(title);
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    private void initializeInfrastructure() {
        databaseManager.initialize();
        snippetStore.ensureDefaults();
        baseStylesheet = stylesheet("/top/lmix/arquivosssh/app-base.css");
        lightStylesheet = stylesheet("/top/lmix/arquivosssh/theme-light.css");
    }

    private void applyStyles(Scene scene) {
        scene.getStylesheets().setAll(baseStylesheet, lightStylesheet);
    }

    private String stylesheet(String resourcePath) {
        return getClass().getResource(resourcePath).toExternalForm();
    }

    private void disposeBrowserController() {
        if (activeBrowserController != null) {
            activeBrowserController.dispose();
            activeBrowserController = null;
        }
    }

    @Override
    public void stop() {
        disposeBrowserController();
        if (activeSftpService != null) {
            activeSftpService.disconnect();
        }
        scheduler.shutdownNow();
        executor.shutdownNow();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
