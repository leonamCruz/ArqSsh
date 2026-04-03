package top.lmix.arquivosssh.service;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpATTRS;
import com.jcraft.jsch.SftpException;
import top.lmix.arquivosssh.model.AuthType;
import top.lmix.arquivosssh.model.ConnectionProfile;
import top.lmix.arquivosssh.model.FileItem;
import top.lmix.arquivosssh.model.RemoteDirectoryListing;
import top.lmix.arquivosssh.model.ServerMetrics;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.Vector;

public class SshSftpService {

    private static final int CONNECT_TIMEOUT_MILLIS = 15_000;
    private static final Comparator<FileItem> FILE_ORDER = Comparator
            .comparing(FileItem::isDirectory)
            .reversed()
            .thenComparing(FileItem::getName, String.CASE_INSENSITIVE_ORDER);

    private Session session;
    private ChannelSftp channelSftp;
    private ConnectionProfile profile;
    private String homeDirectory;
    private JschTtyConnector terminalConnector;

    public synchronized void connect(ConnectionProfile profile) throws JSchException, SftpException {
        disconnect();

        JSch jsch = new JSch();
        if (profile.getAuthType() == AuthType.PRIVATE_KEY) {
            if (profile.getSecret().isBlank()) {
                jsch.addIdentity(profile.getPrivateKeyPath());
            } else {
                jsch.addIdentity(profile.getPrivateKeyPath(), profile.getSecret());
            }
        }

        Session newSession = jsch.getSession(profile.getUsername(), profile.getHost(), profile.getPort());
        newSession.setConfig("StrictHostKeyChecking", "no");
        if (profile.getAuthType() == AuthType.PASSWORD) {
            newSession.setPassword(profile.getSecret());
        }
        newSession.connect(CONNECT_TIMEOUT_MILLIS);

        ChannelSftp newChannel = (ChannelSftp) newSession.openChannel("sftp");
        newChannel.connect(CONNECT_TIMEOUT_MILLIS);

        this.session = newSession;
        this.channelSftp = newChannel;
        this.profile = profile;
        this.homeDirectory = newChannel.pwd();
    }

    public synchronized boolean isConnected() {
        return session != null && session.isConnected() && channelSftp != null && channelSftp.isConnected();
    }

    public synchronized String getHomeDirectory() {
        requireConnected();
        return homeDirectory;
    }

    public synchronized ConnectionProfile getProfile() {
        requireConnected();
        return profile;
    }

    public synchronized RemoteDirectoryListing listDirectory(String remoteDirectory) throws SftpException {
        requireConnected();
        String normalizedDirectory = resolveRemoteDirectory(remoteDirectory);
        Vector<ChannelSftp.LsEntry> entries = channelSftp.ls(normalizedDirectory);
        List<FileItem> items = new ArrayList<>();

        for (ChannelSftp.LsEntry entry : entries) {
            String name = entry.getFilename();
            if (".".equals(name) || "..".equals(name)) {
                continue;
            }
            SftpATTRS attrs = entry.getAttrs();
            items.add(FileItem.remote(
                    name,
                    joinRemotePath(normalizedDirectory, name),
                    attrs.isDir(),
                    attrs.getSize(),
                    Instant.ofEpochSecond(attrs.getMTime())
            ));
        }

        items.sort(FILE_ORDER);
        String parent = parentOf(normalizedDirectory);
        if (!normalizedDirectory.equals(parent)) {
            items.add(0, FileItem.parent(parent, false));
        }
        return new RemoteDirectoryListing(normalizedDirectory, items);
    }

    public synchronized void upload(Path localSource, String remoteDirectory) throws IOException, SftpException {
        requireConnected();
        if (!Files.exists(localSource)) {
            throw new IllegalArgumentException("O item local selecionado nao existe.");
        }
        String normalizedRemoteDirectory = resolveRemoteDirectory(remoteDirectory);
        uploadRecursive(localSource.toAbsolutePath().normalize(), normalizedRemoteDirectory);
    }

