package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;

import com.google.gwt.core.client.JavaScriptObject;

/**
 * Additive JS-Bridge for the HTML contact-workshop. CircuitJS remains the only
 * electrical solver. Layout coordinates never become nodes.
 */
class EGTWorkbenchBridge {
    static final String VERSION = "1";
    static final int SCHEMA = 1;
    static final int ORIGIN_X = 48;
    static final int ORIGIN_Y = 80;
    static final int STEP_X = 240;
    static final int STEP_Y = 176;
    static final int COLS = 5;
    static final double COIL_V = 24;
    static final double COIL_P = 4;
    static final double MOTOR_V = 24;
    static final double MOTOR_P = 50;

    static class Term {
	CircuitElm elm;
	int post;
	Term(CircuitElm e, int p) {
	    elm = e;
	    post = p;
	}
    }

    CirSim app;
    int loadedRevision;
    int placeCol, placeRow;
    HashMap<String, Term> terminals;
    HashMap<String, EGTTasterElm> tasters;
    HashMap<String, EGTTasterElm> tastersNc;
    HashMap<String, EGTTasterElm[]> selectors;
    HashMap<String, EGTWechselschalterElm> changeovers;
    HashMap<String, EGTKreuzschalterElm> crossovers;
    HashMap<String, EGTLeuchteElm> lamps;
    HashMap<String, EGTLeistungsschuetzElm> contactors;
    HashMap<String, EGTSchuetzSpuleElm> relays;
    HashMap<String, EGTZeitrelaisSpuleElm> timers;
    HashMap<String, EGTTreppenlichtElm> staircaseTimers;
    HashMap<String, EGTUeberlastHeizleiterElm> overloadRelays;
    HashMap<String, EGTSchuetzHilfskontaktElm> auxContacts;
    HashMap<String, EGTGleichstrommotorElm> motors;
    HashMap<String, EGTDrehstrommotorElm> acMotors;
    HashMap<String, EGTWechselschalterElm> driveSensors;
    HashMap<String, EGTWechselschalterElm> drivePulses;
    HashMap<String, EGTGleichspannungsquelleElm> psus;
    HashMap<String, Double> psuSetpoint;
    HashMap<String, EGTDrehstromquelleElm> mains;
    HashMap<String, Double> mainsSetpoint;
    HashMap<String, WireElm> wireElms;
    private RoutedWireElm highlightedWire;
    // Lage der Schaltzeichen im Plan. Von Hand verschobene bleiben, wo sie sind.
    final HashMap<String, Point> planPositions = new HashMap<>();
    final LinkedHashSet<String> movedByHand = new LinkedHashSet<>();
    private String planSignature = "";
    private boolean wiredInPlan;
    final HashMap<CircuitElm, String> layoutSymbols = new HashMap<>();
    final HashMap<String, ArrayList<Point>> manualRoutes = new HashMap<>();
    final LinkedHashSet<RoutedWireElm> pendingRoutes = new LinkedHashSet<>();
    private EGTKlemmenblockElm draggedBlock;
    HashMap<String, EGTWorkbenchMotorProtectionElm> motorProtectors;
    HashMap<String, EGTWorkbenchBreakerElm> breakers;
    HashMap<String, EGTWorkbenchPotElm> potentiometers;
    HashMap<String, EGTWorkbenchMotionElm> motionDetectors;
    boolean supplyOn = true;

    EGTWorkbenchBridge(CirSim app) {
	this.app = app;
	resetMaps();
    }

    String version() { return VERSION; }

    void resetMaps() {
        potentiometers = new HashMap<String, EGTWorkbenchPotElm>();
        motionDetectors = new HashMap<String, EGTWorkbenchMotionElm>();
        motorProtectors = new HashMap<String, EGTWorkbenchMotorProtectionElm>();
        breakers = new HashMap<String, EGTWorkbenchBreakerElm>();
	terminals = new HashMap<String, Term>();
	tasters = new HashMap<String, EGTTasterElm>();
	tastersNc = new HashMap<String, EGTTasterElm>();
	selectors = new HashMap<String, EGTTasterElm[]>();
        changeovers = new HashMap<String, EGTWechselschalterElm>();
        crossovers = new HashMap<String, EGTKreuzschalterElm>();
	lamps = new HashMap<String, EGTLeuchteElm>();
	contactors = new HashMap<String, EGTLeistungsschuetzElm>();
        relays = new HashMap<String, EGTSchuetzSpuleElm>();
        timers = new HashMap<String, EGTZeitrelaisSpuleElm>();
        staircaseTimers = new HashMap<String, EGTTreppenlichtElm>();
        overloadRelays = new HashMap<String, EGTUeberlastHeizleiterElm>();
	auxContacts = new HashMap<String, EGTSchuetzHilfskontaktElm>();
	motors = new HashMap<String, EGTGleichstrommotorElm>();
	acMotors = new HashMap<String, EGTDrehstrommotorElm>();
	driveSensors = new HashMap<String, EGTWechselschalterElm>();
	drivePulses = new HashMap<String, EGTWechselschalterElm>();
	psus = new HashMap<String, EGTGleichspannungsquelleElm>();
	psuSetpoint = new HashMap<String, Double>();
	mains = new HashMap<String, EGTDrehstromquelleElm>();
	mainsSetpoint = new HashMap<String, Double>();
	wireElms = new HashMap<String, WireElm>();
	placeCol = 0;
	placeRow = 0;
    }

    String loadProject(JavaScriptObject project) {
	if (project == null)
	    return fail("Kein Projekt");
	int schema = (int) getNum(project, "schema", 0);
	if (schema != SCHEMA)
	    return fail("Unbekanntes Schema " + schema);
	JavaScriptObject components = getObj(project, "components");
	JavaScriptObject wires = getObj(project, "wires");
	if (components == null)
	    return fail("components fehlt");
	if (wires == null)
	    return fail("wires fehlt");

	String check = validate(project, components, wires);
	if (check != null)
	    return fail(check);

	boolean wantRun = getBool(project, "running", false);
	boolean wantSupply = getBool(project, "supplyOn", true);
	int revision = (int) getNum(project, "revision", 0);
	String previous = app.dumpCircuit();
	boolean wasRunning = app.simIsRunning();
	app.setSimRunning(false);
	try {
	    build(components, wires, wantSupply);
	    loadedRevision = revision;
	    supplyOn = wantSupply;
	    CircuitElm.voltageRange = 24;
	    app.ui.setLayoutLocked(true);
	    app.ui.updateWorkbenchLayout(wantSupply);
	    app.loader.finishReadCircuit(CircuitLoader.RC_NO_CENTER);
	    app.sim.analyzeCircuit();
	    EGTSchuetzLink.refresh(app.sim);
	    enableRealtime();
	    updateVoltageRange();
	    if (wantRun)
		app.setSimRunning(true);
	    return ok();
	} catch (Exception e) {
	    try {
		if (previous != null)
		    app.loader.readCircuit(previous, CircuitLoader.RC_NO_CENTER);
	    } catch (Exception ignored) {}
	    app.setSimRunning(wasRunning);
	    return fail(e.getMessage() == null ? "Import fehlgeschlagen" : e.getMessage());
	}
    }

    boolean setPressed(String id, boolean pressed) {
	if (id == null)
	    return false;
	EGTTasterElm no = tasters.get(id);
	EGTTasterElm nc = tastersNc.get(id);
	if (no == null && nc == null)
	    return false;
	if (no != null)
	    no.setWorkbenchPressed(pressed);
	if (nc != null)
	    nc.setWorkbenchPressed(pressed);
	app.needAnalyze();
	app.repaint();
	return true;
    }

    void setRunning(boolean running) {
	app.setSimRunning(running);
    }

    boolean setSelector(String id, int position) {
        SwitchElm installation = changeovers.containsKey(id) ? changeovers.get(id) : crossovers.get(id);
        if (installation != null) {
            if (position < 0 || position > 1) return false;
            if (installation.position == position) return true;
            installation.position = position;
            installation.setPoints();
            app.needAnalyze();
            app.repaint();
            return true;
        }
        EGTTasterElm[] pair = selectors.get(id);
        if (pair == null || position < -1 || position > 1) return false;
        pair[0].setWorkbenchPressed(false);
        pair[1].setWorkbenchPressed(false);
        if (position != 0) pair[position < 0 ? 0 : 1].setWorkbenchPressed(true);
        app.needAnalyze();
        app.repaint();
        return true;
    }

    boolean setProtection(String id, String action) {
        if (!"on".equals(action) && !"off".equals(action) && !"reset".equals(action) && !"test".equals(action)) return false;
        EGTWorkbenchMotorProtectionElm m = motorProtectors.get(id);
        EGTWorkbenchBreakerElm b = breakers.get(id);
        EGTUeberlastHeizleiterElm relay = overloadRelays.get(id);
        if (relay != null) {
            if ("reset".equals(action)) relay.clearTrip();
            else if ("test".equals(action)) relay.trip();
            else return false;
            app.needAnalyze(); app.repaint();
            return true;
        }
        if (m == null && b == null) return false;
        if (m != null) {
            if ("off".equals(action)) m.switchedOn = false;
            if ("on".equals(action) && !m.tripped) m.switchedOn = true;
            if ("reset".equals(action)) { m.switchedOn = false; m.clearTrip(); }
            if ("test".equals(action)) m.trip(EGTMotorschutzschalterElm.TRIP_THERMAL);
        }
        if (b != null) {
            if ("off".equals(action)) b.switchedOn = false;
            if ("on".equals(action) && !b.tripped) b.switchedOn = true;
            if ("reset".equals(action)) { b.switchedOn = false; b.clearTrip(); }
            if ("test".equals(action)) b.trip(EGTSicherungElm.TRIP_TH);
        }
        EGTSchuetzLink.refresh(app.sim);
        app.needAnalyze(); app.repaint();
        return true;
    }

    boolean setPotentiometer(String id, double resistance, double position) {
        EGTWorkbenchPotElm p = potentiometers.get(id);
        if (p == null || Double.isNaN(resistance) || Double.isNaN(position)
                || resistance < 100 || resistance > 1000000 || position < 0 || position > 1) return false;
        if (p.maxResistance == resistance && p.setting == position) return true;
        p.maxResistance = resistance;
        p.setPosition(position);
        app.needAnalyze(); app.repaint();
        return true;
    }

    boolean triggerMotion(String id) {
        EGTWorkbenchMotionElm m = motionDetectors.get(id);
        if (!supplyOn || m == null || !m.triggerMovement()) return false;
        app.repaint();
        return true;
    }

