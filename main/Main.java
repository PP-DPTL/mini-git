import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class Main {

    public static void main(String[] args) {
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

        testController();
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

    // Prints keys in sorted order. Change key/value/left/right to your Node's names.
    private static void printTree(Node var1, String var2) {
      if (var1 != null) {
         printTree(var1.getRight(), var2 + "    ");
         System.out.println(var2 + var1.getKey() + (var1.isRed() ? " R" : " B"));
         printTree(var1.getLeft(), var2 + "    ");
      }
    }
}