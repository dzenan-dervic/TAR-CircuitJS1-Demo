package com.lushprojects.circuitjs1.client;

import java.util.HashMap;
import com.google.gwt.json.client.*;
import com.google.gwt.user.client.Timer;

/** Pump telemetry and mechanical commands; never overrides PLC input voltages. */
class EGTPumpBridge {
    final CirSim app;
    final HashMap<String, CircuitElm> devices = new HashMap<String, CircuitElm>();
    final HashMap<String, EGTAcLevelHold> loadHolds = new HashMap<String, EGTAcLevelHold>();
    final HashMap<String, CircuitElm> heldLoads = new HashMap<String, CircuitElm>();
    final HashMap<EGTTasterElm, Timer> buttonReleases = new HashMap<EGTTasterElm, Timer>();
    boolean enabled, lastRun = true;
    double lastSample = -1;
    JSONArray errors = new JSONArray();
    static final String[] EXPECTED = { "sps:A1", "button:S4", "button:S5", "selector:S7",
        "estop:S0", "sensor:B1", "sensor:B2", "sensor:B3", "coil:Q1", "contacts:Q1",
        "protection:F1", "protectionContact:F1", "motor:M1", "lamp:P1", "lamp:P2",
        "lamp:P3", "lamp:P4", "lamp:P5", "horn:H1" };

    EGTPumpBridge(CirSim app) { this.app = app; }
    String[] expectedIds() { return EXPECTED; }
    String deviceId(String id) { return id; }

    String kind(CircuitElm ce) {
        if (ce instanceof EGTMiniSpsElm) return "sps";
        if (ce instanceof EGTNotAusElm) return "estop";
        if (ce instanceof EGTTasterElm) return "button";
        if (ce instanceof EGTSchwimmerschalterElm) return "sensor";
        if (ce instanceof EGTMotorschutzKontaktElm) return "protectionContact";
        if (ce instanceof EGTAusschalterElm) return "selector";
        if (ce instanceof EGTSchuetzSpuleElm) return "coil";
        if (ce instanceof EGTSchuetzLeistungskontakteElm) return "contacts";
        if (ce instanceof EGTMotorschutzschalterElm) return "protection";
        if (ce instanceof EGTDrehstrommotorElm) return "motor";
        if (ce instanceof EGTMeldeleuchteElm) return "lamp";
        if (ce instanceof EGTKlingelElm) return "horn";
        return null;
    }

    void rebind() {
        devices.clear(); errors = new JSONArray();
        for (CircuitElm ce : app.elmList) {
            String type = kind(ce);
            if (type == null || !(ce instanceof EGTDesignatable)) continue;
            String id = deviceId(type + ":" + ((EGTDesignatable) ce).egtDesignation().trim());
            if (devices.containsKey(id)) devices.put(id, null);
            else devices.put(id, ce);
        }
        for (String id : expectedIds()) {
            if (devices.get(id) == null) errors.set(errors.size(), new JSONString(
                id + (devices.containsKey(id) ? ": Kennzeichnung mehrfach vorhanden" : ": Bauteil fehlt")));
        }
    }

    void sample() {
        if (!enabled) return;
        double t = app.sim.t, dt = t - lastSample;
        if (lastSample < 0 || dt <= 0) {
            for (EGTAcLevelHold hold : loadHolds.values()) hold.reset();
            dt = app.sim.timeStep;
        }
        lastSample = t;
        CircuitElm plc = devices.get("sps:A1");
        boolean run = plc instanceof EGTMiniSpsElm && ((EGTMiniSpsElm) plc).isRun();
        if (!run && lastRun) {
            for (CircuitElm ce : app.elmList) if (ce instanceof RSSpeicherElm) ce.reset();
        }
        lastRun = run;
        for (String id : heldLoads.keySet()) {
            CircuitElm ce = heldLoads.get(id);
            double fraction = 0;
            if (devices.get(id) == ce && ce != null) {
                if (ce instanceof EGTMeldeleuchteElm) {
                    EGTMeldeleuchteElm p = (EGTMeldeleuchteElm) ce;
                    fraction = p.current / (p.nom_v / p.resistance);
                } else if (ce instanceof EGTKlingelElm) {
                    EGTKlingelElm h = (EGTKlingelElm) ce;
                    fraction = h.current / (h.nom_v / h.resistance);
                }
            }
            loadHolds.get(id).update(fraction, dt, .3, .08);
        }
    }

