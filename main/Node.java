public class Node {
    public static final boolean RED = true;
    public static final boolean BLACK = false;

    private final String key;    // the file path
    private final Blob value;
    private final Node left;
    private final Node right;
    private final boolean color; // not used yet, for later balancing

    public Node(String key, Blob value, Node left, Node right, boolean color) {
        this.key = key;
        this.value = value;
        this.left = left;
        this.right = right;
        this.color = color;
    }
    
    public String getKey() {
        return key;
    }
    
    public Blob getValue() {
        return value;
    }
    
    public Node getLeft() {
        return left;
    }

    public Node getRight() {
        return right;
    }

    public boolean getColor() {
        return color;
    }

    public boolean isRed() {
        return color == RED;
    }

}