/*
    TAR-Dervic EGT: Treppenlichtautomat gekoppelt (MOD-REL-02 / SCHUETZ-11), Dump 471
*/

package com.lushprojects.circuitjs1.client;

/**
 * Vierleiter: Spule A1/A2 (Taster–N) + Schließer L–Lampe.
 * Impuls startet/nachtriggert Ausschaltverzögerung; D nur über Edit.
 * Optik Workbench: Rechteck + Schrägstrich, Fallschirm-Schließer, ohne Gehäuse.
 */
class EGTTreppenlichtElm extends ChipElm implements EGTDesignatable {
    static final int DEF_SIZE_X = 9;
    static final int DEF_SIZE_Y = 7;
    static final int MIN_SIZE_Y = DEF_SIZE_Y;
    static final int N_A1 = 0, N_A2 = 1, N_LAMP = 2, N_L = 3;
    static final double DEF_NOM_POW = 5;
    static final double DEF_NOM_V = 230;
    static final double DEF_DELAY = 3;
    static final double R_ON = 0.05;

    static final int FLAG_THREE_WIRE = 1 << 23;
    static final int FLAG_SIDE_PINS = 1 << 24;
    boolean threeWireArmed = true;
    double threeWireQuiet;

    boolean threeWire() { return (flags & FLAG_THREE_WIRE) != 0; }
    int lampNode() { return threeWire() ? N_A1 : N_LAMP; }
    int lineNode() { return threeWire() ? N_LAMP : N_L; }

    String designation = "Q1";
    String note = "";
    double nom_pow = DEF_NOM_POW;
    double nom_v = DEF_NOM_V;
    double resistance = DEF_NOM_V * DEF_NOM_V / DEF_NOM_POW;
    double delay = DEF_DELAY;
    boolean dauerlicht;
    boolean timedOn;
    boolean coilOn;
    double waitAccum;
    double lastSimTime = Double.NaN;
    double contactCurrent;
    double contactCurCount;
    EGTSchuetzCoilHold hold = new EGTSchuetzCoilHold();

    public String egtDesignation() { return designation; }
    public void setEgtDesignation(String d) {
	if (d != null)
	    designation = d;
    }
    public String egtNote() { return note; }
    public void setEgtNote(String s) { note = EGTNote.clamp(s); }

    public EGTTreppenlichtElm(int xx, int yy) {
	super(xx, yy);
	flags &= ~EGTStyle.FLAG_UEBERSICHT;
	setSize(1);
	sizeX = DEF_SIZE_X;
	sizeY = DEF_SIZE_Y;
	updateResistance();
	layoutPins();
	syncEndpoints();
    }

    public EGTTreppenlichtElm(int xa, int ya, int xb, int yb, int f,
			     StringTokenizer st) {
	super(xa, ya, xb, yb, f, st);
	flags &= ~EGTStyle.FLAG_UEBERSICHT;
	setSize(1);
	if (st.hasMoreTokens()) {
	    String t = st.nextToken();
	    try {
		sizeX = Integer.parseInt(t);
		if (st.hasMoreTokens())
		    sizeY = Integer.parseInt(st.nextToken());
		if (st.hasMoreTokens())
		    designation = CustomLogicModel.unescape(st.nextToken());
		if (st.hasMoreTokens())
		    delay = Double.parseDouble(st.nextToken());
		if (st.hasMoreTokens())
		    nom_pow = Double.parseDouble(st.nextToken());
		if (st.hasMoreTokens())
		    nom_v = Double.parseDouble(st.nextToken());
		if (st.hasMoreTokens())
		    dauerlicht = Double.parseDouble(st.nextToken()) != 0;
	    } catch (Exception e) {
		designation = CustomLogicModel.unescape(t);
	    }
	}
	sizeX = DEF_SIZE_X;
	sizeY = DEF_SIZE_Y;
	if (delay < 0)
	    delay = 0;
	if (nom_pow <= 0)
	    nom_pow = DEF_NOM_POW;
	if (nom_v <= 0)
	    nom_v = DEF_NOM_V;
	updateResistance();
	if (dauerlicht)
	    timedOn = true;
	layoutPins();
	syncEndpoints();
    
	note = EGTNote.readOptional(st);
}

    void updateResistance() {
	resistance = nom_v * nom_v / nom_pow;
	if (resistance < 1)
	    resistance = 1;
    }

