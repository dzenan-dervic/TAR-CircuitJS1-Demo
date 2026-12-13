package com.lushprojects.circuitjs1.client;

/** Passive end switch or safety edge, actuated by the gate process. */
class EGTTorSensorElm extends EGTSchwimmerschalterElm {
    public EGTTorSensorElm(int x, int y) { super(x, y); designation = "S1"; }
    public EGTTorSensorElm(int x, int y, int x2, int y2, int f, StringTokenizer st) {
        super(x, y, x2, y2, f, st);
    }
    int getDumpType() { return 487; }
    String getXmlDumpType() { return "EGTTorSensor"; }
    String getChipName() { return "EGT-Endschalter / Sicherheitsleiste"; }
    String processName() { return process == 0 ? "Endlage oben" : process == 1 ? "Endlage unten" : "Sicherheitsleiste"; }
    void updateGate(double position, boolean obstacle, boolean edge) {
        processLinked = true;
        if (handTest) return;
        if (process == 0) {
            if (position >= 99.5) setActuated(true);
            else if (position <= 98.5) setActuated(false);
        } else if (process == 1) {
            if (position <= .5) setActuated(true);
            else if (position >= 1.5) setActuated(false);
        } else setActuated(edge);
    }
    void drawChip(Graphics g) {
        int[] b = new int[4]; boxBounds(b);
        int cx = (b[0] + b[2]) / 2;
        int top = b[1] + 14, bottom = b[3] - 14;
        Color stroke = needsHighlight() ? selectColor : lightGrayColor;
        g.save(); g.setColor(stroke); g.setLineWidth(2);
        g.drawLine(pins[0].post.x, pins[0].post.y, cx, top);
        g.drawLine(cx, bottom, pins[1].post.x, pins[1].post.y);
        int left = b[0];
        if (process == 2) {
            if (isNC()) EGTStyle.drawNcContact(g, cx, top, bottom, contactClosed(), stroke);
            else EGTStyle.drawNoContact(g, cx, top, bottom, contactClosed(), stroke);
        } else {
            int rollerX = cx - 26;
            drawRollerLimitSwitch(g, cx, top, bottom, rollerX, stroke);
            left = rollerX - 5;
        }
        EGTStyle.drawPinLabelBeside(g,this,pins[0].post.x,pins[0].post.y,isNC()?"11":"13",whiteColor);
        EGTStyle.drawPinLabelBeside(g,this,pins[1].post.x,pins[1].post.y,isNC()?"12":"14",whiteColor);
        int[] ab = EGTStyle.drawHousingAnno(g,this,b[0],b[1],b[2],b[3],whiteColor,designation,
            processName(), (handTest?"Handtest · ":"")+(contactClosed()?"geschlossen":"offen"));
        adjustBbox(left,ab[1],ab[2],ab[3]); drawPosts(g); g.restore();
    }

    private void drawRollerLimitSwitch(Graphics g, int x, int top, int bottom, int rollerX, Color stroke) {
        boolean normallyClosed = isNC();
        boolean closed = contactClosed();
        int hook = EGTStyle.ncHook(bottom - top);
        int tipX = closed ? x : x - 14;
        if (normallyClosed) tipX = EGTStyle.ncTipX(x, top, bottom, closed);
        int tipY = normallyClosed ? EGTStyle.ncTipY(top, bottom, closed) : top;
        int rollerY = (top + bottom) / 2;
        int rollerRadius = 5;

        g.setColor(stroke);
        g.setLineWidth(1.5);
        g.context.beginPath();
        g.context.arc(rollerX, rollerY, rollerRadius, 0, 2 * Math.PI);
        g.context.stroke();
        for (int offset = -2; offset <= 2; offset += 4) {
            int y = rollerY + offset;
            int bladeX = x + (tipX - x) * (bottom - y) / (bottom - tipY);
            g.drawLine(rollerX + rollerRadius, y, bladeX, y);
        }

        g.setLineWidth(2);
        if (normallyClosed) g.drawLine(x, top, x + hook, top);
        if (!normallyClosed && !closed) g.setColor(EGTStyle.COL_CONTACT_OPEN);
        g.drawLine(x, bottom, tipX, tipY);
    }
    public EditInfo getChipEditInfo(int n) {
        if (n <= 1) return super.getChipEditInfo(n);
        if (n == 2) {
            EditInfo ei = new EditInfo("Betätigung durch Anlage",0); ei.choice = new Choice();
            ei.choice.add("Endlage oben"); ei.choice.add("Endlage unten"); ei.choice.add("Sicherheitsleiste");
            ei.choice.select(process); return ei;
        }
        if (n == 3) {
            EditInfo ei = new EditInfo("Betätigung (Handtest unabhängig von Position)",0);
            ei.choice = new Choice(); ei.choice.add("Automatisch / Anlage");
            ei.choice.add("Handtest: nicht betätigt"); ei.choice.add("Handtest: betätigt");
            ei.choice.select(handTest?(actuated?2:1):0); return ei;
        }
        return null;
    }
    public void setChipEditValue(int n, EditInfo ei) {
        if (n <= 1) super.setChipEditValue(n,ei);
        if (n == 2) process = ei.choice.getSelectedIndex();
        if (n == 3) { int mode=ei.choice.getSelectedIndex(); handTest=mode!=0; if(handTest)setActuated(mode==2); }
    }
}
