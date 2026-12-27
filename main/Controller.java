import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// The repository. Each commit points to the root of its own tree of blobs.
// RBtree.put never changes old nodes, so a new commit shares every unchanged node with the old one.
class Controller implements IController {

    private final RBtree tree = new RBtree();
    private Commit lastCommit;  // newest commit, null while the repository is empty
    private Node currentRoot;   // root of the newest tree, null while the repository is empty

    Controller() {
        gitInit();
    }

    // Starts an empty repository: no commits and no files.
    @Override
    public void gitInit() {
        lastCommit = null;
        currentRoot = null;
    }

    // files: path -> contents of every file that changed in this commit.
    
    public void commit(String message, String author, Map<String, String> files) {
        if (files.isEmpty()) {
            throw new IllegalArgumentException("A commit needs at least one changed file");
        }
        for (Map.Entry<String, String> file : files.entrySet()) {
            String path = file.getKey();
            Blob blob = new Blob(file.getValue());
            add(path, blob);
        }
        Commit parent = lastCommit;
        lastCommit = new Commit(makeId(message, author), message, author,
                System.currentTimeMillis(), parent, currentRoot);
    }

    // Puts one blob in the tree. put returns a new root and never changes old nodes,
    // so older commits still point to their own root.
    private void add(String path, Blob blob) {
        currentRoot = tree.put(currentRoot, path, blob);
    }

    public Commit getLastCommit() {
        return lastCommit;
    }

    // All commits, newest first, following parent.
    public List<Commit> log() {
        List<Commit> result = new ArrayList<>();
        Commit current = lastCommit;
        while (current != null) {
            result.add(current);
            current = current.getParent();
        }
        return result;
    }

    private String makeId(String message, String author) {
        String parentId = (lastCommit == null) ? "" : lastCommit.getId();
        String text = message + author + parentId + System.nanoTime();
        return Integer.toHexString(text.hashCode());
    }

    // Compares two commits. Returns lines like "added a.txt", "removed b.txt", "modified c.txt".
    // older may be null (first commit): then every file shows as added.
    public List<String> diff(Commit older, Commit newer) {
        Node oldRoot = (older == null) ? null : older.getRoot();
        Node newRoot = (newer == null) ? null : newer.getRoot();
        List<String> result = new ArrayList<>();
        findRemovedAndModified(oldRoot, newRoot, result);
        findAdded(oldRoot, newRoot, result);
        return result;
    }

    // Walk the old tree, look each key up in the new tree.
    private void findRemovedAndModified(Node a, Node newRoot, List<String> result) {
        if (a == null) return;

        Node other = tree.getNode(newRoot, a.getKey());
        if (other == a) return;   // same object in memory: whole subtree shared, stop

        if (other == null) {
            result.add("removed " + a.getKey());
        } else if (!a.getValue().equals(other.getValue())) {
            result.add("modified " + a.getKey());
        }
        findRemovedAndModified(a.getLeft(), newRoot, result);
        findRemovedAndModified(a.getRight(), newRoot, result);
    }

    // Walk the new tree, report keys that are missing from the old tree.
    private void findAdded(Node oldRoot, Node b, List<String> result) {
        if (b == null) return;

        Node other = tree.getNode(oldRoot, b.getKey());
        if (other == b) return;   // same object in memory: whole subtree shared, stop

        if (other == null) {
            result.add("added " + b.getKey());
        }
        findAdded(oldRoot, b.getLeft(), result);
        findAdded(oldRoot, b.getRight(), result);
    }
}
