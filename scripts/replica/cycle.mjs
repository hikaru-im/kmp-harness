#!/usr/bin/env node
// Bounded regression runner. Reference capture and native acceptance remain separate.
import { spawn } from 'node:child_process';
import { createHash } from 'node:crypto';
import { existsSync, mkdirSync, readFileSync, readdirSync, realpathSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, isAbsolute, relative, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const ui = 'im.hikaru.harness.desktop.LiveConversationInteractionTest';
const controller = 'im.hikaru.harness.client.conversation.ConversationControllerTest';
const pending = [
  'P0 原版状态基准及对应 Compose 状态导出尚未建立；菜单导出不覆盖输入／发送状态。',
  '真实中文输入法候选、原生文件选择器、系统焦点及完整 jvm-app 手动验收。',
  '真实发送／停止链路、运行时权限生效；当前自动测试使用替身或测试回调。',
  'P1/P2 清单未被下列测试选择器覆盖的项仍待验收，详见 composer-acceptance.md。',
];
const methods = (module, cls, names, id) => ({ id, phase: 'test', module,
  selectors: names.map(name => `--include-test=${cls}.${name}`), expected: names.length });
const classes = (module, names, id) => ({ id, phase: 'test', module,
  selectors: names.map(name => `--include-classes=${name}`) });

export function parseArgs(args) {
  const options = { suite: 'p0', rounds: 1, timeoutSeconds: 900, execute: false };
  const keys = { '--suite': 'suite', '--rounds': 'rounds', '--timeout-seconds': 'timeoutSeconds',
    '--build-dir': 'buildDir', '--out': 'out', '--menu-reference': 'menuReference', '--empty-reference': 'emptyReference' };
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--execute') { options.execute = true; continue; }
    if (args[i] === '--help') { options.help = true; continue; }
    const key = keys[args[i]];
    if (!key || !args[i + 1] || args[i + 1].startsWith('--')) throw Error(`Unknown or missing option: ${args[i]}`);
    options[key] = args[++i];
  }
  if (options.help) return options;
  for (const [key, max] of [['rounds', 5], ['timeoutSeconds', 3600]]) {
    options[key] = Number(options[key]);
    if (!Number.isInteger(options[key]) || options[key] < 1 || options[key] > max) throw Error(`Invalid ${key}: 1..${max}`);
  }
  if (!['p0', 'extended', 'menus'].includes(options.suite)) throw Error('suite must be p0, extended or menus');
  if (options.suite === 'menus' && !options.menuReference && !options.emptyReference) throw Error('menus requires an explicit reference directory');
  if (!options.buildDir || !options.out) throw Error('--build-dir and a NEW --out directory are required');
  return options;
}

export function plan(options, roundDir) {
  const steps = [];
  if (options.suite !== 'menus') steps.push(
    methods('jvm-app', ui, [
      'enterSubmitsShiftEnterEditsAndBusyStateBlocksDuplicateSubmission',
      'enterBehaviorSettingDrivesTheSubmitChord', 'composerHintTracksTheEnterBehaviorAndDraftShape',
      'blankDisconnectedAndUnavailableDisableSendWithoutDroppingDraft',
      'phaseErrorsAndRunningRemoteStateKeepStopTruthfulAndRetryable',
      'escapeStopsARunningTurnAndStaysInertWhenSettled',
      'blockedSubmitShowsNoStandingHintAndOpensTheBlockedSubmitDialog',
    ], 'p0-ui'),
    methods('shared', controller, [
      'createFailurePreservesDraftAndReportsCreate', 'failedPromptRetainsCreatedIdAndExplicitRetryDoesNotRecreate',
      'delayedCreateAcquiresBusyAndPreventsDuplicateBeforeSuspension',
      'editsDuringCreateAndLocalCompletionArePreserved',
      'delayedCancelSurvivesRefreshAndFailureRestoresRunningAction',
      'stopAcknowledgementReleasesLocalWaitAndTheHostSettlesIdle',
    ], 'p0-controller'),
  );
  if (options.suite === 'extended') steps.push(
    methods('jvm-app', ui, ['addMenuShowsSupportedAndUnavailableActionsTruthfully',
      'addMenuKeepsTheFilePickerAction', 'permissionsSelectAndReflectLocallyWhileAttachmentStaysUnavailable',
      'longEditorAndFooterFit4206001440LightAndDarkViewports', 'configuredEditorCapAndViewportQuarterAreBothRespected',
      'editingStateStillRendersAboveTheComposer'], 'p1-ui'),
    classes('jvm-app', ['im.hikaru.harness.desktop.LiveHarnessConversationInteractionTest'], 'p1-app-fixtures'),
    classes('jvm-app', ['im.hikaru.harness.desktop.ModelPickerStackInteractionTest'], 'p1-menu-stack'),
    classes('jvm-app', ['im.hikaru.harness.desktop.ComposerAttachmentDesktopTest'], 'p1-file-reader'),
    classes('shared', ['im.hikaru.harness.client.app.ComposerPresentationTest'], 'p1-capabilities'),
    classes('shared', ['im.hikaru.harness.client.app.ComposerEffortIntentInteractionTest'], 'p1-effort-intent'),
    classes('shared', ['im.hikaru.harness.client.conversation.ComposerAttachmentsTest'], 'p1-attachments'),
  );
  for (const [key, id, cls, baselineEnv, actualEnv, verifier] of [
    ['menuReference', 'menus', 'ComposerReplicaDumpTest', 'REPLICA_BASELINE', 'REPLICA_ACTUAL', 'verify.mjs'],
    ['emptyReference', 'empty', 'ComposerEmptyReasoningDumpTest', 'REPLICA_EMPTY_BASELINE', 'REPLICA_EMPTY_ACTUAL', 'verify-empty-reasoning.mjs'],
  ]) {
    if (!options[key]) continue;
    const actual = resolve(roundDir, id);
    steps.push({ ...classes('shared', [`im.hikaru.harness.client.app.${cls}`], `${id}-export`),
      phase: 'export', expected: 1, env: { [baselineEnv]: options[key], [actualEnv]: actual } });
    steps.push({ id: `${id}-offline`, phase: 'offline', command: process.execPath,
      args: [resolve(root, 'scripts/replica', verifier), options[key], actual] });
  }
  return steps.map(step => step.command ? step : ({ ...step, command: resolve(root, 'kotlin'), args: [
    'test', `--build-dir=${options.buildDir}`, '-m', step.module, '-p', 'jvm', ...step.selectors,
  ] }));
}

