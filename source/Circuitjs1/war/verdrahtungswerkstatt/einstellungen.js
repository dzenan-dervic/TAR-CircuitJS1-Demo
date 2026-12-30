// Einstellungen der Werkstatt. Sie gelten für diesen Browser und stehen nicht im Projekt.
const STORE = 'werkstatt:einstellungen:v1';
const DIRECTION_STORE = 'conventionalCurrent'; // Denselben Wert benutzt das Menü des Simulators.
const GRID = 20;
const DEFAULT_SPEED = 25;
const choices = {knoepfe: ['auto', 'normal', 'gross'], raster: ['fein', 'grob'], start: ['letzter', 'leer']};
// Der erste Eintrag ist die Vorgabe. Rot fehlt bei der Spannung, weil so der Kurzschluss leuchtet.
const colors = {
  spannungsfarbe: [['Blau', '#2889ff'], ['Grün', '#12b53f'], ['Orange', '#ff8a00'], ['Violett', '#b43cff']],
  stromfarbe: [['Gelb', '#ffe14a'], ['Orange', '#ff9a2e'], ['Grün', '#5be36b'], ['Hellblau', '#5fd4ff']]
};
const colorVariables = {spannungsfarbe: '--spannung-farbe', stromfarbe: '--strom-farbe'};
const isColor = value => typeof value === 'string' && /^#[0-9a-f]{6}$/i.test(value);
export const defaults = {
  ...Object.fromEntries(Object.entries(choices).map(([name, values]) => [name, values[0]])),
  ...Object.fromEntries(Object.entries(colors).map(([name, entries]) => [name, entries[0][1]]))
};

export function readSettings(text) {
  let saved = null;
  try { saved = JSON.parse(text); } catch {}
  const valid = (name, value) => colors[name] ? isColor(value) : choices[name].includes(value);
  return Object.fromEntries(Object.keys(defaults).map(name =>
    [name, valid(name, saved?.[name]) ? saved[name] : defaults[name]]));
}

// Fein rundet den Weg auf 4 Pixel. Grob legt das Bauteil auf ein festes Raster, damit Nachbarn fluchten.
export function snapDistance(from, to, raster) {
  return raster === 'grob' ? Math.round(to / GRID) * GRID - from : Math.round((to - from) / 4) * 4;
}

export function createSettings(ctx) {
  const $ = ctx.dom.$;
  const read = key => { try { return localStorage.getItem(key); } catch { return null; } };
  const write = (key, value) => { if (!ctx.config.skipStore) try { localStorage.setItem(key, value); } catch {} };
  let direction = null; // Nur für den Fall, dass der Browserspeicher gesperrt ist.

  ctx.state.settings = readSettings(ctx.config.skipStore ? null : read(STORE));
  applyButtonSize();
  applyColors();

  function applyButtonSize() {
    document.documentElement.dataset.knoepfe = ctx.state.settings.knoepfe;
  }
  function applyColors() {
    for (const name in colors) document.documentElement.style.setProperty(colorVariables[name], ctx.state.settings[name]);
  }
  function set(name, value) {
    ctx.state.settings = readSettings(JSON.stringify({...ctx.state.settings, [name]: value}));
    write(STORE, JSON.stringify(ctx.state.settings));
    if (name === 'knoepfe') applyButtonSize();
    if (colors[name]) applyColors();
  }
  const electronFlow = () => {
    const stored = read(DIRECTION_STORE) ?? direction;
    return stored === null ? null : stored === 'false';
  };
  function setElectronFlow(on) {
    direction = String(!on);
    try { localStorage.setItem(DIRECTION_STORE, direction); } catch {}
    // Beide Schaltpläne laufen schon und lesen den Speicher nur beim Laden.
    for (const id of ['#circuitFrame', '#referenceFrame']) {
      try { $(id).contentWindow.CircuitJS1?.setConventionalCurrent?.(!on); } catch {}
    }
  }
  const snapMove = ({m, x, y}) => ['x', 'y'].map(axis =>
    snapDistance({x, y}[axis], m[axis], ctx.state.settings.raster));

  function showSpeed() {
    const input = $('#settingSpeed'), text = ctx.state.currentSpeed + ' %';
    input.value = String(ctx.state.currentSpeed);
    input.setAttribute('aria-valuetext', ctx.state.currentSpeed + ' Prozent');
    $('#settingSpeedValue').textContent = text;
  }
  function mountColors(name) {
    const box = $(`#settingsDialog [data-farben="${name}"]`);
    const swatch = (type, label, value) => {
      const field = document.createElement('label'), input = document.createElement('input');
      Object.assign(input, {type, name, value});
      input.setAttribute('aria-label', label);
      field.title = label;
      field.append(input);
      box.append(field);
      return field;
    };
    for (const [label, value] of colors[name]) swatch('radio', label, value).style.setProperty('--farbe', value);
    swatch('color', 'Eigene Farbe', defaults[name]).className = 'own';
  }
  function showColors() {
    for (const name in colors) {
      const value = ctx.state.settings[name], own = $(`#settingsDialog [data-farben="${name}"] .own`);
      const picked = !colors[name].some(([, preset]) => preset === value);
      own.classList.toggle('picked', picked);
      if (picked) own.style.setProperty('--farbe', value); else own.style.removeProperty('--farbe');
      own.firstChild.value = value;
    }
  }
  function show() {
    showSpeed();
    showColors();
    const values = {...ctx.state.settings, stromrichtung: electronFlow() ? 'elektronen' : 'technisch'};
    for (const input of $('#settingsDialog').querySelectorAll('input[type=radio]')) input.checked = values[input.name] === input.value;
  }
  function bindEvents() {
    const dialog = $('#settingsDialog');
    Object.keys(colors).forEach(mountColors);
    $('#workshopSettings').onclick = () => { show(); dialog.showModal(); };
    $('#closeSettings').onclick = $('#doneSettings').onclick = () => dialog.close();
    // Entf, Pfeiltasten und Strg+Z sollen hier nicht die Montageplatte verändern.
    dialog.addEventListener('keydown', event => event.stopPropagation());
    $('#settingSpeed').oninput = event => { ctx.services.editor.setCurrentSpeed(event.target.value); showSpeed(); };
    // Die eigene Farbe wirkt schon beim Aussuchen, damit man sie auf der Platte beurteilen kann.
    dialog.addEventListener('input', event => {
      const {type, name, value} = event.target;
      if (type === 'color') { set(name, value); show(); }
    });
    dialog.addEventListener('change', event => {
      const {type, name, value} = event.target;
      if (type !== 'radio') return;
      if (name === 'stromrichtung') setElectronFlow(value === 'elektronen');
      else set(name, value);
      showColors();
    });
    $('#resetSettings').onclick = () => {
      for (const name in defaults) set(name, defaults[name]);
      setElectronFlow(false);
      ctx.services.editor.setCurrentSpeed(DEFAULT_SPEED);
      show();
    };
  }
  return {bindEvents, electronFlow, snapMove};
}
