package top.lmix.arquivosssh.service;

import top.lmix.arquivosssh.model.CommandSnippet;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SnippetStore {

    private final DatabaseManager databaseManager;

    public SnippetStore(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public synchronized void ensureDefaults() {
        if (!loadAll().isEmpty()) {
            return;
        }
        upsert(new CommandSnippet(UUID.randomUUID().toString(), "Atualizar Debian", "sudo apt update && sudo apt upgrade -y", 10));
        upsert(new CommandSnippet(UUID.randomUUID().toString(), "Docker Compose", "docker-compose up -d", 20));
        upsert(new CommandSnippet(UUID.randomUUID().toString(), "Reiniciar Nginx", "systemctl restart nginx", 30));
    }

    public synchronized List<CommandSnippet> loadAll() {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT id, name, command_text, display_order
                     FROM command_snippets
                     ORDER BY display_order ASC, name COLLATE NOCASE ASC
                     """);
             ResultSet resultSet = statement.executeQuery()) {
            List<CommandSnippet> snippets = new ArrayList<>();
            while (resultSet.next()) {
                snippets.add(new CommandSnippet(
                        resultSet.getString("id"),
                        resultSet.getString("name"),
                        resultSet.getString("command_text"),
                        resultSet.getInt("display_order")
                ));
            }
            return snippets;
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel carregar os snippets do SQLite.", exception);
        }
    }

    public synchronized void upsert(CommandSnippet snippet) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO command_snippets(id, name, command_text, display_order)
                     VALUES (?, ?, ?, ?)
                     ON CONFLICT(id) DO UPDATE SET
                         name = excluded.name,
                         command_text = excluded.command_text,
                         display_order = excluded.display_order
                     """)) {
            statement.setString(1, snippet.getId());
            statement.setString(2, snippet.getName());
            statement.setString(3, snippet.getCommand());
            statement.setInt(4, snippet.getDisplayOrder());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel salvar o snippet no SQLite.", exception);
        }
    }

    public synchronized void delete(String snippetId) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM command_snippets WHERE id = ?")) {
            statement.setString(1, snippetId);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel excluir o snippet do SQLite.", exception);
        }
    }

    public synchronized int nextDisplayOrder() {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT COALESCE(MAX(display_order), 0) FROM command_snippets");
             ResultSet resultSet = statement.executeQuery()) {
            int current = resultSet.next() ? resultSet.getInt(1) : 0;
            return current + 10;
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel calcular a ordem do snippet.", exception);
        }
    }

    public synchronized void saveOrder(List<CommandSnippet> snippets) {
        if (snippets == null || snippets.isEmpty()) {
            return;
        }

        Connection connection = null;
        try {
            connection = databaseManager.openConnection();
            connection.setAutoCommit(false);

            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE command_snippets
                    SET display_order = ?
                    WHERE id = ?
                    """)) {
                int displayOrder = 10;
                for (CommandSnippet snippet : snippets) {
                    statement.setInt(1, displayOrder);
                    statement.setString(2, snippet.getId());
                    statement.addBatch();
                    displayOrder += 10;
                }
                statement.executeBatch();
            }

            connection.commit();
        } catch (SQLException exception) {
            rollbackQuietly(connection);
            throw new IllegalStateException("Nao foi possivel salvar a nova ordem dos snippets.", exception);
        } finally {
            closeQuietly(connection);
        }
    }

    private void rollbackQuietly(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // Nada a fazer aqui.
        }
    }

    private void closeQuietly(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException ignored) {
            // Nada a fazer aqui.
        }
    }
}
