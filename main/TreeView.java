import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

// Opens a window that draws the tree of each commit, one below the other.
// Outline color: green = the very same Node object as in the previous commit (shared),
//                orange = a new copy made for this commit.
public class TreeView extends JPanel {

    private static final int GAP_X = 70, GAP_Y = 70, RADIUS = 24;
    private static final Color SHARED = new Color(29, 158, 117);
    private static final Color NEW = new Color(232, 131, 42);

    private final String info;
    private final Commit[] commits;

    TreeView(String info, Commit... commits) {
        this.info = info;
        this.commits = commits;
        setBackground(Color.WHITE);
        int width = 200, height = 60;
        for (Commit c : commits) {
            width = Math.max(width, count(c.getRoot()) * GAP_X + 40);
            height += rowHeight(c);
        }
        setPreferredSize(new Dimension(width, height));
    }

    // Call this from Main: TreeView.show("diff: ...", first, second);
    public static void show(String info, Commit... commits) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Commit trees");
            frame.add(new JScrollPane(new TreeView(info, commits)));
            frame.setSize(900, 650);
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setVisible(true);
        });
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString(info, 10, 22);
        legend(g, 10, 40);

        Set<Node> previous = identitySet();
        int y0 = 60;
        for (Commit c : commits) {
            g.setColor(Color.BLACK);
            g.setFont(new Font("SansSerif", Font.BOLD, 14));
            g.drawString("Commit: " + c.getMessage(), 10, y0 + 15);

            Map<Node, Point> pos = new IdentityHashMap<>();
            layout(c.getRoot(), 0, new int[]{0}, y0 + 55, pos);
            drawEdges(g, pos);
            drawNodes(g, pos, previous);

            previous = identitySet();
            previous.addAll(pos.keySet());
            y0 += rowHeight(c);
        }
    }

    // In-order: the left subtree gets the x positions first, so every key sits in sorted order.
    private void layout(Node n, int depth, int[] counter, int top, Map<Node, Point> pos) {
        if (n == null) return;
        layout(n.getLeft(), depth + 1, counter, top, pos);
        pos.put(n, new Point(40 + counter[0]++ * GAP_X, top + depth * GAP_Y));
        layout(n.getRight(), depth + 1, counter, top, pos);
    }

    // Lines first, circles after, so a line never crosses a circle.
    private void drawEdges(Graphics2D g, Map<Node, Point> pos) {
        g.setColor(Color.GRAY);
        for (Map.Entry<Node, Point> e : pos.entrySet()) {
            for (Node child : new Node[]{e.getKey().getLeft(), e.getKey().getRight()}) {
                if (child == null) continue;
                Point a = e.getValue(), b = pos.get(child);
                g.drawLine(a.x, a.y, b.x, b.y);
            }
        }
    }

    private void drawNodes(Graphics2D g, Map<Node, Point> pos, Set<Node> previous) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        FontMetrics fm = g.getFontMetrics();
        for (Map.Entry<Node, Point> e : pos.entrySet()) {
            Node n = e.getKey();
            Point p = e.getValue();
            g.setColor(n.isRed() ? new Color(208, 48, 48) : new Color(34, 34, 34));
            g.fillOval(p.x - RADIUS, p.y - RADIUS, 2 * RADIUS, 2 * RADIUS);
            g.setStroke(new java.awt.BasicStroke(4));
            g.setColor(previous.contains(n) ? SHARED : NEW);
            g.drawOval(p.x - RADIUS, p.y - RADIUS, 2 * RADIUS, 2 * RADIUS);
            g.setStroke(new java.awt.BasicStroke(1));
            g.setColor(Color.WHITE);
            g.drawString(n.getKey(), p.x - fm.stringWidth(n.getKey()) / 2, p.y + fm.getAscent() / 2 - 1);
        }
    }

    private void legend(Graphics2D g, int x, int y) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.setColor(SHARED);
        g.fillOval(x, y - 10, 12, 12);
        g.setColor(Color.DARK_GRAY);
        g.drawString("same object as previous commit (shared)", x + 18, y);
        g.setColor(NEW);
        g.fillOval(x + 280, y - 10, 12, 12);
        g.setColor(Color.DARK_GRAY);
        g.drawString("new copy", x + 298, y);
    }

    private static Set<Node> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private static int count(Node n) {
        return n == null ? 0 : 1 + count(n.getLeft()) + count(n.getRight());
    }

    private static int depth(Node n) {
        return n == null ? 0 : 1 + Math.max(depth(n.getLeft()), depth(n.getRight()));
    }

    private static int rowHeight(Commit c) {
        return depth(c.getRoot()) * GAP_Y + 90;
    }
}