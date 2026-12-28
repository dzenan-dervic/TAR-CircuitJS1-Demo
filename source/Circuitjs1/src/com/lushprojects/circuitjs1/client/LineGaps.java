package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.List;

/** Berechnet, welche Teile einer Leitung neben den Lücken an Kreuzungen sichtbar bleiben. */
final class LineGaps {
    private final double radius;
    /** Je Lücke x, y und 1 für eine Überbrückung mit Bogen, sonst 0. */
    private final List<double[]> gaps = new ArrayList<>();

    LineGaps(double radius) { this.radius = radius; }

    void add(double x, double y, boolean bridge) {
        gaps.add(new double[] { x, y, bridge ? 1 : 0 });
    }

    boolean contains(double x, double y) {
        for (double[] gap : gaps)
            if (Math.hypot(gap[0] - x, gap[1] - y) < radius) return true;
        return false;
    }

    /** Sichtbare Abschnitte als Paare aus Anfang und Ende, gemessen ab dem Leitungsanfang. */
    double[] visibleParts(double x1, double y1, double x2, double y2, double lineWidth) {
        double length = Math.hypot(x2 - x1, y2 - y1);
        if (length == 0) return contains(x1, y1) ? new double[0] : new double[] { 0, 0 };
        double ux = (x2 - x1) / length, uy = (y2 - y1) / length;
        List<double[]> parts = new ArrayList<>();
        parts.add(new double[] { 0, length });
        for (double[] gap : gaps) {
            double along = (gap[0] - x1) * ux + (gap[1] - y1) * uy;
            double distance = Math.abs((gap[0] - x1) * uy - (gap[1] - y1) * ux);
            if (distance >= radius) continue;
            // Am Bogen schließt die Leitung an. Ohne Bogen darf das runde Linienende nicht in die Lücke ragen.
            double half = Math.sqrt(radius * radius - distance * distance) + (gap[2] == 1 ? 0 : lineWidth / 2);
            List<double[]> rest = new ArrayList<>();
            for (double[] part : parts) {
                if (along + half <= part[0] || along - half >= part[1]) {
                    rest.add(part);
                    continue;
                }
                if (along - half > part[0]) rest.add(new double[] { part[0], along - half });
                if (along + half < part[1]) rest.add(new double[] { along + half, part[1] });
            }
            parts = rest;
        }
        double[] result = new double[parts.size() * 2];
        for (int i = 0; i < parts.size(); i++) {
            result[2 * i] = parts.get(i)[0];
            result[2 * i + 1] = parts.get(i)[1];
        }
        return result;
    }
}