function within(parent, child) {
  const rel = relative(parent, child);
  return rel === '' || (!isAbsolute(rel) && rel !== '..' && !rel.startsWith('..' + sep));
}
function canonical(path) {
  const absolute = resolve(root, path);
  return existsSync(absolute) ? realpathSync(absolute) : resolve(canonical(dirname(absolute)), absolute.split(sep).at(-1));
}
export function fingerprint(directory) {
  const hash = createHash('sha256');
  function walk(path) {
    for (const entry of readdirSync(path, { withFileTypes: true }).sort((a, b) => a.name.localeCompare(b.name))) {
      const file = resolve(path, entry.name);
      if (entry.isSymbolicLink()) throw Error(`Reference symlink is not supported: ${file}`);
      if (entry.isDirectory()) walk(file);
      else if (entry.isFile()) hash.update(JSON.stringify([relative(directory, file), createHash('sha256').update(readFileSync(file)).digest('hex')]));
    }
  }
  walk(directory); return hash.digest('hex');
}
export function testResult(text, expected) {
  const count = label => [...text.matchAll(new RegExp(`\\[\\s*(\\d+) tests ${label}\\s*\\]`, 'g'))].reduce((n, m) => n + Number(m[1]), 0);
  const found = count('found'), successful = count('successful');
  return { found, successful, valid: found > 0 && successful === found && count('failed') === 0 &&
    count('skipped') === 0 && count('aborted') === 0 && (expected === undefined || found === expected) };
}

export async function runStep(step, logPath, timeoutSeconds, signal) {
  const started = Date.now(); let output = '', timedOut = false, spawnError;
  // Do not let caller-provided export variables write evidence outside this round.
  const env = { ...process.env };
  for (const key of ['REPLICA_BASELINE', 'REPLICA_ACTUAL', 'REPLICA_EMPTY_BASELINE', 'REPLICA_EMPTY_ACTUAL']) delete env[key];
  const child = spawn(step.command, step.args, { cwd: root, env: { ...env, ...step.env },
    detached: process.platform !== 'win32', stdio: ['ignore', 'pipe', 'pipe'] });
  const append = data => { output += data.toString(); writeFileSync(logPath, output); };
  child.stdout.on('data', append); child.stderr.on('data', append);
  let killer;
  const kill = sig => { try { process.kill(process.platform === 'win32' ? child.pid : -child.pid, sig); } catch {} };
  const stop = () => { kill('SIGTERM'); killer ??= setTimeout(() => kill('SIGKILL'), 3000); };
  const timer = setTimeout(() => { timedOut = true; stop(); }, timeoutSeconds * 1000);
  signal.addEventListener('abort', stop, { once: true });
  if (signal.aborted) stop();
  child.on('error', error => { spawnError = error.message; });
  const [code, exitSignal] = await new Promise(done => child.on('close', (code, sig) => done([code, sig])));
  clearTimeout(timer); clearTimeout(killer); signal.removeEventListener('abort', stop);
  writeFileSync(logPath, output);
  const tests = step.phase === 'offline' ? null : testResult(output, step.expected);
  const status = signal.aborted ? 'INTERRUPTED' : timedOut ? 'TIMEOUT' : spawnError ? 'ERROR' :
    code === 0 && (!tests || tests.valid) ? 'PASS' : step.phase === 'offline' && code === 1 ? 'DIFF' : 'FAIL';
  return { id: step.id, phase: step.phase, status, code, signal: exitSignal, spawnError,
    elapsedSeconds: (Date.now() - started) / 1000, tests, log: logPath };
}