    boolean setDrivePosition(String id, double position) {
        if (!driveSensors.containsKey(id + ".B1")) return false;
        boolean[] active = { position <= .03, Math.abs(position - .5) <= .035, position >= .97 };
        boolean changed = false;
        for (int i = 0; i < 3; i++) {
            EGTWechselschalterElm sensor = driveSensors.get(id + ".B" + (i + 1));
            int next = active[i] ? 1 : 0;
            if (sensor.position != next) {
                sensor.position = next;
                sensor.setPoints();
                changed = true;
            }
        }
        int step = driveStep(position);
        int quad = step & 3;
        // Steigende Position = Rechts: B6 wechselt eine Lage vor B7.
        boolean[] high = { quad == 1 || quad == 2, quad == 2 || quad == 3 };
        String[] tracks = { "B6", "B7" };
        for (int i = 0; i < tracks.length; i++) {
            EGTWechselschalterElm pulse = drivePulses.get(id + "." + tracks[i]);
            if (pulse == null) continue;
            int next = high[i] ? 1 : 0;
            if (pulse.position != next) {
                pulse.position = next;
                pulse.setPoints();
                changed = true;
            }
        }
        if (changed) { app.needAnalyze(); app.repaint(); }
        return true;
    }

    // 20 Takte über den Weg, vier Lagen je Takt. B6 führt nach rechts, B7 nach links.
    private static int driveStep(double position) {
        if (position < 0) position = 0;
        if (position > 1) position = 1;
        int step = (int)Math.floor(position * 80);
        return step > 79 ? 79 : step;
    }

    String resetSimulation(JavaScriptObject project) {
	if (project == null)
	    return fail("Kein Aufbau zum Zurücksetzen");
	return loadProject(resetProjectCopy(project));
    }

    private native JavaScriptObject resetProjectCopy(JavaScriptObject project) /*-{
	var copy = JSON.parse(JSON.stringify(project));
	copy.running = false;
	return copy;
    }-*/;

    void enableRealtime() {
	app.ui.setEgtRealtimeAvailable(true);
	app.ui.setEgtRealtimeMode(true);
    }

    /** Ohne Spannung fallen Schütze und Relais ab; der Stromstoßschalter und Auslösungen bleiben. */
    private void dropHeldDevices() {
	for (EGTLeistungsschuetzElm k : contactors.values()) k.reset();
	for (EGTSchuetzSpuleElm k : relays.values()) k.reset();
	for (EGTZeitrelaisSpuleElm t : timers.values()) t.reset();
	for (EGTTreppenlichtElm t : staircaseTimers.values()) t.reset();
	for (EGTGleichstrommotorElm m : motors.values()) m.reset();
	for (EGTDrehstrommotorElm m : acMotors.values()) { m.speed = 0; m.filteredSpeed = 0; }
	EGTSchuetzLink.refresh(app.sim);
    }

    void setSupplyOn(boolean on) {
	supplyOn = on;
	if (!on) dropHeldDevices();
	app.ui.updateWorkbenchLayout(on);
        if (!on) for (EGTWorkbenchMotionElm m : motionDetectors.values()) m.reset();
	for (String id : psus.keySet()) {
	    EGTGleichspannungsquelleElm g = psus.get(id);
	    g.voltage = on ? setpointOf(id) : 0;
	}
	for (String id : mains.keySet()) {
	    EGTDrehstromquelleElm g = mains.get(id);
	    g.voltageRMS = on ? lineToPhase(mainsLineOf(id)) : 0;
	}
	updateVoltageRange();
	app.needAnalyze();
	app.repaint();
    }

    boolean setPsuVoltage(String id, double v) {
	if (id == null)
	    return false;
	if (v < 1)
	    v = 1;
	if (psus.containsKey(id)) {
	    psuSetpoint.put(id, Double.valueOf(v));
	    if (supplyOn)
		psus.get(id).voltage = v;
	    updateVoltageRange();
	    app.needAnalyze();
	    app.repaint();
	    return true;
	}
	if (mains.containsKey(id)) {
	    mainsSetpoint.put(id, Double.valueOf(v));
	    if (supplyOn)
		mains.get(id).voltageRMS = lineToPhase(v);
	    updateVoltageRange();
	    app.needAnalyze();
	    app.repaint();
	    return true;
	}
	return false;
    }

    boolean setRatings(String id, double nomV, double nomP) {
	if (id == null)
	    return false;
	if (nomV < 1)
	    nomV = 1;
	if (nomP <= 0)
	    nomP = 1;
	EGTLeistungsschuetzElm k = contactors.get(id);
	if (k != null) {
	    k.nom_v = nomV;
	    k.nom_pow = nomP;
	    k.updateResistance();
	    app.needAnalyze();
	    app.repaint();
	    return true;
	}
        EGTZeitrelaisSpuleElm timer = timers.get(id);
        if (timer != null) {
            timer.nom_v = nomV; timer.nom_pow = nomP; timer.updateResistance();
            app.needAnalyze(); app.repaint(); return true;
        }
        EGTSchuetzSpuleElm relay = relays.get(id);
        if (relay != null) {
            relay.nom_v = nomV;
            relay.nom_pow = nomP;
            relay.updateResistance();
            app.needAnalyze();
            app.repaint();
            return true;
        }
	EGTGleichstrommotorElm m = motors.get(id);
	if (m != null) {
	    m.nom_v = nomV;
	    m.nom_p = nomP;
	    m.updateResistance();
	    app.needAnalyze();
	    app.repaint();
	    return true;
	}
	EGTLeuchteElm light = lamps.get(id);
	if (light != null) {
	    light.nom_v = nomV;
	    light.nom_pow = nomP;
	    light.updateResistance();
	    app.needAnalyze();
	    app.repaint();
	    return true;
	}
	return false;
    }

    boolean setAcMotorRatings(String id, double kw, double eta) {
	if (id == null || !acMotors.containsKey(id))
	    return false;
	EGTDrehstrommotorElm m = acMotors.get(id);
	if (kw < EGTDrehstrommotorElm.P_MIN_KW)
	    kw = EGTDrehstrommotorElm.P_MIN_KW;
	if (kw > EGTDrehstrommotorElm.P_MAX_KW)
	    kw = EGTDrehstrommotorElm.P_MAX_KW;
	m.ratedKw = kw;
	m.eta = EGTDrehstrommotorElm.parseEtaToken(eta);
	m.applyRatedPower();
	app.needAnalyze();
	app.repaint();
	return true;
    }

    private double setpointOf(String id) {
	Double v = psuSetpoint.get(id);
	return v == null ? 24 : v.doubleValue();
    }

    private double mainsLineOf(String id) {
	Double v = mainsSetpoint.get(id);
	return v == null ? 400 : v.doubleValue();
    }

    /** U_LL → U_LN. 400 V 3~ ergibt 230 V gegen N. */
    private static double lineToPhase(double uLL) {
	return uLL / Math.sqrt(3);
    }

    private void updateVoltageRange() {
	double max = 24;
	for (String id : psuSetpoint.keySet()) {
	    double v = setpointOf(id);
	    if (v > max)
		max = v;
	}
	for (String id : mainsSetpoint.keySet()) {
	    double v = mainsLineOf(id);
	    if (v > max)
		max = v;
	}
	CircuitElm.voltageRange = supplyOn ? max : 24;
    }

    private double supplyCurrent(EGTGleichspannungsquelleElm g) {
	if (g == null || g.pins == null || g.pins.length == 0)
	    return 0;
	return g.pins[0].current;
    }

    private double mainsCurrent(EGTDrehstromquelleElm g) {
	if (g == null || g.pins == null || g.pins.length < 3)
	    return 0;
	double max = 0;
	for (int i = 0; i < 3; i++) {
	    double abs = Math.abs(g.pins[i].current);
	    if (abs > max)
		max = abs;
	}
	return max;
    }

    private double acLineCurrent(EGTDrehstrommotorElm m) {
	if (m == null)
	    return 0;
	double i = m.envIu;
	if (m.envIv > i)
	    i = m.envIv;
	if (m.envIw > i)
	    i = m.envIw;
	return i;
    }

    private void protectionSnapshot(StringBuffer sb, String id, boolean on, boolean tripped, int reason, double current, double thermal) {
        sb.append('"').append(esc(id)).append("\":{\"on\":").append(on);
        sb.append(",\"tripped\":").append(tripped).append(",\"reason\":").append(reason);
        sb.append(",\"current\":").append(jsonNum(current)).append(",\"thermal\":").append(jsonNum(thermal)).append('}');
    }

