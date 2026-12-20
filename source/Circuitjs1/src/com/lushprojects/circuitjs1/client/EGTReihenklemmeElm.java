package com.lushprojects.circuitjs1.client;

import com.google.gwt.xml.client.Document;
import com.google.gwt.xml.client.Element;

/** An electrically continuous terminal with two separately accessible posts. */
class EGTReihenklemmeElm extends CircuitElm {
    String designation = "X1:1";

    public EGTReihenklemmeElm(int x, int y) {
        super(x, y);
        x2 = x;
        y2 = y + 64;
        setPoints();
    }

    public EGTReihenklemmeElm(int x, int y, int x2, int y2, int flags, StringTokenizer st) {
        super(x, y, x2, y2, flags);
        if (st.hasMoreTokens()) designation = CustomLogicModel.unescape(st.nextToken());
    }

    int getDumpType() { return 489; }
    boolean isWireEquivalent() { return true; }
    boolean isRemovableWire() { return true; }
    double getVoltageDiff() { return 0; }

    String dump() { return super.dump() + " " + CustomLogicModel.escape(designation); }

    void dumpXml(Document doc, Element elem) {
        super.dumpXml(doc, elem);
        XMLSerializer.dumpAttr(elem, "des", designation);
    }

    void undumpXml(XMLDeserializer xml) {
        super.undumpXml(xml);
        designation = xml.parseStringAttr("des", designation);
    }

    void draw(Graphics g) {
        Point center = interpPoint(point1, point2, .5);
        setVoltageColor(g, volts[0]);
        drawThickLine(g, point1, point2);
        drawThickCircle(g, center.x, center.y, 9);
        doDots(g);
        g.setColor(whiteColor);
        g.setFont(EGTStyle.pinLabelFont());
        g.drawString(designation, center.x + 14, center.y + 4);
        int width = (int) g.context.measureText(designation).getWidth();
        setBbox(point1, point2, 10);
        adjustBbox(center.x + 14, center.y - 10, center.x + 14 + width, center.y + 8);
        drawPosts(g);
    }

    void getInfo(String[] info) {
        info[0] = "Reihenklemme " + designation;
        info[1] = "V = " + getVoltageText(volts[0]);
        info[2] = "I = " + getCurrentDText(current);
    }
}
