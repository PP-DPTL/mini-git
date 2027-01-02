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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Opens a window that draws the tree of each commit, one below the other.
// Each tree is compared with the commit drawn above it; the first one with its parent commit.
//
// Fill:    black / red = the node's color in the red-black tree.
// Outline: green  = shared: the very same Node object as in the compared commit,
//          orange = copied: same file and contents, but a new Node because something below it changed,
//          blue   = changed: the file was added or modified in this commit.
//
// The picture always fits the window: the more nodes, the smaller everything is drawn.
// A name that does not fit in its circle is written under it. Hover over a node for details.
// showCollapsed() folds shared subtrees into one box.
public class TreeView extends JPanel {

    // Sizes at 100% zoom. Everything shrinks from here when the tree is big.
    private static final int IDEAL_GAP = 70, IDEAL_RADIUS = 24;
    private static final int HEADER = 80, ROW_TITLE = 30, LABEL = 14; // fixed pixels that never shrink
    private static final Color SHARED = new Color(29, 158, 117);
    private static final Color COPIED = new Color(232, 131, 42);
    private static final Color CHANGED = new Color(37, 99, 235);
    private static final Color RED = new Color(208, 48, 48);
    private static final Color BLACK = new Color(34, 34, 34);

    private final String info;
    private final List<Row> rows = new ArrayList<>();
    private final List<Dot> dots = new ArrayList<>();     // what is on screen now (for tooltips)

    // One commit, laid out on a grid (column, level) before any scaling.
    private static class Row {
        final Commit commit;
        final String comparedWith;                         // message of the compared commit, null if none
        final Set<Node> previous;                          // every node of the compared commit
        final Map<String, Blob> previousFiles;             // path -> blob in the compared commit
        final Map<Node, Point> grid = new IdentityHashMap<>();
        final Map<Node, Integer> folded = new IdentityHashMap<>(); // node -> size of its shared subtree
        int columns = 0, levels = 0;

        Row(Commit commit, Commit compared) {
            this.commit = commit;
            this.comparedWith = (compared == null) ? null : compared.getMessage();
            this.previous = identitySet();
            this.previousFiles = new HashMap<>();
            if (compared != null) collect(compared.getRoot(), previous, previousFiles);
        }
    }

    private record Dot(int x, int y, int radius, String label) {}

    TreeView(String info, boolean collapse, Commit... commits) {
        this.info = info;
        Commit compared = (commits.length == 0) ? null : commits[0].getParent();
        for (Commit c : commits) {
            Row row = new Row(c, compared);
            layout(c.getRoot(), 0, row, collapse);
            rows.add(row);
            compared = c;
        }
        setBackground(Color.WHITE);
        setToolTipText("");   // turns tooltips on; the text comes from getToolTipText(MouseEvent)
    }

    // Call this from the program: TreeView.show("diff: ...", first, second);
    public static void show(String info, Commit... commits) {
        open(info, false, commits);
    }

    // Same, but a subtree shared with the compared commit is drawn as ONE box with its size.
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

    // What happened to node n since the compared commit: shared, copied, added or modified.
    private static String status(Node n, Row row) {
        if (row.previous.contains(n)) return "shared";
        Blob before = row.previousFiles.get(n.getKey());
        if (before == null) return "added";
        if (!before.equals(n.getValue())) return "modified";
        return "copied";
    }