    String readSnapshot() {
	StringBuffer sb = new StringBuffer();
	sb.append("{\"ok\":true,\"version\":\"").append(VERSION);
	sb.append("\",\"revision\":").append(loadedRevision);
	sb.append(",\"time\":").append(app.sim.t);
	sb.append(",\"running\":").append(app.simIsRunning());
	sb.append(",\"currentMult\":").append(jsonNum(CircuitElm.currentMult));
	sb.append(",\"supplyOn\":").append(supplyOn);
	sb.append(",\"fault\":");
	if (app.stopMessage == null) {
	    sb.append("null");
	} else {
	    sb.append("{\"code\":\"SIMULATION_STOPPED\",\"message\":\"");
	    sb.append(esc(app.stopMessage)).append("\",\"componentIds\":[");
	    HashMap<String, Boolean> reported = new HashMap<String, Boolean>();
	    boolean firstFault = true;
	    for (String key : terminals.keySet()) {
		if (terminals.get(key).elm != app.stopElm)
		    continue;
		String id = key.substring(0, key.indexOf('.'));
		if (reported.containsKey(id))
		    continue;
		reported.put(id, Boolean.TRUE);
		if (!firstFault)
		    sb.append(',');
		firstFault = false;
		sb.append('"').append(esc(id)).append('"');
	    }
	    sb.append("]}");
	}
        sb.append(",\"protections\":{");
        boolean firstProtection = true;
        for (String id : motorProtectors.keySet()) {
            EGTWorkbenchMotorProtectionElm m = motorProtectors.get(id);
            if (!firstProtection) sb.append(','); firstProtection = false;
            protectionSnapshot(sb, id, m.switchedOn, m.tripped, m.tripReason, m.iRms, m.thermal);
        }
        for (String id : breakers.keySet()) {
            EGTWorkbenchBreakerElm b = breakers.get(id);
            if (!firstProtection) sb.append(','); firstProtection = false;
            protectionSnapshot(sb, id, b.switchedOn, b.tripped, b.tripReason, b.iShow, b.thermal);
        }
        for (String id : overloadRelays.keySet()) {
            EGTUeberlastHeizleiterElm relay = overloadRelays.get(id);
            if (!firstProtection) sb.append(','); firstProtection = false;
            protectionSnapshot(sb, id, !relay.tripped, relay.tripped, relay.tripped ? 1 : 0, 0, relay.thermal);
        }
        sb.append('}');
	sb.append(",\"coils\":{");
	boolean first = true;
	for (String id : contactors.keySet()) {
	    EGTLeistungsschuetzElm k = contactors.get(id);
	    if (!first)
		sb.append(',');
	    first = false;
	    sb.append('"').append(esc(id)).append("\":{");
	    sb.append("\"energized\":").append(k.coilEnergized());
	    sb.append(",\"a1\":").append(jsonNum(k.getVoltageJS(EGTLeistungsschuetzElm.N_A1)));
	    sb.append(",\"a2\":").append(jsonNum(k.getVoltageJS(EGTLeistungsschuetzElm.N_A2)));
	    sb.append(",\"current\":").append(jsonNum(k.getCurrent()));
	    sb.append('}');
	}
        for (String id : relays.keySet()) {
            EGTSchuetzSpuleElm k = relays.get(id);
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(esc(id)).append("\":{");
            sb.append("\"energized\":").append(k.coilEnergized());
            sb.append(",\"a1\":").append(jsonNum(k.getVoltageJS(0)));
            sb.append(",\"a2\":").append(jsonNum(k.getVoltageJS(1)));
            sb.append(",\"current\":").append(jsonNum(k.getCurrent()));
            sb.append('}');
        }
        for (String id : timers.keySet()) {
            if (!first) sb.append(','); first = false;
            EGTZeitrelaisSpuleElm timer = timers.get(id);
            sb.append('"').append(esc(id)).append("\":{\"energized\":");
            sb.append(EGTZeitrelaisLink.isTimedOn(timer.designation)).append('}');
        }
        sb.append("},\"timers\":{"); first = true;
        for (String id : timers.keySet()) {
            if (!first) sb.append(','); first = false;
            EGTZeitrelaisLink.State state = EGTZeitrelaisLink.get(timers.get(id).designation);
            boolean waiting = EGTZeitrelaisLink.isWaitingState(state);
            double phase = state.mode == EGTZeitrelaisLink.MODE_BLINK ? (state.timedOn ? state.delay : state.delayOff)
                : state.mode == EGTZeitrelaisLink.MODE_COMBINED && !state.powered ? state.delayOff : state.delay;
            sb.append('"').append(esc(id)).append("\":{\"powered\":").append(state.powered);
            sb.append(",\"on\":").append(state.timedOn).append(",\"waiting\":").append(waiting);
            sb.append(",\"remaining\":").append(jsonNum(waiting ? Math.max(0, phase - state.waitAccum) : 0));
            sb.append(",\"duration\":").append(jsonNum(phase)).append('}');
        }
        for (String id : staircaseTimers.keySet()) {
            if (!first) sb.append(','); first = false;
            EGTTreppenlichtElm timer = staircaseTimers.get(id);
            boolean waiting = timer.timedOn && !timer.coilOn && !timer.dauerlicht;
            sb.append('"').append(esc(id)).append("\":{\"powered\":").append(timer.coilOn);
            sb.append(",\"on\":").append(timer.contactClosed()).append(",\"waiting\":").append(waiting);
            sb.append(",\"remaining\":").append(jsonNum(waiting ? Math.max(0, timer.delay - timer.waitAccum) : 0));
            sb.append(",\"duration\":").append(jsonNum(timer.delay)).append('}');
        }
	sb.append("},\"contacts\":{");
	first = true;
	for (String id : contactors.keySet()) {
	    EGTLeistungsschuetzElm k = contactors.get(id);
	    boolean on = k.coilEnergized();
	    first = contactPair(sb, first, id + ".1", on);
	    first = contactPair(sb, first, id + ".3", on);
	    first = contactPair(sb, first, id + ".5", on);
	    first = contactPair(sb, first, id + ".13", on);
	}
	for (String key : auxContacts.keySet()) {
	    EGTSchuetzHilfskontaktElm c = auxContacts.get(key);
	    first = contactPair(sb, first, key, c.contactClosed());
	}
        for (String id : selectors.keySet()) {
            EGTTasterElm[] pair = selectors.get(id);
            first = contactPair(sb, first, id + ".13", pair[0].position == 0);
            first = contactPair(sb, first, id + ".23", pair[1].position == 0);
        }
        for (String id : changeovers.keySet()) {
            first = contactPair(sb, first, id + ".1", changeovers.get(id).position == 0);
            first = contactPair(sb, first, id + ".2", changeovers.get(id).position == 1);
        }
        for (String id : crossovers.keySet()) {
            boolean straight = crossovers.get(id).position == 0;
            first = contactPair(sb, first, id + ".1-3", straight);
            first = contactPair(sb, first, id + ".2-4", straight);
            first = contactPair(sb, first, id + ".1-4", !straight);
            first = contactPair(sb, first, id + ".2-3", !straight);
        }
        for (String key : driveSensors.keySet()) {
            boolean active = driveSensors.get(key).position == 1;
            first = contactPair(sb, first, key + "_12", !active);
            first = contactPair(sb, first, key + "_14", active);
        }
        sb.append("},\"motion\":{");
        first = true;
        for (String id : motionDetectors.keySet()) {
            EGTWorkbenchMotionElm m = motionDetectors.get(id);
            if (!first) sb.append(','); first = false;
            sb.append('"').append(esc(id)).append("\":{\"powered\":").append(m.powered);
            sb.append(",\"active\":").append(m.contactClosed());
            sb.append(",\"remaining\":").append(jsonNum(m.remaining())).append('}');
        }
	sb.append("},\"terminals\":{");
	first = true;
	for (String key : terminals.keySet()) {
	    Term t = terminals.get(key);
	    if (!first)
		sb.append(',');
	    first = false;
	    sb.append('"').append(esc(key)).append("\":");
	    sb.append(jsonNum(t.elm.getVoltageJS(t.post)));
	}
	sb.append("},\"wireCurrents\":{");
	first = true;
	for (String key : wireElms.keySet()) {
	    WireElm w = wireElms.get(key);
	    if (w == null)
		continue;
	    if (!first)
		sb.append(',');
	    first = false;
	    sb.append('"').append(esc(key)).append("\":").append(jsonNum(w.getCurrent()));
	}
	sb.append("},\"motors\":{");
	first = true;
	for (String id : motors.keySet()) {
	    EGTGleichstrommotorElm m = motors.get(id);
	    if (!first)
		sb.append(',');
	    first = false;
	    double i = m.getCurrent();
	    sb.append('"').append(esc(id)).append("\":{");
	    sb.append("\"current\":").append(jsonNum(i));
	    sb.append(",\"running\":").append(m.running());
	    sb.append(",\"reverse\":").append(m.running() && i < 0);
	    sb.append(",\"kind\":\"dc\"");
	    sb.append('}');
	}
	for (String id : acMotors.keySet()) {
	    EGTDrehstrommotorElm m = acMotors.get(id);
	    if (!first)
		sb.append(',');
	    first = false;
	    int dir = m.directionSign();
	    sb.append('"').append(esc(id)).append("\":{");
	    sb.append("\"kind\":\"ac3\"");
	    sb.append(",\"current\":").append(jsonNum(acLineCurrent(m)));
	    sb.append(",\"running\":").append(dir != 0);
	    sb.append(",\"reverse\":").append(dir < 0);
	    sb.append(",\"wiring\":\"").append(esc(m.wiringHintText())).append('"');
	    sb.append(",\"status\":\"").append(esc(m.statusText())).append('"');
	    sb.append('}');
	}
	sb.append("},\"supplies\":{");
	first = true;
	for (String id : psus.keySet()) {
	    EGTGleichspannungsquelleElm g = psus.get(id);
	    if (!first)
		sb.append(',');
	    first = false;
	    sb.append('"').append(esc(id)).append("\":{");
	    sb.append("\"kind\":\"dc\"");
	    sb.append(",\"set\":").append(jsonNum(setpointOf(id)));
	    sb.append(",\"voltage\":").append(jsonNum(g.voltage));
	    sb.append(",\"current\":").append(jsonNum(supplyCurrent(g)));
	    sb.append('}');
	}
	for (String id : mains.keySet()) {
	    EGTDrehstromquelleElm g = mains.get(id);
	    if (!first)
		sb.append(',');
	    first = false;
	    double uLL = mainsLineOf(id);
	    sb.append('"').append(esc(id)).append("\":{");
	    sb.append("\"kind\":\"ac400\"");
	    sb.append(",\"set\":").append(jsonNum(uLL));
	    sb.append(",\"voltage\":").append(jsonNum(g.voltageRMS));
	    sb.append(",\"uLL\":").append(jsonNum(uLL));
	    sb.append(",\"current\":").append(jsonNum(mainsCurrent(g)));
	    sb.append('}');
	}
	sb.append("},\"lamps\":{");
	first = true;
	for (String id : lamps.keySet()) {
	    EGTLeuchteElm p = lamps.get(id);
	    if (!first)
		sb.append(',');
	    first = false;
	    sb.append('"').append(esc(id)).append("\":{\"on\":").append(p.isLit()).append('}');
	}
	sb.append("}}");
	return sb.toString();
    }

    private boolean contactPair(StringBuffer sb, boolean first, String key, boolean closed) {
	if (!first)
	    sb.append(',');
	sb.append('"').append(esc(key)).append("\":").append(closed);
	return false;
    }

