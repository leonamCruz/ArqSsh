package top.lmix.arquivosssh.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {

    private final Path databaseFile;

    public DatabaseManager() {
        this(Path.of(System.getProperty("user.home"), ".arquivosssh", "arquivosssh.db"));
    }

    public DatabaseManager(Path databaseFile) {
        this.databaseFile = databaseFile;
    }

    public synchronized void initialize() {
        try {
            Files.createDirectories(databaseFile.getParent());
        } catch (IOException exception) {
            throw new UncheckedIOException("Nao foi possivel preparar o diretorio do banco SQLite.", exception);
        }

        try (Connection connection = openConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS connection_profiles (
                        id TEXT PRIMARY KEY,
                        host TEXT NOT NULL,
                        port INTEGER NOT NULL,
                        username TEXT NOT NULL,
                        auth_type TEXT NOT NULL,
                        secret TEXT NOT NULL,
                        private_key_path TEXT NOT NULL,
                        last_used_epoch_millis INTEGER NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS app_settings (
                        key TEXT PRIMARY KEY,
                        value TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS command_snippets (
                        id TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        command_text TEXT NOT NULL,
                        display_order INTEGER NOT NULL DEFAULT 0
                    )
                    """);
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel inicializar o banco SQLite.", exception);
        }
    }

    public Connection openConnection() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + databaseFile);
    }

    public Path getDatabaseFile() {
        return databaseFile;
    }
}
