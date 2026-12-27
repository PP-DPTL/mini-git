import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

// Evaluation: builds a generated history through Controller and prints one table with
//   - memory held by all versions (shared objects counted once) against one full copy per commit
//   - nodes the diff reads between a commit and its parent, against a walk of both whole trees
//
// Nothing is copied for real: the size of a full copy is the sum of what each version reaches.
// Bytes are estimates for 64-bit HotSpot with compressed references and ASCII text.
// They cover nodes, blobs and their strings, not the Commit objects, which both designs need.
public final class Evidence {

    // The history. A fixed seed makes every run produce the same table.
    private static final long SEED = 42;
    private static final int COMMITS = 1000;
    private static final int INITIAL_FILES = 200;
    private static final int MAX_CHANGES = 5;             // files touched per commit: 1..MAX_CHANGES
    private static final double NEW_FILE_CHANCE = 0.10;   // per touched file
    private static final int MIN_LENGTH = 200;            // characters per file
    private static final int MAX_LENGTH = 2000;
    private static final int[] CHECKPOINTS = {1, 10, 100, 500, COMMITS};

    public static void main(String[] args) {
        printTable(generateHistory());
    }

    // ---------------------------------------------------------------------
    // History
    // ---------------------------------------------------------------------

    // Returns the commits oldest first. Files are only added or changed,
    // because the repository cannot remove them yet.
    private static List<Commit> generateHistory() {
        Random random = new Random(SEED);
        Controller git = new Controller();
        List<String> paths = new ArrayList<>();
        List<Commit> history = new ArrayList<>();

        for (int revision = 1; revision <= COMMITS; revision++) {
            Map<String, String> files = new LinkedHashMap<>();
            if (revision == 1) {
                for (int i = 0; i < INITIAL_FILES; i++) {
                    addFile(files, paths, random, revision);
                }
            } else {
                int changes = 1 + random.nextInt(MAX_CHANGES);
                for (int i = 0; i < changes; i++) {
                    if (random.nextDouble() < NEW_FILE_CHANCE) {
                        addFile(files, paths, random, revision);
                    } else {
                        String path = paths.get(random.nextInt(paths.size()));
                        files.put(path, contents(path, revision, random));
                    }
                }
            }
            git.commit("commit " + revision, "evidence", files);
            history.add(git.getLastCommit());
        }
        return history;
    }

    // The random directory spreads new paths over the whole key range.
    private static void addFile(Map<String, String> files, List<String> paths,
                                Random random, int revision) {
        String path = "dir" + random.nextInt(20) + "/file" + paths.size() + ".txt";
        paths.add(path);
        files.put(path, contents(path, revision, random));
    }

    // Starts with path and revision, so a change always gives new contents.
    private static String contents(String path, int revision, Random random) {
        int length = MIN_LENGTH + random.nextInt(MAX_LENGTH - MIN_LENGTH + 1);
        StringBuilder text = new StringBuilder(path).append('@').append(revision).append('\n');
        while (text.length() < length) {
            text.append((char) ('a' + random.nextInt(26)));
        }
        return text.toString();
    }

    // ---------------------------------------------------------------------
    // Memory
    // ---------------------------------------------------------------------

    // Running totals. An object is counted the first time it is added to this Footprint.
    private static final class Footprint {
        private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        long nodes;
        long bytes;

        // A node that was seen before has an already counted subtree, so we stop there.
        void add(Node node) {
            if (node == null || !seen.add(node)) return;
            nodes++;
            bytes += 32;                       // Node: 4 references + boolean
            addString(node.getKey());
            Blob blob = node.getValue();
            if (seen.add(blob)) {
                bytes += 24;                   // Blob: 2 references
                addString(blob.getId());
                addString(blob.getContents());
            }
            add(node.getLeft());
            add(node.getRight());
        }

        private void addString(String s) {
            if (seen.add(s)) {
                // String object (24) + its byte[] (16 header + length, rounded up to 8)
                bytes += 24 + ((16 + s.length() + 7) / 8) * 8;
            }
        }
    }

    // ---------------------------------------------------------------------
    // Diff
    // ---------------------------------------------------------------------

    // One step of a sorted walk: a whole subtree not yet opened, or a node's own entry.
    private record Item(Node node, boolean whole) { }

    // changed: the paths that differ. visited: how many node objects the diff read.
    private record Diff(Set<String> changed, int visited) { }

