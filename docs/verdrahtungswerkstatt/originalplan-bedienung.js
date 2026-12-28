// Zuordnung zwischen den Betriebsmitteln der Originalvorlage und den Geräten der Montageplatte.
// Bedienbare Geräte heißen auf beiden Seiten gleich, Ausnahmen stehen hier.
// In den Zeitrelais-Vorlagen liegen S1 und S2 parallel. Früher gespeicherte Aufbauten haben dafür nur S1.
const onlyS1 = (example, modules) => example.startsWith('08-') && !modules.some(m => m.id === 'S2');

// Aufbauten, die vor der Angleichung der Kennzeichen gespeichert wurden: Name im Plan → Name auf der Platte.
const oldNames = {
  '02': {isOld: modules => !modules.some(m => m.id === 'S0'), names: {S0: 'S2'}},
  '10': {isOld: modules => modules.some(m => m.id === 'S1' && m.type === 'start'), names: {S1: 'S2', S2: 'S1', Q1: 'Q2', Q2: 'Q1', F2: 'F3', F4: 'F2'}},
};
for (const id of ['anh-07-a','anh-07-b'])
  oldNames[id] = {isOld: modules => modules.some(m => m.id === 'Q1' && m.description === 'Stern'), names: {Q1: 'Q2', Q2: 'Q1'}};
for (const id of ['11-drei','11-vier'])
  oldNames[id] = {isOld: modules => modules.some(m => m.id === 'K1' && m.type === 'staircase'), names: {Q1: 'K1'}};
function boardName(example, id, modules) {
  const old = oldNames[example];
  return old?.isOld(modules) ? old.names[id] ?? id : id;
}
export function planName(example, id, modules) {
  const old = oldNames[example];
  return old?.isOld(modules) ? Object.keys(old.names).find(name => old.names[name] === id) ?? id : id;
}

// Früher gespeicherte Aufbauten mit nur einer Dose haben parallele Korrespondierende, in der Zeichnung sind sie gekreuzt.
// Damit E1 links und rechts gleich leuchtet, steht Q2 links gegenüber.
const isMirrored = (example, id, modules) => /^inst-05-dose/.test(example) && id === 'Q2' && !modules.some(m => m.id === 'X3' && m.type === 'junction');

const isSeries = example => /^inst-07/.test(example);
const usesRockers = example => /^(inst-0[123]|motor-04)$/.test(example);

// Lichtschalter heißen im Plan Q. Auf der Platte darf man S wählen, ältere Aufbauten haben ebenfalls S.
const switchTypes = ['start','stop','changeover','crossover'];
const isLight = example => example.startsWith('inst-');
function lightSwitch(example, id, modules) {
  const other = id.replace(/^Q/, 'S');
  const has = name => modules.some(m => m.id === name && switchTypes.includes(m.type));
  return isLight(example) && !has(id) && has(other) ? other : id;
}
function lightName(example, id, modules) {
  const name = id.replace(/^S/, 'Q');
  return isLight(example) && !modules.some(m => m.id === name && switchTypes.includes(m.type)) ? name : id;
}

export function boardControl(example, {kind, id, part}, modules) {
  if (kind === 'button') return {id: onlyS1(example, modules) && id === 'S2' ? 'S1' : boardName(example, id, modules), types: ['start','stop']};
  if (kind === 'breaker') return {id: boardName(example, id, modules), types: ['breaker']};
  if (kind === 'overload') return {id: boardName(example, id, modules), types: ['overload']};
  if (kind !== 'switch') return null;
  if (isSeries(example)) return {id: lightSwitch(example, part === 1 ? 'Q1a' : 'Q1b', modules), types: ['start','stop']};
  if (usesRockers(example)) return {id: lightSwitch(example, id, modules), types: ['start','stop']};
  return {id: lightSwitch(example, id, modules), types: ['changeover','crossover']};
}

// protections ist der Schutzzustand aus der Simulation der Montageplatte.
export function referenceControls(example, modules, protections = {}) {
  const result = [];
  let seriesPosition = 0;
  for (const module of modules) {
    const {id, type} = module;
    if (type === 'breaker') {
      result.push(['setBreaker', planName(example, id, modules), module.protectionTripped ? 'tripped' : module.protectionOn ? 'on' : 'off']);
    } else if (type === 'overload') {
      result.push(['setOverload', planName(example, id, modules), Boolean(protections[id]?.tripped)]);
    } else if (type === 'staircase') {
      result.push(['setStaircase', planName(example, id, modules), module.timerMode === 1 ? 'dauer' : module.delayOn ?? 3]);
    } else if (type === 'changeover' || type === 'crossover') {
      const name = lightName(example, id, modules);
      result.push(['setSwitch', name,
        isMirrored(example, name, modules) ? 1 - (module.selection || 0) : module.selection || 0]);
    } else if (['start','stop','emergency'].includes(type)) {
      const active = Boolean(module.pressed), name = lightName(example, id, modules);
      if (isSeries(example) && (name === 'Q1a' || name === 'Q1b')) {
        if (active) seriesPosition |= name === 'Q1a' ? 1 : 2;
      } else if (usesRockers(example)) {
        result.push(['setSwitch', name, active ? 0 : 1]);
      } else {
        result.push(['setPressed', planName(example, id, modules), active]);
      }
    }
  }
  if (isSeries(example)) result.push(['setSwitch', 'Q1', seriesPosition]);
  return result;
}
