package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Vector;

/** Follows contact wiring independently of voltage and contact position. */
class EGTInputWiring {
    static class Link {
        final CircuitNode other;
        final CircuitElm contact;
        Link(CircuitNode other, CircuitElm contact) { this.other=other; this.contact=contact; }
    }

    static String label(CircuitElm ce) {
        if (!(ce instanceof EGTDesignatable)) return null;
        EGTDesignatable d=(EGTDesignatable)ce;
        String id=d.egtDesignation().trim(), note=d.egtNote().trim(), function;
        if (ce instanceof EGTNotAusElm) function="Not-Aus";
        else if (ce instanceof EGTTasterElm) {
            function="Taster"+(note.length()==0?"":" "+note);
            if (((EGTTasterElm)ce).isNC()) function+=" · Öffner";
        } else if (ce instanceof EGTTorSensorElm) function=((EGTTorSensorElm)ce).processName();
        else if (ce instanceof EGTSchwimmerschalterElm) function="Schwimmerschalter"+(note.length()==0?"":" "+note);
        else if (ce instanceof EGTMotorschutzKontaktElm) function="Motorschutz";
        else if (ce instanceof EGTAusschalterElm) function="Schalter"+(note.length()==0?"":" "+note);
        else return null;
        return (id.length()==0?"":id+" ")+function;
    }

    static void add(HashMap<CircuitNode,List<Link>> graph, CircuitNode a, CircuitNode b, CircuitElm ce) {
        if (a==null || b==null) return;
        if (!graph.containsKey(a)) graph.put(a,new ArrayList<Link>());
        graph.get(a).add(new Link(b,ce));
    }

    static boolean trace(CircuitNode node, HashMap<CircuitNode,List<Link>> graph,
            Set<CircuitNode> supplies, Set<CircuitNode> path, Set<CircuitElm> found, int[] budget) {
        if (supplies.contains(node)) return true;
        if (!graph.containsKey(node) || !path.add(node) || --budget[0]<0) return false;
        boolean reachesSupply=false;
        for (Link link:graph.get(node)) {
            if (path.contains(link.other)) continue;
            if (trace(link.other,graph,supplies,path,found,budget)) {
                if (link.contact!=null) found.add(link.contact);
                reachesSupply=true;
            }
        }
        path.remove(node);
        return reachesSupply;
    }

    static List<List<String>> read(Vector<CircuitElm> elements, EGTMiniSpsElm plc) {
        HashMap<CircuitNode,List<Link>> graph=new HashMap<CircuitNode,List<Link>>();
        Set<CircuitNode> supplies=new HashSet<CircuitNode>();
        for (CircuitElm ce:elements) {
            if (ce instanceof WireElm) {
                for (int i=1;i<ce.getPostCount();i++) {
                    add(graph,ce.getNode(0),ce.getNode(i),null);
                    add(graph,ce.getNode(i),ce.getNode(0),null);
                }
            }
            if (ce instanceof VoltageElm || ce instanceof RailElm || ce instanceof GroundElm
                    || ce instanceof EGTDrehstromquelleElm || ce instanceof EGTSpannungsquelleElm
                    || ce instanceof EGTMiniSpsElm) {
                int count=ce instanceof EGTMiniSpsElm?2:ce.getPostCount();
                for (int i=0;i<count;i++) if (ce.getNode(i)!=null) supplies.add(ce.getNode(i));
            }
            // Photoelectric contacts are 0/1; their separate supply is 2/3.
            if (label(ce)!=null && ce.getPostCount()>=2) {
                add(graph,ce.getNode(0),ce.getNode(1),ce);
                add(graph,ce.getNode(1),ce.getNode(0),ce);
            }
        }
        // Bent wires have separate solver nodes, but still form one supply bus.
        List<CircuitNode> bus=new ArrayList<CircuitNode>(supplies);
        for (int pos=0;pos<bus.size();pos++) {
            List<Link> links=graph.get(bus.get(pos));
            if (links==null) continue;
            for (Link link:links) if (link.contact==null && supplies.add(link.other)) bus.add(link.other);
        }
        List<List<String>> result=new ArrayList<List<String>>();
        for (int i=0;i<8;i++) {
            Set<CircuitElm> found=new LinkedHashSet<CircuitElm>();
            CircuitNode start=plc.getNode(2+i);
            int[] budget={5000};
            if (start!=null) trace(start,graph,supplies,new HashSet<CircuitNode>(),found,budget);
            // An input can be wired to a contact whose supply lead is still missing.
            if (start!=null && found.isEmpty() && !supplies.contains(start)) {
                Set<CircuitNode> visited=new HashSet<CircuitNode>();
                List<CircuitNode> local=new ArrayList<CircuitNode>();local.add(start);visited.add(start);
                for (int pos=0;pos<local.size();pos++) {
                    List<Link> links=graph.get(local.get(pos));if(links==null)continue;
                    for(Link link:links) {
                        if(link.contact!=null)found.add(link.contact);
                        else if(visited.add(link.other))local.add(link.other);
                    }
                }
            }
            List<String> names=new ArrayList<String>();
            if (start!=null && supplies.contains(start)) names.add("Versorgung direkt");
            for (CircuitElm ce:found) names.add(label(ce));
            if (budget[0]<0) { names.clear(); names.add("Zuordnung unklar"); }
            result.add(names);
        }
        return result;
    }
}
