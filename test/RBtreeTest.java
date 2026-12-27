import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import org.junit.jupiter.api.Test;

class RBtreeTest {
    private final RBtree tree = new RBtree();

    @Test
    void getReturnsWhatWasPut() {
        Node root = tree.put(null, "a.txt", new Blob("hello"));
        assertEquals(new Blob("hello"), tree.get(root,"a.txt"));
    }
    
    @Test
    void getOnEmptyTreeReturnsNull() {
        assertNull(tree.get(null, "a.txt"));
    }
    
    @Test
    void getMissingPathReturnsNull() {
        Node root = tree.put(null, "a.txt", new Blob("hello"));
        assertNull(tree.get(root, "b.txt"));
    }

    @Test
    void putSamePathOverwritesValue() {
        Node root = tree.put(null, "a.txt", new Blob("v1"));
        root = tree.put(root, "a.txt", new Blob("v2"));
        assertEquals(new Blob("v2"), tree.get(root, "a.txt"));
    }

    @Test
    void oldRootKeepsOldValue() {
        Node v1 = tree.put(null, "a.txt", new Blob("v1"));
        Node v2 = tree.put(v1, "a.txt", new Blob("v2"));
        assertEquals(new Blob("v1"), tree.get(v1, "a.txt"));
        assertEquals(new Blob("v2"), tree.get(v2, "a.txt"));
    }

    @Test
    void oldRootDoesNotSeeNewPaths() {
        Node v1 = tree.put(null, "a.txt", new Blob("a"));
        Node v2 = tree.put(v1, "b.txt", new Blob("b"));
        assertNull(tree.get(v1, "b.txt"));
        assertNotNull(tree.get(v2, "b.txt"));
    }

    @Test
    void puttingEqualBlobReturnsSameRoot() {
        Node root = tree.put(null, "a.txt", new Blob("hello"));
        root = tree.put(root, "b.txt", new Blob("world"));
        Node again = tree.put(root, "a.txt", new Blob("hello"));
        assertSame(root, again);
    }
        @Test
    void manyAscendingInsertsAreAllFound() {
        Node root = null;
        for (int i = 0; i < 1000; i++) {
            root = tree.put(root, String.format("file%04d.txt", i), new Blob("contents " + i));
        }
        for (int i = 0; i < 1000; i++) {
            assertEquals(new Blob("contents " + i), tree.get(root, String.format("file%04d.txt", i)));
        }
    }

    @Test
    void treeFollowsRedBlackRules() {
        Node root = null;
        for (int i = 0; i < 1000; i++) {
            root = tree.put(root, String.format("file%04d.txt", i), new Blob("contents " + i));
        }
        assertFalse(root.isRed(), "root must be black");
        blackHeight(root); // fails if a rule is broken
    }

    // Checks rules 1-3 from RBtree.java and returns the number of black nodes down to null.
    private int blackHeight(Node node) {
        if (node == null) return 0;
        assertFalse(isRed(node.getRight()), "red link on the right at " + node.getKey());
        assertFalse(node.isRed() && isRed(node.getLeft()), "two reds in a row at " + node.getKey());
        int left = blackHeight(node.getLeft());
        int right = blackHeight(node.getRight());
        assertEquals(left, right, "black height differs at " + node.getKey());
        return left + (node.isRed() ? 0 : 1);
    }

    private boolean isRed(Node node) {
        return node != null && node.isRed();
    }
}
