package com.lushprojects.circuitjs1.client;

import com.google.gwt.xml.client.Document;
import com.google.gwt.xml.client.Element;
import com.lushprojects.circuitjs1.client.util.Locale;
import java.util.Vector;

/**
 * Potenzialschiene oder Reihenklemmenblock als ein Bauteil mit nummerierten Klemmen.
 * Jede gebrückte Gruppe ist ein idealer Knoten wie ein Draht, ohne Widerstand und ohne Zustand.
 */
class EGTKlemmenblockElm extends CircuitElm implements EGTDesignatable {
    static final int MAX_POLES = 12;
    /** Abstände quer zum Balken, gemessen von der ersten Klemmenreihe. */
    static final int BAR = 48, DEPTH = 112, BOX_TOP = 16, BOX_BOTTOM = 96;
    /** Klemmen liegen auf der anderen Seite des Balkens (nach dem Spiegeln). */
    static final int FLAG_MIRROR = 1;
    static final Color COL_NEUTRAL = new Color(0xD9, 0xA0, 0x3C);
    private static int nextLabel;

    String designation = "X1";
    String potential = "L1";
    int poles = 5;
    int spacing = 64;
    /** Reihenklemmen: Anschlüsse oben und unten statt nur auf einer Seite. */
    boolean twoSided;
    /** links[i]: Klemme i + 1 und i + 2 sind gebrückt. */
    boolean links[] = allLinks(5);

    private final String label = "label:\nKlemmenblock " + nextLabel++ + ":";
    private Point posts[];
    private double currents[], dots[], activity[];
    private int ux = 1, uy, vx, vy = 1;

    public EGTKlemmenblockElm(int xx, int yy) {
	super(xx, yy);
	resize();
    }

    public EGTKlemmenblockElm(int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
	super(xa, ya, xb, yb, f);
	if (st.hasMoreTokens()) designation = CustomLogicModel.unescape(st.nextToken());
	if (st.hasMoreTokens()) potential = CustomLogicModel.unescape(st.nextToken());
	if (st.hasMoreTokens()) poles = Integer.parseInt(st.nextToken());
	if (st.hasMoreTokens()) twoSided = "2".equals(st.nextToken());
	if (st.hasMoreTokens()) spacing = Integer.parseInt(st.nextToken());
	links = parseLinks(st.hasMoreTokens() ? CustomLogicModel.unescape(st.nextToken()) : "", clampPoles(poles, twoSided));
	resize();
    }

    /** Für die Verdrahtungswerkstatt: owners[i] == owners[i - 1] heißt gebrückt. */
    EGTKlemmenblockElm(int xx, int yy, String designation, String potential, int spacing,
		       boolean twoSided, int[] owners) {
	super(xx, yy);
	this.designation = designation;
	this.potential = potential;
	this.spacing = spacing;
	this.twoSided = twoSided;
	poles = owners.length;
	links = new boolean[Math.max(0, poles - 1)];
	for (int i = 1; i < poles; i++) links[i - 1] = owners[i] == owners[i - 1];
	resize();
    }

    public String egtDesignation() { return designation; }
    public void setEgtDesignation(String d) { if (d != null) designation = d; }
    public String egtNote() { return ""; }
    public void setEgtNote(String s) { }

    static int clampPoles(int n, boolean twoSided) {
	return Math.max(twoSided ? 1 : 2, Math.min(MAX_POLES, n));
    }

    static boolean[] allLinks(int poles) {
	boolean all[] = new boolean[Math.max(0, poles - 1)];
	for (int i = 0; i < all.length; i++) all[i] = true;
	return all;
    }

    /** "1-3 5-6" bedeutet: 1, 2, 3 verbunden und 5, 6 verbunden. */
    static String linksText(boolean links[]) {
	StringBuffer text = new StringBuffer();
	for (int i = 0; i < links.length; i++) {
	    if (!links[i]) continue;
	    int first = i;
	    while (i < links.length && links[i]) i++;
	    if (text.length() > 0) text.append(' ');
	    text.append(first + 1).append('-').append(i + 1);
	}
	return text.toString();
    }

    static boolean[] parseLinks(String text, int poles) {
	boolean links[] = new boolean[Math.max(0, poles - 1)];
	for (String range : text.split("[ ,;]+")) {
	    String ends[] = range.split("[-–]");
	    if (ends.length != 2) continue;
	    try {
		int first = Integer.parseInt(ends[0].trim()), last = Integer.parseInt(ends[1].trim());
		for (int i = Math.max(1, first); i < last && i <= links.length; i++) links[i - 1] = true;
	    } catch (NumberFormatException e) {
		// Unlesbare Angabe: Diese Klemmen bleiben getrennt.
	    }
	}
	return links;
    }

