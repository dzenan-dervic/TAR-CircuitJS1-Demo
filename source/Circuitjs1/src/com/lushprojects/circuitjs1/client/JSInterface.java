package com.lushprojects.circuitjs1.client;

import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.core.client.JsArray;

public class JSInterface {

    CirSim app;
    EGTWorkbenchBridge workbench;
    EGTPumpBridge pump;
    EGTTorBridge tor;

    JSInterface(CirSim app) {
	this.app = app;
	workbench = new EGTWorkbenchBridge(app);
	pump = new EGTPumpBridge(app);
	tor = new EGTTorBridge(app);
    }

    void setExtVoltage(String name, double v) {
	int i;
	for (i = 0; i != app.elmList.size(); i++) {
	    CircuitElm ce = app.getElm(i);
	    if (ce instanceof ExtVoltageElm) {
		ExtVoltageElm eve = (ExtVoltageElm) ce;
		if (eve.getName().equals(name))
		    eve.setVoltage(v);
	    } else if (ce instanceof EGTMiniSpsElm) {
		((EGTMiniSpsElm) ce).setHmiInputVoltage(name, v);
	    }
	}
    }

    native JsArray<JavaScriptObject> getJSArray() /*-{ return []; }-*/;

    JsArray<JavaScriptObject> getJSElements() {
	int i;
	JsArray<JavaScriptObject> arr = getJSArray();
	for (i = 0; i != app.elmList.size(); i++) {
	    CircuitElm ce = app.getElm(i);
	    ce.addJSMethods();
	    arr.push(ce.getJavaScriptObject());
	}
	return arr;
    }

    double getLabeledNodeVoltage(String name) {
	for (int i = 0; i != app.elmList.size(); i++) {
	    CircuitElm ce = app.getElm(i);
	    if (!(ce instanceof EGTMiniSpsElm))
		continue;
	    double voltage = ((EGTMiniSpsElm) ce).getHmiOutputVoltage(name);
	    if (!Double.isNaN(voltage))
		return voltage;
	}
	return app.sim.getLabeledNodeVoltage(name);
    }

    // Delegate methods for JSNI access
    void setSimRunning(boolean run) { app.setSimRunning(run); }
    void setConventionalCurrent(boolean on) { app.ui.setConventionalCurrent(on); }
    boolean simIsRunning() { return app.simIsRunning(); }
    boolean prepareReference() {
	if (app.elmList.isEmpty())
	    return false;
	app.menus.dotsCheckItem.setState(true);
	// Der Rahmen nimmt keine Eingaben an. Das Schloss im Bild würde nur die Bedienung gesperrt wirken lassen.
	app.menus.noEditCheckItem.setState(false);
	app.repaint();
	workbenchSetRealtime(true);
	return true;
    }

    /** Betriebsmittel unter dem Bildpunkt als "Art|Kennzeichen|Wippe", sonst null. Ändert nichts. */
    String referenceControlAt(int screenX, int screenY) {
	int x = app.mouse.inverseTransformX(screenX), y = app.mouse.inverseTransformY(screenY);
	int reach = (int) Math.min(24, 8 / app.transform[0]);
	String found = null;
	double nearest = Double.MAX_VALUE;
	for (CircuitElm e : app.elmList) {
	    String kind;
	    Rectangle area;
	    if (e instanceof EGTTasterElm) kind = "button";
	    else if (e instanceof EGTAusschalterElm || e instanceof EGTSerienschalterElm
		    || e instanceof EGTWechselschalterElm || e instanceof EGTKreuzschalterElm) kind = "switch";
	    else if (e instanceof EGTSicherungElm) kind = "breaker";
	    else if (e instanceof EGTUeberlastHeizleiterElm || e instanceof EGTUeberlastKontaktElm) kind = "overload";
	    else continue;
	    area = "overload".equals(kind) ? overloadArea(e)
		    : e instanceof SwitchElm ? ((SwitchElm) e).getSwitchRect() : e.getBoundingBox();
	    if (x < area.x - reach || x > area.x + area.width + reach
		    || y < area.y - reach || y > area.y + area.height + reach) continue;
	    double dx = x - area.x - area.width / 2., dy = y - area.y - area.height / 2.;
	    double distance = dx * dx + dy * dy;
	    if (distance >= nearest) continue;
	    nearest = distance;
	    found = kind + "|" + ((EGTDesignatable) e).egtDesignation() + "|" + (dx < 0 ? 1 : 2);
	}
	return found;
    }

