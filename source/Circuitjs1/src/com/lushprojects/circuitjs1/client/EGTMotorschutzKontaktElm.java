package com.lushprojects.circuitjs1.client;

/** Auxiliary contact of a protective switch, resolved independently of contactors. */
class EGTMotorschutzKontaktElm extends EGTUeberlastKontaktElm {
    public EGTMotorschutzKontaktElm(int x, int y) { super(x, y); }
    public EGTMotorschutzKontaktElm(int x, int y, int x2, int y2, int f, StringTokenizer st) {
        super(x, y, x2, y2, f, st);
    }
    EGTMotorschutzschalterElm protection() {
        EGTMotorschutzschalterElm result = null;
        if (app == null) return null;
        for (CircuitElm ce : app.elmList) {
            if (!(ce instanceof EGTMotorschutzschalterElm)) continue;
            EGTMotorschutzschalterElm p = (EGTMotorschutzschalterElm) ce;
            if (!designation.equals(p.designation)) continue;
            if (result != null) return null;
            result = p;
        }
        return result;
    }
    boolean tripped() { return protection() == null || !protection().contactClosed(); }
    boolean contactClosed() {
        EGTMotorschutzschalterElm p = protection();
        return p != null && (isNC() ? p.contactClosed() : !p.contactClosed());
    }
    String getChipName() { return "EGT-Motorschutz-Meldekontakt"; }
    int getDumpType() { return 485; }
    String getXmlDumpType() { return "EGTMotorschutzKontakt"; }
}