    boolean isDigitalChip() { return false; }
    boolean nonLinear() { return true; }

    String getChipName() { return "EGT-Treppenlichtautomat"; }

    int getPostCount() { return threeWire() ? 3 : 4; }
    int getVoltageSourceCount() { return 0; }

    void setupPins() {
	sizeX = DEF_SIZE_X;
	sizeY = DEF_SIZE_Y;
	pins = new Pin[getPostCount()];
	for (int i = 0; i < pins.length; i++) {
	    pins[i] = new Pin(0, SIDE_N, "");
	    pins[i].output = false;
	}
	placePins();
    }

    void layoutPins() {
	if (pins == null || pins.length != getPostCount())
	    setupPins();
	else
	    placePins();
    }

    void placePins() {
        if (threeWire() || (flags & FLAG_SIDE_PINS) != 0) {
            pins[0].pos = threeWire() ? 3 : 1;
            pins[0].side0 = pins[0].side = SIDE_E;
            pins[0].text = "";
            pins[1].pos = 5;
            pins[1].side0 = pins[1].side = SIDE_W;
            pins[1].text = "";
            int supply = lineNode();
            pins[supply].pos = 1;
            pins[supply].side0 = pins[supply].side = SIDE_W;
            pins[supply].text = "";
            if (!threeWire()) {
                pins[N_LAMP].pos = 5;
                pins[N_LAMP].side0 = pins[N_LAMP].side = SIDE_E;
                pins[N_LAMP].text = "";
            }
            return;
        }
	sizeX = DEF_SIZE_X;
	if (sizeY < MIN_SIZE_Y)
	    sizeY = MIN_SIZE_Y;
	int[] col = new int[2];
	EGTStyle.evenPinPos(2, sizeX, 1, col);
	pins[N_A1].pos = col[0];
	pins[N_A1].side0 = SIDE_N;
	pins[N_A1].side = SIDE_N;
	pins[N_A1].output = false;
	pins[N_A2].pos = col[0];
	pins[N_A2].side0 = SIDE_S;
	pins[N_A2].side = SIDE_S;
	pins[N_A2].output = false;
	pins[N_LAMP].pos = col[1];
	pins[N_LAMP].side0 = SIDE_N;
	pins[N_LAMP].side = SIDE_N;
	pins[N_LAMP].output = false;
	pins[N_L].pos = col[1];
	pins[N_L].side0 = SIDE_S;
	pins[N_L].side = SIDE_S;
	pins[N_L].output = false;
    }

    void syncEndpoints() {
	if (cspc2 < 1)
	    setSize(1);
	x2 = x + sizeX * cspc2;
	y2 = y + sizeY * cspc2;
	setPoints();
    }

    void setPoints() {
	super.setPoints();
	if (cspc < 1)
	    return;
	int xr = x + cspc2 - cspc;
	int yr = y - cspc;
	int xs = sizeX * cspc2;
	int ys = sizeY * cspc2;
	setBbox(xr - 8, yr - 28, xr + xs + 100, yr + ys + 24);
    }

    boolean getConnection(int n1, int n2) {
	return EGTSchuetzLink.pinPair(n1, n2, N_A1, N_A2);
    }

    boolean getMatrixConnection(int n1, int n2) {
	if (getConnection(n1, n2))
	    return true;
	return EGTSchuetzLink.pinPair(n1, n2, lampNode(), lineNode());
    }

    void stamp() {
        sim.stampNonLinear(nodes[N_A1]);
        if (!threeWire())
            sim.stampResistor(nodes[N_A1], nodes[N_A2], resistance);
	EGTStyle.stampOpenRef(sim, nodes[N_A1]);
	EGTStyle.stampOpenRef(sim, nodes[N_A2]);
	sim.stampNonLinear(nodes[lampNode()]);
	sim.stampNonLinear(nodes[lineNode()]);
    }

    void startIteration() {}
    void execute() {}

    double coilPower() {
	return current * (volts[N_A1] - volts[N_A2]);
    }

    double contactPower() {
	if (!contactClosed())
	    return 0;
	return contactCurrent * (volts[lampNode()] - volts[lineNode()]);
    }

    double getPower() { return coilPower(); }

    boolean contactClosed() {
	return dauerlicht || timedOn;
    }

