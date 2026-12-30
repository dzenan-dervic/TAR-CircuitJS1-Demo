/*
    TAR-Dervic EGT extension: Anordnung und Leitungsführung für den automatisch gezeichneten Schaltplan.
    Reine Rechnung mit Koordinaten, ohne Wirkung auf die Simulation.
*/
package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.Arrays;

class EGTPlanLayout {
    static final int GRID = 8;
    static final int UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3;
    private static final int BEND = 24, CROSSING = 56, LABEL = 6, WORDS = 20, NEAR = 10, WRONG_SIDE = 90, COVERED = 70;
    private static final int[] DX = { 0, 0, -1, 1 }, DY = { -1, 1, 0, 0 };

    /** Ein Schaltzeichen. Alle Maße gelten relativ zu x und y. */
    static class Item {
	int x, y;
	// Platz mit Beschriftung und der Körper, durch den keine Leitung laufen darf.
	int left, top, right, bottom;
	int bodyLeft, bodyTop, bodyRight, bodyBottom;
	int[] postX, postY;
	boolean source, fixed, linked;

	/** Körper aus dem Rahmen des Bauteils. Der enthält oft auch Text, Anschlüsse müssen aber am Rand liegen. */
	void fitBody(int l, int t, int r, int b, int narrow) {
	    int x1 = postX[0], x2 = x1, y1 = postY[0], y2 = y1;
	    for (int i = 1; i < postX.length; i++) {
		x1 = Math.min(x1, postX[i]); x2 = Math.max(x2, postX[i]); y1 = Math.min(y1, postY[i]); y2 = Math.max(y2, postY[i]);
	    }
	    boolean rowsOnly = true, columnsOnly = true;
	    for (int i = 0; i < postX.length; i++) {
		rowsOnly &= postY[i] == y1 || postY[i] == y2;
		columnsOnly &= postX[i] == x1 || postX[i] == x2;
	    }
	    bodyLeft = Math.min(l, x1); bodyTop = Math.min(t, y1); bodyRight = Math.max(r, x2); bodyBottom = Math.max(b, y2);
	    // Zwei Klemmen nebeneinander und der Kasten nur auf einer Seite: eine Reihe, kein liegender Kontakt.
	    if (y1 == y2 && Math.abs(b - y1 - (y1 - t)) > 40) columnsOnly = false;
	    if (x1 == x2 && Math.abs(r - x1 - (x1 - l)) > 40) rowsOnly = false;
	    if (rowsOnly && y1 < y2) {
		int pad = Math.max(16, (narrow - (x2 - x1)) / 2);
		bodyTop = y1; bodyBottom = y2; bodyLeft = x1 - pad; bodyRight = x2 + pad;
	    } else if (columnsOnly && x1 < x2) {
		int pad = Math.max(16, (narrow - (y2 - y1)) / 2);
		bodyLeft = x1; bodyRight = x2; bodyTop = y1 - pad; bodyBottom = y2 + pad;
	    } else if (rowsOnly && x1 < x2) {
		if (b - y1 >= y1 - t) bodyTop = y1; else bodyBottom = y1;
	    } else if (columnsOnly && y1 < y2) {
		if (r - x1 >= x1 - l) bodyLeft = x1; else bodyRight = x1;
	    } else for (int i = 0; i < postX.length; i++) {
		int side = sideOf(i);
		if (side == UP) bodyTop = Math.max(bodyTop, postY[i]);
		if (side == DOWN) bodyBottom = Math.min(bodyBottom, postY[i]);
		if (side == LEFT) bodyLeft = Math.max(bodyLeft, postX[i]);
		if (side == RIGHT) bodyRight = Math.min(bodyRight, postX[i]);
	    }
	}

	private int[] sides;
	void prepare() {
	    sides = new int[postX.length];
	    for (int i = 0; i < sides.length; i++) sides[i] = sideOf(i);
	}
	int side(int post) { return sides[post]; }
	private int sideOf(int post) {
	    int px = postX[post], py = postY[post];
	    int up = Math.abs(py - bodyTop), down = Math.abs(bodyBottom - py);
	    int west = Math.abs(px - bodyLeft), east = Math.abs(bodyRight - px);
	    int best = Math.min(Math.min(up, down), Math.min(west, east));
	    return best == up ? UP : best == down ? DOWN : best == west ? LEFT : RIGHT;
	}
	boolean touches(Item o) {
	    return x + left < o.x + o.right && o.x + o.left < x + right && y + top < o.y + o.bottom && o.y + o.top < y + bottom;
	}
    }