    static void put(JSONObject obj, String key, boolean value) { obj.put(key, JSONBoolean.getInstance(value)); }
    static void put(JSONObject obj, String key, double value) {
        obj.put(key, new JSONNumber(Double.isNaN(value) || Double.isInfinite(value) ? 0 : value));
    }

    static JSONArray wiringRows(java.util.List<java.util.List<String>> names) {
        JSONArray rows=new JSONArray();
        for(java.util.List<String> list:names) {
            JSONArray row=new JSONArray();
            for(String name:list)row.set(row.size(),new JSONString(name));
            rows.set(rows.size(),row);
        }
        return rows;
    }

    String readSnapshot() {
        enabled = true; rebind();
        JSONObject result = new JSONObject(), all = new JSONObject();
        put(result, "version", 1); put(result, "time", app.sim.t);
        put(result, "running", app.simIsRunning());
        result.put("errors", errors); result.put("devices", all);
        for (String id : expectedIds()) {
            JSONObject state = new JSONObject(); all.put(id, state);
            CircuitElm ce = devices.get(id); put(state, "present", ce != null);
            if (ce == null) continue;
            if (ce instanceof EGTMiniSpsElm) {
                EGTMiniSpsElm s = (EGTMiniSpsElm) ce;
                put(state, "supplied", s.supplyOk); put(state, "run", s.isRun());
                JSONArray inputs = new JSONArray(), outputs = new JSONArray();
                for (int i = 0; i < 8; i++) {
                    inputs.set(i, JSONBoolean.getInstance((s.getIMask() & (1 << i)) != 0));
                    outputs.set(i, JSONBoolean.getInstance(s.isRun() && i < s.nOut() && s.qClosed(i)));
                }
                state.put("inputs", inputs); state.put("outputs", outputs);
                put(state,"outputCount",s.nOut());
                state.put("inputDevices",!app.analyzeFlag && s.getPostCount()>0
                    ? wiringRows(EGTInputWiring.read(app.elmList,s)):new JSONArray());
                state.put("outputDevices",!app.analyzeFlag && s.getPostCount()>0
                    ? wiringRows(EGTOutputWiring.read(app.elmList,s)):new JSONArray());
            } else if (ce instanceof EGTTasterElm) {
                EGTTasterElm s = (EGTTasterElm) ce;
                put(state, "pressed", s.pressed()); put(state, "closed", s.contactClosed());
            } else if (ce instanceof EGTAusschalterElm) {
                put(state, "closed", ((EGTAusschalterElm) ce).closed());
            } else if (ce instanceof EGTSchwimmerschalterElm) {
                EGTSchwimmerschalterElm s = (EGTSchwimmerschalterElm) ce;
                put(state, "closed", s.contactClosed()); put(state, "actuated", s.actuated);
                put(state, "handTest", s.handTest);
                put(state, "requestedClosed", s.isNC() ? !s.actuated : s.actuated);
            } else if (ce instanceof EGTMotorschutzKontaktElm) {
                put(state, "closed", ((EGTMotorschutzKontaktElm) ce).contactClosed());
            } else if (ce instanceof EGTSchuetzSpuleElm) {
                put(state, "energized", ((EGTSchuetzSpuleElm) ce).energized);
            } else if (ce instanceof EGTSchuetzLeistungskontakteElm) {
                EGTSchuetzLink.refresh(app.sim);
                put(state, "closed", EGTSchuetzLink.isEnergized(((EGTSchuetzLeistungskontakteElm) ce).designation));
            } else if (ce instanceof EGTMotorschutzschalterElm) {
                EGTMotorschutzschalterElm p = (EGTMotorschutzschalterElm) ce;
                put(state, "closed", p.contactClosed()); put(state, "tripped", p.tripped);
                put(state, "thermal", p.thermal); put(state, "current", p.iRms);
            } else if (ce instanceof EGTDrehstrommotorElm) {
                EGTDrehstrommotorElm m = (EGTDrehstrommotorElm) ce;
                put(state, "supplied", m.threePhaseSupplied()); put(state, "speed", m.filteredSpeed);
                put(state, "running", m.threePhaseSupplied() && m.directionSign() != 0);
                put(state, "direction", m.directionSign());
            } else if (ce instanceof EGTMeldeleuchteElm || ce instanceof EGTKlingelElm) {
                if (heldLoads.get(id) != ce) {
                    heldLoads.put(id, ce); loadHolds.put(id, new EGTAcLevelHold());
                }
                put(state, "on", loadHolds.get(id).on);
            }
        }
        return result.toString();
    }