    // Walks both trees in key order at the same time. When the next thing on both
    // sides is the very same subtree (==), it is dropped without being read.
    // This also works when rotations have given the two trees different shapes.
    private static Diff diff(Node oldRoot, Node newRoot) {
        Set<String> changed = new TreeSet<>();
        Set<Node> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Item> a = new ArrayDeque<>();
        Deque<Item> b = new ArrayDeque<>();
        pushSubtree(a, oldRoot);
        pushSubtree(b, newRoot);

        while (!a.isEmpty() || !b.isEmpty()) {
            Item x = a.peek();
            Item y = b.peek();

            if (x != null && y != null && x.whole() && y.whole() && x.node() == y.node()) {
                a.pop();
                b.pop();
                continue;
            }
            if (x != null) visited.add(x.node());
            if (y != null) visited.add(y.node());

            if (x != null && x.whole() && y != null && y.whole()) {
                // Open the subtree with the larger root key first, since the other one
                // may be inside it. Equal keys: open both.
                int cmp = x.node().getKey().compareTo(y.node().getKey());
                if (cmp >= 0) open(a);
                if (cmp <= 0) open(b);
            } else if (x != null && x.whole()) {
                open(a);
            } else if (y != null && y.whole()) {
                open(b);
            } else {
                // Two single entries (or one side is finished): an ordinary merge step.
                int cmp = x == null ? 1
                        : y == null ? -1
                        : x.node().getKey().compareTo(y.node().getKey());
                if (cmp < 0) {
                    changed.add(a.pop().node().getKey());        // removed
                } else if (cmp > 0) {
                    changed.add(b.pop().node().getKey());        // added
                } else {
                    a.pop();
                    b.pop();
                    if (!x.node().getValue().equals(y.node().getValue())) {
                        changed.add(x.node().getKey());          // modified
                    }
                }
            }
        }
        return new Diff(changed, visited.size());
    }

    private static void pushSubtree(Deque<Item> stack, Node node) {
        if (node != null) stack.push(new Item(node, true));
    }

    // Replaces the subtree on top with left, own entry, right (left ends up on top).
    private static void open(Deque<Item> stack) {
        Node node = stack.pop().node();
        pushSubtree(stack, node.getRight());
        stack.push(new Item(node, false));
        pushSubtree(stack, node.getLeft());
    }

    // Brute force over every file, used only to check the diff above.
    private static Set<String> expectedChanges(Node oldRoot, Node newRoot) {
        Map<String, Blob> before = new TreeMap<>();
        Map<String, Blob> after = new TreeMap<>();
        collect(oldRoot, before);
        collect(newRoot, after);
        Set<String> paths = new TreeSet<>(before.keySet());
        paths.addAll(after.keySet());
        paths.removeIf(path -> Objects.equals(before.get(path), after.get(path)));
        return paths;
    }

    private static void collect(Node node, Map<String, Blob> files) {
        if (node == null) return;
        collect(node.getLeft(), files);
        files.put(node.getKey(), node.getValue());
        collect(node.getRight(), files);
    }

    // ---------------------------------------------------------------------
    // Table
    // ---------------------------------------------------------------------

    // One row per checkpoint. Memory is the total up to that commit,
    // diff numbers are over all parent -> child pairs up to that commit.
    private static void printTable(List<Commit> history) {
        Footprint shared = new Footprint();
        long copiedNodes = 0;
        long copiedBytes = 0;
        long visitedSum = 0;
        long fullWalkSum = 0;
        int visitedMax = 0;
        long previousSize = 0;
        int checkpoint = 0;

        System.out.printf("History: %d commits, %d initial files, seed %d%n%n",
                COMMITS, INITIAL_FILES, SEED);
        System.out.println("|         |       |     Tree nodes      |          Memory (MiB)       | Nodes per diff with parent |");
        System.out.println("| Commits | Files |  shared |    copies |  shared |    copies | ratio |   mean |  max | full walk |");
        System.out.println("|--------:|------:|--------:|----------:|--------:|----------:|------:|-------:|-----:|----------:|");

        for (int i = 0; i < history.size(); i++) {
            Commit commit = history.get(i);
            Node root = commit.getRoot();

            // What this version would cost on its own, and what it adds when sharing.
            Footprint copy = new Footprint();
            copy.add(root);
            copiedNodes += copy.nodes;
            copiedBytes += copy.bytes;
            shared.add(root);

            if (commit.getParent() != null) {
                Node parentRoot = commit.getParent().getRoot();
                Diff diff = diff(parentRoot, root);
                if (!diff.changed().equals(expectedChanges(parentRoot, root))) {
                    throw new IllegalStateException("Wrong diff at commit " + (i + 1));
                }
                visitedSum += diff.visited();
                visitedMax = Math.max(visitedMax, diff.visited());
                fullWalkSum += previousSize + copy.nodes;
            }
            previousSize = copy.nodes;

            if (checkpoint < CHECKPOINTS.length && i + 1 == CHECKPOINTS[checkpoint]) {
                checkpoint++;
                String mean = i == 0 ? "-" : format("%.1f", (double) visitedSum / i);
                String max = i == 0 ? "-" : String.valueOf(visitedMax);
                String fullWalk = i == 0 ? "-" : format("%.1f", (double) fullWalkSum / i);
                System.out.println(format("| %7d | %5d | %7d | %9d | %7.2f | %9.2f | %5.1f | %6s | %4s | %9s |",
                        i + 1, copy.nodes, shared.nodes, copiedNodes,
                        mib(shared.bytes), mib(copiedBytes),
                        (double) copiedBytes / shared.bytes,
                        mean, max, fullWalk));
            }
        }
    }

    // Locale.ROOT gives a decimal point on every machine.
    private static String format(String pattern, Object... values) {
        return String.format(Locale.ROOT, pattern, values);
    }

    private static double mib(long bytes) {
        return bytes / (1024.0 * 1024.0);
    }
}