    /** Übernimmt die in der Werkstatt eingestellten Werte. */
    void configure(double seconds, boolean permanent) {
	delay = Math.max(.1, seconds);
	if (permanent != dauerlicht)
	    setDauerlicht(permanent);
    }

    void setDauerlicht(boolean d) {
	dauerlicht = d;
	waitAccum = 0;
	lastSimTime = sim.t;
	if (d)
	    timedOn = true;
	else
	    timedOn = coilOn;
	if (CircuitElm.app != null)
	    CircuitElm.app.needAnalyze();
    }

    boolean currentVisible(double i) {
	double iNom = nom_v / Math.max(resistance, 1);
	return Math.abs(i) > iNom * 0.05;
    }

    /** Nachlauf in Simulationszeit, wie bei den Zeitrelais (F230). */
    void tickTimer() {
	double now = sim.t;
	if (dauerlicht) {
	    timedOn = true;
	    waitAccum = 0;
	    lastSimTime = now;
	    return;
	}
	if (coilOn) {
	    timedOn = true;
	    waitAccum = 0;
	    lastSimTime = now;
	    return;
	}
	if (timedOn && !Double.isNaN(lastSimTime)) {
	    if (now > lastSimTime)
		waitAccum += now - lastSimTime;
	    if (waitAccum >= delay)
		timedOn = false;
	}
	lastSimTime = now;
    }

    String timerLabel() {
	if (dauerlicht)
	    return "D Dauerbetrieb";
	if (timedOn && !coilOn && delay > 0)
	    return CircuitElm.getUnitText(waitAccum, "s") + " / "
		    + CircuitElm.getUnitText(delay, "s");
	return "T " + settingLabel();
    }

    /** Eingestellter Wert, gleich geschrieben wie am Gerät der Montageplatte. */
    String settingLabel() {
	return dauerlicht ? "Dauerlicht"
		: "Nachlauf " + String.valueOf(Math.round(delay * 100) / 100.).replace('.', ',') + " s";
    }

    void reset() {
	super.reset();
	hold.reset();
        threeWireArmed = true;
        threeWireQuiet = 0;
	coilOn = false;
	waitAccum = 0;
	lastSimTime = Double.NaN;
	timedOn = dauerlicht;
	contactCurrent = 0;
    }

    void doStep() {
        if (threeWire() && !contactClosed())
            sim.stampResistor(nodes[N_A1], nodes[N_A2], resistance);
	// Immer Masse-Bezug an beiden Polen (Freeze/Singular, auch bei D
	// ohne verdrahtete Last). Geschlossen zusätzlich R_ON.
	EGTStyle.stampOpenRef(sim, nodes[lampNode()]);
	EGTStyle.stampOpenRef(sim, nodes[lineNode()]);
	if (contactClosed())
	    sim.stampResistor(nodes[lampNode()], nodes[lineNode()], R_ON);
    }

    void calculateCurrent() {
	EGTStyle.clearPinCurrents(pins);
        if (threeWire()) {
            // Q2 trennt nach dem Anzug den gemeinsamen Taster-/Lampendraht von der Spule.
            current = contactClosed() ? 0 : (volts[N_A1] - volts[N_A2]) / resistance;
        } else {
            current = (volts[N_A1] - volts[N_A2]) / resistance;
        }
	if (currentVisible(current))
	    EGTStyle.pinCurrentThru(pins, N_A1, N_A2, current);
	if (!contactClosed()) {
	    contactCurrent = 0;
	    return;
	}
	contactCurrent = (volts[lampNode()] - volts[lineNode()]) / R_ON;
	if (currentVisible(contactCurrent))
	    EGTStyle.pinCurrentThru(pins, lampNode(), lineNode(), contactCurrent);
    }

    // Spule, Kontakt und Nachlauf wechseln erst nach dem gültigen Zeitschritt.
    void stepFinished() {
        double v = Math.abs(volts[N_A1] - volts[N_A2]);
        if (threeWire()) {
            coilOn = false;
            if (!contactClosed()) {
                boolean active = hold.update(current, nom_v / resistance, sim.timeStep);
                if (v < nom_v * .02)
                    threeWireQuiet += sim.timeStep;
                else
                    threeWireQuiet = 0;
                if (threeWireQuiet >= .03)
                    threeWireArmed = true;
                if (active && threeWireArmed) {
                    coilOn = true;
                    threeWireArmed = false;
                    threeWireQuiet = 0;
                }
            } else {
                hold.reset();
            }
        } else if (v < nom_v * 0.15) {
	    hold.reset();
	    coilOn = false;
	} else {
	    coilOn = hold.update(current, nom_v / resistance, sim.timeStep);
	}
	tickTimer();
    }

