package com.lushprojects.circuitjs1.client;

import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.ListBox;

/** Context controls for single-conductor wires in the standalone editor. */
final class WireInspector extends FlowPanel {
    private final UIManager ui;
    private WireElm wire;
    private WireElm draft;
    private boolean automaticDrawing = true;
    private final Button close;
    private final Button[] presets = new Button[EGTLeitungElm.ROLE_CUSTOM];
    private final TextBox picker = new TextBox();
    private final Button voltage;
    private final FlowPanel custom, modes;
    private final Label routingLabel = new Label("Leitungsführung"), styleLabel = new Label("Linienstil");
    private final Button straight, automatic, reroute;
    private final ListBox style = new ListBox();

    WireInspector(UIManager ui) {
        this.ui = ui;
        setStyleName("wireInspector");
        setVisible(false);
        FlowPanel head = row();
        head.add(new Label("Leitung"));
        close = button(head, "×", () -> select(null));
        close.getElement().setAttribute("aria-label", "Auswahl aufheben");
        add(new Label("Farbe"));
        FlowPanel palette = row();
        palette.addStyleName("wirePalette");
        for (int i = 0; i < presets.length; i++) {
            final int role = i;
            String name = EGTLeitungElm.ROLE_LABELS[i];
            Button b = presets[i] = button(palette, name, () -> applyColor(role, null));
            b.setStyleName("egt-leiter-shortcut egt-leiter-" + name);
            b.setTitle(EGTLeitungElm.ROLE_MENU[i]);
        }
        voltage = button(palette, "Auto", () -> applyColor(-1, null));
        voltage.setTitle("Spannungsfarbe");
        custom = row();
        custom.addStyleName("wireCustom");
        custom.add(new Label("Eigene Farbe"));
        picker.getElement().setAttribute("type", "color");
        picker.getElement().setAttribute("aria-label", "Eigene Farbe");
        picker.addChangeHandler(e -> {
            if (valid()) applyColor(EGTLeitungElm.ROLE_CUSTOM, picker.getValue());
        });
        custom.add(picker);
        add(routingLabel);
        modes = row();
        modes.addStyleName("wireModes");
        straight = button(modes, "Normal", () -> route(false));
        automatic = button(modes, "Automatisch", () -> route(true));
        add(styleLabel);
        style.addItem("Durchgezogen");
        style.addItem("Verstärkt");
        style.getElement().setAttribute("aria-label", "Linienstil");
        style.addChangeHandler(e -> {
            if (valid()) changeFlags(style.getSelectedIndex() == 1
                ? wire.flags | WireElm.BOLD : wire.flags & ~WireElm.BOLD);
        });
        add(style);
        reroute = button(this, "Neu verlegen", () -> route(true));
    }

    private FlowPanel row() {
        FlowPanel row = new FlowPanel();
        row.setStyleName("wireRow");
        add(row);
        return row;
    }

    private Button button(FlowPanel parent, String text, Runnable action) {
        Button b = new Button(text);
        b.addClickHandler(e -> { if (valid()) action.run(); });
        parent.add(b);
        return b;
    }

    private void applyColor(int role, String hex) {
        if (wire instanceof EGTLeitungElm) {
            EGTLeitungElm conductor = (EGTLeitungElm) wire;
            if (role < 0 || (role == conductor.leiterArt && hex == null)) return;
            ui.app.undoManager.pushUndo();
            conductor.setLeiterArt(role);
            if (hex != null) conductor.customColor = new Color(hex);
        } else {
            int ink = role < 0 ? 0 : WireElm.ROLE_INK[role];
            if (ink == wire.inkIndex() && hex == null) return;
            if (wire != draft) ui.app.undoManager.pushUndo();
            wire.flags = (wire.flags & ~WireElm.INK_MASK) | (ink << WireElm.INK_SHIFT);
            if (hex != null) wire.chosenInk = new Color(hex);
        }
        changed();
    }

    private void changeFlags(int flags) {
        if (flags == wire.flags) return;
        if (wire != draft) ui.app.undoManager.pushUndo();
        wire.flags = flags;
        changed();
    }

