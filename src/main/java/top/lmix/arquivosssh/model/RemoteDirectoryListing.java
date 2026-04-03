package top.lmix.arquivosssh.model;

import java.util.List;
import java.util.Objects;

public final class RemoteDirectoryListing {

    private final String directory;
    private final List<FileItem> items;

    public RemoteDirectoryListing(String directory, List<FileItem> items) {
        this.directory = Objects.requireNonNull(directory, "directory");
        this.items = List.copyOf(items);
    }

    public String getDirectory() {
        return directory;
    }

    public List<FileItem> getItems() {
        return items;
    }
}
