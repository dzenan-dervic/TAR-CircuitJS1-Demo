// Prüft Projektdateien vollständig, bevor der Aufbau auf der Montageplatte ersetzt wird.
export const MAX_BYTES = 5 * 1024 * 1024;
export const MAX_MODULES = 300;
export const MAX_WIRES = 600;
// Diese Grenzen gelten auch für die Eingabefelder im Editor.
export const MAX_VOLTAGE = 1000;
export const MAX_NOMINAL_POWER = 100000;

export class ProjectFileError extends Error {
  constructor(problems, hint) {
    super(problems[0]);
    this.problems = problems;
    this.hint = hint;
  }
}
const fail = (problem, hint) => { throw new ProjectFileError([problem], hint); };
const PICK_OTHER = 'Wähle eine Datei, die mit „Speichern“ in der Verdrahtungswerkstatt erstellt wurde.';
const SAVE_AGAIN = 'Speichere das Projekt noch einmal am ursprünglichen Rechner und übertrage die Datei neu.';
const FIX_FILE = 'Dein bisheriger Aufbau ist unverändert. Speichere das Projekt am ursprünglichen Rechner neu oder korrigiere die Datei.';

const signatures = [
  [[0x89, 0x50, 0x4e, 0x47], 'ein Bild'], [[0xff, 0xd8, 0xff], 'ein Bild'], [[0x47, 0x49, 0x46, 0x38], 'ein Bild'],
  [[0x25, 0x50, 0x44, 0x46], 'ein PDF'], [[0x50, 0x4b, 3, 4], 'ein Office-Dokument oder ZIP-Archiv'],
];
function decode(bytes) {
  const kind = signatures.find(([start]) => start.every((value, i) => bytes[i] === value))?.[1];
  if (kind) fail(`Das ist ${kind}, keine Projektdatei.`, PICK_OTHER);
  if (bytes[0] === 0xff && bytes[1] === 0xfe) return new TextDecoder('utf-16le').decode(bytes);
  if (bytes[0] === 0xfe && bytes[1] === 0xff) return new TextDecoder('utf-16be').decode(bytes);
  if (bytes.includes(0)) fail('Die Datei enthält keinen lesbaren Text.', PICK_OTHER);
  try { return new TextDecoder('utf-8', {fatal: true}).decode(bytes); }
  catch { return new TextDecoder('windows-1252').decode(bytes); }
}