    /** Nur das Symbol. Der volle Rahmen reicht mit der Beschriftung über benachbarte Taster. */
    private static Rectangle overloadArea(CircuitElm e) {
	int b[] = new int[4];
	if (e instanceof EGTUeberlastHeizleiterElm)
	    ((EGTUeberlastHeizleiterElm) e).boxBounds(b);
	else
	    ((EGTUeberlastKontaktElm) e).boxBounds(b);
	return new Rectangle(b[0], b[1], b[2] - b[0], b[3] - b[1]);
    }

    void setReferencePressed(String designation, boolean pressed) {
	boolean changed = false;
	for (CircuitElm element : app.elmList) {
	    if (!(element instanceof EGTTasterElm))
		continue;
	    EGTTasterElm taster = (EGTTasterElm) element;
	    if (designation.equals(taster.egtDesignation()) && taster.pressed() != pressed) {
		taster.setWorkbenchPressed(pressed);
		changed = true;
	    }
	}
	if (changed) {
	    app.needAnalyze();
	    app.repaint();
	}
    }

    void setReferenceSwitch(String id, int position) {
        for (CircuitElm e : app.elmList) {
            if (!(e instanceof EGTDesignatable) || !id.equals(((EGTDesignatable)e).egtDesignation()))
                continue;
            if (e instanceof EGTSerienschalterElm) {
                EGTSerienschalterElm pair = (EGTSerienschalterElm)e;
                pair.closed1 = (position & 1) != 0;
                pair.closed2 = (position & 2) != 0;
            } else if (e instanceof EGTAusschalterElm || e instanceof EGTWechselschalterElm || e instanceof EGTKreuzschalterElm) {
                ((SwitchElm)e).position = position;
                e.setPoints();
            } else continue;
            app.needAnalyze();
        }
        app.repaint();
    }

    void setReferenceStaircase(String id, double delay, boolean permanent) {
        for (CircuitElm e : app.elmList)
            if (e instanceof EGTTreppenlichtElm && id.equals(((EGTDesignatable)e).egtDesignation()))
                ((EGTTreppenlichtElm)e).configure(delay, permanent);
        app.repaint();
    }

    void resumeReferenceRelay(String id, boolean powered, boolean on, double elapsed) {
        for (CircuitElm e : app.elmList) {
            if (!(e instanceof EGTDesignatable) || !id.equals(((EGTDesignatable)e).egtDesignation()))
                continue;
            if (e instanceof EGTZeitrelaisSpuleElm) {
                EGTZeitrelaisSpuleElm timer = (EGTZeitrelaisSpuleElm)e;
                timer.coilOn = powered;
                seedReferenceHold(timer.hold, powered, timer.nom_v / timer.resistance);
                EGTZeitrelaisLink.State state = EGTZeitrelaisLink.get(id);
                state.powered = powered;
                state.timedOn = on;
                state.mode = timer.delayMode();
                state.waitAccum = elapsed;
                state.lastSimTime = app.sim.t;
            } else if (e instanceof EGTTreppenlichtElm) {
                EGTTreppenlichtElm timer = (EGTTreppenlichtElm)e;
                timer.timedOn = on;
                timer.coilOn = powered;
                timer.waitAccum = elapsed;
                timer.lastSimTime = app.sim.t;
                seedReferenceHold(timer.hold, powered, timer.nom_v / timer.resistance);
            } else if (e instanceof EGTSchuetzSpuleElm) {
                EGTSchuetzSpuleElm coil = (EGTSchuetzSpuleElm)e;
                coil.energized = on;
                seedReferenceHold(coil.hold, on, coil.nom_v / coil.resistance);
                EGTSchuetzLink.refresh(app.sim);
            }
        }
    }

    private void seedReferenceHold(EGTSchuetzCoilHold hold, boolean powered, double nominalCurrent) {
        hold.reset();
        hold.on = powered;
        hold.avgAbsI = powered ? nominalCurrent : 0;
    }

    void setReferenceBreaker(String designation, String state) {
	for (CircuitElm element : app.elmList) {
	    if (element instanceof EGTSicherungElm) {
		EGTSicherungElm breaker = (EGTSicherungElm) element;
		if (designation.equals(breaker.egtDesignation()))
		    breaker.setReferenceState(state);
	    }
	}
	app.repaint();
    }

    void setReferenceOverload(String designation, boolean tripped) {
	for (CircuitElm element : app.elmList) {
	    if (element instanceof EGTUeberlastHeizleiterElm
		    && designation.equals(((EGTUeberlastHeizleiterElm) element).egtDesignation()))
		((EGTUeberlastHeizleiterElm) element).setReferenceTripped(tripped);
	}
	app.needAnalyze();
	app.repaint();
    }