    void boxBounds(int out[]) {
	int xr = x + cspc2 - cspc;
	int yr = y - cspc;
	out[0] = xr;
	out[1] = yr;
	out[2] = xr + sizeX * cspc2;
	out[3] = yr + sizeY * cspc2;
    }

    void drawChip(Graphics g) {
        if (threeWire() || (flags & FLAG_SIDE_PINS) != 0) {
            super.drawChip(g);
            drawSideSchematic(g);
            return;
        }
	g.save();
	try {
	    int[] b = new int[4];
	    boxBounds(b);
	    Color stroke = needsHighlight() ? selectColor : lightGrayColor;
	    drawZh(g, b[0], b[1], b[2], b[3], stroke);
	    drawPosts(g);
	} finally {
	    g.restore();
	}
    }

    /** Wechsler: linker Kontakt mit Haken (Ruhelage), rechter Kontakt als Schließer. */
    void drawChangeover(Graphics g, int pivotX, int pivotY, int topY, boolean right) {
        g.drawLine(pivotX - 10, topY, pivotX - 2, topY);
        g.drawLine(pivotX, pivotY, right ? pivotX + 10 : pivotX - 7, right ? topY : topY - 4);
    }

    // Inneres Schaltbild nach Blatt 6.14; die äußeren Klemmen bleiben unverändert.
    void drawSideSchematic(Graphics g) {
        int[] b = new int[4];
        boxBounds(b);
        int left = b[0], top = b[1], right = b[2];
        int coilX = left + 40, coilY = top + 40;
        int railY = top + 6, feedX = right - 14, outX = right - 6;
        int lineY = pins[lineNode()].stub.y;
        int neutralY = pins[N_A2].stub.y;
        int triggerY = pins[N_A1].stub.y;
        int lampY = pins[lampNode()].stub.y;
        // Q1 zeigt den Zeitkontakt. Im Dauerbetrieb überbrückt ihn Q2.
        boolean timed = contactClosed() && !dauerlicht;
        Color stroke = needsHighlight() ? selectColor : whiteColor;
        g.save();
        try {
            g.setColor(stroke);
            g.setLineWidth(1.5);
            // L über die obere Schiene zum Kontakt Q1 und zu D von Q2.
            g.drawLine(left, lineY, left + 10, lineY);
            g.drawLine(left + 10, lineY, left + 10, railY);
            g.drawLine(left + 10, railY, feedX, railY);
            EGTStyle.drawZeitCoil(g, coilX, coilY, 10, true, stroke, false);
            g.setLineWidth(1.5);
            int modeX, modeTop = top + 62, modeY = top + 86, actuatorX;
            if (threeWire()) {
                // Q1 ist Wechsler: in Ruhe liegt die Spule an T, im Nachlauf L.
                int pivotX = left + 88;
                modeX = pivotX + 10;
                g.drawLine(coilX, coilY + 5, coilX, neutralY);
                g.drawLine(coilX, neutralY, left, neutralY);
                g.drawLine(coilX, coilY - 5, coilX, top + 16);
                g.drawLine(coilX, top + 16, pivotX - 10, top + 16);
                g.drawLine(pivotX - 10, top + 16, pivotX - 10, top + 28);
                g.drawLine(pivotX + 10, railY, pivotX + 10, top + 28);
                drawChangeover(g, pivotX, top + 50, top + 28, timed);
                g.drawLine(pivotX, top + 50, pivotX, modeTop);
                drawDelayLink(g, coilX + 10, pivotX - (timed ? -5 : 4), coilY, stroke);
                g.drawLine(modeX, modeY, modeX, top + 100);
                g.drawLine(modeX, top + 100, outX, top + 100);
                g.drawLine(outX, top + 100, outX, triggerY);
                g.drawLine(outX, triggerY, right, triggerY);
                actuatorX = left + 48;
            } else {
                int contactX = left + 84;
                modeX = contactX + 10;
                g.drawLine(coilX, coilY - 5, coilX, top + 16);
                g.drawLine(coilX, top + 16, left + 14, top + 16);
                g.drawLine(left + 14, top + 16, left + 14, neutralY);
                g.drawLine(left + 14, neutralY, left, neutralY);
                // Zeitkontakt Q1 als Schließer.
                g.drawLine(contactX, railY, contactX, top + 28);
                g.drawLine(contactX, top + 50, contactX - (timed ? 0 : 10), top + 28);
                g.drawLine(contactX, top + 50, contactX, modeTop);
                drawDelayLink(g, coilX + 10, contactX - (timed ? 0 : 5), coilY, stroke);
                // Erster Kontakt von Q2: T verbindet die Spule mit den Tastern.
                int triggerX = coilX + 10;
                g.drawLine(coilX, coilY + 5, coilX, modeTop);
                drawChangeover(g, triggerX, modeY, modeTop, dauerlicht);
                g.drawLine(triggerX + 10, modeTop, triggerX + 10, modeTop - 6);
                g.drawLine(triggerX, modeY, triggerX, top + 102);
                g.drawLine(triggerX, top + 102, outX, top + 102);
                g.drawLine(outX, top + 102, outX, lampY + 5);
                g.context.beginPath();
                g.context.arc(outX, lampY, 5, Math.PI / 2, -Math.PI / 2, true);
                g.context.stroke();
                g.drawLine(outX, lampY - 5, outX, triggerY);
                g.drawLine(outX, triggerY, right, triggerY);
                g.drawLine(modeX, modeY, modeX, lampY);
                g.drawLine(modeX, lampY, right, lampY);
                actuatorX = left + 20;
            }
            // Betriebsartenschalter Q2: T über den Zeitkontakt, D direkt an L.
            drawChangeover(g, modeX, modeY, modeTop, dauerlicht);
            g.drawLine(modeX + 10, modeTop, modeX + 10, top + 54);
            g.drawLine(modeX + 10, top + 54, feedX, top + 54);
            g.drawLine(feedX, top + 54, feedX, railY);
            int actuatorY = top + 76;
            g.drawLine(actuatorX, actuatorY - 4, actuatorX, actuatorY + 4);
            g.drawLine(actuatorX, actuatorY, actuatorX + 5, actuatorY);
            g.drawLine(actuatorX + 5, actuatorY, actuatorX + 8, actuatorY + 5);
            g.drawLine(actuatorX + 8, actuatorY + 5, actuatorX + 11, actuatorY);
            EGTStyle.drawMechLink(g, actuatorX + 11, modeX - 3, actuatorY, stroke);
            g.setColor(stroke);
            g.setFont(new Font("SansSerif", 0, 10));
            g.drawString("L", left - 18, lineY - 6);
            g.drawString("N", left - 18, neutralY - 6);
            g.drawString(threeWire() ? "S/L'" : "T", right + 5, triggerY - 6);
            if (!threeWire()) g.drawString("L'", right + 5, neutralY - 6);
            g.drawString("Q1", left + 19, coilY - 9);
            g.drawString("Q2", threeWire() ? left + 45 : left + 18, top + 98);
            g.drawString("T", modeX - 19, modeTop + 1);
            g.drawString("D", modeX + 13, top + 51);
            g.setFont(new Font("SansSerif", 0, 12));
            g.drawString(settingLabel(), left, b[3] + 16);
        } finally {
            g.restore();
        }
    }