    /** Erste Klemme der gebrückten Gruppe, zu der Anschluss n gehört. */
    int groupOf(int n) {
	int pole = n % poles;
	while (pole > 0 && links[pole - 1]) pole--;
	return pole;
    }

    private void resize() {
	poles = clampPoles(poles, twoSided);
	spacing = Math.max(32, Math.min(160, spacing / 8 * 8));
	boolean old[] = links;
	if (old.length != poles - 1) {
	    links = new boolean[poles - 1];
	    for (int i = 0; i < links.length; i++) links[i] = i < old.length ? old[i] : !twoSided;
	}
	int n = getPostCount();
	posts = new Point[n];
	currents = new double[n];
	// Strompunkte je Klemme, dahinter je Balkenstück.
	dots = new double[n + poles];
	activity = new double[n + poles];
	allocNodes();
	setPoints();
	resetBounds();
    }

    private void resetBounds() {
	Point a = at(-margin(), -4), b = at(length() + margin(), twoSided ? DEPTH + 4 : BOX_BOTTOM + 4);
	setBbox(a.x, a.y, b.x, b.y);
    }

    private int length() { return (poles - 1) * spacing; }
    private int margin() { return Math.min(32, spacing * 2 / 5); }
    private Point at(int along, int across) {
	return new Point(x + ux * along + vx * across, y + uy * along + vy * across);
    }

    int getDumpType() { return 490; }
    String getXmlDumpType() { return "EGTKlemmenblock"; }
    int getPostCount() { return twoSided ? poles * 2 : poles; }
    Point getPost(int n) { return posts[n]; }

    boolean isWireEquivalent() { return true; }
    boolean isRemovableWire() { return true; }
    boolean getConnection(int n1, int n2) { return groupOf(n1) == groupOf(n2); }
    double getVoltageDiff() { return 0; }
    boolean canViewInScope() { return false; }

    // Jeder Anschluss ist ein eigener Abschnitt vom Klemmpunkt zum gemeinsamen Knoten seiner Gruppe.
    int getBusWidth() { return getPostCount(); }
    Point getConnectedPost(int n) {
	int group = groupOf(n);
	return n == group ? null : posts[group];
    }
    void getWireSegments(Vector<SimulationManager.WireSegment> list) {
	for (int i = 0; i < getPostCount(); i++)
	    list.add(new SimulationManager.WireSegment(this, i, SimulationManager.pointKey(posts[i]), label + groupOf(i)));
    }

    /** Strom, der am Anschluss n in den Block hineinfließt. */
    void setWireCurrent(int n, double c) {
	currents[n] = c;
	double sum = 0;
	for (double each : currents) sum += Math.abs(each);
	current = sum / 2;
    }
    double getCurrentIntoNode(int n) { return -currents[n]; }

    void setPoints() {
	if (posts == null) return;
	int dx = x2 - x, dy = y2 - y;
	boolean upright = Math.abs(dy) > Math.abs(dx);
	ux = upright ? 0 : dx < 0 ? -1 : 1;
	uy = upright ? (dy < 0 ? -1 : 1) : 0;
	int side = (flags & FLAG_MIRROR) != 0 ? -1 : 1;
	vx = -uy * side;
	vy = ux * side;
	int span = Math.max(length(), spacing);
	x2 = x + ux * span;
	y2 = y + uy * span;
	super.setPoints();
	for (int i = 0; i < posts.length; i++)
	    posts[i] = at(i % poles * spacing, i < poles ? 0 : DEPTH);
    }

    // Jede Spiegelung kehrt die Klemmenseite um, eine Drehung besteht aus zwei Spiegelungen.
    void flipX(int center2, int count) { flags ^= FLAG_MIRROR; super.flipX(center2, count); }
    void flipY(int center2, int count) { flags ^= FLAG_MIRROR; super.flipY(center2, count); }
    void flipXY(int xmy, int count) { flags ^= FLAG_MIRROR; super.flipXY(xmy, count); }

    void addRoutingObstacle(WireRouter router) {
	// Auch zwischen den Anschlüssen frei halten, sonst sieht eine Kreuzung wie eine Verbindung aus.
	Point a = at(-margin(), 8), b = at(length() + margin(), twoSided ? DEPTH - 8 : BOX_BOTTOM);
	router.addObstacle(a.x, a.y, b.x, b.y);
    }

