import {savedSchuetzExamples} from './schuetz-vorlagen.js?v=lernbuch';
import {umbenennen} from './kennzeichen.js';
import {verteilen} from './verteilung.js';
import {circuitFrames, separateCircuits} from './stromkreise.js?v=stromkreise';

const live = '#6b3f24';
const neutral = '#347caa';
const control = '#bb4234';
const switched = '#b98c24';
const phases = [live, '#384540', '#8d9296'];

function board(title, instruction) {
  const modules = [
    {id:'N1',type:'note',x:56,y:38,noteStyle:'label',noteSize:28,noteWidth:1300,noteText:title},
    {id:'N2',type:'note',x:56,y:89,noteStyle:'label',noteSize:17,noteWidth:1300,noteText:instruction}
  ];
  const wires = [];
  const part = (id,type,x,y,fields={}) => modules.push({id,type,x,y,...fields});
  const wire = (a,b,color=control) => wires.push({a,b,color});
  const path = (...points) => points.slice(1).forEach((point,index) => wire(points[index],point));
  return {part, wire, path, project:{modules,wires,powered:false}};
}

function mains(b,y=192) {
  b.part('U1','mains',56,y,{voltage:400});
}

function dc(b,y=192) {
  b.part('G1','psu',56,y,{voltage:24});
}

function breaker(b,id,x,y,poles=1,ratedCurrent=6) {
  b.part(id,'breaker',x,y,{poles,ratedCurrent,characteristic:poles===3?'D':'C',protectionOn:true});
}

function button(b,id,x,y,description,off=false) {
  b.part(id,off?'stop':'start',x,y,{description});
}

function contactor(b,id,x,y,description) {
  b.part(id,'contactor',x,y,{nomV:24,nomP:4,description});
}

function auxiliary(b,id,x,y,description) {
  b.part(id+'H','auxiliary',x,y,{parent:id,description});
}

function timer(b,x,y,mode,delayOn,delayOff) {
  b.part('K1','timer',x,y,{nomV:24,nomP:2,timerMode:mode,delayOn,delayOff});
  b.wire('K1.A2','G1.0V',neutral);
}

function lamp(b,id,x,y,ac=false) {
  b.part(id,ac?'lamp':'pilot',x,y,{nomV:ac?230:24,nomP:ac?60:2});
  b.wire(id+(ac?'.N':'.X2'),ac?'U1.N':'G1.0V',neutral);
  if(ac) b.wire(id+'.PE','U1.PE','pe');
}

// 'star' und 'delta' sind im Motor verschaltet. 'external' führt alle sechs Wicklungsenden heraus.
function motor(b,x,y,motorConnection) {
  b.part('M1','acmotor',x,y,{ratedKw:1.5,eta:.8,motorConnection,nominalDelta:motorConnection!=='star'});
  b.wire('U1.PE','M1.PE','pe');
}

function threePhase(b,from,to,outputs,inputs) {
  outputs.forEach((port,i) => b.wire(from+'.'+port,to+'.'+inputs[i],phases[i]));
}

const phaseIn=['1','3','5'], phaseOut=['2','4','6'], windingIn=['U1','V1','W1'];

function feedMotor(b,contact) {
  threePhase(b,'F1',contact,phaseOut,phaseIn);
  threePhase(b,contact,'M1',phaseOut,windingIn);
}

function feedMains(b,y,fuseX=374) {
  mains(b,y);
  breaker(b,'F1',fuseX,y,3,32);
  threePhase(b,'U1','F1',['L1','L2','L3'],phaseIn);
}

function protectedControl(b,y,id,x) {
  dc(b,y);
  breaker(b,id,x,y);
  b.wire('G1.+24',id+'.1');
  return id+'.2';
}