    /** Leitung zwischen zwei Anschlüssen. */
    static class Link {
	final int a, postA, b, postB;
	Link(int a, int postA, int b, int postB) { this.a = a; this.postA = postA; this.b = b; this.postB = postB; }
    }

    private final Item[] items;
    private final Link[] links;
    private int[][] linksOf;
    private int seed = 7;

    EGTPlanLayout(ArrayList<Item> symbols, ArrayList<Link> wires) {
	// Felder statt Listen: Die Suche greift millionenfach darauf zu.
	this.items = symbols.toArray(new Item[0]);
	this.links = wires.toArray(new Link[0]);
	for (Item item : symbols) item.prepare();
	for (Link link : links) items[link.a].linked = items[link.b].linked = true;
	linksOf = new int[items.length][];
	for (int i = 0; i < linksOf.length; i++) {
	    int count = 0;
	    int[] own = new int[links.length];
	    for (int k = 0; k < own.length; k++) if (links[k].a == i || links[k].b == i) own[count++] = k;
	    linksOf[i] = Arrays.copyOf(own, count);
	}
    }

    // Immer dieselbe Folge: Der gleiche Aufbau ergibt immer den gleichen Plan.
    private int random(int limit) {
	seed = (seed * 1103 + 12347) % 1048573;
	return seed % limit;
    }
    private static int snap(int value, int grid) { return (int) Math.round(value / (double) grid) * grid; }

    // ---------- Anordnung ----------

    /** Kosten einer Leitung: Länge, Knicke und Anschlüsse, die vom Ziel weg zeigen. */
    private double linkCost(Link link) {
	Item a = items[link.a], b = items[link.b];
	int ax = a.x + a.postX[link.postA], ay = a.y + a.postY[link.postA];
	int bx = b.x + b.postX[link.postB], by = b.y + b.postY[link.postB];
	double cost = Math.abs(ax - bx) + Math.abs(ay - by);
	int sideA = a.side(link.postA), sideB = b.side(link.postB);
	if (ax != bx && ay != by) cost += BEND;
	cost += away(sideA, bx - ax, by - ay) + away(sideB, ax - bx, ay - by);
	return cost;
    }
    private static double away(int side, int dx, int dy) {
	int ahead = dx * DX[side] + dy * DY[side];
	return ahead < 0 ? WRONG_SIDE : ahead == 0 ? BEND : 0;
    }
    private double itemCost(int index) {
	Item item = items[index];
	// Quellen stehen links oben, alles andere möglichst nah daran.
	double cost = placeCost(item);
	for (int k : linksOf[index]) cost += linkCost(links[k]);
	return cost;
    }
    private boolean free(int index) {
	Item item = items[index];
	for (int i = 0; i < items.length; i++) if (i != index && items[i].linked && item.touches(items[i])) return false;
	return true;
    }
    private boolean covers(Item item, int x1, int y1, int x2, int y2) {
	return Math.min(x1, x2) < item.x + item.bodyRight && Math.max(x1, x2) > item.x + item.bodyLeft
	    && Math.min(y1, y2) < item.y + item.bodyBottom && Math.max(y1, y2) > item.y + item.bodyTop;
    }
    // Je Leitung: Symbole auf dem Weg erst waagerecht (first) und erst senkrecht (second).
    private int[] first, second, nextFirst, nextSecond;
    private double placeCost(Item item) {
	return item.source ? item.x * .6 + item.y * .3 : (Math.abs(item.x) + Math.abs(item.y)) * .06;
    }
    /** Steht das Symbol im Weg? Bit 1: erst waagerecht, Bit 2: erst senkrecht. */
    private int inTheWay(Item item, Link link) {
	Item a = items[link.a], b = items[link.b];
	int ax = a.x + a.postX[link.postA], ay = a.y + a.postY[link.postA];
	int bx = b.x + b.postX[link.postB], by = b.y + b.postY[link.postB];
	int result = covers(item, ax, ay, bx, ay) || covers(item, bx, ay, bx, by) ? 1 : 0;
	return covers(item, ax, ay, ax, by) || covers(item, ax, by, bx, by) ? result | 2 : result;
    }
    private void countCovers(int k, int[] one, int[] two) {
	one[k] = two[k] = 0;
	for (Item item : items) {
	    if (!item.linked) continue;
	    int way = inTheWay(item, links[k]);
	    one[k] += way & 1; two[k] += way >> 1;
	}
    }
    /** Gesamtkosten samt Symbolen, die einer Leitung im Weg stehen. */
    private double total() {
	double cost = 0;
	for (Item item : items) if (item.linked) cost += placeCost(item);
	first = new int[links.length]; second = new int[links.length];
	nextFirst = new int[links.length]; nextSecond = new int[links.length];
	for (int k = 0; k < links.length; k++) {
	    countCovers(k, first, second);
	    cost += linkCost(links[k]) + Math.min(first[k], second[k]) * COVERED;
	}
	return cost;
    }
    /** Änderung der Gesamtkosten, wenn das Symbol von x, y an seine jetzige Stelle rückt. Rechnet nur nach, was sich ändert. */
    private double totalChange(int index, int x, int y) {
	Item item = items[index];
	int newX = item.x, newY = item.y;
	double change = itemCost(index);
	for (int k = 0; k < links.length; k++) {
	    Link link = links[k];
	    if (link.a == index || link.b == index) countCovers(k, nextFirst, nextSecond);
	    else {
		int now = inTheWay(item, link);
		item.x = x; item.y = y;
		int before = inTheWay(item, link);
		item.x = newX; item.y = newY;
		nextFirst[k] = first[k] + (now & 1) - (before & 1); nextSecond[k] = second[k] + (now >> 1) - (before >> 1);
	    }
	    change += (Math.min(nextFirst[k], nextSecond[k]) - Math.min(first[k], second[k])) * COVERED;
	}
	item.x = x; item.y = y;
	change -= itemCost(index);
	item.x = newX; item.y = newY;
	return change;
    }