    private String validate(JavaScriptObject project, JavaScriptObject components,
			    JavaScriptObject wires) {
	HashMap<String, String> types = new HashMap<String, String>();
	HashMap<String, String> parents = new HashMap<String, String>();
	int n = getLen(components);
	for (int i = 0; i < n; i++) {
	    JavaScriptObject c = getAt(components, i);
	    if (c == null)
		return "Leeres Bauteil";
	    String id = getStr(c, "id", "");
	    String type = getStr(c, "type", "");
	    if (id.length() == 0)
		return "Bauteil ohne id";
	    if (types.containsKey(id))
		return "Doppelte id " + id;
	    if (!validType(type))
		return "Unbekannter Typ " + type;
            if ("resistor".equals(type)) {
                double resistance = getNum(c, "resistance", 1000);
                if (Double.isNaN(resistance) || resistance < .1 || resistance > 1000000000)
                    return id + ": Widerstand muss zwischen 0,1 und 1.000.000.000 Ω liegen";
            }
            if ("relay".equals(type)) {
                JavaScriptObject config = getObj(c, "relayContacts");
                if (config == null || getLen(config) < 1 || getLen(config) > 4) return id + ": 1 bis 4 Kontakte erforderlich";
                HashMap<Integer, Boolean> numbers = new HashMap<Integer, Boolean>();
                for (int j = 0; j < getLen(config); j++) {
                    JavaScriptObject contact = getAt(config, j);
                    double number = getNum(contact, "number", 0);
                    String kind = getStr(contact, "kind", "");
                    if (number < 1 || number > 9 || number != (int)number || numbers.containsKey((int)number)
                            || !("NO".equals(kind) || "NC".equals(kind))) return id + ": Kontaktart oder Kontaktnummer ungültig";
                    numbers.put((int)number, Boolean.TRUE);
                }
            }
	    types.put(id, type);
	    if ("auxiliary".equals(type)) {
		String parent = getStr(c, "parentId", getStr(c, "parent", ""));
		if (parent.length() == 0)
		    return id + " ohne parentId";
		parents.put(id, parent);
	    }
	}
	for (String auxId : parents.keySet()) {
	    String parent = parents.get(auxId);
	    if (!"contactor".equals(types.get(parent)))
		return auxId + " braucht ein Leistungsschütz";
	}
	HashMap<String, Boolean> seenWire = new HashMap<String, Boolean>();
	int nw = getLen(wires);
	for (int i = 0; i < nw; i++) {
	    JavaScriptObject w = getAt(wires, i);
	    if (w == null)
		return "Leere Leitung";
	    String a = normalizeTerm(getStr(w, "a", ""));
	    String b = normalizeTerm(getStr(w, "b", ""));
	    if (a.length() == 0 || b.length() == 0)
		return "Leitung ohne Klemmen";
	    if (a.equals(b))
		return "Leitung auf derselben Klemme " + a;
	    String ta = termOwner(a);
	    String tb = termOwner(b);
	    if (!types.containsKey(ta))
		return "Unbekannte Klemme " + a;
	    if (!types.containsKey(tb))
		return "Unbekannte Klemme " + b;
	    String key = a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
	    if (seenWire.containsKey(key))
		return "Doppelte Leitung " + a + "–" + b;
	    seenWire.put(key, Boolean.TRUE);
	}
	return null;
    }

    private void build(JavaScriptObject components, JavaScriptObject wires, boolean wantSupply) {
	resetMaps();
	app.loader.clearCircuit();
	layoutSymbols.clear();
	pendingRoutes.clear();
	draggedBlock = null;
	int n = getLen(components);
	for (int i = 0; i < n; i++) {
	    JavaScriptObject component = getAt(components, i);
	    int start = app.elmList.size();
	    addComponent(component, wantSupply, wires);
	    String prefix = getStr(component, "id", "") + ":" + getStr(component, "type", "") + ":";
	    for (int j = start; j < app.elmList.size(); j++) {
		CircuitElm element = app.elmList.get(j);
		if (!(element instanceof WireElm))
		    layoutSymbols.put(element, prefix + (j - start));
	    }
	}
	arrangePlan(wires);
	for (String key : terminals.keySet()) {
	    Term t = terminals.get(key);
	    t.elm.setPoints();
	}
	int nw = getLen(wires);
	for (int i = 0; i < nw; i++) {
	    JavaScriptObject w = getAt(wires, i);
	    addWire(normalizeTerm(getStr(w, "a", "")), normalizeTerm(getStr(w, "b", "")));
	}
	ArrayList<RoutedWireElm> automatic = new ArrayList<>();
	for (int i = 0; i < nw; i++) {
	    JavaScriptObject w = getAt(wires, i);
	    String key = normalizeTerm(getStr(w, "a", "")) + "|" + normalizeTerm(getStr(w, "b", ""));
	    WireElm wire = wireElms.get(key);
	    if (wire != null && !isManual(key)) automatic.add((RoutedWireElm) wire);
	}
	routeWires(automatic);
    }

    private boolean isManual(String key) {
	ArrayList<Point> manual = manualRoutes.get(key);
	return manual != null && wireElms.get(key) != null && ((RoutedWireElm) wireElms.get(key)).routePoints == manual;
    }

    /** Schaltzeichen samt fest verbundener Teile, die im Plan zusammen wandern. */
    private static class PlanGroup {
	final ArrayList<CircuitElm> parts = new ArrayList<>();
	final ArrayList<Point> posts = new ArrayList<>();
	String key;
	boolean source;
    }

    private ArrayList<PlanGroup> planGroups() {
	ArrayList<PlanGroup> groups = new ArrayList<>();
	for (CircuitElm element : app.elmList) {
	    if (element instanceof WireElm) continue;
	    PlanGroup group = new PlanGroup();
	    group.parts.add(element);
	    group.key = layoutSymbols.get(element);
	    group.source = element instanceof EGTGleichspannungsquelleElm || element instanceof EGTDrehstromquelleElm;
	    groups.add(group);
	}
	// Nur der Linearantrieb verbindet Teile mit festen Drähten.
	for (CircuitElm element : app.elmList) {
	    if (!(element instanceof WireElm) || element instanceof RoutedWireElm) continue;
	    PlanGroup first = groupAt(groups, element.getPost(0)), last = groupAt(groups, element.getPost(1));
	    if (first == null) continue;
	    first.parts.add(element);
	    if (last != null && last != first) { first.parts.addAll(last.parts); groups.remove(last); }
	}
	for (PlanGroup group : groups) for (CircuitElm part : group.parts)
	    if (!(part instanceof WireElm)) for (int i = 0; i < part.getPostCount(); i++) group.posts.add(part.getPost(i));
	return groups;
    }

    private static PlanGroup groupAt(ArrayList<PlanGroup> groups, Point p) {
	for (PlanGroup group : groups) for (CircuitElm part : group.parts)
	    for (int i = 0; i < part.getPostCount(); i++) if (p.equals(part.getPost(i))) return group;
	return null;
    }

    private static EGTPlanLayout.Item planItem(PlanGroup group) {
	EGTPlanLayout.Item item = new EGTPlanLayout.Item();
	CircuitElm main = group.parts.get(0);
	item.x = main.x; item.y = main.y; item.source = group.source;
	int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = Integer.MIN_VALUE, bottom = Integer.MIN_VALUE;
	for (CircuitElm part : group.parts) {
	    Rectangle box = part.getBoundingBox();
	    left = Math.min(left, box.x - item.x); top = Math.min(top, box.y - item.y);
	    right = Math.max(right, box.x + box.width - item.x); bottom = Math.max(bottom, box.y + box.height - item.y);
	}
	if (main instanceof EGTDrehstrommotorElm) {
	    EGTDrehstrommotorElm motor = (EGTDrehstrommotorElm) main;
	    left = Math.min(left, motor.motorCenter.x - motor.cr - item.x); right = Math.max(right, motor.motorCenter.x + motor.cr - item.x);
	    top = Math.min(top, motor.motorCenter.y - motor.cr - item.y); bottom = Math.max(bottom, motor.motorCenter.y + motor.cr - item.y);
	}
	if (main instanceof EGTKlemmenblockElm) {
	    // Der gestrichelte Kasten steht erst nach dem ersten Zeichnen im Rahmen.
	    EGTKlemmenblockElm block = (EGTKlemmenblockElm) main;
	    Point one = block.at(-block.margin(), 0), two = block.at(block.length() + block.margin(), EGTKlemmenblockElm.BOX_BOTTOM);
	    left = Math.min(left, Math.min(one.x, two.x) - item.x); right = Math.max(right, Math.max(one.x, two.x) - item.x);
	    top = Math.min(top, Math.min(one.y, two.y) - item.y); bottom = Math.max(bottom, Math.max(one.y, two.y) - item.y);
	}
	item.postX = new int[group.posts.size()]; item.postY = new int[item.postX.length];
	for (int i = 0; i < item.postX.length; i++) {
	    item.postX[i] = group.posts.get(i).x - item.x; item.postY[i] = group.posts.get(i).y - item.y;
	}
	boolean titleAbove = group.source || main instanceof EGTDrehstrommotorElm;
	boolean titleBeside = !titleAbove && !(main instanceof EGTKlemmenblockElm);
	int lanes = item.postX.length > 5 ? 40 : 24;
	int narrow = main instanceof EGTTasterElm ? 72 : main instanceof EGTGleichstrommotorElm ? 56 : 32;
	item.fitBody(left, top, right, bottom, narrow);
	item.left = Math.min(left, item.bodyLeft) - 16;
	item.right = Math.max(right + 8, item.bodyRight + (titleBeside ? 88 : 32));
	item.top = item.bodyTop - (titleAbove ? 56 : lanes);
	item.bottom = item.bodyBottom + lanes;
	return item;
    }

    /** Mehr als ein Drittel der Leitungen ist neu oder weg: Das war keine einzelne Änderung. */
    private static boolean otherCircuit(String before, String now, int wires) {
	ArrayList<String> old = new ArrayList<>(Arrays.asList(before.split(";")));
	int changed = 0;
	for (String part : now.split(";")) if (part.indexOf('|') > 0 && !old.remove(part)) changed++;
	for (String part : old) if (part.indexOf('|') > 0) changed++;
	return changed > 3 && changed * 3 > wires;
    }

    /** Ordnet die Schaltzeichen so an, dass die Leitungen kurz und möglichst gerade werden. */
    private void arrangePlan(JavaScriptObject wires) {
	ArrayList<PlanGroup> groups = planGroups();
	ArrayList<EGTPlanLayout.Item> items = new ArrayList<>();
	ArrayList<EGTPlanLayout.Link> links = new ArrayList<>();
	StringBuilder signature = new StringBuilder();
	int known = 0;
	for (PlanGroup group : groups) {
	    signature.append(group.key).append(';');
	    if (planPositions.containsKey(group.key)) known++;
	}
	if (known * 2 < groups.size()) { planPositions.clear(); movedByHand.clear(); known = 0; }
	LinkedHashSet<Integer> pinned = new LinkedHashSet<>();
	for (int i = 0; i < getLen(wires); i++) {
	    JavaScriptObject w = getAt(wires, i);
	    String a = normalizeTerm(getStr(w, "a", "")), b = normalizeTerm(getStr(w, "b", ""));
	    signature.append(a).append('|').append(b).append(';');
	    Point pa = terminalPoint(a), pb = terminalPoint(b);
	    if (pa == null || pb == null) continue;
	    PlanGroup first = groupAt(groups, pa), last = groupAt(groups, pb);
	    int ia = groups.indexOf(first), ib = groups.indexOf(last);
	    if (ia < 0 || ib < 0) continue;
	    links.add(new EGTPlanLayout.Link(ia, first.posts.indexOf(pa), ib, last.posts.indexOf(pb)));
	    if (manualRoutes.containsKey(a + "|" + b)) { pinned.add(ia); pinned.add(ib); }
	}
	boolean same = known == groups.size() && planSignature.equals(signature.toString());
	if (!same && !wiredInPlan && otherCircuit(planSignature, signature.toString(), links.size())) {
	    // Eine andere Schaltung mit gleichen Gerätenamen bekommt einen eigenen Plan.
	    planPositions.clear(); movedByHand.clear(); known = 0;
	}
	for (int i = 0; i < groups.size(); i++) {
	    EGTPlanLayout.Item item = planItem(groups.get(i));
	    Point position = planPositions.get(groups.get(i).key);
	    if (position != null) {
		item.x = position.x; item.y = position.y;
		// Wer im Plan verdrahtet, sucht die nächste Klemme dort, wo sie eben noch war.
		item.fixed = wiredInPlan || movedByHand.contains(groups.get(i).key) || pinned.contains(i);
	    }
	    items.add(item);
	}
	if (!same) new EGTPlanLayout(items, links).arrange(known > 0);
	wiredInPlan = false;
	planSignature = signature.toString();
	planPositions.clear();
	for (int i = 0; i < groups.size(); i++) {
	    PlanGroup group = groups.get(i);
	    EGTPlanLayout.Item item = items.get(i);
	    CircuitElm main = group.parts.get(0);
	    int dx = item.x - main.x, dy = item.y - main.y;
	    for (CircuitElm part : group.parts) part.move(dx, dy);
	    planPositions.put(group.key, new Point(item.x, item.y));
	}
    }