function first() {
  const b=board('SCHÜTZ-01 · Steuer- und Hauptstromkreis','Betrieb einschalten. S1 halten: Das 24-V-Schütz schaltet die 230-V-Lampe E1.');
  mains(b);
  breaker(b,'F1',380,192);
  contactor(b,'Q1',630,192,'Steuer- und Lastkreis');
  lamp(b,'E1',940,204,true);
  dc(b,640);
  button(b,'S1',380,640,'Licht tasten');
  b.wire('U1.L1','F1.1',live);
  b.wire('F1.2','Q1.1',live);
  b.wire('Q1.2','E1.L',switched);
  b.path('G1.+24','S1.13');
  b.path('S1.14','Q1.A1');
  b.wire('Q1.A2','G1.0V',neutral);
  return separateCircuits(b.project,1240,510,{U1:[56,215],F1:[380,215],Q1:[640,215],E1:[980,215],G1:[56,940],S1:[300,940]});
}

function starter(number,title,hold,overload=false) {
  // Wie im Originalplan: Stopp heißt in SCHÜTZ-02 S0 und in SCHÜTZ-05 S2.
  const stop=number==='02'?'S0':'S2';
  const b=board(`SCHÜTZ-${number} · ${title}`,hold
    ? 'S1 startet, '+stop+' stoppt. Versorgung aus- und einschalten: Der Motor bleibt bis zum nächsten Start aus.'
    : 'Betrieb einschalten. S1 gedrückt halten und loslassen. Der Motor läuft nur während des Tastens.');
  b.project.modules.push(...circuitFrames(overload?1640:1310,600));
  feedMains(b,215);
  contactor(b,'Q1',680,215,'Motorschütz');
  motor(b,overload?1340:1010,215,'star');
  if(overload){
    b.part('F3','overload',1010,215,{ratedCurrent:3.4,delayOn:5});
    threePhase(b,'F1','Q1',phaseOut,phaseIn);
    threePhase(b,'Q1','F3',phaseOut,phaseIn);
    threePhase(b,'F3','M1',phaseOut,windingIn);
  } else feedMotor(b,'Q1');
  let supply=protectedControl(b,940,'F2',300);
  if(overload){
    b.wire(supply,'F3.95');
    supply='F3.96';
  }
  if(hold){
    button(b,stop,520,940,'Motor aus',true);
    b.wire(supply,stop+'.21');
    supply=stop+'.22';
    b.wire(supply,'Q1.13');
    b.wire('Q1.14','Q1.A1',switched);
  }
  button(b,'S1',hold?760:520,940,'Motor ein');
  b.wire(supply,'S1.13');
  b.wire('S1.14','Q1.A1',switched);
  b.wire('Q1.A2','G1.0V',neutral);
  return b.project;
}

function lights() {
  const b=board('SCHÜTZ-06 · Lampenverriegelung','S2 startet E1, S4 startet E2. S1 und S3 stoppen. Die gewählte Lampe sperrt die andere.');
  dc(b);
  breaker(b,'F3',270,192);
  const branches = [
    {i:1,other:2,stop:'S1',start:'S2',coil:[456,200],aux:[751,225],light:[733,686],off:[155,758],on:[151,1132],fuse:[420,1100]},
    {i:2,other:1,stop:'S3',start:'S4',coil:[1034,184],aux:[1461,221],light:[1399,670],off:[1041,698],on:[1045,1100],fuse:[690,1100]}
  ];
  for(const {i,other,stop,start,coil,aux,light,off,on,fuse} of branches){
    const q='Q'+i,e='E'+i,f='F'+i;
    contactor(b,q,...coil,'Licht '+i);
    auxiliary(b,q,...aux,'Elektrische Verriegelung');
    breaker(b,f,...fuse);
    lamp(b,e,...light);
    button(b,stop,...off,'Licht '+i+' aus',true);
    button(b,start,...on,'Licht '+i+' ein');
    b.wire('G1.+24',f+'.1');
    b.wire(f+'.2',q+'.1');
    b.wire(q+'.2',e+'.X1',switched);
    b.wire('F3.2',stop+'.21');
    b.wire(stop+'.22',start+'.13');
    b.wire(stop+'.22',q+'.13');
    b.wire(start+'.14','Q'+other+'H.61');
    b.wire(q+'.14','Q'+other+'H.61');
    b.wire('Q'+other+'H.62',q+'.A1');
    b.wire(q+'.A2','G1.0V',neutral);
  }
  b.wire('G1.+24','F3.1');
  verteilen(b.project,'G1.0V','X1',398,715,'0V');
  // G1 speist Lampen und Steuerung. Im Originalplan steht es im Laststromkreis.
  return separateCircuits(b.project,1920,730,{
    G1:[56,215],F1:[320,215],Q1:[540,215],E1:[850,215],F2:[1150,215],Q2:[1370,215],E2:[1690,215],
    F3:[56,940],S1:[300,940],S2:[540,940],Q2H:[800,1040],S3:[1080,940],S4:[1320,940],Q1H:[1580,1040],X1:[300,1345]
  },'Laststromkreis');
}

