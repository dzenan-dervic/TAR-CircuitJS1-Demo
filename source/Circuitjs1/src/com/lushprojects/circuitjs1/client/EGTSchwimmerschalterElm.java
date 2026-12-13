package com.lushprojects.circuitjs1.client;

/** Potential-free float contact; process actuation never supplies an input voltage. */
class EGTSchwimmerschalterElm extends EGTUeberlastKontaktElm {
    int process = 0; // 0: low level, 1: high level, 2: well empty
    double threshold = 20, hysteresis = 2;
    boolean actuated, handTest, processLinked;

    public EGTSchwimmerschalterElm(int x, int y) {
        super(x, y);
        designation = "B1";
        flags &= ~FLAG_NC;
    }

    public EGTSchwimmerschalterElm(int x, int y, int x2, int y2, int f, StringTokenizer st) {
        super(x, y, x2, y2, f, st);
        if ("-".equals(note)) note = "";
        if (st.hasMoreTokens()) process = Integer.parseInt(st.nextToken());
        if (st.hasMoreTokens()) threshold = Double.parseDouble(st.nextToken());
        if (st.hasMoreTokens()) hysteresis = Double.parseDouble(st.nextToken());
        if (st.hasMoreTokens()) actuated = Boolean.parseBoolean(st.nextToken());
        if (st.hasMoreTokens()) handTest = Boolean.parseBoolean(st.nextToken());
        sanitize();
    }

    void sanitize() {
        process = Math.max(0, Math.min(2, process));
        if (Double.isNaN(threshold) || Double.isInfinite(threshold)) threshold = 20;
        if (Double.isNaN(hysteresis) || Double.isInfinite(hysteresis)) hysteresis = 2;
        threshold = Math.max(0, Math.min(100, threshold));
        hysteresis = Math.max(0, Math.min(20, hysteresis));
    }

    void setActuated(boolean next) {
        if (next == actuated) return;
        actuated = next;
        if (app != null) { app.needAnalyze(); app.repaint(); }
    }

    void updateProcess(double level, boolean wellHasWater) {
        processLinked = true;
        if (handTest) return;
        if (process == 2) setActuated(!wellHasWater);
        else if (process == 0) {
            if (level <= threshold) setActuated(true);
            else if (level >= threshold + hysteresis) setActuated(false);
        } else {
            if (level >= threshold) setActuated(true);
            else if (level <= threshold - hysteresis) setActuated(false);
        }
    }

    void toggle() {
        if (processLinked) handTest = true;
        setActuated(!actuated);
    }

    boolean contactClosed() { return isNC() ? !actuated : actuated; }
    String getChipName() { return "EGT-Schwimmerschalter"; }
    int getDumpType() { return 484; }
    String getXmlDumpType() { return "EGTSchwimmerschalter"; }

    String dump() {
        return super.dump() + (note.length() == 0 ? " -" : "") + " " + process
            + " " + threshold + " " + hysteresis + " " + actuated + " " + handTest;
    }

    void dumpXml(com.google.gwt.xml.client.Document doc, com.google.gwt.xml.client.Element elem) {
        super.dumpXml(doc, elem);
        XMLSerializer.dumpAttr(elem, "process", process);
        XMLSerializer.dumpAttr(elem, "threshold", threshold);
        XMLSerializer.dumpAttr(elem, "hysteresis", hysteresis);
        XMLSerializer.dumpAttr(elem, "actuated", actuated);
        XMLSerializer.dumpAttr(elem, "hand", handTest);
    }

    void undumpXml(XMLDeserializer xml) {
        super.undumpXml(xml);
        process = xml.parseIntAttr("process", process);
        threshold = xml.parseDoubleAttr("threshold", threshold);
        hysteresis = xml.parseDoubleAttr("hysteresis", hysteresis);
        actuated = xml.parseBooleanAttr("actuated", actuated);
        handTest = xml.parseBooleanAttr("hand", handTest);
        sanitize();
    }

