package top.lmix.arquivosssh.model;

import java.util.Objects;

public final class CommandSnippet {

    private final String id;
    private final String name;
    private final String command;
    private final int displayOrder;

    public CommandSnippet(String id, String name, String command, int displayOrder) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = sanitize(name);
        this.command = command == null ? "" : command.strip();
        this.displayOrder = displayOrder;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getCommand() {
        return command;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    @Override
    public String toString() {
        return name;
    }

    private String sanitize(String value) {
        return value == null ? "" : value.trim();
    }
}