    /** Verlegt die Leitungen gemeinsam. Liefert jene, für die kein freier Weg blieb. */
    private ArrayList<RoutedWireElm> routeWires(ArrayList<RoutedWireElm> open) {
	ArrayList<RoutedWireElm> blocked = new ArrayList<>();
	if (open.isEmpty()) return blocked;
	ArrayList<EGTPlanLayout.Item> items = new ArrayList<>();
	for (PlanGroup group : planGroups()) items.add(planItem(group));
	EGTPlanLayout layout = new EGTPlanLayout(items, new ArrayList<EGTPlanLayout.Link>());
	layout.openGrid();
	ArrayList<Point> starts = new ArrayList<>(), ends = new ArrayList<>();
	for (RoutedWireElm wire : open) { starts.add(new Point(wire.getPost(0))); ends.add(new Point(wire.getPost(1))); }
	for (WireElm wire : wireElms.values()) {
	    RoutedWireElm routed = (RoutedWireElm) wire;
	    if (!open.contains(routed) && routed.routePoints != null) layout.keep(routed.routePoints);
	}
	ArrayList<ArrayList<Point>> routes = layout.routeAll(starts, ends);
	liftRoutes(open);
	for (int i = 0; i < open.size(); i++) if (routes.get(i) != null) open.get(i).setPoints(routes.get(i));
	for (int i = 0; i < open.size(); i++) if (routes.get(i) == null && !routeAutomatically(open.get(i))) blocked.add(open.get(i));
	return blocked;
    }

    private boolean hasDriveEncoderWires(String id, JavaScriptObject wires) {
        String[] pins = { id + ".B6", id + ".B7", id + ".24V", id + ".0V" };
        for (int i = 0; i < getLen(wires); i++) {
            JavaScriptObject wire = getAt(wires, i);
            String a = getStr(wire, "a", ""), b = getStr(wire, "b", "");
            for (String pin : pins) {
                if (pin.equals(a) || pin.equals(b)) return true;
            }
        }
        return false;
    }

