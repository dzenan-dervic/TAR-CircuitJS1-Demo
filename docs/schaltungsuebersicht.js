import {readCircuits} from './unterricht-katalog.js';

const catalog = document.querySelector('#catalog');
try {
  const response = await fetch('circuitjs1/setuplist.txt');
  if (!response.ok) throw new Error('Katalog fehlt');
  const sections = new Map();
  const content = document.createDocumentFragment();
  for (const entry of readCircuits(await response.text())) {
    if (!sections.has(entry.group)) {
      const heading = document.createElement('h2');
      heading.textContent = entry.group;
      const list = document.createElement('ul');
      list.className = 'lesson-list';
      content.append(heading, list);
      sections.set(entry.group, list);
    }
    const row = document.createElement('li');
    entry.links.forEach(([label,url], index) => {
      const link = document.createElement('a');
      link.className = index ? 'workshop-link' : 'lesson-title';
      link.textContent = index ? label : entry.title;
      link.href = url;
      if (index) link.setAttribute('aria-label', entry.title + ' in der Werkstatt öffnen');
      row.append(link);
    });
    sections.get(entry.group).append(row);
  }
  catalog.replaceChildren(content);
} catch {
  catalog.textContent = 'Der Katalog konnte nicht geladen werden. Bitte lade die Seite erneut.';
} finally {
  catalog.setAttribute('aria-busy', 'false');
}
