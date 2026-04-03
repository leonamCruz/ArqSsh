package top.lmix.arquivosssh.model;

import java.util.Objects;

public final class ConnectionProfile {

    private final String id;
    private final String host;
    private final int port;
    private final String username;
    private final AuthType authType;
    private final String secret;
    private final String privateKeyPath;
    private final long lastUsedEpochMillis;

    public ConnectionProfile(String id,
                             String host,
                             int port,
                             String username,
                             AuthType authType,
                             String secret,
                             String privateKeyPath,
                             long lastUsedEpochMillis) {
        this.id = Objects.requireNonNull(id, "id");
        this.host = sanitize(host);
        this.port = port;
        this.username = sanitize(username);
        this.authType = Objects.requireNonNull(authType, "authType");
        this.secret = secret == null ? "" : secret;
        this.privateKeyPath = sanitize(privateKeyPath);
        this.lastUsedEpochMillis = lastUsedEpochMillis;
    }

    public String getId() {
        return id;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getUsername() {
        return username;
    }

    public AuthType getAuthType() {
        return authType;
    }

    public String getSecret() {
        return secret;
    }

    public String getPrivateKeyPath() {
        return privateKeyPath;
    }

    public long getLastUsedEpochMillis() {
        return lastUsedEpochMillis;
    }

    public String displayName() {
        return shortLabel() + " [" + authType + "]";
    }

    public String shortLabel() {
        return username + "@" + host + ":" + port;
    }

    @Override
    public String toString() {
        return displayName();
    }

    private String sanitize(String value) {
        return value == null ? "" : value.trim();
    }
}
