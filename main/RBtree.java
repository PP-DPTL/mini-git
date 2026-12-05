// A persistent left-leaning red-black tree (LLRB) that maps path -> Blob.
//
// "Persistent" means: no method ever changes an existing Node. Every change
// builds new nodes along the path from the root and returns a NEW root.
// The old root (e.g. an older commit's tree) stays exactly as it was, and
// the new tree shares every node that did not change.
//
// "Left-leaning red-black" rules (Sedgewick's version, simpler than classic RB):
//   1. A red link can only be a LEFT child.
//   2. No node has two red links in a row (red parent with red child).
//   3. Every path from the root to null passes the same number of BLACK nodes.
//   4. The root is always black.
// Together these keep the tree balanced: depth is at most ~2 * log2(n).
//
// The class has no fields: it is just a toolbox of algorithms (see the diagram).
public class RBtree {

    // ---------------------------------------------------------------------
    // get
    // ---------------------------------------------------------------------
    // get(root, desktop/readme.txt)
    // Returns the Blob stored at path, or null if the path is not in the tree.
    public Blob get(Node root, String path) {
        Node node = root;
        while (node != null) {
            int cmp = path.compareTo(node.getKey());
            if (cmp < 0) {
                node = node.getLeft();
            } else if (cmp > 0) {
                node = node.getRight();
            } else {
                return node.getValue();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // put
    // ---------------------------------------------------------------------

    // Adds or replaces path -> blob. Returns the new root.
    // If nothing actually changes (same blob already stored), the SAME root
    // object is returned, so an unchanged commit can share the whole tree.
    public Node put(Node root, String path, Blob blob) {
        Node newRoot = put0(root, path, blob);
        return makeBlack(newRoot);
    }

    private Node put0(Node h, String path, Blob blob) {
        if (h == null) {
            // New nodes are always red: they join the node above them.
            return new Node(path, blob, null, null, Node.RED);
        }

        int cmp = path.compareTo(h.getKey());
        if (cmp < 0) {
            Node newLeft = put0(h.getLeft(), path, blob);
            if (newLeft == h.getLeft()) return h;      // nothing changed below
            h = withLeft(h, newLeft);
        } else if (cmp > 0) {
            Node newRight = put0(h.getRight(), path, blob);
            if (newRight == h.getRight()) return h;    // nothing changed below
            h = withRight(h, newRight);
        } else {
            if (h.getValue().equals(blob)) return h;   // same contents: reuse
            return new Node(h.getKey(), blob, h.getLeft(), h.getRight(), h.getColor());
        }

        return balance(h);
    }

    // ---------------------------------------------------------------------
    // Balancing helpers. Each one returns NEW nodes instead of changing h.
    // ---------------------------------------------------------------------

    // Fixes the red-black rules at h on the way back up.
    private Node balance(Node h) {
        if (isRed(h.getRight()) && !isRed(h.getLeft()))            h = rotateLeft(h);   // rule 1
        if (isRed(h.getLeft()) && isRed(h.getLeft().getLeft()))    h = rotateRight(h);  // rule 2
        if (isRed(h.getLeft()) && isRed(h.getRight()))             h = flipColors(h);   // split
        return h;
    }

    //     h                x
    //    / \              / \
    //   a   x     ==>    h   c
    //      / \          / \
    //     b   c        a   b
    private Node rotateLeft(Node h) {
        Node x = h.getRight();
        Node newH = new Node(h.getKey(), h.getValue(), h.getLeft(), x.getLeft(), Node.RED);
        return new Node(x.getKey(), x.getValue(), newH, x.getRight(), h.getColor());
    }

    //       h            x
    //      / \          / \
    //     x   c   ==>  a   h
    //    / \              / \
    //   a   b            b   c
    private Node rotateRight(Node h) {
        Node x = h.getLeft();
        Node newH = new Node(h.getKey(), h.getValue(), x.getRight(), h.getRight(), Node.RED);
        return new Node(x.getKey(), x.getValue(), x.getLeft(), newH, h.getColor());
    }

    // Flips the color of h and both of its children.
    private Node flipColors(Node h) {
        Node l = withColor(h.getLeft(), !h.getLeft().getColor());
        Node r = withColor(h.getRight(), !h.getRight().getColor());
        return new Node(h.getKey(), h.getValue(), l, r, !h.getColor());
    }

    // Makes sure h.left or one of its children is red (used when going left in remove).
    private Node moveRedLeft(Node h) {
        h = flipColors(h);
        if (isRed(h.getRight().getLeft())) {
            h = withRight(h, rotateRight(h.getRight()));
            h = rotateLeft(h);
            h = flipColors(h);
        }
        return h;
    }

    // Makes sure h.right or one of its children is red (used when going right in remove).
    private Node moveRedRight(Node h) {
        h = flipColors(h);
        if (isRed(h.getLeft().getLeft())) {
            h = rotateRight(h);
            h = flipColors(h);
        }
        return h;
    }

    // ---------------------------------------------------------------------
    // Small "copy with one thing changed" helpers.
    // ---------------------------------------------------------------------

    private boolean isRed(Node x) {
        return x != null && x.getColor() == Node.RED;
    }

    private Node makeBlack(Node x) {
        if (x == null || x.getColor() == Node.BLACK) return x;
        return withColor(x, Node.BLACK);
    }

    private Node withColor(Node h, boolean color) {
        return new Node(h.getKey(), h.getValue(), h.getLeft(), h.getRight(), color);
    }

    private Node withLeft(Node h, Node left) {
        return new Node(h.getKey(), h.getValue(), left, h.getRight(), h.getColor());
    }

    private Node withRight(Node h, Node right) {
        return new Node(h.getKey(), h.getValue(), h.getLeft(), right, h.getColor());
    }
}