    public synchronized void download(String remoteSourcePath, Path localDirectory) throws IOException, SftpException {
        requireConnected();
        if (!Files.exists(localDirectory) || !Files.isDirectory(localDirectory)) {
            throw new IllegalArgumentException("O diretorio local de destino e invalido.");
        }
        String normalizedSource = normalizeRemotePath(remoteSourcePath);
        downloadRecursive(normalizedSource, localDirectory.toAbsolutePath().normalize());
    }

    public synchronized Path downloadFileToTemp(String remoteFilePath) throws IOException, SftpException {
        requireConnected();
        String normalizedPath = normalizeRemotePath(remoteFilePath);
        SftpATTRS attributes = channelSftp.stat(normalizedPath);
        if (attributes.isDir()) {
            throw new IllegalArgumentException("O caminho remoto informado e um diretorio.");
        }

        String fileName = fileNameOf(normalizedPath);
        String prefix = buildTempPrefix(fileName);
        String suffix = fileSuffixOf(fileName);
        Path tempFile = Files.createTempFile(prefix, suffix);
        tempFile.toFile().deleteOnExit();
        channelSftp.get(normalizedPath, tempFile.toString());
        return tempFile;
    }

    public synchronized void uploadFile(Path localFile, String remoteTargetFile) throws SftpException {
        requireConnected();
        String normalizedTarget = normalizeRemotePath(remoteTargetFile);
        ensureRemoteDirectoryExists(parentOf(normalizedTarget));
        channelSftp.put(localFile.toAbsolutePath().normalize().toString(), normalizedTarget, ChannelSftp.OVERWRITE);
    }

    public synchronized JschTtyConnector openTerminalConnector() throws JSchException, IOException {
        requireConnected();
        closeTerminalConnector();
        ChannelShell channelShell = (ChannelShell) session.openChannel("shell");
        channelShell.setPty(true);
        channelShell.setPtyType("xterm-256color", 160, 48, 0, 0);
        channelShell.setEnv("TERM", "xterm-256color");
        channelShell.setEnv("LANG", "C.UTF-8");
        channelShell.setEnv("LC_ALL", "C.UTF-8");
        channelShell.connect(CONNECT_TIMEOUT_MILLIS);
        terminalConnector = new JschTtyConnector(channelShell, profile.shortLabel());
        return terminalConnector;
    }

    public synchronized void closeTerminalConnector() {
        if (terminalConnector != null) {
            terminalConnector.close();
            terminalConnector = null;
        }
    }

    public synchronized String executeCommand(String command) throws JSchException, IOException {
        requireConnected();
        ChannelExec exec = (ChannelExec) session.openChannel("exec");
        ByteArrayOutputStream errorStream = new ByteArrayOutputStream();
        exec.setCommand(command);
        exec.setErrStream(errorStream);

        try (InputStream inputStream = exec.getInputStream()) {
            exec.connect(CONNECT_TIMEOUT_MILLIS);
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            while (true) {
                while (inputStream.available() > 0) {
                    int read = inputStream.read(buffer);
                    if (read < 0) {
                        break;
                    }
                    outputStream.write(buffer, 0, read);
                }
                if (exec.isClosed()) {
                    while (inputStream.available() > 0) {
                        int read = inputStream.read(buffer);
                        if (read < 0) {
                            break;
                        }
                        outputStream.write(buffer, 0, read);
                    }
                    break;
                }
                sleepQuietly(40);
            }

            String stderr = errorStream.toString(StandardCharsets.UTF_8);
            if (exec.getExitStatus() > 0) {
                if (!stderr.isBlank()) {
                    throw new IOException(stderr.strip());
                }
                throw new IOException("Comando remoto falhou com codigo " + exec.getExitStatus() + ".");
            }
            return outputStream.toString(StandardCharsets.UTF_8);
        } finally {
            exec.disconnect();
        }
    }

    public synchronized ServerMetrics fetchServerMetrics() throws JSchException, IOException {
        String output = executeCommand(metricsCommand());
        return parseMetrics(output);
    }

    public synchronized void delete(String remotePath) throws SftpException {
        requireConnected();
        String normalizedPath = normalizeRemotePath(remotePath);
        if ("/".equals(normalizedPath)) {
            throw new IllegalArgumentException("A raiz do servidor nao pode ser excluida.");
        }
        deleteRecursive(normalizedPath);
    }

