import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

class ControllerTest {
    private final Controller git = new Controller();
    private final RBtree tree = new RBtree();

    @Test
    void newRepoHasNoCommits() {
        assertNull(git.getLastCommit());
        assertTrue(git.log().isEmpty());
    }

    @Test
    void commitStoresMessageAndAuthor() {
        git.commit("first", "Tomas", Map.of("a.txt", "hello"));
        Commit c = git.getLastCommit();
        assertEquals("first", c.getMessage());
        assertEquals("Tomas", c.getAuthor());
        assertNull(c.getParent());
    }

    @Test
    void logIsNewestFirstAndFollowsParents() {
        git.commit("first", "Tomas", Map.of("a.txt", "1"));
        git.commit("second", "Tomas", Map.of("a.txt", "2"));
        git.commit("third", "Tomas", Map.of("a.txt", "3"));

        List<Commit> log = git.log();
        assertEquals(3, log.size());
        assertEquals("third", log.get(0).getMessage());
        assertEquals("second", log.get(1).getMessage());
        assertEquals("first", log.get(2).getMessage());
        assertSame(log.get(1), log.get(0).getParent());
        assertSame(log.get(2), log.get(1).getParent());
    }

    @Test
    void oldCommitKeepsOldContents() {
        git.commit("first", "Tomas", Map.of("a.txt", "hello"));
        Commit c1 = git.getLastCommit();
        git.commit("second", "Tomas", Map.of("a.txt", "hello v2"));
        Commit c2 = git.getLastCommit();

        assertEquals("hello", tree.get(c1.getRoot(), "a.txt").getContents());
        assertEquals("hello v2", tree.get(c2.getRoot(), "a.txt").getContents());
    }

    @Test
    void unchangedFileIsKeptInNextCommit() {
        git.commit("first", "Tomas", Map.of("a.txt", "hello", "b.txt", "world"));
        git.commit("second", "Tomas", Map.of("a.txt", "hello v2"));

        Node root = git.getLastCommit().getRoot();
        assertEquals("world", tree.get(root, "b.txt").getContents());
    }

    @Test
    void emptyCommitIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> git.commit("empty", "Tomas", new HashMap<>()));
        assertNull(git.getLastCommit());
    }

    @Test
    void gitInitClearsHistory() {
        git.commit("first", "Tomas", Map.of("a.txt", "hello"));
        git.gitInit();
        assertNull(git.getLastCommit());
        assertTrue(git.log().isEmpty());
    }

    @Disabled("bug: failed commit leaks files")
    @Test
    void failedCommitLeavesNoFilesBehind() {
        Map<String, String> bad = new LinkedHashMap<>();
        bad.put("a.txt", "hello");
        bad.put("b.txt", null);
        assertThrows(NullPointerException.class, () -> git.commit("bad", "Tomas", bad));

        git.commit("good", "Tomas", Map.of("c.txt", "ok"));
        assertNull(tree.get(git.getLastCommit().getRoot(), "a.txt"));
    }
}