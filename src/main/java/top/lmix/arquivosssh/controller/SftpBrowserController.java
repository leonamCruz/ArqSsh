package top.lmix.arquivosssh.controller;

import com.techsenger.jeditermfx.ui.JediTermFxWidget;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import top.lmix.arquivosssh.MainApp;
import top.lmix.arquivosssh.model.CommandSnippet;
import top.lmix.arquivosssh.model.ConnectionProfile;
import top.lmix.arquivosssh.model.FileItem;
import top.lmix.arquivosssh.model.ServerMetrics;
import top.lmix.arquivosssh.service.JschTtyConnector;
import top.lmix.arquivosssh.service.LightTerminalSettingsProvider;
import top.lmix.arquivosssh.service.SshSftpService;
import top.lmix.arquivosssh.util.DialogUtils;
import top.lmix.arquivosssh.util.SnippetEditorDialog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Stream;

public class SftpBrowserController {

    private static final String LOCAL_DRAG_PREFIX = "LOCAL|";
    private static final String REMOTE_DRAG_PREFIX = "REMOTE|";
    private static final String SNIPPET_DRAG_PREFIX = "SNIPPET|";
    private static final Comparator<FileItem> FILE_ORDER = Comparator
            .comparing(FileItem::isDirectory)
            .reversed()
            .thenComparing(FileItem::getName, String.CASE_INSENSITIVE_ORDER);
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final int DEFAULT_METRICS_REFRESH_SECONDS = 5;
    private static final int MIN_METRICS_REFRESH_SECONDS = 1;
    private static final int MAX_METRICS_REFRESH_SECONDS = 3600;

    @FXML
    private Label connectionLabel;

    @FXML
    private Label cpuLabel;

    @FXML
    private Label memoryLabel;

    @FXML
    private Label diskLabel;

    @FXML
    private ProgressBar cpuProgressBar;

    @FXML
    private ProgressBar memoryProgressBar;

    @FXML
    private ProgressBar diskProgressBar;

    @FXML
    private Spinner<Integer> metricsRefreshSpinner;

    @FXML
    private Button applyMetricsRefreshButton;

    @FXML
    private TextField localPathField;

    @FXML
    private TextField remotePathField;

    @FXML
    private ListView<FileItem> localListView;

    @FXML
    private ListView<FileItem> remoteListView;

    @FXML
    private Button localUpButton;

    @FXML
    private Button localRefreshButton;

    @FXML
    private Button remoteUpButton;

    @FXML
    private Button remoteRefreshButton;

    @FXML
    private Button disconnectButton;

    @FXML
    private ProgressIndicator busyIndicator;

    @FXML
    private Label statusLabel;

    @FXML
    private StackPane terminalContainer;

    @FXML
    private TextField terminalInputField;

    @FXML
    private Button sendTerminalButton;

    @FXML
    private Button clearTerminalButton;

    @FXML
    private ListView<CommandSnippet> snippetsListView;

    @FXML
    private Button runSnippetButton;

    @FXML
    private Button addSnippetButton;

    @FXML
    private Button editSnippetButton;

    @FXML
    private Button deleteSnippetButton;

    @FXML
    private Button reverseSnippetsButton;

    @FXML
    private TabPane mainTabPane;

    private MainApp app;
    private ConnectionProfile profile;
    private SshSftpService sftpService;
    private Path currentLocalDirectory;
    private String currentRemoteDirectory;
    private JschTtyConnector terminalConnector;
    private JediTermFxWidget terminalWidget;
    private ScheduledFuture<?> metricsFuture;
    private volatile boolean disposed;
    private int metricsRefreshSeconds = DEFAULT_METRICS_REFRESH_SECONDS;

    @FXML
    private void initialize() {
        configureFileList(localListView, false);
        configureFileList(remoteListView, true);
        configureSnippetList();
        configureMetricsRefreshControl();
        configureInteractions();
        busyIndicator.setVisible(false);
        busyIndicator.setManaged(false);
        cpuProgressBar.setProgress(0.0);
        memoryProgressBar.setProgress(0.0);
        diskProgressBar.setProgress(0.0);
    }