    private void addComponent(JavaScriptObject c, boolean wantSupply, JavaScriptObject wires) {
	String id = getStr(c, "id", "");
	String type = getStr(c, "type", "");
	String designation = getStr(c, "designation", id);
        if ("resistor".equals(type)) {
            ResistorElm r = new ResistorElm(nextX(), nextY());
            r.x2 = r.x + 128; r.y2 = r.y;
            r.resistance = getNum(c, "resistance", 1000);
            addElm(r);
            bind(id + ".1", r, 0); bind(id + ".2", r, 1);
            bump(); return;
        }
        if ("potentiometer".equals(type)) {
            EGTWorkbenchPotElm p = new EGTWorkbenchPotElm(nextX(), nextY());
            p.x2 = p.x + 128; p.y2 = p.y + 64;
            p.maxResistance = Math.max(100, Math.min(1000000, getNum(c, "resistance", 10000)));
            p.sliderText = designation;
            p.label.setText(designation + " · " + Locale.LS("Wiper position"));
            p.setPosition(getNum(c, "potPosition", .5));
            p.workbenchId = id;
            addElm(p); potentiometers.put(id, p);
            bind(id + ".1", p, 0); bind(id + ".2", p, 2); bind(id + ".3", p, 1);
            bump(); return;
        }
        if ("motion".equals(type)) {
            EGTWorkbenchMotionElm m = new EGTWorkbenchMotionElm(nextX(), nextY());
            m.setEgtDesignation(designation);
            m.nom_v = getNum(c, "nomV", 230) == 24 ? 24 : 230;
            m.nom_pow = m.nom_v == 24 ? .5 : 2;
            m.delay = Math.max(1, Math.min(600, getNum(c, "motionDelay", 10)));
            m.updateResistance(); m.syncEndpoints(); addElm(m); motionDetectors.put(id, m);
            bind(id + ".L", m, 0); bind(id + ".N", m, 1); bind(id + ".OUT", m, 2);
            bump(); return;
        }
        if ("motorprotection".equals(type)) {
            EGTWorkbenchMotorProtectionElm m = new EGTWorkbenchMotorProtectionElm(nextX(), nextY());
            m.designation = designation;
            m.iSet = Math.max(.1, Math.min(100, getNum(c, "ratedCurrent", 2.8)));
            m.magneticMultiple = 13;
            m.tripTime = 5;
            m.switchedOn = getBool(c, "protectionOn", false);
            m.tripped = getBool(c, "protectionTripped", false);
            m.tripReason = (int)getNum(c, "protectionReason", 0);
            m.syncEndpoints(); addElm(m); motorProtectors.put(id, m);
            for (int i = 0; i < 6; i++) bind(id + "." + (i + 1), m, i);
            bump(); addAux(id, designation, 1, false); addAux(id, designation, 2, true);
            return;
        }
        if ("breaker".equals(type)) {
            EGTWorkbenchBreakerElm b = new EGTWorkbenchBreakerElm(nextX(), nextY());
            b.designation = designation;
            b.poles = (int)getNum(c, "poles", 1) == 3 ? 3 : 1;
            b.inA = EGTSicherungElm.nearestIn((int)getNum(c, "ratedCurrent", 16));
            String curve = getStr(c, "characteristic", "B");
            b.charIdx = "D".equals(curve) ? 2 : "C".equals(curve) ? 1 : 0;
            b.applySize(); b.layoutPins(); b.allocNodes(); b.syncEndpoints();
            b.switchedOn = getBool(c, "protectionOn", false);
            b.tripped = getBool(c, "protectionTripped", false);
            b.tripReason = (int)getNum(c, "protectionReason", 0);
            addElm(b); breakers.put(id, b);
            for (int i = 0; i < b.poles * 2; i++) bind(id + "." + (i + 1), b, i);
            bump(); return;
        }
        if ("overload".equals(type)) {
            EGTUeberlastHeizleiterElm heater = new EGTUeberlastHeizleiterElm(nextX(), nextY());
            heater.setEgtDesignation(designation);
            heater.iSet = Math.max(.1, getNum(c, "ratedCurrent", 3.4));
            heater.tripTime = Math.max(.1, getNum(c, "delayOn", 5));
            addElm(heater);
            overloadRelays.put(id, heater);
            for (int i = 0; i < 6; i++) bind(id + "." + (i + 1), heater, i);
            bump();
            EGTUeberlastKontaktElm contact = new EGTUeberlastKontaktElm(nextX(), nextY());
            contact.setEgtDesignation(designation);
            addElm(contact);
            bind(id + ".95", contact, 0); bind(id + ".96", contact, 1);
            bump();
            EGTUeberlastKontaktElm signal = new EGTUeberlastKontaktElm(nextX(), nextY());
            signal.flags &= ~EGTUeberlastKontaktElm.FLAG_NC;
            signal.setEgtDesignation(designation);
            addElm(signal);
            bind(id + ".97", signal, 0); bind(id + ".98", signal, 1);
            bump();
            return;
        }
        if ("staircase".equals(type)) {
            EGTTreppenlichtElm timer = new EGTTreppenlichtElm(nextX(), nextY());
            timer.setEgtDesignation(designation);
            if (getBool(c, "threeWire", false)) timer.flags |= EGTTreppenlichtElm.FLAG_THREE_WIRE;
            timer.configure(getNum(c, "delayOn", 3), getNum(c, "timerMode", 0) == 1);
            timer.layoutPins(); timer.allocNodes(); timer.syncEndpoints();
            addElm(timer);
            staircaseTimers.put(id, timer);
            bind(id + ".L", timer, timer.lineNode());
            bind(id + ".N", timer, EGTTreppenlichtElm.N_A2);
            bind(id + ".OUT", timer, timer.lampNode());
            if (!timer.threeWire()) bind(id + ".T", timer, EGTTreppenlichtElm.N_A1);
            bump();
            return;
        }
        if ("timer".equals(type)) {
            EGTZeitrelaisSpuleElm timer = new EGTZeitrelaisSpuleElm(nextX(), nextY());
            timer.setEgtDesignation(designation);
            int mode = Math.max(0, Math.min(3, (int)getNum(c, "timerMode", 0)));
            timer.alignDelayMode(mode);
            timer.delay = Math.max(.01, Math.min(3600, getNum(c, "delayOn", 3)));
            timer.delayOff = Math.max(.01, Math.min(3600, getNum(c, "delayOff", 3)));
            timer.nom_v = Math.max(1, getNum(c, "nomV", 24));
            timer.nom_pow = Math.max(.1, getNum(c, "nomP", 2));
            timer.updateResistance(); timer.syncEndpoints();
            EGTZeitrelaisLink.clearDesignation(designation);
            addElm(timer); timers.put(id, timer);
            bind(id + ".A1", timer, 0); bind(id + ".A2", timer, 1); bump();
            EGTZeitrelaisKontaktElm contact = new EGTZeitrelaisKontaktElm(nextX(), nextY());
            contact.useChangeover();
            contact.setEgtDesignation(designation);
            contact.alignDelayMode(mode);
            addElm(contact);
            bind(id + ".15", contact, EGTZeitrelaisKontaktElm.COMMON);
            bind(id + ".16", contact, EGTZeitrelaisKontaktElm.REST);
            bind(id + ".18", contact, EGTZeitrelaisKontaktElm.WORK);
            // Preserve the grid positions of subsequent symbols in saved layouts.
            bump();
            bump();
            return;
        }
        if ("relay".equals(type)) {
            EGTSchuetzSpuleElm k = new EGTSchuetzSpuleElm(nextX(), nextY());
            k.setEgtDesignation(designation);
            k.nom_v = getNum(c, "nomV", COIL_V);
            k.nom_pow = getNum(c, "nomP", COIL_P);
            k.updateResistance();
            k.syncEndpoints();
            addElm(k);
            relays.put(id, k);
            bind(id + ".A1", k, 0);
            bind(id + ".A2", k, 1);
            bump();
            JavaScriptObject config = getObj(c, "relayContacts");
            for (int i = 0; i < getLen(config); i++) {
                JavaScriptObject contact = getAt(config, i);
                addAux(id, designation, (int)getNum(contact, "number", i + 1), "NC".equals(getStr(contact, "kind", "NO")));
            }
            return;
        }
	if ("contactor".equals(type)) {
	    EGTLeistungsschuetzElm k = new EGTLeistungsschuetzElm(nextX(), nextY());
	    k.setEgtDesignation(designation.length() == 0 ? id : designation);
	    k.nom_v = getNum(c, "nomV", COIL_V);
	    k.nom_pow = getNum(c, "nomP", COIL_P);
	    k.updateResistance();
	    k.syncEndpoints();
	    addElm(k);
	    contactors.put(id, k);
	    bind(id + ".A1", k, EGTLeistungsschuetzElm.N_A1);
	    bind(id + ".A2", k, EGTLeistungsschuetzElm.N_A2);
	    bind(id + ".1", k, EGTLeistungsschuetzElm.N_1);
	    bind(id + ".2", k, EGTLeistungsschuetzElm.N_2);
	    bind(id + ".3", k, EGTLeistungsschuetzElm.N_3);
	    bind(id + ".4", k, EGTLeistungsschuetzElm.N_4);
	    bind(id + ".5", k, EGTLeistungsschuetzElm.N_5);
	    bind(id + ".6", k, EGTLeistungsschuetzElm.N_6);
	    bind(id + ".13", k, EGTLeistungsschuetzElm.N_13);
	    bind(id + ".14", k, EGTLeistungsschuetzElm.N_14);
	    bump();
	    return;
	}
	if ("auxiliary".equals(type)) {
	    String parent = getStr(c, "parentId", getStr(c, "parent", designation));
	    addAux(id, parent, 5, false);
	    addAux(id, parent, 6, true);
	    addAux(id, parent, 7, true);
	    addAux(id, parent, 8, false);
	    return;
	}
	if ("psu".equals(type)) {
	    EGTGleichspannungsquelleElm g = new EGTGleichspannungsquelleElm(nextX(), nextY());
            g.setEgtDesignation(designation.length() == 0 ? id : designation);
	    double set = getNum(c, "voltage", 24);
	    if (set < 1)
		set = 1;
	    g.voltage = wantSupply ? set : 0;
	    g.setPoints();
	    addElm(g);
	    psus.put(id, g);
	    psuSetpoint.put(id, Double.valueOf(set));
	    bind(id + ".+24", g, 0);
	    bind(id + ".0V", g, 1);
	    bump();
	    return;
	}
	if ("mains".equals(type)) {
	    EGTDrehstromquelleElm g = new EGTDrehstromquelleElm(nextX(), nextY());
	    g.setEgtDesignation(designation.length() == 0 ? id : designation);
	    double uLL = getNum(c, "voltage", 400);
	    if (uLL < 1)
		uLL = 1;
	    g.voltageRMS = wantSupply ? lineToPhase(uLL) : 0;
	    g.frequency = 50;
	    g.setPoints();
	    addElm(g);
	    mains.put(id, g);
	    mainsSetpoint.put(id, Double.valueOf(uLL));
	    bind(id + ".L1", g, 0);
	    bind(id + ".L2", g, 1);
	    bind(id + ".L3", g, 2);
	    bind(id + ".N", g, 3);
	    bind(id + ".PE", g, 4);
	    bump();
	    return;
	}
        if ("selector".equals(type)) {
            EGTTasterElm[] pair = new EGTTasterElm[2];
            for (int i = 0; i < 2; i++) {
                pair[i] = new EGTTasterElm(nextX(), nextY());
                pair[i].setEgtDesignation(designation + (i == 0 ? " A" : " B"));
                addElm(pair[i]);
                bind(id + (i == 0 ? ".13" : ".23"), pair[i], 0);
                bind(id + (i == 0 ? ".14" : ".24"), pair[i], 1);
                bump();
            }
            selectors.put(id, pair);
            setSelector(id, (int)getNum(c, "selection", 0));
            return;
        }
        if ("changeover".equals(type)) {
            EGTWechselschalterElm sw = new EGTWechselschalterElm(nextX(), nextY());
            sw.setEgtDesignation(designation);
            sw.position = getNum(c, "selection", 0) == 1 ? 1 : 0;
            addElm(sw);
            changeovers.put(id, sw);
            bind(id + ".1", sw, 0);
            bind(id + ".2", sw, 1);
            bind(id + ".L", sw, 2);
            bump();
            return;
        }
        if ("crossover".equals(type)) {
            EGTKreuzschalterElm sw = new EGTKreuzschalterElm(nextX(), nextY());
            sw.setEgtDesignation(designation);
            sw.position = getNum(c, "selection", 0) == 1 ? 1 : 0;
            addElm(sw);
            crossovers.put(id, sw);
            for (int i = 0; i < 4; i++) bind(id + "." + (i + 1), sw, i);
            bump();
            return;
        }
        if ("connector".equals(type)) {
            int ports = (int) getNum(c, "ports", 3);
            if (ports != 2 && ports != 3 && ports != 5)
                throw new IllegalArgumentException("Hebelklemme: 2, 3 oder 5 Leiteranschlüsse erforderlich");
            addTerminalBlock(id, designation, "", 40, false, new int[ports]);
            return;
        }
        if ("junction".equals(type)) {
            String[] groups = { "L", "N", "PE", "A", "B" };
            for (String group : groups) {
                addTerminalBlock(id + "." + group, designation, group, 40, false, new int[5]);
            }
            return;
        }
        if ("socket".equals(type)) {
            EGTSteckdoseElm socket = new EGTSteckdoseElm(nextX(), nextY());
            socket.setEgtDesignation(designation);
            addElm(socket);
            String[] pins = { "L", "PE", "N" };
            for (int i = 0; i < pins.length; i++) {
                bind(id + "." + pins[i], socket, i);
                bind(id + "." + pins[i] + "out", socket, i);
            }
            bump();
            return;
        }
	if ("start".equals(type) || "stop".equals(type) || "emergency".equals(type)) {
                addTasterStation(id, designation.length() == 0 ? id : designation, !"emergency".equals(type), getStr(c, "pilotTag", lampName(id)));
	    return;
	}
	if ("terminal".equals(type)) {
	    int poles = (int) getNum(c, "poles", 6);
	    if (poles < 1)
		poles = 1;
	    if (poles > 12)
		poles = 12;
	    int span = (int) getNum(c, "span", 1);
	    if (span != 2 && span != 4)
		span = 1;
	    int[] bridges = null;
	    if ((int)getNum(c, "terminalVersion", 1) == 2) {
		JavaScriptObject raw = getObj(c, "bridges");
		bridges = new int[getLen(raw)];
		for (int i = 0; i < bridges.length; i++) {
		    double edge = getNum(raw, String.valueOf(i), 0);
		    bridges[i] = edge == (int)edge ? (int)edge : 0;
		}
	    }
	    addTerminalBlock(id, designation, "", 64, true, terminalGroupOwners(poles, span, bridges));
	    return;
	}
	if ("rail".equals(type)) {
	    int screws = (int) getNum(c, "screws", 5);
	    if (screws < 2)
		screws = 2;
	    if (screws > 8)
		screws = 8;
	    if (getBool(c, "singleRail", false)) {
		addTerminalBlock(id, designation, getStr(c, "railPotential", ""), 80, false, new int[screws]);
		return;
	    }
	    String[] bars = { "+24", "0V", "PE" };
	    for (String bar : bars)
	        addTerminalBlock(id + "." + bar, designation, bar, 80, false, new int[screws]);
	    return;
	}
        if ("lamp".equals(type) || "pilot".equals(type)) {
            boolean pilot = "pilot".equals(type);
            EGTLeuchteElm light = pilot ? new EGTMeldeleuchteElm(nextX(), nextY()) : new EGTLeuchteElm(nextX(), nextY());
            light.setEgtDesignation(designation);
            light.nom_v = getNum(c, "nomV", 24);
            light.nom_pow = getNum(c, "nomP", pilot ? 1.5 : 10);
            light.updateResistance();
            addElm(light);
            lamps.put(id, light);
            bind(id + (pilot ? ".X1" : ".L"), light, 0);
            bind(id + (pilot ? ".X2" : ".N"), light, light.lampReturnPin());
            if (!pilot) bind(id + ".PE", light, 1);
            bump();
            return;
        }
	if ("motor".equals(type) || "lineardrive".equals(type)) {
	    EGTGleichstrommotorElm m = new EGTGleichstrommotorElm(nextX(), nextY());
	    m.setEgtDesignation(designation.length() == 0 ? id : designation);
	    m.nom_v = getNum(c, "nomV", MOTOR_V);
	    m.nom_p = getNum(c, "nomP", MOTOR_P);
	    m.updateResistance();
	    m.syncEndpoints();
	    addElm(m);
	    motors.put(id, m);
	    bind(id + ".+", m, 0);
	    bind(id + ".−", m, 1);
	    bind(id + ".-", m, 1);
	    bump();
            if ("lineardrive".equals(type)) {
                for (int i = 1; i <= 3; i++) {
                    String sensorId = id + ".B" + i;
                    EGTWechselschalterElm sensor = new EGTWechselschalterElm(nextX(), nextY());
                    sensor.setEgtDesignation(designation + " B" + i);
                    addElm(sensor);
                    driveSensors.put(sensorId, sensor);
                    bind(sensorId + "_11", sensor, 2);
                    bind(sensorId + "_12", sensor, 0);
                    bind(sensorId + "_14", sensor, 1);
                    bump();
                }
                OutputElm pe = new OutputElm(nextX(), nextY());
                pe.x2 = pe.x + 32;
                addElm(pe);
                bind(id + ".PE", pe, 0);
                bump();
                if (!hasDriveEncoderWires(id, wires)) {
                    // Keep the following schematic positions stable if the encoder is wired later.
                    bump();
                    bump();
                    setDrivePosition(id, getNum(c, "slide", .5));
                    return;
                }
                String[] tracks = { "B6", "B7" };
                EGTWechselschalterElm[] pulses = new EGTWechselschalterElm[tracks.length];
                for (int i = 0; i < tracks.length; i++) {
                    EGTWechselschalterElm pulse = new EGTWechselschalterElm(nextX(), nextY());
                    pulse.setEgtDesignation(designation + " " + tracks[i]);
                    addElm(pulse);
                    pulses[i] = pulse;
                    String key = id + "." + tracks[i];
                    drivePulses.put(key, pulse);
                    bind(key, pulse, 2);
                    bump();
                }
                tiePosts(pulses[0], 0, pulses[1], 0);
                tiePosts(pulses[0], 1, pulses[1], 1);
                bind(id + ".0V", pulses[0], 0);
                bind(id + ".24V", pulses[0], 1);
                setDrivePosition(id, getNum(c, "slide", .5));
            }
	    return;
	}
	if ("acmotor".equals(type)) {
	    EGTDrehstrommotorElm m = new EGTDrehstrommotorElm(nextX(), nextY());
	    m.x2 = m.x + 128;
	    m.y2 = m.y;
	    m.setEgtDesignation(designation.length() == 0 ? id : designation);
	    double kw = getNum(c, "ratedKw", EGTDrehstrommotorElm.P_REF_KW);
	    double eta = getNum(c, "eta", EGTDrehstrommotorElm.DEF_ETA);
	    if (kw < EGTDrehstrommotorElm.P_MIN_KW)
		kw = EGTDrehstrommotorElm.P_MIN_KW;
	    if (kw > EGTDrehstrommotorElm.P_MAX_KW)
		kw = EGTDrehstrommotorElm.P_MAX_KW;
	    m.ratedKw = kw;
	    m.eta = EGTDrehstrommotorElm.parseEtaToken(eta);
	    m.cosPhi = EGTDrehstrommotorElm.clampCosPhi(
		    getNum(c, "cosPhi", EGTDrehstrommotorElm.DEF_COSPHI));
	    m.setWindingConnection(getStr(c, "motorConnection", "external"));
	    if (!m.compact()) m.nominalDelta = getBool(c, "nominalDelta", false);
	    m.applyRatedPower();
	    m.setPoints();
	    addElm(m);
	    acMotors.put(id, m);
	    bind(id + ".U1", m, m.motorNode(0));
	    bind(id + ".V1", m, m.motorNode(2));
	    bind(id + ".W1", m, m.motorNode(4));
	    if (!m.compact()) {
		bind(id + ".U2", m, 1);
		bind(id + ".V2", m, 3);
		bind(id + ".W2", m, 5);
	    }
	    bind(id + ".PE", m, m.windingPosts());
	    bump();
	    return;
	}
    }

