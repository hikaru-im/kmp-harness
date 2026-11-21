import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import { spawnSync } from 'node:child_process';
import { copyFileSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { PNG } from 'pngjs';
import { captureComponent, componentConfig, discoverDom, evaluate, publishCapture, sha256 } from './components.mjs';
import { run, validateArgs } from './extract.mjs';
import { verifyComponents } from './verify-components.mjs';

const scriptDir = fileURLToPath(new URL('.', import.meta.url));
const recipe = () => ({ schema: 'replica-selectors/v1', components: {
  'composer-add': { root: '#composer', parts: { addButton: '#add' }, target: 'addButton',
    states: ['default', 'hover', 'focus'], theme: 'light', before: [], after: [{ type: 'key', key: 'Escape' }] },
} });
const image = (width = 100, height = 60, value = 255) => {
  const png = new PNG({ width, height }); png.data.fill(value); return PNG.sync.write(png);
};
function workspace(t) {
  const dir = mkdtempSync(resolve(tmpdir(), 'replica-components-unit-'));
  t.after(() => rmSync(dir, { recursive: true, force: true })); return dir;
}
function mockClient(options = {}) {
  let pointer = { x: 0, y: 0 }; const events = [];
  const body = { blur() {
    if (options.preserveExternalFocus) throw Error('External composer focus must be preserved');
    document.activeElement = body;
  } };
  const root = { id: 'composer', tagName: 'DIV', children: [], childNodes: [], innerText: 'Add context',
    getAttribute: () => null, getBoundingClientRect: () => ({ x: 20, y: 20, width: 100, height: 60 }) };
  const button = { id: 'add', tagName: 'BUTTON', children: [], childNodes: [{ nodeType: 3, textContent: 'Add context' }],
    innerText: 'Add context', getAttribute: key => ({ 'aria-label': 'Add attachment', title: 'More actions', 'data-testid': 'add-test' })[key] ?? null,
    getBoundingClientRect: () => ({ x: 30, y: 30, width: 20, height: 20 }),
    focus() { if (!options.refuseFocus) document.activeElement = button; }, blur() { document.activeElement = body; },
    matches(selector) { return selector === ':hover' ? pointer.x >= 30 && pointer.x < 50 && pointer.y >= 30 && pointer.y < 50 :
      selector === ':focus-visible' ? document.activeElement === button && !!options.focusVisible : false; } };
  root.children = [button]; root.querySelectorAll = selector => selector === '#add' ? [button] : [];
  root.contains = node => node === root || node === button;
  root.checkVisibility = button.checkVisibility = () => !options.hiddenAncestor;
  const document = { body: root, documentElement: { scrollWidth: 200, scrollHeight: 1000 }, activeElement: options.preserveExternalFocus ? body : button,
    querySelectorAll(selector) { if (options.missingRoot) return []; return selector === '#composer' ? [root] : selector === '#add' ? [button] : []; },
    querySelector(selector) { return this.querySelectorAll(selector)[0]; },
    createTreeWalker() { let i = 0; return { currentNode: root, nextNode() { return i++ === 0 ? button : null; } }; } };
  const context = { document, NodeFilter: { SHOW_ELEMENT: 1 }, innerWidth: 200, innerHeight: 100, devicePixelRatio: 1,
    scrollX: options.scrollX ?? 0, scrollY: options.scrollY ?? 0, setTimeout, clearTimeout,
    IntersectionObserver: class {
      constructor(callback) { this.callback = callback; }
      observe(node) { queueMicrotask(() => this.callback([{ target: node, isIntersecting: !options.clipped,
        intersectionRect: options.clipped ? { width: 0, height: 0 } : node.getBoundingClientRect() }])); }
      disconnect() {}
    },
    location: { href: 'app://-/index.html' }, navigator: { userAgent: 'mock-CDP-unit-test', platform: 'test' },
    getComputedStyle: () => ({ colorScheme: options.theme ?? 'light', visibility: 'visible', display: 'block', opacity: '1', getPropertyValue: () => '' }) };
  const client = { targetId: 'mock-unit-test', events, context,
    async send(method, params) {
      events.push({ method, params });
      if (method === 'Runtime.evaluate') {
        try { return { result: { value: await vm.runInNewContext(params.expression, context) } }; }
        catch (error) { return { exceptionDetails: { text: error.message } }; }
      }
      if (method === 'Input.dispatchMouseEvent') {
        pointer = params;
        if (options.failBefore && params.type === 'mousePressed') throw Error('before failed');
      }
      if (method === 'Input.dispatchKeyEvent' && options.failAfter) throw Error('after failed');
      if (method === 'Page.captureScreenshot') return { data: (options.invalidPng ? Buffer.from('not a PNG') : image()).toString('base64') };
      return {};
    },
  };
  return client;
}
const capture = (client, config, dir) => captureComponent(client, config, 'composer-add', dir, { settle: async () => {} });
async function pair(t) {
  const dir = workspace(t), ref = resolve(dir, 'reference'), actual = resolve(dir, 'actual'), report = resolve(dir, 'report');
  const reference = await capture(mockClient(), recipe(), ref);
  mkdirSync(actual);
  const actualEvidence = structuredClone(reference);
  actualEvidence.kind = 'actual'; actualEvidence.referenceSha256 = sha256(readFileSync(resolve(ref, 'component.json')));
  actualEvidence.source = { kind: 'compose-jvm', testClass: 'MockUnitFixture', os: 'test', javaVersion: 'test' };
  for (const state of Object.values(reference.states)) writeFileSync(resolve(actual, state.image), readFileSync(resolve(ref, state.image)));
  const save = () => writeFileSync(resolve(actual, 'component.json'), JSON.stringify(actualEvidence)); save();
  return { dir, ref, actual, report, reference, actualEvidence, save };
}

test('existing ping/tokens/composer command shapes stay valid; new CLI is bounded', () => {
  for (const args of [['ping'], ['tokens', 'light', '/tmp/new.json'], ['tokens', 'dark', '/tmp/new.json'], ['composer', '/tmp/new'], ['find', 'Add'], ['inspect', '#root'], ['inspect', '#root', '8']]) validateArgs(args);
  for (const args of [[], ['tokens', 'auto', '/tmp/x'], ['ping', 'extra'], ['find', ''], ['inspect', '#x', '9'], ['inspect', '#x', '-1'], ['inspect', '#x', 'NaN'], ['inspect', '#x', '1.5']]) assert.throws(() => validateArgs(args));
});
test('find searches text/aria/title/testid; inspect returns only a bounded subtree', async () => {
  const client = mockClient();
  for (const text of ['context', 'attachment', 'More actions', 'add-test']) {
    const result = await evaluate(client, discoverDom, 'find', text);
    assert(result.results.some(node => node.id === 'add'));
  }
  const shallow = await evaluate(client, discoverDom, 'inspect', '#composer', 0);
  assert.equal(shallow.count, 1); assert.equal(shallow.truncated, true);
  const deep = await run(client, ['inspect', '#composer', '1']); assert.equal(deep.count, 2);
  await assert.rejects(evaluate(client, discoverDom, 'inspect', '#missing', 2), /unique/);
});
test('selectors reject unsupported/empty states, missing parts and ambiguous target contracts', () => {
  for (const patch of [{ states: [] }, { states: ['focus-visible'] }, { states: ['default', 'selected'] }, { states: ['default', 'default'] },
    { parts: {} }, { target: 'other' }, { root: '' }, { parts: { addButton: '' } }, { theme: 'auto' }, { before: [{ type: 'eval', script: '1' }] }]) {
    const config = recipe(); Object.assign(config.components['composer-add'], patch);
    assert.throws(() => componentConfig(config, 'composer-add'));
  }
});
test('reset preserves external composer focus while capturing a suggestion panel', async t => {
  const dir = workspace(t), r = recipe(); r.components['composer-add'].states = ['default', 'hover'];
  const client = mockClient({ preserveExternalFocus: true });
  const external = client.context.document.activeElement;
  await captureComponent(client, r, 'composer-add', resolve(dir, 'reference'));
  assert.equal(client.context.document.activeElement, external);
});
test('capture drives isolated states even in focus/hover/default order and cleans up', async t => {
  const dir = workspace(t), client = mockClient({ focusVisible: true }), config = recipe();
  config.components['composer-add'].states = ['focus', 'hover', 'default'];
  const result = await capture(client, config, resolve(dir, 'out'));
  assert.equal(result.complete, true); assert.equal(result.meta.density, 1); assert.equal(result.source.targetId, 'mock-unit-test');
  for (const state of config.components['composer-add'].states) {
    assert.equal(result.states[state].interaction.focused, state === 'focus');
    assert.equal(result.states[state].interaction.hovered, state === 'hover');
  }
  assert.equal(result.states.focus.interaction.focusVisible, true); // recorded, not equated to focus
  assert(client.events.some(e => e.params.key === 'Escape'));
  assert.equal(readdirSync(resolve(dir, 'out')).length, 4);
});
for (const [label, options, message] of [
  ['failed focus', { refuseFocus: true }, /accept focus/], ['wrong theme', { theme: 'dark' }, /Theme/],
  ['transparent ancestor', { hiddenAncestor: true }, /not visible/], ['fully clipped ancestor', { clipped: true }, /fully clipped/],
  ['invalid screenshot', { invalidPng: true }, /signature|buffer|PNG|stream/i], ['failed cleanup', { failAfter: true }, /after failed/],
]) test(`capture ${label} publishes no evidence and still attempts after`, async t => {
  const dir = workspace(t), out = resolve(dir, 'out'), client = mockClient(options);
  await assert.rejects(capture(client, recipe(), out), message);
  assert.equal(existsSync(out), false); assert.deepEqual(readdirSync(dir), []);
  assert(client.events.some(e => e.params.key === 'Escape'));
});
test('before failure still executes every after action; no output is published', async t => {
  const dir = workspace(t), config = recipe(), client = mockClient({ failBefore: true });
  config.components['composer-add'].before = [{ type: 'click', selector: '#add' }];
  await assert.rejects(capture(client, config, resolve(dir, 'out')), /before failed/);
  assert(client.events.some(e => e.params.key === 'Escape')); assert.deepEqual(readdirSync(dir), []);
});
test('new-directory guard prevents baseline replacement before side effects', async t => {
  const dir = workspace(t), client = mockClient();
  await assert.rejects(capture(client, recipe(), dir), /NEW/); assert.equal(client.events.length, 0);
});
test('CDP refuses a remote endpoint without attempting capture', () => {
  const child = spawnSync(process.execPath, [resolve(scriptDir, 'extract.mjs'), 'ping'], {
    env: { ...process.env, CDP_URL: 'http://example.invalid:9222' }, encoding: 'utf8' });
  assert.equal(child.status, 2); assert.match(child.stderr, /local HTTP/);
});
test('offline pass validates all states/images without writing either input; fresh reports only', async t => {
  const p = await pair(t), before = readFileSync(resolve(p.ref, 'component.json'));
  const result = verifyComponents(p.ref, p.actual, p.report, 0);
  assert.equal(result.status, 'PASS'); assert.equal(result.pixelMode, 'strict'); assert.equal(result.pixels.length, 3);
  assert.deepEqual(readFileSync(resolve(p.ref, 'component.json')), before);
  assert.throws(() => verifyComponents(p.ref, p.actual, p.report), /NEW/);
  assert.throws(() => verifyComponents(p.ref, p.actual, resolve(p.ref, 'report')), /outside/);
  assert.throws(() => verifyComponents(p.ref, p.ref, resolve(p.dir, 'other')), /separate/);
});
for (const [label, change, pattern] of [
  ['empty states', a => { a.states = {}; }, /states/],
  ['missing state', a => { delete a.states.hover; }, /states/],
  ['missing part', a => { delete a.states.focus.parts.addButton; }, /parts/],
  ['nonfinite geometry', a => { a.states.default.root.rect.w = null; }, /geometry/],
  ['wrong theme', a => { a.meta.theme = 'dark'; }, /theme/],
  ['wrong window', a => { a.meta.width++; }, /width/],
  ['wrong source', a => { a.source.kind = 'cdp'; }, /source/],
  ['wrong reference', a => { a.referenceSha256 = 'a'.repeat(64); }, /different reference/],
  ['unpaired probe', a => { a.kind = 'probe'; }, /probe/],
  ['unreached focus', a => { a.states.focus.interaction.focused = false; }, /isolation/],
  ['hover left during focus', a => { a.states.focus.interaction.hovered = true; }, /isolation/],
  ['stale image', a => { a.states.focus.imageSha256 = 'a'.repeat(64); }, /hash/],
]) test(`offline fails closed for ${label}`, async t => {
  const p = await pair(t); change(p.actualEvidence); p.save();
  assert.throws(() => verifyComponents(p.ref, p.actual, p.report, 0.08), pattern);
  assert.equal(existsSync(p.report), false);
});
test('strict pixels distinguish difference from default report-only, with nonzero CLI exit', async t => {
  const p = await pair(t), bytes = image(100, 60, 0);
  writeFileSync(resolve(p.actual, p.actualEvidence.states.hover.image), bytes);
  p.actualEvidence.states.hover.imageSha256 = sha256(bytes); p.save();
  assert.equal(verifyComponents(p.ref, p.actual, p.report).status, 'PASS');
  const child = spawnSync(process.execPath, [resolve(scriptDir, 'verify-components.mjs'), p.ref, p.actual, resolve(p.dir, 'strict'), '--strict-pixel', '0'], { encoding: 'utf8' });
  assert.equal(child.status, 1); assert.match(child.stdout, /DIFF/);
});
test('density/size mismatch is noncomparable in reports and DIFF in strict mode', async t => {
  const p = await pair(t); p.actualEvidence.meta.density = 2;
  for (const state of Object.values(p.actualEvidence.states)) {
    const bytes = image(200, 120); writeFileSync(resolve(p.actual, state.image), bytes); state.imageSha256 = sha256(bytes);
  }
  p.save();
  assert.equal(verifyComponents(p.ref, p.actual, p.report).pixels[0].comparable, false);
  assert.equal(verifyComponents(p.ref, p.actual, resolve(p.dir, 'strict'), 0.08).status, 'DIFF');
});
for (const invalid of ['missing', 'corrupt', 'size']) test(`strict missing/illegal screenshot: ${invalid}`, async t => {
  const p = await pair(t), state = p.actualEvidence.states.default, path = resolve(p.actual, state.image);
  if (invalid === 'missing') rmSync(path);
  else { const bytes = invalid === 'size' ? image(50, 60) : Buffer.from('invalid'); writeFileSync(path, bytes); state.imageSha256 = sha256(bytes); p.save(); }
  const child = spawnSync(process.execPath, [resolve(scriptDir, 'verify-components.mjs'), p.ref, p.actual, p.report, '--strict-pixel', '0.08'], { encoding: 'utf8' });
  assert.equal(child.status, 2); assert.equal(existsSync(p.report), false);
});
test('part aliases share visibility observation but retain each named measurement', async t => {
  const dir = workspace(t), config = recipe();
  config.components['composer-add'].parts.action = '#add';
  const result = await capture(mockClient(), config, resolve(dir, 'out'));
  assert.deepEqual(result.contract.parts, ['addButton', 'action']);
  for (const state of Object.values(result.states)) {
    assert.deepEqual(state.parts.action, state.parts.addButton);
  }
});
test('scroll offsets affect page screenshot clip, never viewport geometry or pointer coordinates', async t => {
  const dir = workspace(t), client = mockClient({ scrollX: 100, scrollY: 400 });
  const result = await capture(client, recipe(), resolve(dir, 'out'));
  const shots = client.events.filter(e => e.method === 'Page.captureScreenshot');
  assert(shots.every(e => e.params.clip.x === 120 && e.params.clip.y === 420));
  assert.equal(result.states.default.root.rect.y0, 20);
  assert(client.events.some(e => e.method === 'Input.dispatchMouseEvent' && e.params.x === 40 && e.params.y === 40));
  assert.equal(result.page.scrollY, 400); assert.equal(result.coordinates.geometry, 'viewport-css-px');
});
function stagedCapture(dir) {
  const stage = resolve(dir, 'stage'); mkdirSync(stage);
  writeFileSync(resolve(stage, 'one.png'), 'one'); writeFileSync(resolve(stage, 'two.png'), 'two');
  writeFileSync(resolve(stage, 'component.json'), '{"complete":true}'); return stage;
}
test('publication creates destination exclusively and copies manifest last', t => {
  const dir = workspace(t), stage = stagedCapture(dir), out = resolve(dir, 'out'), order = [];
  publishCapture(stage, out, { copy(from, to, flags) { order.push(to); copyFileSync(from, to, flags); } });
  assert.equal(order.at(-1), resolve(out, 'component.json'));
  assert.deepEqual(readdirSync(out).sort(), readdirSync(stage).sort());
  assert.throws(() => publishCapture(stage, out), /EEXIST/);
  assert.equal(readFileSync(resolve(out, 'one.png'), 'utf8'), 'one');
});
test('publication failure removes only its files and publishes no manifest', t => {
  const dir = workspace(t), stage = stagedCapture(dir), out = resolve(dir, 'out'); let copies = 0;
  assert.throws(() => publishCapture(stage, out, { copy(from, to, flags) {
    if (++copies === 2) throw Error('injected I/O failure'); copyFileSync(from, to, flags);
  } }), /I\/O failure/);
  assert.equal(existsSync(out), false); assert.equal(readdirSync(stage).length, 3);
});
test('failed final manifest copy rolls back previously copied images', t => {
  const dir = workspace(t), stage = stagedCapture(dir), out = resolve(dir, 'out');
  assert.throws(() => publishCapture(stage, out, { copy(from, to, flags) {
    if (to.endsWith('component.json')) throw Error('manifest write failed'); copyFileSync(from, to, flags);
  } }), /manifest write failed/);
  assert.equal(existsSync(out), false);
});
test('publication collision preserves third-party files and has no success manifest', t => {
  const dir = workspace(t), stage = stagedCapture(dir), out = resolve(dir, 'out'); let copies = 0;
  assert.throws(() => publishCapture(stage, out, { copy(from, to, flags) {
    if (++copies === 2) writeFileSync(to, 'third-party', { flag: 'wx' });
    copyFileSync(from, to, flags);
  } }), /EEXIST/);
  assert.equal(existsSync(resolve(out, 'component.json')), false);
  assert.deepEqual(readdirSync(out), ['two.png']); assert.equal(readFileSync(resolve(out, 'two.png'), 'utf8'), 'third-party');
});
test('publication respects an existing empty output directory', t => {
  const dir = workspace(t), stage = stagedCapture(dir), out = resolve(dir, 'out'); mkdirSync(out);
  assert.throws(() => publishCapture(stage, out), /EEXIST/); assert.deepEqual(readdirSync(out), []);
});
test('missing image dependencies cause nonzero exit, never a skipped pixel PASS', t => {
  const dir = workspace(t);
  writeFileSync(resolve(dir, 'verify-components.mjs'), readFileSync(resolve(scriptDir, 'verify-components.mjs')));
  writeFileSync(resolve(dir, 'components.mjs'), readFileSync(resolve(scriptDir, 'components.mjs')));
  const child = spawnSync(process.execPath, [resolve(dir, 'verify-components.mjs'), '/tmp/ref', '/tmp/actual', '/tmp/report', '--strict-pixel', '0.08'], { encoding: 'utf8' });
  assert.notEqual(child.status, 0); assert.match(child.stderr, /ERR_MODULE_NOT_FOUND/);
});
