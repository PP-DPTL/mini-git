import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class BlobTest {
    @Test
    void sameContentsGiveSameId() {
        Blob a = new Blob("Hello, World!");
        Blob b = new Blob("Hello, World!");
        assertEquals(a.getId(), b.getId());
        assertEquals(a, b);
        assertNotSame(a, b);
    }

    @Test
    void differentContentsAreNotEqual() {
        assertNotEquals(new Blob("hello"), new Blob("world"));
    }

    @Test
    void sameHashButDifferentContentsAreNotEqual() {
        // "Aa" and "BB" have the same Java hashCode, so their ids collide
        Blob a = new Blob("Aa");
        Blob b = new Blob("BB");
        assertEquals(a.getId(), b.getId());
        assertNotEquals(a, b);
    }

    @Test
    void nullContentsAreRejected() {
        assertThrows(NullPointerException.class, () -> new Blob(null));
    }

    @Test
    void getContentsReturnsContents() {
        assertEquals("hello", new Blob("hello").getContents());
    }
}
