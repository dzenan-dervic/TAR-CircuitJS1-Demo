package com.lushprojects.circuitjs1.client;

/** 230 V AC photoelectric sensor with an isolated, energized healthy relay. */
class EGTLichtschrankeElm extends EGTTorSensorElm {
    EGTAcLevelHold supplyHold = new EGTAcLevelHold();
    double sampledTime = -1;
    boolean supplied;
    public EGTLichtschrankeElm(int x,int y) { super(x,y); designation="B1"; flags &= ~FLAG_NC; }
    public EGTLichtschrankeElm(int x,int y,int x2,int y2,int f,StringTokenizer st) { super(x,y,x2,y2,f,st); flags &= ~FLAG_NC; }
    int getDumpType() { return 488; }
    String getXmlDumpType() { return "EGTLichtschranke"; }
    String getChipName() { return "EGT-Lichtschranke 230 V AC / Relais"; }
    String processName() { return "Lichtschranke"; }
    int getPostCount() { return 4; }
    void placePins() {
        super.placePins();
        pins[2].pos=-4; pins[2].side0=pins[2].side=SIDE_N;
        pins[3].pos=-4; pins[3].side0=pins[3].side=SIDE_S;
    }
    boolean getConnection(int a,int b) { return EGTSchuetzLink.pinPair(a,b,2,3); }
    boolean getMatrixConnection(int a,int b) { return super.getMatrixConnection(a,b)||getConnection(a,b); }
    void stamp() { super.stamp(); sim.stampResistor(nodes[2],nodes[3],230*230/2.0); }
    boolean contactClosed() { return supplied && super.contactClosed(); }
    void startIteration() {
        if(supplyHold==null)return;
        double dt=sim.t-sampledTime;
        if(sampledTime<0||dt<0) { supplyHold.reset(); dt=sim.timeStep; }
        if(dt>0) { supplied=supplyHold.update((volts[2]-volts[3])/230,dt,.3,.08); sampledTime=sim.t; }
    }
    void reset() { super.reset(); supplied=false; sampledTime=-1; if(supplyHold!=null)supplyHold.reset(); }
    void updateGate(double position,boolean obstacle,boolean edge) {
        processLinked=true; if(!handTest)setActuated(!obstacle);
    }
    void drawChip(Graphics g) {
        int[] b=new int[4];boxBounds(b);
        int cx=(b[0]+b[2])/2,cy=(b[1]+b[3])/2,ex=pins[2].post.x;
        Color stroke=needsHighlight()?selectColor:lightGrayColor;
        g.save();g.setColor(stroke);g.setLineWidth(2);
        g.drawLine(pins[0].post.x,pins[0].post.y,cx,b[1]+14);
        g.drawLine(cx,b[3]-14,pins[1].post.x,pins[1].post.y);
        if(isNC())EGTStyle.drawNcContact(g,cx,b[1]+14,b[3]-14,contactClosed(),stroke);
        else EGTStyle.drawNoContact(g,cx,b[1]+14,b[3]-14,contactClosed(),stroke);
        g.drawLine(ex,pins[2].post.y,ex,cy-20);g.drawLine(ex,cy+20,ex,pins[3].post.y);
        g.drawRect(ex-20,cy-20,40,40);
        int arrowStartY = cy - 31;
        g.setColor(needsHighlight() ? stroke : EGTStyle.COL_CONTACT_OPEN);
        drawIncomingLight(g, ex - 29, arrowStartY);
        drawIncomingLight(g, ex - 19, arrowStartY);
        g.setColor(stroke);
        g.setLineDash(3,3);g.drawLine(ex+21,cy,cx-6,cy);g.setLineDash(0,0);
        EGTStyle.drawPinLabelBeside(g,this,pins[2].post.x,pins[2].post.y,"L",whiteColor);
        EGTStyle.drawPinLabelBeside(g,this,pins[3].post.x,pins[3].post.y,"N",whiteColor);
        EGTStyle.drawPinLabelBeside(g,this,pins[0].post.x,pins[0].post.y,isNC()?"11":"13",whiteColor);
        EGTStyle.drawPinLabelBeside(g,this,pins[1].post.x,pins[1].post.y,isNC()?"12":"14",whiteColor);
        String label = designation.trim();
        if (!label.isEmpty() && !label.startsWith("-")) label = "-" + label;
        g.setColor(whiteColor);
        g.setFont(EGTStyle.pinLabelFont());
        g.context.setTextAlign("right");
        int labelX = ex - 27;
        int labelLeft = labelX - (int) Math.ceil(g.context.measureText(label).getWidth());
        g.drawString(label, labelX, cy + 9);
        g.context.setTextAlign("center");
        g.setFont(new Font("normal", 0, 9));
        g.drawString("230 V AC", ex, cy + 3);
        int[] ab=EGTStyle.drawHousingAnno(g,this,b[0],b[1],b[2],b[3],whiteColor,null,null,
            !supplied?"spannungslos":(handTest?"Handtest · ":"")+(contactClosed()?"geschlossen":"offen"));
        adjustBbox(Math.min(ex - 31, labelLeft), Math.min(arrowStartY - 2, ab[1]), ab[2], ab[3]);
        drawPosts(g);g.restore();
    }
    private void drawIncomingLight(Graphics g, int x, int y) {
        int tipX = x + 15, tipY = y + 15;
        g.drawLine(x, y, tipX, tipY);
        g.drawLine(tipX, tipY, tipX - 7, tipY - 2);
        g.drawLine(tipX, tipY, tipX - 2, tipY - 7);
    }
    void getInfo(String[] a) { super.getInfo(a); a[3]=supplied?"230 V AC · Relais schließt bei freiem Lichtweg":"Versorgung fehlt · Relais abgefallen"; }
    void undumpXml(XMLDeserializer xml) { super.undumpXml(xml); flags &= ~FLAG_NC; }
    public EditInfo getChipEditInfo(int n) { return n==1 ? super.getChipEditInfo(3) : n==0?super.getChipEditInfo(0):null; }
    public void setChipEditValue(int n,EditInfo ei) { super.setChipEditValue(n==1?3:n,ei); }
}
