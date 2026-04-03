package top.lmix.arquivosssh.controller;

import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import top.lmix.arquivosssh.MainApp;
import top.lmix.arquivosssh.model.AuthType;
import top.lmix.arquivosssh.model.ConnectionProfile;
import top.lmix.arquivosssh.service.ConnectionStore;
import top.lmix.arquivosssh.service.SshSftpService;
import top.lmix.arquivosssh.util.DialogUtils;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class ConnectionManagerController {

    @FXML
    private ListView<ConnectionProfile> connectionsListView;

    @FXML
    private TextField hostField;

    @FXML
    private Spinner<Integer> portSpinner;

    @FXML
    private TextField usernameField;

    @FXML
    private ComboBox<AuthType> authTypeComboBox;

    @FXML
    private Label secretLabel;

    @FXML
    private PasswordField secretField;

    @FXML
    private Label privateKeyLabel;

    @FXML
    private HBox privateKeyBox;

    @FXML
    private TextField privateKeyPathField;

    @FXML
    private Button browseKeyButton;

    @FXML
    private Button newConnectionButton;

    @FXML
    private Button saveButton;

    @FXML
    private Button connectButton;

    @FXML
    private Button deleteButton;

    @FXML
    private Label statusLabel;

    private MainApp app;
    private ConnectionStore connectionStore;
    private String editingProfileId;

    @FXML
    private void initialize() {
        portSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 65535, 22));
        portSpinner.setEditable(true);
        authTypeComboBox.setItems(FXCollections.observableArrayList(AuthType.values()));
        authTypeComboBox.getSelectionModel().select(AuthType.PASSWORD);
        authTypeComboBox.valueProperty().addListener((observable, oldValue, newValue) -> updateAuthControls());
        configureConnectionsList();

        connectionsListView.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null) {
                populateForm(newValue);
            }
        });

        updateAuthControls();
    }

    public void init(MainApp app, ConnectionStore connectionStore) {
        this.app = app;
        this.connectionStore = connectionStore;
        loadProfiles();
        if (connectionsListView.getItems().isEmpty()) {
            beginNewProfile();
        } else {
            connectionsListView.getSelectionModel().selectFirst();
        }
        statusLabel.setText("Dados persistidos em SQLite: " + connectionStore.getStorageFile());
    }

    @FXML
    private void handleNewConnection() {
        beginNewProfile();
    }

    @FXML
    private void handleSaveConnection() {
        try {
            ConnectionProfile profile = buildProfile(System.currentTimeMillis());
            connectionStore.upsert(profile);
            loadProfiles();
            selectProfile(profile.getId());
            statusLabel.setText("Conexao salva com sucesso no SQLite.");
        } catch (Exception exception) {
            DialogUtils.showError("Erro ao salvar conexao", exception);
        }
    }

    @FXML
    private void handleConnect() {
        ConnectionProfile profile;
        try {
            profile = buildProfile(System.currentTimeMillis());
        } catch (Exception exception) {
            DialogUtils.showError("Dados invalidos", exception);
            return;
        }
        connectToProfile(profile);
    }

    @FXML
    private void handleDeleteConnection() {
        ConnectionProfile selected = connectionsListView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            DialogUtils.showInfo("Excluir conexao", "Selecione uma conexao salva para excluir.");
            return;
        }
        deleteProfile(selected);
    }

    @FXML
    private void handleBrowsePrivateKey() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Selecionar chave privada SSH");
        Path currentPath = safePath(privateKeyPathField.getText());
        if (currentPath != null && currentPath.getParent() != null && Files.exists(currentPath.getParent())) {
            chooser.setInitialDirectory(currentPath.getParent().toFile());
        }
        var selectedFile = chooser.showOpenDialog(app.getPrimaryStage());
        if (selectedFile != null) {
            privateKeyPathField.setText(selectedFile.getAbsolutePath());
        }
    }

    @FXML
    private void handleMenuNewConnection() {
        beginNewProfile();
    }

    @FXML
    private void handleMenuConnectSelected() {
        ConnectionProfile selected = connectionsListView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            handleConnect();
            return;
        }
        connectToProfile(selected);
    }

    @FXML
    private void handleMenuAbout() {
        app.showAboutDialog();
    }

    @FXML
    private void handleMenuExit() {
        app.exitApplication();
    }

    private void configureConnectionsList() {
        connectionsListView.setCellFactory(listView -> new ListCell<>() {
            private final HBox root = new HBox(12);
            private final Label iconLabel = new Label();
            private final VBox textBox = new VBox(2);
            private final Label titleLabel = new Label();
            private final Label subtitleLabel = new Label();

            {
                root.getStyleClass().add("connection-cell");
                iconLabel.getStyleClass().add("connection-icon");
                titleLabel.getStyleClass().add("connection-title");
                subtitleLabel.getStyleClass().add("connection-meta");
                textBox.getChildren().addAll(titleLabel, subtitleLabel);
                HBox.setHgrow(textBox, Priority.ALWAYS);
                root.getChildren().addAll(iconLabel, textBox);
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                setOnMousePressed(event -> {
                    if (!isEmpty() && getItem() != null) {
                        getListView().getSelectionModel().select(getItem());
                    }
                });
            }

            @Override
            protected void updateItem(ConnectionProfile item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setContextMenu(null);
                    return;
                }

                iconLabel.setText(item.getAuthType() == AuthType.PRIVATE_KEY ? "🔑" : "🔐");
                titleLabel.setText(item.shortLabel());
                subtitleLabel.setText(item.getAuthType().getLabel());
                setGraphic(root);
                setContextMenu(buildConnectionContextMenu(item));
            }
        });
    }

    private ContextMenu buildConnectionContextMenu(ConnectionProfile profile) {
        var editItem = new javafx.scene.control.MenuItem("Editar");
        editItem.setOnAction(event -> {
            connectionsListView.getSelectionModel().select(profile);
            populateForm(profile);
            statusLabel.setText("Edicao pronta para: " + profile.shortLabel());
        });

        var connectItem = new javafx.scene.control.MenuItem("Conectar");
        connectItem.setOnAction(event -> connectToProfile(profile));

        var deleteItem = new javafx.scene.control.MenuItem("Excluir");
        deleteItem.setOnAction(event -> deleteProfile(profile));

        return new ContextMenu(editItem, connectItem, deleteItem);
    }

    private void connectToProfile(ConnectionProfile profile) {
        setBusy(true, "Conectando a " + profile.shortLabel() + "...");
        SshSftpService sftpService = new SshSftpService();
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                sftpService.connect(profile);
                return null;
            }
        };

        task.setOnSucceeded(event -> {
            connectionStore.upsert(profile);
            setBusy(false, "Conexao estabelecida com sucesso.");
            app.showSftpBrowser(profile, sftpService);
        });
        task.setOnFailed(event -> {
            sftpService.disconnect();
            setBusy(false, "Falha na conexao.");
            DialogUtils.showError("Erro ao conectar", task.getException());
        });

        app.getExecutor().submit(task);
    }

    private void deleteProfile(ConnectionProfile profile) {
        boolean confirmed = DialogUtils.confirm(
                "Excluir conexao",
                "Deseja realmente remover a conexao " + profile.shortLabel() + "?"
        );
        if (!confirmed) {
            return;
        }

        connectionStore.delete(profile.getId());
        loadProfiles();
        if (connectionsListView.getItems().isEmpty()) {
            beginNewProfile();
        } else {
            connectionsListView.getSelectionModel().selectFirst();
        }
        statusLabel.setText("Conexao removida do SQLite.");
    }

    private void loadProfiles() {
        try {
            List<ConnectionProfile> profiles = connectionStore.loadProfiles();
            connectionsListView.getItems().setAll(profiles);
        } catch (Exception exception) {
            DialogUtils.showError("Erro ao carregar perfis", exception);
        }
    }

    private void beginNewProfile() {
        connectionsListView.getSelectionModel().clearSelection();
        editingProfileId = UUID.randomUUID().toString();
        hostField.clear();
        portSpinner.getValueFactory().setValue(22);
        usernameField.clear();
        authTypeComboBox.getSelectionModel().select(AuthType.PASSWORD);
        secretField.clear();
        privateKeyPathField.clear();
        updateAuthControls();
        statusLabel.setText("Preencha os dados para criar uma nova conexao.");
    }

    private void populateForm(ConnectionProfile profile) {
        editingProfileId = profile.getId();
        hostField.setText(profile.getHost());
        portSpinner.getValueFactory().setValue(profile.getPort());
        usernameField.setText(profile.getUsername());
        authTypeComboBox.getSelectionModel().select(profile.getAuthType());
        secretField.setText(profile.getSecret());
        privateKeyPathField.setText(profile.getPrivateKeyPath());
        updateAuthControls();
        statusLabel.setText("Perfil carregado: " + profile.displayName());
    }

    private ConnectionProfile buildProfile(long lastUsedEpochMillis) {
        String host = trim(hostField.getText());
        String username = trim(usernameField.getText());
        AuthType authType = Objects.requireNonNullElse(authTypeComboBox.getValue(), AuthType.PASSWORD);
        String secret = secretField.getText() == null ? "" : secretField.getText();
        String privateKeyPath = trim(privateKeyPathField.getText());

        if (host.isBlank()) {
            throw new IllegalArgumentException("O host nao pode ficar em branco.");
        }
        if (username.isBlank()) {
            throw new IllegalArgumentException("O usuario nao pode ficar em branco.");
        }
        if (authType == AuthType.PASSWORD && secret.isBlank()) {
            throw new IllegalArgumentException("Informe a senha para autenticacao por senha.");
        }
        if (authType == AuthType.PRIVATE_KEY) {
            if (privateKeyPath.isBlank()) {
                throw new IllegalArgumentException("Informe o caminho da chave privada SSH.");
            }
            validateKeyPath(privateKeyPath);
        }

        Integer portValue = portSpinner.getValue();
        int port = portValue == null ? 22 : portValue;
        return new ConnectionProfile(
                editingProfileId == null ? UUID.randomUUID().toString() : editingProfileId,
                host,
                port,
                username,
                authType,
                secret,
                privateKeyPath,
                lastUsedEpochMillis
        );
    }

    private void validateKeyPath(String privateKeyPath) {
        try {
            Path keyPath = Path.of(privateKeyPath);
            if (!Files.exists(keyPath) || Files.isDirectory(keyPath)) {
                throw new IllegalArgumentException("A chave privada informada nao existe ou nao e um arquivo.");
            }
        } catch (InvalidPathException exception) {
            throw new IllegalArgumentException("Caminho da chave privada invalido.", exception);
        }
    }

    private void selectProfile(String profileId) {
        for (ConnectionProfile profile : connectionsListView.getItems()) {
            if (profile.getId().equals(profileId)) {
                connectionsListView.getSelectionModel().select(profile);
                connectionsListView.scrollTo(profile);
                return;
            }
        }
    }

    private void updateAuthControls() {
        boolean usingPrivateKey = authTypeComboBox.getValue() == AuthType.PRIVATE_KEY;
        secretLabel.setText(usingPrivateKey ? "Passphrase" : "Senha");
        secretField.setPromptText(usingPrivateKey ? "Opcional" : "Senha em texto claro");
        privateKeyLabel.setVisible(usingPrivateKey);
        privateKeyLabel.setManaged(usingPrivateKey);
        privateKeyBox.setVisible(usingPrivateKey);
        privateKeyBox.setManaged(usingPrivateKey);
        browseKeyButton.setDisable(!usingPrivateKey);
    }

    private void setBusy(boolean busy, String message) {
        newConnectionButton.setDisable(busy);
        saveButton.setDisable(busy);
        connectButton.setDisable(busy);
        deleteButton.setDisable(busy);
        connectionsListView.setDisable(busy);
        hostField.setDisable(busy);
        portSpinner.setDisable(busy);
        usernameField.setDisable(busy);
        authTypeComboBox.setDisable(busy);
        secretField.setDisable(busy);
        privateKeyPathField.setDisable(busy);
        browseKeyButton.setDisable(busy || authTypeComboBox.getValue() != AuthType.PRIVATE_KEY);
        statusLabel.setText(message);
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private Path safePath(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Path.of(text);
        } catch (InvalidPathException exception) {
            return null;
        }
    }
}
