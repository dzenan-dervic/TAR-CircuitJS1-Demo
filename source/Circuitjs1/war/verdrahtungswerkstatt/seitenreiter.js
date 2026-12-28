// Seitliche Reiter senkrecht verschieben. Die Lage gehört zum Browser, nicht zum Projekt.
const STORE = 'werkstatt:seitenreiter:v1';
const THRESHOLD = 5;
const MARGIN = 12;
const STEP = 24;

const clamp = (value, low, high) => Math.max(low, Math.min(high, value));

export function readPositions(text) {
  try {
    const saved = JSON.parse(text);
    return Object.fromEntries(['partsTab','toggleInspector']
      .filter(id => Number.isFinite(saved?.[id]))
      .map(id => [id, clamp(saved[id], 0, 1)]));
  } catch { return {}; }
}

// Der Anteil bleibt bei jeder Fenstergröße gültig, ein Pixelwert nicht.
export function tabTop(share, areaTop, areaHeight, tabHeight) {
  const travel = Math.max(0, areaHeight - tabHeight - 2 * MARGIN);
  return areaTop + MARGIN + clamp(share, 0, 1) * travel;
}

export function bindSideTabs({workspace, viewport, tabs, store}) {
  let positions = {};
  try { positions = readPositions(store?.getItem(STORE)); } catch {}

  const area = () => {
    const outer = workspace.getBoundingClientRect(), inner = viewport.getBoundingClientRect();
    return {top: inner.top - outer.top, height: inner.height};
  };
  function place(tab) {
    if (positions[tab.id] === undefined || !tab.offsetHeight) return;
    const {top, height} = area();
    tab.style.setProperty('--tab-top', tabTop(positions[tab.id], top, height, tab.offsetHeight) + 'px');
  }
  function moveTo(tab, y) {
    const {top, height} = area();
    const travel = height - tab.offsetHeight - 2 * MARGIN;
    positions[tab.id] = travel > 0 ? clamp((y - top - MARGIN) / travel, 0, 1) : 0;
    place(tab);
  }
  function save() {
    try { store?.setItem(STORE, JSON.stringify(positions)); } catch {}
  }

  for (const tab of tabs) {
    let drag = null, suppressClick = false;
    tab.setAttribute('aria-keyshortcuts', 'Alt+ArrowUp Alt+ArrowDown');
    tab.addEventListener('pointerdown', event => {
      if (event.button !== 0 || drag) return;
      suppressClick = false;
      drag = {id: event.pointerId, y: event.clientY, top: tab.offsetTop, before: positions[tab.id], moved: false};
      tab.setPointerCapture(event.pointerId);
    });
    tab.addEventListener('pointermove', event => {
      if (drag?.id !== event.pointerId) return;
      const distance = event.clientY - drag.y;
      if (!drag.moved && Math.abs(distance) < THRESHOLD) return;
      drag.moved = true;
      tab.classList.add('dragging');
      moveTo(tab, drag.top + distance);
    });
    tab.addEventListener('pointercancel', event => {
      if (drag?.id !== event.pointerId) return;
      if (drag.before === undefined) {
        delete positions[tab.id];
        tab.style.removeProperty('--tab-top');
      } else {
        positions[tab.id] = drag.before;
        place(tab);
      }
      drag = null;
      tab.classList.remove('dragging');
    });
    tab.addEventListener('pointerup', event => {
      if (drag?.id !== event.pointerId) return;
      if (drag.moved) {
        save();
        // Nach dem Ziehen folgt je nach Gerät noch ein Klick. Er darf das Panel nicht öffnen.
        suppressClick = true;
        setTimeout(() => { suppressClick = false; });
      }
      drag = null;
      tab.classList.remove('dragging');
    });
    tab.addEventListener('click', event => {
      if (!suppressClick) return;
      suppressClick = false;
      event.preventDefault();
      event.stopImmediatePropagation();
    }, true);
    tab.addEventListener('keydown', event => {
      if (!event.altKey || (event.key !== 'ArrowUp' && event.key !== 'ArrowDown')) return;
      event.preventDefault();
      event.stopPropagation();
      moveTo(tab, tab.offsetTop + (event.key === 'ArrowUp' ? -STEP : STEP));
      save();
    });
  }
  const observer = new ResizeObserver(() => tabs.forEach(place));
  [workspace, viewport, ...tabs].forEach(element => observer.observe(element));
}