    String drawingTool() {
        return automaticDrawing ? "RoutedWireElm" : "WireElm";
    }

    void styleNewWire(WireElm newWire) {
        if (draft != null) draft.copyStyleTo(newWire);
    }

    private void route(boolean auto) {
        if (wire == draft) {
            if (automaticDrawing != auto) {
                ui.mouse.cancelPendingTouchWire();
                automaticDrawing = auto;
                ui.mouseModeStr = drawingTool();
                ui.updateToolbar();
                changed();
            }
            return;
        }
        if (!auto && !(wire instanceof RoutedWireElm)) return;
        ui.app.undoManager.pushUndo();
        WireElm next = auto ? new RoutedWireElm(wire.x, wire.y) : new WireElm(wire.x, wire.y);
        next.x2 = wire.x2;
        next.y2 = wire.y2;
        wire.copyStyleTo(next);
        ui.mouse.setMouseElm(null);
        ui.elmList.set(ui.elmList.indexOf(wire), next);
        next.setPoints();
        wire = next;
        ui.app.needAnalyze();
        changed();
    }

    private void changed() {
        if (wire == draft) {
            if (ui.mouse.dragElm instanceof WireElm) styleNewWire((WireElm) ui.mouse.dragElm);
            select(null);
            ui.app.repaint();
            return;
        }
        ui.app.unsavedChanges = true;
        ui.app.undoManager.writeRecoveryToStorage();
        select(wire);
        ui.app.repaint();
    }

    private boolean valid() {
        return wire != null && !ui.workbenchLayout && !ui.isReadOnly()
            && wire.busWidth == 1 && (wire == draft ? ui.sidebarWireDrawing : ui.elmList.contains(wire));
    }

    void checkSelection() {
        if (wire != null && (!valid() || (wire != draft && !wire.selected))) select(null);
    }

    void select(CircuitElm target) {
        if (wire != null && wire != draft) wire.setSelected(false);
        wire = target instanceof WireElm && !(target instanceof EGTInstallationsleitungElm) ? (WireElm) target : null;
        if (ui.sidebarWireDrawing && !ui.isReadOnly() && !ui.workbenchLayout) {
            if (draft == null) draft = new WireElm(0, 0);
            wire = draft;
        }
        if (!valid()) {
            wire = null;
            setVisible(false);
            return;
        }
        boolean drawing = wire == draft;
        close.setVisible(!drawing);
        if (!drawing) wire.setSelected(true);
        boolean auto = drawing ? automaticDrawing : wire instanceof RoutedWireElm;
        EGTLeitungElm conductor = wire instanceof EGTLeitungElm ? (EGTLeitungElm) wire : null;
        boolean standard = conductor == null;
        for (int i = 0; i < presets.length; i++) {
            boolean active = standard ? wire.inkIndex() == WireElm.ROLE_INK[i] : conductor.leiterArt == i;
            presets[i].getElement().setAttribute("aria-pressed", String.valueOf(active));
        }
        voltage.setVisible(standard);
        voltage.getElement().setAttribute("aria-pressed", String.valueOf(wire.inkIndex() == 0));
        Color color = standard ? wire.chosenInk : conductor.customColor;
        picker.setValue(color.getHexValue());
        boolean chosen = standard ? wire.inkIndex() == WireElm.CUSTOM_INK : conductor.leiterArt == EGTLeitungElm.ROLE_CUSTOM;
        custom.getElement().setAttribute("data-active", String.valueOf(chosen));
        routingLabel.setVisible(standard);
        modes.setVisible(standard);
        styleLabel.setVisible(standard);
        style.setVisible(standard);
        straight.getElement().setAttribute("aria-pressed", String.valueOf(!auto));
        automatic.getElement().setAttribute("aria-pressed", String.valueOf(auto));
        style.setSelectedIndex(wire.hasFlag(WireElm.BOLD) ? 1 : 0);
        reroute.setVisible(auto && !drawing);
        setVisible(true);
    }
}
