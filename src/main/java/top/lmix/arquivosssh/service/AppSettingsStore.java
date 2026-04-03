package top.lmix.arquivosssh.service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

public class AppSettingsStore {

    private static final String LAST_LOCAL_DIRECTORY_KEY = "browser.last_local_directory";
    private static final String METRICS_REFRESH_SECONDS_KEY = "dashboard.metrics_refresh_seconds";
    private static final int DEFAULT_METRICS_REFRESH_SECONDS = 5;

    private final DatabaseManager databaseManager;

    public AppSettingsStore(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public synchronized Optional<String> getLastLocalDirectory() {
        return getString(LAST_LOCAL_DIRECTORY_KEY).filter(value -> !value.isBlank());
    }

    public synchronized void saveLastLocalDirectory(String directory) {
        putString(LAST_LOCAL_DIRECTORY_KEY, directory);
    }

    public synchronized Optional<String> getLastRemoteDirectory(String profileId) {
        return getString(remoteDirectoryKey(profileId)).filter(value -> !value.isBlank());
    }

    public synchronized void saveLastRemoteDirectory(String profileId, String directory) {
        putString(remoteDirectoryKey(profileId), directory);
    }

    public synchronized int getMetricsRefreshSeconds() {
        return getInt(METRICS_REFRESH_SECONDS_KEY)
                .filter(value -> value >= 1)
                .orElse(DEFAULT_METRICS_REFRESH_SECONDS);
    }

    public synchronized void saveMetricsRefreshSeconds(int seconds) {
        putInt(METRICS_REFRESH_SECONDS_KEY, Math.max(1, seconds));
    }

    public synchronized Optional<String> getString(String key) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT value FROM app_settings WHERE key = ?")) {
            statement.setString(1, key);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.ofNullable(resultSet.getString("value"));
                }
                return Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel ler as configuracoes do SQLite.", exception);
        }
    }

    public synchronized Optional<Integer> getInt(String key) {
        return getString(key).flatMap(value -> {
            try {
                return Optional.of(Integer.parseInt(value.trim()));
            } catch (Exception exception) {
                return Optional.empty();
            }
        });
    }

    public synchronized void putString(String key, String value) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO app_settings(key, value)
                     VALUES (?, ?)
                     ON CONFLICT(key) DO UPDATE SET value = excluded.value
                     """)) {
            statement.setString(1, key);
            statement.setString(2, value == null ? "" : value);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel salvar as configuracoes do SQLite.", exception);
        }
    }

    public synchronized void putInt(String key, int value) {
        putString(key, Integer.toString(value));
    }

    public String getStorageLabel() {
        return databaseManager.getDatabaseFile().toString();
    }

    private String remoteDirectoryKey(String profileId) {
        return "browser.last_remote_directory." + profileId;
    }
}
