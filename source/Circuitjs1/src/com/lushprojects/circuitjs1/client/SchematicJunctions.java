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
    private final Map<Point, List<Point>> junctions = new HashMap<>();
    private Point selected;

    void rebuild(List<CircuitElm> elements) {
        gaps.clear();
        junctions.clear();
        Map<Point, Integer> branches = new HashMap<>();
        List<Segment> segments = new ArrayList<>();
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
            }
        }
        for (Map.Entry<Point, Integer> entry : branches.entrySet())
            if (entry.getValue() >= 3) junctions.put(entry.getKey(), new ArrayList<Point>());
        if (!junctions.containsKey(selected)) selected = null;
        for (int i = 0; i < segments.size(); i++) {
            Segment first = segments.get(i);
            addNeighbor(first.a, first.b);
            addNeighbor(first.b, first.a);
            for (int j = i + 1; j < segments.size(); j++) {
                Segment second = segments.get(j);
                if (first.owner == second.owner) continue;
                Crossing cross = first.intersect(second);
                if (cross != null && !junctions.containsKey(new Point((int) Math.round(cross.x), (int) Math.round(cross.y))))
                    addGap(first.owner, cross);
            }
        }
    }

    private void addNeighbor(Point at, Point other) {
        List<Point> points = junctions.get(at);
        if (points != null && !at.equals(other) && !points.contains(other)) points.add(other);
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
        g.save();
        g.context.beginPath();
        g.context.rect(-10000000, -10000000, 20000000, 20000000);
        for (Crossing gap : list) {
            g.context.moveTo(gap.x + GAP_RADIUS, gap.y);
            g.context.arc(gap.x, gap.y, GAP_RADIUS, 0, 2 * Math.PI, true);
            g.context.closePath();
        }
        g.context.clip();
        element.draw(g);
        g.restore();
    }

    void selectNear(int x, int y, double radius) {
        selected = null;
        double nearest = radius;
        for (Point point : junctions.keySet()) {
            double distance = Math.hypot(point.x - x, point.y - y);
            if (distance > nearest) continue;
            selected = point;
            nearest = distance;
        }
    }

    void draw(Graphics g) {
        g.setColor(CircuitElm.whiteColor);
        for (Point point : junctions.keySet())
            g.fillOval(point.x - 4, point.y - 4, 9, 9);
        if (selected == null) return;
        g.save();
        g.setColor(CircuitElm.selectColor);
        g.setLineWidth(1.5);
        drawRing(g, selected, 9);
        for (Point point : junctions.get(selected)) drawRing(g, point, 5);
        g.restore();
    }

    private static void drawRing(Graphics g, Point point, int radius) {
        g.context.beginPath();
        g.context.arc(point.x, point.y, radius, 0, 2 * Math.PI, false);
        g.context.stroke();
    }

    private static final class Crossing {
        final double x, y;
        Crossing(double x, double y) { this.x = x; this.y = y; }
    }

    private static final class Segment {
        final CircuitElm owner;
        final Point a, b;

        Segment(CircuitElm owner, Point a, Point b) {
            this.owner = owner;
            this.a = a;
            this.b = b;
        }

        Crossing intersect(Segment other) {
            double dx = b.x - a.x, dy = b.y - a.y;
            double ox = other.b.x - other.a.x, oy = other.b.y - other.a.y;
            double determinant = dx * oy - dy * ox;
            if (determinant == 0) return null;
            double sx = other.a.x - a.x, sy = other.a.y - a.y;
            double t = (sx * oy - sy * ox) / determinant;
            double u = (sx * dy - sy * dx) / determinant;
            if (t <= 0 || t >= 1 || u <= 0 || u >= 1) return null;
            if (Math.min(t, 1 - t) * Math.hypot(dx, dy) <= GAP_RADIUS) return null;
            return new Crossing(a.x + t * dx, a.y + t * dy);
        }
    }
}
