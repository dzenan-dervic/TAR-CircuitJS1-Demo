import {umbenennen} from './kennzeichen.js';
import {verteilen} from './verteilung.js';
import {separateCircuits} from './stromkreise.js?v=stromkreise';

const line = '#6b3f24';
const neutral = '#347caa';
const switched = '#b98c24';
const control = '#bb4234';
const travellers = ['#384540', '#8d9296'];
const phases = [line, ...travellers];

function board(title, instruction, poles = 1, ratedCurrent = poles === 1 ? 16 : 10) {
  const modules = [
    {id:'N1', type:'note', x:56, y:38, noteStyle:'label', noteSize:28, noteWidth:1400, noteText:title},
    {id:'N2', type:'note', x:56, y:89, noteStyle:'label', noteSize:17, noteWidth:1400, noteText:instruction},
  ];
  const wires = [];
  const part = (id, type, x, y, options = {}) => modules.push({id, type, x, y, ...options});
  const wire = (a, b, color = line) => wires.push({a, b, color});
  part('U1', 'mains', 56, 190, {voltage:400});
  if (poles > 0) part('F1', 'breaker', 390, 190, {poles, ratedCurrent, characteristic:poles === 3 ? 'D' : 'B', protectionOn:true});
  for (let i = 0; i < poles; i++) wire('U1.L' + (i + 1), 'F1.' + (i * 2 + 1), phases[i]);
  return {part, wire, project:{modules, wires, powered:false}};
}

function load(b, id, type, x, y, feed) {
  b.part(id, type, x, y, type === 'lamp' ? {nomV:230, nomP:60} : {});
  b.wire(feed, id + '.L', type === 'lamp' ? switched : line);
  b.wire('U1.N', id + '.N', neutral);
  b.wire('U1.PE', id + '.PE', 'pe');
}

function rocker(b, id, x, y, description) {
  b.part(id, 'start', x, y, {latching:true, description});
}

function single(title, socket) {
  const b = board(title, 'Betrieb einschalten. Q1 schaltet E1.' + (socket ? ' Die Steckdose X1 bleibt unabhängig davon versorgt.' : ''));
  rocker(b,'Q1',650,190,'Ausschalter');
  b.wire('F1.2','Q1.13');
  load(b,'E1','lamp',930,200,'Q1.14');
  if (socket) load(b,'X1','socket',650,640,'F1.2');
  return b.project;
}

function changeover(title, arrangement) {
  const cross = arrangement === 'cross';
  const economy = arrangement === 'economy';
  const b = board(title,'Betrieb einschalten. Jede der Wippen schaltet E1 um.');
  b.part('Q1','changeover',610,190,{selection:0});
  b.part('Q2',cross?'crossover':'changeover',890,190,{selection:cross ? 0 : 1});
  const last = cross ? 'Q3' : 'Q2';
  if (cross) b.part('Q3','changeover',1170,190,{selection:0});
  if (economy) {
    b.wire('F1.2','Q1.1');
    b.wire('Q1.1','Q2.2');
    b.wire('Q1.L','Q2.L',travellers[0]);
    b.wire('Q1.2','Q2.1',travellers[1]);
    load(b,'E1','lamp',1170,200,'Q2.1');
  } else {
    b.wire('F1.2','Q1.L');
    b.wire('Q1.1',cross?'Q2.1':'Q2.2',travellers[0]);
    b.wire('Q1.2',cross?'Q2.2':'Q2.1',travellers[1]);
    if (cross) {
      b.wire('Q2.3','Q3.1',travellers[0]);
      b.wire('Q2.4','Q3.2',travellers[1]);
    }
    load(b,'E1','lamp',cross?1450:1170,200,last+'.L');
  }
  // X2 und X3 sind im Plan die Abzweigdosen.
  if (!cross) load(b,'X1','socket',610,798,'F1.2');
  if (economy) load(b,'X4','socket',890,798,'F1.2');
  return b.project;
}