    /** Kopplung Spule–Kontakt mit Bogen für die Rückfallverzögerung. */
    void drawDelayLink(Graphics g, int from, int to, int cy, Color stroke) {
        EGTStyle.drawMechLink(g, from, to, cy, stroke);
        g.setColor(stroke);
        g.setLineWidth(1.5);
        g.context.beginPath();
        g.context.arc(from + 8, cy, 5, -Math.PI / 2, Math.PI / 2, false);
        g.context.stroke();
    }

    void drawZh(Graphics g, int left, int top, int right, int bottom,
		Color stroke) {
	int h = bottom - top;
	int topY = top + Math.max(10, h * 22 / 100);
	int botY = bottom - Math.max(10, h * 22 / 100);
	int cy = (topY + botY) / 2;
	int coilCx = pins[N_A1].post.x;
	int axisX = pins[N_LAMP].post.x;
	int coilW = cspc2 * 2;
	int coilH = cspc2;
	int gap = axisX - coilCx;
	if (gap > 24 && coilW > gap - 16)
	    coilW = gap - 16;
	if (coilW < 16)
	    coilW = 16;
	if (coilH > botY - topY - 8)
	    coilH = Math.max(10, botY - topY - 8);

	g.setColor(stroke);
	g.setLineWidth(2.5);
	g.context.setLineCap("butt");
	g.drawLine(coilCx, pins[N_A1].post.y, coilCx, cy - coilH / 2);
	g.drawLine(coilCx, cy + coilH / 2, coilCx, pins[N_A2].post.y);
	EGTStyle.drawCoilRect(g, coilCx, cy, coilW, coilH, false, stroke);

	int u = Math.max(12, (botY - topY) * 30 / 100);
	int contactCx = axisX - (int) Math.round(0.75 * u);
	boolean closed = contactClosed();
	g.setColor(stroke);
	g.setLineWidth(2.5);
	g.drawLine(axisX, pins[N_LAMP].post.y, axisX, topY);
	g.drawLine(axisX, botY, axisX, pins[N_L].post.y);
	EGTStyle.drawZeitContact(g, contactCx, cy, u, false, closed, true,
				 stroke);

	int linkFrom = coilCx + coilW / 2;
	int linkTo = closed ? axisX : axisX - Math.max(2, cspc / 4);
	EGTStyle.drawMechLink(g, linkFrom, linkTo, cy, stroke);

	g.setColor(whiteColor);
	EGTStyle.drawPinLabelBeside(g, this, pins[N_A1].post.x,
				    pins[N_A1].post.y, "A1", whiteColor);
	EGTStyle.drawPinLabelBeside(g, this, pins[N_A2].post.x,
				    pins[N_A2].post.y, "A2", whiteColor);
	EGTStyle.drawLampPinMark(g, this, pins[N_LAMP].post.x,
				 pins[N_LAMP].post.y, whiteColor);
	EGTStyle.drawPinLabelBeside(g, this, pins[N_L].post.x,
				    pins[N_L].post.y, "L", whiteColor);

	g.setFont(EGTStyle.pinLabelFont());
	int labX = axisX + 14;
	int extra = EGTStyle.drawDesigAndNote(g, this, designation, labX, cy - 10);
	g.drawString(timerLabel(), labX, cy + 8 + extra);
	int tw = (int) g.context.measureText(timerLabel()).getWidth();
	int tw2 = EGTStyle.measureDesigNote(g, this, designation);
	adjustBbox(left, top - 28,
		   Math.max(right, labX + Math.max(tw, tw2) + 8),
		   bottom + 20);
	g.setLineWidth(1.0);

	if (currentVisible(current)) {
	    curcount = updateDotCount(current, curcount);
	    EGTStyle.drawDotsAlong(this, g, curcount, new Point[] {
		    pins[N_A1].post,
		    new Point(coilCx, cy - coilH / 2),
		    new Point(coilCx, cy + coilH / 2),
		    pins[N_A2].post
	    });
	} else {
	    curcount = 0;
	}
	if (closed && currentVisible(contactCurrent)) {
	    contactCurCount = updateDotCount(contactCurrent, contactCurCount);
	    EGTStyle.drawDotsAlong(this, g, contactCurCount, new Point[] {
		    pins[N_LAMP].post,
		    new Point(axisX, topY),
		    new Point(axisX, botY),
		    pins[N_L].post
	    });
	} else {
	    contactCurCount = 0;
	}
    }

