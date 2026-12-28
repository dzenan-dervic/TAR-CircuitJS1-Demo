// Nur für neu erzeugte Unterrichtsaufbauten. Je Schraube eine Ader.
export function verteilen(project, pin, id, x, y, potential) {
  const branches = project.wires.filter(w => w.a === pin || w.b === pin);
  if (branches.length <= 3) return project;
  if (potential && branches.length > 7) throw new Error('Weitere Potenzialschiene für ' + pin + ' erforderlich');
  const count = branches.length + 1;
  const poles = Math.ceil(count / 2);
  const distributor = potential
    ? {type:'rail', railPotential:potential, screws:count <= 5 ? 5 : 8}
    : {type:'terminal', terminalVersion:2, poles,
       bridges:Array.from({length:poles - 1}, (_, i) => i + 1)};
  project.modules.push({id, x, y, ...distributor});

  function port(index) {
    if (potential) return id + '.' + (index + 1);
    return id + '.' + (index % poles + 1) + (index < poles ? 'o' : 'u');
  }
  branches.forEach((wire, i) => {
    if (wire.a === pin) wire.a = port(i + 1);
    else wire.b = port(i + 1);
  });
  project.wires.push({a:pin, b:port(0), color:branches[0].color});
  return project;
}