function starDelta() {
  const b=board('SCHÜTZ-10 · Stern-Dreieck','S2 startet im Stern. Nach 3 s fällt Q1 ab und Q3 schaltet auf Dreieck. S1 stoppt. Bei Überlast leuchtet P1.');
  feedMains(b,215,394);
  b.project.modules.push(...circuitFrames(2340,730));
  contactor(b,'Q2',700,215,'Netzschütz');
  b.part('F2','overload',1050,215,{ratedCurrent:2,delayOn:5});
  contactor(b,'Q1',1360,215,'Sternschütz');
  contactor(b,'Q3',1690,215,'Dreieckschütz');
  motor(b,2030,215,'external');
  threePhase(b,'F1','Q2',phaseOut,phaseIn);
  threePhase(b,'Q2','F2',phaseOut,phaseIn);
  threePhase(b,'F2','M1',phaseOut,windingIn);
  // Wie auf Blatt 6.13: Q3 zweigt vor dem Netzschütz ab, F2 misst deshalb den Strangstrom (3,4 A durch Wurzel 3).
  const delta=['W2','U2','V2'];
  threePhase(b,'F1','Q3',phaseOut,['5','3','1']);
  threePhase(b,'Q3','M1',['6','4','2'],delta);
  threePhase(b,'Q3','Q1',['6','4','2'],phaseOut);
  b.wire('Q1.1','Q1.3',phases[1]);
  b.wire('Q1.3','Q1.5',phases[1]);
  const supply=protectedControl(b,940,'F4',300);
  button(b,'S1',520,940,'Motor aus',true);
  button(b,'S2',760,940,'Start');
  auxiliary(b,'Q3',1010,1040,'Unterbricht Stern');
  timer(b,1300,940,0,3,3);
  auxiliary(b,'Q1',1620,1040,'Unterbricht Dreieck');
  b.wire(supply,'F2.95');
  b.wire('F2.96','S1.21');
  b.part('P1','pilot',1960,1040,{nomV:24,nomP:2,signalColor:'red',description:'Überlast'});
  b.wire(supply,'F2.97');
  b.wire('F2.98','P1.X1',switched);
  b.wire('P1.X2','G1.0V',neutral);
  b.wire('S1.22','S2.13');
  b.wire('S1.22','Q2.13');
  // Wie auf Blatt 6.13: S2 schaltet Q1 und K1 ein. Erst der Schließer von Q1 holt Q2, danach hält Q2 sich und den Stern.
  b.path('S2.14','Q3H.61');
  b.path('Q3H.62','K1.15');
  b.wire('Q3H.62','K1.A1');
  b.wire('K1.16','Q1.A1');
  b.wire('S2.14','Q1.13');
  b.path('Q1.14','Q2.14');
  b.wire('Q2.14','Q2.A1');
  b.wire('Q1.14','Q1H.61');
  b.wire('Q1H.62','Q3.A1');
  for(const q of ['Q1','Q2','Q3']) b.wire(q+'.A2','G1.0V',neutral);
  verteilen(b.project,'G1.0V','X1',510,1345,'0V');
  return umbenennen(b.project,{U1:'U2'});
}

