import {referenceCircuits, wiringWorkshopUrl} from './schuetz-katalog.js';

const catalogGroups = {
  'EGT Installation': 'Installation',
  'EGT Contactor Circuits': 'Schütztechnik',
  'EGT Motor Circuits': 'Motoren und Antriebe',
  'EGT Function Plan': 'Logik und FUP',
  'ANH-07 Thermal Overload Relay': 'Thermisches Überlastrelais',
};
const workshopIds = new Map([...referenceCircuits].map(([id, file]) => [file, id]));
export function circuitUrl(file) {
  return 'circuitjs.html?' + new URLSearchParams({lang:'de', IECGates:'true', startCircuit:file});
}

export function readCircuits(text) {
  const groups = [];
  const entries = [];
  for (const line of text.split(/\r?\n/)) {
    if (line.startsWith('+')) groups.push(line.slice(1));
    else if (line === '-') groups.pop();
    else {
      const match = /^>?(egt-[a-z0-9-]+\.txt) (.+)$/.exec(line);
      if (!match || !Object.hasOwn(catalogGroups, groups[0])) continue;
      const [,file,title] = match;
      const links = [['Schaltplan', circuitUrl(file)]];
      if (workshopIds.has(file)) links.push(['Werkstatt', wiringWorkshopUrl(workshopIds.get(file))]);
      entries.push({id:file,title,hasWorkshop:workshopIds.has(file),group:catalogGroups[groups[0]],links});
    }
  }
  return entries.concat([
    {id:'tor', title:'Torsteuerung', group:'Anlagen', links:[['Übung','egt-hmi-tor.html?unterricht=1']]},
    {id:'pumpe', title:'Pumpensteuerung', group:'Anlagen', links:[['Übung','egt-hmi-pumpe.html?unterricht=1']]},
    {id:'werkstatt', title:'Verdrahtungswerkstatt', group:'Anlagen', links:[['Montageplatte','verdrahtungswerkstatt.html']]},
  ]);
}