    private int[] movable() {
	int count = 0;
	int[] list = new int[items.length];
	for (int i = 0; i < list.length; i++) if (items[i].linked && !items[i].fixed) list[count++] = i;
	return Arrays.copyOf(list, count);
    }

    /** Verschiebt ein Symbol probeweise so, dass eine seiner Leitungen gerade verläuft. */
    private void propose(int index, int spread) {
	Item item = items[index];
	int[] own = linksOf[index];
	int kind = random(10);
	if (kind < 7 && own.length > 0) {
	    Link link = links[own[random(own.length)]];
	    boolean first = link.a == index;
	    Item other = items[first ? link.b : link.a];
	    int post = first ? link.postA : link.postB, otherPost = first ? link.postB : link.postA;
	    int side = other.side(otherPost);
	    int alignX = other.x + other.postX[otherPost] - item.postX[post], alignY = other.y + other.postY[otherPost] - item.postY[post];
	    int gap = 8 * random(5);
	    if (kind < 5 && side <= DOWN) {
		item.x = alignX;
		item.y = snap(side == DOWN ? other.y + other.bottom - item.top + gap : other.y + other.top - item.bottom - gap, GRID);
	    } else if (kind == 5) {
		// Neben das Nachbarsymbol, etwa für einen parallelen Zweig.
		item.x = snap(random(2) == 0 ? other.x + other.right - item.left + gap : other.x + other.left - item.right - gap, GRID);
		item.y = random(2) == 0 ? snap(alignY, GRID) : other.y;
	    } else {
		item.x = random(2) == 0 ? alignX : item.x;
		item.y = snap(alignY + (random(2 * spread + 1) - spread), GRID);
	    }
	} else {
	    item.x = snap(item.x + random(2 * spread + 1) - spread, GRID);
	    item.y = snap(item.y + random(2 * spread + 1) - spread, GRID);
	}
    }

    private void anneal(int[] open, int steps, double hot) {
	if (open.length == 0) return;
	double heat = hot;
	for (int step = 0; step < steps; step++) {
	    if (step % 32 == 0) heat = hot * Math.pow(.01, step / (double) steps);
	    int index = open[random(open.length)];
	    Item item = items[index];
	    int x = item.x, y = item.y;
	    double before = itemCost(index);
	    if (random(8) == 0 && open.length > 1) {
		// Zwei Symbole tauschen.
		int partner = open[random(open.length)];
		if (partner == index) continue;
		Item other = items[partner];
		int ox = other.x, oy = other.y;
		before += itemCost(partner);
		item.x = ox; item.y = oy; other.x = x; other.y = y;
		double change = itemCost(index) + itemCost(partner) - before;
		if (!free(index) || !free(partner) || !accept(change, heat)) { item.x = x; item.y = y; other.x = ox; other.y = oy; }
		continue;
	    }
	    propose(index, 40 + (int) (heat * 2));
	    double change = itemCost(index) - before;
	    if (!accept(change, heat) || !free(index)) { item.x = x; item.y = y; }
	}
    }
    private boolean accept(double change, double heat) {
	return change <= 0 || Math.exp(-change / heat) * 10000 > random(10000);
    }

