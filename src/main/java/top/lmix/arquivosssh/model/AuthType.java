package top.lmix.arquivosssh.model;

public enum AuthType {
    PASSWORD("Senha"),
    PRIVATE_KEY("Chave privada");

    private final String label;

    AuthType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean usesPrivateKey() {
        return this == PRIVATE_KEY;
    }

    @Override
    public String toString() {
        return label;
    }
}
