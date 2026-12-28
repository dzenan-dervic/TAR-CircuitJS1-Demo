// Benennt Geräte eines neu erzeugten Aufbaus so wie im Originalplan. Ein Tausch wie S1 gegen S2 ist möglich.
export function umbenennen(project, names) {
  const rename = id => names[id] ?? (names[id?.slice(0, -1)] && id.endsWith('H') ? names[id.slice(0, -1)] + 'H' : id);
  const terminal = key => {
    const dot = key.indexOf('.');
    return rename(key.slice(0, dot)) + key.slice(dot);
  };
  for (const module of project.modules) {
    module.id = rename(module.id);
    if (module.parent) module.parent = rename(module.parent);
  }
  for (const wire of project.wires) {
    wire.a = terminal(wire.a);
    wire.b = terminal(wire.b);
  }
  return project;
}