    /** Letzter Schliff: Nur Verbesserungen, jetzt mit Blick auf verdeckte Wege. */
    private double polish(int[] open, int steps) {
	double cost = total();
	for (int step = 0; step < steps && open.length > 0; step++) {
	    int index = open[random(open.length)];
	    Item item = items[index];
	    int x = item.x, y = item.y;
	    propose(index, 64);
	    if (item.x == x && item.y == y) continue;
	    double change = free(index) ? totalChange(index, x, y) : 0;
	    if (change < -1e-6) {
		cost += change;
		int[] swap = first; first = nextFirst; nextFirst = swap;
		swap = second; second = nextSecond; nextSecond = swap;
	    } else { item.x = x; item.y = y; }
	}
	return cost;
    }

    private int[] positions() {
	int[] result = new int[items.length * 2];
	for (int i = 0; i < items.length; i++) { result[2 * i] = items[i].x; result[2 * i + 1] = items[i].y; }
	return result;
    }
    private void restore(int[] saved) {
	for (int i = 0; i < items.length; i++) { items[i].x = saved[2 * i]; items[i].y = saved[2 * i + 1]; }
    }

    /** Startaufstellung: Stufe um Stufe von den Quellen weg, eine Zeile je Stufe. */
    private void layers() {
	int n = items.length;
	int[] level = new int[n], order = new int[n];
	Arrays.fill(level, -1);
	int head = 0, tail = 0;
	for (int i = 0; i < n; i++) if (items[i].source && items[i].linked) { level[i] = 0; order[tail++] = i; }
	for (int start = 0; start <= n; start++) {
	    while (head < tail) {
		int i = order[head++];
		for (int k : linksOf[i]) {
		    int next = links[k].a == i ? links[k].b : links[k].a;
		    if (level[next] < 0) { level[next] = level[i] + 1; order[tail++] = next; }
		}
	    }
	    if (start < n && level[start] < 0 && items[start].linked) { level[start] = 0; order[tail++] = start; }
	}
	int[] edge = new int[n + 1];
	for (int k = 0; k < tail; k++) {
	    Item item = items[order[k]];
	    item.x = snap(edge[level[order[k]]] - item.left, GRID);
	    item.y = level[order[k]] * 256;
	    edge[level[order[k]]] = item.x + item.right + GRID;
	}
    }

    /** known: Symbole haben schon eine Lage und sollen möglichst dort bleiben. */
    void arrange(boolean known) {
	if (items.length == 0) return;
	int[] open = movable();
	boolean pinned = false;
	for (Item item : items) pinned |= item.fixed && item.linked;
	double best = Double.MAX_VALUE;
	int[] result = positions();
	if (known) {
	    // Neue Symbole suchen sich einen freien Platz neben ihren Nachbarn.
	    for (int index : open) if (!free(index)) seek(index);
	    polish(open, 60 * open.length);
	    if (!pinned) toOrigin();
	    park();
	    best = drawnCost();
	    result = positions();
	}
	if (!pinned) {
	    // Viele Entwürfe grob schätzen, nur die besten zeichnen. Ein bekannter Plan weicht nur, wenn es sich deutlich lohnt.
	    double limit = known ? best * .8 : best;
	    // Kleine Schaltungen rechnen schnell und dürfen mehr Entwürfe ausprobieren. Ein großer bekannter Plan
	    // bekommt nur wenige, sonst wartet man nach jeder Leitung.
	    boolean small = links.length <= 15, large = known && links.length > LARGE;
	    int attempts = small ? 3 * ATTEMPTS : large ? 2 : ATTEMPTS, drawn = small ? 5 * DRAWN : large ? 1 : DRAWN;
	    int[][] drafts = new int[drawn][];
	    double[] guesses = new double[drawn];
	    Arrays.fill(guesses, Double.MAX_VALUE);
	    for (int attempt = 0; attempt < attempts; attempt++) {
		seed = 7 + attempt * 991;
		layers();
		anneal(open, STEPS * open.length, 500);
		double guess = polish(open, 60 * open.length) + guessCrossings() * 2 * CROSSING;
		int at = drawn;
		while (at > 0 && guesses[at - 1] > guess) at--;
		if (at == drawn) continue;
		for (int k = drawn - 1; k > at; k--) { drafts[k] = drafts[k - 1]; guesses[k] = guesses[k - 1]; }
		drafts[at] = positions(); guesses[at] = guess;
	    }
	    for (int[] draft : drafts) {
		if (draft == null) continue;
		restore(draft);
		toOrigin();
		park();
		double cost = drawnCost();
		if (cost < limit) { limit = cost; result = positions(); }
	    }
	}
	restore(result);
	if (pinned) park();
    }

