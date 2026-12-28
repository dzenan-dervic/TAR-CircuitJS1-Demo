package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Drawing only. The simulator still determines connectivity from the element posts. */
final class SchematicJunctions {
    private static final double GAP_RADIUS = 7;
    private final Map<CircuitElm, List<Crossing>> gaps = new HashMap<>();
    private final HashSet<Point> junctions = new HashSet<>();
    private Point selected;
    boolean showCrossingBridges = true;

    void rebuild(List<CircuitElm> elements) {
        gaps.clear();
        junctions.clear();
        Map<Point, Integer> branches = new HashMap<>();
        List<Segment> segments = new ArrayList<>();
        List<Segment> leads = new ArrayList<>();
        for (CircuitElm element : elements) {
            HashSet<Point> seen = new HashSet<>();
            for (int i = 0; i < element.getPostCount(); i++) {
                Point post = element.getPost(i);
                if (post == null) continue;
                Point point = new Point(post.x, post.y);
                if (!seen.add(point)) continue;
                int count = element instanceof EGTLeitungElm && ((EGTLeitungElm) element).isBendPost(i) ? 2 : 1;
                Integer previous = branches.get(point);
                branches.put(point, (previous == null ? 0 : previous) + count);
            }
            if (element instanceof WireElm) {
                List<Point> route = element instanceof EGTLeitungElm ? ((EGTLeitungElm) element).routePoints
                        : element instanceof RoutedWireElm ? ((RoutedWireElm) element).routePoints : null;
                if (route == null || route.size() < 2)
                    segments.add(new Segment(element, element.point1, element.point2));
                else for (int i = 1; i < route.size(); i++)
                    segments.add(new Segment(element, route.get(i - 1), route.get(i)));
            } else if (element.getPostCount() == 2) {
                addLead(leads, element, 0, element.point1, element.lead1);
                addLead(leads, element, 1, element.point2, element.lead2);
            }
        }
        for (Map.Entry<Point, Integer> entry : branches.entrySet())
            if (entry.getValue() >= 3) junctions.add(entry.getKey());
        if (!junctions.contains(selected)) selected = null;
        // Ohne Kreuzungsbögen laufen die Leitungen gerade durch, nur Knotenpunkte zeigen eine Verbindung.
        if (!showCrossingBridges) return;
        for (int i = 0; i < segments.size(); i++) {
            Segment first = segments.get(i);
            for (int j = i + 1; j < segments.size(); j++) {
                Segment second = segments.get(j);
                if (first.owner == second.owner) continue;
                Segment cut = first;
                Segment over = second;
                boolean bridge = first.isOrthogonalTo(second);
                if (bridge && second.a.y == second.b.y) {
                    cut = second;
                    over = first;
                }
                addCrossing(cut, over, bridge);
            }
            for (Segment lead : leads)
                if (first.isOrthogonalTo(lead)) addCrossing(first, lead, true);
        }
    }

    private static void addLead(List<Segment> leads, CircuitElm element, int index, Point post, Point tip) {
        if (post != null && tip != null && post.equals(element.getPost(index))
                && ((post.x == tip.x) != (post.y == tip.y)))
            leads.add(new Segment(element, post, tip));
    }

    private void addCrossing(Segment cut, Segment over, boolean bridge) {
        Crossing cross = cut.intersect(over, bridge);
        if (cross != null && !junctions.contains(new Point((int) Math.round(cross.x), (int) Math.round(cross.y))))
            addGap(cut.owner, cross);
    }

    private void addGap(CircuitElm wire, Crossing cross) {
        List<Crossing> list = gaps.get(wire);
        if (list == null) {
            list = new ArrayList<>();
            gaps.put(wire, list);
        }
        for (Crossing existing : list)
            if (Math.hypot(existing.x - cross.x, existing.y - cross.y) < GAP_RADIUS * 2) return;
        list.add(cross);
    }

    void drawElement(Graphics g, CircuitElm element) {
        List<Crossing> list = gaps.get(element);
        if (list == null) {
            element.draw(g);
            return;
        }
        // Kein clip() mit Kreisen: Firefox fiel damit auf wenige Bilder pro Sekunde.
        g.save();
        LineGaps lineGaps = new LineGaps(GAP_RADIUS);
        for (Crossing gap : list) lineGaps.add(gap.x, gap.y, gap.bridge);
        g.lineGaps = lineGaps;
        try {
            element.draw(g);
        } finally {
            g.lineGaps = null;
            g.restore();
        }
        for (Crossing gap : list) {
            if (!gap.bridge) continue;
            g.save();
            drawBridge(g, (WireElm) element, gap);
            g.restore();
        }
    }

