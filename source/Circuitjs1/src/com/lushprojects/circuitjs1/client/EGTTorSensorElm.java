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
        int cx = (b[0] + b[2]) / 2, cy = (b[1] + b[3]) / 2;
        Color stroke = needsHighlight() ? selectColor : lightGrayColor;
        g.save(); g.setColor(stroke); g.setLineWidth(2);
        g.drawLine(pins[0].post.x, pins[0].post.y, cx, b[1] + 14);
        g.drawLine(cx, b[3] - 14, pins[1].post.x, pins[1].post.y);
        if (isNC()) EGTStyle.drawNcContact(g, cx, b[1]+14, b[3]-14, contactClosed(), stroke);
        else EGTStyle.drawNoContact(g, cx, b[1]+14, b[3]-14, contactClosed(), stroke);
        int ax = b[0] - 16;
        g.setLineDash(3,3); g.drawLine(ax, cy, cx-3, cy); g.setLineDash(0,0);
        if (process == 2) { g.drawRect(ax-12, cy-6, 20, 12); }
        else {
            g.drawLine(ax-8, cy+12, ax, cy);
            g.context.beginPath(); g.context.arc(ax, cy-5, 5, 0, 2*Math.PI); g.context.stroke();
        }
        EGTStyle.drawPinLabelBeside(g,this,pins[0].post.x,pins[0].post.y,isNC()?"11":"13",whiteColor);
        EGTStyle.drawPinLabelBeside(g,this,pins[1].post.x,pins[1].post.y,isNC()?"12":"14",whiteColor);
        int[] ab = EGTStyle.drawHousingAnno(g,this,b[0],b[1],b[2],b[3],whiteColor,designation,
            processName(), (handTest?"Handtest · ":"")+(contactClosed()?"geschlossen":"offen"));
        adjustBbox(ax-18,ab[1],ab[2],ab[3]); drawPosts(g); g.restore();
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