// Wie im Plan sitzt über jedem Schalter eine Abzweigdose mit einer Verbindungsklemme je Ader.
// Eine Klemme ist [Name, ankommende Ader, Farbe, ...abgehende Adern], null hält einen Platz für die nächste Dose frei. Die Staffelung hält die Adern als eigene Leitungen sichtbar.
function junctionBox(b, n, x, knob, type, selection, clamps, {width = 470, height = 430, columns = [28, 171, 314], rowHeight = 165} = {}) {
  b.part('X' + n,'junction',x,190,{junctionVersion:2, boxWidth:width, boxHeight:height, z:0});
  clamps.forEach(([label, from, color, ...to], i) => {
    const id = 'X' + n + (i + 1), column = i % 3;
    b.part(id,'connector',x + columns[column],290 + Math.floor(i / 3) * rowHeight + column * 18,{ports:Math.max(2, to.length + 1), description:label});
    b.wire(from, id + '.1', color);
    to.forEach((key, port) => key && b.wire(id + '.' + (port + 2), key, color));
  });
  b.part(knob,type,x + Math.round((width - 234) / 2),740,{selection});
}

// X1 ist wie im Plan die Steckdose unter Q1. Ihr Außenleiter kommt von der Klemme L an Q1, N und PE kommen aus X2.
export function changeoverWithBoxes(title) {
  const b = board(title,'Betrieb einschalten. Jede der beiden Wippen schaltet E1 um. Die Steckdose X1 bleibt unabhängig davon versorgt.');
  const [black, grey] = travellers;
  junctionBox(b,2,610,'Q1','changeover',0,[
    ['N','U1.N',neutral,null,'X1.N'], ['PE','U1.PE','pe',null,'X1.PE'], ['L','F1.2',line,'Q1.L'],
    ['Korrespondierende 1','Q1.1',black], ['Korrespondierende 2','Q1.2',grey],
  ],{width:620, columns:[28, 236, 444]});
  junctionBox(b,3,1360,'Q2','changeover',1,[
    ['N','X21.2',neutral,'E1.N'], ['PE','X22.2','pe','E1.PE'], ['Korrespondierende 1','X24.2',black,'Q2.2'],
    ['Korrespondierende 2','X25.2',grey,'Q2.1'], ['Geschalteter Außenleiter','Q2.L',line,'E1.L'],
  ]);
  b.wire('Q1.L','X1.L');
  b.part('X1','socket',803,1330);
  b.part('E1','lamp',1900,200,{nomV:230, nomP:60});
  return b.project;
}

// Die Klemmen X11 bis X15 liegen in X1, X21 bis X26 in X2 und X31 bis X35 in X3.
export function crossWithBoxes(title) {
  const b = board(title,'Betrieb einschalten. Jede der drei Wippen schaltet E1 um. Alle Adern laufen über die Abzweigdosen X1, X2 und X3.');
  const [black, grey] = travellers;
  const box = (n, x, ...rest) => junctionBox(b, n, x, 'Q' + n, ...rest);
  box(1,610,'changeover',0,[
    ['N','U1.N',neutral], ['PE','U1.PE','pe'], ['L','F1.2',line,'Q1.L'],
    ['Korrespondierende 1','Q1.1',black], ['Korrespondierende 2','Q1.2',grey],
  ]);
  box(2,1140,'crossover',0,[
    ['N','X11.2',neutral], ['PE','X12.2','pe'], ['Korrespondierende 1','X14.2',black,'Q2.1'],
    ['Korrespondierende 2','X15.2',grey,'Q2.2'], ['Ausgang 3','Q2.3',black], ['Ausgang 4','Q2.4',grey],
  ]);
  box(3,1670,'changeover',0,[
    ['N','X21.2',neutral,'E1.N'], ['PE','X22.2','pe','E1.PE'], ['Korrespondierende 1','X25.2',black,'Q3.1'],
    ['Korrespondierende 2','X26.2',grey,'Q3.2'], ['Geschalteter Außenleiter','Q3.L',line,'E1.L'],
  ]);
  b.part('E1','lamp',2210,200,{nomV:230, nomP:60});
  return b.project;
}

function series(title) {
  const b = board(title,'Q1a und Q1b bilden die beiden Wippen des Serienschalters ab. Jede schaltet eine eigene Leuchte.');
  for (const [id, lamp, y] of [['Q1a','E1',190],['Q1b','E2',630]]) {
    rocker(b,id,650,y,'Wippe für ' + lamp);
    b.wire('F1.2',id+'.13');
    load(b,lamp,'lamp',930,y+10,id+'.14');
  }
  return b.project;
}

