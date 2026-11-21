// Generic component capture over the existing local CDP transport; no browser dependency.
import { createHash } from 'node:crypto';
import { constants, copyFileSync, existsSync, mkdirSync, mkdtempSync, readdirSync, rmdirSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';

export const schema = 'replica-component/v1';
export const sha256 = bytes => createHash('sha256').update(bytes).digest('hex');
const names = /^[a-zA-Z][a-zA-Z0-9-]*$/;
const supported = ['default', 'hover', 'focus'];
function requireValue(ok, message) { if (!ok) throw Error(message); }
export function validateContract(contract) {
  requireValue(contract && Array.isArray(contract.parts) && contract.parts.length > 0 && contract.parts.length <= 32 &&
    contract.parts.every(p => names.test(p) && p !== 'root') && new Set(contract.parts).size === contract.parts.length, 'Invalid component parts');
  requireValue(contract.parts.includes(contract.target), 'State target must name a part');
  requireValue(Array.isArray(contract.states) && contract.states.includes('default') &&
    contract.states.every(s => supported.includes(s)) && new Set(contract.states).size === contract.states.length, 'Unsupported or empty states (only default/hover/focus; not focus-visible)');
}
export function componentConfig(config, name) {
  requireValue(config?.schema === 'replica-selectors/v1' && names.test(name), 'Invalid selectors schema or component name');
  const c = config.components?.[name];
  requireValue(c && typeof c.root === 'string' && c.root.trim() && c.parts && typeof c.parts === 'object' && !Array.isArray(c.parts), 'Component requires root and parts');
  requireValue(Object.values(c.parts).every(p => typeof p === 'string' && p.trim()), 'Part selectors must be nonempty');
  validateContract({ parts: Object.keys(c.parts), target: c.target, states: c.states });
  requireValue(['light', 'dark'].includes(c.theme), 'Expected theme must be light or dark');
  for (const key of ['before', 'after']) {
    requireValue(c[key] === undefined || (Array.isArray(c[key]) && c[key].length <= 20), `Invalid ${key} actions`);
    for (const action of c[key] ?? []) requireValue(
      (action.type === 'click' && typeof action.selector === 'string' && action.selector.trim()) ||
      (action.type === 'key' && ['Escape', 'Tab'].includes(action.key)), `Unsupported ${key} action`);
  }
  return c;
}
export async function evaluate(client, fn, ...args) {
  const reply = await client.send('Runtime.evaluate', {
    expression: `(${fn.toString()})(...${JSON.stringify(args)})`, returnByValue: true, awaitPromise: true,
  });
  if (reply.exceptionDetails) throw Error(reply.exceptionDetails.exception?.description ?? reply.exceptionDetails.text ?? 'DOM evaluation failed');
  return reply.result.value;
}

// Self-contained functions run in the target page. Inspection is bounded by depth AND node count.
export function discoverDom(mode, query, depth = 3) {
  const describe = el => {
    const r = el.getBoundingClientRect();
    return { tag: el.tagName.toLowerCase(), id: el.id, role: el.getAttribute('role'),
      aria: el.getAttribute('aria-label'), title: el.getAttribute('title'), testid: el.getAttribute('data-testid'),
      text: (el.innerText ?? el.textContent ?? '').trim().slice(0, 160),
      rect: { x0: r.x, y0: r.y, w: r.width, h: r.height } };
  };
  if (mode === 'find') {
    const results = []; let scanned = 0, truncated = false;
    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_ELEMENT);
    let el = walker.currentNode;
    while (el) {
      if (++scanned > 10000 || results.length >= 50) { truncated = true; break; }
      const text = [el.getAttribute('aria-label'), el.getAttribute('title'), el.getAttribute('data-testid'),
        // Direct text avoids matching every ancestor of a word.
        [...el.childNodes].filter(n => n.nodeType === 3).map(n => n.textContent).join(' ')].filter(Boolean).join(' ');
      if (text.toLocaleLowerCase().includes(query.toLocaleLowerCase())) results.push(describe(el));
      el = walker.nextNode();
    }
    return { results, scanned, truncated };
  }
  const matches = document.querySelectorAll(query);
  if (matches.length !== 1) throw Error(`Expected unique inspect root; found ${matches.length}`);
  let count = 0, truncated = false;
  const walk = (el, level) => {
    count++;
    const result = describe(el); result.children = [];
    for (const child of el.children) {
      if (level >= depth || count >= 200) { truncated = true; break; }
      result.children.push(walk(child, level + 1));
    }
    return result;
  };
  const root = walk(matches[0], 0); return { root, count, truncated };
}
export async function sampleDom(config) {
  const unique = (scope, selector) => {
    const nodes = scope.querySelectorAll(selector);
    if (nodes.length !== 1) throw Error(`Expected unique selector ${selector}; found ${nodes.length}`);
    return nodes[0];
  };
  const root = unique(document, config.root);
  const partNodes = Object.fromEntries(Object.entries(config.parts).map(([name, selector]) => [name, unique(root, selector)]));
  const target = partNodes[config.target];
  const nodes = [...new Set([root, ...Object.values(partNodes)])];
  for (const node of nodes) {
    if (typeof node.checkVisibility !== 'function' || !node.checkVisibility({ opacityProperty: true,
      visibilityProperty: true, contentVisibilityAuto: true })) throw Error('Component/part is not visible (including ancestors)');
  }
  // Chromium computes ancestor clipping, including overflow/scroll containers. A partial
  // intersection is allowed; an overflow ancestor alone does not imply invisibility.
  // This is NOT an occlusion test for overlapping siblings or transparent paint colors.
  const intersections = await new Promise((resolve, reject) => {
    const visible = new Map();
    const observer = new IntersectionObserver(entries => {
      for (const entry of entries) visible.set(entry.target, entry);
      if (visible.size === nodes.length) { clearTimeout(timer); observer.disconnect(); resolve(visible); }
    });
    const timer = setTimeout(() => { observer.disconnect(); reject(Error('Visibility observation timed out')); }, 1500);
    for (const node of nodes) observer.observe(node);
  });
  const measure = node => {
    const r = node.getBoundingClientRect(), style = getComputedStyle(node), intersection = intersections.get(node);
    if (r.width <= 0 || r.height <= 0 || !intersection.isIntersecting ||
      intersection.intersectionRect.width <= 0 || intersection.intersectionRect.height <= 0 ||
      !node.checkVisibility({ opacityProperty: true, visibilityProperty: true, contentVisibilityAuto: true })) {
      throw Error('Component/part is not visible or fully clipped');
    }
    return { rect: { x0: r.x, y0: r.y, w: r.width, h: r.height },
      styles: Object.fromEntries(['color', 'background-color', 'border-radius', 'box-shadow', 'font-size', 'line-height', 'padding', 'outline', 'opacity'].map(p => [p, style.getPropertyValue(p)])) };
  };
  const theme = getComputedStyle(document.documentElement).colorScheme;
  return { root: measure(root), parts: Object.fromEntries(Object.entries(partNodes).map(([name, node]) => [name, measure(node)])),
    interaction: { hovered: target.matches(':hover'), focused: document.activeElement === target,
      focusVisible: target.matches(':focus-visible') },
    meta: { theme, width: innerWidth, height: innerHeight, density: devicePixelRatio },
    page: { scrollX, scrollY, width: document.documentElement.scrollWidth, height: document.documentElement.scrollHeight },
    coordinates: { geometry: 'viewport-css-px', screenshotClip: 'page-css-px' },
    source: { kind: 'cdp', url: location.href, userAgent: navigator.userAgent, platform: navigator.platform } };
}
function actDom(config, action) {
  const root = document.querySelector(config.root);
  // A suggestion panel can depend on its external composer retaining focus. Reset only
  // focus inside this component; blurring unrelated input closes the panel under test.
  if (action === 'blur') { if (root?.contains(document.activeElement)) document.activeElement.blur(); return; }
  const nodes = root?.querySelectorAll(config.parts[config.target]);
  if (nodes?.length !== 1) throw Error('State target is missing or ambiguous');
  nodes[0].focus({ preventScroll: true });
  if (document.activeElement !== nodes[0]) throw Error('Target does not accept focus');
}
export function validateSample(sample, state) {
  const { root, parts, interaction: i, meta } = sample;
  requireValue(['light', 'dark'].includes(meta?.theme) && ['width', 'height', 'density'].every(k => Number.isFinite(meta[k]) && meta[k] > 0), 'Invalid capture environment');
  for (const node of [root, ...Object.values(parts)]) {
    const r = node?.rect;
    requireValue(r && ['x0', 'y0', 'w', 'h'].every(k => Number.isFinite(r[k])) && r.w > 0 && r.h > 0 &&
      r.x0 >= 0 && r.y0 >= 0 && r.x0 + r.w <= meta.width + 0.01 && r.y0 + r.h <= meta.height + 0.01, 'Invalid or clipped geometry');
  }
  requireValue(i && i.hovered === (state === 'hover') && i.focused === (state === 'focus') &&
    (typeof i.focusVisible === 'boolean' || i.focusVisible === null), `State ${state} was not reached in isolation`);
}
async function move(client, x, y) { await client.send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y }); }
async function reset(client, config) {
  await evaluate(client, actDom, config, 'blur');
  const sample = await evaluate(client, sampleDom, config), r = sample.root.rect;
  const candidates = [[0, 0], [sample.meta.width - 1, 0], [0, sample.meta.height - 1], [sample.meta.width - 1, sample.meta.height - 1]];
  const park = candidates.find(([x, y]) => x < r.x0 || x >= r.x0 + r.w || y < r.y0 || y >= r.y0 + r.h);
  if (!park) throw Error('No neutral pointer location outside the root');
  await move(client, ...park);
}
async function actions(client, list, cleanup = false) {
  // Cleanup runs every registered action even when an earlier cleanup action fails.
  const errors = [];
  for (const action of list ?? []) {
    try {
      if (action.type === 'key') {
        const code = action.key === 'Tab' ? 9 : 27;
        for (const type of ['keyDown', 'keyUp']) await client.send('Input.dispatchKeyEvent', { type, key: action.key, code: action.key, windowsVirtualKeyCode: code });
      } else {
        const point = await evaluate(client, selector => {
          const nodes = document.querySelectorAll(selector);
          if (nodes.length !== 1) throw Error('Action selector must be unique');
          const r = nodes[0].getBoundingClientRect();
          if (!r.width || !r.height) throw Error('Action target is not visible');
          return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
        }, action.selector);
        for (const type of ['mousePressed', 'mouseReleased']) await client.send('Input.dispatchMouseEvent', { type, ...point, button: 'left', clickCount: 1 });
      }
    } catch (error) { errors.push(error); if (!cleanup) break; }
  }
  if (errors.length) throw new AggregateError(errors, errors.map(e => e.message).join('; '));
}
export function publishCapture(staging, out, { copy = copyFileSync } = {}) {
  // Reserve the NEW destination exclusively. Never rename over an existing directory:
  // Windows does not allow the POSIX empty-directory replacement used previously.
  mkdirSync(out);
  const published = [];
  try {
    const files = readdirSync(staging);
    requireValue(files.includes('component.json'), 'Missing staged manifest');
    for (const file of files.sort((a, b) => Number(a === 'component.json') - Number(b === 'component.json'))) {
      copy(resolve(staging, file), resolve(out, file), constants.COPYFILE_EXCL);
      published.push(file);
    }
  } catch (error) {
    // Delete only files we successfully created, not a competing writer's file.
    // copyFileSync itself removes its incomplete destination on a copy failure.
    for (const file of published.reverse()) rmSync(resolve(out, file), { force: true });
    try { rmdirSync(out); } catch { /* Preserve any third-party files; no success manifest was published. */ }
    throw error;
  }
}
export async function captureComponent(client, config, name, destination, { settle = () => delay(120) } = {}) {
  const c = componentConfig(config, name), out = resolve(destination);
  if (existsSync(out)) throw Error('Component capture requires a NEW output directory');
  mkdirSync(dirname(out), { recursive: true });
  const staging = mkdtempSync(resolve(dirname(out), '.component-capture-'));
  const evidence = { schema, kind: 'reference', component: name, capturedAt: new Date().toISOString(),
    contract: { parts: Object.keys(c.parts), target: c.target, states: c.states }, states: {},
    recipeSha256: sha256(JSON.stringify(c)), actions: { before: c.before ?? [], after: c.after ?? [] } };
  let failure;
  try {
    await actions(client, c.before);
    for (const state of c.states) {
      await reset(client, c);
      if (state === 'hover') {
        const sample = await evaluate(client, sampleDom, c), r = sample.parts[c.target].rect;
        await move(client, r.x0 + r.w / 2, r.y0 + r.h / 2);
      } else if (state === 'focus') await evaluate(client, actDom, c, 'focus');
      await settle();
      const sample = await evaluate(client, sampleDom, c);
      validateSample(sample, state);
      if (sample.meta.theme !== c.theme) throw Error('Theme differs from component recipe');
      if (evidence.meta && JSON.stringify(sample.meta) !== JSON.stringify(evidence.meta)) throw Error('Environment changed during capture');
      if (evidence.source && (sample.source.url !== evidence.source.url || sample.source.userAgent !== evidence.source.userAgent)) throw Error('Source changed during capture');
      if (evidence.page && JSON.stringify(sample.page) !== JSON.stringify(evidence.page)) throw Error('Page scroll/size changed during capture');
      requireValue(sample.page && ['scrollX', 'scrollY', 'width', 'height'].every(k => Number.isFinite(sample.page[k])), 'Invalid page coordinates');
      evidence.meta = sample.meta; evidence.page = sample.page; evidence.coordinates = sample.coordinates;
      evidence.source = { ...sample.source, targetId: client.targetId };
      const r = sample.root.rect;
      const screenshot = await client.send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false,
        clip: { x: r.x0 + sample.page.scrollX, y: r.y0 + sample.page.scrollY, width: r.w, height: r.h, scale: 1 } });
      const bytes = Buffer.from(screenshot.data, 'base64');
      // Decode, not just a signature check: truncated/invalid screenshots are not evidence.
      const { PNG } = await import('pngjs'); const image = PNG.sync.read(bytes);
      if (Math.abs(image.width - r.w * sample.meta.density) > 1 || Math.abs(image.height - r.h * sample.meta.density) > 1) throw Error('Screenshot geometry/density mismatch');
      const file = `${name}.${state}.png`; writeFileSync(resolve(staging, file), bytes, { flag: 'wx' });
      evidence.states[state] = { root: sample.root, parts: sample.parts, interaction: { ...sample.interaction,
        driver: state === 'focus' ? 'DOM.focus' : 'CDP.mouseMoved' }, image: file, imageSha256: sha256(bytes) };
    }
  } catch (error) { failure = error; }
  finally {
    // Reset while root still exists; after may dismiss it. Both must run even after a failed before.
    try { await reset(client, c); } catch (error) { failure ??= error; }
    try { await actions(client, c.after, true); } catch (error) { failure ??= error; }
  }
  try {
    if (failure) throw failure;
    evidence.complete = true;
    writeFileSync(resolve(staging, 'component.json'), JSON.stringify(evidence, null, 2) + '\n', { flag: 'wx' });
    publishCapture(staging, out);
    return evidence;
  } finally { rmSync(staging, { recursive: true, force: true }); }
}
