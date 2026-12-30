// Erst alle Bereiche verbinden, dann die Oberfläche und die Bridge starten.
import {createContext} from './zustand.js?v=werkzeuge';
import {createEditor} from './editor.js?v=routing6';
import {createProject} from './projekt.js?v=drehrichtung';
import {createSimulation} from './simulation.js?v=stromkreise';
import {createSettings} from './einstellungen.js?v=werkzeuge';

let started;
export function bootstrap() {
  if (started) return started;
  const ctx = createContext();
  ctx.services.einstellungen = createSettings(ctx);
  ctx.services.editor = createEditor(ctx);
  ctx.services.projekt = createProject(ctx);
  ctx.services.simulation = createSimulation(ctx);
  started = ctx;
  ctx.services.simulation.bindEvents();
  ctx.services.editor.bindEvents();
  ctx.services.projekt.bindEvents();
  ctx.services.einstellungen.bindEvents();
  ctx.services.projekt.loadInitial();
  ctx.services.simulation.connectEngine();
  const help = document.createElement('script');
  help.src = 'egt-student-help.js?v=20261226a';
  document.body.append(help);
  return ctx;
}
bootstrap();
