package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Vector;

/** Names the loads wired to the potential-free SPS relay terminals. */
class EGTOutputWiring {
    static String label(CircuitElm ce) {
        if(!(ce instanceof EGTDesignatable))return null;
        if(ce instanceof EGTSchuetzSpuleElm || ce instanceof EGTLeuchteElm
                || ce instanceof EGTKlingelElm || ce instanceof EGTStromstossSpuleElm
                || ce instanceof EGTZeitrelaisSpuleElm)return ((EGTDesignatable)ce).egtDesignation();
        return null;
    }

    static boolean contact(CircuitElm ce) {
        return EGTInputWiring.label(ce)!=null || ce instanceof EGTSchuetzHilfskontaktElm
            || ce instanceof EGTStromstossKontaktElm || ce instanceof EGTZeitrelaisKontaktElm
            || ce instanceof EGTUeberlastKontaktElm;
    }

    static List<List<String>> read(Vector<CircuitElm> elements,EGTMiniSpsElm plc) {
        HashMap<CircuitNode,List<EGTInputWiring.Link>> graph=new HashMap<CircuitNode,List<EGTInputWiring.Link>>();
        Set<CircuitNode> supplies=new HashSet<CircuitNode>();
        for(CircuitElm ce:elements) {
            if(ce instanceof WireElm)for(int i=1;i<ce.getPostCount();i++) {
                EGTInputWiring.add(graph,ce.getNode(0),ce.getNode(i),null);
                EGTInputWiring.add(graph,ce.getNode(i),ce.getNode(0),null);
            }
            if(ce instanceof VoltageElm || ce instanceof RailElm || ce instanceof GroundElm
                    || ce instanceof EGTDrehstromquelleElm || ce instanceof EGTSpannungsquelleElm
                    || ce instanceof EGTMiniSpsElm) {
                int count=ce instanceof EGTMiniSpsElm?Math.min(2,ce.getPostCount()):ce.getPostCount();
                for(int i=0;i<count;i++)if(ce.getNode(i)!=null)supplies.add(ce.getNode(i));
            }
        }
        for(CircuitElm ce:elements) {
            boolean load=label(ce)!=null;
            if(!load && !contact(ce))continue;
            int returnPin=ce instanceof EGTLeuchteElm?((EGTLeuchteElm)ce).lampReturnPin():1;
            if(ce.getPostCount()<=returnPin)continue;
            EGTInputWiring.add(graph,ce.getNode(0),ce.getNode(returnPin),load?ce:null);
            EGTInputWiring.add(graph,ce.getNode(returnPin),ce.getNode(0),load?ce:null);
        }
        // Include upstream contact feeds, but never cross a load into another branch.
        List<CircuitNode> bus=new ArrayList<CircuitNode>(supplies);
        for(int pos=0;pos<bus.size();pos++) {
            List<EGTInputWiring.Link> links=graph.get(bus.get(pos));if(links==null)continue;
            for(EGTInputWiring.Link link:links)if(link.contact==null && supplies.add(link.other))bus.add(link.other);
        }
        List<List<String>> result=new ArrayList<List<String>>();
        for(int i=0;i<plc.nOut();i++) {
            Set<CircuitElm> found=new LinkedHashSet<CircuitElm>();int[] budget={5000};
            CircuitNode[] starts={plc.getNode(plc.qPin1(i)),plc.getNode(plc.qPin2(i))};
            for(CircuitNode start:starts)if(start!=null)
                EGTInputWiring.trace(start,graph,supplies,new HashSet<CircuitNode>(),found,budget);
            // Keep every directly attached load, including incomplete parallel branches.
            for(CircuitNode start:starts) {
                if(start==null || supplies.contains(start))continue;
                List<CircuitNode> local=new ArrayList<CircuitNode>();local.add(start);
                Set<CircuitNode> visited=new HashSet<CircuitNode>();visited.add(start);
                for(int pos=0;pos<local.size();pos++) {
                    List<EGTInputWiring.Link> links=graph.get(local.get(pos));if(links==null)continue;
                    for(EGTInputWiring.Link link:links) {
                        if(link.contact!=null)found.add(link.contact);
                        else if(!supplies.contains(link.other) && visited.add(link.other))local.add(link.other);
                    }
                }
            }
            List<String> names=new ArrayList<String>();
            for(CircuitElm ce:elements)if(found.contains(ce))names.add(label(ce));
            if(budget[0]<0) { names.clear();names.add("Zuordnung unklar"); }
            result.add(names);
        }
        return result;
    }
}