    private static final int ATTEMPTS = 8, DRAWN = 2, STEPS = 1000, LARGE = 40;

    /** Kreuzungen, wenn jede Leitung höchstens einmal abbiegt. */
    private int guessCrossings() {
	int n = links.length, count = 0;
	int[] line = new int[n * 4];
	for (int k = 0; k < n; k++) {
	    Item a = items[links[k].a], b = items[links[k].b];
	    int ax = a.x + a.postX[links[k].postA], ay = a.y + a.postY[links[k].postA];
	    int bx = b.x + b.postX[links[k].postB], by = b.y + b.postY[links[k].postB];
	    // Senkrecht aus dem oberen oder unteren Anschluss, dann waagerecht.
	    boolean down = a.side(links[k].postA) <= DOWN;
	    line[4 * k] = down ? ax : bx; line[4 * k + 1] = down ? ay : by;
	    line[4 * k + 2] = down ? bx : ax; line[4 * k + 3] = down ? by : ay;
	}
	// Je Leitung: senkrecht bei x0 von y0 nach y1, waagerecht bei y1 von x0 nach x1.
	for (int i = 0; i < 4 * n; i += 4) for (int k = 0; k < 4 * n; k += 4)
	    if (i != k && between(line[i], line[k], line[k + 2]) && between(line[k + 3], line[i + 1], line[i + 3])) count++;
	return count;
    }
    private static boolean between(int v, int p, int q) { return v > Math.min(p, q) && v < Math.max(p, q); }

    /** Länge, Knicke und Kreuzungen des fertig gezeichneten Plans. */
    private double drawnCost() {
	ArrayList<Point> starts = new ArrayList<Point>(), ends = new ArrayList<Point>();
	for (Link link : links) {
	    Item a = items[link.a], b = items[link.b];
	    starts.add(new Point(a.x + a.postX[link.postA], a.y + a.postY[link.postA]));
	    ends.add(new Point(b.x + b.postX[link.postB], b.y + b.postY[link.postB]));
	}
	openGrid();
	double sum = 0;
	hurry = 7;
	ArrayList<ArrayList<Point>> routes = routeAll(starts, ends);
	hurry = 5;
	for (ArrayList<Point> route : routes) {
	    if (route == null) { sum += 3000; continue; }
	    // Jede Kreuzung zählt bei beiden Leitungen, also doppelt.
	    sum += priceOf(route);
	}
	for (Item item : items) if (item.linked) sum += (Math.abs(item.x) + Math.abs(item.y)) * .1;
	return sum;
    }

    private void seek(int index) {
	Item item = items[index];
	double least = Double.MAX_VALUE;
	int x = item.x, y = item.y, bestX = x, bestY = y;
	for (int i = 0; i < 400; i++) {
	    item.x = x; item.y = y;
	    propose(index, 100 + i * 2);
	    double cost = free(index) ? itemCost(index) : Double.MAX_VALUE;
	    if (cost < least) { least = cost; bestX = item.x; bestY = item.y; }
	}
	item.x = bestX; item.y = bestY;
    }

    private void toOrigin() {
	int x = Integer.MAX_VALUE, y = Integer.MAX_VALUE;
	for (Item item : items) if (item.linked) { x = Math.min(x, item.x + item.left); y = Math.min(y, item.y + item.top); }
	if (x == Integer.MAX_VALUE) return;
	x = snap(x, GRID); y = snap(y, GRID);
	for (Item item : items) if (item.linked) { item.x -= x; item.y -= y; }
    }

