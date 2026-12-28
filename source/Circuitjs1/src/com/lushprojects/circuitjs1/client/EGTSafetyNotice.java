package com.lushprojects.circuitjs1.client;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.storage.client.Storage;
import com.google.gwt.user.client.Event;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.PopupPanel;
import com.lushprojects.circuitjs1.client.util.Locale;

/**
 * Sicherheitshinweis (Q605/NF150): beim ersten Start einmal als kleines Fenster,
 * danach über den Knopf in der Seitenleiste. Nicht modal, damit er die Bedienung nicht sperrt.
 */
class EGTSafetyNotice extends PopupPanel {
    static final String STORAGE_KEY = "egt.safety-notice.v1";
    static EGTSafetyNotice instance;

    EGTSafetyNotice() {
	super(false, false);
	setStyleName("simulationSafetyPopup");
	getElement().setAttribute("role", "note");
	FlowPanel panel = new FlowPanel();
	Label title = new Label(Locale.LS("Safety notice"));
	title.setStyleName("simulationSafetyTitle");
	panel.add(title);
	panel.add(new Label(Locale.LS("Simulation only. Not an authorization to work on real 230/400 V installations and no substitute for protective testing.")));
	Button ok = new Button(Locale.LS("Got it"));
	ok.addClickHandler(new ClickHandler() {
	    public void onClick(ClickEvent event) { dismiss(); }
	});
	panel.add(ok);
	setWidget(panel);
    }

    static Button createButton() {
	Button button = new Button("\u26A0 " + Locale.LS("Safety notice"));
	button.setStyleName("simulationSafetyButton");
	button.addClickHandler(new ClickHandler() {
	    public void onClick(ClickEvent event) {
		if (instance != null && instance.isShowing())
		    instance.dismiss();
		else
		    open();
	    }
	});
	return button;
    }

    static void open() {
	if (instance == null)
	    instance = new EGTSafetyNotice();
	instance.show();
    }

    /** Eingebettet zeigt bereits die Hilfe von Tor, Pumpe und Werkstatt den Hinweis. */
    static void showOnFirstStart() {
	if (!embedded() && !seen())
	    open();
    }

    static native boolean embedded() /*-{
	return $wnd.self !== $wnd.top;
    }-*/;

    static boolean seen() {
	try {
	    Storage storage = Storage.getLocalStorageIfSupported();
	    return storage != null && "seen".equals(storage.getItem(STORAGE_KEY));
	} catch (Exception e) {
	    return false;
	}
    }

    void dismiss() {
	hide();
	try {
	    Storage storage = Storage.getLocalStorageIfSupported();
	    if (storage != null)
		storage.setItem(STORAGE_KEY, "seen");
	} catch (Exception e) {
	    // Ohne Speicher erscheint der Hinweis beim nächsten Start erneut.
	}
    }

    protected void onPreviewNativeEvent(Event.NativePreviewEvent event) {
	super.onPreviewNativeEvent(event);
	if (event.getTypeInt() == Event.ONKEYDOWN
		&& event.getNativeEvent().getKeyCode() == KeyCodes.KEY_ESCAPE)
	    dismiss();
    }
}