    public void init(MainApp app, ConnectionProfile profile, SshSftpService sftpService) {
        this.app = app;
        this.profile = profile;
        this.sftpService = sftpService;
        this.connectionLabel.setText(profile.displayName());

        metricsRefreshSeconds = app.getSettingsStore().getMetricsRefreshSeconds();
        metricsRefreshSpinner.getValueFactory().setValue(metricsRefreshSeconds);

        Path defaultLocalDirectory = app.getSettingsStore()
                .getLastLocalDirectory()
                .map(this::safePath)
                .filter(Files::isDirectory)
                .orElse(Path.of(System.getProperty("user.home")).toAbsolutePath().normalize());
        loadLocalDirectory(defaultLocalDirectory);

        String initialRemoteDirectory = app.getSettingsStore()
                .getLastRemoteDirectory(profile.getId())
                .filter(path -> !path.isBlank())
                .orElse(sftpService.getHomeDirectory());
        loadRemoteDirectory(initialRemoteDirectory, true);

        loadSnippets(null);
        initializeTerminalSession();
        refreshMetricsAsync();
        startMetricsPolling();
        statusLabel.setText("Sessao pronta. Arraste itens, use o terminal ou rode snippets.");
    }

    public void dispose() {
        disposed = true;
        stopMetricsPolling();
        closeTerminalSession();
        if (sftpService != null) {
            sftpService.closeTerminalConnector();
        }
    }

    @FXML
    private void handleDisconnect() {
        boolean confirmed = DialogUtils.confirm(
                "Desconectar",
                "Deseja encerrar a sessao SSH/SFTP atual?"
        );
        if (!confirmed) {
            return;
        }
        dispose();
        sftpService.disconnect();
        app.showConnectionManager();
    }

    @FXML
    private void handleLocalUp() {
        if (currentLocalDirectory != null && currentLocalDirectory.getParent() != null) {
            loadLocalDirectory(currentLocalDirectory.getParent());
        }
    }

    @FXML
    private void handleLocalRefresh() {
        loadLocalDirectory(currentLocalDirectory);
    }

    @FXML
    private void handleRemoteUp() {
        if (currentRemoteDirectory != null) {
            loadRemoteDirectory(SshSftpService.parentOf(currentRemoteDirectory));
        }
    }

    @FXML
    private void handleRemoteRefresh() {
        loadRemoteDirectory(currentRemoteDirectory);
    }

    @FXML
    private void handleLocalPathEntered() {
        try {
            loadLocalDirectory(Path.of(localPathField.getText()));
        } catch (Exception exception) {
            DialogUtils.showError("Diretorio local invalido", exception);
        }
    }

    @FXML
    private void handleRemotePathEntered() {
        loadRemoteDirectory(remotePathField.getText());
    }

    @FXML
    private void handleSendTerminalCommand() {
        sendCommandToTerminal(terminalInputField.getText(), true);
    }

    @FXML
    private void handleClearTerminal() {
        if (terminalConnector == null) {
            DialogUtils.showInfo("Terminal", "O terminal ainda nao esta pronto.");
            return;
        }
        try {
            terminalConnector.write("\u000c");
            focusTerminal();
            statusLabel.setText("Comando de limpeza enviado ao terminal.");
        } catch (IOException exception) {
            DialogUtils.showError("Erro no terminal", exception);
        }
    }

    @FXML
    private void handleApplyMetricsRefreshInterval() {
        commitMetricsRefreshEditor();
        Integer value = metricsRefreshSpinner.getValue();
        if (value == null) {
            value = DEFAULT_METRICS_REFRESH_SECONDS;
        }
        applyMetricsRefreshInterval(value, true);
    }

    @FXML
    private void handleRunSelectedSnippet() {
        CommandSnippet snippet = snippetsListView.getSelectionModel().getSelectedItem();
        if (snippet == null) {
            DialogUtils.showInfo("Snippets", "Selecione um snippet para executar.");
            return;
        }
        executeSnippet(snippet);
    }

    @FXML
    private void handleAddSnippet() {
        SnippetEditorDialog.show(app.getPrimaryStage(), null, app.getSnippetStore().nextDisplayOrder())
                .ifPresent(snippet -> {
                    app.getSnippetStore().upsert(snippet);
                    loadSnippets(snippet.getId());
                    statusLabel.setText("Snippet salvo: " + snippet.getName());
                });
    }