    String dump() {
	return super.dump() + " " + sizeX + " " + sizeY + " "
		+ CustomLogicModel.escape(designation) + " " + delay + " "
		+ nom_pow + " " + nom_v + " " + (dauerlicht ? 1 : 0) + EGTNote.dumpSuffix(note);
    }

    void dumpXml(com.google.gwt.xml.client.Document doc,
		 com.google.gwt.xml.client.Element elem) {
	super.dumpXml(doc, elem);
	XMLSerializer.dumpAttr(elem, "sx", sizeX);
	XMLSerializer.dumpAttr(elem, "sy", sizeY);
	XMLSerializer.dumpAttr(elem, "des", designation);
	EGTNote.dumpXml(elem, note);
	XMLSerializer.dumpAttr(elem, "del", delay);
	XMLSerializer.dumpAttr(elem, "np", nom_pow);
	XMLSerializer.dumpAttr(elem, "nv", nom_v);
	XMLSerializer.dumpAttr(elem, "dau", dauerlicht ? 1 : 0);
        XMLSerializer.dumpAttr(elem, "tw", threeWire() ? 1 : 0);
        XMLSerializer.dumpAttr(elem, "rail", (flags & FLAG_SIDE_PINS) != 0 ? 1 : 0);
    }

    void undumpXml(XMLDeserializer xml) {
	super.undumpXml(xml);
	flags &= ~EGTStyle.FLAG_UEBERSICHT;
        if (xml.parseIntAttr("rail", (flags & FLAG_SIDE_PINS) != 0 ? 1 : 0) != 0)
            flags |= FLAG_SIDE_PINS;
        else
            flags &= ~FLAG_SIDE_PINS;
        if (xml.parseIntAttr("tw", threeWire() ? 1 : 0) != 0)
            flags |= FLAG_THREE_WIRE;
        else
            flags &= ~FLAG_THREE_WIRE;
	designation = xml.parseStringAttr("des", designation);
	note = EGTNote.undumpXml(xml, note);
	delay = xml.parseDoubleAttr("del", delay);
	nom_pow = xml.parseDoubleAttr("np", nom_pow);
	nom_v = xml.parseDoubleAttr("nv", nom_v);
	dauerlicht = xml.parseDoubleAttr("dau", 0) != 0;
	if (delay < 0)
	    delay = 0;
	if (nom_pow <= 0)
	    nom_pow = DEF_NOM_POW;
	if (nom_v <= 0)
	    nom_v = DEF_NOM_V;
	sizeX = DEF_SIZE_X;
	sizeY = DEF_SIZE_Y;
	setSize(1);
	updateResistance();
	if (dauerlicht)
	    timedOn = true;
	layoutPins();
	syncEndpoints();
    }