    void resetReference() {
	app.resetAction();
	app.setSimRunning(false);
    }

    void panReference(double dx, double dy) {
	app.transform[4] += dx;
	app.transform[5] += dy;
	app.repaint();
    }

    void zoomReference(double factor, int x, int y) {
	double scale = Math.max(.1, Math.min(2.5, app.transform[0] * factor));
	app.mouse.setCircuitScale(scale, x, y);
	app.repaint();
    }

    void fitReference() {
	app.centerCircuit();
	app.repaint();
    }
    void doExportAsSVGFromAPI() { app.imageExporter.doExportAsSVGFromAPI(); }
    String dumpCircuit() { return app.dumpCircuit(); }
    void importCircuitFromText(String t, boolean s) { app.importCircuitFromText(t, s); }
    String workbenchVersion() { return EGTWorkbenchBridge.VERSION; }
    String workbenchLoadProject(JavaScriptObject project) { return workbench.loadProject(project); }
    boolean workbenchSetPressed(String id, boolean pressed) { return workbench.setPressed(id, pressed); }
    boolean workbenchSetProtection(String id, String action) { return workbench.setProtection(id, action); }
    boolean workbenchSetSelector(String id, int position) { return workbench.setSelector(id, position); }
    boolean workbenchSetDrivePosition(String id, double position) { return workbench.setDrivePosition(id, position); }
    boolean workbenchSetPotentiometer(String id, double resistance, double position) { return workbench.setPotentiometer(id, resistance, position); }
    boolean workbenchTriggerMotion(String id) { return workbench.triggerMotion(id); }
    void workbenchSetRunning(boolean running) { workbench.setRunning(running); }
    String workbenchResetSimulation(JavaScriptObject project) { return workbench.resetSimulation(project); }
    void workbenchRenameLayout(String from, String to) { workbench.renameLayout(from, to); }
    void workbenchSetSupplyOn(boolean on) { workbench.setSupplyOn(on); }
    boolean workbenchSetPsuVoltage(String id, double v) { return workbench.setPsuVoltage(id, v); }
    boolean workbenchSetRatings(String id, double nomV, double nomP) { return workbench.setRatings(id, nomV, nomP); }
    boolean workbenchSetAcMotorRatings(String id, double kw, double eta) { return workbench.setAcMotorRatings(id, kw, eta); }
    void workbenchSetRealtime(boolean on) {
	app.ui.setEgtRealtimeAvailable(true);
	app.ui.setEgtRealtimeMode(on);
    }
    String workbenchReadSnapshot() { return workbench.readSnapshot(); }
    void workbenchHighlightWire(String from, String to) { workbench.highlightWire(from, to); }
    double getTime() { return app.sim.t; }
    String pumpReadSnapshot() { return pump.readSnapshot(); }
    boolean pumpDeviceAction(String id, String action) { return pump.setDeviceAction(id, action); }
    boolean pumpProcessState(String state) { return pump.setProcessState(state); }
    void pumpSample() { pump.sample(); tor.sample(); }
    void pumpReset() { pump.reset(); }
    String torReadSnapshot() { return tor.readSnapshot(); }
    boolean torDeviceAction(String id, String action) { return tor.setDeviceAction(id, action); }
    boolean torProcessState(String state) { return tor.setProcessState(state); }
    void torReset() { tor.reset(); }
    double getTimeStep() { return app.sim.timeStep; }
    void setTimeStep(double ts) { app.sim.timeStep = ts; }
    double getMaxTimeStep() { return app.sim.maxTimeStep; }
    void setMaxTimeStep(double ts) { app.sim.maxTimeStep = app.sim.timeStep = ts; }