    @FXML
    private void handleEditSelectedSnippet() {
        CommandSnippet selected = snippetsListView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            DialogUtils.showInfo("Snippets", "Selecione um snippet para editar.");
            return;
        }
        SnippetEditorDialog.show(app.getPrimaryStage(), selected, selected.getDisplayOrder())
                .ifPresent(snippet -> {
                    app.getSnippetStore().upsert(snippet);
                    loadSnippets(snippet.getId());
                    statusLabel.setText("Snippet atualizado: " + snippet.getName());
                });
    }

    @FXML
    private void handleDeleteSelectedSnippet() {
        CommandSnippet selected = snippetsListView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            DialogUtils.showInfo("Snippets", "Selecione um snippet para excluir.");
            return;
        }
        boolean confirmed = DialogUtils.confirm(
                "Excluir snippet",
                "Deseja realmente excluir o snippet " + selected.getName() + "?"
        );
        if (!confirmed) {
            return;
        }
        app.getSnippetStore().delete(selected.getId());
        loadSnippets(null);
        statusLabel.setText("Snippet removido.");
    }

    @FXML
    private void handleReverseSnippetOrder() {
        ObservableList<CommandSnippet> items = snippetsListView.getItems();
        if (items.size() < 2) {
            return;
        }
        String selectedId = selectedSnippetId();
        List<CommandSnippet> reversed = new ArrayList<>(items);
        Collections.reverse(reversed);
        applySnippetOrder(reversed, selectedId);
        statusLabel.setText("Ordem dos snippets invertida.");
    }

    @FXML
    private void handleMenuBackToConnections() {
        handleDisconnect();
    }

    @FXML
    private void handleMenuRefreshAll() {
        loadLocalDirectory(currentLocalDirectory);
        refreshRemoteDirectory();
        refreshMetricsAsync();
        statusLabel.setText("Arquivos e metricas atualizados.");
    }

    @FXML
    private void handleMenuRefreshMetrics() {
        refreshMetricsAsync();
    }

    @FXML
    private void handleMenuNewSnippet() {
        handleAddSnippet();
    }

    @FXML
    private void handleMenuEditSnippet() {
        handleEditSelectedSnippet();
    }

    @FXML
    private void handleMenuRunSnippet() {
        handleRunSelectedSnippet();
    }

    @FXML
    private void handleMenuDeleteSnippet() {
        handleDeleteSelectedSnippet();
    }

    @FXML
    private void handleMenuReverseSnippets() {
        handleReverseSnippetOrder();
    }

    @FXML
    private void handleMenuClearTerminal() {
        handleClearTerminal();
    }

    @FXML
    private void handleMenuAbout() {
        app.showAboutDialog();
    }

    @FXML
    private void handleMenuExit() {
        app.exitApplication();
    }

    private void configureFileList(ListView<FileItem> listView, boolean remotePane) {
        listView.setCellFactory(view -> new ListCell<>() {
            private final HBox root = new HBox(12);
            private final Label iconLabel = new Label();
            private final VBox textBox = new VBox(2);
            private final Label nameLabel = new Label();
            private final Label metaLabel = new Label();

            {
                root.getStyleClass().add("file-cell");
                iconLabel.getStyleClass().add("file-icon");
                nameLabel.getStyleClass().add("file-name");
                metaLabel.getStyleClass().add("file-meta");
                textBox.getChildren().addAll(nameLabel, metaLabel);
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
            protected void updateItem(FileItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setContextMenu(null);
                    return;
                }

                iconLabel.setText(item.iconGlyph());
                nameLabel.setText(item.isParentLink() ? ".." : item.getName());
                metaLabel.setText(buildMetaText(item));
                setGraphic(root);
                setContextMenu(remotePane ? buildRemoteContextMenu(item) : null);
            }
        });
    }

    private void configureSnippetList() {
        snippetsListView.setCellFactory(listView -> {
            ListCell<CommandSnippet> cell = new ListCell<>() {
                @Override
                protected void updateItem(CommandSnippet item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        return;
                    }
                    setText("⚡ " + item.getName());
                }
            };

            cell.setOnDragDetected(event -> {
                if (cell.isEmpty() || cell.getItem() == null) {
                    return;
                }
                Dragboard dragboard = cell.startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.putString(SNIPPET_DRAG_PREFIX + cell.getItem().getId());
                dragboard.setContent(content);
                event.consume();
            });

            cell.setOnDragOver(event -> {
                String payload = event.getDragboard().getString();
                if (payload != null && payload.startsWith(SNIPPET_DRAG_PREFIX) && !cell.isEmpty()) {
                    event.acceptTransferModes(TransferMode.MOVE);
                }
                event.consume();
            });

            cell.setOnDragDropped(event -> {
                String payload = event.getDragboard().getString();
                boolean success = false;
                if (payload != null && payload.startsWith(SNIPPET_DRAG_PREFIX)) {
                    success = moveSnippet(payload.substring(SNIPPET_DRAG_PREFIX.length()), cell.getIndex());
                }
                event.setDropCompleted(success);
                event.consume();
            });

            return cell;
        });

        snippetsListView.setOnDragOver(event -> {
            String payload = event.getDragboard().getString();
            if (payload != null && payload.startsWith(SNIPPET_DRAG_PREFIX)) {
                event.acceptTransferModes(TransferMode.MOVE);
            }
            event.consume();
        });

        snippetsListView.setOnDragDropped(event -> {
            String payload = event.getDragboard().getString();
            boolean success = false;
            if (payload != null && payload.startsWith(SNIPPET_DRAG_PREFIX)) {
                success = moveSnippet(payload.substring(SNIPPET_DRAG_PREFIX.length()), snippetsListView.getItems().size());
            }
            event.setDropCompleted(success);
            event.consume();
        });

        snippetsListView.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                CommandSnippet snippet = snippetsListView.getSelectionModel().getSelectedItem();
                if (snippet != null) {
                    executeSnippet(snippet);
                }
            }
        });
    }

    private void configureMetricsRefreshControl() {
        SpinnerValueFactory.IntegerSpinnerValueFactory valueFactory =
                new SpinnerValueFactory.IntegerSpinnerValueFactory(
                        MIN_METRICS_REFRESH_SECONDS,
                        MAX_METRICS_REFRESH_SECONDS,
                        DEFAULT_METRICS_REFRESH_SECONDS
                );
        metricsRefreshSpinner.setValueFactory(valueFactory);
        metricsRefreshSpinner.setEditable(true);
        metricsRefreshSpinner.focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            if (!isFocused) {
                commitMetricsRefreshEditor();
            }
        });
        metricsRefreshSpinner.getEditor().setOnAction(event -> handleApplyMetricsRefreshInterval());
    }

    private void configureInteractions() {
        localListView.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                openLocalEntry(localListView.getSelectionModel().getSelectedItem());
            }
        });

        remoteListView.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                openRemoteEntry(remoteListView.getSelectionModel().getSelectedItem());
            }
        });

        localListView.setOnDragDetected(event -> startLocalDrag());
        remoteListView.setOnDragDetected(event -> startRemoteDrag());

        localListView.setOnDragOver(event -> {
            String payload = event.getDragboard().getString();
            if (payload != null && payload.startsWith(REMOTE_DRAG_PREFIX)) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });

        remoteListView.setOnDragOver(event -> {
            String payload = event.getDragboard().getString();
            if (payload != null && payload.startsWith(LOCAL_DRAG_PREFIX)) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });

        localListView.setOnDragDropped(event -> {
            String payload = event.getDragboard().getString();
            boolean success = false;
            if (payload != null && payload.startsWith(REMOTE_DRAG_PREFIX)) {
                transferRemoteToLocal(payload.substring(REMOTE_DRAG_PREFIX.length()));
                success = true;
            }
            event.setDropCompleted(success);
            event.consume();
        });

        remoteListView.setOnDragDropped(event -> {
            String payload = event.getDragboard().getString();
            boolean success = false;
            if (payload != null && payload.startsWith(LOCAL_DRAG_PREFIX)) {
                transferLocalToRemote(Path.of(payload.substring(LOCAL_DRAG_PREFIX.length())));
                success = true;
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    private ContextMenu buildRemoteContextMenu(FileItem item) {
        MenuItem openItem = new MenuItem(item.isDirectory() || item.isParentLink() ? "Abrir" : "Editar");
        openItem.setOnAction(event -> openRemoteEntry(item));

        MenuItem editItem = new MenuItem("Editar arquivo");
        editItem.setDisable(item.isDirectory() || item.isParentLink());
        editItem.setOnAction(event -> openRemoteEditor(item));

        MenuItem deleteItem = new MenuItem("Excluir do servidor");
        deleteItem.setDisable(item.isParentLink());
        deleteItem.setOnAction(event -> deleteRemoteItem(item));

        return new ContextMenu(openItem, editItem, deleteItem);
    }

    private void initializeTerminalSession() {
        runTask(
                "Inicializando terminal interativo...",
                sftpService::openTerminalConnector,
                connector -> {
                    terminalConnector = connector;
                    closeTerminalWidgetOnly();
                    terminalWidget = new JediTermFxWidget(120, 40, new LightTerminalSettingsProvider());
                    terminalWidget.setTtyConnector(connector);
                    terminalWidget.start();
                    terminalContainer.getChildren().setAll(terminalWidget.getPane());
                    focusTerminal();
                    statusLabel.setText("Terminal conectado em " + profile.shortLabel() + ".");
                }
        );
    }

    private void startMetricsPolling() {
        stopMetricsPolling();
        long refreshDelay = Math.max(MIN_METRICS_REFRESH_SECONDS, metricsRefreshSeconds);
        metricsFuture = app.getScheduler().scheduleWithFixedDelay(() -> {
            if (disposed) {
                return;
            }
            try {
                ServerMetrics metrics = sftpService.fetchServerMetrics();
                Platform.runLater(() -> updateDashboard(metrics));
            } catch (Exception exception) {
                if (!disposed) {
                    Platform.runLater(() -> statusLabel.setText("Nao foi possivel atualizar os recursos do servidor."));
                }
            }
        }, refreshDelay, refreshDelay, TimeUnit.SECONDS);
    }

    private void stopMetricsPolling() {
        if (metricsFuture != null) {
            metricsFuture.cancel(true);
            metricsFuture = null;
        }
    }

    private void refreshMetricsAsync() {
        runTask(
                "Atualizando dashboard do servidor...",
                sftpService::fetchServerMetrics,
                this::updateDashboard
        );
    }

    private void updateDashboard(ServerMetrics metrics) {
        cpuProgressBar.setProgress(metrics.cpuFraction());
        memoryProgressBar.setProgress(metrics.memoryFraction());
        diskProgressBar.setProgress(metrics.diskFraction());
        cpuLabel.setText(String.format("CPU %.0f%%", metrics.cpuUsagePercent()));
        memoryLabel.setText(metrics.memoryTotalMb() > 0
                ? String.format("RAM %d / %d MB", metrics.memoryUsedMb(), metrics.memoryTotalMb())
                : "RAM indisponivel");
        diskLabel.setText(metrics.diskTotalMb() > 0
                ? String.format("Disco %d / %d MB", metrics.diskUsedMb(), metrics.diskTotalMb())
                : "Disco indisponivel");
    }

    private void loadSnippets(String selectedSnippetId) {
        List<CommandSnippet> snippets = app.getSnippetStore().loadAll();
        snippetsListView.getItems().setAll(snippets);
        if (snippets.isEmpty()) {
            return;
        }
        if (selectedSnippetId != null && selectSnippet(selectedSnippetId)) {
            return;
        }
        snippetsListView.getSelectionModel().selectFirst();
    }

    private boolean selectSnippet(String snippetId) {
        for (CommandSnippet snippet : snippetsListView.getItems()) {
            if (snippet.getId().equals(snippetId)) {
                snippetsListView.getSelectionModel().select(snippet);
                snippetsListView.scrollTo(snippet);
                return true;
            }
        }
        return false;
    }

    private void executeSnippet(CommandSnippet snippet) {
        mainTabPane.getSelectionModel().select(1);
        sendCommandToTerminal(snippet.getCommand(), false);
        statusLabel.setText("Snippet enviado: " + snippet.getName());
    }

    private void sendCommandToTerminal(String command, boolean clearField) {
        String sanitizedCommand = command == null ? "" : command.strip();
        if (sanitizedCommand.isBlank()) {
            return;
        }
        if (terminalConnector == null) {
            DialogUtils.showInfo("Terminal", "O terminal ainda nao esta pronto.");
            return;
        }
        try {
            terminalConnector.sendLine(sanitizedCommand);
            if (clearField) {
                terminalInputField.clear();
            }
            focusTerminal();
        } catch (IOException exception) {
            DialogUtils.showError("Erro no terminal", exception);
        }
    }

    private void focusTerminal() {
        Platform.runLater(() -> {
            if (terminalWidget != null) {
                terminalWidget.getPreferredFocusableNode().requestFocus();
            }
        });
    }

    private void closeTerminalSession() {
        closeTerminalWidgetOnly();
        if (terminalConnector != null) {
            terminalConnector.close();
            terminalConnector = null;
        }
        terminalContainer.getChildren().clear();
    }

    private void closeTerminalWidgetOnly() {
        if (terminalWidget != null) {
            terminalWidget.close();
            terminalWidget = null;
        }
    }

    private void startLocalDrag() {
        FileItem selected = localListView.getSelectionModel().getSelectedItem();
        if (selected == null || selected.isParentLink()) {
            return;
        }
        Dragboard dragboard = localListView.startDragAndDrop(TransferMode.COPY);
        ClipboardContent content = new ClipboardContent();
        content.putString(LOCAL_DRAG_PREFIX + selected.getFullPath());
        dragboard.setContent(content);
    }

    private void startRemoteDrag() {
        FileItem selected = remoteListView.getSelectionModel().getSelectedItem();
        if (selected == null || selected.isParentLink()) {
            return;
        }
        Dragboard dragboard = remoteListView.startDragAndDrop(TransferMode.COPY);
        ClipboardContent content = new ClipboardContent();
        content.putString(REMOTE_DRAG_PREFIX + selected.getFullPath());
        dragboard.setContent(content);
    }

    private void openLocalEntry(FileItem item) {
        if (item == null) {
            return;
        }
        if (item.isParentLink() || item.isDirectory()) {
            loadLocalDirectory(Path.of(item.getFullPath()));
        }
    }

    private void openRemoteEntry(FileItem item) {
        if (item == null) {
            return;
        }
        if (item.isParentLink() || item.isDirectory()) {
            loadRemoteDirectory(item.getFullPath());
            return;
        }
        openRemoteEditor(item);
    }

    private void openRemoteEditor(FileItem item) {
        runTask(
                "Baixando arquivo remoto para edicao...",
                () -> sftpService.downloadFileToTemp(item.getFullPath()),
                tempFile -> {
                    statusLabel.setText("Arquivo aberto para edicao: " + item.getName());
                    app.openRemoteEditor(sftpService, item.getFullPath(), tempFile, this::refreshRemoteDirectory);
                }
        );
    }

    private void deleteRemoteItem(FileItem item) {
        String subject = item.isDirectory() ? "a pasta remota" : "o arquivo remoto";
        boolean confirmed = DialogUtils.confirm(
                "Excluir item remoto",
                "Deseja realmente excluir " + subject + " " + item.getName() + "?"
        );
        if (!confirmed) {
            return;
        }

        runTask(
                "Excluindo item no servidor...",
                () -> {
                    sftpService.delete(item.getFullPath());
                    return null;
                },
                ignored -> {
                    statusLabel.setText("Item removido do servidor: " + item.getName());
                    refreshRemoteDirectory();
                }
        );
    }

    private void transferLocalToRemote(Path localSource) {
        if (!Files.exists(localSource)) {
            DialogUtils.showInfo("Transferencia local", "O arquivo selecionado nao existe mais.");
            loadLocalDirectory(currentLocalDirectory);
            return;
        }
        runTask(
                "Enviando item para o servidor...",
                () -> {
                    sftpService.upload(localSource, currentRemoteDirectory);
                    return null;
                },
                ignored -> {
                    statusLabel.setText("Upload concluido: " + localSource.getFileName());
                    refreshRemoteDirectory();
                }
        );
    }

    private void transferRemoteToLocal(String remoteSource) {
        runTask(
                "Baixando item remoto...",
                () -> {
                    sftpService.download(remoteSource, currentLocalDirectory);
                    return null;
                },
                ignored -> {
                    statusLabel.setText("Download concluido: " + remoteSource);
                    loadLocalDirectory(currentLocalDirectory);
                }
        );
    }

    private void loadLocalDirectory(Path directory) {
        try {
            Path normalized = directory.toAbsolutePath().normalize();
            if (!Files.exists(normalized) || !Files.isDirectory(normalized)) {
                throw new IllegalArgumentException("O caminho informado nao e um diretorio local valido.");
            }

            List<FileItem> items = new ArrayList<>();
            Path parent = normalized.getParent();
            if (parent != null) {
                items.add(FileItem.parent(parent.toString(), true));
            }

            try (Stream<Path> paths = Files.list(normalized)) {
                items.addAll(paths
                        .map(this::mapLocalPath)
                        .sorted(FILE_ORDER)
                        .toList());
            }

            currentLocalDirectory = normalized;
            app.getSettingsStore().saveLastLocalDirectory(normalized.toString());
            localPathField.setText(normalized.toString());
            localListView.getItems().setAll(items);
        } catch (Exception exception) {
            DialogUtils.showError("Erro ao carregar diretorio local", exception);
        }
    }

    private FileItem mapLocalPath(Path path) {
        try {
            boolean directory = Files.isDirectory(path);
            long size = directory ? 0L : Files.size(path);
            Instant modified = Files.getLastModifiedTime(path).toInstant();
            return FileItem.local(path, directory, size, modified);
        } catch (IOException exception) {
            boolean directory = Files.isDirectory(path);
            return FileItem.local(path, directory, 0L, Instant.EPOCH);
        }
    }

    private void loadRemoteDirectory(String directory) {
        loadRemoteDirectory(directory, false);
    }

    private void loadRemoteDirectory(String directory, boolean allowFallbackToHome) {
        if (directory == null || directory.isBlank()) {
            return;
        }

        runTask(
                "Carregando diretorio remoto...",
                () -> sftpService.listDirectory(directory),
                listing -> {
                    currentRemoteDirectory = listing.getDirectory();
                    app.getSettingsStore().saveLastRemoteDirectory(profile.getId(), listing.getDirectory());
                    remotePathField.setText(listing.getDirectory());
                    remoteListView.getItems().setAll(listing.getItems());
                    statusLabel.setText("Diretorio remoto carregado: " + listing.getDirectory());
                },
                error -> {
                    if (allowFallbackToHome && !sftpService.getHomeDirectory().equals(directory)) {
                        statusLabel.setText("Diretorio salvo indisponivel. Voltando para a pasta inicial.");
                        loadRemoteDirectory(sftpService.getHomeDirectory(), false);
                    } else if (!disposed) {
                        DialogUtils.showError("Operacao SFTP falhou", error);
                    }
                }
        );
    }

    private void refreshRemoteDirectory() {
        loadRemoteDirectory(currentRemoteDirectory);
    }

    private <T> void runTask(String message, Callable<T> operation, Consumer<T> onSuccess) {
        runTask(message, operation, onSuccess, error -> {
            if (!disposed) {
                DialogUtils.showError("Operacao SFTP falhou", error);
            }
        });
    }

    private <T> void runTask(String message,
                             Callable<T> operation,
                             Consumer<T> onSuccess,
                             Consumer<Throwable> onFailure) {
        if (disposed) {
            return;
        }
        setBusy(true, message);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return operation.call();
            }
        };

        task.setOnSucceeded(event -> {
            setBusy(false, null);
            if (!disposed) {
                onSuccess.accept(task.getValue());
            }
        });
        task.setOnFailed(event -> {
            setBusy(false, null);
            if (!disposed) {
                onFailure.accept(task.getException());
            }
        });

        app.getExecutor().submit(task);
    }

    private void setBusy(boolean busy, String message) {
        localListView.setDisable(busy);
        remoteListView.setDisable(busy);
        localUpButton.setDisable(busy);
        localRefreshButton.setDisable(busy);
        remoteUpButton.setDisable(busy);
        remoteRefreshButton.setDisable(busy);
        disconnectButton.setDisable(busy);
        localPathField.setDisable(busy);
        remotePathField.setDisable(busy);
        terminalInputField.setDisable(busy);
        sendTerminalButton.setDisable(busy);
        clearTerminalButton.setDisable(busy);
        metricsRefreshSpinner.setDisable(busy);
        applyMetricsRefreshButton.setDisable(busy);
        addSnippetButton.setDisable(busy);
        editSnippetButton.setDisable(busy);
        deleteSnippetButton.setDisable(busy);
        reverseSnippetsButton.setDisable(busy);
        runSnippetButton.setDisable(busy);
        busyIndicator.setVisible(busy);
        busyIndicator.setManaged(busy);
        if (message != null && !message.isBlank()) {
            statusLabel.setText(message);
        }
    }

    private boolean moveSnippet(String snippetId, int requestedTargetIndex) {
        ObservableList<CommandSnippet> items = snippetsListView.getItems();
        if (items.isEmpty()) {
            return false;
        }

        int sourceIndex = -1;
        for (int index = 0; index < items.size(); index++) {
            if (items.get(index).getId().equals(snippetId)) {
                sourceIndex = index;
                break;
            }
        }
        if (sourceIndex < 0) {
            return false;
        }

        int targetIndex = Math.max(0, Math.min(requestedTargetIndex, items.size()));
        CommandSnippet moved = items.remove(sourceIndex);
        if (targetIndex > sourceIndex) {
            targetIndex--;
        }
        targetIndex = Math.max(0, Math.min(targetIndex, items.size()));
        items.add(targetIndex, moved);
        applySnippetOrder(new ArrayList<>(items), moved.getId());
        statusLabel.setText("Ordem dos snippets atualizada.");
        return true;
    }

    private void applySnippetOrder(List<CommandSnippet> orderedItems, String selectedSnippetId) {
        List<CommandSnippet> normalizedOrder = new ArrayList<>();
        int displayOrder = 10;
        for (CommandSnippet snippet : orderedItems) {
            normalizedOrder.add(new CommandSnippet(
                    snippet.getId(),
                    snippet.getName(),
                    snippet.getCommand(),
                    displayOrder
            ));
            displayOrder += 10;
        }
        app.getSnippetStore().saveOrder(normalizedOrder);
        snippetsListView.getItems().setAll(normalizedOrder);
        if (selectedSnippetId != null) {
            selectSnippet(selectedSnippetId);
        }
    }

    private String selectedSnippetId() {
        CommandSnippet selected = snippetsListView.getSelectionModel().getSelectedItem();
        return selected == null ? null : selected.getId();
    }

    private void commitMetricsRefreshEditor() {
        String rawText = metricsRefreshSpinner.getEditor().getText();
        int parsedValue = parseRefreshSeconds(rawText, metricsRefreshSpinner.getValue());
        metricsRefreshSpinner.getValueFactory().setValue(parsedValue);
        metricsRefreshSpinner.getEditor().setText(Integer.toString(parsedValue));
    }

    private void applyMetricsRefreshInterval(int seconds, boolean refreshNow) {
        metricsRefreshSeconds = clampRefreshSeconds(seconds);
        app.getSettingsStore().saveMetricsRefreshSeconds(metricsRefreshSeconds);
        metricsRefreshSpinner.getValueFactory().setValue(metricsRefreshSeconds);
        startMetricsPolling();
        if (refreshNow) {
            refreshMetricsAsync();
        }
        statusLabel.setText("Atualizacao automatica ajustada para " + metricsRefreshSeconds + " segundo(s).");
    }

    private int parseRefreshSeconds(String rawValue, Integer fallback) {
        try {
            return clampRefreshSeconds(Integer.parseInt(rawValue.trim()));
        } catch (Exception exception) {
            return clampRefreshSeconds(fallback == null ? DEFAULT_METRICS_REFRESH_SECONDS : fallback);
        }
    }

    private int clampRefreshSeconds(int value) {
        return Math.max(MIN_METRICS_REFRESH_SECONDS, Math.min(MAX_METRICS_REFRESH_SECONDS, value));
    }

    private String buildMetaText(FileItem item) {
        if (item.isParentLink()) {
            return "Subir um nivel";
        }
        if (item.isDirectory()) {
            return (item.isLocal() ? "Diretorio local" : "Diretorio remoto") + " | " + formatInstant(item.getModifiedAt());
        }
        return humanReadableSize(item.getSize()) + " | " + formatInstant(item.getModifiedAt());
    }

    private String formatInstant(Instant instant) {
        if (instant == null || Instant.EPOCH.equals(instant)) {
            return "data indisponivel";
        }
        return DATE_TIME_FORMATTER.format(instant.atZone(ZoneId.systemDefault()));
    }

    private String humanReadableSize(long size) {
        if (size < 1024) {
            return size + " B";
        }
        double value = size;
        String[] units = {"KB", "MB", "GB", "TB"};
        int unitIndex = -1;
        while (value >= 1024 && unitIndex < units.length - 1) {
            value /= 1024.0;
            unitIndex++;
        }
        return String.format("%.1f %s", value, units[unitIndex]);
    }

    private Path safePath(String rawPath) {
        try {
            return Path.of(rawPath);
        } catch (Exception exception) {
            return null;
        }
    }
}
