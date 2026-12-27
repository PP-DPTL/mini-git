import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Opens a window that draws the tree of each commit, one below the other.
// Outline color: green = the very same Node object as in the previous commit (shared),
//                orange = a new copy made for this commit.
// The picture always fits the window: the more nodes, the smaller everything is drawn.
// Hover over a node to see its name. showCollapsed() folds shared subtrees into one box.
public class TreeView extends JPanel {

    // Sizes at 100% zoom. Everything shrinks from here when the tree is big.
    private static final int IDEAL_GAP = 70, IDEAL_RADIUS = 24;
    private static final int HEADER = 60, ROW_TITLE = 30; // fixed pixels that never shrink
    private static final Color SHARED = new Color(29, 158, 117);
    private static final Color NEW = new Color(232, 131, 42);

    private final String info;
    private final List<Row> rows = new ArrayList<>();
    private final List<Dot> dots = new ArrayList<>();     // what is on screen now (for tooltips)

    // One commit, laid out on a grid (column, level) before any scaling.
    private static class Row {
        final Commit commit;
        final Set<Node> previous;                          // every node of the previous commit
        final Map<Node, Point> grid = new IdentityHashMap<>();
        final Map<Node, Integer> folded = new IdentityHashMap<>(); // node -> size of its shared subtree
        int columns = 0, levels = 0;

        Row(Commit commit, Set<Node> previous) {
            this.commit = commit;
            this.previous = previous;
        }
    }

    private record Dot(int x, int y, int radius, String label) {}

    TreeView(String info, boolean collapse, Commit... commits) {
        this.info = info;
        Set<Node> previous = identitySet();
        for (Commit c : commits) {
            Row row = new Row(c, previous);
            layout(c.getRoot(), 0, row, collapse);
            rows.add(row);
            previous = identitySet();
            collect(c.getRoot(), previous);
        }
        setBackground(Color.WHITE);
        setToolTipText("");   // turns tooltips on; the text comes from getToolTipText(MouseEvent)
    }

    // Call this from the program: TreeView.show("diff: ...", first, second);
    public static void show(String info, Commit... commits) {
        open(info, false, commits);
    }

    // Same, but a subtree shared with the previous commit is drawn as ONE box with its size.
    public static void showCollapsed(String info, Commit... commits) {
        open(info, true, commits);
    }