    private static Color outlineColor(String status) {
        return switch (status) {
            case "shared" -> SHARED;
            case "copied" -> COPIED;
            default -> CHANGED;
        };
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
        double fixedHeight = HEADER + rows.size() * (ROW_TITLE + LABEL);
        double scaleH = (getHeight() - fixedHeight) / (allLevels * IDEAL_GAP + rows.size() * IDEAL_RADIUS);
        int gapY = Math.max(6, (int) (IDEAL_GAP * Math.min(1.0, scaleH)));

        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString(info, 10, 22);
        legend(g, 10, 44);

        int top = HEADER;
        for (Row row : rows) {
            // Horizontal spacing is per row: each tree is stretched or shrunk to fill the width.
            double scaleW = (getWidth() - 40.0) / (row.columns * IDEAL_GAP);
            int gapX = Math.max(3, (int) (IDEAL_GAP * Math.min(1.0, scaleW)));
            int radius = (int) Math.max(2, Math.min(IDEAL_RADIUS, 0.34 * Math.min(gapX, gapY)));

            drawTitle(g, row, top + 15);

            int level0 = top + ROW_TITLE + radius;           // y of the root
            Map<Node, Point> px = new IdentityHashMap<>();
            for (Map.Entry<Node, Point> e : row.grid.entrySet()) {
                Point cell = e.getValue();
                px.put(e.getKey(), new Point(20 + radius + cell.x * gapX, level0 + cell.y * gapY));
            }
            drawEdges(g, row, px);
            drawNodes(g, row, px, radius, gapX);

            top += ROW_TITLE + row.levels * gapY + radius + LABEL;
        }
    }

    // "Commit: gen 10" in bold, then how many nodes are new and how many are shared.
    private void drawTitle(Graphics2D g, Row row, int y) {
        String name = "Commit: " + row.commit.getMessage();
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString(name, 10, y);
        int x = 10 + g.getFontMetrics().stringWidth(name) + 16;

        int total = count(row.commit.getRoot());
        String stats;
        if (row.comparedWith == null) {
            stats = total + " nodes, all new (first commit, nothing to share)";
        } else {
            int shared = countShared(row.commit.getRoot(), row.previous);
            stats = (total - shared) + " new node(s), " + shared + " shared of " + total
                    + " (" + (100 * shared / total) + "% shared with \"" + row.comparedWith + "\")";
        }
        g.setColor(Color.DARK_GRAY);
        g.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g.drawString(stats, x, y);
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

    private void drawNodes(Graphics2D g, Row row, Map<Node, Point> px, int radius, int gapX) {
        BasicStroke outline = new BasicStroke(Math.max(1.5f, 4f * radius / IDEAL_RADIUS));

        for (Map.Entry<Node, Point> e : px.entrySet()) {
            Node n = e.getKey();
            Point p = e.getValue();
            String status = status(n, row);
            Integer foldedSize = row.folded.get(n);

            String text;
            if (foldedSize != null) {
                text = String.valueOf(foldedSize);
                g.setColor(SHARED);                               // a box, so it looks different from a node
                g.fillRoundRect(p.x - radius, p.y - radius, 2 * radius, 2 * radius, 8, 8);
            } else {
                text = n.getKey();
                g.setColor(n.isRed() ? RED : BLACK);
                g.fillOval(p.x - radius, p.y - radius, 2 * radius, 2 * radius);
                g.setStroke(outline);
                g.setColor(outlineColor(status));
                g.drawOval(p.x - radius, p.y - radius, 2 * radius, 2 * radius);
            }

            boolean inside = drawInside(g, text, p, radius);
            if (!inside && foldedSize == null) drawBelow(g, text, p, radius, gapX);

            dots.add(new Dot(p.x, p.y, radius, tooltip(n, status, foldedSize)));
        }
    }

    // Writes the text inside the circle if it fits at some font size. Returns false if it does not.
    private static boolean drawInside(Graphics2D g, String text, Point p, int radius) {
        for (int size : new int[]{12, 10, 9}) {                    // shrink the text a little before giving up
            Font font = new Font("SansSerif", Font.PLAIN, size);
            FontMetrics fm = g.getFontMetrics(font);
            String fitted = fit(text, fm, 2 * radius - 6);
            if (fitted != null) {
                g.setFont(font);
                g.setColor(Color.WHITE);
                g.drawString(fitted, p.x - fm.stringWidth(fitted) / 2, p.y + fm.getAscent() / 2 - 1);
                return true;
            }
        }
        return false;
    }

    // Writes the name under the node, shortened so it never reaches the next column.
    private static void drawBelow(Graphics2D g, String text, Point p, int radius, int gapX) {
        Font font = new Font("SansSerif", Font.PLAIN, 10);
        FontMetrics fm = g.getFontMetrics(font);
        String label = shorten(text, fm, gapX - 4);
        if (label == null) return;                                 // no room at all: hover to see the name

        int width = fm.stringWidth(label);
        int baseline = p.y + radius + fm.getAscent();
        g.setColor(Color.WHITE);                                   // so the edges do not run through the text
        g.fillRect(p.x - width / 2 - 1, baseline - fm.getAscent(), width + 2, fm.getHeight());
        g.setFont(font);
        g.setColor(Color.DARK_GRAY);
        g.drawString(label, p.x - width / 2, baseline);
    }

    // The text if it fits, else the text without ".txt", else null.
    private static String fit(String text, FontMetrics fm, int maxWidth) {
        if (fm.stringWidth(text) <= maxWidth) return text;
        int dot = text.lastIndexOf('.');
        if (dot > 0 && fm.stringWidth(text.substring(0, dot)) <= maxWidth) return text.substring(0, dot);
        return null;
    }

    // The name without ".txt". If that is still too wide, keeps the end: "file08" -> "...08".
    // Returns null if not even two characters fit.
    private static String shorten(String text, FontMetrics fm, int maxWidth) {
        int dot = text.lastIndexOf('.');
        String name = (dot > 0) ? text.substring(0, dot) : text;
        if (fm.stringWidth(name) <= maxWidth) return name;
        for (int start = 1; start <= name.length() - 2; start++) {
            String tail = "\u2026" + name.substring(start);
            if (fm.stringWidth(tail) <= maxWidth) return tail;
        }
        return null;
    }

    // Shown when the mouse is over a node: path, status, color, blob id and the start of the contents.
    private static String tooltip(Node n, String status, Integer foldedSize) {
        Blob blob = n.getValue();
        String preview = blob.getContents().replace('\n', ' ');
        if (preview.length() > 30) preview = preview.substring(0, 30) + "\u2026";
        String tip = n.getKey() + "  |  " + status + "  |  " + (n.isRed() ? "red" : "black")
                + "  |  blob " + blob.getId() + "  |  \"" + preview + "\"";
        if (foldedSize != null) tip += "  |  " + (foldedSize - 1) + " more shared node(s) below";
        return tip;
    }

    // First line: what the outline means. Second line: what the fill means.
    private void legend(Graphics2D g, int x, int y) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        int next = legendItem(g, x, y, SHARED, true, "shared: same object as in the compared commit");
        next = legendItem(g, next, y, COPIED, true, "copied: same file, new node (something below it changed)");
        legendItem(g, next, y, CHANGED, true, "changed: file added or modified");

        next = legendItem(g, x, y + 18, BLACK, false, "black node");
        legendItem(g, next, y + 18, RED, false, "red node: joined to its parent (red-black rule)");
    }