    private static void drawBridge(Graphics g, WireElm wire, Crossing gap) {
        double width = wire.getBusWidth() > 1 ? 5 : 3;
        double start = gap.vertical ? Math.PI * 1.5 : Math.PI;
        g.context.beginPath();
        g.context.arc(gap.x, gap.y, GAP_RADIUS, start, start + Math.PI, false);
        g.setLineWidth(width);
        if (wire instanceof EGTLeitungElm && !wire.needsHighlight()) {
            EGTLeitungElm conductor = (EGTLeitungElm) wire;
            boolean pe = conductor.leiterArt == EGTLeitungElm.ROLE_PE;
            Color color = EGTStyle.liveOrBase(pe ? EGTStyle.COL_PE_G : conductor.roleColor(), conductor.volts[0]);
            if (color.getRed() + color.getGreen() + color.getBlue() < 80) {
                g.setColor(EGTStyle.COL_OUTLINE);
                g.setLineWidth(width + 1);
                g.context.stroke();
                g.setLineWidth(width);
            }
            g.setColor(color);
            g.context.stroke();
            if (pe && color != EGTStyle.COL_LIVE_PULSE) {
                g.setColor(EGTStyle.COL_PE_Y);
                g.setLineDash(7, 7);
                g.context.stroke();
            }
        } else {
            wire.wireColor(g);
            g.setLineWidth(wire.lineWidth());
            g.context.stroke();
            if (wire.inkIndex() == WireElm.PE_INK) {
                g.setColor(EGTStyle.COL_PE_Y);
                g.setLineDash(7, 7);
                g.context.stroke();
            }
        }
    }

    void selectNear(int x, int y, double radius) {
        selected = null;
        double nearest = radius;
        for (Point point : junctions) {
            double distance = Math.hypot(point.x - x, point.y - y);
            if (distance > nearest) continue;
            selected = point;
            nearest = distance;
        }
    }

    void draw(Graphics g) {
        g.setColor(CircuitElm.whiteColor);
        for (Point point : junctions)
            g.fillOval(point.x - 4, point.y - 4, 9, 9);
        if (selected == null) return;
        g.save();
        g.setColor(CircuitElm.selectColor);
        g.setLineWidth(1.5);
        drawRing(g, selected, 9);
        g.restore();
    }

    private static void drawRing(Graphics g, Point point, int radius) {
        g.context.beginPath();
        g.context.arc(point.x, point.y, radius, 0, 2 * Math.PI, false);
        g.context.stroke();
    }

    private static final class Crossing {
        final double x, y;
        final boolean bridge;
        final boolean vertical;
        Crossing(double x, double y, boolean bridge, boolean vertical) {
            this.x = x; this.y = y; this.bridge = bridge; this.vertical = vertical;
        }
    }

    private static final class Segment {
        final CircuitElm owner;
        final Point a, b;

        Segment(CircuitElm owner, Point a, Point b) {
            this.owner = owner;
            this.a = a;
            this.b = b;
        }

        boolean isOrthogonalTo(Segment other) {
            return (a.y == b.y && other.a.x == other.b.x) || (a.x == b.x && other.a.y == other.b.y);
        }

        Crossing intersect(Segment other, boolean bridge) {
            double dx = b.x - a.x, dy = b.y - a.y;
            double ox = other.b.x - other.a.x, oy = other.b.y - other.a.y;
            double determinant = dx * oy - dy * ox;
            if (determinant == 0) return null;
            double sx = other.a.x - a.x, sy = other.a.y - a.y;
            double t = (sx * oy - sy * ox) / determinant;
            double u = (sx * dy - sy * dx) / determinant;
            if (t <= 0 || t >= 1 || u <= 0 || u >= 1) return null;
            if (Math.min(t, 1 - t) * Math.hypot(dx, dy) <= GAP_RADIUS) return null;
            return new Crossing(a.x + t * dx, a.y + t * dy, bridge, dx == 0);
        }
    }
}
