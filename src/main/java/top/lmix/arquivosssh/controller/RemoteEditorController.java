package top.lmix.arquivosssh.controller;

import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;
import top.lmix.arquivosssh.MainApp;
import top.lmix.arquivosssh.service.SshSftpService;
import top.lmix.arquivosssh.util.DialogUtils;
import top.lmix.arquivosssh.util.SyntaxHighlighter;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class RemoteEditorController {

    @FXML
    private TextField remotePathField;

    @FXML
    private StackPane editorContainer;

    @FXML
    private Label syntaxModeLabel;

    @FXML
    private Label statusLabel;

    @FXML
    private Button saveButton;

    @FXML
    private Button closeButton;

    private MainApp app;
    private Stage stage;
    private SshSftpService sftpService;
    private String remoteFilePath;
    private Path tempFile;
    private Runnable onAfterSave;
    private Charset editorCharset = StandardCharsets.UTF_8;
    private boolean loading;
    private boolean dirty;
    private CodeArea codeArea;

    @FXML
    private void initialize() {
        codeArea = new CodeArea();
        codeArea.getStyleClass().add("code-editor");
        codeArea.setParagraphGraphicFactory(LineNumberFactory.get(codeArea));
        codeArea.textProperty().addListener((observable, oldValue, newValue) -> {
            if (!loading) {
                dirty = true;
                statusLabel.setText("Alteracoes pendentes.");
            }
            applyHighlighting();
        });
        editorContainer.getChildren().add(new VirtualizedScrollPane<>(codeArea));
    }

    public void init(MainApp app,
                     Stage stage,
                     SshSftpService sftpService,
                     String remoteFilePath,
                     Path tempFile,
                     Runnable onAfterSave) {
        this.app = app;
        this.stage = stage;
        this.sftpService = sftpService;
        this.remoteFilePath = remoteFilePath;
        this.tempFile = tempFile;
        this.onAfterSave = onAfterSave;
        this.remotePathField.setText(remoteFilePath);
        this.syntaxModeLabel.setText(detectSyntaxMode(remoteFilePath));
        this.stage.setOnCloseRequest(this::handleCloseRequest);
        loadTempFile();
    }

    @FXML
    private void handleSave() {
        String content = codeArea.getText();
        setBusy(true, "Salvando e enviando arquivo...");
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                Files.writeString(tempFile, content, editorCharset);
                sftpService.uploadFile(tempFile, remoteFilePath);
                return null;
            }
        };

        task.setOnSucceeded(event -> {
            dirty = false;
            setBusy(false, "Arquivo salvo e reenviado para o servidor.");
            if (onAfterSave != null) {
                onAfterSave.run();
            }
        });
        task.setOnFailed(event -> {
            setBusy(false, "Falha ao salvar.");
            DialogUtils.showError("Erro ao salvar arquivo remoto", task.getException());
        });

        app.getExecutor().submit(task);
    }

    @FXML
    private void handleClose() {
        if (confirmClose()) {
            stage.close();
        }
    }

    private void handleCloseRequest(WindowEvent event) {
        if (!confirmClose()) {
            event.consume();
        }
    }

    private void loadTempFile() {
        try {
            CharsetResult charsetResult = readFileWithFallback(tempFile);
            loading = true;
            editorCharset = charsetResult.charset();
            codeArea.replaceText(charsetResult.content());
            codeArea.moveTo(0);
            codeArea.requestFollowCaret();
            dirty = false;
            applyHighlighting();
            statusLabel.setText("Arquivo carregado usando " + editorCharset.displayName() + ".");
        } catch (IOException exception) {
            DialogUtils.showError("Erro ao abrir arquivo temporario", exception);
            stage.close();
        } finally {
            loading = false;
        }
    }

    private CharsetResult readFileWithFallback(Path file) throws IOException {
        try {
            return new CharsetResult(Files.readString(file, StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        } catch (MalformedInputException exception) {
            return new CharsetResult(Files.readString(file, StandardCharsets.ISO_8859_1), StandardCharsets.ISO_8859_1);
        }
    }

    private boolean confirmClose() {
        if (!dirty) {
            return true;
        }
        return DialogUtils.confirm(
                "Fechar editor",
                "Existem alteracoes nao salvas. Deseja fechar a janela mesmo assim?"
        );
    }

    private void applyHighlighting() {
        codeArea.setStyleSpans(0, SyntaxHighlighter.computeHighlighting(codeArea.getText(), remoteFilePath));
    }

    private void setBusy(boolean busy, String message) {
        saveButton.setDisable(busy);
        closeButton.setDisable(busy);
        codeArea.setDisable(busy);
        statusLabel.setText(message);
    }

    private String detectSyntaxMode(String filePath) {
        String lower = filePath == null ? "" : filePath.toLowerCase();
        if (lower.endsWith(".java")) {
            return "Java";
        }
        if (lower.endsWith(".py")) {
            return "Python";
        }
        if (lower.endsWith(".conf") || lower.endsWith(".cfg") || lower.endsWith(".service")) {
            return "Config";
        }
        return "Texto simples";
    }

    private record CharsetResult(String content, Charset charset) {
    }
}
