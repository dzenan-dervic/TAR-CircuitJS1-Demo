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

import java.util.HashMap;
import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.event.dom.client.MouseDownEvent;
import com.google.gwt.event.dom.client.MouseDownHandler;
import com.google.gwt.event.dom.client.MouseEvent;
import com.google.gwt.event.dom.client.MouseMoveEvent;
import com.google.gwt.event.dom.client.MouseMoveHandler;
import com.google.gwt.event.dom.client.MouseUpHandler;
import com.google.gwt.event.dom.client.MouseUpEvent;
import com.google.gwt.event.dom.client.MouseOutEvent;
import com.google.gwt.event.dom.client.MouseOutHandler;
import com.google.gwt.event.dom.client.ContextMenuEvent;
import com.google.gwt.event.dom.client.ContextMenuHandler;
import com.google.gwt.event.dom.client.MouseWheelEvent;
import com.google.gwt.event.dom.client.MouseWheelHandler;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.DoubleClickHandler;
import com.google.gwt.event.dom.client.DoubleClickEvent;
import com.google.gwt.dom.client.CanvasElement;
import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.dom.client.Style;
import com.google.gwt.event.logical.shared.CloseEvent;
import com.google.gwt.event.logical.shared.CloseHandler;
import com.google.gwt.user.client.ui.PopupPanel;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;

