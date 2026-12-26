import java.util.Objects;

// Immutable snapshot: who made it, when, why, which commit came before, and the file tree.
public final class Commit {

    private final String id;
    private final String message;
    private final String author;
    private final long timestamp;
    private final Commit parent; // null for the first commit
    private final Node root;

    public Commit(String id, String message, String author, long timestamp, Commit parent, Node root) {
        this.id = Objects.requireNonNull(id, "id cannot be null");
        this.message = Objects.requireNonNull(message, "message cannot be null");
        this.author = Objects.requireNonNull(author, "author cannot be null");
        this.timestamp = timestamp;
        this.parent = parent; // may be null
        this.root = Objects.requireNonNull(root, "root cannot be null");
    }

    public String getId() {
        return id;
    }

    public String getMessage() {
        return message;
    }

    public String getAuthor() {
        return author;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public Commit getParent() {
        return parent;
    }

    public Node getRoot() {
        return root;
    }

    @Override
    public String toString() {
        return "Commit[id=" + id + ", author=" + author + ", message=" + message + "]";
    }
}
