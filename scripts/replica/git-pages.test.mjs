import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, rmSync, statSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';
import { componentConfig } from './components.mjs';

const dir = dirname(fileURLToPath(import.meta.url));
const selectorFile = resolve(dir, 'git-pages.selectors.json');

test('Changes recipe opens the synthetic thread from Home and restores Home after closing', () => {
  const config = JSON.parse(readFileSync(selectorFile, 'utf8'));
  const changes = componentConfig(config, 'sidebar-changes-panel');
  assert.deepEqual(changes.before, [
    { type: 'click', selector: '[data-app-action-sidebar-thread-title^="Synthetic R1 Changes fixture check."]' },
    { type: 'click', selector: 'button[data-slot="thread-summary-panel-item-trigger"]' },
  ]);
  assert.equal(changes.root, '[role="tabpanel"][aria-label="变更"][data-tab-id="diff"]');
  assert.deepEqual(changes.parts, { autoWrap: 'button[aria-label="自动换行"]' });
  assert.equal(changes.target, 'autoWrap');
  assert.equal(changes.theme, 'light');
  assert.deepEqual(changes.states, ['default', 'hover', 'focus']);
  assert.deepEqual(changes.after, [
    { type: 'click', selector: 'button[aria-label="关闭变更标签页"]' },
    { type: 'click', selector: 'button[data-sidebar-destination="builtin:home"]:not([style*="display: none"] *)' },
  ]);
});

test('fixture prep creates only synthetic Git changes and refuses overwrite', t => {
  const parent = mkdtempSync(resolve(tmpdir(), 'harness-96-fixture-test-'));
  t.after(() => rmSync(parent, { recursive: true, force: true }));
  const target = resolve(parent, 'fixture');
  const script = resolve(dir, 'prepare-changes-fixture.sh');
  const created = spawnSync('/bin/sh', [script, target], { encoding: 'utf8' });
  assert.equal(created.status, 0, created.stderr);
  assert.equal(created.stdout.trim(), target);
  assert.equal(statSync(resolve(target, '.git')).isDirectory(), true);
  assert.deepEqual(spawnSync('git', ['-C', target, 'status', '--short'], { encoding: 'utf8' }).stdout.trim().split('\n').sort(), ['?? untracked.txt', 'M README.txt']);
  assert.equal(spawnSync('/bin/sh', [script, target], { encoding: 'utf8' }).status, 1);
  assert.deepEqual(spawnSync('git', ['-C', target, 'log', '-1', '--format=%s'], { encoding: 'utf8' }).stdout.trim(), 'fixture baseline');
});