    private static void open(String info, boolean collapse, Commit... commits) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Commit trees");
            frame.add(new TreeView(info, collapse, commits));
            frame.setSize(1000, 700);
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setVisible(true);
        });
    }

    // ---------------------------------------------------------------------
    // Layout (grid units, no pixels yet)
    // ---------------------------------------------------------------------

    // In-order: the left subtree gets the columns first, so every key sits in sorted order.
    private void layout(Node n, int level, Row row, boolean collapse) {
        if (n == null) return;
        row.levels = Math.max(row.levels, level + 1);

        int size = count(n);
        if (collapse && size > 1 && row.previous.contains(n)) {
            row.grid.put(n, new Point(row.columns++, level));   // one box, nothing below it
            row.folded.put(n, size);
            return;
        }
        layout(n.getLeft(), level + 1, row, collapse);
        row.grid.put(n, new Point(row.columns++, level));
        layout(n.getRight(), level + 1, row, collapse);
    }

    // ---------------------------------------------------------------------
    // Painting
    // ---------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        dots.clear();
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Vertical spacing is shared by all rows: the more levels in total, the tighter.
        int allLevels = 0;
        for (Row r : rows) allLevels += r.levels;
        double fixedHeight = HEADER + rows.size() * ROW_TITLE;
        double scaleH = (getHeight() - fixedHeight) / (allLevels * IDEAL_GAP + rows.size() * IDEAL_RADIUS);
        int gapY = Math.max(6, (int) (IDEAL_GAP * Math.min(1.0, scaleH)));

        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString(info, 10, 22);
        legend(g, 10, 40);

        int top = HEADER;
        for (Row row : rows) {
            // Horizontal spacing is per row: each tree is stretched or shrunk to fill the width.
            double scaleW = (getWidth() - 40.0) / (row.columns * IDEAL_GAP);
            int gapX = Math.max(3, (int) (IDEAL_GAP * Math.min(1.0, scaleW)));
            int radius = (int) Math.max(2, Math.min(IDEAL_RADIUS, 0.34 * Math.min(gapX, gapY)));

            g.setColor(Color.BLACK);
            g.setFont(new Font("SansSerif", Font.BOLD, 14));
            g.drawString("Commit: " + row.commit.getMessage(), 10, top + 15);

            int level0 = top + ROW_TITLE + radius;           // y of the root
            Map<Node, Point> px = new IdentityHashMap<>();
            for (Map.Entry<Node, Point> e : row.grid.entrySet()) {
                Point cell = e.getValue();
                px.put(e.getKey(), new Point(20 + radius + cell.x * gapX, level0 + cell.y * gapY));
            }
            drawEdges(g, row, px);
            drawNodes(g, row, px, radius);

            top += ROW_TITLE + row.levels * gapY + radius;
        }
    }

    // Lines first, circles after, so a line never crosses a circle.
    private void drawEdges(Graphics2D g, Row row, Map<Node, Point> px) {
        g.setColor(Color.GRAY);
        g.setStroke(new BasicStroke(1));
        for (Map.Entry<Node, Point> e : px.entrySet()) {
            if (row.folded.containsKey(e.getKey())) continue;   // nothing drawn below a folded box
            for (Node child : new Node[]{e.getKey().getLeft(), e.getKey().getRight()}) {
                Point b = (child == null) ? null : px.get(child);
                if (b != null) g.drawLine(e.getValue().x, e.getValue().y, b.x, b.y);
            }
        }
    }

    private void drawNodes(Graphics2D g, Row row, Map<Node, Point> px, int radius) {
        BasicStroke outline = new BasicStroke(Math.max(1.5f, 4f * radius / IDEAL_RADIUS));

        for (Map.Entry<Node, Point> e : px.entrySet()) {
            Node n = e.getKey();
            Point p = e.getValue();
            boolean shared = row.previous.contains(n);
            Integer foldedSize = row.folded.get(n);

            String text;
            if (foldedSize != null) {
                text = String.valueOf(foldedSize);
                g.setColor(SHARED);                               // a box, so it looks different from a node
                g.fillRoundRect(p.x - radius, p.y - radius, 2 * radius, 2 * radius, 8, 8);
            } else {
                text = n.getKey();
                g.setColor(n.isRed() ? new Color(208, 48, 48) : new Color(34, 34, 34));
                g.fillOval(p.x - radius, p.y - radius, 2 * radius, 2 * radius);
                g.setStroke(outline);
                g.setColor(shared ? SHARED : NEW);
                g.drawOval(p.x - radius, p.y - radius, 2 * radius, 2 * radius);
            }

            for (int size : new int[]{12, 10, 9}) {                // shrink the text a little before giving up
                Font font = new Font("SansSerif", Font.PLAIN, size);
                FontMetrics fm = g.getFontMetrics(font);
                String fitted = fit(text, fm, 2 * radius - 6);
                if (fitted != null) {
                    g.setFont(font);
                    g.setColor(Color.WHITE);
                    g.drawString(fitted, p.x - fm.stringWidth(fitted) / 2, p.y + fm.getAscent() / 2 - 1);
                    break;
                }
            }                                                      // no size fits: hover to see the name

            String tip = n.getKey() + (shared ? " (shared)" : " (new copy)")
                    + (foldedSize != null ? ", with " + (foldedSize - 1) + " more shared node(s) below" : "");
            dots.add(new Dot(p.x, p.y, radius, tip));
        }
    }

    // The text if it fits, else the text without ".txt", else null.
    private static String fit(String text, FontMetrics fm, int maxWidth) {
        if (fm.stringWidth(text) <= maxWidth) return text;
        int dot = text.lastIndexOf('.');
        if (dot > 0 && fm.stringWidth(text.substring(0, dot)) <= maxWidth) return text.substring(0, dot);
        return null;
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

    // Hover text: finds the node under the mouse.
    @Override
    public String getToolTipText(MouseEvent e) {
        for (Dot d : dots) {
            if (Math.hypot(e.getX() - d.x(), e.getY() - d.y()) <= Math.max(d.radius(), 5)) return d.label();
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private static Set<Node> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private static void collect(Node n, Set<Node> into) {
        if (n == null) return;
        into.add(n);
        collect(n.getLeft(), into);
        collect(n.getRight(), into);
    }

    private static int count(Node n) {
        return n == null ? 0 : 1 + count(n.getLeft()) + count(n.getRight());
    }
}