// Ohne Klemmbrett ist der Stern im Motor verschaltet. MOTOR-02 übt das Brücken und braucht alle sechs Klemmen.
function directMotor(title, {delta = false, terminalBoard = true} = {}) {
  const b = board(title,delta
    ? 'Betrieb einschalten. Der Motor läuft im Dreieck mit vertauschter Phasenfolge.'
    : 'Betrieb einschalten. Die drei Außenleiter versorgen den Motor in Sternschaltung.',3);
  b.part('M1','acmotor',705,185,{ratedKw:1.5,eta:.8,motorConnection:terminalBoard?'external':'star',nominalDelta:delta});
  b.wire('U1.PE','M1.PE','pe');
  (delta?['V1','U1','W1']:['U1','V1','W1']).forEach((port,i) => {
    b.wire('F1.'+(i*2+2),'M1.'+port,phases[i]);
  });
  if (delta) {
    for (const [a,bPort] of [['U1','W2'],['V1','U2'],['W1','V2']]) b.wire('M1.'+a,'M1.'+bPort,switched);
  } else if (terminalBoard) {
    b.wire('M1.U2','M1.V2',switched);
    b.wire('M1.V2','M1.W2',switched);
  }
  return b.project;
}

function starDeltaLesson(title, overloadPosition) {
  const automatic = overloadPosition !== undefined;
  // Blatt 10.5 vertauscht die Schütze gegenüber Blatt 13.11: Q1 ist das Netzschütz, Q2 das Sternschütz.
  const b = board(title,automatic
    ? 'S2 startet im Stern. Nach 5 s folgt Dreieck. S1 stoppt. Bei Überlast leuchtet P1.'
    : 'Schaltfolge wie im Schaltplan. S1 Stern EIN, S2 Netz EIN, S1 Stern AUS, S3 Dreieck EIN.',3,automatic?32:10);
  b.part('M1','acmotor',1740,190,{...(automatic?{ratedKw:18.5,eta:.907,cosPhi:.92}:{ratedKw:1.5,eta:.8}),nominalDelta:true});
  b.wire('U1.PE','M1.PE','pe');
  for (const [id,x,label] of [['Q1',1030,'Stern'],['Q2',700,'Netz'],['Q3',1360,'Dreieck']]) {
    b.part(id,'contactor',x,190,{nomV:24,nomP:4,description:label});
  }
  b.part('Q1H','auxiliary',1030,725,{parent:'Q1',description:'Sperrt Dreieck'});
  b.part('Q3H','auxiliary',1360,725,{parent:'Q3',description:'Sperrt Stern'});
  if (automatic) {
    b.part('F3','overload',2170,190,{ratedCurrent:overloadPosition==='A'?32:18.5,delayOn:5});
  }
  for (const [i,[inPort,outPort,deltaPort]] of [['U1','U2','W2'],['V1','V2','U2'],['W1','W2','V2']].entries()) {
    const input = i*2+1, output = input+1;
    const upstream = overloadPosition === 'A' ? 'F3.'+output : 'F1.'+output;
    if (overloadPosition === 'A') b.wire('F1.'+output,'F3.'+input,phases[i]);
    b.wire(upstream,'Q2.'+input,phases[i]);
    // Blatt 10.5, Bild 2: B liegt nach dem Abzweig zum Dreieckschütz, vor U1/V1/W1.
    const inWinding = overloadPosition === 'B';
    if (inWinding) b.wire('Q2.'+output,'F3.'+input,phases[i]);
    b.wire((inWinding ? 'F3.' : 'Q2.')+output,'M1.'+inPort,phases[i]);
    // Blatt 10.5 greift das Dreieckschütz vor dem Netzschütz ab, Blatt 13.11 dahinter.
    b.wire(automatic ? upstream : 'Q2.'+output,'Q3.'+input,phases[i]);
    b.wire('M1.'+outPort,'Q1.'+input,phases[i]);
    b.wire('Q3.'+output,'M1.'+deltaPort,phases[i]);
  }
  b.wire('Q1.2','Q1.4');
  b.wire('Q1.4','Q1.6');
  b.part('G1','psu',56,620,{voltage:24});
  for (const id of ['Q1','Q2','Q3']) b.wire(id+'.A2','G1.0V',neutral);
  b.wire('Q3H.62','Q1.A1',switched);
  b.wire('Q1H.62','Q3.A1',switched);
  if (automatic) {
    b.part('S1','stop',390,780,{description:'Stopp'});
    b.part('S2','start',650,780,{description:'Start'});
    b.part('K1','timer',1690,725,{nomV:24,nomP:2,timerMode:0,delayOn:5,delayOff:.25});
    b.part('P1','pilot',2030,730,{nomV:24,nomP:2,signalColor:'red',description:'Überlast'});
    b.wire('G1.+24','F3.95',control);
    b.wire('F3.96','S1.21',control);
    b.wire('S1.22','S2.13',control);
    b.wire('S1.22','Q2.13',control);
    b.wire('S2.14','Q2.A1',switched);
    b.wire('Q2.14','Q2.A1',switched);
    b.wire('Q2.A1','K1.A1',switched);
    b.wire('Q2.A1','K1.15',switched);
    b.wire('K1.A2','G1.0V',neutral);
    b.wire('K1.16','Q3H.61',switched);
    b.wire('K1.18','Q1H.61',switched);
    b.wire('G1.+24','F3.97',control);
    b.wire('F3.98','P1.X1',switched);
    b.wire('P1.X2','G1.0V',neutral);
    verteilen(b.project,'G1.0V','X1',56,1260,'0V');
    verteilen(b.project,'Q2.A1','X2',650,1260);
  } else {
    for (const [id,x,label,output] of [['S1',390,'Stern','Q3H.61'],['S2',590,'Netz','Q2.A1'],['S3',790,'Dreieck','Q1H.61']]) {
      rocker(b,id,x,875,label);
      b.wire('G1.+24',id+'.13',control);
      b.wire(id+'.14',output,switched);
    }
  }
  // In diesen Plänen ist U2 die Drehstromeinspeisung und U1 die Steuerspannung.
  const project = umbenennen(b.project,automatic ? {U1:'U2',Q1:'Q2',Q2:'Q1'} : {U1:'U2'});
  if (!automatic) return separateCircuits(project,2070,510,{
    U2:[56,215],F1:[374,215],Q2:[680,215],Q3:[1010,215],M1:[1370,215],Q1:[1780,215],
    G1:[56,940],S1:[300,940],S2:[540,940],S3:[780,940],Q3H:[1040,1040],Q1H:[1300,1040],
  });
  // Einbauort A liegt vor dem Netzschütz, B in der Zuleitung zu den Wicklungen.
  const row = overloadPosition === 'A'
    ? {F1:[434,215],F3:[740,215],Q1:[1070,215],Q3:[1400,215],M1:[1740,215],Q2:[2120,215]}
    : {F1:[474,215],Q1:[780,215],F3:[1110,215],Q3:[1540,215],M1:[1910,215],Q2:[2270,215]};
  return separateCircuits(project,overloadPosition === 'A' ? 2500 : 2520,730,{
    U2:[56,215],...row,
    G1:[56,940],S1:[300,940],S2:[540,940],X2:[800,1040],K1:[1030,940],Q3H:[1330,1040],Q2H:[1600,1040],P1:[1900,1040],X1:[300,1345],
  });
}

