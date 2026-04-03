package top.lmix.arquivosssh.util;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;
import top.lmix.arquivosssh.model.CommandSnippet;

import java.util.Optional;
import java.util.UUID;

public final class SnippetEditorDialog {

    private SnippetEditorDialog() {
    }

    public static Optional<CommandSnippet> show(Window owner, CommandSnippet existing, int displayOrder) {
        Dialog<CommandSnippet> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(existing == null ? "Novo snippet" : "Editar snippet");
        dialog.setHeaderText(existing == null ? "Salvar novo comando rapido" : "Atualizar comando rapido");

        ButtonType saveButtonType = new ButtonType("Salvar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveButtonType, ButtonType.CANCEL);

        TextField nameField = new TextField();
        nameField.setPromptText("Nome do snippet");

        TextArea commandArea = new TextArea();
        commandArea.setPromptText("Comando a ser enviado ao terminal");
        commandArea.setPrefRowCount(6);

        if (existing != null) {
            nameField.setText(existing.getName());
            commandArea.setText(existing.getCommand());
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(12));
        grid.add(new Label("Nome"), 0, 0);
        grid.add(nameField, 0, 1);
        grid.add(new Label("Comando"), 0, 2);
        grid.add(commandArea, 0, 3);

        dialog.getDialogPane().setContent(grid);

        Node saveButton = dialog.getDialogPane().lookupButton(saveButtonType);
        saveButton.disableProperty().bind(
                nameField.textProperty().isEmpty().or(commandArea.textProperty().isEmpty())
        );

        dialog.setResultConverter(buttonType -> {
            if (buttonType != saveButtonType) {
                return null;
            }
            String snippetId = existing == null ? UUID.randomUUID().toString() : existing.getId();
            int order = existing == null ? displayOrder : existing.getDisplayOrder();
            return new CommandSnippet(snippetId, nameField.getText(), commandArea.getText(), order);
        });

        return dialog.showAndWait();
    }
}
