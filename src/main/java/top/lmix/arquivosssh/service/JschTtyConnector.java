package top.lmix.arquivosssh.service;

import com.jcraft.jsch.ChannelShell;
import com.techsenger.jeditermfx.core.TtyConnector;
import com.techsenger.jeditermfx.core.util.TermSize;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class JschTtyConnector implements TtyConnector, AutoCloseable {

    private final ChannelShell channelShell;
    private final InputStream inputStream;
    private final OutputStream outputStream;
    private final InputStreamReader reader;
    private final String name;
    private volatile boolean closed;

    public JschTtyConnector(ChannelShell channelShell, String name) throws IOException {
        this.channelShell = Objects.requireNonNull(channelShell, "channelShell");
        this.inputStream = channelShell.getInputStream();
        this.outputStream = channelShell.getOutputStream();
        this.reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8);
        this.name = name == null || name.isBlank() ? "ssh" : name.trim();
    }

    @Override
    public int read(char[] buffer, int offset, int length) throws IOException {
        int read = reader.read(buffer, offset, length);
        if (read < 0) {
            closed = true;
        }
        return read;
    }

    @Override
    public synchronized void write(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0) {
            return;
        }
        outputStream.write(bytes);
        outputStream.flush();
    }

    @Override
    public synchronized void write(String string) throws IOException {
        if (string == null || string.isEmpty()) {
            return;
        }
        outputStream.write(string.getBytes(StandardCharsets.UTF_8));
        outputStream.flush();
    }

    public synchronized void sendLine(String command) throws IOException {
        if (command == null) {
            return;
        }
        write(command.endsWith("\n") ? command : command + "\n");
    }

    @Override
    public boolean isConnected() {
        return !closed && channelShell.isConnected();
    }

    @Override
    public void resize(TermSize termSize) {
        if (termSize == null || closed || !channelShell.isConnected()) {
            return;
        }
        int columns = Math.max(20, termSize.getColumns());
        int rows = Math.max(5, termSize.getRows());
        channelShell.setPtySize(columns, rows, 0, 0);
    }

    @Override
    public int waitFor() throws InterruptedException {
        while (isConnected()) {
            Thread.sleep(100L);
        }
        return Math.max(channelShell.getExitStatus(), 0);
    }

    @Override
    public boolean ready() throws IOException {
        return inputStream.available() > 0 || reader.ready();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public void close() {
        closed = true;
        try {
            reader.close();
        } catch (IOException ignored) {
            // Nada a fazer aqui.
        }
        try {
            outputStream.close();
        } catch (IOException ignored) {
            // Nada a fazer aqui.
        }
        if (channelShell.isConnected()) {
            channelShell.disconnect();
        }
    }
}