// Browser melden die Fehlerstelle unterschiedlich oder gar nicht. Deshalb wird sie hier selbst gesucht.
function findJsonError(text) {
  let at = 0;
  const literal = /(?:true|false|null|-?(?:0|[1-9]\d*)(?:\.\d+)?(?:[eE][+-]?\d+)?)(?![\w.])/y;
  const string = /"(?:[^"\\\u0000-\u001f]|\\(?:["\\/bfnrt]|u[0-9a-fA-F]{4}))*"/y;
  const space = () => { while (/[ \t\r\n]/.test(text[at] ?? '')) at++; };
  const take = pattern => { pattern.lastIndex = at; if (!pattern.test(text)) throw at; at = pattern.lastIndex; };
  const expect = char => { space(); if (text[at] !== char) throw at; at++; };
  const list = (end, item) => {
    at++; space();
    if (text[at] === end) { at++; return; }
    for (;;) { item(); space(); if (text[at] === end) { at++; return; } expect(','); }
  };
  const value = () => {
    space();
    if (text[at] === '{') list('}', () => { space(); take(string); expect(':'); value(); });
    else if (text[at] === '[') list(']', value);
    else take(text[at] === '"' ? string : literal);
  };
  try { value(); space(); return at; } catch (error) { return typeof error === 'number' ? error : null; }
}
function parse(text) {
  const start = text.trimStart();
  if (!start) fail('Die Datei ist leer.', SAVE_AGAIN);
  if (/^(\$ \d|<cir\b)/.test(start)) fail('Das ist ein Schaltplan aus CircuitJS, kein Projekt der Verdrahtungswerkstatt.', 'Öffne diese Datei im Simulator. ' + PICK_OTHER);
  if (!/^[[{"\dtfn-]/.test(start)) fail('Das ist keine Projektdatei.', PICK_OTHER);
  try { return JSON.parse(text); } catch {}
  const position = findJsonError(text);
  // Ein offener Text am Ende beginnt vor der Abbruchstelle.
  const rest = position === null ? '' : text.slice(position).trimEnd();
  if (position !== null && (!rest || (rest[0] === '"' && !/"\s*[,:}\]]/.test(rest.slice(1))))) fail('Die Datei ist unvollständig, das Ende fehlt.', SAVE_AGAIN);
  if (position === null) fail('Die Datei ist beschädigt.', SAVE_AGAIN);
  const before = text.slice(0, position).split('\n');
  fail(`Die Datei ist in Zeile ${before.length}, Spalte ${before.at(-1).length + 1} beschädigt.`, SAVE_AGAIN);
}

const ID = /^[A-Za-zÄÖÜäöü][A-Za-z0-9ÄÖÜäöüß_-]{0,23}$/;
const COLOR = /^#(?:[0-9a-f]{3,4}|[0-9a-f]{6}|[0-9a-f]{8})$/i;
const KEY = /^[A-Za-zÄÖÜäöü][A-Za-z0-9ÄÖÜäöüß_-]{0,23}\.[+−\w.]{1,12}$/;
const number = (min, max) => value => Number.isFinite(value) && value >= min && value <= max || `muss eine Zahl von ${min} bis ${max.toLocaleString('de-DE')} sein`;
const flag = value => typeof value === 'boolean' || 'muss true oder false sein';
const text = max => value => typeof value === 'string' && value.length <= max || `muss ein Text mit höchstens ${max} Zeichen sein`;
const oneOf = (...values) => value => values.includes(value) || 'hat einen unbekannten Wert';
const matches = pattern => value => typeof value === 'string' && pattern.test(value) || 'hat einen ungültigen Wert';
const listOf = (max, item) => value => Array.isArray(value) && value.length <= max && value.every(item) || 'ist keine gültige Liste';
const isObject = value => value !== null && typeof value === 'object' && !Array.isArray(value);

// Die Grenzen fangen unsinnige Werte ab. Die genauen Bereiche der Eingabefelder setzt danach defaultNom.
const fields = {
  z: number(0, 1e9), voltage: number(0, MAX_VOLTAGE), nomV: number(0, MAX_VOLTAGE), nomP: number(0, MAX_NOMINAL_POWER), resistance: number(0, 1e9),
  potPosition: number(0, 1), ratedCurrent: number(0, 1000), ratedKw: number(0, 1000), eta: number(0, 1), cosPhi: number(0, 1),
  delayOn: number(0, 3600), delayOff: number(0, 3600), motionDelay: number(0, 3600), slide: number(0, 1), selection: number(-1, 1),
  noteSize: number(1, 200), noteWidth: number(0, 10000), noteHeight: number(0, 10000), boxWidth: number(0, 10000), boxHeight: number(0, 10000),
  poles: number(0, 12), span: number(0, 12), screws: number(0, 8), ports: number(0, 5), titleLines: number(0, 10), timerMode: number(0, 3),
  terminalVersion: number(0, 2), junctionVersion: number(0, 2), breakingCapacity: number(0, 100), protectionReason: number(0, 10),
  locked: flag, latching: flag, latched: flag, protectionOn: flag, protectionTripped: flag, protectionSent: flag, threeWire: flag, nominalDelta: flag, showBanner: flag,
  noteText: text(1000), description: text(1000), subtitle: text(1000),
  labelColor: matches(COLOR), pilotTag: matches(/^P\d{1,4}$/), probeRed: matches(KEY), probeBlack: matches(KEY),
  buttonColor: oneOf('green', 'red', 'black', 'white', 'yellow'), signalColor: oneOf('green', 'red', 'amber', 'blue', 'white', 'orange'),
  noteStyle: oneOf('card', 'label', 'frame'), noteTone: oneOf('cream', 'white', 'blue', 'green'), noteTitleTone: oneOf('transparent', 'white', 'cream'),
  motorConnection: oneOf('star', 'delta', 'external'), linealDir: oneOf('links', 'rechts'), characteristic: oneOf('B', 'C', 'D'),
  railPotential: oneOf('L1', 'L2', 'L3', 'N', 'PE', '0V', '+24'), pendingProtection: oneOf('', 'on', 'off', 'reset', 'test'),
  relayContacts: listOf(4, c => isObject(c) && ['NO', 'NC'].includes(c.kind) && Number.isInteger(c.number) && c.number >= 1 && c.number <= 9),
  bridges: listOf(12, n => Number.isInteger(n) && n >= 1 && n <= 12), terminalColors: listOf(12, c => ['gray', 'blue', 'pe'].includes(c)),
  measuredWire: value => isObject(value) && KEY.test(value.a) && KEY.test(value.b) || 'hat einen ungültigen Wert',
};

export function relayContactSet(list){
  const fallback=['NO','NC','NC','NO'];
  const src=Array.isArray(list)?list.filter(c=>c&&(c.kind==='NO'||c.kind==='NC')):[];
  const used=new Set(),out=[];
  for(let i=0;i<4;i++){
    const c=src[i];
    let number=c&&Number.isInteger(Number(c.number))?Number(c.number):0;
    if(number<1||number>9||used.has(number)){
      number=0;
      for(let n=1;n<=9&&!number;n++)if(!used.has(n))number=n;
    }
    used.add(number);
    out.push({kind:c?c.kind==='NC'?'NC':'NO':fallback[i],number});
  }
  return out;
}

const range = (n, name = i => String(i)) => Array.from({length: n}, (_, i) => name(i + 1));
const taster = ['13', '14', '21', '22', 'X1', 'X2'];
const poles6 = range(6);
const terminals = {
  changeover: () => ['1', '2', 'L'], crossover: () => range(4), connector: m => range([2, 3, 5].includes(m.ports) ? m.ports : 3),
  // Alte Abzweigdosen haben eigene Klemmen. Sie werden beim Öffnen in Verbindungsklemmen umgewandelt.
  junction: m => m.junctionVersion === 2 ? [] : ['L', 'N', 'PE', 'A', 'B'].flatMap(group => range(5, i => group + '.' + i)),
  socket: () => ['L', 'N', 'PE', 'Lout', 'Nout', 'PEout'], resistor: () => ['1', '2'], potentiometer: () => range(3), motion: () => ['L', 'N', 'OUT'],
  note: () => [], voltmeter: () => [], ammeter: () => [], staircase: m => ['L', 'N', 'OUT', ...(m.threeWire ? [] : ['T'])],
  overload: () => [...poles6, '95', '96', '97', '98'], timer: () => ['A1', 'A2', '15', '16', '18'],
  motorprotection: () => [...poles6, '13', '14', '21', '22'], breaker: m => m.poles === 3 ? poles6 : ['1', '2'],
  relay: m => ['A1', 'A2', ...relayContactSet(m.relayContacts).flatMap(({kind, number}) => (kind === 'NO' ? ['3', '4'] : ['1', '2']).map(end => number + end))],
  contactor: () => ['A1', 'A2', ...poles6, '13', '14'], auxiliary: () => ['53', '54', '61', '62', '71', '72', '83', '84'],
  psu: () => ['+24', '0V'], mains: () => ['L1', 'L2', 'L3', 'N', 'PE'], start: () => taster, stop: () => taster,
  emergency: () => taster.slice(0, 4), selector: () => ['13', '14', '23', '24'], motor: () => ['+', '−'],
  acmotor: m => ['U1', 'V1', 'W1', 'PE', ...(['star', 'delta'].includes(m.motorConnection) ? [] : ['U2', 'V2', 'W2'])],
  lineardrive: () => ['+', '−', 'PE', '24V', '0V', 'B6', 'B7', ...['B1', 'B2', 'B3'].flatMap(b => ['_11', '_12', '_14'].map(p => b + p))],
  lamp: () => ['L', 'N', 'PE'], pilot: () => ['X1', 'X2'],
  terminal: m => range(Number.isInteger(m.poles) && m.poles >= 2 ? m.poles : 6).flatMap(i => [i + 'o', i + 'u']),
  rail: m => (m.railPotential ? [''] : ['+24.', '0V.', 'PE.']).flatMap(prefix => range(m.screws === 8 ? 8 : 5, i => prefix + i)),
};
export const terminalsOf = module => terminals[module.type](module);

const quote = value => '„' + String(value).replace(/\s+/g, ' ').slice(0, 40) + '“';
const unsafeKeys = ['__proto__', 'constructor', 'prototype'];

function checkModule(module, index, problems) {
  if (!isObject(module)) { problems.push(`Bauteil ${index + 1} ist beschädigt.`); return null; }
  let place = `Bauteil ${index + 1}`;
  if (typeof module.id !== 'string' || !module.id) { problems.push(`${place}: Das Kennzeichen „id“ fehlt.`); return null; }
  if (!ID.test(module.id)) { problems.push(`${place}: Das Kennzeichen ${quote(module.id)} ist ungültig. Erlaubt sind Buchstaben und Ziffern, zum Beispiel S1.`); return null; }
  place += ` (${module.id})`;
  if (typeof module.type !== 'string') { problems.push(`${place}: Der Bauteiltyp „type“ fehlt.`); return null; }
  if (!Object.hasOwn(terminals, module.type)) { problems.push(`${place}: Der Bauteiltyp ${quote(module.type)} ist unbekannt.`); return null; }
  const count = problems.length, clean = {};
  for (const [name, value] of Object.entries(module)) {
    if (unsafeKeys.includes(name)) { problems.push(`${place}: Die Angabe ${quote(name)} ist nicht erlaubt.`); continue; }
    clean[name] = value;
    if (value === null || !Object.hasOwn(fields, name)) continue;
    const result = fields[name](value);
    if (result !== true) problems.push(`${place}: ${quote(name)} ${result}.`);
  }
  for (const [axis, limit] of [['x', 6000], ['y', 3700]]) {
    const value = typeof module[axis] === 'string' && module[axis].trim() ? Number(module[axis]) : module[axis];
    if (!Number.isFinite(Number(value ?? NaN)) || typeof value === 'string') problems.push(`${place}: Die Position ${quote(axis)} fehlt oder ist ungültig.`);
    else if (value < 0 || value > limit) problems.push(`${place}: Die Position ${quote(axis)} liegt außerhalb der Montageplatte (0 bis ${limit}).`);
    clean[axis] = value;
  }
  return problems.length === count ? clean : null;
}

function checkWire(wire, index, modules, seen, problems) {
  const place = `Leitung ${index + 1}`;
  if (!isObject(wire)) { problems.push(`${place} ist beschädigt.`); return null; }
  const {a, b} = wire;
  if (typeof a !== 'string' || typeof b !== 'string' || !a || !b) { problems.push(`${place}: Eine der beiden Klemmen fehlt.`); return null; }
  const at = `${place} (${a.slice(0, 40)} – ${b.slice(0, 40)})`, count = problems.length;
  for (const key of [a, b]) {
    const dot = key.indexOf('.'), id = dot < 0 ? key : key.slice(0, dot), module = modules.get(id);
    if (!module) problems.push(`${at}: Das Bauteil ${quote(id)} gibt es in der Datei nicht.`);
    else if (!terminalsOf(module).includes(key.slice(id.length + 1))) problems.push(`${at}: Die Klemme ${quote(key)} gibt es nicht.`);
  }
  if (a === b) problems.push(`${at}: Anfang und Ende sind dieselbe Klemme.`);
  const pair = a < b ? a + '|' + b : b + '|' + a;
  if (seen.has(pair)) problems.push(`${at}: Diese Leitung ist doppelt vorhanden.`);
  seen.add(pair);
  const color = wire.color || '#d2ae27';
  if (color !== 'pe' && !(typeof color === 'string' && COLOR.test(color))) problems.push(`${at}: Die Farbe ${quote(color)} ist ungültig.`);
  const clean = {a, b, color};
  if (wire.route != null) {
    if (Array.isArray(wire.route) && wire.route.length <= 200 && wire.route.every(p => Array.isArray(p) && p.length === 2 && p.every(n => Number.isFinite(n) && Math.abs(n) <= 20000))) clean.route = wire.route.map(p => [...p]);
    else problems.push(`${at}: Der Leitungsverlauf „route“ ist ungültig.`);
  }
  return problems.length === count ? clean : null;
}

export function checkProject(raw) {
  const project = isObject(raw) && isObject(raw.payload) ? raw.payload : raw;
  if (!isObject(project) || (project.kind != null && project.kind !== 'schuetzwerkstatt') || (project.modules === undefined && project.wires === undefined)) {
    fail('Das ist keine Verdrahtungswerkstatt-Datei.', PICK_OTHER);
  }
  if (project.schema != null && project.schema !== 1) {
    if (Number(project.schema) > 1) fail('Die Datei stammt aus einer neueren Version der Verdrahtungswerkstatt.', 'Lade die Werkstatt neu, damit die aktuelle Version geöffnet wird.');
    if (Number(project.schema) !== 1) fail('Die Version des Dateiformats ist ungültig.', PICK_OTHER);
  }
  for (const [name, label] of [['modules', 'Bauteile'], ['wires', 'Leitungen']]) {
    if (!Array.isArray(project[name])) fail(`Die Liste der ${label} „${name}“ fehlt oder ist beschädigt.`, SAVE_AGAIN);
  }
  if (project.modules.length > MAX_MODULES || project.wires.length > MAX_WIRES) {
    fail(`Der Aufbau ist zu groß: ${project.modules.length} Bauteile und ${project.wires.length} Leitungen. Möglich sind ${MAX_MODULES} Bauteile und ${MAX_WIRES} Leitungen.`, 'Teile den Aufbau auf mehrere Projekte auf.');
  }
  const problems = [], modules = [], byId = new Map(), broken = new Set();
  project.modules.forEach((item, index) => {
    const module = checkModule(item, index, problems);
    if (!module) { if (typeof item?.id === 'string') broken.add(item.id); return; }
    if (byId.has(module.id)) problems.push(`Das Kennzeichen „${module.id}“ kommt zweimal vor (Bauteil ${index + 1}).`);
    byId.set(module.id, module);
    modules.push(module);
  });
  for (const module of modules) if (module.type === 'auxiliary' && byId.get(module.parent)?.type !== 'contactor' && !broken.has(module.parent)) {
    problems.push(`${module.id}: Zu diesem Hilfskontakt fehlt das Schütz ${quote(module.parent ?? '?')}.`);
  }
  // Leitungen erst prüfen, wenn alle Bauteile stimmen. Sonst entstehen lauter Folgefehler.
  const seen = new Set();
  const wires = problems.length ? [] : project.wires.map((wire, index) => checkWire(wire, index, byId, seen, problems));
  if (problems.length) throw new ProjectFileError(problems, FIX_FILE);
  const {referenceExample} = project;
  const view = isObject(project.view) && ['x', 'y', 'scale'].every(key => Number.isFinite(project.view[key]) && Math.abs(project.view[key]) < 1e6) && project.view.scale > 0 ? project.view : undefined;
  return {modules, wires, view, referenceExample: typeof referenceExample === 'string' ? referenceExample : undefined};
}

export function readProject(bytes) {
  if (bytes.length > MAX_BYTES) fail(`Die Datei ist mit ${(bytes.length / 1048576).toFixed(1).replace('.', ',')} MB zu groß. Möglich sind 5 MB.`, PICK_OTHER);
  return checkProject(parse(decode(bytes)));
}

export function projectFileName(title, date = new Date()) {
  const day = [date.getFullYear(), date.getMonth() + 1, date.getDate()].map(n => String(n).padStart(2, '0')).join('-');
  const name = String(title || '').replace(/[<>:"/\\|?*\u0000-\u001f\u007f·]/g, ' ').replace(/\s+/g, ' ').slice(0, 70).replace(/^[. ]+|[. ]+$/g, '');
  return (name || 'Verdrahtung') + ' ' + day + '.json';
}