    int getDumpType() { return 471; }
    String getXmlDumpType() { return "EGTTreppenlicht"; }

    void getInfo(String arr[]) {
	arr[0] = getChipName() + " (" + designation + ")";
	arr[1] = timerLabel();
	arr[2] = "Nachlauf = " + getUnitText(delay, "s");
	arr[3] = "Spule I = " + getCurrentText(current)
		+ ", P = " + getUnitText(coilPower(), "W");
	if (contactClosed())
	    arr[4] = "Kontakt I = " + getCurrentText(contactCurrent)
		    + ", P = " + getUnitText(contactPower(), "W");
	else
	    arr[4] = "Kontakt offen";
	arr[5] = "A1 = " + getVoltageText(volts[N_A1])
		+ ", A2 = " + getVoltageText(volts[N_A2]);
	arr[6] = "L = " + getVoltageText(volts[lineNode()])
		+ ", Lampe = " + getVoltageText(volts[lampNode()]);
    }

    public EditInfo getChipEditInfo(int n) {
	if (n == 0)
	    return new EditInfo("Bezeichnung", designation);
	if (n == 1)
	    return EditInfo.createCheckbox("Dauerlicht (D)", dauerlicht);
	if (n == 2)
	    return new EditInfo("Nachlaufzeit (s)", delay, 0, 0);
	if (n == 3)
	    return new EditInfo("Nennleistung Spule (W)", nom_pow, 0, 0)
		    .setPositive();
	if (n == 4)
	    return new EditInfo("Nennspannung Spule (V)", nom_v, 0, 0)
		    .setPositive();
        if (n == 5)
            return EditInfo.createCheckbox("Dreileiterschaltung (nicht nachschaltbar)", threeWire());
	return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 5 && ei.checkbox != null) {
            flags = ei.checkbox.getState() ? flags | FLAG_THREE_WIRE : flags & ~FLAG_THREE_WIRE;
            allocNodes();
            layoutPins();
            syncEndpoints();
            reset();
        }
	if (n == 0 && ei.textf != null)
	    designation = ei.textf.getText();
	if (n == 1 && ei.checkbox != null)
	    setDauerlicht(ei.checkbox.getState());
	if (n == 2) {
	    delay = ei.value;
	    if (delay < 0)
		delay = 0;
	}
	if (n == 3) {
	    nom_pow = ei.value;
	    updateResistance();
	}
	if (n == 4) {
	    nom_v = ei.value;
	    updateResistance();
	}
    }
}