    public synchronized void disconnect() {
        closeTerminalConnector();
        if (channelSftp != null) {
            try {
                channelSftp.disconnect();
            } catch (Exception ignored) {
                // Nada a fazer aqui.
            }
        }
        if (session != null) {
            try {
                session.disconnect();
            } catch (Exception ignored) {
                // Nada a fazer aqui.
            }
        }
        channelSftp = null;
        session = null;
        profile = null;
        homeDirectory = null;
    }

    public synchronized String resolveRemoteDirectory(String remoteDirectory) throws SftpException {
        requireConnected();
        String normalized = normalizeRemotePath(remoteDirectory);
        SftpATTRS attributes = channelSftp.stat(normalized);
        if (!attributes.isDir()) {
            throw new IllegalArgumentException("O caminho remoto informado nao e um diretorio.");
        }
        return normalized;
    }

    public synchronized String normalizeRemotePath(String remotePath) throws SftpException {
        requireConnected();
        if (remotePath == null || remotePath.isBlank()) {
            return channelSftp.pwd();
        }
        return channelSftp.realpath(remotePath);
    }

    public static String parentOf(String remotePath) {
        if (remotePath == null || remotePath.isBlank() || "/".equals(remotePath)) {
            return "/";
        }
        int lastSlash = remotePath.lastIndexOf('/');
        if (lastSlash <= 0) {
            return "/";
        }
        return remotePath.substring(0, lastSlash);
    }

