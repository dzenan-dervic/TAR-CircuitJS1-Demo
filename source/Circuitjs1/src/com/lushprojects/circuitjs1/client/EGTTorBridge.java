package com.lushprojects.circuitjs1.client;

import com.google.gwt.json.client.*;

/** Gate-specific bindings share the electrically measured pump telemetry. */
class EGTTorBridge extends EGTPumpBridge {
    static final String[] IDS={"sps:A1","button:S4","button:S5","button:S6","estop:S0",
        "sensor:S1","sensor:S2","sensor:B1","sensor:B2","coil:Q1","coil:Q2",
        "contacts:Q1","contacts:Q2","protection:F1","protectionContact:F1","motor:M1",
        "lamp:P1","lamp:P2","lamp:P3","lamp:P4","lamp:P5","lamp:P6","horn:H1"};
    EGTTorBridge(CirSim app) { super(app); }
    String[] expectedIds() { return IDS; }
    @Override
    String deviceId(String id) {
        // Keep the published Tor API keys when plans use the new product labels.
        switch (id) {
        case "sps:-K1": case "sps:K1": return "sps:A1";
        case "sensor:-B3": case "sensor:B3": return "sensor:S1";
        case "sensor:-B4": case "sensor:B4": return "sensor:S2";
        case "sensor:-B1": return "sensor:B1";
        case "horn:-P7": case "horn:P7": return "horn:H1";
        default: return id;
        }
    }
    String readSnapshot() {
        JSONObject result=JSONParser.parseStrict(super.readSnapshot()).isObject();
        JSONObject all=result.get("devices").isObject();
        CircuitElm ce=devices.get("sensor:B1");
        if(ce instanceof EGTLichtschrankeElm)put(all.get("sensor:B1").isObject(),"supplied",((EGTLichtschrankeElm)ce).supplied);
        return result.toString();
    }
    boolean setProcessState(String json) {
        try {
            JSONObject s=JSONParser.parseStrict(json).isObject();
            if(s==null||s.get("position")==null||s.get("obstacle")==null||s.get("edge")==null)return false;
            JSONNumber p=s.get("position").isNumber(); JSONBoolean o=s.get("obstacle").isBoolean(),e=s.get("edge").isBoolean();
            if(p==null||o==null||e==null)return false;
            double position=p.doubleValue(); if(Double.isNaN(position)||Double.isInfinite(position)||position<0||position>100)return false;
            enabled=true; rebind();
            for(String id:IDS) { CircuitElm ce=devices.get(id); if(ce instanceof EGTTorSensorElm)
                ((EGTTorSensorElm)ce).updateGate(position,o.booleanValue(),e.booleanValue()); }
            return true;
        } catch(RuntimeException ex) { return false; }
    }
}
