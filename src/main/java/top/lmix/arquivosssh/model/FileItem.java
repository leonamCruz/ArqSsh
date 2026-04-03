package top.lmix.arquivosssh.model;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;

public final class FileItem {

    private final String name;
    private final String fullPath;
    private final boolean directory;
    private final boolean local;
    private final boolean parentLink;
    private final long size;
    private final Instant modifiedAt;

    public FileItem(String name,
                    String fullPath,
                    boolean directory,
                    boolean local,
                    boolean parentLink,
                    long size,
                    Instant modifiedAt) {
        this.name = Objects.requireNonNull(name, "name");
        this.fullPath = Objects.requireNonNull(fullPath, "fullPath");
        this.directory = directory;
        this.local = local;
        this.parentLink = parentLink;
        this.size = size;
        this.modifiedAt = modifiedAt;
    }

    public static FileItem local(Path path, boolean directory, long size, Instant modifiedAt) {
        Path normalized = path.toAbsolutePath().normalize();
        String fileName = normalized.getFileName() == null ? normalized.toString() : normalized.getFileName().toString();
        return new FileItem(fileName, normalized.toString(), directory, true, false, size, modifiedAt);
    }

    public static FileItem remote(String name, String fullPath, boolean directory, long size, Instant modifiedAt) {
        return new FileItem(name, fullPath, directory, false, false, size, modifiedAt);
    }

    public static FileItem parent(String parentPath, boolean local) {
        return new FileItem("..", parentPath, true, local, true, 0L, Instant.EPOCH);
    }

    public String getName() {
        return name;
    }

    public String getFullPath() {
        return fullPath;
    }

    public boolean isDirectory() {
        return directory;
    }

    public boolean isLocal() {
        return local;
    }

    public boolean isParentLink() {
        return parentLink;
    }

    public long getSize() {
        return size;
    }

    public Instant getModifiedAt() {
        return modifiedAt;
    }

    public String iconGlyph() {
        if (parentLink) {
            return "↩";
        }
        return directory ? "📁" : "📄";
    }

    public String displayName() {
        if (parentLink) {
            return "..";
        }
        return (directory ? "[DIR] " : "[FILE] ") + name;
    }
}