    /** Überdeckt der um dx, dy verschobene Block das andere Bauteil oder dessen Beschriftung? */
    boolean covers(CircuitElm other, int dx, int dy) {
	Point a = at(-margin(), 0), b = at(length() + margin(), twoSided ? DEPTH : BOX_BOTTOM);
	Rectangle area = other.getBoundingBox();
	int gap = 8;
	return Math.max(a.x, b.x) + dx + gap > area.x && Math.min(a.x, b.x) + dx - gap < area.x + area.width
	    && Math.max(a.y, b.y) + dy + gap > area.y && Math.min(a.y, b.y) + dy - gap < area.y + area.height;
    }

    /** Läuft ein Leitungsweg aus geraden Stücken über die Klemmen oder den Balken? */
    boolean isCrossedBy(Iterable<Point> route) {
	Point a = at(-margin(), 4), b = at(length() + margin(), twoSided ? DEPTH - 4 : BOX_BOTTOM), last = null;
	int left = Math.min(a.x, b.x), right = Math.max(a.x, b.x), top = Math.min(a.y, b.y), bottom = Math.max(a.y, b.y);
	for (Point p : route) {
	    if (last != null && Math.max(p.x, last.x) >= left && Math.min(p.x, last.x) <= right
		    && Math.max(p.y, last.y) >= top && Math.min(p.y, last.y) <= bottom) return true;
	    last = p;
	}
	return false;
    }

    int getMouseDistance(int gx, int gy) {
	Point a = at(-margin(), BOX_TOP), b = at(length() + margin(), BOX_BOTTOM);
	// Eine Leitung genau unter der Maus geht vor.
	if (gx >= Math.min(a.x, b.x) && gx <= Math.max(a.x, b.x) && gy >= Math.min(a.y, b.y) && gy <= Math.max(a.y, b.y))
	    return 25;
	int best = 1000000;
	for (Point p : posts) best = Math.min(best, Graphics.distanceSq(p.x, p.y, gx, gy));
	return best <= 400 ? best : -1;
    }

    static Color potentialColor(String potential) {
	if (potential.equals("L1") || potential.equals("L")) return EGTStyle.COL_L1;
	if (potential.equals("L2")) return EGTStyle.COL_L2;
	if (potential.equals("L3")) return EGTStyle.COL_L3;
	if (potential.equals("N") || potential.equals("0V")) return EGTStyle.COL_N;
	if (potential.equals("PE")) return EGTStyle.COL_PE_G;
	if (potential.equals("+24")) return EGTStyle.COL_DC_PLUS;
	return COL_NEUTRAL;
    }

    String title() {
	if (potential.length() == 0) return designation;
	return designation + " · " + (potential.equals("+24") ? "+24 V" : potential.equals("0V") ? "0 V" : potential);
    }

    private void conductor(Graphics g, Point a, Point b, int post) {
	if (needsHighlight()) EGTStyle.drawConductor(g, a.x, a.y, b.x, b.y, selectColor, 3);
	else EGTStyle.drawLiveConductor(g, a.x, a.y, b.x, b.y, potentialColor(potential), volts[post], 3, potential.equals("PE"));
    }

    /** Stromlose Abschnitte bleiben ohne Punkte, auch wenn im selben Block woanders Strom fließt. */
    private void drawFlow(Graphics g, Point a, Point b, double flow, int part) {
	activity[part] = Math.max(Math.abs(flow), activity[part] * 0.125);
	dots[part] = activity[part] < 1e-8 ? 0 : updateDotCount(flow, dots[part]);
	drawDots(g, a, b, dots[part]);
    }

    void draw(Graphics g) {
	Point corner = at(-margin(), BOX_TOP), far = at(length() + margin(), BOX_BOTTOM);
	int left = Math.min(corner.x, far.x), top = Math.min(corner.y, far.y);
	int right = Math.max(corner.x, far.x), bottom = Math.max(corner.y, far.y);
	resetBounds();

	g.setColor(needsHighlight() ? selectColor : lightGrayColor);
	g.setLineWidth(1);
	g.setLineDash(8, 5);
	g.drawRect(left, top, right - left, bottom - top);
	g.setLineDash(0, 0);

	double along = 0;
	for (int i = 0; i < poles; i++) {
	    Point node = at(i * spacing, BAR);
	    if (i > 0 && !links[i - 1]) along = 0;
	    along += currents[i] + (twoSided ? currents[i + poles] : 0);
	    if (i < poles - 1 && links[i]) {
		Point next = at((i + 1) * spacing, BAR);
		conductor(g, node, next, i);
		drawFlow(g, node, next, along, posts.length + i);
	    }
	    for (int post = i; post < posts.length; post += poles) {
		conductor(g, posts[post], node, post);
		drawFlow(g, posts[post], node, currents[post], post);
	    }
	}
	g.setColor(whiteColor);
	for (int i = 0; i < poles; i++) {
	    int ends = (twoSided ? 2 : 1) + (i > 0 && links[i - 1] ? 1 : 0) + (i < poles - 1 && links[i] ? 1 : 0);
	    Point node = at(i * spacing, BAR);
	    if (ends > 2) g.fillOval(node.x - 3, node.y - 3, 7, 7);
	}
	drawLabels(g, left, top, right, bottom);
	drawPosts(g);
    }