export async function main(args, { executeStep = runStep } = {}) {
  const options = parseArgs(args);
  if (options.help) {
    console.log('node scripts/replica/cycle.mjs --suite p0|extended|menus --build-dir DIR --out NEW_DIR\n' +
      '  [--rounds 1..5] [--timeout-seconds 1..3600] [--menu-reference DIR] [--empty-reference DIR] [--execute]\n' +
      'Without --execute: print plan only. Stops at the first failure/difference/timeout. No capture or repair.');
    return 0;
  }
  options.buildDir = canonical(options.buildDir); options.out = canonical(options.out);
  if (existsSync(options.out)) throw Error('Output already exists; choose a new --out directory');
  if (within(options.buildDir, options.out) || within(options.out, options.buildDir)) throw Error('Output and build directory must be separate');
  const references = {};
  for (const [key, filename] of [['menuReference', 'composer.json'], ['emptyReference', 'scenario.json']]) {
    if (!options[key]) continue;
    options[key] = realpathSync(resolve(root, options[key]));
    if (!existsSync(resolve(options[key], filename))) throw Error(`Missing ${filename}`);
    for (const output of [options.out, options.buildDir]) {
      if (within(options[key], output) || within(output, options[key])) throw Error('Reference must be separate from output/build directories');
    }
    references[options[key]] = fingerprint(options[key]);
  }
  const rounds = Array.from({ length: options.rounds }, (_, i) => ({ round: i + 1,
    dir: resolve(options.out, `round-${i + 1}`), steps: plan(options, resolve(options.out, `round-${i + 1}`)) }));
  if (!options.execute) { console.log(JSON.stringify({ options, references, rounds, pending }, null, 2)); return 0; }
  mkdirSync(options.buildDir, { recursive: true });
  const lock = resolve(options.buildDir, '.composer-cycle.lock');
  try { mkdirSync(lock); } catch { throw Error(`Another cycle owns ${lock}; inspect before removing a stale lock`); }
  writeFileSync(resolve(lock, 'owner.json'), JSON.stringify({ pid: process.pid, out: options.out }));
  const abort = new AbortController(); const interrupt = () => abort.abort();
  process.on('SIGINT', interrupt); process.on('SIGTERM', interrupt);
  const report = { status: 'RUNNING', fullAcceptance: 'PENDING', options, references, pending, results: [] };
  const save = () => {
    writeFileSync(resolve(options.out, 'report.json'), JSON.stringify(report, null, 2) + '\n');
    writeFileSync(resolve(options.out, 'report.md'), `# Composer bounded cycle: ${report.status}\n\n` +
      'Full native/reference acceptance: PENDING. Passing these fixtures does not complete the acceptance checklist.\n\n' +
      report.results.map(r => `- Round ${r.round} / ${r.id}: **${r.status}** (${r.elapsedSeconds}s), [log](${relative(options.out, r.log).split(sep).join('/')})`).join('\n') +
      '\n\nPending:\n\n' + pending.map(p => `- ${p}`).join('\n') + (report.error ? `\n\nError: ${report.error}\n` : '\n'));
  };
  try {
    mkdirSync(options.out, { recursive: true });
    writeFileSync(resolve(options.out, 'plan.json'), JSON.stringify(rounds, null, 2) + '\n'); save();
    for (const round of rounds) {
      mkdirSync(round.dir);
      for (const step of round.steps) {
        if (abort.signal.aborted) { report.status = 'INTERRUPTED'; save(); return 130; }
        for (const [dir, hash] of Object.entries(references)) if (fingerprint(dir) !== hash) throw Error(`Reference changed: ${dir}`);
        console.log(`Round ${round.round}/${options.rounds}: ${step.id} (${step.phase})`);
        const result = await executeStep(step, resolve(round.dir, step.id + '.log'), options.timeoutSeconds, abort.signal);
        report.results.push({ round: round.round, ...result }); save();
        for (const [dir, hash] of Object.entries(references)) if (fingerprint(dir) !== hash) throw Error(`Reference changed: ${dir}`);
        if (result.status !== 'PASS') { report.status = result.status; save(); return result.status === 'INTERRUPTED' ? 130 : 1; }
      }
    }
    report.status = 'PASS'; save(); return 0;
  } catch (error) { report.status = 'ERROR'; report.error = error.message; if (existsSync(options.out)) save(); throw error; }
  finally { process.off('SIGINT', interrupt); process.off('SIGTERM', interrupt); rmSync(lock, { recursive: true }); }
}
if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main(process.argv.slice(2)).then(code => { process.exitCode = code; }).catch(error => { console.error(error.message); process.exitCode = 2; });
}