    void drawChip(Graphics g) {
        int[] b = new int[4];
        boxBounds(b);
        int cx = (b[0] + b[2]) / 2;
        int top = b[1] + 14, bottom = b[3] - 14;
        boolean normallyClosed = isNC(), closed = contactClosed();
        int tipX = normallyClosed ? EGTStyle.ncTipX(cx, top, bottom, closed) : closed ? cx : cx - 14;
        int tipY = normallyClosed ? EGTStyle.ncTipY(top, bottom, closed) : closed ? top : top + 3;
        int floatX = cx - 31, floatY = (top + bottom) / 2;
        Color stroke = needsHighlight() ? selectColor : lightGrayColor;
        g.save();
        g.setColor(stroke);
        g.setLineWidth(2.5);
        g.drawLine(pins[0].post.x, pins[0].post.y, cx, top);
        g.drawLine(cx, bottom, pins[1].post.x, pins[1].post.y);
        if (normallyClosed) g.drawLine(cx, top, cx + EGTStyle.ncHook(bottom - top), top);
        if (!normallyClosed && !closed) g.setColor(EGTStyle.COL_CONTACT_OPEN);
        g.drawLine(cx, bottom, tipX, tipY);
        g.setColor(stroke);
        g.setLineWidth(1.5);
        g.context.beginPath();
        g.context.moveTo(floatX, floatY - 8);
        g.context.quadraticCurveTo(floatX + 8, floatY, floatX, floatY + 8);
        g.context.quadraticCurveTo(floatX - 8, floatY, floatX, floatY - 8);
        g.context.closePath();
        g.context.stroke();
        for (int offset = -2; offset <= 2; offset += 4) {
            int y = floatY + offset;
            int bladeX = cx + (tipX - cx) * (bottom - y) / (bottom - tipY);
            g.drawLine(floatX + 4, y, bladeX, y);
        }
        EGTStyle.drawPinLabelBeside(g, this, pins[0].post.x, pins[0].post.y,
            isNC() ? "11" : "13", whiteColor);
        EGTStyle.drawPinLabelBeside(g, this, pins[1].post.x, pins[1].post.y,
            isNC() ? "12" : "14", whiteColor);
        int[] ab = EGTStyle.drawHousingAnno(g, this, b[0], b[1], b[2], b[3], whiteColor,
            designation, "Schwimmer", (handTest ? "Handtest · " : "")
            + (contactClosed() ? "geschlossen" : "offen"));
        adjustBbox(Math.min(floatX - 5, ab[0]), ab[1], ab[2], ab[3]);
        drawPosts(g);
        g.restore();
    }

    void getInfo(String[] arr) {
        arr[0] = getChipName() + " (" + designation + ")";
        arr[1] = contactClosed() ? "Kontakt geschlossen" : "Kontakt offen";
        arr[2] = handTest ? "Handtest" : (processLinked ? "Anlage gekoppelt" : "Manuell bedienbar");
        arr[3] = "I = " + getCurrentText(switchCurrent);
    }

    public EditInfo getChipEditInfo(int n) {
        if (n <= 1) return super.getChipEditInfo(n);
        if (n == 2) {
            EditInfo ei = new EditInfo("Prozess", 0);
            ei.choice = new Choice();
            ei.choice.add("Behälter: Minimum"); ei.choice.add("Behälter: Maximum");
            ei.choice.add("Brunnen: Wassermangel"); ei.choice.select(process);
            return ei;
        }
        if (n == 3) return new EditInfo("Schaltpunkt (%)", threshold, 0, 100);
        if (n == 4) return new EditInfo("Hysterese (%)", hysteresis, 0, 20);
        if (n == 5) {
            EditInfo ei = new EditInfo(actuationHelpLabel(), 0);
            ei.choice = new Choice(); ei.choice.add("Automatisch / Anlage");
            ei.choice.add("Handtest: nicht betätigt"); ei.choice.add("Handtest: betätigt");
            ei.choice.select(handTest ? (actuated ? 2 : 1) : 0);
            return ei;
        }
        return null;
    }

    private String actuationHelpLabel() {
        return "<div class='egt-float-actuation-label'>Betätigung"
            + "<details class='egt-float-actuation-help'>"
            + "<summary aria-label='Info zu den Betätigungsmodi' title='Info zu den Betätigungsmodi'>"
            + "<svg aria-hidden='true' focusable='false' viewBox='0 0 24 24'>"
            + "<circle cx='12' cy='12' r='9' fill='none' stroke='currentColor' stroke-width='1.8'/>"
            + "<circle cx='12' cy='7.5' r='1' fill='currentColor'/>"
            + "<path d='M12 11v6' fill='none' stroke='currentColor' stroke-width='1.8' stroke-linecap='round'/>"
            + "</svg></summary>"
            + "<aside aria-label='Hilfe zur Betätigung des Schwimmerschalters'>"
            + "<b>Was machen die Modi?</b>"
            + "<dl><dt><b>Automatisch / Anlage</b></dt>"
            + "<dd>Normalbetrieb: Der Wasserstand betätigt den Sensor.</dd>"
            + "<dt><b>Handtest: nicht betätigt</b></dt>"
            + "<dd>Hält den Kontakt in seiner Ruhestellung, unabhängig vom Wasserstand.</dd>"
            + "<dt><b>Handtest: betätigt</b></dt>"
            + "<dd>Erzwingt die betätigte Stellung, etwa zum Testen der SPS oder eines festhängenden Sensors.</dd></dl>"
            + "<p><b>Öffner:</b> Ruhestellung = geschlossen, betätigt = offen. "
            + "Beim <b>Schließer</b> ist es umgekehrt.</p>"
            + "<p>Beispiel B2 als Öffner: „Handtest: betätigt“ öffnet den Kontakt auch bei leerem Behälter.</p>"
            + "<p><b>Der Handtest erzeugt keine Spannung.</b> Das SPS-Signal hängt weiter von Versorgung "
            + "und Verdrahtung ab. Nach dem Test wieder „Automatisch / Anlage“ wählen.</p>"
            + "</aside></details></div>";
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n <= 1) super.setChipEditValue(n, ei);
        if (n == 2) process = ei.choice.getSelectedIndex();
        if (n == 3) threshold = ei.value;
        if (n == 4) hysteresis = ei.value;
        if (n == 5) {
            int mode = ei.choice.getSelectedIndex(); handTest = mode != 0;
            if (handTest) setActuated(mode == 2);
        }
        sanitize();
    }
}
