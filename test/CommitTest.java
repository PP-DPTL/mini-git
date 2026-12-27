import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CommitTest {
    private final Node root = new RBtree().put(null, "a.txt", new Blob("hello"));

    @Test
    void firstCommitMayHaveNoParent() {
        Commit c = new Commit("c1", "first", "Tomas", 0L, null, root);
        assertNull(c.getParent());
        assertSame(root, c.getRoot());
    }

    @Test
    void commitKeepsItsParent() {
        Commit first = new Commit("c1", "first", "Tomas", 0L, null, root);
        Commit second = new Commit("c2", "second", "Tomas", 1L, first, root);
        assertSame(first, second.getParent());
    }

    @Test
    void nullFieldsAreRejected() {
        assertThrows(NullPointerException.class, () -> new Commit(null, "m", "a", 0L, null, root));
        assertThrows(NullPointerException.class, () -> new Commit("id", null, "a", 0L, null, root));
        assertThrows(NullPointerException.class, () -> new Commit("id", "m", null, 0L, null, root));
        assertThrows(NullPointerException.class, () -> new Commit("id", "m", "a", 0L, null, null));
    }
}
