#!/usr/bin/env node
import { existsSync, mkdirSync, mkdtempSync, readFileSync, renameSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { pathToFileURL } from 'node:url';
import { captureComponent, componentConfig, discoverDom, evaluate as evaluateDom } from './components.mjs';

const selectors = JSON.parse(readFileSync(new URL('./selectors.json', import.meta.url)));
const endpoint = new URL(process.env.CDP_URL ?? 'http://127.0.0.1:9222');
const args = process.argv.slice(2);
const styles = ['background-color', 'border-radius', 'box-shadow', 'color', 'font-family', 'font-size',
  'font-variant-numeric', 'font-weight', 'letter-spacing', 'line-height', 'padding', 'transform'];

async function connect() {
  if (endpoint.protocol !== 'http:' || !['127.0.0.1', 'localhost', '[::1]'].includes(endpoint.hostname)) {
    throw new Error('CDP_URL must specify a local HTTP endpoint');
  }
  const response = await fetch(new URL('/json/list', endpoint), { signal: AbortSignal.timeout(5000) });
  if (!response.ok) throw new Error(`CDP target list: HTTP ${response.status}`);
  const targets = (await response.json()).filter(target => target.type === 'page' &&
    target.url.startsWith('app://-/index.html') && (!process.env.CDP_TARGET || target.id === process.env.CDP_TARGET));
  if (targets.length !== 1) throw new Error(`Expected one Codex page, found ${targets.length}; check CDP_URL / CDP_TARGET`);
  const debuggerUrl = new URL(targets[0].webSocketDebuggerUrl);
  if (debuggerUrl.protocol !== 'ws:' || debuggerUrl.host !== endpoint.host) throw new Error('Unexpected debugger endpoint');
  const socket = new WebSocket(debuggerUrl);
  let sequence = 0;
  const pending = new Map();
  socket.addEventListener('message', event => {
    const reply = JSON.parse(event.data);
    pending.get(reply.id)?.(reply);
  });
  socket.addEventListener('close', () => {
    for (const finish of pending.values()) finish({ error: { message: 'CDP connection closed' } });
  });
  try {
    await new Promise((resolveOpen, reject) => {
      const timer = setTimeout(() => reject(new Error('CDP connection timed out')), 5000);
      socket.addEventListener('open', () => { clearTimeout(timer); resolveOpen(); }, { once: true });
      socket.addEventListener('error', () => { clearTimeout(timer); reject(new Error('CDP connection failed')); }, { once: true });
    });
  } catch (error) {
    socket.close();
    throw error;
  }
  return {
    targetId: targets[0].id,
    close: () => socket.close(),
    send(method, params) {
      return new Promise((resolveReply, reject) => {
        const id = ++sequence;
        const finish = reply => {
          clearTimeout(timer);
          pending.delete(id);
          if (reply.error) reject(new Error(`${method}: ${reply.error.message}`));
          else resolveReply(reply.result);
        };
        const timer = setTimeout(() => finish({ error: { message: 'timed out' } }), 5000);
        pending.set(id, finish);
        try { socket.send(JSON.stringify({ id, method, params })); }
        catch (error) { finish({ error }); }
      });
    },
  };
}

function readPage(config, mode, styles) {
  const rect = (element, origin = { x: 0, y: 0 }) => {
    const bounds = element.getBoundingClientRect();
    return { x: bounds.x - origin.x, y: bounds.y - origin.y, w: bounds.width, h: bounds.height };
  };
  const measure = (element, origin) => {
    const computed = getComputedStyle(element);
    return { rect: rect(element, origin), style: Object.fromEntries(styles.map(key => [key, computed.getPropertyValue(key)])) };
  };
  const required = (scope, selector) => {
    const found = scope.querySelector(selector);
    if (!found) throw new Error(`Missing ${selector}`);
    return found;
  };
  const trigger = required(document, config.trigger);
  const root = document.getElementById(trigger.getAttribute('aria-controls'));
  if (mode === 'trigger') return { rect: rect(trigger), open: trigger.getAttribute('aria-expanded') === 'true' };
  if (!root || root.getAttribute('data-state') !== 'open') throw new Error('Composer menu is not open');
  const view = required(root, config.view);
  const hover = required(view, config.hover);
  if (mode === 'hover') return rect(hover);
  const origin = rect(root);
  const result = { root: measure(root), parts: {}, hovered: false };
  for (const [key, selector] of Object.entries(config.parts)) result.parts[key] = measure(required(view, selector), origin);
  const hoverBox = rect(hover);
  const hit = document.elementFromPoint(hoverBox.x + hoverBox.w / 2, hoverBox.y + hoverBox.h / 2);
  const hitScope = config.visualThumb ? required(view, config.parts.slider) : hover;
  result.hovered = hitScope.matches(':hover') && hitScope.contains(hit);
  if (config.visualThumb) {
    const thumb = required(view, config.visualThumb);
    result.thumb = measure(thumb, origin);
    result.effort = {
      id: trigger.dataset.selectedReasoningEffort,
      index: Number(hover.getAttribute('aria-valuenow')),
      max: Number(hover.getAttribute('aria-valuemax')),
    };
  } else {
    result.models = [...view.querySelectorAll('[role=menuitemradio]')].map(row => ({
      label: required(row, '[data-menu-row-content] .truncate.whitespace-nowrap').textContent.trim(),
      selected: row.getAttribute('aria-checked') === 'true',
    }));
  }
  return result;
}

export async function run(client, args) {
  if (args[0] === 'find' || args[0] === 'inspect') {
    const result = await evaluateDom(client, discoverDom, args[0], args[1], Number(args[2] ?? 3));
    console.log(JSON.stringify(result, null, 2)); return result;
  }
  if (args[0] === 'component') {
    const config = JSON.parse(readFileSync(args[1], 'utf8'));
    const result = await captureComponent(client, config, args[2], args[3]);
    console.log(`Component ${args[2]} captured → ${args[3]}`); return result;
  }
  const evaluate = async (fn, ...params) => {
    const { result, exceptionDetails } = await client.send('Runtime.evaluate', {
      expression: `(${fn})(...${JSON.stringify(params)})`, returnByValue: true,
    });
    if (exceptionDetails) throw new Error(exceptionDetails.exception?.description ?? exceptionDetails.text);
    return result.value;
  };
  const meta = await evaluate(() => ({
    theme: getComputedStyle(document.documentElement).colorScheme,
    width: innerWidth, height: innerHeight, density: devicePixelRatio, locale: document.documentElement.lang,
  }));
  if (args[0] === 'ping') return console.log('Codex CDP OK', meta);
  if (args[0] === 'tokens') {
    const [, theme, file] = args;
    if (theme !== meta.theme) throw new Error(`Current Codex theme is ${meta.theme}; expected ${theme}`);
    const vars = await evaluate(() => {
      const computed = getComputedStyle(document.documentElement);
      return Object.fromEntries([...computed].filter(name => name.startsWith('--')).sort()
        .map(name => [name, computed.getPropertyValue(name).trim()]).filter(([, value]) => value));
    });
    if (!Object.keys(vars).length) throw new Error('No computed root tokens found');
    mkdirSync(dirname(resolve(file)), { recursive: true });
    writeFileSync(file, JSON.stringify({ meta, vars }, null, 2) + '\n', { flag: 'wx' });
    return console.log(`${Object.keys(vars).length} ${theme} tokens → ${file}`);
  }

  const destination = resolve(args[1]);
  if (existsSync(destination)) throw new Error(`Baseline already exists: ${destination}; choose a new directory`);
  if (!['light', 'dark'].includes(meta.theme)) throw new Error(`Unsupported Codex theme: ${meta.theme}`);
  const probe = (config, mode) => evaluate(readPage, { ...config, trigger: selectors.trigger }, mode, styles);
  const position = ({ x, y, w, h }) => ({ x: x + w / 2, y: y + h / 2 });
  const move = point => client.send('Input.dispatchMouseEvent', { type: 'mouseMoved', ...point });
  const click = async point => {
    await move(point);
    for (const type of ['mousePressed', 'mouseReleased']) {
      await client.send('Input.dispatchMouseEvent', { type, ...point, button: 'left', clickCount: 1 });
    }
    await delay(450);
  };
  const initial = await probe({}, 'trigger');
  if (initial.open) throw new Error('Close the composer menu before sampling');
  mkdirSync(dirname(destination), { recursive: true });
  const stage = mkdtempSync(destination + '.tmp-');
  const reference = { version: 1, meta, menus: {} };
  try {
    await click(position(initial.rect));
    for (const [name, config] of Object.entries(selectors).filter(([key]) => key !== 'trigger')) {
      const menu = reference.menus[name] = {};
      for (const state of ['default', 'hover']) {
        await move(state === 'default' ? { x: 0, y: 0 } : position(await probe(config, 'hover')));
        await delay(450);
        const snapshot = await probe(config, 'snapshot');
        if (snapshot.hovered !== (state === 'hover')) throw new Error(`Pointer did not reach ${name}/${state}`);
        const { x, y, w, h } = snapshot.root.rect;
        const width = Math.round(w), height = Math.round(h);
        if (x < 0 || y < 0 || width < 1 || height < 1 || x + width > meta.width || y + height > meta.height) {
          throw new Error(`Menu is clipped by the window: ${name}/${state}`);
        }
        const { data } = await client.send('Page.captureScreenshot', { format: 'png',
          clip: { x: Math.round(x), y: Math.round(y), width, height, scale: 1 } });
        writeFileSync(`${stage}/${name}.${state}.png`, Buffer.from(data, 'base64'));
        menu[state] = snapshot;
      }
      if (config.parts.modelChip) {
        const chip = menu.default.parts.modelChip.rect;
        const root = menu.default.root.rect;
        await click(position({ ...chip, x: chip.x + root.x, y: chip.y + root.y }));
      }
    }
    writeFileSync(`${stage}/composer.json`, JSON.stringify(reference, null, 2) + '\n');
    renameSync(stage, destination);
    console.log(`Captured both composer menus in default/hover → ${destination}`);
  } finally {
    try {
      for (let depth = 0; depth < 2 && (await probe({}, 'trigger')).open; depth++) {
        for (const type of ['keyDown', 'keyUp']) {
          await client.send('Input.dispatchKeyEvent', { type, key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 });
        }
        await delay(100);
      }
    } finally {
      if (existsSync(stage)) rmSync(stage, { recursive: true });
    }
  }
}

export function validateArgs(args) {
  if (!((args[0] === 'ping' && args.length === 1) || (args[0] === 'composer' && args.length === 2) ||
    (args[0] === 'tokens' && ['light', 'dark'].includes(args[1]) && args.length === 3) ||
    (args[0] === 'find' && args.length === 2 && args[1].trim()) ||
    (args[0] === 'inspect' && (args.length === 2 || args.length === 3) && args[1].trim() &&
      Number.isInteger(Number(args[2] ?? 3)) && Number(args[2] ?? 3) >= 0 && Number(args[2] ?? 3) <= 8) ||
    (args[0] === 'component' && args.length === 4))) {
    throw new Error('Usage: extract.mjs ping | composer <new-baseline-dir> | tokens <light|dark> <new-file> | find <text> | inspect <selector> [depth:0..8] | component <selectors-file> <name> <new-dir>');
  }
  if (args[0] === 'component') componentConfig(JSON.parse(readFileSync(args[1], 'utf8')), args[2]);
}
if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  try {
    validateArgs(args);
    const client = await connect();
    try { await run(client, args); } finally { client.close(); }
  } catch (error) {
    console.error(error.message);
    process.exitCode = 2;
  }
}