    private void uploadRecursive(Path localSource, String remoteDirectory) throws IOException, SftpException {
        if (Files.isDirectory(localSource)) {
            String remoteTargetDirectory = joinRemotePath(remoteDirectory, localSource.getFileName().toString());
            ensureRemoteDirectoryExists(remoteTargetDirectory);
            try (Stream<Path> children = Files.list(localSource)) {
                for (Path child : children.sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER)).toList()) {
                    uploadRecursive(child, remoteTargetDirectory);
                }
            }
            return;
        }

        String remoteTargetFile = joinRemotePath(remoteDirectory, localSource.getFileName().toString());
        channelSftp.put(localSource.toString(), remoteTargetFile, ChannelSftp.OVERWRITE);
    }

    private void downloadRecursive(String remoteSourcePath, Path localDirectory) throws SftpException, IOException {
        SftpATTRS attributes = channelSftp.stat(remoteSourcePath);
        Path targetPath = localDirectory.resolve(fileNameOf(remoteSourcePath));

        if (attributes.isDir()) {
            Files.createDirectories(targetPath);
            Vector<ChannelSftp.LsEntry> entries = channelSftp.ls(remoteSourcePath);
            for (ChannelSftp.LsEntry entry : entries) {
                String name = entry.getFilename();
                if (".".equals(name) || "..".equals(name)) {
                    continue;
                }
                downloadRecursive(joinRemotePath(remoteSourcePath, name), targetPath);
            }
            return;
        }

        Files.createDirectories(targetPath.getParent());
        channelSftp.get(remoteSourcePath, targetPath.toString());
    }

    private void deleteRecursive(String remotePath) throws SftpException {
        SftpATTRS attributes = channelSftp.stat(remotePath);
        if (attributes.isDir()) {
            Vector<ChannelSftp.LsEntry> entries = channelSftp.ls(remotePath);
            for (ChannelSftp.LsEntry entry : entries) {
                String name = entry.getFilename();
                if (".".equals(name) || "..".equals(name)) {
                    continue;
                }
                deleteRecursive(joinRemotePath(remotePath, name));
            }
            channelSftp.rmdir(remotePath);
            return;
        }

        channelSftp.rm(remotePath);
    }

    private void ensureRemoteDirectoryExists(String remoteDirectory) throws SftpException {
        if (remoteDirectory == null || remoteDirectory.isBlank() || "/".equals(remoteDirectory)) {
            return;
        }

        String current = remoteDirectory.startsWith("/") ? "/" : "";
        for (String segment : remoteDirectory.split("/")) {
            if (segment == null || segment.isBlank()) {
                continue;
            }
            current = current.isEmpty() ? segment : joinRemotePath(current, segment);
            try {
                SftpATTRS attributes = channelSftp.stat(current);
                if (!attributes.isDir()) {
                    throw new IllegalArgumentException("O caminho remoto " + current + " nao e um diretorio.");
                }
            } catch (SftpException exception) {
                if (exception.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) {
                    channelSftp.mkdir(current);
                } else {
                    throw exception;
                }
            }
        }
    }

    private void requireConnected() {
        if (!isConnected()) {
            throw new IllegalStateException("Nao existe uma sessao SSH/SFTP ativa.");
        }
    }

    private String metricsCommand() {
        return """
                LC_ALL=C LANG=C bash <<'EOF'
                read -r _ user nice system idle iowait irq softirq steal guest guest_nice < /proc/stat
                total1=$((user + nice + system + idle + iowait + irq + softirq + steal))
                idle1=$((idle + iowait))
                sleep 0.2
                read -r _ user nice system idle iowait irq softirq steal guest guest_nice < /proc/stat
                total2=$((user + nice + system + idle + iowait + irq + softirq + steal))
                idle2=$((idle + iowait))
                diff_total=$((total2 - total1))
                diff_idle=$((idle2 - idle1))
                cpu_pct=0
                if [ "$diff_total" -gt 0 ]; then
                    cpu_pct=$((100 * (diff_total - diff_idle) / diff_total))
                fi
                awk '/^MemTotal:/ {total=$2} /^MemAvailable:/ {available=$2} END {printf "MEM=%d/%d\\n", (total - available) / 1024, total / 1024}' /proc/meminfo
                df -Pk / | awk 'NR==2 {printf "DISK=%d/%d\\n", $3 / 1024, $2 / 1024}'
                printf "CPU=%s\\n" "$cpu_pct"
                EOF
                """;
    }

    private ServerMetrics parseMetrics(String output) {
        double cpu = 0.0;
        long memUsed = 0L;
        long memTotal = 0L;
        long diskUsed = 0L;
        long diskTotal = 0L;

        for (String rawLine : output.split("\\R")) {
            String line = rawLine.trim();
            if (line.startsWith("CPU=")) {
                cpu = parseDouble(line.substring(4), 0.0);
                continue;
            }
            if (line.startsWith("MEM=")) {
                String[] parts = line.substring(4).split("/");
                if (parts.length == 2) {
                    memUsed = parseLong(parts[0], 0L);
                    memTotal = parseLong(parts[1], 0L);
                }
                continue;
            }
            if (line.startsWith("DISK=")) {
                String[] parts = line.substring(5).split("/");
                if (parts.length == 2) {
                    diskUsed = parseLong(parts[0], 0L);
                    diskTotal = parseLong(parts[1], 0L);
                }
            }
        }

        return new ServerMetrics(cpu, memUsed, memTotal, diskUsed, diskTotal);
    }

    private String joinRemotePath(String parent, String child) {
        if ("/".equals(parent)) {
            return "/" + child;
        }
        return parent + "/" + child;
    }

    private String fileNameOf(String remotePath) {
        int index = remotePath.lastIndexOf('/');
        if (index < 0) {
            return remotePath;
        }
        return remotePath.substring(index + 1);
    }

    private String fileSuffixOf(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            return ".tmp";
        }
        return fileName.substring(dotIndex);
    }

    private String buildTempPrefix(String fileName) {
        String baseName = fileName;
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex > 0) {
            baseName = fileName.substring(0, dotIndex);
        }
        String sanitized = baseName.replaceAll("[^a-zA-Z0-9_-]", "_");
        if (sanitized.length() < 3) {
            sanitized = "tmp_" + sanitized;
        }
        return "arquivosssh-" + sanitized + "-";
    }

    private long parseLong(String value, long defaultValue) {
        try {
            return Long.parseLong(value.trim());
        } catch (Exception exception) {
            return defaultValue;
        }
    }

    private double parseDouble(String value, double defaultValue) {
        try {
            return Double.parseDouble(value.trim());
        } catch (Exception exception) {
            return defaultValue;
        }
    }

    private void sleepQuietly(long millis) throws IOException {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Execucao remota interrompida.", exception);
        }
    }
}