export const wiringExamples = [
  ['inst-01','INST-01 · Installationsverdrahtung im Kinderzimmer',title => single(title,true)],
  ['inst-02','INST-02 · Ausschaltung (aufgelöst)',title => single(title,false)],
  ['inst-03','INST-03 · Ausschaltung (zusammenhängend)',title => single(title,true)],
  ['inst-05','INST-05 · Wechselschaltung',title => changeover(title,'regular')],
  ['inst-05-plan','INST-05 · Wechselschaltung (Installationsschaltplan)',title => changeover(title,'regular')],
  ['inst-06','INST-06 · Sparwechselschaltung',title => changeover(title,'economy')],
  ['inst-06-plan','INST-06 · Sparwechselschaltung (Installationsschaltplan)',title => changeover(title,'economy')],
  ['inst-07','INST-07 · Serienschaltung',series],
  ['inst-07-plan','INST-07 · Serienschaltung (Installationsschaltplan)',series],
  ['inst-kreuz','Installation · Kreuzschaltung',title => changeover(title,'cross')],
  ['inst-kreuz-plan','Installation · Kreuzschaltung (Installationsschaltplan)',title => changeover(title,'cross')],
  ['motor-01','MOTOR-01 · Drehfeld und Phasenfolge',title => directMotor(title,{terminalBoard:false})],
  ['motor-02-stern','MOTOR-02 · Stern mit Rechtslauf',title => directMotor(title)],
  ['motor-02-dreieck','MOTOR-02 · Dreieck mit Linkslauf',title => directMotor(title,{delta:true})],
  ['motor-04','MOTOR-04 · Stern-Dreieck-Prinzip',starDeltaLesson],
  ['anh-07-a','ANH-07 · Überlastrelais im Außenleiter',title => starDeltaLesson(title,'A')],
  ['anh-07-b','ANH-07 · Überlastrelais im Wicklungsstrang',title => starDeltaLesson(title,'B')],
].map(([id,title,create]) => [id,title,() => create(title)]);
