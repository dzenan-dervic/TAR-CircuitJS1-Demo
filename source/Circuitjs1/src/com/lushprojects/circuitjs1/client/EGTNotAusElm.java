package com.lushprojects.circuitjs1.client;

/** Latched NC emergency button, released explicitly rather than on pointer-up. */
class EGTNotAusElm extends EGTTasterElm {
    public EGTNotAusElm(int x, int y) {
        super(x, y); designation = "S0"; configure();
    }
    public EGTNotAusElm(int x, int y, int x2, int y2, int f, StringTokenizer st) {
        super(x, y, x2, y2, f, st); configure();
    }
    void configure() { momentary = false; flags |= EGTStyle.FLAG_TASTER_NC; }
    void toggle() { setWorkbenchPressed(true); }
    void mouseUp() {}
    Rectangle getSwitchRect() {
        return new Rectangle(bodyLeft - 14, bodyTop,
            bodyRight - bodyLeft + 14, bodyBottom - bodyTop);
    }
    void drawZh(Graphics g, Color stroke) {
        int cx = posts[0].x, h = bodyBottom - bodyTop;
        int contactTop = bodyTop + Math.max(12, h / 5);
        int pivotY = bodyBottom - Math.max(12, h / 5);
        boolean closed = contactClosed();
        int tipX = EGTStyle.ncTipX(cx, contactTop, pivotY, closed);
        int tipY = EGTStyle.ncTipY(contactTop, pivotY, closed);
        int armX = (cx + tipX) / 2, armY = (pivotY + tipY) / 2;
        int capX = bodyLeft, radius = Math.max(6, Math.min(10, h / 8));
        int stemEnd = capX + radius + 2;
        int latchX = (stemEnd + armX) / 2, latchWidth = Math.max(4, radius / 2);

        g.save();
        g.setColor(stroke);
        g.setLineWidth(2.0);
        g.drawLine(cx, posts[0].y, cx, contactTop);
        g.drawLine(cx, pivotY, cx, posts[1].y);
        EGTStyle.drawNcContact(g, cx, contactTop, pivotY, closed, stroke);

        g.setLineWidth(2.0);
        g.context.beginPath();
        g.context.arc(capX, armY, radius, Math.PI / 2, Math.PI * 1.5);
        g.context.stroke();
        g.drawLine(capX, armY - radius, capX, armY + radius);
        g.drawLine(capX, armY, stemEnd, armY);
        g.setLineDash(5, 3);
        g.drawLine(stemEnd + 3, armY, latchX - latchWidth, armY);
        g.drawLine(latchX + latchWidth, armY, armX, armY);
        g.setLineDash(0, 0);
        g.drawLine(latchX - latchWidth, armY, latchX, armY + radius);
        g.drawLine(latchX, armY + radius, latchX + latchWidth, armY);

        g.setFont(EGTStyle.pinLabelFont());
        EGTStyle.drawPinLabelBeside(g, this, posts[0].x, posts[0].y, "11", whiteColor);
        EGTStyle.drawPinLabelBeside(g, this, posts[1].x, posts[1].y, "12", whiteColor);
        EGTStyle.drawDesigAndNote(g, this, designation, bodyRight + 8, bodyTop + 14);
        String state = closed ? "Öffner · entriegelt" : "Öffner · verriegelt";
        g.setColor(whiteColor);
        g.drawString(state, bodyRight + 8, bodyBottom - 6);
        int textWidth = Math.max(EGTStyle.measureDesigNote(g, this, designation),
            (int) g.context.measureText(state).getWidth());
        adjustBbox(capX - radius - 3, posts[0].y - 22,
            bodyRight + textWidth + 16, posts[1].y + 18);
        if (closed && Math.abs(current) >= EGTStyle.I_DOT_MIN) {
            curcount = updateDotCount(current, curcount);
            drawDots(g, posts[0], posts[1], curcount);
        } else curcount = 0;
        g.restore();
    }
    public EditInfo getEditInfo(int n) {
        if (n < 2) return super.getEditInfo(n);
        if (n == 2) return EditInfo.createCheckbox("Not-Aus gedrückt (zum Entriegeln ausschalten)", pressed());
        return null;
    }
    public void setEditValue(int n, EditInfo ei) {
        if (n < 2) super.setEditValue(n, ei);
        else if (n == 2) setWorkbenchPressed(ei.checkbox.getState());
        configure();
        if (app != null) app.needAnalyze();
    }
    void getInfo(String[] info) {
        super.getInfo(info);
        info[0] = "Not-Aus (" + designation + ")";
        info[1] = pressed() ? "Verriegelt · Öffner offen" : "Entriegelt · Öffner geschlossen";
    }
    void undumpXml(XMLDeserializer xml) { super.undumpXml(xml); configure(); }
    int getDumpType() { return 486; }
    String getXmlDumpType() { return "EGTNotAus"; }
}