    boolean setDeviceAction(String id, String action) {
        enabled = true; rebind(); CircuitElm ce = devices.get(deviceId(id));
        if (ce == null) return false;
        if (ce instanceof EGTNotAusElm) {
            if (!"press".equals(action) && !"release".equals(action)) return false;
            ((EGTNotAusElm) ce).setWorkbenchPressed("press".equals(action));
        } else if (ce instanceof EGTTasterElm) {
            if (!"press".equals(action) && !"release".equals(action)) return false;
            final EGTTasterElm button = (EGTTasterElm) ce;
            Timer pending = buttonReleases.remove(button);
            if (pending != null) pending.cancel();
            if ("press".equals(action)) button.setWorkbenchPressed(true);
            else {
                long elapsed = System.currentTimeMillis() - button.realtimePressStartedMs;
                int delay = button.pressed() && app.simIsRunning()
                    ? (int) Math.max(0, EGTTasterElm.REALTIME_MIN_PRESS_MS - elapsed) : 0;
                if (delay == 0) button.setWorkbenchPressed(false);
                else {
                    Timer timer = new Timer() {
                        public void run() {
                            buttonReleases.remove(button);
                            if (app.elmList.contains(button)) {
                                button.setWorkbenchPressed(false);
                                app.needAnalyze(); app.repaint();
                            }
                        }
                    };
                    buttonReleases.put(button, timer); timer.schedule(delay);
                }
            }
        } else if (ce instanceof EGTAusschalterElm) {
            if (!"on".equals(action) && !"off".equals(action)) return false;
            ((EGTAusschalterElm) ce).position = "on".equals(action) ? 0 : 1;
        } else if (ce instanceof EGTMotorschutzschalterElm) {
            EGTMotorschutzschalterElm p = (EGTMotorschutzschalterElm) ce;
            if ("trip".equals(action)) p.trip(EGTMotorschutzschalterElm.TRIP_THERMAL);
            else if ("reset".equals(action)) p.clearTrip();
            else if ("on".equals(action) || "off".equals(action)) {
                p.switchedOn = "on".equals(action); p.requestAnalyze();
            } else return false;
        } else if (ce instanceof EGTSchwimmerschalterElm) {
            EGTSchwimmerschalterElm s = (EGTSchwimmerschalterElm) ce;
            if ("auto".equals(action)) s.handTest = false;
            else if ("closed".equals(action) || "open".equals(action)) {
                s.handTest = true; s.setActuated(s.isNC() != "closed".equals(action));
            } else return false;
        } else return false;
        app.needAnalyze(); app.repaint(); return true;
    }

    boolean setProcessState(String json) {
        try {
            JSONObject state = JSONParser.parseStrict(json).isObject();
            if (state == null || state.get("level") == null || state.get("wellHasWater") == null) return false;
            JSONNumber number = state.get("level").isNumber();
            JSONBoolean water = state.get("wellHasWater").isBoolean();
            if (number == null || water == null) return false;
            double level = number.doubleValue();
            if (Double.isNaN(level) || Double.isInfinite(level) || level < 0 || level > 118) return false;
            enabled = true; rebind();
            for (String id : new String[] {"sensor:B1", "sensor:B2", "sensor:B3"}) {
                CircuitElm ce = devices.get(id);
                if (ce instanceof EGTSchwimmerschalterElm)
                    ((EGTSchwimmerschalterElm) ce).updateProcess(level, water.booleanValue());
            }
            return true;
        } catch (RuntimeException e) { return false; }
    }

    void reset() {
        for (Timer timer : buttonReleases.values()) timer.cancel();
        buttonReleases.clear();
        app.sim.t = 0;
        for (CircuitElm ce : app.elmList) {
            ce.reset();
            if (ce instanceof EGTSchwimmerschalterElm) {
                EGTSchwimmerschalterElm s = (EGTSchwimmerschalterElm) ce;
                s.handTest = false;
                s.setActuated(false);
            }
        }
        for (EGTAcLevelHold h : loadHolds.values()) h.reset();
        lastSample = -1; lastRun = true;
        app.needAnalyze(); app.repaint();
    }
}
