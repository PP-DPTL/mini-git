import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class Main {

    public static void main(String[] args) {
        //testCommit();
        //testController();
        testDiff();
    }

    private static void testCommit(){
        Node root = null;   
        RBtree tree = new RBtree();

        Blob a = new Blob("hello There");
        Blob b = new Blob("hello");
        System.out.println("Equal blobs: " + a.equals(b)
                + ", same id: " + a.getId().equals(b.getId()));

        // Insert many keys, including ascending ones, which force rotations
        for (int i = 1; i <= 20; i++) {
            root = tree.put(root, "file" + i + ".txt", new Blob("contents " + i));
        }
        printTree(root, "");

        // Lookup
        System.out.println("get file7: " + tree.get(root, "file7.txt"));
        System.out.println("get missing: " + tree.get(root, "NoFile.txt"));   // expect null

        // Overwrite an existing key
        root = tree.put(root, "file7.txt", new Blob("changed"));
        System.out.println("after overwrite: " + tree.get(root, "file7.txt"));

        // Commit chain
        Commit first = new Commit("c1", "first commit", "Leonora",
                System.currentTimeMillis(), null, root);
        Commit second = new Commit("c2", "second commit", "Leonora",
                System.currentTimeMillis(), first, root);
        System.out.println(second + " parent: " + second.getParent());
        System.out.println("First commit has no parent: " + (first.getParent() == null));
    }

    // Tests the Controller: commit, log, getLastCommit and gitInit.
    private static void testController() {
        System.out.println("\n--- Controller ---");
        Controller git = new Controller();
        RBtree tree = new RBtree();
        System.out.println("Empty repo, last commit: " + git.getLastCommit());

        Map<String, String> files1 = new LinkedHashMap<>();
        files1.put("a.txt", "hello");
        files1.put("b.txt", "world");
        git.commit("first", "Tomas", files1);
        Commit c1 = git.getLastCommit();

        Map<String, String> files2 = new LinkedHashMap<>();
        files2.put("a.txt", "hello v2");
        git.commit("second", "Tomas", files2);
        Commit c2 = git.getLastCommit();

        System.out.println("log: " + git.log());
        System.out.println("c2 parent is c1: " + (c2.getParent() == c1));
        System.out.println("c1 a.txt: " + tree.get(c1.getRoot(), "a.txt"));
        System.out.println("c2 a.txt: " + tree.get(c2.getRoot(), "a.txt"));
        System.out.println("c2 b.txt (unchanged): " + tree.get(c2.getRoot(), "b.txt"));

        try {
            git.commit("empty", "Tomas", new HashMap<>());
        } catch (IllegalArgumentException e) {
            System.out.println("Empty commit rejected: " + e.getMessage());
        }

        git.gitInit();
        System.out.println("After gitInit, log: " + git.log());
    }

    private static void testDiff() {
        Controller c = new Controller();

        // Commit 1: a tree with 12 files
        c.commit("first", "me", Map.ofEntries(
        Map.entry("a.txt", "1"), Map.entry("b.txt", "2"), Map.entry("c.txt", "3"),
        Map.entry("d.txt", "4"), Map.entry("e.txt", "5"), Map.entry("f.txt", "6"),
        Map.entry("g.txt", "7"), Map.entry("h.txt", "8"),Map.entry("i.txt", "9"),
        Map.entry("j.txt", "10"), Map.entry("k.txt", "11"),Map.entry("l.txt", "12"),
        Map.entry("m.txt", "13"), Map.entry("n.txt", "14"),Map.entry("o.txt", "15")));
        Commit first = c.getLastCommit();

        // Commit 2: change two files
        Map<String, String> chegedFiles = new LinkedHashMap<>();
        chegedFiles.put("d.txt", "changed");
        chegedFiles.put("g.txt", "Also changed");
        c.commit("second", "me", chegedFiles);
        Commit second = c.getLastCommit();

        // 1. The diff should only mention d.txt and g.txt
        System.out.println("diff first -> second: " + c.diff(first, second));
        // expected: [modified d.txt, modified g.txt]

        // 2. The first commit has no parent, so everything is "added"
        System.out.println("diff null -> first:   " + c.diff(null, first));

        // 3. Same commit against itself: nothing changed
        System.out.println("diff second -> second: " + c.diff(second, second));
        // expected: []

        // 4. How many nodes of the new tree are the SAME object as in the old tree?
        RBtree t = new RBtree();
        int[] counts = new int[2]; // [0] = shared, [1] = total
        countShared(t, first.getRoot(), second.getRoot(), counts);
        System.out.println("shared nodes: " + counts[0] + " of " + counts[1]);
        // expected: only the nodes on the path to d.txt are new, the rest are shared
        TreeView.show("diff: " + c.diff(first, second), first, second);

    }
        // Visits every node in the new tree and checks if the old tree holds the very same object.
    private static void countShared(RBtree t, Node oldRoot, Node n, int[] counts) {
        if (n == null) return;
        counts[1]++;
        if (t.getNode(oldRoot, n.getKey()) == n) counts[0]++;
        countShared(t, oldRoot, n.getLeft(), counts);
        countShared(t, oldRoot, n.getRight(), counts);
    }

    // Prints keys in sorted order. Change key/value/left/right to your Node's names.
    private static void printTree(Node var1, String var2) {
      if (var1 != null) {
         printTree(var1.getRight(), var2 + "    ");
         System.out.println(var2 + var1.getKey() + (var1.isRed() ? " R" : " B"));
         printTree(var1.getLeft(), var2 + "    ");
      }
    }

}