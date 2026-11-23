import test from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { resolve } from 'node:path';
import { fingerprint, main, parseArgs, plan, runStep, testResult } from './cycle.mjs';

const summary = (found, passed, skipped = 0) => `[ ${found} tests found ]\n[ ${passed} tests successful ]\n[ ${skipped} tests skipped ]\n[ 0 tests failed ]`;
function workspace(t) {
  const dir = mkdtempSync(resolve(tmpdir(), 'composer-cycle-test-'));
  t.after(() => rmSync(dir, { recursive: true, force: true })); return dir;
}
test('execution is opt-in and repetition is bounded', () => {
  const args = ['--build-dir', '/tmp/build', '--out', '/tmp/out'];
  assert.equal(parseArgs(args).execute, false);
  for (const rounds of ['0', '6', 'Infinity', '1.5']) assert.throws(() => parseArgs([...args, '--rounds', rounds]));
  assert.throws(() => parseArgs([...args, '--suite', 'menus']));
});
test('test success requires all selected tests to execute, including expected method count', () => {
  assert(testResult(summary(7, 7), 7).valid);
  for (const text of [summary(0, 0), summary(7, 6, 1), summary(6, 6), 'BUILD SUCCESS']) assert(!testResult(text, 7).valid);
});
test('capture is absent; each export precedes a separate offline process', () => {
  const options = { suite: 'p0', buildDir: '/tmp/build', menuReference: '/tmp/reference', emptyReference: '/tmp/empty-reference' };
  const steps = plan(options, '/tmp/out/round-1');
  assert.deepEqual(steps.map(s => s.phase), ['test', 'test', 'export', 'offline', 'export', 'offline']);
  assert(!JSON.stringify(steps).includes('extract.mjs'));
  assert.equal(steps[2].env.REPLICA_ACTUAL, '/tmp/out/round-1/menus');
  assert.equal(steps[3].args.at(-1), '/tmp/out/round-1/menus');
});
test('references cannot overlap outputs through a normal directory', async t => {
  const dir = workspace(t), ref = resolve(dir, 'ref'); mkdirSync(ref);
  writeFileSync(resolve(ref, 'composer.json'), '{}');
  await assert.rejects(main(['--suite', 'menus', '--menu-reference', ref,
    '--build-dir', resolve(dir, 'build'), '--out', resolve(ref, 'actual')]), /Reference must be separate/);
});
test('fingerprint detects changed PNG evidence, not only metadata', t => {
  const dir = workspace(t); writeFileSync(resolve(dir, 'composer.json'), '{}');
  writeFileSync(resolve(dir, 'state.png'), 'first'); const before = fingerprint(dir);
  writeFileSync(resolve(dir, 'state.png'), 'second'); assert.notEqual(fingerprint(dir), before);
});
test('child result distinguishes zero tests, failures and offline differences', async t => {
  const dir = workspace(t);
  for (const [phase, text, code, status] of [
    ['test', summary(1, 1), 0, 'PASS'], ['test', summary(0, 0), 0, 'FAIL'],
    ['test', summary(1, 1), 1, 'FAIL'], ['offline', 'DIFF', 1, 'DIFF'],
  ]) {
    const step = { id: 'fixture', phase, command: process.execPath,
      args: ['-e', `console.log(${JSON.stringify(text)});process.exitCode=${code}`] };
    const result = await runStep(step, resolve(dir, 'child.log'), 5, new AbortController().signal);
    assert.equal(result.status, status);
  }
});
test('timeout terminates a hung child and records a non-pass result', async t => {
  const dir = workspace(t);
  const result = await runStep({ id: 'hung', phase: 'test', command: process.execPath,
    args: ['-e', 'setInterval(()=>{},1000)'] }, resolve(dir, 'timeout.log'), 0.15, new AbortController().signal);
  assert.equal(result.status, 'TIMEOUT');
});
test('abort terminates the active child', async t => {
  const dir = workspace(t), abort = new AbortController();
  const timer = setTimeout(() => abort.abort(), 150);
  t.after(() => clearTimeout(timer));
  const result = await runStep({ id: 'cancel', phase: 'test', command: process.execPath,
    args: ['-e', 'setInterval(()=>{},1000)'] }, resolve(dir, 'abort.log'), 5, abort.signal);
  assert.equal(result.status, 'INTERRUPTED');
});
test('failed step stops later stages and rounds, retains report, releases owned lock', async t => {
  const dir = workspace(t), out = resolve(dir, 'out'), build = resolve(dir, 'build'); let calls = 0;
  const code = await main(['--build-dir', build, '--out', out, '--rounds', '2', '--execute'], {
    executeStep: async (step, log) => { calls++; writeFileSync(log, 'failed fixture');
      return { id: step.id, phase: step.phase, status: 'FAIL', elapsedSeconds: 0, log }; },
  });
  assert.equal(code, 1); assert.equal(calls, 1);
  const report = JSON.parse(readFileSync(resolve(out, 'report.json')));
  assert.equal(report.status, 'FAIL'); assert.equal(report.fullAcceptance, 'PENDING');
  assert(!existsSync(resolve(build, '.composer-cycle.lock')));
});
test('successful rounds use independent output directories and retain pending native gates', async t => {
  const dir = workspace(t), out = resolve(dir, 'out'); const logs = [];
  const code = await main(['--build-dir', resolve(dir, 'build'), '--out', out, '--rounds', '2', '--execute'], {
    executeStep: async (step, log) => { logs.push(log); writeFileSync(log, 'pass fixture');
      return { id: step.id, phase: step.phase, status: 'PASS', elapsedSeconds: 0, log }; },
  });
  assert.equal(code, 0); assert.equal(logs.length, 4); assert.equal(new Set(logs).size, 4);
  const report = JSON.parse(readFileSync(resolve(out, 'report.json')));
  assert.equal(report.status, 'PASS'); assert.equal(report.fullAcceptance, 'PENDING');
});