    /** Symbole ohne Leitung stehen gesammelt unter dem Plan. */
    private void park() {
	int width = 960, x = 0, y = 0, row = 0;
	boolean any = false;
	for (Item item : items) if (item.linked) { any = true; width = Math.max(width, item.x + item.right); y = Math.max(y, item.y + item.bottom); }
	if (any) y += 48;
	for (Item item : items) {
	    if (item.linked || item.fixed) continue;
	    int w = item.right - item.left;
	    if (x > 0 && x + w > width) { x = 0; y += row + GRID; row = 0; }
	    item.x = snap(x - item.left, GRID);
	    item.y = snap(y - item.top, GRID);
	    x += w + GRID;
	    row = Math.max(row, item.bottom - item.top);
	}
    }

    // ---------- Leitungen ----------

    private static final int BLOCKED = 1, HORIZONTAL = 2, VERTICAL = 4, CORNER = 8, TEXT = 16, WORD = 32, EDGE = 64;
    private int cols, rows, originX, originY;
    private byte[] cells;
    // Wie viele Leitungen die Zelle waagerecht, senkrecht und als Ecke belegen.
    private short[] users;
    private int[] cost, from, stamp, heapKey, heapScore;
    private int heapSize, round;

    /** Raster anlegen: Körper und Anschlüsse sperren, Beschriftungen nur ungern überqueren. */
    void openGrid() {
	int x1 = Integer.MAX_VALUE, y1 = Integer.MAX_VALUE, x2 = Integer.MIN_VALUE, y2 = Integer.MIN_VALUE;
	if (items.length == 0) x1 = y1 = x2 = y2 = 0;
	for (Item item : items) {
	    x1 = Math.min(x1, item.x + item.left); y1 = Math.min(y1, item.y + item.top);
	    x2 = Math.max(x2, item.x + item.right); y2 = Math.max(y2, item.y + item.bottom);
	}
	originX = snap(x1, GRID) - 14 * GRID; originY = snap(y1, GRID) - 14 * GRID;
	cols = (x2 - originX) / GRID + 15; rows = (y2 - originY) / GRID + 15;
	cells = new byte[cols * rows];
	users = new short[cells.length * 3];
	if (cost == null || cost.length < cells.length * 4) {
	    cost = new int[cells.length * 5]; from = new int[cost.length]; stamp = new int[cost.length];
	    heapKey = new int[4096]; heapScore = new int[4096]; round = 0;
	}
	for (Item item : items) {
	    mark(item.x + item.left + 8, item.y + item.top + 8, item.x + item.right - 8, item.y + item.bottom - 8, TEXT);
	    // Schrift rechts neben dem Körper oder darüber, und ein schmaler Rand rund um den Körper.
	    int right = item.x + item.bodyRight, top = item.y + item.bodyTop;
	    if (item.right - item.bodyRight > 60) mark(right + 4, top + 4, item.x + item.right - 4, item.y + item.bodyBottom - 4, WORD);
	    if (item.bodyTop - item.top > 48) mark(item.x + item.bodyLeft + 8, item.y + item.top + 8, right - 8, top - 16, WORD);
	    mark(item.x + item.bodyLeft - 7, top - 7, right + 7, item.y + item.bodyBottom + 7, EDGE);
	    mark(item.x + item.bodyLeft + 1, item.y + item.bodyTop + 1, item.x + item.bodyRight - 1, item.y + item.bodyBottom - 1, BLOCKED);
	}
	for (Item item : items) for (int i = 0; i < item.postX.length; i++) {
	    int cell = cell(item.x + item.postX[i], item.y + item.postY[i]);
	    if (cell >= 0) cells[cell] |= BLOCKED;
	}
    }
    private void mark(int x1, int y1, int x2, int y2, int flag) {
	for (int r = Math.max(0, (y1 - originY + GRID - 1) / GRID); r < rows && originY + r * GRID <= y2; r++)
	    for (int c = Math.max(0, (x1 - originX + GRID - 1) / GRID); c < cols && originX + c * GRID <= x2; c++) cells[r * cols + c] |= flag;
    }
    private static int extra(int flags) {
	return (flags & (TEXT | WORD | EDGE)) == 0 ? 0 : (flags & WORD) != 0 ? WORDS : (flags & EDGE) != 0 ? NEAR : LABEL;
    }
    private int cell(int x, int y) {
	if ((x - originX) % GRID != 0 || (y - originY) % GRID != 0) return -1;
	int c = (x - originX) / GRID, r = (y - originY) / GRID;
	return c < 0 || r < 0 || c >= cols || r >= rows ? -1 : r * cols + c;
    }