    native void setupJSInterface() /*-{
	var that = this;
	$wnd.CircuitJS1 = {
	    setSimRunning: $entry(function(run) { that.@com.lushprojects.circuitjs1.client.JSInterface::setSimRunning(Z)(run); } ),
	    setConventionalCurrent: $entry(function(on) { that.@com.lushprojects.circuitjs1.client.JSInterface::setConventionalCurrent(Z)(!!on); } ),
	    getTime: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::getTime()(); } ),
	    getTimeStep: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::getTimeStep()(); } ),
	    setTimeStep: $entry(function(ts) { that.@com.lushprojects.circuitjs1.client.JSInterface::setTimeStep(D)(ts); } ), // don't use this, see #843
	    getMaxTimeStep: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::getMaxTimeStep()(); } ),
	    setMaxTimeStep: $entry(function(ts) { that.@com.lushprojects.circuitjs1.client.JSInterface::setMaxTimeStep(D)(ts); } ),
	    isRunning: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::simIsRunning()(); } ),
	    getNodeVoltage: $entry(function(n) { return that.@com.lushprojects.circuitjs1.client.JSInterface::getLabeledNodeVoltage(Ljava/lang/String;)(n); } ),
	    setExtVoltage: $entry(function(n, v) { that.@com.lushprojects.circuitjs1.client.JSInterface::setExtVoltage(Ljava/lang/String;D)(n, v); } ),
	    getElements: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::getJSElements()(); } ),
	    getCircuitAsSVG: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::doExportAsSVGFromAPI()(); } ),
	    exportCircuit: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::dumpCircuit()(); } ),
	    importCircuit: $entry(function(circuit, subcircuitsOnly) { return that.@com.lushprojects.circuitjs1.client.JSInterface::importCircuitFromText(Ljava/lang/String;Z)(circuit, subcircuitsOnly); }),
	    reference: {
		setSwitch: $entry(function(id, position) { that.@com.lushprojects.circuitjs1.client.JSInterface::setReferenceSwitch(Ljava/lang/String;I)(id, position); }),
                resumeRelay: $entry(function(id, powered, on, elapsed) { that.@com.lushprojects.circuitjs1.client.JSInterface::resumeReferenceRelay(Ljava/lang/String;ZZD)(id, powered, on, elapsed); }),
                prepare: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::prepareReference()(); }),
		setPressed: $entry(function(id, pressed) { that.@com.lushprojects.circuitjs1.client.JSInterface::setReferencePressed(Ljava/lang/String;Z)(id, !!pressed); }),
		setBreaker: $entry(function(id, state) { that.@com.lushprojects.circuitjs1.client.JSInterface::setReferenceBreaker(Ljava/lang/String;Ljava/lang/String;)(id, state); }),
		setOverload: $entry(function(id, tripped) { that.@com.lushprojects.circuitjs1.client.JSInterface::setReferenceOverload(Ljava/lang/String;Z)(id, !!tripped); }),
		controlAt: $entry(function(x, y) { return that.@com.lushprojects.circuitjs1.client.JSInterface::referenceControlAt(II)(x|0, y|0); }),
		// value: Nachlauf in Sekunden oder "dauer"
		setStaircase: $entry(function(id, value) { that.@com.lushprojects.circuitjs1.client.JSInterface::setReferenceStaircase(Ljava/lang/String;DZ)(id, value === 'dauer' ? 3 : +value, value === 'dauer'); }),
		reset: $entry(function() { that.@com.lushprojects.circuitjs1.client.JSInterface::resetReference()(); }),
		pan: $entry(function(dx, dy) { that.@com.lushprojects.circuitjs1.client.JSInterface::panReference(DD)(dx, dy); }),
		zoom: $entry(function(factor, x, y) { that.@com.lushprojects.circuitjs1.client.JSInterface::zoomReference(DII)(factor, x, y); }),
		fit: $entry(function() { that.@com.lushprojects.circuitjs1.client.JSInterface::fitReference()(); })
	    },
	    pump: {
		readSnapshot: $entry(function() { return JSON.parse(that.@com.lushprojects.circuitjs1.client.JSInterface::pumpReadSnapshot()()); }),
		setDeviceAction: $entry(function(id, action) { return that.@com.lushprojects.circuitjs1.client.JSInterface::pumpDeviceAction(Ljava/lang/String;Ljava/lang/String;)(id, action); }),
		setProcessState: $entry(function(state) { return that.@com.lushprojects.circuitjs1.client.JSInterface::pumpProcessState(Ljava/lang/String;)(JSON.stringify(state)); }),
		reset: $entry(function() { that.@com.lushprojects.circuitjs1.client.JSInterface::pumpReset()(); })
	    },
	    tor: {
		readSnapshot: $entry(function() { return JSON.parse(that.@com.lushprojects.circuitjs1.client.JSInterface::torReadSnapshot()()); }),
		setDeviceAction: $entry(function(id, action) { return that.@com.lushprojects.circuitjs1.client.JSInterface::torDeviceAction(Ljava/lang/String;Ljava/lang/String;)(id, action); }),
		setProcessState: $entry(function(state) { return that.@com.lushprojects.circuitjs1.client.JSInterface::torProcessState(Ljava/lang/String;)(JSON.stringify(state)); }),
		reset: $entry(function() { that.@com.lushprojects.circuitjs1.client.JSInterface::torReset()(); })
	    },
	    workbench: {
		version: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchVersion()(); }),
		loadProject: $entry(function(project) {
		    if (typeof project === 'string') {
			try { project = JSON.parse(project); } catch (e) {
			    return JSON.stringify({ok:false,error:String(e)});
			}
		    }
		    return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchLoadProject(Lcom/google/gwt/core/client/JavaScriptObject;)(project);
		}),
		setPressed: $entry(function(id, pressed) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetPressed(Ljava/lang/String;Z)(id, !!pressed); }),
                setProtection: $entry(function(id, action) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetProtection(Ljava/lang/String;Ljava/lang/String;)(id, action); }),
                setSelector: $entry(function(id, position) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetSelector(Ljava/lang/String;I)(id, position|0); }),
                setDrivePosition: $entry(function(id, position) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetDrivePosition(Ljava/lang/String;D)(id, +position); }),
                setPotentiometer: $entry(function(id, resistance, position) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetPotentiometer(Ljava/lang/String;DD)(id, +resistance, +position); }),
                triggerMotion: $entry(function(id) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchTriggerMotion(Ljava/lang/String;)(id); }),
		setRunning: $entry(function(running) { that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetRunning(Z)(!!running); }),
		resetSimulation: $entry(function(project) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchResetSimulation(Lcom/google/gwt/core/client/JavaScriptObject;)(project); }),
		renameLayout: $entry(function(from, to) { that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchRenameLayout(Ljava/lang/String;Ljava/lang/String;)(from, to); }),
		setSupplyOn: $entry(function(on) { that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetSupplyOn(Z)(!!on); }),
		setPsuVoltage: $entry(function(id, v) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetPsuVoltage(Ljava/lang/String;D)(id, +v); }),
		setRatings: $entry(function(id, nv, np) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetRatings(Ljava/lang/String;DD)(id, +nv, +np); }),
		setAcMotorRatings: $entry(function(id, kw, eta) { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetAcMotorRatings(Ljava/lang/String;DD)(id, +kw, +eta); }),
		setRealtime: $entry(function(on) { that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchSetRealtime(Z)(!!on); }),
		readSnapshot: $entry(function() { return that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchReadSnapshot()(); }),
		highlightWire: $entry(function(from, to) { that.@com.lushprojects.circuitjs1.client.JSInterface::workbenchHighlightWire(Ljava/lang/String;Ljava/lang/String;)(from, to); })
	    }
	};
	var hook = $wnd.oncircuitjsloaded;
	if (hook)
	    hook($wnd.CircuitJS1);
    }-*/;