    // Draws a ring (outline colors) or a dot (fill colors) and its text. Returns where the next item starts.
    private static int legendItem(Graphics2D g, int x, int y, Color color, boolean ring, String text) {
        g.setColor(color);
        if (ring) {
            g.setStroke(new BasicStroke(3));
            g.drawOval(x + 1, y - 10, 10, 10);
        } else {
            g.fillOval(x, y - 11, 12, 12);
        }
        g.setColor(Color.DARK_GRAY);
        g.drawString(text, x + 18, y);
        return x + 18 + g.getFontMetrics().stringWidth(text) + 24;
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

    // Every node of the tree into nodes, and every path -> blob into files.
    private static void collect(Node n, Set<Node> nodes, Map<String, Blob> files) {
        if (n == null) return;
        nodes.add(n);
        files.put(n.getKey(), n.getValue());
        collect(n.getLeft(), nodes, files);
        collect(n.getRight(), nodes, files);
    }

    private static int count(Node n) {
        return n == null ? 0 : 1 + count(n.getLeft()) + count(n.getRight());
    }

    // A shared node shares its whole subtree, so it is counted in one go.
    private static int countShared(Node n, Set<Node> previous) {
        if (n == null) return 0;
        if (previous.contains(n)) return count(n);
        return countShared(n.getLeft(), previous) + countShared(n.getRight(), previous);
    }
}
