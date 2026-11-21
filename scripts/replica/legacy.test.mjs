// Regression tests for existing menu/tokens interfaces: no original evidence is synthesized for acceptance.
import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { PNG } from 'pngjs';
import { run } from './extract.mjs';

const scriptDir = fileURLToPath(new URL('.', import.meta.url));
function workspace(t) {
  const dir = mkdtempSync(resolve(tmpdir(), 'replica-legacy-unit-'));
  t.after(() => rmSync(dir, { recursive: true, force: true })); return dir;
}
function legacyPair(t) {
  const dir = workspace(t), ref = resolve(dir, 'reference'), actual = resolve(dir, 'actual'); mkdirSync(ref); mkdirSync(actual);
  const reference = { version: 1, meta: { theme: 'light', density: 1 }, menus: {} };
  const observed = { version: 1, theme: 'light', density: 1, menus: {} };
  for (const [name, parts] of Object.entries({ 'composer-reasoning-menu': ['modelChip', 'slider'], 'composer-model-menu': ['firstRow', 'selectedRow'] })) {
    reference.menus[name] = {}; observed.menus[name] = {};
    for (const state of ['default', 'hover']) {
      const rect = { x: 0, y: 0, w: 20, h: 20 };
      reference.menus[name][state] = { hovered: state === 'hover', root: { rect }, parts: Object.fromEntries(parts.map(p => [p, { rect }])) };
      observed.menus[name][state] = { root: rect, parts: Object.fromEntries(parts.map(p => [p, rect])) };
      const png = new PNG({ width: 20, height: 20 }); png.data.fill(state === 'default' ? 255 : 0);
      for (const path of [ref, actual]) writeFileSync(resolve(path, `${name}.${state}.png`), PNG.sync.write(png));
    }
  }
  const bytes = Buffer.from(JSON.stringify(reference)); writeFileSync(resolve(ref, 'composer.json'), bytes);
  observed.referenceSha256 = createHash('sha256').update(bytes).digest('hex');
  const save = () => writeFileSync(resolve(actual, 'composer.json'), JSON.stringify(observed)); save();
  const verify = (...args) => spawnSync(process.execPath, [resolve(scriptDir, 'verify.mjs'), ref, actual, ...args], { encoding: 'utf8' });
  return { ref, actual, observed, save, verify };
}
test('legacy ping and tokens still use old metadata/output contract and reject overwrites', async t => {
  const dir = workspace(t), file = resolve(dir, 'tokens.json');
  let calls = 0;
  const client = { async send() { return { result: { value: calls++ % 2 === 0 ? { theme: 'light', width: 100, height: 100, density: 1 } : { '--background': 'rgb(255,255,255)' } } }; } };
  await run(client, ['tokens', 'light', file]);
  assert.equal(JSON.parse(readFileSync(file)).vars['--background'], 'rgb(255,255,255)');
  await assert.rejects(run(client, ['tokens', 'light', file]), /EEXIST/);
  await run({ async send() { return { result: { value: { theme: 'light' } } }; } }, ['ping']);
});
test('legacy menu strict comparison still passes valid fixture and catches density mismatch', t => {
  const p = legacyPair(t); assert.equal(p.verify('--strict-pixel', '0').status, 0);
  p.observed.density = 2; p.save(); assert.equal(p.verify('--strict-pixel', '0.08').status, 1);
});
for (const problem of ['missing', 'invalid', 'different-size', 'wrong-theme', 'wrong-reference', 'empty-states']) test(`legacy menu comparison rejects ${problem}`, t => {
  const p = legacyPair(t), path = resolve(p.actual, 'composer-model-menu.default.png');
  if (problem === 'missing') rmSync(path);
  if (problem === 'invalid') writeFileSync(path, 'not png');
  if (problem === 'different-size') writeFileSync(path, PNG.sync.write(new PNG({ width: 21, height: 20 })));
  if (problem === 'wrong-theme') { p.observed.theme = 'dark'; p.save(); }
  if (problem === 'wrong-reference') { p.observed.referenceSha256 = 'wrong'; p.save(); }
  if (problem === 'empty-states') { p.observed.menus = {}; p.save(); }
  assert.notEqual(p.verify('--strict-pixel', '0.08').status, 0);
});