public class MouseManager implements MouseDownHandler, MouseMoveHandler, MouseUpHandler,
 ClickHandler, DoubleClickHandler, ContextMenuHandler,
 MouseOutHandler, MouseWheelHandler {

    CirSim sim;
    UIManager ui;

    // mode constants
    public static final int MODE_ADD_ELM = 0;
    public static final int MODE_DRAG_ALL = 1;
    public static final int MODE_DRAG_ROW = 2;
    public static final int MODE_DRAG_COLUMN = 3;
    public static final int MODE_DRAG_SELECTED = 4;
    public static final int MODE_DRAG_POST = 5;
    public static final int MODE_SELECT = 6;
    public static final int MODE_DRAG_SPLITTER = 7;
    public static final int MODE_DRAG_REROUTE = 8;

    public static final int POSTGRABSQ = 25;
    public static final int MINPOSTGRABSIZE = 256;

    // fields
    public boolean mouseWasOverSplitter = false;
    public int mouseMode = MODE_SELECT;
    public int tempMouseMode = MODE_SELECT;
    boolean controlPanHeld, controlPanDragging;
    private String controlPanCursor = "";
    CircuitElm workbenchDraggedSymbol;
    RoutedWireElm workbenchDraggedWire;
    ArrayList<Point> workbenchOriginalRoute;
    int workbenchRouteIndex;
    boolean workbenchDraggingBend;
    RoutedWireElm workbenchHoveredWire;
    RoutedWireElm workbenchDetachedWire;
    String workbenchWireStart;
    String workbenchPendingTerminal;
    Point workbenchStartPoint;
    public int dragGridX, dragGridY, dragScreenX, dragScreenY, initDragGridX, initDragGridY;
    private boolean touchMouseDown;
    private boolean touchWirePending;
    private int pressX, pressY;
    private boolean passedDragThreshold;
    public long zoomTime;
    public int mouseCursorX = -1;
    public int mouseCursorY = -1;
    public Rectangle selectedArea;
    public boolean dragging;
    public double wheelSensitivity = 1;
    public CircuitElm dragElm, menuElm;
    private CircuitElm mouseElm = null;
    public boolean didSwitch = false;
    public int mousePost = -1;
    public CircuitNode highlightedNode = null;
    public boolean netHighlightKeyHeld = false;
    public HashMap<CircuitElm, String> scopePlotRoles = new HashMap<CircuitElm, String>();
    public int draggingPost;
    public SwitchElm heldSwitchElm;
    public EGTFupEingangElm heldFupEingang;
    private boolean mouseDragging;
    public int menuClientX, menuClientY;
    public int menuX, menuY;
    // elements grabbed at mouse-down for DragRow/DragColumn (element + which endpoint)
    ArrayList<CircuitElm> dragRowColElms;
    ArrayList<Integer> dragRowColPosts;

    MouseManager(CirSim sim, UIManager ui) {
	this.sim = sim;
	this.ui = ui;
    }

    void register(Canvas cv) {
	cv.addMouseDownHandler(this);
	cv.addMouseMoveHandler(this);
	cv.addMouseOutHandler(this);
	cv.addMouseUpHandler(this);
	cv.addClickHandler(this);
	cv.addDoubleClickHandler(this);
	doTouchHandlers(this, cv.getCanvasElement());
	cv.addDomHandler(this, ContextMenuEvent.getType());
	cv.addMouseWheelHandler(this);
	registerControlPanBlur();
	registerTrackpad(cv.getCanvasElement());
	registerOutsideRelease(cv.getCanvasElement());
    }

    private native void registerTrackpad(CanvasElement canvas) /*-{
	var mouse = this;
	var ui = this.@com.lushprojects.circuitjs1.client.MouseManager::ui;
	var scale = 0;
	var touching = false;
	var lastPan = -Infinity;
	function mode() {
	    return ui.@com.lushprojects.circuitjs1.client.UIManager::trackpadMode;
	}
	function zoom(factor, event) {
	    var x = typeof event.offsetX === "number" ? event.offsetX : canvas.clientWidth / 2;
	    var y = typeof event.offsetY === "number" ? event.offsetY : canvas.clientHeight / 2;
	    mouse.@com.lushprojects.circuitjs1.client.MouseManager::zoomTrackpad(DDD)(factor, x, y);
	}
	// Nicht direkt am Canvas anmelden: Chrome ruft dort sonst GWTs onmousewheel nicht mehr auf
	// und das Mausrad zoomt nicht.
	canvas.ownerDocument.addEventListener("wheel", $entry(function(event) {
	    if (event.target !== canvas) return;
	    var setting = mode();
	    if (setting === "off") return;
	    var gesture = event.deltaX !== 0 || (event.deltaMode === 0 && !Number.isInteger(event.deltaY));
	    if (gesture) lastPan = event.timeStamp;
	    if (setting === "auto" && !event.ctrlKey && !scale && event.timeStamp - lastPan > 160) return;
	    event.preventDefault();
	    event.stopImmediatePropagation();
	    if (scale) return;
	    var units = event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? canvas.clientHeight : 1;
	    if (event.ctrlKey)
		zoom(Math.exp(-event.deltaY * units / 160), event);
	    else
		mouse.@com.lushprojects.circuitjs1.client.MouseManager::panTrackpad(DD)(event.deltaX * units, event.deltaY * units);
	}), {capture: true, passive: false});
	["touchstart", "touchend", "touchcancel"].forEach(function(type) {
	    canvas.addEventListener(type, function(event) { touching = event.touches.length > 0; }, true);
	});
	canvas.addEventListener("gesturestart", function(event) {
	    if (mode() === "off" || touching) return;
	    event.preventDefault();
	    scale = 1;
	});
	canvas.addEventListener("gesturechange", $entry(function(event) {
	    if (mode() === "off" || !scale || touching || !(event.scale > 0)) return;
	    event.preventDefault();
	    zoom(event.scale / scale, event);
	    scale = event.scale;
	}));
	canvas.addEventListener("gestureend", function() { scale = 0; });
	$wnd.addEventListener("blur", function() { scale = 0; });
	$wnd.addEventListener("storage", $entry(function(event) {
	    if (event.key === "trackpadMode" || event.key === null)
		ui.@com.lushprojects.circuitjs1.client.UIManager::setTrackpadMode(Ljava/lang/String;)(event.newValue);
	}));
    }-*/;

    private void panTrackpad(double x, double y) {
	if (sim.dialogIsShowing() || mouseDragging) return;
	sim.transform[4] -= x;
	sim.transform[5] -= y;
	sim.repaint();
    }

    private void zoomTrackpad(double factor, double x, double y) {
	if (sim.dialogIsShowing() || mouseDragging) return;
	double scale = Math.max(.2, Math.min(2.5, sim.transform[0] * factor));
	if (scale == sim.transform[0]) return;
	setCircuitScale(scale, x, y);
	sim.repaint();
    }

    private native void registerOutsideRelease(CanvasElement canvas) /*-{
	var mouse = this;
	$wnd.addEventListener("mouseup", $entry(function(event) {
	    if (event.target !== canvas)
		mouse.@com.lushprojects.circuitjs1.client.MouseManager::cancelMouseDrag()();
	}), true);
    }-*/;

    private void cancelMouseDrag() {
	if (!mouseDragging || touchMouseDown) return;
	resetControlPan();
	cancelTouchGesture();
    }

    private static native boolean hasPressedButton(NativeEvent event) /*-{
	return typeof event.buttons !== "number" || event.buttons !== 0;
    }-*/;

    private native void registerControlPanBlur() /*-{
	var mouse = this;
	$wnd.addEventListener("blur", $entry(function() {
	    mouse.@com.lushprojects.circuitjs1.client.MouseManager::resetControlPan()();
	}));
	if ($wnd.parent !== $wnd) {
	    try {
		var parent = $wnd.parent;
		var syncModifiers = $entry(function(event) {
		    mouse.@com.lushprojects.circuitjs1.client.MouseManager::updateControlPan(Lcom/google/gwt/dom/client/NativeEvent;)(event);
		});
		parent.addEventListener("keydown", syncModifiers, true);
		parent.addEventListener("keyup", syncModifiers, true);
		$wnd.addEventListener("pagehide", function(event) {
		    if (event.persisted) return;
		    parent.removeEventListener("keydown", syncModifiers, true);
		    parent.removeEventListener("keyup", syncModifiers, true);
		});
	    } catch (ignored) {
		// A cross-origin embed receives modifiers through its own input events.
	    }
	}
    }-*/;

    void updateControlPan(NativeEvent e) {
	controlPanHeld = e.getCtrlKey() && !e.getShiftKey() && !e.getAltKey() && !e.getMetaKey();
	paintControlPanCursor();
    }

    private void paintControlPanCursor() {
	String cursor = controlPanDragging ? "grabbing" : controlPanHeld ? "grab" : "";
	if (cursor.equals(controlPanCursor)) return;
	controlPanCursor = cursor;
	if (!cursor.isEmpty())
	    ui.cv.getElement().getStyle().setProperty("cursor", cursor);
	else
	    ui.cv.getElement().getStyle().clearProperty("cursor");
    }

    private void resetControlPan() {
	if (controlPanDragging) {
	    mouseDragging = false;
	    dragging = false;
	    tempMouseMode = mouseMode;
	}
	controlPanHeld = controlPanDragging = false;
	paintControlPanCursor();
    }

    native static void doTouchHandlers(MouseManager mm, CanvasElement cv) /*-{
	cv.style.touchAction = "none";
	var single = null;
	var lastTap = null;
	var timer;
	var pinching = false;
	var span = 0;

	function dispatch(type, clientX, clientY) {
	    cv.dispatchEvent(new MouseEvent(type, {clientX: clientX, clientY: clientY, detail: -1}));
	}

	function pinch(touches, beginning) {
	    var a = touches[0], b = touches[1];
	    var rect = cv.getBoundingClientRect();
	    var x = (a.clientX + b.clientX) / 2 - rect.left;
	    var y = (a.clientY + b.clientY) / 2 - rect.top;
	    var nextSpan = Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY);
	    if (beginning)
		mm.@com.lushprojects.circuitjs1.client.MouseManager::twoFingerTouch(II)(x, y);
	    else
		mm.@com.lushprojects.circuitjs1.client.MouseManager::moveTwoFingerTouch(IID)(x, y, span > 0 && nextSpan > 0 ? nextSpan / span : 1);
	    span = nextSpan;
	}

	cv.addEventListener("touchstart", $entry(function (e) {
	    e.preventDefault();
	    clearTimeout(timer);
	    if (e.touches.length > 1) {
		single = lastTap = null;
		pinching = true;
		pinch(e.touches, true);
		return;
	    }
	    if (pinching) return;
	    var touch = e.touches[0];
	    var pending = mm.@com.lushprojects.circuitjs1.client.MouseManager::touchWirePending;
	    var context = mm.@com.lushprojects.circuitjs1.client.MouseManager::allowsTouchContext()();
	    var doubleTap = context && !mm.@com.lushprojects.circuitjs1.client.MouseManager::workbenchPendingTerminal
		&& lastTap && e.timeStamp - lastTap.time < 300
		&& Math.hypot(touch.clientX - lastTap.x, touch.clientY - lastTap.y) < 20;
	    single = {x: touch.clientX, y: touch.clientY, moved: false, context: context, pending: pending};
	    if (doubleTap) {
		dispatch("dblclick", single.x, single.y);
		lastTap = null;
		single = null;
		return;
	    }
	    if (!pending) dispatch("mousedown", single.x, single.y);
	    if (context) timer = setTimeout($entry(function () {
		lastTap = null;
		mm.@com.lushprojects.circuitjs1.client.MouseManager::longPress()();
	    }), 500);
	}), {passive: false});

	cv.addEventListener("touchmove", $entry(function (e) {
	    e.preventDefault();
	    clearTimeout(timer);
	    if (pinching) {
		if (e.touches.length > 1) pinch(e.touches, false);
		return;
	    }
	    if (!single || !e.touches.length) return;
	    var touch = e.touches[0];
	    single.moved = single.moved || Math.hypot(touch.clientX - single.x, touch.clientY - single.y) > 5;
	    if (!single.moved && !single.pending) return;
	    dispatch("mousemove", touch.clientX, touch.clientY);
	}), {passive: false});

	cv.addEventListener("touchend", $entry(function (e) {
	    e.preventDefault();
	    clearTimeout(timer);
	    if (pinching) {
		if (!e.touches.length) {
		    pinching = false;
		    mm.@com.lushprojects.circuitjs1.client.MouseManager::cancelTouchGesture()();
		}
		return;
	    }
	    if (!single || !e.changedTouches.length) return;
	    var touch = e.changedTouches[0];
	    if (!single.moved && !single.pending &&
		mm.@com.lushprojects.circuitjs1.client.MouseManager::beginTouchWire()()) {
		single = lastTap = null;
		return;
	    }
	    if (!single.moved && !single.pending)
		mm.@com.lushprojects.circuitjs1.client.MouseManager::prepareTouchPlacement()();
	    if ((single.moved || single.pending) && mm.@com.lushprojects.circuitjs1.client.MouseManager::dragElm)
		dispatch("mousemove", touch.clientX, touch.clientY);
	    dispatch("mouseup", touch.clientX, touch.clientY);
	    lastTap = single.moved || !single.context ? null : {x: touch.clientX, y: touch.clientY, time: e.timeStamp};
	    single = null;
	}), {passive: false});

	cv.addEventListener("touchcancel", $entry(function () {
	    clearTimeout(timer);
	    single = lastTap = null;
	    pinching = false;
	    mm.@com.lushprojects.circuitjs1.client.MouseManager::cancelTouchGesture()();
	}));
    }-*/;

    private static native boolean isTouchMouseEvent(NativeEvent event) /*-{
	return event.detail === -1;
    }-*/;

    boolean allowsTouchContext() {
	return mouseMode == MODE_SELECT && !touchWirePending;
    }

    boolean beginTouchWire() {
	if (!(dragElm instanceof WireElm)) return false;
	touchWirePending = true;
	sim.updateToolbar();
	return true;
    }

    void prepareTouchPlacement() {
	if (dragElm == null || !dragElm.creationFailed()) return;
	int size = 4 * sim.gridSize;
	dragElm.drag(dragElm.x + size, dragElm.y + (dragElm instanceof ChipElm ? size : 0));
    }

    void cancelPendingTouchWire() {
	if (touchWirePending) cancelTouchGesture();
    }

    boolean isTouchWirePending() {
	return touchWirePending;
    }

    private void snapDrawingWire(WireElm wire, int handle, int x, int y) {
	if (!touchMouseDown) {
	    EGTFupOperandElm.snapWireEndpoint(wire, handle, x, y, ui.elmList);
	    return;
	}
	double radius = Math.min(48, 16 / sim.transform[0]);
	double closest = radius * radius;
	Point target = null;
	for (CircuitElm element : ui.elmList) {
	    for (int i = 0; i < element.getPostCount(); i++) {
		Point post = element.getPost(i);
		if (post == null || element.getPostWidth(i) != 1) continue;
		double dx = post.x - x, dy = post.y - y;
		double distance = dx * dx + dy * dy;
		if (distance >= closest) continue;
		closest = distance;
		target = post;
	    }
	}
	if (target != null) {
	    int wireHandle = handle == 1 && wire instanceof EGTLeitungElm ? wire.getPostCount() - 1 : handle;
	    wire.movePoint(wireHandle, target.x - (handle == 0 ? wire.x : wire.x2),
		    target.y - (handle == 0 ? wire.y : wire.y2));
	}
    }

    void longPress() {
	if (workbenchWireStart != null || isWorkbenchDragging() || tempMouseMode == MODE_DRAG_ALL) return;
	doPopupMenu();
    }

    void twoFingerTouch(int x, int y) {
	cancelTouchGesture();
	tempMouseMode = MODE_DRAG_ALL;
	mouseDragging = true;
	dragging = true;
	dragElm = null;
	dragScreenX = x;
	dragScreenY = y;
    }

    void moveTwoFingerTouch(int x, int y, double ratio) {
	double newScale = Math.max(.2, Math.min(2.5, sim.transform[0] * ratio));
	if (newScale != sim.transform[0]) setCircuitScale(newScale, dragScreenX, dragScreenY);
	dragAll(x, y);
	sim.repaint();
    }

    void cancelTouchGesture() {
	boolean hadPendingWire = touchWirePending;
	touchWirePending = false;
	cancelWorkbenchConnection();
	finishWorkbenchDrag();
	if (heldSwitchElm != null) {
	    heldSwitchElm.mouseUp();
	    heldSwitchElm = null;
	    sim.needAnalyze();
	}
	if (heldFupEingang != null) {
	    heldFupEingang.clickUp();
	    heldFupEingang = null;
	    sim.needAnalyze();
	}
	if (dragElm != null) {
	    dragElm.delete();
	    dragElm = null;
	}
	Scope.dragStartTime = -1;
	selectedArea = null;
	draggingPost = -1;
	tempMouseMode = mouseMode;
	mouseDragging = dragging = false;
	if (hadPendingWire) sim.updateToolbar();
	sim.repaint();
    }

    int snapGrid(int x) {
	return (x+sim.gridRound) & sim.gridMask;
    }

    boolean doSwitch(int x, int y) {
	if (mouseElm instanceof EGTMiniSpsElm) {
	    if (((EGTMiniSpsElm) mouseElm).toggleAt(x, y)) {
		sim.needAnalyze();
		return true;
	    }
	    return false;
	}
	if (mouseElm instanceof EGTBewegungsmelderElm) {
	    if (((EGTBewegungsmelderElm) mouseElm).triggerAt(x, y)) {
		sim.needAnalyze();
		return true;
	    }
	    return false;
	}
	if (mouseElm instanceof EGTSchwimmerschalterElm) {
	    if (tempMouseMode == MODE_ADD_ELM)
		return false;
	    ((EGTSchwimmerschalterElm) mouseElm).toggle();
	    sim.needAnalyze();
	    return true;
	}
	if (mouseElm instanceof EGTFupEingangElm) {
	    EGTFupEingangElm ie = (EGTFupEingangElm) mouseElm;
	    if (!ie.hitBody(x, y))
		return false;
	    ie.clickDown();
	    if (ie.momentary)
		heldFupEingang = ie;
	    sim.needAnalyze();
	    return true;
	}
	if (mouseElm == null || !(mouseElm instanceof SwitchElm))
	    return false;
	SwitchElm se = (SwitchElm) mouseElm;
	if (!se.getSwitchRect().contains(x, y))
	    return false;
	se.toggleAt(x, y);
	if (se.momentary)
	    heldSwitchElm = se;
	if (!(se instanceof LogicInputElm))
	    sim.needAnalyze();
	return true;
    }

    public void mouseDragged(MouseMoveEvent e) {
    	// ignore right mouse button with no modifiers (needed on PC)
    	if (e.getNativeButton()==NativeEvent.BUTTON_RIGHT) {
    		if (!(e.isMetaKeyDown() ||
    				e.isShiftKeyDown() ||
    				e.isControlKeyDown() ||
    				e.isAltKeyDown()))
    			return;
    	}

    	if (tempMouseMode==MODE_DRAG_SPLITTER) {
    		dragSplitter(e.getX(), e.getY());
    		return;
    	}
    	int gx = inverseTransformX(e.getX());
    	int gy = inverseTransformY(e.getY());
    	if (!sim.circuitArea.contains(e.getX(), e.getY())) {
    	    sim.repaint();
    	    return;
    	}
    	boolean changed = false;
        if (dragElm != null) {
            dragElm.drag(gx, gy);
            if (dragElm instanceof WireElm)
                snapDrawingWire((WireElm) dragElm, 1, gx, gy);
        }
    	boolean success = true;
    	switch (tempMouseMode) {
    	case MODE_DRAG_ALL:
    		dragAll(e.getX(), e.getY());
    		break;
    	case MODE_DRAG_ROW:
    		dragRow(snapGrid(gx), snapGrid(gy));
    		changed = true;
    		break;
    	case MODE_DRAG_COLUMN:
		dragColumn(snapGrid(gx), snapGrid(gy));
    		changed = true;
    		break;
    	case MODE_DRAG_POST:
    		if (mouseElm != null) {
		    dragPost(snapGrid(gx), snapGrid(gy), e.isShiftKeyDown() && !e.isControlKeyDown());
    		    changed = true;
    		}
    		break;
    	case MODE_SELECT:
    		if (mouseElm == null)
    		    selectArea(gx, gy, e.isShiftKeyDown());
    		else if (!ui.isReadOnly()) {
    		    if (mouseElm instanceof RoutedWireElm) {
    			tempMouseMode = MODE_DRAG_REROUTE;
    			((RoutedWireElm) mouseElm).rerouteVia(snapGrid(gx), snapGrid(gy));
    			changed = true;
    		    } else if (mouseElm instanceof EGTLeitungElm
    			    && ((EGTLeitungElm) mouseElm).allowsKnickDrag()) {
    			tempMouseMode = MODE_DRAG_REROUTE;
    			((EGTLeitungElm) mouseElm).rerouteVia(snapGrid(gx), snapGrid(gy));
    			changed = true;
    		    } else {
    			tempMouseMode = MODE_DRAG_SELECTED;
    			changed = success = dragSelected(gx, gy);
    		    }
    		}
    		break;
    	case MODE_DRAG_SELECTED:
    		changed = success = dragSelected(gx, gy);
    		break;
    	case MODE_DRAG_REROUTE:
    		if (mouseElm instanceof RoutedWireElm) {
    		    ((RoutedWireElm) mouseElm).rerouteVia(snapGrid(gx), snapGrid(gy));
    		    changed = true;
    		} else if (mouseElm instanceof EGTLeitungElm
    			    && ((EGTLeitungElm) mouseElm).allowsKnickDrag()) {
    		    ((EGTLeitungElm) mouseElm).rerouteVia(snapGrid(gx), snapGrid(gy));
    		    changed = true;
    		}
    		break;

    	}
    	dragging = true;
    	if (success) {
    	    dragScreenX = e.getX();
    	    dragScreenY = e.getY();
    //	    console("setting dragGridx in mousedragged");
    	    dragGridX = inverseTransformX(dragScreenX);
    	    dragGridY = inverseTransformY(dragScreenY);
    	    if (!(tempMouseMode == MODE_DRAG_SELECTED && onlyGraphicsElmsSelected())) {
    		dragGridX = snapGrid(dragGridX);
    		dragGridY = snapGrid(dragGridY);
    	    }
   	}
    	if (changed)
    	    sim.undoManager.writeRecoveryToStorage();
    	sim.repaint();
    }

    void dragSplitter(int x, int y) {
    	double h = (double) ui.canvasHeight;
    	if (h<1)
    		h=1;
    	sim.scopeManager.scopeHeightFraction=1.0-(((double)y)/h);
    	if (sim.scopeManager.scopeHeightFraction<0.1)
    		sim.scopeManager.scopeHeightFraction=0.1;
    	if (sim.scopeManager.scopeHeightFraction>0.9)
    		sim.scopeManager.scopeHeightFraction=0.9;
    	ui.setCircuitArea();
    	sim.repaint();
    }

    void dragAll(int x, int y) {
    	int dx = x-dragScreenX;
    	int dy = y-dragScreenY;
    	if (dx == 0 && dy == 0)
    		return;
    	sim.transform[4] += dx;
    	sim.transform[5] += dy;
    	dragScreenX = x;
    	dragScreenY = y;
    }

    void dragRow(int x, int y) {
    	int dy = y-dragGridY;
    	if (dy == 0)
    		return;
    	for (int i = 0; i < dragRowColElms.size(); i++)
    	    dragRowColElms.get(i).movePoint(dragRowColPosts.get(i), 0, dy);
    	removeZeroLengthElements();
    }

    void dragColumn(int x, int y) {
    	int dx = x-dragGridX;
    	if (dx == 0)
    		return;
    	for (int i = 0; i < dragRowColElms.size(); i++)
    	    dragRowColElms.get(i).movePoint(dragRowColPosts.get(i), dx, 0);
    	removeZeroLengthElements();
    }

    boolean onlyGraphicsElmsSelected() {
	if (mouseElm!=null && !(mouseElm instanceof GraphicElm))
	    return false;
    	for (CircuitElm ce : ui.elmList) {
    	    if ( ce.isSelected() && !(ce instanceof GraphicElm) )
    		return false;
    	}
    	return true;
    }

    boolean dragSelected(int x, int y) {
    	boolean me = false;
    	int i;
    	if (mouseElm != null && !mouseElm.isSelected())
    	    mouseElm.setSelected(me = true);

    	if (! onlyGraphicsElmsSelected()) {
    //	    console("Snapping x and y");
    	    x = snapGrid(x);
    	    y = snapGrid(y);
    	}

    	int dx = x-dragGridX;
  //  	console("dx="+dx+"dragGridx="+dragGridX);
    	int dy = y-dragGridY;
    	if (dx == 0 && dy == 0) {
    	    // don't leave mouseElm selected if we selected it above
    	    if (me)
    		mouseElm.setSelected(false);
    	    return false;
    	}
    	boolean allowed = true;

    	// check if moves are allowed
    	for (CircuitElm ce : ui.elmList) {
    	    if (ce.isSelected() && !ce.allowMove(dx, dy))
    		allowed = false;
    	    if (!allowed)
    		break;
    	}

    	if (allowed) {
    	    for (CircuitElm ce : ui.elmList) {
    		if (ce.isSelected())
    		    ce.move(dx, dy);
    	    }
    	    // move connected routed wires' shared posts
    	    if (sim.sim.routedWireMap != null) {
    		for (CircuitElm ce : ui.elmList) {
    		    if (!ce.isSelected())
    			continue;
    		    ArrayList<SimulationManager.RoutedWireConnection> conns = sim.sim.routedWireMap.get(ce);
    		    if (conns == null)
    			continue;
    		    for (SimulationManager.RoutedWireConnection conn : conns) {
    			if (!conn.wire.isSelected() && conn.wire.getPost(conn.wirePost).z == 0)
    			    conn.wire.movePoint(conn.wirePost, dx, dy);
    		    }
    		}
    	    }
    	    sim.needAnalyze();
    	}

    	// don't leave mouseElm selected if we selected it above
    	if (me)
    		mouseElm.setSelected(false);

    	return allowed;
    }

    void dragPost(int x, int y, boolean all) {
    	if (draggingPost == -1) {
    	    int h = mouseElm.getHandleGrabbedClose(x, y, POSTGRABSQ, 0);
    	    if (h >= 0)
    		draggingPost = h;
    	    else
    		draggingPost =
    				(Graphics.distanceSq(mouseElm.x , mouseElm.y , x, y) >
    				Graphics.distanceSq(mouseElm.x2, mouseElm.y2, x, y)) ? 1 : 0;
    	}
    	int dx = x-dragGridX;
    	int dy = y-dragGridY;
    	if (dx == 0 && dy == 0)
    		return;

	if (mouseElm instanceof BoxElm) {
	    mouseElm.movePoint(draggingPost, dx, dy);
	    return;
	}

    	if (all) {
    	    // go through all elms
    	    int i;
    	    for (i = 0; i != ui.elmList.size(); i++) {
    		CircuitElm e = ui.elmList.get(i);

    		// which post do we move?
    		int p = 0;
    		if (e.x == dragGridX && e.y == dragGridY)
    		    p = 0;
    		else if (e.x2 == dragGridX && e.y2 == dragGridY)
    		    p = 1;
    		else
    		    continue;
    		e.movePoint(p, dx, dy);
    	    }
    	} else {
    	    if (mouseElm instanceof EGTLeitungElm
    		    && ((EGTLeitungElm) mouseElm).allowsKnickDrag()
    		    && draggingPost > 0
    		    && draggingPost < mouseElm.getPostCount() - 1) {
    		((EGTLeitungElm) mouseElm).rerouteVia(x, y);
    	    } else {
    		mouseElm.movePoint(draggingPost, dx, dy);
    		if (sim.sim.routedWireMap != null) {
    		    ArrayList<SimulationManager.RoutedWireConnection> conns =
    			    sim.sim.routedWireMap.get(mouseElm);
    		    if (conns != null) {
    			for (SimulationManager.RoutedWireConnection conn : conns) {
    			    if (conn.elmPost == draggingPost
    				    && conn.wire.getPost(conn.wirePost).z == 0)
    				conn.wire.movePoint(conn.wirePost, dx, dy);
    			}
    		    }
    		}
    	    }
    	}
    	sim.needAnalyze();
    }

    void doFlip() {
	menuElm.flipPosts();
    	sim.needAnalyze();
    }

    void doSplit(CircuitElm ce) {
	if (!(ce instanceof WireElm))
	    return;
	int px = snapGrid(inverseTransformX(menuX));
	int py = snapGrid(inverseTransformY(menuY));
	if (splitWireAt(px, py))
	    sim.needAnalyze();
    }

    // Split any WireElm (including RoutedWireElm) whose interior contains (px, py).
    // Returns true if any wire was split.
    boolean splitWireAt(int px, int py) {
	boolean split = false;
	for (int i = ui.elmList.size() - 1; i >= 0; i--) {
	    CircuitElm ce = ui.elmList.get(i);
	    if (!(ce instanceof WireElm))
		continue;
	    WireElm we = (WireElm) ce;
	    if (!we.pointOnWireInterior(px, py))
		continue;
	    WireElm newWire = we.split(px, py);
	    if (newWire != null) {
		ui.elmList.addElement(newWire);
		split = true;
	    }
	}
	return split;
    }

    // Split the lead stub of any non-wire element whose lead contains (px, py).
    // Moves the element's post to the split point and inserts a wire for the remainder.
    // Returns true if any lead was split.
    boolean splitLeadsAt(int px, int py) {
	boolean split = false;
	for (int i = ui.elmList.size() - 1; i >= 0; i--) {
	    CircuitElm ce = ui.elmList.get(i);
	    if (ce instanceof WireElm)
		continue;
	    int post = ce.getLeadPost(px, py);
	    if (post < 0)
		continue;
	    int ox = (post == 0) ? ce.x : ce.x2;
	    int oy = (post == 0) ? ce.y : ce.y2;
	    ce.movePoint(post, px - ox, py - oy);
	    WireElm w = new WireElm(px, py);
	    w.drag(ox, oy);
	    ui.elmList.addElement(w);
	    split = true;
	}
	return split;
    }

    // Split any wire or element lead whose interior contains (px, py).
    boolean splitAt(int px, int py) {
	boolean a = splitWireAt(px, py);
	boolean b = splitLeadsAt(px, py);
	return a || b;
    }

    void selectArea(int x, int y, boolean add) {
    	int x1 = Math.min(x, initDragGridX);
    	int x2 = Math.max(x, initDragGridX);
    	int y1 = Math.min(y, initDragGridY);
    	int y2 = Math.max(y, initDragGridY);
    	selectedArea = new Rectangle(x1, y1, x2-x1, y2-y1);
    	for (CircuitElm ce : ui.elmList) {
    		ce.selectRect(selectedArea, add);
    	}
	enableDisableMenuItems();
    }

    void enableDisableMenuItems() {
	boolean canFlipX = true;
	boolean canFlipY = true;
	boolean canFlipXY = true;
	int selCount = sim.commands.countSelected();
	for (CircuitElm elm : ui.elmList)
	    if (elm.isSelected() || selCount == 0) {
		if (!elm.canFlipX())
		    canFlipX = false;
		if (!elm.canFlipY())
		    canFlipY = false;
		if (!elm.canFlipXY())
		    canFlipXY = false;
	    }
	sim.menus.cutItem.setEnabled(selCount > 0);
	sim.menus.copyItem.setEnabled(selCount > 0);
	sim.menus.flipXItem.setEnabled(canFlipX);
	sim.menus.flipYItem.setEnabled(canFlipY);
	sim.menus.flipXYItem.setEnabled(canFlipXY);
    }

    void setMouseElm(CircuitElm ce) {
    	if (ce!=mouseElm) {
    		if (mouseElm!=null)
    			mouseElm.setMouseElm(false);
    		if (ce!=null)
    			ce.setMouseElm(true);
    		mouseElm=ce;
    		int i;
    		for (i = 0; i < sim.adjustables.size(); i++)
    		    sim.adjustables.get(i).setMouseElm(ce);
    	}
    	// highlight all elements on the same net when Shift+hovering over a wire
    	if (ce != null && ce.isRemovableWire() && sim.sim.nodeList != null && netHighlightKeyHeld) {
    	    highlightedNode = ce.getNode(0);
    	} else {
    	    highlightedNode = null;
    	}
    }

    public CircuitElm getMouseElm() { return mouseElm; }

    void updateNetHighlight() {
    	CircuitElm ce = mouseElm;
    	if (ce != null && ce.isRemovableWire() && netHighlightKeyHeld) {

    	    // force full analysis if pending so node info is up to date
	    if (sim.sim.needsStamp) {
		try {
		    sim.sim.preStampAndStampCircuit();
		} catch (Exception e) {
		    sim.sim.stop("Exception in stampCircuit()", null);
		}
	    }

    	    if (sim.sim.nodeList != null)
    		highlightedNode = ce.getNode(0);
    	} else {
    	    highlightedNode = null;
    	}
    }

    void removeZeroLengthElements() {
    	boolean changed = false;
    	for (int i = ui.elmList.size()-1; i >= 0; i--) {
    		CircuitElm ce = ui.elmList.get(i);
    		if (ce.x == ce.x2 && ce.y == ce.y2) {
    			ui.elmList.removeElementAt(i);
    			ce.delete();
    			changed = true;
    		}
    	}
    	sim.needAnalyze();
    }

    boolean mouseIsOverSplitter(int x, int y) {
    	boolean isOverSplitter;
    	if (sim.scopeManager.scopeCount == 0)
    	    return false;
    	isOverSplitter =((x>=0) && (x<sim.circuitArea.width) &&
    			(y>=sim.circuitArea.height-5) && (y<sim.circuitArea.height));
    	if (isOverSplitter!=mouseWasOverSplitter){
    		if (isOverSplitter)
    			sim.setCursorStyle("cursorSplitter");
    		else
    			sim.setMouseMode(mouseMode);
    	}
    	mouseWasOverSplitter=isOverSplitter;
    	return isOverSplitter;
    }

    public void onMouseMove(MouseMoveEvent e) {
    	e.preventDefault();
	updateControlPan(e.getNativeEvent());
    	mouseCursorX=e.getX();
    	mouseCursorY=e.getY();
	if (!touchMouseDown && !hasPressedButton(e.getNativeEvent())) cancelMouseDrag();
    	if (mouseDragging) {
	    if (tempMouseMode == MODE_SELECT && !passedDragThreshold) {
		if (Math.hypot(e.getX() - pressX, e.getY() - pressY) < 5) return;
		passedDragThreshold = true;
	    }
		if (workbenchWireStart != null) {
		    sim.repaint();
		    return;
		}
		if (workbenchDraggedWire != null) {
		    if (ui.workbenchLayoutUnlocked && sim.jsInterface.workbench.canDragWire(workbenchDraggedWire)) {
			int x = snapGrid(inverseTransformX(e.getX()));
			int y = snapGrid(inverseTransformY(e.getY()));
			if (x != dragGridX || y != dragGridY) {
			    if (workbenchDraggingBend)
				workbenchDraggedWire.moveBend(workbenchOriginalRoute, workbenchRouteIndex, x - initDragGridX, y - initDragGridY);
			    else
				workbenchDraggedWire.moveSegment(workbenchOriginalRoute, workbenchRouteIndex, x - initDragGridX, y - initDragGridY);
			    dragGridX = x;
			    dragGridY = y;
			    sim.repaint();
			}
		    }
		    return;
		}
		if (workbenchDraggedSymbol != null) {
		    int x = snapGrid(inverseTransformX(e.getX()));
		    int y = snapGrid(inverseTransformY(e.getY()));
		    if (ui.workbenchLayoutUnlocked && sim.jsInterface.workbench.dragSymbol(workbenchDraggedSymbol, x - dragGridX, y - dragGridY)) {
			dragGridX = x;
			dragGridY = y;
			sim.repaint();
		    }
		    return;
		}
		mouseDragged(e);
    		return;
    	}
    	mouseSelect(e);
	if (workbenchPendingTerminal != null) sim.repaint();
	if (ui.workbenchLayoutUnlocked && sim.jsInterface.workbench.canDragWire(mouseElm)) {
	    RoutedWireElm wire = (RoutedWireElm) mouseElm;
	    if (sim.jsInterface.workbench.terminalAt(wire, inverseTransformX(e.getX()), inverseTransformY(e.getY())) < 0)
		workbenchHoveredWire = wire;
	}
    	sim.scopeManager.scopeMenuSelected = -1;
    }

    // convert screen coordinates to grid coordinates by inverting circuit transform
    int inverseTransformX(double x) {
	return (int) ((x-sim.transform[4])/sim.transform[0]);
    }

    int inverseTransformY(double y) {
	return (int) ((y-sim.transform[5])/sim.transform[3]);
    }

    // convert grid coordinates to screen coordinates
    int transformX(double x) {
	return (int) ((x*sim.transform[0]) + sim.transform[4]);
    }

    int transformY(double y) {
	return (int) ((y*sim.transform[3]) + sim.transform[5]);
    }

    // need to break this out into a separate routine to handle selection,
    // since we don't get mouse move events on mobile
    public void mouseSelect(MouseEvent<?> e) {
	mouseSelectAt(e.getX(), e.getY(), e.isShiftKeyDown());
    }

    private void mouseSelectAt(int sx, int sy, boolean shiftHeld) {
    	CircuitElm newMouseElm=null;
	mouseCursorX=sx;
	mouseCursorY=sy;
    	int gx = inverseTransformX(sx);
    	int gy = inverseTransformY(sy);
   // 	console("Settingd draggridx in mouseEvent");
    	dragGridX = snapGrid(gx);
    	dragGridY = snapGrid(gy);
    	dragScreenX = sx;
    	dragScreenY = sy;
    	draggingPost = -1;
    	int i;
    	//	CircuitElm origMouse = mouseElm;

    	mousePost = -1;
    	scopePlotRoles.clear();

    	if (mouseIsOverSplitter(sx, sy)) {
    		setMouseElm(null);
    		return;
    	}

    	if (sim.circuitArea.contains(sx, sy)) {
    	    if (mouseElm!=null && ( mouseElm.getHandleGrabbedClose(gx, gy, POSTGRABSQ, MINPOSTGRABSIZE)>=0)) {
    		newMouseElm=mouseElm;
    	    } else {
    		int bestDist = 100000000;
    		for (CircuitElm ce : ui.elmList) {
		    if (ce.boundingBox.contains(gx, gy)) {
			int dist = ce.getMouseDistance(gx, gy);
			if (dist >= 0 && dist < bestDist) {
			    bestDist = dist;
			    newMouseElm = ce;
			}
		    }
    		} // for
    	    }
    	}
    	sim.scopeManager.scopeSelected = -1;
    	if (newMouseElm == null) {
    	    for (i = 0; i != sim.scopeManager.scopeCount; i++) {
    		Scope s = sim.scopeManager.scopes[i];
    		if (s.rect.contains(sx, sy)) {
    		    newMouseElm=s.getElm();
    		    s.addScopePlotRoles(scopePlotRoles);
    		    sim.scopeManager.scopeSelected = i;
    		}
    	    }
    		//	    // the mouse pointer was not in any of the bounding boxes, but we
    		//	    // might still be close to a post
    		for (CircuitElm ce : ui.elmList) {
    			if (mouseMode==MODE_DRAG_POST ) {
    				if (ce.getHandleGrabbedClose(gx, gy, POSTGRABSQ, 0)> 0)
    				{
    					newMouseElm = ce;
    					break;
    				}
    			}
    			int j;
    			int jn = ce.getPostCount();
    			for (j = 0; j != jn; j++) {
    				Point pt = ce.getPost(j);
    				//   int dist = Graphics.distanceSq(x, y, pt.x, pt.y);
    				if (Graphics.distanceSq(pt.x, pt.y, gx, gy) < 26) {
    					newMouseElm = ce;
    					mousePost = j;
    					break;
    				}
    			}
    		}
    	} else {
    		mousePost = -1;
    		// look for post close to the mouse pointer
    		for (i = 0; i != newMouseElm.getPostCount(); i++) {
    			Point pt = newMouseElm.getPost(i);
    			if (Graphics.distanceSq(pt.x, pt.y, gx, gy) < 26)
    				mousePost = i;
    		}
    	}
    	sim.repaint();
	netHighlightKeyHeld = shiftHeld;
    	setMouseElm(newMouseElm);
    }

    public void onContextMenu(ContextMenuEvent e) {
    	e.preventDefault();
	NativeEvent event = e.getNativeEvent();
	boolean macSecondaryClick = sim.menus.isMac && event.getButton() == NativeEvent.BUTTON_RIGHT;
	if (!macSecondaryClick && (controlPanDragging || (event.getCtrlKey() && !event.getShiftKey())))
	    return;
    	if (!sim.dialogIsShowing()) {
		cancelMouseDrag();
		menuClientX = event.getClientX();
		menuClientY = event.getClientY();
		mouseSelectAt(menuClientX - ui.cv.getAbsoluteLeft() + Document.get().getScrollLeft(),
			menuClientY - ui.cv.getAbsoluteTop() + Document.get().getScrollTop(), event.getShiftKey());
        if (ui.workbenchLayout && mouseElm instanceof EGTWorkbenchPotElm) {
            EGTWorkbenchPotElm pot = (EGTWorkbenchPotElm) mouseElm;
            if (sim.jsInterface.callWorkbenchOpenSettings(pot.workbenchId)) return;
        }
        doPopupMenu();
    	}
    }

    @SuppressWarnings("deprecation")
    // show a context menu popup, clamping to canvas bounds and repositioning submenus
    void showContextPanel(int x, int y) {
	watchSubmenus(true);
	ui.contextPanel.addCloseHandler(new CloseHandler<PopupPanel>() {
	    public void onClose(CloseEvent<PopupPanel> event) {
		watchSubmenus(false);
	    }
	});
	// show at requested position, then measure and clamp
	ui.contextPanel.setPopupPosition(x, y);
	ui.contextPanel.show();
	int w = ui.contextPanel.getOffsetWidth();
	int h = ui.contextPanel.getOffsetHeight();
	int clampedX = Math.max(0, Math.min(x, ui.canvasWidth - w));
	int clampedY = Math.max(0, Math.min(y, ui.canvasHeight - h));
	if (clampedX != x || clampedY != y)
	    ui.contextPanel.setPopupPosition(clampedX, clampedY);
    }

    // watch for GWT submenu popups and reposition them if they extend below the viewport
    native void watchSubmenus(boolean watch) /*-{
	if (watch) {
	    var vh = $wnd.innerHeight;
	    var clamp = function(el) {
		var rect = el.getBoundingClientRect();
		if (rect.bottom > vh) {
		    var newTop = Math.max(0, vh - rect.height);
		    el.style.top = newTop + 'px';
		}
	    };
	    // clamp any submenu popup that appears or changes
	    $wnd.__circuitSubmenuObserver = new MutationObserver(function(mutations) {
		var popups = $doc.querySelectorAll('.gwt-MenuBarPopup');
		for (var i = 0; i < popups.length; i++)
		    clamp(popups[i]);
	    });
	    if ($doc.body) {
	        try {
	            $wnd.__circuitSubmenuObserver.observe($doc.body, {childList: true, subtree: true, attributes: true, attributeFilter: ['style']});
	        } catch (error) {
	            // The embedded GWT document can disappear during a lesson change.
	            $wnd.__circuitSubmenuObserver.disconnect();
	            if (error.name != 'TypeError') throw error;
	        }
	    }
	} else {
	    if ($wnd.__circuitSubmenuObserver) {
		$wnd.__circuitSubmenuObserver.disconnect();
		$wnd.__circuitSubmenuObserver = null;
	    }
	}
    }-*/;

    void doPopupMenu() {
	if (ui.isReadOnly() || sim.dialogIsShowing())
	    return;
    	menuElm = mouseElm;
    	sim.scopeManager.menuScope=-1;
    	sim.scopeManager.menuPlot=-1;
    	if (sim.scopeManager.scopeSelected!=-1) {
    	    	if (sim.scopeManager.scopes[sim.scopeManager.scopeSelected].canMenu()) {
    	    	    sim.scopeManager.menuScope=sim.scopeManager.scopeSelected;
    	    	    sim.scopeManager.menuPlot=sim.scopeManager.scopes[sim.scopeManager.scopeSelected].selectedPlot;
    	    	    sim.scopeManager.scopePopupMenu.doScopePopupChecks(false, sim.scopeManager.canStackScope(sim.scopeManager.scopeSelected), sim.scopeManager.canCombineScope(sim.scopeManager.scopeSelected),
    	    		    sim.scopeManager.canUnstackScope(sim.scopeManager.scopeSelected), sim.scopeManager.scopes[sim.scopeManager.scopeSelected]);
    	    	    ui.contextPanel=new PopupPanel(true);
    	    	    ui.contextPanel.add(sim.scopeManager.scopePopupMenu.getMenuBar());
    	    	    showContextPanel(menuClientX, menuClientY);
    		}
    	} else if (mouseElm != null) {
    	    	if (! (mouseElm instanceof ScopeElm)) {
    	    	    sim.menus.elmScopeMenuItem.setEnabled(mouseElm.canViewInScope());
    	    	    sim.menus.elmFloatScopeMenuItem.setEnabled(mouseElm.canViewInScope());
    	    	    if ((sim.scopeManager.scopeCount + sim.scopeManager.countScopeElms()) <= 1) {
    	    		sim.menus.elmAddScopeMenuItem.setCommand(new MyCommand("elm", "addToScope0"));
    	    		sim.menus.elmAddScopeMenuItem.setSubMenu(null);
    	    	    	sim.menus.elmAddScopeMenuItem.setEnabled(mouseElm.canViewInScope() && (sim.scopeManager.scopeCount + sim.scopeManager.countScopeElms())> 0);
    	    	    }
    	    	    else {
    	    		sim.scopeManager.composeSelectScopeMenu(sim.scopeManager.selectScopeMenuBar);
    	    		sim.menus.elmAddScopeMenuItem.setCommand(null);
    	    		sim.menus.elmAddScopeMenuItem.setSubMenu(sim.scopeManager.selectScopeMenuBar);
    	    	    	sim.menus.elmAddScopeMenuItem.setEnabled(mouseElm.canViewInScope() );
    	    	    }
    	    	    sim.menus.elmEditMenuItem .setEnabled(mouseElm.getEditInfo(0) != null);
    	    	    sim.menus.elmSplitMenuItem.setEnabled(mouseElm instanceof WireElm);
    	    	    sim.menus.elmSliderMenuItem.setEnabled(sliderItemEnabled(mouseElm));
		    boolean canFlipX = mouseElm.canFlipX();
		    boolean canFlipY = mouseElm.canFlipY();
		    boolean canFlipXY = mouseElm.canFlipXY();
		    for (CircuitElm elm : ui.elmList)
			if (elm.isSelected()) {
			    if (!elm.canFlipX())
				canFlipX = false;
			    if (!elm.canFlipY())
				canFlipY = false;
			    if (!elm.canFlipXY())
				canFlipXY = false;
			}
    	    	    sim.menus.elmFlipXMenuItem.setEnabled(canFlipX);
    	    	    sim.menus.elmFlipYMenuItem.setEnabled(canFlipY);
    	    	    sim.menus.elmFlipXYMenuItem.setEnabled(canFlipXY);
    	    	    ui.contextPanel=new PopupPanel(true);
    	    	    ui.contextPanel.add(sim.menus.elmMenuBar);
    	    	    showContextPanel(menuClientX, menuClientY);
    	    	} else {
    	    	    ScopeElm s = (ScopeElm) mouseElm;
    	    	    if (s.elmScope.canMenu()) {
    	    		sim.scopeManager.menuPlot = s.elmScope.selectedPlot;
    	    		sim.scopeManager.scopePopupMenu.doScopePopupChecks(true, false, false, false, s.elmScope);
    			ui.contextPanel=new PopupPanel(true);
    			ui.contextPanel.add(sim.scopeManager.scopePopupMenu.getMenuBar());
    			showContextPanel(menuClientX, menuClientY);
    	    	    }
    	    	}
    	} else {
    		doMainMenuChecks();
    		ui.contextPanel=new PopupPanel(true);
    		ui.contextPanel.add(sim.menus.mainMenuBar);
    		showContextPanel(menuClientX, menuClientY);
    	}
    }

    // check if the user can create sliders for this element
    boolean sliderItemEnabled(CircuitElm elm) {
	int i;

	// prevent confusion
	if (elm instanceof VarRailElm || elm instanceof PotElm)
	    return false;

	for (i = 0; ; i++) {
	    EditInfo ei = elm.getEditInfo(i);
	    if (ei == null)
		return false;
	    if (ei.canCreateAdjustable())
		return true;
	}
    }

//    public void mouseClicked(MouseEvent e) {
    public void onClick(ClickEvent e) {
    	e.preventDefault();
//    	//IES - remove inteaction
////	if ( e.getClickCount() == 2 && !didSwitch )
////	    doEditMenu(e);
//	if (e.getNativeButton() == NativeEvent.BUTTON_LEFT) {
//	    if (mouseMode == MODE_SELECT || mouseMode == MODE_DRAG_SELECTED)
//		clearSelection();
//	}
    	if ((e.getNativeButton() == NativeEvent.BUTTON_MIDDLE))
    		scrollValues(e.getNativeEvent().getClientX(), e.getNativeEvent().getClientY(), 0);
    }

    public void onDoubleClick(DoubleClickEvent e){
    	e.preventDefault();
        if (e.isControlKeyDown() && !e.isShiftKeyDown())
            return;
	mouseSelect(e);
    	if (mouseElm == null)
    	    return;
    	if (mouseElm instanceof CustomCompositeElm) {
    	    ((CustomCompositeElm) mouseElm).onDoubleClick();
    	    return;
    	}
    	if (!(mouseElm instanceof SwitchElm) && !ui.isReadOnly())
    	    sim.commands.doEdit(mouseElm);
    }

//    public void mouseEntered(MouseEvent e) {
//    }

    public void onMouseOut(MouseOutEvent e) {
    	mouseCursorX=-1;
	resetControlPan();
	cancelWorkbenchWiring();
	workbenchHoveredWire = null;
	if (finishWorkbenchDrag()) mouseDragging = false;
    }

    boolean cancelWorkbenchConnection() {
	boolean pending = workbenchPendingTerminal != null;
	workbenchPendingTerminal = null;
	if (pending) sim.repaint();
	return cancelWorkbenchWiring() || pending;
    }

    boolean cancelWorkbenchWiring() {
	if (workbenchWireStart == null) return false;
	workbenchWireStart = null;
	workbenchStartPoint = null;
	workbenchDetachedWire = null;
	mouseDragging = false;
	sim.repaint();
	return true;
    }

    void drawWorkbenchWiring(Graphics g) {
	if (!ui.workbenchLayoutUnlocked || mouseCursorX < 0) return;
	EGTWorkbenchBridge bridge = sim.jsInterface.workbench;
	Point start = workbenchWireStart != null ? workbenchStartPoint : bridge.terminalPoint(workbenchPendingTerminal);
	if (start == null) return;
	int x = inverseTransformX(mouseCursorX), y = inverseTransformY(mouseCursorY);
	Point target = bridge.terminalPoint(bridge.terminalKeyAt(x, y));
	Point cursor = target == null ? new Point(x, y) : target;
	g.setColor(CircuitElm.selectColor);
	CircuitElm.drawThickLine(g, start, cursor, 2);
	g.drawRect(cursor.x - 3, cursor.y - 3, 6, 6);
    }

    boolean isWorkbenchDragging() {
	return workbenchDraggedSymbol != null || workbenchDraggedWire != null;
    }

    private boolean finishWorkbenchDrag() {
	if (workbenchDraggedSymbol != null) {
	    workbenchDraggedSymbol = null;
	    sim.jsInterface.workbench.finishSymbolDrag();
	    return true;
	}
	if (workbenchDraggedWire != null) {
	    RoutedWireElm wire = workbenchDraggedWire;
	    workbenchDraggedWire = null;
	    if (wire.routePoints != workbenchOriginalRoute && sim.jsInterface.workbench.canDragWire(wire))
		sim.jsInterface.workbench.finishWireDrag(wire);
	    else sim.repaint();
	    workbenchOriginalRoute = null;
	    return true;
	}
	return false;
    }

    void clearMouseElm() {
    	sim.scopeManager.scopeSelected = -1;
    	setMouseElm(null);
    	scopePlotRoles.clear();
    }

    public void onMouseDown(MouseDownEvent e) {
//    public void mousePressed(MouseEvent e) {
    	e.preventDefault();
	updateControlPan(e.getNativeEvent());

    	// make sure canvas has focus, not stop button or something else, so all shortcuts work
    	ui.cv.setFocus(true);

	sim.stopElm = null; // if stopped, allow user to select other elements to fix circuit
    	menuX = menuClientX = e.getX();
    	menuY = menuClientY = e.getY();
	touchMouseDown = isTouchMouseEvent(e.getNativeEvent());
	if (!touchMouseDown) cancelPendingTouchWire();
	pressX = e.getX();
	pressY = e.getY();
	passedDragThreshold = false;

    	// maybe someone did copy in another window?  should really do this when
    	// window receives focus
    	sim.commands.enablePaste();

    	if (e.getNativeButton() != NativeEvent.BUTTON_LEFT && e.getNativeButton() != NativeEvent.BUTTON_MIDDLE)
    		return;

    	// set mouseElm in case we are on mobile
    	mouseSelect(e);

    	mouseDragging=true;
    	didSwitch = false;

	if (mouseWasOverSplitter && !controlPanHeld) {
    		tempMouseMode = MODE_DRAG_SPLITTER;
    		return;
    	}
	if (e.getNativeButton() == NativeEvent.BUTTON_LEFT) {
//	    // left mouse
	    tempMouseMode = mouseMode;
	    if (controlPanHeld)
		tempMouseMode = MODE_DRAG_ALL;
	    else if (e.isAltKeyDown() && e.isMetaKeyDown())
		tempMouseMode = MODE_DRAG_COLUMN;
	    else if (e.isAltKeyDown() && e.isShiftKeyDown())
		tempMouseMode = MODE_DRAG_ROW;
	    else if (e.isControlKeyDown() && e.isShiftKeyDown())
		tempMouseMode = MODE_DRAG_POST;
	    else if (e.isShiftKeyDown())
		tempMouseMode = MODE_SELECT;
	    else if (e.isAltKeyDown())
		tempMouseMode = MODE_DRAG_ALL;
	    else if (e.isMetaKeyDown())
		tempMouseMode = MODE_DRAG_POST;
	} else
	    tempMouseMode = MODE_DRAG_ALL;


	if (ui.isReadOnly() && tempMouseMode != MODE_DRAG_ALL)
	    tempMouseMode = MODE_SELECT;

	if (tempMouseMode == MODE_DRAG_ALL) {
	    controlPanDragging = controlPanHeld && e.getNativeButton() == NativeEvent.BUTTON_LEFT;
	    paintControlPanCursor();
	    dragScreenX = e.getX();
	    dragScreenY = e.getY();
	    dragging = true;
	    return;
	}

	if (ui.workbenchLayoutUnlocked && tempMouseMode == MODE_SELECT && e.getNativeButton() == NativeEvent.BUTTON_LEFT
		&& !e.isShiftKeyDown() && !e.isAltKeyDown() && !e.isMetaKeyDown()) {
	    EGTWorkbenchBridge bridge = sim.jsInterface.workbench;
	    int x = inverseTransformX(e.getX()), y = inverseTransformY(e.getY());
	    String terminal = bridge.terminalKeyAt(x, y);
	    if (terminal != null && bridge.canEditWiring()) {
		if (bridge.terminalPoint(workbenchPendingTerminal) == null) workbenchPendingTerminal = null;
		workbenchDetachedWire = workbenchPendingTerminal == null ? bridge.wireAtTerminal(workbenchHoveredWire, x, y) : null;
		workbenchWireStart = workbenchPendingTerminal == null ? terminal : workbenchPendingTerminal;
		Point start = bridge.terminalPoint(workbenchWireStart);
		workbenchStartPoint = new Point(start);
		return;
	    }
	    if (workbenchPendingTerminal != null) {
		cancelWorkbenchConnection();
		return;
	    }
	    if (bridge.canDragSymbol(mouseElm)) {
		workbenchDraggedSymbol = mouseElm;
		return;
	    }
	    if (bridge.canDragWire(mouseElm)) {
		RoutedWireElm wire = (RoutedWireElm) mouseElm;
		int bend = wire.movableBendAt(x, y);
		int index = bend >= 0 ? bend : wire.movableSegmentAt(x, y);
		if (index >= 0) {
		    workbenchDraggedWire = wire;
		    workbenchOriginalRoute = wire.routePoints;
		    workbenchRouteIndex = index;
		    workbenchDraggingBend = bend >= 0;
		    initDragGridX = dragGridX;
		    initDragGridY = dragGridY;
		    return;
		}
	    }
	}

	if (!(sim.dialogIsShowing()) && ((sim.scopeManager.scopeSelected != -1 && sim.scopeManager.scopes[sim.scopeManager.scopeSelected].cursorInSettingsWheel()) ||
		( sim.scopeManager.scopeSelected == -1 && mouseElm instanceof ScopeElm && ((ScopeElm)mouseElm).elmScope.cursorInSettingsWheel()))){
	    if (ui.isReadOnly())
		return;
	    Scope s;
	    if (sim.scopeManager.scopeSelected != -1)
		s=sim.scopeManager.scopes[sim.scopeManager.scopeSelected];
	    else
		s=((ScopeElm)mouseElm).elmScope;
	    s.properties();
	    clearSelection();
	    mouseDragging=false;
	    return;
	}

	// start drag-to-measure if clicking inside a scope
	if (!sim.dialogIsShowing()) {
	    int i;
	    for (i = 0; i != sim.scopeManager.scopeCount; i++)
		sim.scopeManager.scopes[i].mousePressed(e.getX(), e.getY());
	    if (sim.scopeElmArr != null)
		for (i = 0; i != sim.scopeElmArr.length; i++)
		    sim.scopeElmArr[i].elmScope.mousePressed(e.getX(), e.getY());
	}

	int gx = inverseTransformX(e.getX());
	int gy = inverseTransformY(e.getY());
	if (tempMouseMode == MODE_SELECT)
	    ui.junctions.selectNear(gx, gy, 9 / sim.transform[0]);
	if ((!touchMouseDown || tempMouseMode != MODE_ADD_ELM) && doSwitch(gx, gy)) {
	    // do this BEFORE we change the mouse mode to MODE_DRAG_POST!  Or else logic inputs
	    // will add dots to the whole circuit when we click on them!
            didSwitch = true;
	    return;
	}

	// IES - Grab resize handles in select mode if they are far enough apart and you are on top of them
	if (tempMouseMode == MODE_SELECT && mouseElm!=null && !ui.isReadOnly() &&
		mouseElm.getHandleGrabbedClose(gx, gy, POSTGRABSQ, MINPOSTGRABSIZE) >=0 &&
		!anySelectedButMouse()) {
	    tempMouseMode = MODE_DRAG_POST;
	    draggingPost = mouseElm.lastHandleGrabbed;
	}

	if (tempMouseMode != MODE_SELECT && tempMouseMode != MODE_DRAG_SELECTED)
	    clearSelection();

	sim.undoManager.pushUndo();
	initDragGridX = gx;
	initDragGridY = gy;
	dragging = true;

	// capture elements for DragRow/DragColumn at mouse-down so we don't
	// pick up new elements as we sweep over them
	if (tempMouseMode == MODE_DRAG_ROW || tempMouseMode == MODE_DRAG_COLUMN) {
	    dragRowColElms = new ArrayList<CircuitElm>();
	    dragRowColPosts = new ArrayList<Integer>();
	    int sgx = snapGrid(gx);
	    int sgy = snapGrid(gy);
	    for (CircuitElm ce : ui.elmList) {
		if (tempMouseMode == MODE_DRAG_ROW) {
		    if (ce.y == sgy) {
			dragRowColElms.add(ce);
			dragRowColPosts.add(0);
		    }
		    if (ce.y2 == sgy) {
			dragRowColElms.add(ce);
			dragRowColPosts.add(1);
		    }
		} else {
		    if (ce.x == sgx) {
			dragRowColElms.add(ce);
			dragRowColPosts.add(0);
		    }
		    if (ce.x2 == sgx) {
			dragRowColElms.add(ce);
			dragRowColPosts.add(1);
		    }
		}
	    }
	}
	if (tempMouseMode !=MODE_ADD_ELM)
		return;
//
	int x0 = snapGrid(gx);
	int y0 = snapGrid(gy);
	if (!sim.circuitArea.contains(e.getX(), e.getY()))
	    return;

	try {
	    dragElm = sim.constructElement(ui.mouseModeStr, x0, y0);
            if (dragElm instanceof WireElm) {
                if (ui.sidebarWireDrawing) ui.wireInspector.styleNewWire((WireElm) dragElm);
                snapDrawingWire((WireElm) dragElm, 0, gx, gy);
                dragElm.x2 = dragElm.x;
                dragElm.y2 = dragElm.y;
                dragElm.setPoints();
            }
	    EGTDesignation.assignOnPlace(dragElm);
	} catch (Exception ex) {
	    sim.debugger();
	}

	sim.updateToolbar();
    }

    static int lastSubcircuitMenuUpdate;

    // check/uncheck/enable/disable menu items as appropriate when menu bar clicked on, or when
    // right mouse menu accessed.  also displays shortcuts as a side effect
    void doMainMenuChecks() {
    	int c = ui.mainMenuItems.size();
    	int i;
    	for (i=0; i<c ; i++) {
    	    	String s = ui.mainMenuItemNames.get(i);
    		ui.mainMenuItems.get(i).setState(s==ui.mouseModeStr);

	        // Code to disable draw menu items when cct is not editable, but no used in this version as it
	        // puts up a dialog box instead (see menuPerformed).
    		//if (s.length() > 3 && s.substring(s.length()-3)=="Elm")
    		    //mainMenuItems.get(i).setEnabled(!menus.noEditCheckItem.getState());
    	}
	sim.menus.refreshEgtLeiterWahl();
    	sim.menus.stackAllItem.setEnabled(sim.scopeManager.scopeCount > 1 && sim.scopeManager.scopes[sim.scopeManager.scopeCount-1].position > 0);
    	sim.menus.unstackAllItem.setEnabled(sim.scopeManager.scopeCount > 1 && sim.scopeManager.scopes[sim.scopeManager.scopeCount-1].position != sim.scopeManager.scopeCount -1);
    	sim.menus.combineAllItem.setEnabled(sim.scopeManager.scopeCount > 1);
    	sim.menus.separateAllItem.setEnabled(sim.scopeManager.scopeCount > 0);

    	// also update the subcircuit menu if necessary
    	if (lastSubcircuitMenuUpdate != CustomCompositeModel.sequenceNumber)
    	    sim.composeSubcircuitMenu();
    }

    public void onMouseUp(MouseUpEvent e) {
    	e.preventDefault();
	controlPanDragging = false;
	updateControlPan(e.getNativeEvent());
    	mouseDragging=false;
	if (workbenchWireStart != null) {
	    String from = workbenchWireStart;
	    boolean wasPending = workbenchPendingTerminal != null;
	    workbenchPendingTerminal = null;
	    RoutedWireElm wire = workbenchDetachedWire;
	    Point post = workbenchStartPoint;
	    cancelWorkbenchWiring();
	    int x = inverseTransformX(e.getX()), y = inverseTransformY(e.getY());
	    if (ui.workbenchLayoutUnlocked && sim.circuitArea.contains(e.getX(), e.getY())) {
		EGTWorkbenchBridge bridge = sim.jsInterface.workbench;
		String target = bridge.terminalKeyAt(x, y);
		if (target != null && !from.equals(target)) bridge.connectTerminals(from, target);
		else if (from.equals(target) && !wasPending) workbenchPendingTerminal = from;
		else if (wire != null && Math.hypot((x - post.x) * sim.transform[0], (y - post.y) * sim.transform[3]) >= 10)
		    bridge.disconnectWire(wire);
	    }
	    return;
	}
	if (workbenchDraggedWire != null && workbenchDraggedWire.routePoints == workbenchOriginalRoute)
	    sim.jsInterface.workbench.selectWire(workbenchDraggedWire);
	if (finishWorkbenchDrag()) return;
    	Scope.dragStartTime = -1;

    	// click to clear selection
    	if (tempMouseMode == MODE_SELECT && selectedArea == null)
    	    clearSelection();

        if (!ui.workbenchLayout && mouseMode == MODE_SELECT && tempMouseMode == MODE_SELECT
            && selectedArea == null && !passedDragThreshold)
            ui.wireInspector.select(mouseElm);

        // cmd-click = split wire
    	if (tempMouseMode == MODE_DRAG_POST && draggingPost == -1)
    	    doSplit(mouseElm);

    	tempMouseMode = mouseMode;
    	selectedArea = null;
    	dragging = false;
    	boolean circuitChanged = false;
    	// auto-split wires when a post is dragged onto a wire's interior
        if (draggingPost >= 0 && mouseElm != null && !(mouseElm instanceof BoxElm)) {
    	    Point p = mouseElm.getPost(draggingPost);
    	    if (p != null && splitAt(p.x, p.y))
    		circuitChanged = true;
            if (mouseElm instanceof WireElm) {
                WireElm.connectStraightWireJunctions(ui.elmList);
                circuitChanged = true;
            }
    	}
    	if (heldSwitchElm != null) {
    		heldSwitchElm.mouseUp();
    		heldSwitchElm = null;
    		circuitChanged = true;
    	}
    	if (heldFupEingang != null) {
    		heldFupEingang.clickUp();
    		heldFupEingang = null;
    		circuitChanged = true;
    	}
    	if (dragElm != null) {
		touchWirePending = false;
    		// if the element is zero size then don't create it
    		// IES - and disable any previous selection
	    if (dragElm.creationFailed() || (touchMouseDown && !sim.circuitArea.contains(e.getX(), e.getY()))) {
    			dragElm.delete();
    			if (mouseMode == MODE_SELECT || mouseMode == MODE_DRAG_SELECTED)
    				clearSelection();
			dragElm = null;
			if (touchMouseDown) sim.updateToolbar();
			else ui.toolbar.setModeLabel(Locale.LS("Press and hold mouse to create circuit element"));
    		}
    		else {
    			// auto-split wires at the new element's endpoints before adding it
    			splitAt(dragElm.x, dragElm.y);
    			splitAt(dragElm.x2, dragElm.y2);
    			ui.elmList.addElement(dragElm);
    			ui.offerEgtRealtimeFor(dragElm);
    			dragElm.draggingDone();
                        if (dragElm instanceof WireElm)
                            WireElm.connectStraightWireJunctions(ui.elmList);
    			circuitChanged = true;
    			sim.undoManager.writeRecoveryToStorage();
    			sim.unsavedChanges = true;
			dragElm = null;
			if (touchMouseDown && !ui.sidebarWireDrawing) ui.selectCircuitTool();
			else sim.updateToolbar();
    		}
    	}
    	if (circuitChanged) {
    	    sim.needAnalyze();
    	    sim.undoManager.pushUndo();
    	}
    	if (dragElm != null)
    		dragElm.delete();
    	dragElm = null;
    	sim.repaint();
    }

    public void onMouseWheel(MouseWheelEvent e) {
    	e.preventDefault();

    	// once we start zooming, don't allow other uses of mouse wheel for a while
    	// so we don't accidentally edit a resistor value while zooming
    	boolean zoomOnly = System.currentTimeMillis() < zoomTime+1000;

    	if (ui.isReadOnly() || !sim.menus.mouseWheelEditCheckItem.getState())
    	    zoomOnly = true;

    	if (!zoomOnly)
    	    scrollValues(e.getNativeEvent().getClientX(), e.getNativeEvent().getClientY(), e.getDeltaY());

    	if (mouseElm instanceof MouseWheelHandler && !zoomOnly)
    		((MouseWheelHandler) mouseElm).onMouseWheel(e);
    	else if (sim.scopeManager.scopeSelected != -1)
    	    sim.scopeManager.scopes[sim.scopeManager.scopeSelected].onMouseWheel(e);
    	else if (!sim.dialogIsShowing()) {
    	    mouseCursorX=e.getX();
    	    mouseCursorY=e.getY();
    	    zoomCircuit(-e.getDeltaY()*wheelSensitivity, false);
    	    zoomTime = System.currentTimeMillis();
   	}
    	sim.repaint();
    }

    void zoomCircuit(double dy) { zoomCircuit(dy, false); }

    void zoomCircuit(double dy, boolean menu) {
	double newScale;
    	double oldScale = sim.transform[0];
    	double val = dy*.01;
    	newScale = Math.max(oldScale+val, .2);
    	newScale = Math.min(newScale, 2.5);
    	if (newScale == oldScale)
    	    return;
    	setCircuitScale(newScale, menu);
    }

    void setCircuitScale(double newScale, boolean menu) {
	int constX = !menu ? mouseCursorX : sim.circuitArea.width/2;
	int constY = !menu ? mouseCursorY : sim.circuitArea.height/2;
	setCircuitScale(newScale, constX, constY);
    }

    void setCircuitScale(double newScale, double constX, double constY) {
	double ratio = newScale / sim.transform[0];
	sim.transform[4] = constX + (sim.transform[4] - constX) * ratio;
	sim.transform[5] = constY + (sim.transform[5] - constY) * ratio;
	sim.transform[0] = sim.transform[3] = newScale;
    }

    void scrollValues(int x, int y, int deltay) {
    	if (mouseElm!=null && !sim.dialogIsShowing() && sim.scopeManager.scopeSelected == -1)
    		if (mouseElm instanceof ResistorElm || mouseElm instanceof CapacitorElm ||  mouseElm instanceof InductorElm) {
    			sim.scrollValuePopup = new ScrollValuePopup(x, y, deltay, mouseElm, sim);
    		}
    }

    void doMainMenuChecksFromMenuBar() {
	doMainMenuChecks();
    }

    void clearSelection() {
	for (CircuitElm ce : ui.elmList) {
	    ce.setSelected(false);
	}
	enableDisableMenuItems();
    }

    void doSelectAll() {
    	for (CircuitElm ce : ui.elmList) {
    		ce.setSelected(true);
    	}
	enableDisableMenuItems();
    }

    boolean anySelectedButMouse() {
    	for (CircuitElm ce : ui.elmList)
    		if (ce != mouseElm && ce.selected)
    			return true;
    	return false;
    }
}
