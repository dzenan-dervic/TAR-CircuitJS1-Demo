// Projekte, Wiederherstellung und Undo verwenden dasselbe gespeicherte Datenformat.
import {schuetzExamples} from './schuetztechnik.js?v=schuetz-10-steuerung';
import {changeoverWithBoxes, crossWithBoxes, wiringExamples} from './unterricht-aufbauten.js?v=wechsel-dosen';

import {referenceCircuits, circuitOf, hasInstallationPlan} from '../schuetz-katalog.js';
import {boardControl, planName, referenceControls} from './originalplan-bedienung.js?v=wechsel-dosen';
import {checkProject, MAX_BYTES, projectFileName, ProjectFileError, readProject} from './projektdatei.js?v=grenzen';


// Bei diesen Beispielen zeigt die linke Seite den Live-Plan statt der Originalvorlage.
const LIVE_PLAN_STORE = 'werkstatt:live-plan:v1';

export function createProject(ctx) {
  let bound = false;
  let referenceExample = null;
  let referenceApi = null;
  let referenceMode = null;
  const livePlans = new Set();
  if (!ctx.config.skipStore) {
    try { JSON.parse(localStorage.getItem(LIVE_PLAN_STORE)).filter(id => referenceCircuits.has(id)).forEach(id => livePlans.add(circuitOf(id))); } catch {}
  }
  const withJunctionBox = [
    ['inst-05-dose','INST-05 · Wechselschaltung mit Abzweigdosen',changeoverWithBoxes],
    ['inst-kreuz-dose','Installation · Kreuzschaltung mit Abzweigdosen',crossWithBoxes],
  ].flatMap(([id,title,create]) => [[id,title,() => create(title)],[id + '-plan',title,() => create(title)]]);
  const installationExamples = wiringExamples.flatMap(example =>
    [example, ...withJunctionBox.filter(([id]) => circuitOf(id) === example[0].replace('-plan','-dose') && example[0].endsWith('-plan'))]);
  const classroomExamples = [...schuetzExamples, ...installationExamples];
  const singleParts = new Map([
    ['contactor', [{id:'Q1', nomV:24, nomP:4}]],
    ['relay', [{id:'K1'}]],
    ['auxiliary', [{id:'Q1', type:'contactor', nomV:24, nomP:4}, {id:'Q1H', parent:'Q1', x:684, y:190}]],
    ['motor', [{id:'M1', nomV:24, nomP:50}]],
    ['overload', [{id:'F1'}]],
    ['terminal', [{id:'X1', terminalVersion:2, bridges:[], poles:6}]],
    ['rail', [{id:'X1'}]],
    ['lineardrive', [{id:'M1', nomV:24, nomP:50, slide:.5}]],
    ['voltmeter', [{id:'V1'}]],
    ['ammeter', [{id:'A1'}]],
  ]);
  let livePlanView = '';
  let livePlanMode = null;
  let fitLivePlan = false;
  let unlockLivePlan = false;
  const controls = new Map();
  let wasHidden = false;
  let savedContent = null;
  let savedPacked = null;
  let backup = null;
  let damaged = null;
  let storageFailed = false;
  let fileRequest = 0;

  function sendControl(method, id, value) {
    const key = method + ':' + id;
    if (controls.get(key) === value) return;
    referenceApi.reference[method](id, value);
    controls.set(key, value);
  }

  function livePlanShown() {
    return ctx.state.viewMode === 'compare' && livePlans.has(circuitOf(referenceExample));
  }

  // Der Live-Plan hat ein eigenes Schloss. CircuitJS schließt es, sobald die Spannung eingeschaltet wird.
  function syncLivePlan() {
    const mode = ctx.state.simMode;
    if (mode === 'aufbau' && livePlanMode !== 'aufbau') unlockLivePlan = true;
    livePlanMode = mode;
    if (!livePlanShown() || !ctx.state.engineOk) return;
    const {contentWindow, contentDocument} = ctx.dom.$('#circuitFrame');
    if (unlockLivePlan && mode === 'aufbau') {
      unlockLivePlan = false;
      contentDocument.querySelector('.egtLayoutLockButton-locked')?.click();
    }
    if (fitLivePlan) {
      fitLivePlan = false;
      // Erst nach dem Größenwechsel des Rahmens kennt CircuitJS die neue Zeichenfläche.
      setTimeout(() => { if (livePlanShown()) contentWindow.CircuitJS1.reference.fit(); }, 150);
    }
  }

  function toggleLivePlan() {
    if (!referenceExample) return;
    const live = !livePlans.has(circuitOf(referenceExample));
    if (live) livePlans.add(circuitOf(referenceExample));
    else livePlans.delete(circuitOf(referenceExample));
    if (!ctx.config.skipStore) {
      try { localStorage.setItem(LIVE_PLAN_STORE, JSON.stringify([...livePlans])); } catch {}
    }
    unlockLivePlan = live;
    renderReference();
    ctx.services.editor.say(!live ? 'Originalvorlage. Dein Aufbau auf der Montageplatte bleibt unverändert.'
      : 'Live-Schaltplan aus deinem Aufbau, anders angeordnet als die Vorlage. '
        + (ctx.state.simMode === 'aufbau' ? 'Leitungen lassen sich auf beiden Seiten ziehen.' : 'Zum Verdrahten in Aufbau wechseln.'));
  }

  // Tauscht nur die Zeichnung. Aufbau, Verlauf und Betrieb der Montageplatte bleiben unberührt.
  function showDrawing(plan) {
    const next = circuitOf(referenceExample) + (plan ? '-plan' : '');
    if (next === referenceExample || !referenceCircuits.has(next)) return;
    referenceExample = next;
    renderReference();
    schedulePersist();
  }

  function syncReference(reset = false) {
    syncLivePlan();
    if (!referenceApi) return;
    const mode = ctx.state.latchedFault ? 'aufbau' : ctx.state.simMode;
    const visible = ctx.state.viewMode === 'compare' && !livePlanShown();
    if (reset || (mode === 'aufbau' && referenceMode !== 'aufbau')) {
      referenceApi.reference.reset();
      controls.clear();
    }
    if (!visible) {
      if (referenceApi.isRunning()) referenceApi.setSimRunning(false);
      wasHidden = true;
      referenceMode = mode;
      return;
    }
    for (const control of referenceControls(referenceExample, ctx.state.modules, ctx.state.lastSnap?.protections)) sendControl(...control);
    if (wasHidden && mode !== 'aufbau') {
      const snap = ctx.services.simulation.readEngineSnap();
      for (const [id,coil] of Object.entries(snap?.coils || {})) {
        if (!snap.timers?.[id]) referenceApi.reference.resumeRelay(planName(referenceExample, id, ctx.state.modules), coil.energized, coil.energized, 0);
      }
      for (const [id,timer] of Object.entries(snap?.timers || {})) {
        const elapsed = timer.waiting ? Math.max(0, timer.duration - timer.remaining) : 0;
        referenceApi.reference.resumeRelay(planName(referenceExample, id, ctx.state.modules), timer.powered, timer.on, elapsed);
      }
    }
    wasHidden = false;
    if (referenceApi.isRunning() !== (mode === 'betrieb')) referenceApi.setSimRunning(mode === 'betrieb');
    referenceMode = mode;
  }

  function controlAt(event) {
    const bounds = ctx.dom.$('#referenceViewport').getBoundingClientRect();
    const hit = referenceApi?.reference.controlAt?.(event.clientX - bounds.left, event.clientY - bounds.top);
    if (!hit) return null;
    const [kind, id, part] = hit.split('|');
    const target = boardControl(referenceExample, {kind, id, part: Number(part)}, ctx.state.modules);
    const module = target && ctx.state.modules.find(m => m.id === target.id && target.types.includes(m.type));
    return {kind, id, module};
  }

  // Bedient wird immer das Gerät der Montageplatte. Die Vorlage folgt über syncReference, dadurch entsteht keine Schleife.
  function operateReference({id, module}) {
    const {editor, simulation} = ctx.services;
    if (ctx.state.latchedFault) editor.say('Zuerst den Fehler beheben und Reset drücken.');
    else if (ctx.state.simMode === 'aufbau') editor.say('Zum Bedienen von ' + id + ' oben Betrieb einschalten.');
    else if (ctx.state.simMode === 'paused') editor.say('Die Simulation ist eingefroren. Zum Bedienen fortsetzen.');
    else if (!module) editor.say(id + ' hat auf der Montageplatte kein passendes Gerät.');
    else if (module.type === 'breaker') {
      simulation.operateProtection(module, module.protectionTripped ? 'reset' : module.protectionOn ? 'off' : 'on');
    } else if (module.type === 'overload') simulation.operateOverload(module, simulation.overloadTripped(module) ? 'reset' : 'test');
    else if (module.type === 'changeover' || module.type === 'crossover') editor.toggleInstallationSwitch(module);
    else if (module.latching) editor.setTaster(module, !module.pressed);
    else {
      editor.setTaster(module, true);
      syncReference();
      // Heißt der gedrückte Taster links anders als sein Partner, soll auch er sich bewegen.
      const ownContact = referenceControls(referenceExample, ctx.state.modules).every(([, target]) => target !== id);
      if (ownContact) referenceApi.reference.setPressed(id, true);
      const api = referenceApi;
      return () => {
        if (ownContact) api.reference.setPressed(id, false);
        if (ctx.state.modules.includes(module)) editor.setTaster(module, false);
        syncReference();
      };
    }
    syncReference();
    return null;
  }

  function renderReference() {
    const circuit = referenceCircuits.get(referenceExample);
    const live = livePlanShown();
    const show = ctx.state.viewMode === 'compare' && Boolean(circuit) && !live;
    ctx.dom.$('#planHeader').hidden = !show && !live;
    ctx.dom.$('#referenceLabel').textContent = live ? 'Live-Schaltplan · mit der Montageplatte verbunden' : 'Originalvorlage · im Betrieb bedienbar';
    const lock = ctx.dom.$('#planLock');
    lock.querySelector('span').textContent = live ? 'Originalvorlage' : 'Entsperren';
    lock.querySelector('.plan-shackle').setAttribute('d', live ? 'M8 10V7a4 4 0 018 0' : 'M8 10V7a4 4 0 018 0v3');
    lock.title = live ? 'Die gesperrte Originalvorlage wieder anzeigen' : 'Schaltplan entsperren und auf beiden Seiten gleichzeitig arbeiten';
    const drawings = ctx.dom.$('#planDrawings');
    drawings.hidden = live || !hasInstallationPlan(referenceExample);
    const isPlan = circuitOf(referenceExample) !== referenceExample;
    ctx.dom.$('#drawingPlan').setAttribute('aria-pressed', String(isPlan));
    ctx.dom.$('#drawingFull').setAttribute('aria-pressed', String(!isPlan));
    const view = live ? circuitOf(referenceExample) : '';
    if (view !== livePlanView) {
      livePlanView = view;
      fitLivePlan = live;
      if (live) unlockLivePlan = true;
    }
    ctx.dom.$('#referencePane').hidden = !show;
    const engineFrame = ctx.dom.$('#circuitFrame');
    engineFrame.inert = show;
    engineFrame.setAttribute('aria-hidden', String(show));
    const frame = ctx.dom.$('#referenceFrame');
    if (!circuit) {
      frame.onload = null;
      if (frame.hasAttribute('src')) frame.removeAttribute('src');
      referenceApi = null;
      return;
    }
    const params = new URLSearchParams({
      startCircuit: circuit, lang: 'de', IECGates: 'true', running: 'false',
      editable: 'false', hideMenu: 'true', hideSidebar: 'true', hideInfoBox: 'true',
      autoSave: 'false', v: 'abzweigmarkierung'
    });
    const url = 'circuitjs.html?' + params;
    if (frame.getAttribute('src') === url) { syncReference(); return; }
    referenceApi = null;
    referenceMode = null;
    if (live) {
      // Die Vorlage wird erst geladen, wenn sie gebraucht wird.
      frame.onload = null;
      if (frame.hasAttribute('src')) frame.removeAttribute('src');
      syncLivePlan();
      return;
    }
    // Wird die Vorlage im Betrieb geladen, übernimmt sie die laufenden Schützzustände.
    wasHidden = true;
    controls.clear();
    frame.onload = () => {
      const document = frame.contentDocument;
      function connect(attemptsLeft) {
        if (frame.getAttribute('src') !== url || frame.contentDocument !== document) return;
        const api = frame.contentWindow.CircuitJS1;
        if (api?.reference?.prepare()) {
          referenceApi = api;
          syncReference();
        } else if (attemptsLeft > 0) {
          setTimeout(() => connect(attemptsLeft - 1), 100);
        }
      }
      connect(100);
    };
    frame.src = url;
  }

  function data(){return {modules:ctx.state.modules.map(({el,pressed,...m})=>m),wires:ctx.state.wires.map(w=>({...w})),powered: ctx.state.powered,view:{x:ctx.state.camera.x,y:ctx.state.camera.y,scale: ctx.state.scale},referenceExample};}
  function pack(payload) { return JSON.stringify({v:1, savedAt:Date.now(), payload}); }
  function store(suffix, text) {
    if (ctx.config.skipStore) return false;
    try { localStorage.setItem(ctx.config.STORE_KEY + suffix, text); return true; } catch { return false; }
  }
  function persist() {
    if (ctx.state.booting || (ctx.state.startupBlank && !ctx.state.modules.length && !ctx.state.wires.length)) return;
    const payload = data();
    const content = JSON.stringify(payload);
    if (content === savedContent) return;
    const packed = pack(payload);
    ctx.state.recoveryMemory = packed;
    if (ctx.config.skipStore) return;
    const status = ctx.dom.$('#recoveryStatus');
    try {
      // Ein zweiter Tab kann inzwischen gespeichert haben. Sein Stand bleibt als letzter Stand erhalten.
      const current = localStorage.getItem(ctx.config.STORE_KEY);
      if (savedPacked !== null && current && current !== savedPacked) {
        setBackup(current);
        ctx.services.editor.say('Der Aufbau war auch in einem anderen Tab offen. Dessen Stand findest du unter Projekt → Letzten Stand wiederherstellen.');
      }
      localStorage.setItem(ctx.config.STORE_KEY, packed);
      savedContent = content;
      savedPacked = packed;
      storageFailed = false;
      status.textContent = 'Gesichert';
      status.title = 'Im Browser gespeichert. Speichern lädt den Aufbau als Datei herunter.';
      status.dataset.state = 'ok';
    } catch {
      status.textContent = 'Nicht im Browser gespeichert';
      status.title = '';
      status.dataset.state = 'fehler';
      if (!storageFailed) showFileMessage('Der Browser kann deinen Aufbau nicht speichern', '', ['Der Browserspeicher ist voll oder gesperrt.'],
        'Speichere den Aufbau als Datei, bevor du die Seite schließt.', ['Als Datei speichern', saveProjectFile]);
      storageFailed = true;
    }
  }
  function setBackup(packed) {
    backup = packed;
    store(':vorher', packed);
    ctx.dom.$('#restoreProject').disabled = false;
  }
  // Ersetzt den ganzen Aufbau. Schlägt das fehl, steht danach wieder der vorherige da.
  function replaceBoard(next) {
    const before = data(), {history, future, startupBlank} = ctx.state;
    ctx.state.history = [...history];
    ctx.services.projekt.remember(true);
    ctx.state.startupBlank = false;
    try {
      restore(next);
    } catch (error) {
      ctx.state.history = history; ctx.state.future = future; ctx.state.startupBlank = startupBlank;
      ctx.dom.board.querySelectorAll('.module').forEach(el => el.remove());
      ctx.state.modules = []; ctx.state.wires = []; // Halb aufgebaute Bauteile lassen sich nicht zeichnen.
      restore(before);
      ctx.services.projekt.paintHistory();
      throw error;
    }
    if (before.modules.length || before.wires.length) setBackup(pack(before));
  }
  function schedulePersist(){if(ctx.state.booting)return;clearTimeout(ctx.state.persistTimer);ctx.state.persistTimer=setTimeout(ctx.services.projekt.persist,400);}
  function loadStored(suffix = '') {
    if (ctx.config.skipStore) return null;
    let text = null;
    try { text = localStorage.getItem(ctx.config.STORE_KEY + suffix); } catch {}
    if (!suffix) savedPacked = text || '';
    if (!text) return null;
    try {
      const payload = checkProject(JSON.parse(text));
      return payload;
    } catch (error) {
      if (suffix) return null;
      // Der beschädigte Stand bleibt liegen, bis er als Datei gesichert ist.
      store(':beschaedigt', text);
      damaged = {text, problems: error instanceof ProjectFileError ? error.problems : ['Die gespeicherten Daten sind unvollständig.']};
      return null;
    }
  }
  function paintHistory(){ctx.dom.$('#undo').disabled=!ctx.state.history.length;ctx.dom.$('#redo').disabled=!ctx.state.future.length;}
  // Schaltstellungen gehören zur Bedienung. Rückgängig lässt sie stehen.
  const OPERATION = ['protectionOn','protectionTripped','protectionReason','pendingProtection','protectionSent','selection','latched','slide','linealDir','potPosition'];
  function keepOperation(d) {
    for (const m of d.modules) {
      const now = ctx.state.modules.find(x => x.id === m.id && x.type === m.type);
      if (now) for (const key of OPERATION) if (now[key] === undefined) delete m[key]; else m[key] = now[key];
    }
  }
  // whole: Der Schritt ersetzt den ganzen Aufbau, dann kommen auch die Schaltstellungen aus dem Verlauf.
  function remember(whole){ctx.state.history.push(JSON.stringify({...ctx.services.projekt.data(),...(whole===true?{whole}:{})}));if(ctx.state.history.length>60)ctx.state.history.shift();ctx.state.future=[];ctx.services.projekt.paintHistory();}
  function stepHistory(from,to){
    if(!from.length)return;
    const next=JSON.parse(from.at(-1));
    if((next.whole||ctx.services.projekt.electricalKey(next)!==ctx.services.projekt.electricalKey(ctx.services.projekt.data()))&&!ctx.services.simulation.requestElectricalEdit(()=>ctx.services.projekt.stepHistory(from,to)))return;
    const snap=JSON.parse(from.pop());
    if(circuitOf(snap.referenceExample)===circuitOf(referenceExample))snap.referenceExample=referenceExample;
    const {whole} = snap;delete snap.whole;
    if(!whole)keepOperation(snap);
    to.push(JSON.stringify({...ctx.services.projekt.data(),whole}));
    if(to.length>60)to.shift();
    if(!whole&&ctx.services.projekt.electricalKey(snap)===ctx.services.projekt.electricalKey(ctx.services.projekt.data()))ctx.services.projekt.applyLayout(snap);
    else ctx.services.projekt.restore(snap,true);
    ctx.services.projekt.paintHistory();
  }
  function migrateJunctions(data){
    if(!(data.modules||[]).some(m=>m.type==='junction'&&m.junctionVersion!==2))return data;
    const reserved=new Set(data.modules.map(m=>m.id)),keys=new Map(),result=[];
    for(const item of data.modules){
      if(item.type!=='junction'||item.junctionVersion===2){result.push({...item});continue;}
      result.push({...item,junctionVersion:2,boxWidth:390,boxHeight:780,z:0});
      for(const [row,group] of ['L','N','PE','A','B'].entries()){
        let n=1;while(reserved.has('X'+n))n++;const id='X'+n;reserved.add(id);
        result.push({id,type:'connector',ports:5,x:item.x+42,y:item.y+90+row*140,locked:!!item.locked,description:group});
        for(let pin=1;pin<=5;pin++)keys.set(item.id+'.'+group+'.'+pin,id+'.'+pin);
      }
    }
    const rewrite=key=>keys.get(key)||key;
    return {...data,modules:result.map(m=>({...m,probeRed:rewrite(m.probeRed),probeBlack:rewrite(m.probeBlack),...(m.measuredWire?{measuredWire:{...m.measuredWire,a:rewrite(m.measuredWire.a),b:rewrite(m.measuredWire.b)}}:{})})),wires:(data.wires||[]).map(w=>({...w,a:rewrite(w.a),b:rewrite(w.b)}))};
  }
  function copyPackage(m){return ctx.services.projekt.copySelection([m]);}
  function copySelection(items=ctx.services.editor.selection()){
    const ids=new Set(items.map(m=>m.id));
    items.filter(m=>m.type==='auxiliary').forEach(m=>ids.add(m.parent));
    ctx.state.modules.filter(m=>ids.has(m.parent)).forEach(m=>ids.add(m.id));
    const selected=ctx.state.modules.filter(m=>ids.has(m.id));
    return JSON.parse(JSON.stringify({modules:selected.map(({el,pressed,...m})=>m),wires:ctx.state.wires.filter(w=>ids.has(w.a.split('.')[0])&&ids.has(w.b.split('.')[0]))}));
  }
  function pastePackage(pack,offset=40){
    if(pack)pack=ctx.services.projekt.migrateJunctions(pack);
    const items=pack?.modules;if(!items?.length||!ctx.services.editor.roomFor(items.length,pack.wires?.length))return;
    if(items.some(ctx.services.simulation.electricalModule)&&!ctx.services.simulation.requestElectricalEdit(()=>ctx.services.projekt.pastePackage(pack,offset)))return;
    ctx.services.projekt.remember();ctx.services.editor.cancel();
    const ids=new Map(),reserved=ctx.services.editor.usedTags();
    items.filter(m=>m.type!=='auxiliary').forEach(m=>{
      const prefix=m.id.match(/^[A-Za-z]+/)?.[0]||ctx.services.editor.defaultPrefix(m.type);let n=1;while(reserved.has(prefix+n)||reserved.has(prefix+n+'H'))n++;
      ids.set(m.id,prefix+n);reserved.add(prefix+n);reserved.add(prefix+n+'H');
    });
    items.filter(m=>m.type==='auxiliary').forEach(m=>ids.set(m.id,ids.get(m.parent)+'H'));
    const clones=items.map(item=>{
      const clone=ctx.services.editor.defaultNom(JSON.parse(JSON.stringify(item)));clone.id=ids.get(item.id);if(clone.parent)clone.parent=ids.get(item.parent);
      if(ctx.services.editor.isCombinedTaster(clone)){
        let n=1;while(reserved.has('P'+n))n++;clone.pilotTag='P'+n;reserved.add(clone.pilotTag);
      }
      Object.assign(clone,{pressed:false,latched:false,locked:false,protectionTripped:false,protectionReason:0,probeRed:null,probeBlack:null,measuredWire:null});delete clone.z;
      ctx.state.modules.push(clone);ctx.services.editor.renderModule(clone);return {m:clone,x:item.x,y:item.y};
    });
    ctx.services.editor.moveEntries(clones,offset,offset);
    const rewrite=key=>{const dot=key.indexOf('.');return ids.get(key.slice(0,dot))+key.slice(dot);};
    const dx=clones[0].m.x-clones[0].x,dy=clones[0].m.y-clones[0].y;
    const pastedWires=ctx.services.editor.normalizeSocketWires((pack.wires||[]).map(w=>({...w,a:rewrite(w.a),b:rewrite(w.b),...(Array.isArray(w.route)?{route:w.route.map(p=>[p[0]+dx,p[1]+dy])}:{})})));
    ctx.state.wires.push(...pastedWires);
    ctx.services.editor.setSelection(clones.map(({m})=>m.id),clones[0].m.id);ctx.services.simulation.update();ctx.services.editor.reveal(clones[0].m);ctx.services.editor.say(clones.length+' Bauteile mit '+pastedWires.length+' internen Leitungen eingefügt.');
  }
  function restore(d,keepMode){
    clearTimeout(ctx.state.liveTimer);
    d=ctx.services.projekt.migrateJunctions(d);
    referenceExample = referenceCircuits.has(d.referenceExample) ? d.referenceExample : null;
    renderReference();
    ctx.services.editor.cancel();ctx.services.editor.closeDevMenu();
    ctx.dom.board.querySelectorAll('.module').forEach(e=>e.remove());
    ctx.state.modules=d.modules.map(m=>ctx.services.editor.defaultNom({...m,pressed:!!m.latched}));
    ctx.services.editor.assignPilotTags(ctx.state.modules);
    ctx.state.wires=ctx.services.editor.normalizeSocketWires(d.wires);
    if(keepMode)ctx.state.powered=ctx.services.simulation.liveMode();
    else{ctx.state.powered=false;ctx.state.simMode='aufbau';}
    syncReference(true);
    ctx.state.lastImportedSig='';ctx.state.lastSnap=null;
    ctx.state.states={};ctx.state.nextZ=2;ctx.state.modules.forEach(ctx.services.editor.renderModule);
    ctx.state.selectedIds=new Set([...ctx.state.selectedIds].filter(id=>ctx.state.modules.some(m=>m.id===id)));
    if(!ctx.state.modules.some(m=>m.id===ctx.state.selectedId))ctx.state.selectedId=[...ctx.state.selectedIds].at(-1)||ctx.state.modules.find(m=>m.type==='contactor')?.id||null;
    if(!ctx.state.selectedIds.size&&ctx.state.selectedId)ctx.state.selectedIds.add(ctx.state.selectedId);
    const hadEngine=ctx.state.engineOk;ctx.state.engineOk=false;
    ctx.services.simulation.update();
    ctx.state.engineOk=hadEngine;
    if(ctx.state.engineOk||ctx.state.engineImportError){clearTimeout(ctx.state.syncTimer);ctx.services.simulation.syncEngine(true);}
    if(d.view&&Number.isFinite(d.view.scale)&&Number.isFinite(d.view.x)&&Number.isFinite(d.view.y)){ctx.state.scale=Math.max(.15,Math.min(2.5,d.view.scale));ctx.state.camera={x:d.view.x,y:d.view.y};ctx.services.editor.applyView();ctx.state.viewReady=true;}
    else ctx.services.editor.layoutView();
  }
  function electricalKey(d){
    const mods=(d.modules||[]).filter(ctx.services.simulation.electricalModule).map(m=>{
      const rest=Object.assign({},m);
      for(const key of OPERATION)delete rest[key];
      if(ctx.services.editor.isCombinedTaster(m))rest.latching=!!m.latching;
      delete rest.x;delete rest.y;delete rest.z;delete rest.el;delete rest.pressed;delete rest.description;delete rest.subtitle;delete rest.labelColor;delete rest.buttonColor;delete rest.signalColor;delete rest.titleLines;delete rest.locked;delete rest.showBanner;delete rest.noteText;delete rest.noteStyle;delete rest.noteTone;delete rest.noteTitleTone;delete rest.noteSize;delete rest.noteWidth;delete rest.noteHeight;
      if(m.type==='rail'&&m.railPotential)rest.railPotential=true;
      return JSON.stringify(rest,Object.keys(rest).sort());
    }).sort();
    const links=(d.wires||[]).map(w=>w.a<w.b?w.a+'~'+w.b:w.b+'~'+w.a).sort();
    return JSON.stringify({mods,links});
  }
  function applyLayout(d){
    const pair=w=>w.a<w.b?w.a+'~'+w.b:w.b+'~'+w.a,layout=new Map((d.wires||[]).map(w=>[pair(w),w]));
    referenceExample = referenceCircuits.has(d.referenceExample) ? d.referenceExample : null;
    renderReference();
    const byId=new Map(d.modules.map(m=>[m.id,m]));
    ctx.state.modules=ctx.state.modules.filter(m=>{if(!byId.has(m.id)&&!ctx.services.simulation.electricalModule(m)){m.el.remove();return false;}return true;});
    d.modules.filter(m=>!ctx.services.simulation.electricalModule(m)&&!ctx.state.modules.some(x=>x.id===m.id)).forEach(m=>{const restored=ctx.services.editor.defaultNom({...m,pressed:!!m.latched});ctx.state.modules.push(restored);ctx.services.editor.renderModule(restored);});
    ctx.state.selectedIds=new Set([...ctx.state.selectedIds].filter(id=>byId.has(id)));ctx.state.selectedId=[...ctx.state.selectedIds].at(-1)||null;
    ctx.state.modules.forEach(m=>{
      const prev=byId.get(m.id);
      if(!prev||!m.el)return;
      m.x=prev.x;m.y=prev.y;
      m.description=prev.description||'';m.subtitle=typeof prev.subtitle==='string'?prev.subtitle:null;m.labelColor=prev.labelColor;m.buttonColor=prev.buttonColor;m.signalColor=prev.signalColor;m.titleLines=prev.titleLines||2;m.latching=!!prev.latching;m.locked=!!prev.locked;for(const key of ['noteText','noteStyle','noteTone','noteTitleTone','noteSize','noteWidth','noteHeight','boxWidth','boxHeight','junctionVersion','showBanner','railPotential'])m[key]=prev[key];
      if(ctx.services.editor.isMeter(m)){m.probeRed=prev.probeRed||null;m.probeBlack=prev.probeBlack||null;m.measuredWire=prev.measuredWire||null;}
      ctx.services.editor.remount(m);
      if(Number.isFinite(prev.z)){m.z=prev.z;m.el.style.zIndex=prev.z;}
      ctx.services.editor.position(m);
    });
    ctx.state.nextZ=Math.max(ctx.state.nextZ,...ctx.state.modules.map(m=>(m.z||0)+1));
    ctx.state.wires.forEach(wire=>{const w=layout.get(pair(wire));if(!w)return;Object.assign(wire,{a:w.a,b:w.b,color:w.color});if(Array.isArray(w.route)&&w.route.every(p=>Array.isArray(p)&&p.length===2&&p.every(Number.isFinite)))wire.route=w.route.map(p=>[...p]);else delete wire.route;});
    if(d.view&&Number.isFinite(d.view.scale)&&Number.isFinite(d.view.x)&&Number.isFinite(d.view.y)){
      ctx.state.scale=Math.max(.15,Math.min(2.5,d.view.scale));
      ctx.state.camera={x:d.view.x,y:d.view.y};
      ctx.services.editor.applyView();
      ctx.state.viewReady=true;
    }
    ctx.services.editor.renderComponents();ctx.services.editor.draw();
    ctx.services.projekt.schedulePersist();
  }
  function initial(){
    const result=[{id:'G1',type:'psu',x:60,y:120,voltage:24}];
    [268,740,1212].forEach((x,i)=>{const id='Q'+(i+1);result.push({id,type:'contactor',x,y:109,nomV:24,nomP:4},{id:id+'H',type:'auxiliary',parent:id,x:x+264,y:179});});
    result.push({id:'S1',type:'start',x:334,y:526},{id:'S2',type:'stop',x:660,y:526},{id:'M1',type:'motor',x:1280,y:526,nomV:24,nomP:50});
    result.push({id:'M2',type:'lineardrive',x:268,y:975,nomV:24,nomP:50,slide:.5});
    return {modules:result,wires:[],powered:true};
  }
  function selfHoldingBoard() {
    const demo = initial();
    const pairs = [
      ['G1.+24','S2.21','#bb4234'],
      ['S2.22','S1.13'],
      ['S1.14','Q1.A1'],
      ['Q1.A2','G1.0V','#347caa'],
      ['S1.13','Q1H.53'],
      ['S1.14','Q1H.54'],
      ['G1.+24','Q1.1','#bb4234'],
      ['Q1.2','M1.+'],
      ['M1.−','G1.0V','#347caa']
    ];
    const wiredModules = new Set(pairs.flatMap(([a,b]) => [a.split('.')[0], b.split('.')[0]]));
    demo.modules = demo.modules.filter(module => wiredModules.has(module.id));
    demo.wires = pairs.map(([a,b,color = '#d2ae27']) => ({a,b,color}));
    return demo;
  }
  function reversingBoard(){
    const modules=[
      {id:'G1',type:'psu',x:48,y:80,voltage:24,description:'24 V für Steuerung und Anker'},
      {id:'S0',type:'stop',x:280,y:110,description:'Halt'},
      {id:'S1',type:'start',x:500,y:110,description:'Rechtslauf'},
      {id:'S2',type:'start',x:720,y:110,description:'Linkslauf'},
      {id:'Q1',type:'contactor',x:48,y:540,nomV:24,nomP:4,description:'Rechtslauf'},
      {id:'Q1H',type:'auxiliary',parent:'Q1',x:312,y:610,description:'Selbsthaltung 53-54, Öffner 61-62 sperrt links'},
      {id:'Q2',type:'contactor',x:560,y:540,nomV:24,nomP:4,description:'Linkslauf'},
      {id:'Q2H',type:'auxiliary',parent:'Q2',x:824,y:610,description:'Selbsthaltung 53-54, Öffner 61-62 sperrt rechts'},
      {id:'M1',type:'motor',x:1100,y:590,nomV:24,nomP:50,description:'Polwender über Q1 und Q2'}
    ];
    const pairs=[
      ['G1.+24','S0.21','#bb4234'],
      ['S0.22','S1.13','#bb4234'],['S0.22','Q1H.53','#bb4234'],
      ['S1.14','Q2H.61','#bb4234'],['Q1H.54','Q2H.61','#bb4234'],
      ['Q2H.62','Q1.A1','#bb4234'],['Q1.A2','G1.0V','#347caa'],
      ['S0.22','S2.13','#bb4234'],['S0.22','Q2H.53','#bb4234'],
      ['S2.14','Q1H.61','#bb4234'],['Q2H.54','Q1H.61','#bb4234'],
      ['Q1H.62','Q2.A1','#bb4234'],['Q2.A2','G1.0V','#347caa'],
      ['G1.+24','Q1.1','#bb4234'],['Q1.2','M1.+','#bb4234'],
      ['G1.0V','Q1.3','#347caa'],['Q1.4','M1.−','#347caa'],
      ['G1.+24','Q2.1','#384540'],['Q2.2','M1.−','#384540'],
      ['G1.0V','Q2.3','#347caa'],['Q2.4','M1.+','#347caa']
    ];
    return {modules,wires:pairs.map(([a,b,c])=>({a,b,color:c})),powered:true};
  }
  function projectDocument(){const d=ctx.services.projekt.data();return {kind:'schuetzwerkstatt',schema:1,savedAt:new Date().toISOString(),modules:d.modules,wires:d.wires,view:d.view,referenceExample:d.referenceExample};}
  function download(text, name) {
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([text], {type:'application/json'}));
    a.download = name;
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 10000);
  }
  function saveProjectFile(){
    const title = classroomExamples.find(([id]) => id === referenceExample)?.[1];
    const name = projectFileName(title);
    download(JSON.stringify(ctx.services.projekt.projectDocument(),null,2), name);
    ctx.services.editor.say(name + ' liegt im Download-Ordner. Mit Projekt öffnen lädst du die Datei wieder.');
  }
  function showFileMessage(title, name, problems, hint, action) {
    const dialog = ctx.dom.$('#fileDialog'), list = ctx.dom.$('#fileDialogProblems'), button = ctx.dom.$('#fileDialogAction');
    ctx.dom.$('#fileDialogTitle').textContent = title;
    ctx.dom.$('#fileDialogName').textContent = name;
    ctx.dom.$('#fileDialogName').hidden = !name;
    list.replaceChildren(...problems.slice(0, 8).concat(problems.length > 8 ? [`und ${problems.length - 8} weitere Fehler`] : []).map(problem => {
      const item = document.createElement('li');
      item.textContent = problem;
      return item;
    }));
    ctx.dom.$('#fileDialogHint').textContent = hint;
    button.hidden = !action;
    if (action) { button.textContent = action[0]; button.onclick = () => { action[1](); dialog.close(); }; }
    if (!dialog.open) dialog.showModal();
  }
  function showFileError(name, error) {
    const known = error instanceof ProjectFileError;
    if (!known) console.error(error);
    showFileMessage('Datei wurde nicht geöffnet', name, known ? error.problems : ['Der Aufbau aus der Datei lässt sich nicht anzeigen.'],
      known ? error.hint : 'Dein bisheriger Aufbau ist unverändert. Speichere das Projekt am ursprünglichen Rechner noch einmal.');
  }
  async function readProjectFile(file){
    const request = ++fileRequest;
    let project;
    try {
      // Zu große Dateien gar nicht erst einlesen.
      if (file.size > MAX_BYTES) readProject({length: file.size});
      let bytes;
      try { bytes = new Uint8Array(await file.arrayBuffer()); }
      catch { throw new ProjectFileError(['Die Datei konnte nicht gelesen werden.'], 'Prüfe, ob sie noch vorhanden ist, und wähle sie erneut aus.'); }
      if (request !== fileRequest) return; // Inzwischen wurde eine andere Datei gewählt.
      project = readProject(bytes);
    } catch (error) {
      if (request === fileRequest) showFileError(file.name, error);
      return;
    }
    const load = () => {
      try { replaceBoard(project); } catch (error) { showFileError(file.name, error); return; }
      if (!project.view) ctx.services.editor.fit();
      ctx.dom.$('#projectMenu').open = false;
      persist();
      ctx.services.editor.say(`${file.name} geöffnet: ${project.modules.length} Bauteile, ${project.wires.length} Leitungen. Die Spannung ist aus.`);
    };
    if (project.wires.length > 60) {
      ctx.services.editor.say('Großer Aufbau, das Öffnen dauert einen Moment …');
      await new Promise(resolve => setTimeout(resolve, 50)); // Meldung zuerst anzeigen
      if (request !== fileRequest) return;
    }
    if (ctx.services.simulation.requestElectricalEdit(load)) load();
  }

  function bindEvents() {
    if (bound) return;
    bound = true;
    const viewport = ctx.dom.$('#referenceViewport');
    const planApi = () => livePlanShown() ? ctx.dom.$('#circuitFrame').contentWindow.CircuitJS1 : referenceApi;
    const zoomAtCenter = factor => {
      const frame = ctx.dom.$(livePlanShown() ? '#circuitFrame' : '#referenceFrame');
      planApi()?.reference.zoom(factor,frame.clientWidth/2,frame.clientHeight/2);
    };
    ctx.dom.$('#planLock').onclick = toggleLivePlan;
    ctx.dom.$('#referenceZoomIn').onclick = () => zoomAtCenter(1.25);
    ctx.dom.$('#referenceZoomOut').onclick = () => zoomAtCenter(0.8);
    ctx.dom.$('#referenceFit').onclick = () => planApi()?.reference.fit();
    viewport.addEventListener('wheel',event => {
      event.preventDefault();
      const bounds = viewport.getBoundingClientRect();
      const delta = event.deltaY * (event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? viewport.clientHeight : 1);
      referenceApi?.reference.zoom(Math.exp(-delta/400),event.clientX-bounds.left,event.clientY-bounds.top);
    },{passive:false});
    let pointer = null;
    viewport.addEventListener('pointerdown',event => {
      if(event.button !== 0 || pointer || !referenceApi) return;
      viewport.focus({preventScroll:true});
      viewport.setPointerCapture(event.pointerId);
      const control = controlAt(event);
      const operate = control && ctx.state.simMode === 'betrieb' && !ctx.state.latchedFault;
      pointer = {id:event.pointerId,x:event.clientX,y:event.clientY,startX:event.clientX,startY:event.clientY,control,operate};
      if(operate) pointer.release = operateReference(control);
    });
    viewport.addEventListener('pointermove',event => {
      if(!pointer) viewport.classList.toggle('over-control',Boolean(controlAt(event)?.module));
      if(pointer?.id !== event.pointerId || pointer.operate) return;
      referenceApi?.reference.pan(event.clientX-pointer.x,event.clientY-pointer.y);
      pointer.x = event.clientX;
      pointer.y = event.clientY;
    });
    // Ohne das markiert der Browser beim Ziehen Text und bricht den nächsten Tastendruck mit eigenem Drag-and-drop ab.
    viewport.addEventListener('mousedown',event => event.preventDefault());
    const endPointer = () => {
      const release = pointer?.release;
      pointer = null;
      release?.();
    };
    viewport.addEventListener('pointerup',event => {
      if(pointer?.id !== event.pointerId) return;
      const {control,operate,startX,startY} = pointer;
      endPointer();
      if(control && !operate && Math.hypot(event.clientX-startX,event.clientY-startY) < 5) operateReference(control);
    });
    for(const type of ['pointercancel','lostpointercapture']) viewport.addEventListener(type,event => {
      if(pointer?.id === event.pointerId) endPointer();
    });
    window.addEventListener('blur',endPointer);
    const arrows = new Map([['ArrowLeft',[36,0]],['ArrowRight',[-36,0]],['ArrowUp',[0,36]],['ArrowDown',[0,-36]]]);
    viewport.addEventListener('keydown',event => {
      event.stopPropagation();
      if(ctx.services.editor.handleHistoryShortcut(event))return;
      if(!referenceApi || event.ctrlKey || event.metaKey || event.altKey) return;
      const offset = arrows.get(event.key);
      if(offset) referenceApi.reference.pan(...offset);
      else if(event.key === '+' || event.key === '=') zoomAtCenter(1.25);
      else if(event.key === '-') zoomAtCenter(0.8);
      else return;
      event.preventDefault();
    });
    const examplesMenu = ctx.dom.$('#examplesMenu');
    const schuetzSubmenu = ctx.dom.$('#schuetzSubmenu');
    const examplesList = ctx.dom.$('#schuetzExamples');
    const wiringList = ctx.dom.$('#wiringExamples');
    const wiringSubmenu = ctx.dom.$('#wiringSubmenu');
    examplesMenu.addEventListener('toggle', () => {
      if (!examplesMenu.open) {
        schuetzSubmenu.open = false;
        if (wiringSubmenu) wiringSubmenu.open = false;
      }
    });
    const dialog = ctx.dom.$('#exampleDialog');
    const saveBeforeLoad = ctx.dom.$('#saveBeforeExample');
    let pendingExample = null;
    function requestExample(title,load) {
      const hasWork = ctx.state.modules.length > 0 || ctx.state.wires.length > 0;
      pendingExample = load;
      ctx.dom.$('#exampleDialogName').textContent = title;
      ctx.dom.$('#exampleDialogDescription').textContent = hasWork
        ? 'Die Schaltung ersetzt deinen aktuellen Aufbau. Du kannst ihn vorher als Projektdatei speichern.'
        : 'Die Schaltung wird auf der Montageplatte geöffnet.';
      if(ctx.services.simulation.liveMode()){
        ctx.dom.$('#exampleDialogDescription').textContent += ' Beim Laden wird die Spannung ausgeschaltet.';
      }
      saveBeforeLoad.hidden = !hasWork;
      examplesMenu.open = false;
      dialog.returnValue = '';
      dialog.showModal();
    }
    saveBeforeLoad.onclick = ctx.services.projekt.saveProjectFile;
    dialog.addEventListener('close', () => {
      const load = pendingExample;
      pendingExample = null;
      examplesMenu.querySelector('summary').focus();
      if(dialog.returnValue !== 'load' || !load) return;
      if(ctx.services.simulation.liveMode()) {
        ctx.services.simulation.setWorkMode('aufbau');
        if(ctx.services.simulation.liveMode()) return;
      }
      load();
    });
    ctx.dom.$('#drawingPlan').onclick = () => showDrawing(true);
    ctx.dom.$('#drawingFull').onclick = () => showDrawing(false);
    for (const [id, title, create] of classroomExamples) {
      if (id !== circuitOf(id)) continue; // Der Installationsschaltplan steht als Umschalter über der Zeichnung.
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'example-option';
      button.dataset.exampleId = id;
      const [code,name] = title.split(' · ');
      const badge = document.createElement('span');
      badge.className = 'example-code';
      badge.textContent = code;
      const label = document.createElement('span');
      label.textContent = name;
      button.append(badge,label);
      button.onclick = () => requestExample(title,() => {
        replaceBoard({...create(), referenceExample: id});
        ctx.services.editor.clearPick();
        ctx.services.editor.fit();
        ctx.services.editor.say(title + ' geladen. Betrieb einschalten.');
      });
      (installationExamples.some(([key]) => key === id) && wiringList ? wiringList : examplesList).append(button);
    }
    ctx.dom.$('#reversing').onclick=()=>{replaceBoard(ctx.services.projekt.reversingBoard());ctx.services.editor.say('Drehrichtungsumkehr geladen. Betrieb einschalten. S1 Rechtslauf, S2 Linkslauf. Der Öffner 61–62 des anderen Schützes sperrt die Gegenrichtung. S0 hält an.');};
    ctx.dom.$('#demo').onclick = () => {
      replaceBoard(selfHoldingBoard());
      ctx.services.editor.fit();
      ctx.services.editor.say('Selbsthaltung geladen. Betrieb einschalten, dann S1 starten, S2 unterbrechen.');
    };
    for (const id of ['reversing','demo']) {
      const button = ctx.dom.$('#'+id);
      const load = button.onclick;
      button.onclick = () => requestExample(button.textContent,load);
    }
    ctx.dom.$('#clearBoard').onclick=()=>{if(!ctx.state.modules.length&&!ctx.state.wires.length){ctx.services.editor.say('Montagefläche ist schon leer.');return;}if(!confirm('Montagefläche leeren?\nAlle Geräte und Leitungen werden entfernt.'))return;replaceBoard({modules:[],wires:[]});ctx.services.projekt.persist();ctx.services.editor.say('Montagefläche geleert.');};
    ctx.dom.$('#clear').onclick=()=>{if(!ctx.state.wires.length||!confirm('Alle '+ctx.state.wires.length+' Leitungen der Schaltung löschen? Die Bauteile bleiben erhalten.'))return;ctx.services.projekt.remember();ctx.services.editor.cancel();ctx.state.wires=[];ctx.services.simulation.update();ctx.services.simulation.noteWiringReset();ctx.dom.$('#projectMenu').open=false;};
    ctx.dom.$('#saveProject').onclick=ctx.services.projekt.saveProjectFile;
    ctx.dom.$('#openProject').onclick=()=>{ctx.dom.$('#projectFile').value='';ctx.dom.$('#projectFile').click();};
    ctx.dom.$('#restoreProject').onclick = () => {
      let saved;
      try { saved = checkProject(JSON.parse(backup)); } catch { return; }
      const load = () => {
        replaceBoard(saved);
        persist();
        ctx.services.editor.say('Letzten Stand wiederhergestellt. Der Aufbau von eben ist jetzt der letzte Stand.');
      };
      ctx.dom.$('#projectMenu').open = false;
      if (ctx.services.simulation.requestElectricalEdit(load)) load();
    };
    window.addEventListener('beforeunload', event => { if (storageFailed) event.preventDefault(); });
    ctx.dom.$('#projectFile').onchange=()=>{const file=ctx.dom.$('#projectFile').files&&ctx.dom.$('#projectFile').files[0];if(file)ctx.services.projekt.readProjectFile(file);};
    ctx.dom.$('#undo').onclick=()=>ctx.services.projekt.stepHistory(ctx.state.history,ctx.state.future);
    ctx.dom.$('#redo').onclick=()=>ctx.services.projekt.stepHistory(ctx.state.future,ctx.state.history);
    ['clearBoard','clear'].forEach(id=>{const button=ctx.dom.$('#'+id),action=button.onclick;button.onclick=e=>{if(ctx.services.simulation.requestElectricalEdit(()=>action(e)))action(e);};});
    window.addEventListener('pagehide',ctx.services.projekt.persist);
  }

  function loadInitial() {
    const query = new URLSearchParams(location.search);
    const requested = query.get('schaltung');
    const example = classroomExamples.find(([id]) => id === requested);
    const selfHolding = requested === 'selbsthaltung-dc';
    ctx.dom.$('#otherExamples').hidden = query.get('unterricht') === '1';
    // Ein Link auf ein einzelnes Bauteil (ek-sv) öffnet eine eigene Platte mit eigenem Speicherplatz.
    const partName = query.get('bauteil');
    const part = singleParts.get(partName);
    if (example || selfHolding) ctx.config.STORE_KEY += ':' + requested;
    else if (part) ctx.config.STORE_KEY += ':bauteil-' + partName;
    try { ctx.state.saved = JSON.parse(ctx.dom.$('#saved-state').textContent); } catch {}
    const embedded = Array.isArray(ctx.state.saved?.modules) ? ctx.state.saved : null;
    const stored = loadStored();
    // „Leere Platte“ gilt nur für die Werkstatt ohne Link auf ein Beispiel oder Bauteil.
    const blank = ctx.state.settings.start === 'leer' && !embedded && !example && !selfHolding && !part && !query.has('startaufbau');
    const recovered = blank ? null : stored;
    const partBoard = () => ({modules:part.map(m => ({type:partName, x:420, y:120, ...m})),wires:[],powered:false});
    const original = () => example ? {...example[2](), referenceExample:example[0]} : part ? partBoard() : selfHoldingBoard();
    const starter = example || selfHolding || part ? original() : query.has('startaufbau') ? ctx.services.projekt.initial() : null;
    const initial = embedded || recovered || starter;
    ctx.state.startupBlank = !initial;
    if (initial?.referenceExample) ctx.services.editor.setView('compare');
    restore(initial || {modules:[], wires:[], powered:false});
    if (initial && !initial.view) {
      ctx.services.editor.clearPick();
      ctx.services.editor.fit();
    }
    if (embedded && recovered) setBackup(pack(recovered));
    else if (blank && (stored?.modules.length || stored?.wires.length)) {
      setBackup(pack(stored));
      ctx.services.editor.say('Leere Platte geöffnet. Den vorherigen Aufbau findest du unter Projekt → Letzten Stand wiederherstellen.');
    } else { const previous = loadStored(':vorher'); if (previous) backup = pack(previous); }
    ctx.dom.$('#restoreProject').disabled = !backup;
    const template = ctx.dom.$('#restoreTemplate');
    template.hidden = !(example || selfHolding || part);
    template.onclick = () => {
      if (!confirm('Die Originalvorlage ersetzt deinen aktuellen Aufbau. Vorlage öffnen?')) return;
      replaceBoard(original());
      ctx.services.editor.fit();
      ctx.dom.$('#projectMenu').open = false;
      persist();
    };
    if (recovered && !embedded) ctx.services.editor.say('Gespeicherten Aufbau geöffnet. Die Originalvorlage findest du unter Projekt.');
    if (!ctx.config.skipStore) {
      try {
        const speed = localStorage.getItem(ctx.config.CURRENT_SPEED_STORE);
        if (speed !== null) ctx.services.editor.setCurrentSpeed(speed);
        if (localStorage.getItem(ctx.config.VOLT_STORE) === '1') ctx.services.editor.setShowVoltage(true);
        if (localStorage.getItem(ctx.config.CURRENT_STORE) === '1') ctx.services.editor.setShowCurrent(true);
      } catch {}
    }
    ctx.state.booting = false;
    persist();
    if (damaged) showFileMessage('Der gespeicherte Aufbau ist beschädigt', '', damaged.problems,
      'Er wurde nicht geöffnet. Du kannst die Daten als Datei sichern und mit einem neuen Aufbau weiterarbeiten.',
      ['Beschädigte Daten sichern', () => download(damaged.text, projectFileName('Beschädigter Aufbau'))]);
    if(ctx.config.skipStore)window.__workshop={present:ctx.services.simulation.getFaultPresentation,recovery:()=>ctx.state.recoveryMemory};
  }

  return {
    renderReference,
    syncReference,
    data,
    persist,
    schedulePersist,
    loadStored,
    paintHistory,
    remember,
    stepHistory,
    migrateJunctions,
    copyPackage,
    copySelection,
    pastePackage,
    restore,
    electricalKey,
    applyLayout,
    initial,
    reversingBoard,
    projectDocument,
    saveProjectFile,
    readProjectFile,
    bindEvents, loadInitial
  };
}
