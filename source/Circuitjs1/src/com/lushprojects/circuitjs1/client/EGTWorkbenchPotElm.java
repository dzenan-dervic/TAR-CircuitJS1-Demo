package com.lushprojects.circuitjs1.client;

class EGTWorkbenchPotElm extends PotElm {
    double setting = .5;
    boolean configured;
    boolean syncingPosition;
    String workbenchId;

    EGTWorkbenchPotElm(int x, int y) { super(x, y); }

    void setPosition(double value) {
        setting = Math.max(0, Math.min(1, value));
        configured = true;
        syncingPosition = true;
        try {
            slider.setValue((int)Math.round(setting * 100));
        } finally {
            syncingPosition = false;
        }
        setPoints();
    }

    void setPoints() {
        super.setPoints();
        if (configured) position = setting;
    }

    public void execute() {
        if (syncingPosition) return;
        setting = slider.getValue() / 100.0;
        configured = true;
        super.execute();
        if (workbenchId != null) app.jsInterface.callWorkbenchPotPosition(workbenchId, setting);
    }

    void draw(Graphics g) {
        super.draw(g);
        if (workbenchId == null) return;
        g.setFont(valueFont);
        g.setColor(whiteColor);
        int centerX = (point1.x + point2.x) / 2;
        int top = Math.min(point1.y, point2.y);
        drawCenteredText(g, sliderText + "  " + getShortUnitText(maxResistance, "Ω"), centerX, top - 22, true);
    }

    void stamp() {
        // A small contact resistance keeps the matrix finite at either end stop.
        resistance1 = Math.max(.001, maxResistance * position);
        resistance2 = Math.max(.001, maxResistance * (1 - position));
        sim.stampResistor(nodes[0], nodes[2], resistance1);
        sim.stampResistor(nodes[2], nodes[1], resistance2);
    }
}