function staircase(threeWire) {
  const b=board('SCHÜTZ-11 · '+(threeWire?'Dreileiter':'Vierleiter'),threeWire
    ? 'Einen Taster kurz drücken. Während des Nachlaufs startet ein weiterer Tastendruck die Zeit nicht neu.'
    : 'Einen Taster kurz drücken. Während des Nachlaufs startet ein weiterer Tastendruck die Zeit neu.');
  mains(b);
  breaker(b,'F1',380,190);
  b.part('Q1','staircase',655,190,{threeWire,delayOn:3});
  b.wire('U1.L1','F1.1',live);
  b.wire('F1.2','Q1.L',live);
  b.wire('U1.N','Q1.N',neutral);
  for(let i=1;i<=3;i++){
    const x=1090+(i-1)*270,s='S'+i,e='E'+i;
    button(b,s,x,192,'Treppenlicht');
    lamp(b,e,x,756,true);
    b.wire('F1.2',s+'.13',live);
    b.wire(s+'.14','Q1.'+(threeWire?'OUT':'T'),switched);
    b.wire('Q1.OUT',e+'.L',switched);
  }
  verteilen(b.project,'F1.2','X1',412,756,'L1');
  verteilen(b.project,'U1.N','X2',56,756,'N');
  if(threeWire) verteilen(b.project,'Q1.OUT','X3',779,756);
  return b.project;
}

function reversing() {
  const project=verteilen(structuredClone(savedSchuetzExamples['07']),'S1.22','X1',1510,790);
  return separateCircuits(project,2090,600,{
    U1:[56,215],F1:[414,215],Q1:[760,215],Q2:[1090,215],F3:[1420,215],M1:[1750,215],
    G1:[56,940],F2:[300,940],S1:[520,940],X1:[770,1040],S2:[1000,940],S3:[1240,940],Q2H:[1490,1040],Q1H:[1750,1040]
  });
}

// F1 sichert wie im Originalplan den ganzen Steuerstromkreis.
function delayedStart() {
  const project=structuredClone(savedSchuetzExamples['09']);
  for(const w of project.wires) if(w.a==='G1.+24') w.a='F1.2';
  breaker({part:(id,type,x,y,fields) => project.modules.push({id,type,x,y,...fields})},'F1',270,192);
  project.wires.push({a:'G1.+24',b:'F1.1',color:control});
  return project;
}

// Die Leuchte heißt im Originalplan E1. S2 liegt dort parallel zu S1.
function timerLesson(id) {
  const project=umbenennen(structuredClone(savedSchuetzExamples[id]),{P1:'E1'});
  for(const m of project.modules) if(m.type==='note') m.noteText=m.noteText.replace(/\bP1\b/,'E1').replace('S1 drücken','S1 oder S2 drücken');
  const s1=project.modules.find(m=>m.id==='S1');
  project.modules.push({...s1,id:'S2',y:s1.y+400,z:20});
  project.wires.push({a:'S1.13',b:'S2.13',color:control},{a:'S1.14',b:'S2.14',color:control});
  return project;
}

export const schuetzExamples = [
  ['01','SCHÜTZ-01 · Steuer- und Hauptstromkreis',first],
  ['02','SCHÜTZ-02 · Motorstarter mit Motorschutz',()=>starter('02','Motorstarter mit Motorschutz',true,true)],
  ['04','SCHÜTZ-04 · Tippbetrieb',()=>starter('04','Tippbetrieb',false)],
  ['05','SCHÜTZ-05 · Selbsthaltung',()=>starter('05','Selbsthaltung',true)],
  ['06','SCHÜTZ-06 · Lampenverriegelung',lights],
  ['07','SCHÜTZ-07 · Wendeschütz',reversing],
  ['08-ein','SCHÜTZ-08 · Einschaltverzögert',()=>timerLesson('08-ein')],
  ['08-aus','SCHÜTZ-08 · Ausschaltverzögert',()=>timerLesson('08-aus')],
  ['08-kombiniert','SCHÜTZ-08 · Ansprech- und rückfallverzögert',()=>timerLesson('08-kombiniert')],
  ['08-blink','SCHÜTZ-08 · Blinkfunktion (2 Hz)',()=>timerLesson('08-blink')],
  ['09','SCHÜTZ-09 · Verzögertes Einschalten',delayedStart],
  ['10','SCHÜTZ-10 · Stern-Dreieck',starDelta],
  ['11-drei','SCHÜTZ-11 · Treppenlicht Dreileiter',()=>staircase(true)],
  ['11-vier','SCHÜTZ-11 · Treppenlicht Vierleiter',()=>staircase(false)]
];
