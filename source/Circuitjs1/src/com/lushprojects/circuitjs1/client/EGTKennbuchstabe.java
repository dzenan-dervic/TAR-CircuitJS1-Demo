package com.lushprojects.circuitjs1.client;

import java.util.Vector;

import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.util.Locale;

/**
 * Auswahl Q oder S für Installationsschalter im Bearbeiten-Dialog.
 * Gespeichert wird nur die Bezeichnung selbst, das Dateiformat bleibt gleich.
 */
class EGTKennbuchstabe {
    static final String BUCHSTABEN[] = { "Q", "S" };

    private final EGTDesignatable schalter;
    private EditInfo feld;

    EGTKennbuchstabe(EGTDesignatable schalter) {
	this.schalter = schalter;
    }

    /** Freies Textfeld. Der Dialog füllt feld.textf, damit die Auswahl es nachführen kann. */
    EditInfo bezeichnung() {
	feld = new EditInfo("Bezeichnung", schalter.egtDesignation());
	return feld;
    }

    EditInfo auswahl() {
	EditInfo ei = new EditInfo("Kennbuchstabe", 0, -1, -1);
	ei.choice = new Choice();
	for (String buchstabe : BUCHSTABEN)
	    ei.choice.add(buchstabe);
	if (index() == BUCHSTABEN.length)
	    ei.choice.add(Locale.LS("eigene Bezeichnung"));
	ei.choice.select(index());
	return ei;
    }

    void uebernehmen(EditInfo ei) {
	int i = ei.choice.getSelectedIndex();
	if (i < 0 || i >= BUCHSTABEN.length || i == index())
	    return;
	String neu = BUCHSTABEN[i] + ziffern(schalter.egtDesignation());
	if (vergeben(neu)) {
	    Window.alert(neu + " " + Locale.LS("ist schon vergeben."));
	    if (index() < ei.choice.getItemCount())
		ei.choice.select(index());
	    return;
	}
	schalter.setEgtDesignation(neu);
	if (feld != null && feld.textf != null)
	    feld.textf.setText(neu);
    }

    private int index() {
	return index(schalter.egtDesignation());
    }

    /** Stelle in BUCHSTABEN oder deren Länge bei einer frei gewählten Bezeichnung. */
    static int index(String bezeichnung) {
	String b = bezeichnung == null ? "" : bezeichnung.trim();
	for (int i = 0; i < BUCHSTABEN.length; i++)
	    if (b.startsWith(BUCHSTABEN[i]) && ziffern(b).length() == b.length() - 1)
		return i;
	return BUCHSTABEN.length;
    }

    /** Nummer mit angehängtem Rest, zum Beispiel 1 bei Q1 und 1a bei S1a. */
    static String ziffern(String bezeichnung) {
	String b = bezeichnung == null ? "" : bezeichnung.trim();
	int i = 0;
	while (i < b.length() && (b.charAt(i) < '0' || b.charAt(i) > '9'))
	    i++;
	return b.substring(i);
    }

    private boolean vergeben(String bezeichnung) {
	Vector<CircuitElm> liste = CircuitElm.app == null ? null : CircuitElm.app.elmList;
	if (liste == null)
	    return false;
	for (int i = 0; i < liste.size(); i++) {
	    CircuitElm ce = liste.elementAt(i);
	    if (ce != schalter && ce instanceof EGTDesignatable
		    && bezeichnung.equals(((EGTDesignatable) ce).egtDesignation()))
		return true;
	}
	return false;
    }
}