    native void callUpdateHook() /*-{
	var hook = $wnd.CircuitJS1.onupdate;
	if (hook)
	    hook($wnd.CircuitJS1);
    }-*/;

    native boolean callWorkbenchOpenSettings(String id) /*-{
        var hook = $wnd.CircuitJS1.workbench.onOpenSettings;
        if (id && hook) { hook(id); return true; }
        return false;
    }-*/;

    native void callWorkbenchPotPosition(String id, double position) /*-{
        var hook = $wnd.CircuitJS1.workbench.onPotentiometerPosition;
        if (hook) hook(id, position);
    }-*/;

    native void callWorkbenchDisconnect(String key) /*-{
	var hook = $wnd.CircuitJS1.workbench.onDisconnect;
	if (hook) hook(key);
    }-*/;

    native void callWorkbenchConnect(String from, String to) /*-{
	var hook = $wnd.CircuitJS1.workbench.onConnect;
	if (hook) hook(from, to);
    }-*/;

    native void callWorkbenchSelect(String key) /*-{
	var hook = $wnd.CircuitJS1.workbench.onSelectWire;
	if (hook) hook(key);
    }-*/;

    native void callAnalyzeHook() /*-{
	var hook = $wnd.CircuitJS1.onanalyze;
	if (hook)
	    hook($wnd.CircuitJS1);
    }-*/;

    native void callTimeStepHook() /*-{
	this.@com.lushprojects.circuitjs1.client.JSInterface::pumpSample()();
	var hook = $wnd.CircuitJS1.ontimestep;
	if (hook)
	    hook($wnd.CircuitJS1);
    }-*/;

    native void callSVGRenderedHook(String svgData) /*-{
	var hook = $wnd.CircuitJS1.onsvgrendered;
	if (hook)
	    hook($wnd.CircuitJS1, svgData);
    }-*/;
}