    /** Trägt eine verlegte Leitung ein oder nimmt sie wieder heraus. */
    void occupy(ArrayList<Point> route, boolean add) {
	for (int i = 1; i < route.size(); i++) {
	    Point a = route.get(i - 1), b = route.get(i);
	    if (a.x != b.x && a.y != b.y) continue;
	    int flag = a.y == b.y ? HORIZONTAL : VERTICAL;
	    int stepX = Integer.signum(b.x - a.x) * GRID, stepY = Integer.signum(b.y - a.y) * GRID;
	    int length = Math.max(Math.abs(b.x - a.x), Math.abs(b.y - a.y)) / GRID;
	    for (int k = 0; k <= length; k++) {
		int cell = cell(a.x + k * stepX, a.y + k * stepY);
		if (cell < 0) continue;
		boolean corner = (k == 0 && i > 1) || (k == length && i < route.size() - 1);
		// Mehrere Leitungen teilen sich Zellen, etwa an Klemmen. Erst die letzte gibt die Zelle frei.
		count(3 * cell + (flag == HORIZONTAL ? 0 : 1), cell, flag, add);
		if (corner) count(3 * cell + 2, cell, CORNER, add);
	    }
	}
    }

    private void count(int slot, int cell, int flag, boolean add) {
	users[slot] += add ? 1 : -1;
	if (users[slot] > 0) cells[cell] |= flag; else cells[cell] &= ~flag;
    }

    private void push(int key, int score) {
	if (heapSize == heapKey.length) { heapKey = Arrays.copyOf(heapKey, heapSize * 2); heapScore = Arrays.copyOf(heapScore, heapSize * 2); }
	int i = heapSize++;
	while (i > 0) {
	    int parent = (i - 1) >> 1;
	    if (heapScore[parent] <= score) break;
	    heapKey[i] = heapKey[parent]; heapScore[i] = heapScore[parent]; i = parent;
	}
	heapKey[i] = key; heapScore[i] = score;
    }
    private int pop() {
	int top = heapKey[0], key = heapKey[--heapSize], score = heapScore[heapSize], i = 0;
	for (;;) {
	    int child = 2 * i + 1;
	    if (child >= heapSize) break;
	    if (child + 1 < heapSize && heapScore[child + 1] < heapScore[child]) child++;
	    if (heapScore[child] >= score) break;
	    heapKey[i] = heapKey[child]; heapScore[i] = heapScore[child]; i = child;
	}
	heapKey[i] = key; heapScore[i] = score;
	return top;
    }

    // Entwürfe suchen gieriger und damit schneller, der fertige Plan genauer.
    private int hurry = 5;
    private int ahead(int c, int r, int dir, int goalC, int goalR) {
	int dx = goalC - c, dy = goalR - r;
	int bends = dx == 0 && dy == 0 ? 0 : dx * DX[dir] + dy * DY[dir] <= 0 ? BEND : dx != 0 && dy != 0 ? BEND : 0;
	return ((Math.abs(dx) + Math.abs(dy)) * GRID + bends) * hurry / 4;
    }

