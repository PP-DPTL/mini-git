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
}