    private void drawLabels(Graphics g, int left, int top, int right, int bottom) {
	g.save();
	g.context.setTextAlign("left");
	g.context.setTextBaseline("middle");
	g.setColor(whiteColor);
	g.setFont(EGTStyle.pinLabelFont());
	for (int i = 0; i < poles; i++) {
	    Point p = at(i * spacing, (BOX_TOP + BAR) / 2);
	    if (uy == 0) g.drawString("" + (i + 1), p.x + 6, p.y);
	    else g.drawString("" + (i + 1), p.x - 4, p.y - 9);
	}
	g.setFont(new Font("normal", 0, 13));
	String title = title();
	int width = (int) Math.ceil(g.context.measureText(title).getWidth());
	int tx = left + 8, ty;
	if (uy != 0) ty = bottom + 10;
	else if (twoSided) { tx = right + 6; ty = at(0, BAR).y; }
	else ty = at(0, (BAR + BOX_BOTTOM) / 2 + 4).y;
	g.drawString(title, tx, ty);
	adjustBbox(tx, ty - 8, tx + width, ty + 8);
	g.restore();
    }

    String dump() {
	return super.dump() + " " + CustomLogicModel.escape(designation) + " " + CustomLogicModel.escape(potential)
	    + " " + poles + " " + (twoSided ? 2 : 1) + " " + spacing + " " + CustomLogicModel.escape(linksText(links));
    }

    void dumpXml(Document doc, Element elem) {
	super.dumpXml(doc, elem);
	XMLSerializer.dumpAttr(elem, "des", designation);
	XMLSerializer.dumpAttr(elem, "pot", potential);
	XMLSerializer.dumpAttr(elem, "n", poles);
	XMLSerializer.dumpAttr(elem, "rows", twoSided ? 2 : 1);
	XMLSerializer.dumpAttr(elem, "sp", spacing);
	XMLSerializer.dumpAttr(elem, "br", linksText(links));
    }

    void undumpXml(XMLDeserializer xml) {
	super.undumpXml(xml);
	designation = xml.parseStringAttr("des", designation);
	potential = xml.parseStringAttr("pot", potential);
	poles = xml.parseIntAttr("n", poles);
	twoSided = xml.parseIntAttr("rows", twoSided ? 2 : 1) == 2;
	spacing = xml.parseIntAttr("sp", spacing);
	links = parseLinks(xml.parseStringAttr("br", linksText(links)), clampPoles(poles, twoSided));
	resize();
    }

    void getInfo(String[] info) {
	info[0] = Locale.LS(twoSided ? "Reihenklemmen" : "Potenzialschiene") + " " + title();
	int line = 1;
	for (int i = 0; i < poles && line < info.length - 1; i++) {
	    if (groupOf(i) != i) continue;
	    int last = i;
	    while (last < poles - 1 && links[last]) last++;
	    info[line++] = (i + 1) + (last > i ? "–" + (last + 1) : "") + ": V = " + getVoltageText(volts[i]);
	}
    }

    public EditInfo getEditInfo(int n) {
	// In der Verdrahtungswerkstatt kommen Klemmenzahl und Brücken von der Montageplatte.
	if (app.ui != null && app.ui.workbenchLayout) return null;
	if (n == 0) return new EditInfo("Bezeichnung", designation);
	if (n == 1) return new EditInfo("Potenzial", potential);
	if (n == 2) return new EditInfo("Klemmen", poles, twoSided ? 1 : 2, MAX_POLES).setDimensionless().disallowSliders();
	if (n == 3) return EditInfo.createCheckbox("Anschlüsse oben und unten", twoSided);
	if (n == 4) return new EditInfo("Gebrückte Klemmen, z. B. 1-3 5-6", linksText(links));
	return null;
    }

    public void setEditValue(int n, EditInfo ei) {
	if (n == 0) designation = ei.textf.getText().trim();
	if (n == 1) potential = ei.textf.getText().trim();
	if (n == 2) poles = clampPoles((int) Math.round(ei.value), twoSided);
	if (n == 3) twoSided = ei.checkbox.getState();
	if (n == 4) links = parseLinks(ei.textf.getText(), poles);
	resize();
    }
}