    private void addTasterStation(String id, String designation, boolean withLamp, String pilotTag) {
	EGTTasterElm no = new EGTTasterElm(nextX(), nextY());
	no.setEgtDesignation(designation);
	if (!withLamp) no.setEgtNote("Not-Aus");
	no.setPoints();
	addElm(no);
	tasters.put(id, no);
	bind(id + ".13", no, 0);
	bind(id + ".14", no, 1);
	bump();

	EGTTasterElm nc = new EGTTasterElm(nextX(), nextY());
	nc.setEgtDesignation(designation);
	if (!withLamp) nc.setEgtNote("Not-Aus");
	nc.flags |= EGTStyle.FLAG_TASTER_NC;
	nc.setPoints();
	addElm(nc);
	tastersNc.put(id, nc);
	bind(id + ".21", nc, 0);
	bind(id + ".22", nc, 1);
	bump();
	if (!withLamp) return;

	EGTMeldeleuchteElm p = new EGTMeldeleuchteElm(nextX(), nextY());
	p.setEgtDesignation(pilotTag);
	p.nom_v = 24;
	p.nom_pow = 1.5;
	p.updateResistance();
	p.setPoints();
	addElm(p);
	lamps.put(id, p);
	bind(id + ".X1", p, 0);
	bind(id + ".X2", p, 1);
	bump();
    }

    private String lampName(String id) {
	StringBuffer d = new StringBuffer();
	for (int i = 0; i < id.length(); i++) {
	    char c = id.charAt(i);
	    if (c >= '0' && c <= '9')
		d.append(c);
	}
	return d.length() == 0 ? "P1" : "P" + d.toString();
    }

    void renameLayout(String from, String to) {
        String oldPrefix = from + ":", newPrefix = to + ":";
        for (String key : new ArrayList<String>(planPositions.keySet())) if (key.startsWith(newPrefix)) planPositions.remove(key);
        for (String key : new ArrayList<String>(planPositions.keySet())) {
            if (!key.startsWith(oldPrefix)) continue;
            String next = newPrefix + key.substring(oldPrefix.length());
            planPositions.put(next, planPositions.remove(key));
            if (movedByHand.remove(key)) movedByHand.add(next);
        }
    }

    private void addAux(String htmlId, String designation, int contactNo, boolean nc) {
	EGTSchuetzHilfskontaktElm c = new EGTSchuetzHilfskontaktElm(nextX(), nextY());
	c.setEgtDesignation(designation);
	c.contactNo = contactNo;
	if (nc)
	    c.flags |= EGTSchuetzHilfskontaktElm.FLAG_NC;
	else
	    c.flags &= ~EGTSchuetzHilfskontaktElm.FLAG_NC;
	c.clampContactNo();
	c.syncEndpoints();
	addElm(c);
	String a = htmlId + "." + c.labTop();
	String b = htmlId + "." + c.labBot();
	bind(a, c, 0);
	bind(b, c, 1);
	auxContacts.put(a, c);
	bump();
    }

    private void tiePosts(CircuitElm a, int pa, CircuitElm b, int pb) {
	a.setPoints();
	b.setPoints();
	Point p1 = a.getPost(pa);
	Point p2 = b.getPost(pb);
	if (p1 == null || p2 == null || (p1.x == p2.x && p1.y == p2.y))
	    return;
	WireElm w = new WireElm(p1.x, p1.y, p2.x, p2.y, 0, new StringTokenizer(""));
	w.setPoints();
	addElm(w);
    }

    private void addWire(String a, String b) {
	Term ta = terminals.get(a);
	Term tb = terminals.get(b);
	if (ta == null || tb == null)
	    throw new RuntimeException("Klemme fehlt: " + a + " / " + b);
	ta.elm.setPoints();
	tb.elm.setPoints();
	Point pa = ta.elm.getPost(ta.post);
	Point pb = tb.elm.getPost(tb.post);
	if (pa == null || pb == null)
	    throw new RuntimeException("Post fehlt: " + a + " / " + b);
	if (pa.x == pb.x && pa.y == pb.y)
	    return;
	String key = a + "|" + b;
	RoutedWireElm wire = new RoutedWireElm(previewRoute(pa, pb));
	ArrayList<Point> manual = manualRoutes.get(key);
	if (manual != null && pa.equals(manual.get(0)) && pb.equals(manual.get(manual.size() - 1)))
	    wire.setPoints(manual);
	addElm(wire);
	wireElms.put(key, wire);
    }

    private static ArrayList<Point> previewRoute(Point a, Point b) {
	ArrayList<Point> points = new ArrayList<>();
	points.add(a);
	if (a.x != b.x && a.y != b.y) points.add(new Point(a.x, b.y));
	points.add(b);
	return points;
    }

    /** false: kein freier Weg, die Leitung liegt gerade von Klemme zu Klemme. */
    private boolean routeAutomatically(RoutedWireElm wire) {
	Point pa = wire.getPost(0), pb = wire.getPost(1);
	// The grid must never round an electrical endpoint away from its terminal.
	// Zwischen dicht gesetzten Bauteilen findet erst das feinere Raster einen Weg.
	for (int spacing = 8; spacing >= 4; spacing /= 2) {
	    if ((pa.x | pa.y | pb.x | pb.y) % spacing != 0) continue;
	    WireRouter router = new WireRouter();
	    router.initGrid(wire, spacing);
	    ArrayList<Point> route = router.routeWire(pa.x, pa.y, pb.x, pb.y);
	    if (route.size() >= 2 && pa.equals(route.get(0)) && pb.equals(route.get(route.size() - 1))) {
		wire.setPoints(route);
		return true;
	    }
	}
	layDirect(wire);
	return pa.x == pb.x || pa.y == pb.y;
    }

    /** Neu zu führende Leitungen vorher abheben, damit ihre alten Wege nichts versperren. */
    private void liftRoutes(Iterable<RoutedWireElm> wires) {
	for (RoutedWireElm wire : wires) wire.routePoints = null;
    }

    private static void layDirect(RoutedWireElm wire) {
	ArrayList<Point> direct = new ArrayList<>();
	direct.add(wire.getPost(0));
	direct.add(wire.getPost(1));
	wire.setPoints(direct);
    }

    private void addElm(CircuitElm elm) {
	elm.setPoints();
	app.elmList.addElement(elm);
    }

    private boolean canMoveSymbol(CircuitElm symbol, int dx, int dy) {
	if (!symbol.allowMove(dx, dy)) return false;
	for (int i = 0; i < symbol.getPostCount(); i++) {
	    Point old = symbol.getPost(i);
	    Point next = new Point(old.x + dx, old.y + dy, old.z);
	    for (CircuitElm other : app.elmList) {
		if (other == symbol) continue;
		for (int j = 0; j < other.getPostCount(); j++) {
		    Point post = other.getPost(j);
		    if (next.equals(post) || (!(other instanceof WireElm) && old.equals(post))) return false;
		}
	    }
	}
	return true;
    }

    boolean canDragSymbol(CircuitElm element) {
	return !supplyOn && !app.simIsRunning() && layoutSymbols.containsKey(element);
    }

    boolean canDragWire(CircuitElm element) {
	return !supplyOn && !app.simIsRunning() && element instanceof RoutedWireElm && wireElms.containsValue(element);
    }

    void highlightWire(String from, String to) {
	String a = normalizeTerm(from), b = normalizeTerm(to);
	RoutedWireElm next = (RoutedWireElm) wireElms.get(a + "|" + b);
	if (highlightedWire == next) return;
	if (highlightedWire != null) highlightedWire.workshopHighlighted = false;
	highlightedWire = next;
	if (next != null) next.workshopHighlighted = true;
	app.repaint();
    }