    int routeCost;
    /** Kürzester ruhiger Weg oder null. Die Kosten stehen danach in routeCost. */
    ArrayList<Point> route(int ax, int ay, int bx, int by) {
	int start = cell(ax, ay), goal = cell(bx, by);
	if (start < 0 || goal < 0) return null;
	int goalC = goal % cols, goalR = goal / cols;
	round++; heapSize = 0;
	int free = ~BLOCKED;
	byte startCell = cells[start], goalCell = cells[goal];
	cells[start] &= free; cells[goal] &= free;
	int found = -1;
	for (int d = 0; d < 4; d++) {
	    int key = start * 4 + d;
	    cost[key] = 0; from[key] = -1; stamp[key] = round;
	    push(key, 0);
	}
	while (heapSize > 0) {
	    int score = heapScore[0], key = pop(), cell = key >> 2, dir = key & 3, c = cell % cols, r = cell / cols;
	    if (score > cost[key] + ahead(c, r, dir, goalC, goalR)) continue;
	    if (cell == goal) { found = key; break; }
	    for (int d = 0; d < 4; d++) {
		if ((d ^ 1) == dir) continue;
		// An einer Kreuzung darf keine Leitung abbiegen, das sähe wie eine Verbindung aus.
		if (d != dir && (cell == start || (cells[cell] & (HORIZONTAL | VERTICAL)) != 0)) continue;
		int nc = c + DX[d], nr = r + DY[d];
		if (nc < 0 || nr < 0 || nc >= cols || nr >= rows) continue;
		int next = nr * cols + nc, flags = cells[next];
		if (next != goal && (flags & (BLOCKED | CORNER)) != 0) continue;
		if (next != goal && (flags & (d <= DOWN ? VERTICAL : HORIZONTAL)) != 0) continue;
		int price = cost[key] + GRID + (d != dir ? BEND : 0) + extra(flags);
		if (next != goal && (flags & (d <= DOWN ? HORIZONTAL : VERTICAL)) != 0) price += CROSSING;
		int nextKey = next * 4 + d;
		if (stamp[nextKey] == round && cost[nextKey] <= price) continue;
		stamp[nextKey] = round; cost[nextKey] = price; from[nextKey] = key;
		push(nextKey, price + ahead(nc, nr, d, goalC, goalR));
	    }
	}
	cells[start] = startCell; cells[goal] = goalCell;
	if (found < 0) return null;
	routeCost = cost[found];
	ArrayList<Point> result = new ArrayList<Point>();
	int lastDir = -1;
	for (int key = found; key >= 0; key = from[key]) {
	    // Ein Eckpunkt liegt dort, wo der folgende Schritt eine andere Richtung hat.
	    if (lastDir != (key & 3) || from[key] < 0) result.add(0, new Point(originX + (key >> 2) % cols * GRID, originY + (key >> 2) / cols * GRID));
	    lastDir = key & 3;
	}
	return result;
    }

    /** Kosten eines schon eingetragenen Wegs, nachdem er aus dem Raster genommen wurde. */
    int priceOf(ArrayList<Point> route) {
	int sum = (route.size() - 2) * BEND;
	for (int i = 1; i < route.size(); i++) {
	    Point a = route.get(i - 1), b = route.get(i);
	    boolean horizontal = a.y == b.y;
	    int stepX = Integer.signum(b.x - a.x) * GRID, stepY = Integer.signum(b.y - a.y) * GRID;
	    int length = Math.max(Math.abs(b.x - a.x), Math.abs(b.y - a.y)) / GRID;
	    for (int k = 1; k <= length; k++) {
		int cell = cell(a.x + k * stepX, a.y + k * stepY);
		sum += GRID;
		if (cell < 0) continue;
		sum += extra(cells[cell]);
		if ((cells[cell] & (horizontal ? VERTICAL : HORIZONTAL)) != 0 && (k < length || i < route.size() - 1)) sum += CROSSING;
	    }
	}
	return sum;
    }

    /** Verlegt alle Leitungen, kurze zuerst, und bessert danach jede noch einmal nach. null: kein freier Weg. */
    ArrayList<ArrayList<Point>> routeAll(ArrayList<Point> starts, ArrayList<Point> ends) {
	int n = starts.size();
	ArrayList<ArrayList<Point>> routes = new ArrayList<ArrayList<Point>>();
	ArrayList<Integer> order = new ArrayList<Integer>();
	for (int i = 0; i < n; i++) {
	    routes.add(null);
	    int at = order.size();
	    while (at > 0 && reach(starts, ends, order.get(at - 1)) > reach(starts, ends, i)) at--;
	    order.add(at, i);
	}
	for (int i : order) {
	    ArrayList<Point> route = route(starts.get(i).x, starts.get(i).y, ends.get(i).x, ends.get(i).y);
	    routes.set(i, route);
	    if (route != null) occupy(route, true);
	}
	for (int pass = 0; pass < (hurry > 5 ? 0 : 2); pass++) {
	    boolean better = false;
	    for (int i : order) {
		ArrayList<Point> old = routes.get(i);
		if (old != null) occupy(old, false);
		int price = old == null ? Integer.MAX_VALUE : priceOf(old);
		ArrayList<Point> next = route(starts.get(i).x, starts.get(i).y, ends.get(i).x, ends.get(i).y);
		if (next != null && routeCost < price) { routes.set(i, next); better = true; }
		if (routes.get(i) != null) occupy(routes.get(i), true);
	    }
	    if (!better) break;
	}
	return routes;
    }
    /** Eine Leitung, die ihren Weg behält. */
    void keep(ArrayList<Point> route) { occupy(route, true); }

    private static int reach(ArrayList<Point> starts, ArrayList<Point> ends, int i) {
	return Math.abs(starts.get(i).x - ends.get(i).x) + Math.abs(starts.get(i).y - ends.get(i).y);
    }
}
