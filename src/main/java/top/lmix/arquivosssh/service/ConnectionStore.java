package top.lmix.arquivosssh.service;

import top.lmix.arquivosssh.model.AuthType;
import top.lmix.arquivosssh.model.ConnectionProfile;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ConnectionStore {

    private static final Comparator<ConnectionProfile> PROFILE_ORDER = Comparator
            .comparingLong(ConnectionProfile::getLastUsedEpochMillis)
            .reversed()
            .thenComparing(ConnectionProfile::displayName, String.CASE_INSENSITIVE_ORDER);

    private final DatabaseManager databaseManager;

    public ConnectionStore(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public synchronized List<ConnectionProfile> loadProfiles() {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT id, host, port, username, auth_type, secret, private_key_path, last_used_epoch_millis
                     FROM connection_profiles
                     ORDER BY last_used_epoch_millis DESC, username COLLATE NOCASE ASC, host COLLATE NOCASE ASC
                     """);
             ResultSet resultSet = statement.executeQuery()) {
            List<ConnectionProfile> profiles = new ArrayList<>();
            while (resultSet.next()) {
                profiles.add(new ConnectionProfile(
                        resultSet.getString("id"),
                        resultSet.getString("host"),
                        resultSet.getInt("port"),
                        resultSet.getString("username"),
                        parseAuthType(resultSet.getString("auth_type")),
                        resultSet.getString("secret"),
                        resultSet.getString("private_key_path"),
                        resultSet.getLong("last_used_epoch_millis")
                ));
            }
            profiles.sort(PROFILE_ORDER);
            return profiles;
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel carregar as conexoes do SQLite.", exception);
        }
    }

    public synchronized void upsert(ConnectionProfile profile) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO connection_profiles(
                         id, host, port, username, auth_type, secret, private_key_path, last_used_epoch_millis
                     ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                     ON CONFLICT(id) DO UPDATE SET
                         host = excluded.host,
                         port = excluded.port,
                         username = excluded.username,
                         auth_type = excluded.auth_type,
                         secret = excluded.secret,
                         private_key_path = excluded.private_key_path,
                         last_used_epoch_millis = excluded.last_used_epoch_millis
                     """)) {
            statement.setString(1, profile.getId());
            statement.setString(2, profile.getHost());
            statement.setInt(3, profile.getPort());
            statement.setString(4, profile.getUsername());
            statement.setString(5, profile.getAuthType().name());
            statement.setString(6, profile.getSecret());
            statement.setString(7, profile.getPrivateKeyPath());
            statement.setLong(8, profile.getLastUsedEpochMillis());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel salvar a conexao no SQLite.", exception);
        }
    }

    public synchronized void delete(String profileId) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM connection_profiles WHERE id = ?")) {
            statement.setString(1, profileId);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Nao foi possivel excluir a conexao do SQLite.", exception);
        }
    }

    public Path getStorageFile() {
        return databaseManager.getDatabaseFile();
    }

    private AuthType parseAuthType(String authTypeName) {
        try {
            return authTypeName == null ? AuthType.PASSWORD : AuthType.valueOf(authTypeName);
        } catch (IllegalArgumentException exception) {
            return AuthType.PASSWORD;
        }
    }
}
