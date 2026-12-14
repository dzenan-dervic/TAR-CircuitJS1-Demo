/*    
    Copyright (C) Paul Falstad and Iain Sharp
    
    This file is part of CircuitJS1.

    CircuitJS1 is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 2 of the License, or
    (at your option) any later version.

    CircuitJS1 is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with CircuitJS1.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.lushprojects.circuitjs1.client;

import com.google.gwt.xml.client.Document;
import com.google.gwt.xml.client.Element;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Vector;

    class WireElm extends CircuitElm {
	// High bits are persisted by the existing wire serializers.
        static final int INK_SHIFT = 16, INK_MASK = 7 << INK_SHIFT, BOLD = 1 << 19;
        // Keep the original indices, including red as the default custom colour.
        static final int CUSTOM_INK = 4, PE_INK = 6;
        static final int[] ROLE_INK = {1, 2, 5, 3, PE_INK, CUSTOM_INK};
        private static final Color[] INK = {null, EGTStyle.COL_L1, EGTStyle.COL_L2,
            EGTStyle.COL_N, null, EGTStyle.COL_L3, EGTStyle.COL_PE_G};
        Color chosenInk = new Color("#e44839");

        int inkIndex() {
            if (this instanceof EGTLeitungElm) return 0;
            int index = (flags & INK_MASK) >> INK_SHIFT;
            return index < INK.length ? index : 0;
        }

        void dumpXml(Document doc, Element elem) {
            super.dumpXml(doc, elem);
            if (inkIndex() == CUSTOM_INK)
                XMLSerializer.dumpAttr(elem, "ink", chosenInk.getHexValue());
        }

        void undumpXml(XMLDeserializer xml) {
            super.undumpXml(xml);
            String hex = xml.parseStringAttr("ink", "");
            if (hex.matches("#[0-9a-fA-F]{6}")) chosenInk = new Color(hex);
        }

        void copyStyleTo(WireElm other) {
            other.flags = flags;
            other.chosenInk = chosenInk;
        }

        int lineWidth() { return hasFlag(BOLD) ? 6 : busWidth > 1 ? 5 : 3; }

        void wireColor(Graphics g) {
            if (inkIndex() == 0) setVoltageColor(g, volts[0]);
            else g.setColor(inkIndex() == CUSTOM_INK ? chosenInk : INK[inkIndex()]);
        }

        void drawSection(Graphics g, Point a, Point b) {
            boolean dark = inkIndex() == 2 || (inkIndex() == CUSTOM_INK &&
                chosenInk.getRed() + chosenInk.getGreen() + chosenInk.getBlue() < 100);
            if (inkIndex() != 0 && (needsHighlight() || dark)) {
                g.setColor(needsHighlight() ? Color.cyan : Color.gray);
                drawThickLine(g, a, b, lineWidth() + 2);
            }
            wireColor(g);
            drawThickLine(g, a, b, lineWidth());
            if (inkIndex() == PE_INK) {
                g.setColor(EGTStyle.COL_PE_Y);
                g.setLineDash(7, 7);
                drawThickLine(g, a, b, lineWidth());
                g.setLineDash(0, 0);
            }
        }

        int busWidth = 1;
	double[] currents;

	public WireElm(int xx, int yy) { super(xx, yy); }
	public WireElm(int xa, int ya, int xb, int yb, int f,
		       StringTokenizer st) {
	    super(xa, ya, xb, yb, f);
	}
	static final int FLAG_SHOWCURRENT = 1;
	static final int FLAG_SHOWVOLTAGE = 2;
	static final int FLAG_SHOW_BUS_VALUE = 4;
	static final int FLAG_SHOW_BUS_VALUE_HEX = 8;

	int getPostCount() { return busWidth * 2; }
	int getBusWidth() { return busWidth; }

	Point getPost(int n) {
	    if (busWidth == 1)
		return (n == 0) ? point1 : point2;
	    if (n < busWidth)
		return new Point(point1.x, point1.y, n);
	    return new Point(point2.x, point2.y, n - busWidth);
	}

	int getPostWidth(int n) { return busWidth; }

	boolean getConnection(int n1, int n2) {
	    if (busWidth == 1)
		return true;
	    // only connect matching bits: post n1 connects to n1 +/- busWidth
	    return Math.abs(n1 - n2) == busWidth;
	}

	Point getConnectedPost() {
	    return point2;
	}

	Point getConnectedPost(int n) {
	    if (busWidth == 1)
		return (n == 0) ? point2 : point1;
	    if (n < busWidth)
		return new Point(point2.x, point2.y, n);
	    return new Point(point1.x, point1.y, n - busWidth);
	}

	int getBusValue() {
	    int value = 0;
	    for (int i = 0; i < busWidth; i++)
		if (volts[i] > 2.5)
		    value |= 1 << i;
	    return value;
	}

	void draw(Graphics g) {
	    if (currents != null) {
		current = 0;
		for (int i = 0; i < currents.length; i++)
		    current += currents[i];
	    }
	    drawSection(g, point1, point2);
	    doDots(g);
	    setBbox(point1, point2, 3);
	    String s = "";
	    if (busWidth > 1 && (mustShowBusValue() || mustShowBusValueHex())) {
		int value = getBusValue();
		if (mustShowBusValue())
		    s = ""+value;
		if (mustShowBusValueHex())
		    s = (s.length() > 0 ? s + " " : "") + "0x" + Integer.toHexString(value).toUpperCase();
	    } else if (busWidth == 1) {
		if (mustShowCurrent())
		    s = getShortUnitText(Math.abs(getCurrent()), "A");
		if (mustShowVoltage())
		    s = (s.length() > 0 ? s + " " : "") + getShortUnitText(volts[0], "V");
	    }
	    drawValues(g, s, 4);
	    drawPosts(g);
	}
	void stamp() {
//	    sim.stampVoltageSource(nodes[0], nodes[1], voltSource, 0);
	}
	boolean mustShowCurrent() {
	    return (flags & FLAG_SHOWCURRENT) != 0;
	}
	boolean mustShowVoltage() {
	    return (flags & FLAG_SHOWVOLTAGE) != 0;
	}
	boolean mustShowBusValue() {
	    return (flags & FLAG_SHOW_BUS_VALUE) != 0;
	}
	boolean mustShowBusValueHex() {
	    return (flags & FLAG_SHOW_BUS_VALUE_HEX) != 0;
	}
//	int getVoltageSourceCount() { return 1; }
	void getInfo(String arr[]) {
	    arr[0] = (busWidth > 1) ? "bus wire (" + busWidth + ")" : "wire";
	    if (busWidth > 1) {
		int value = getBusValue();
		arr[1] = "value = " + value;
		arr[2] = "hex = 0x" + Integer.toHexString(value).toUpperCase();
	    } else {
		arr[1] = "I = " + getCurrentDText(getCurrent());
		arr[2] = "V = " + getVoltageText(volts[0]);
	    }
	}
	int getDumpType() { return 'w'; }
	double getPower() { return 0; }
	double getVoltageDiff() { return volts[0]; }
	boolean isWireEquivalent() { return true; }
	boolean isRemovableWire() { return true; }

	void setWireCurrent(int bit, double c) {
	    if (currents != null)
		currents[bit] = c;
	    else
		current = c;
	}

	double getCurrentIntoNode(int n) {
	    if (currents != null) {
		if (n < busWidth)
		    return -currents[n];
		return currents[n - busWidth];
	    }
	    if (n == 0)
		return -current;
	    return current;
	}
	public EditInfo getEditInfo(int n) {
	    if (n == 0) {
		EditInfo ei = new EditInfo("", 0, -1, -1);
		ei.checkbox = new Checkbox("Show Current", mustShowCurrent());
		return ei;
	    }
	    if (n == 1) {
		EditInfo ei = new EditInfo("", 0, -1, -1);
		ei.checkbox = new Checkbox("Show Voltage", mustShowVoltage());
		return ei;
	    }
	    if (n == 2) {
		EditInfo ei = new EditInfo("", 0, -1, -1);
		ei.checkbox = new Checkbox("Show Bus Value", mustShowBusValue());
		return ei;
	    }
	    if (n == 3) {
		EditInfo ei = new EditInfo("", 0, -1, -1);
		ei.checkbox = new Checkbox("Show Bus Value (Hex)", mustShowBusValueHex());
		return ei;
	    }
	    return null;
	}
	public void setEditValue(int n, EditInfo ei) {
	    if (n == 0) {
		if (ei.checkbox.getState())
		    flags |= FLAG_SHOWCURRENT;
		else
		    flags &= ~FLAG_SHOWCURRENT;
	    }
	    if (n == 1) {
		if (ei.checkbox.getState())
		    flags |= FLAG_SHOWVOLTAGE;
		else
		    flags &= ~FLAG_SHOWVOLTAGE;
	    }
	    if (n == 2)
		flags = ei.changeFlag(flags, FLAG_SHOW_BUS_VALUE);
	    if (n == 3)
		flags = ei.changeFlag(flags, FLAG_SHOW_BUS_VALUE_HEX);
	}
        int getShortcut() { return 'w'; }

	static boolean pointOnWireInteriorForPoints(int px, int py, ArrayList<Point> pts) {
	    for (int i = 0; i < pts.size() - 1; i++) {
		Point a = pts.get(i);
		Point b = pts.get(i + 1);
		if (pointOnSegmentInterior(a.x, a.y, b.x, b.y, px, py)) return true;
	    }
	    return false;
	}

	boolean pointOnWireInterior(int px, int py) {
	    ArrayList<Point> pts = new ArrayList<Point>();
	    pts.add(new Point(x, y));
	    pts.add(new Point(x2, y2));
	    return pointOnWireInteriorForPoints(px, py, pts);
	}

        static void connectStraightWireJunctions(Vector<CircuitElm> elements) {
            ArrayList<WireElm> wires = new ArrayList<WireElm>();
            HashSet<Point> seen = new HashSet<Point>();
            HashSet<Point> joined = new HashSet<Point>();
            for (CircuitElm element : elements) {
                if (element.getClass() == WireElm.class && ((WireElm) element).getBusWidth() == 1)
                    wires.add((WireElm) element);
                for (int i = 0; i < element.getPostCount(); i++) {
                    Point post = element.getPost(i);
                    if (post != null && !seen.add(post))
                        joined.add(post);
                }
            }
            // A post already joined to another element may pass over an unrelated wire.
            for (int i = 0; i < wires.size(); i++) {
                WireElm branch = wires.get(i);
                if (seen.contains(branch.point1) && !joined.contains(branch.point1))
                    connectWireEnd(elements, wires, branch.x, branch.y, branch.x2, branch.y2);
                if (seen.contains(branch.point2) && !joined.contains(branch.point2))
                    connectWireEnd(elements, wires, branch.x2, branch.y2, branch.x, branch.y);
            }
        }

        private static void connectWireEnd(Vector<CircuitElm> elements, ArrayList<WireElm> wires,
                int x, int y, int otherX, int otherY) {
            int count = wires.size();
            for (int i = 0; i < count; i++) {
                WireElm trunk = wires.get(i);
                long cross = (long) (trunk.x2 - trunk.x) * (otherY - y)
                        - (long) (trunk.y2 - trunk.y) * (otherX - x);
                if (cross == 0 || !pointOnSegmentInterior(trunk.x, trunk.y, trunk.x2, trunk.y2, x, y))
                    continue;
                WireElm tail = new WireElm(x, y, trunk.x2, trunk.y2, trunk.flags, null);
                trunk.copyStyleTo(tail);
                tail.setPoints();
                trunk.x2 = x;
                trunk.y2 = y;
                trunk.setPoints();
                wires.add(tail);
                elements.add(tail);
            }
        }

	WireElm split(int px, int py) {
	    WireElm newWire = new WireElm(px, py);
	    copyStyleTo(newWire);
	    newWire.drag(x2, y2);
	    drag(px, py);
	    return newWire;
	}

	int getMouseDistance(int gx, int gy) {
	    int thresh = 10;
	    int d2 = lineDistanceSq(x, y, x2, y2, gx, gy);
	    if (d2 <= thresh*thresh)
		return d2;
	    return -1;
	}

    }
