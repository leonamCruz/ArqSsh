package top.lmix.arquivosssh.model;

public final class AppInfo {

    public static final String APP_NAME = "ArquivosSSH";
    public static final String VERSION = "1.0-SNAPSHOT";
    public static final String AUTHOR = "Leonam";

    private AppInfo() {
    }

    public static String aboutText() {
        return APP_NAME
                + "\nVersao: " + VERSION
                + "\nDesenvolvido para: " + AUTHOR
                + "\nCliente SSH/SFTP com arquivos, terminal, dashboard e snippets.";
    }
}