    boolean deleteHighlightedWire() {
	if (!app.ui.workbenchLayoutUnlocked || !canDragWire(highlightedWire)) return false;
	disconnectWire(highlightedWire);
	return true;
    }

    boolean clearHighlightedWireSelection() {
	if (highlightedWire == null) return false;
	app.jsInterface.callWorkbenchSelect(null);
	return true;
    }

    void selectWire(RoutedWireElm wire) {
	for (String key : wireElms.keySet()) {
	    if (wireElms.get(key) != wire) continue;
	    app.jsInterface.callWorkbenchSelect(key);
	    return;
	}
    }

    RoutedWireElm wireAtTerminal(RoutedWireElm preferred, int x, int y) {
	if (canDragWire(preferred) && terminalAt(preferred, x, y) >= 0) return preferred;
	RoutedWireElm match = null;
	for (WireElm wire : wireElms.values()) {
	    if (!(wire instanceof RoutedWireElm) || terminalAt(wire, x, y) < 0) continue;
	    if (match != null) return null;
	    match = (RoutedWireElm) wire;
	}
	return match;
    }

    int terminalAt(WireElm wire, int x, int y) {
	int first = Graphics.distanceSq(wire.x, wire.y, x, y);
	int last = Graphics.distanceSq(wire.x2, wire.y2, x, y);
	return Math.min(first, last) <= 49 ? (first <= last ? 0 : 1) : -1;
    }

    String terminalKeyAt(int x, int y) {
	String nearest = null;
	int radius = (int) Math.max(7, Math.min(20, 10 / app.transform[0]));
	int distance = radius * radius + 1;
	for (String key : terminals.keySet()) {
	    Point p = terminalPoint(key);
	    int candidate = Graphics.distanceSq(p.x, p.y, x, y);
	    if (candidate < distance || (candidate == distance && nearest != null && key.compareTo(nearest) < 0)) {
		nearest = key;
		distance = candidate;
	    }
	}
	return nearest;
    }

    Point terminalPoint(String key) {
	Term term = terminals.get(key);
	return term == null ? null : term.elm.getPost(term.post);
    }

    boolean canEditWiring() {
	return !supplyOn && !app.simIsRunning();
    }

    void connectTerminals(String from, String to) {
	if (canEditWiring() && !from.equals(to) && terminals.containsKey(from) && terminals.containsKey(to))
	    { wiredInPlan = true; app.jsInterface.callWorkbenchConnect(from, to); }
    }

    void disconnectWire(RoutedWireElm wire) {
	if (!canDragWire(wire)) return;
	for (String key : wireElms.keySet()) {
	    if (wireElms.get(key) != wire) continue;
	    wiredInPlan = true;
	    app.jsInterface.callWorkbenchDisconnect(key);
	    return;
	}
    }

    void finishWireDrag(RoutedWireElm wire) {
	for (String key : wireElms.keySet()) {
	    if (wireElms.get(key) == wire) manualRoutes.put(key, wire.routePoints);
	}
	app.ui.junctions.rebuild(app.elmList);
	app.repaint();
    }

    /** Ein Block darf nicht auf ein anderes Bauteil, seine Anschlüsse wären dort nicht erreichbar. */
    private boolean wouldCover(EGTKlemmenblockElm block, int dx, int dy) {
	for (CircuitElm other : app.elmList) {
	    if (other == block || other instanceof WireElm) continue;
	    if (block.covers(other, dx, dy) && !block.covers(other, 0, 0)) return true;
	}
	return false;
    }

    boolean dragSymbol(CircuitElm symbol, int dx, int dy) {
	if (!canDragSymbol(symbol) || (dx == 0 && dy == 0) || !canMoveSymbol(symbol, dx, dy)) return false;
	if (symbol instanceof EGTKlemmenblockElm && wouldCover((EGTKlemmenblockElm) symbol, dx, dy)) return false;
	ArrayList<Point> oldPosts = new ArrayList<>();
	for (int i = 0; i < symbol.getPostCount(); i++) oldPosts.add(new Point(symbol.getPost(i)));
	symbol.move(dx, dy);
	for (CircuitElm element : app.elmList) {
	    if (!(element instanceof WireElm)) continue;
	    boolean first = oldPosts.contains(element.getPost(0));
	    boolean last = oldPosts.contains(element.getPost(1));
	    if (first) { element.x += dx; element.y += dy; }
	    if (last) { element.x2 += dx; element.y2 += dy; }
	    if (!(first || last)) continue;
	    if (element instanceof RoutedWireElm) {
		RoutedWireElm wire = (RoutedWireElm) element;
		wire.setPoints(previewRoute(new Point(wire.x, wire.y), new Point(wire.x2, wire.y2)));
		pendingRoutes.add(wire);
	    } else element.setPoints();
	}
	String key = layoutSymbols.get(symbol);
	if (symbol instanceof EGTKlemmenblockElm) draggedBlock = (EGTKlemmenblockElm) symbol;
	planPositions.put(key, new Point(symbol.x, symbol.y));
	movedByHand.add(key);
	return true;
    }

    void finishSymbolDrag() {
	for (String key : wireElms.keySet()) {
	    if (pendingRoutes.contains(wireElms.get(key))) manualRoutes.remove(key);
	}
	// Fremde Leitungen dürfen nicht über den Balken laufen, das sähe wie eine Verbindung aus.
	if (draggedBlock != null) {
	    for (String key : wireElms.keySet()) {
		RoutedWireElm wire = (RoutedWireElm) wireElms.get(key);
		if (!manualRoutes.containsKey(key) && draggedBlock.isCrossedBy(wire.routePoints)) pendingRoutes.add(wire);
	    }
	    draggedBlock = null;
	}
	ArrayList<RoutedWireElm> blocked = routeWires(new ArrayList<>(pendingRoutes));
	pendingRoutes.clear();
	// Andere Leitungen versperren den Weg: Dann alle übrigen neu führen.
	if (!blocked.isEmpty()) {
	    ArrayList<RoutedWireElm> all = new ArrayList<>();
	    for (String key : wireElms.keySet()) if (!isManual(key)) all.add((RoutedWireElm) wireElms.get(key));
	    routeWires(all);
	}
	app.needAnalyze();
	app.repaint();
    }

    private void bind(String key, CircuitElm elm, int post) {
	terminals.put(key, new Term(elm, post));
    }

    /** Schiene oder Klemmenblock als ein Bauteil, damit es sich nur als Ganzes verschieben lässt. */
    private void addTerminalBlock(String id, String designation, String potential, int spacing,
                                  boolean twoSided, int[] owners) {
        int slots = (owners.length * spacing + STEP_X - 1) / STEP_X;
        while (placeCol + slots > COLS) bump();
        EGTKlemmenblockElm block = new EGTKlemmenblockElm(nextX(), nextY(), designation, potential, spacing, twoSided, owners);
        addElm(block);
        for (int i = 0; i < owners.length; i++) {
            bind(id + "." + (i + 1) + (twoSided ? "o" : ""), block, i);
            if (twoSided) bind(id + "." + (i + 1) + "u", block, i + owners.length);
        }
        for (int i = 0; i < slots; i++) bump();
    }

    static int[] terminalGroupOwners(int poles, int span, int[] bridges) {
        int[] owners = new int[poles];
        boolean[] links = new boolean[poles];
        if (bridges == null) {
            if (span != 2 && span != 4) span = 1;
            for (int edge = 1; edge < poles; edge++) links[edge] = edge % span != 0;
        } else {
            for (int edge : bridges) if (edge > 0 && edge < poles) links[edge] = true;
        }
        for (int i = 1; i < poles; i++) owners[i] = links[i] ? owners[i - 1] : i;
        return owners;
    }

    private int nextX() { return ORIGIN_X + placeCol * STEP_X; }
    private int nextY() { return ORIGIN_Y + placeRow * STEP_Y; }

    private void bump() {
	placeCol++;
	if (placeCol >= COLS) {
	    placeCol = 0;
	    placeRow++;
	}
    }

    private static boolean validType(String type) {
	return "changeover".equals(type) || "crossover".equals(type) || "junction".equals(type) || "connector".equals(type) || "socket".equals(type)
                || "resistor".equals(type) || "potentiometer".equals(type) || "motion".equals(type) || "staircase".equals(type) || "overload".equals(type) || "timer".equals(type) || "motorprotection".equals(type) || "breaker".equals(type) || "relay".equals(type) || "contactor".equals(type) || "auxiliary".equals(type)
		|| "psu".equals(type) || "mains".equals(type) || "start".equals(type)
		|| "stop".equals(type) || "motor".equals(type) || "acmotor".equals(type) || "lineardrive".equals(type)
                || "lamp".equals(type) || "pilot".equals(type) || "emergency".equals(type) || "selector".equals(type)
		|| "terminal".equals(type) || "rail".equals(type);
    }

    private static String termOwner(String key) {
	int d = key.indexOf('.');
	return d < 0 ? key : key.substring(0, d);
    }

    private static String normalizeTerm(String key) {
	if (key == null)
	    return "";
	if (key.endsWith(".-"))
	    return key.substring(0, key.length() - 2) + ".−";
	return key;
    }

    private String ok() {
	return "{\"ok\":true,\"version\":\"" + VERSION + "\",\"revision\":"
		+ loadedRevision + "}";
    }

    private String fail(String error) {
	return "{\"ok\":false,\"error\":\"" + esc(error) + "\"}";
    }

    private static String esc(String s) {
	if (s == null)
	    return "";
	return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    private static String jsonNum(double v) {
	if (Double.isNaN(v) || Double.isInfinite(v))
	    return "null";
	return String.valueOf(v);
    }

    private native JavaScriptObject getObj(JavaScriptObject o, String k) /*-{
	var v = o[k];
	return (v && typeof v === 'object') ? v : null;
    }-*/;

    private native String getStr(JavaScriptObject o, String k, String d) /*-{
	var v = o[k];
	if (v == null || v === undefined)
	    return d;
	return String(v);
    }-*/;

    private native double getNum(JavaScriptObject o, String k, double d) /*-{
	var v = o[k];
	if (typeof v === 'number' && isFinite(v))
	    return v;
	if (typeof v === 'string' && v !== '' && isFinite(+v))
	    return +v;
	return d;
    }-*/;

    private native boolean getBool(JavaScriptObject o, String k, boolean d) /*-{
	var v = o[k];
	if (typeof v === 'boolean')
	    return v;
	return d;
    }-*/;

    private native int getLen(JavaScriptObject a) /*-{
	return a && a.length ? a.length : 0;
    }-*/;

    private native JavaScriptObject getAt(JavaScriptObject a, int i) /*-{
	return a[i];
    }-*/;
}
