// Zeigt einen Unterrichtsaufbau wie im Originalplan: Hauptstromkreis auf der ersten Hutschiene, Steuerstromkreis auf der dritten.
export function circuitFrames(width, controlHeight, title = 'Hauptstromkreis') {
  const frame = {type:'note', x:40, noteStyle:'frame', noteSize:24, noteTone:'white', noteTitleTone:'white', noteWidth:width};
  return [
    {...frame, id:'N3', y:140, noteText:title, noteHeight:650},
    {...frame, id:'N4', y:850, noteText:'Steuerstromkreis', noteHeight:controlHeight},
  ];
}

// Setzt nur die Lage neu. places enthält für jedes Gerät [x, y].
export function separateCircuits(project, width, controlHeight, places, title) {
  for (const m of project.modules) if (m.type !== 'note') {
    if (!places[m.id]) throw new Error('Kein Platz festgelegt für ' + m.id);
    [m.x, m.y] = places[m.id];
  }
  project.modules.splice(2, 0, ...circuitFrames(width, controlHeight, title));
  return project;
}
