// The abstract signature of a persistent map from file path to Blob.
//
// A version of the map is just the root Node of a tree (null = empty map).
// No method ever changes an existing version: put returns the root of a NEW
// version, and the old root still answers get exactly as before.
// RBtree is one implementation; an AVL tree could implement the same interface.
interface PersistentMap {

    // Returns the root of a new version that also maps path -> blob.
    // If path already held an equal blob, the same root is returned.
    Node put(Node root, String path, Blob blob);

    // Returns the Blob stored at path in this version, or null if there is none.
    Blob get(Node root, String path);

    // Returns the Node stored at path in this version, or null if there is none.
    // The diff needs the Node itself, to see whether two versions share it.
    Node getNode(Node root, String path);
}
