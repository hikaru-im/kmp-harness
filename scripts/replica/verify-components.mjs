#!/usr/bin/env node
// Offline only. Neither capture, Kotlin invocation nor baseline mutation belongs here.
import { existsSync, mkdirSync, readFileSync, realpathSync, writeFileSync } from 'node:fs';
import { dirname, isAbsolute, relative, resolve, sep } from 'node:path';
import { pathToFileURL } from 'node:url';
import { PNG } from 'pngjs';
import pixelmatch from 'pixelmatch';
import { schema, sha256, validateContract, validateSample } from './components.mjs';

function check(ok, message) { if (!ok) throw Error(message); }
function inside(parent, child) {
  const r = relative(parent, child); return !r || (!isAbsolute(r) && r !== '..' && !r.startsWith('..' + sep));
}
function canonical(path) {
  if (existsSync(path)) return realpathSync(path);
  return resolve(canonical(dirname(path)), relative(dirname(path), path));
}
function readImage(dir, state, meta) {
  check(typeof state.image === 'string' && /^[a-zA-Z][a-zA-Z0-9.-]*\.png$/.test(state.image), 'Unsafe image path');
  const path = realpathSync(resolve(dir, state.image));
  check(inside(dir, path), 'Image escaped evidence directory');
  const bytes = readFileSync(path);
  check(state.imageSha256 === sha256(bytes), 'Image hash mismatch (stale or modified evidence)');
  const image = PNG.sync.read(bytes), r = state.root.rect;
  check(Math.abs(image.width - r.w * meta.density) <= 1 && Math.abs(image.height - r.h * meta.density) <= 1, 'Image size does not match geometry/density');
  return image;
}
export function validateEvidence(evidence, kind) {
  check(evidence?.schema === schema && evidence.kind === kind && evidence.complete === true, `Expected complete ${kind} evidence, not a probe/partial result`);
  check(typeof evidence.component === 'string' && /^[a-zA-Z][a-zA-Z0-9-]*$/.test(evidence.component), 'Invalid component name');
  check(typeof evidence.capturedAt === 'string' && Number.isFinite(Date.parse(evidence.capturedAt)), 'Missing capture timestamp');
  validateContract(evidence.contract);
  check(evidence.states && JSON.stringify(Object.keys(evidence.states).sort()) === JSON.stringify([...evidence.contract.states].sort()), 'Empty, extra or missing states');
  const source = evidence.source;
  if (kind === 'reference') {
    check(source?.kind === 'cdp' && typeof source.targetId === 'string' && source.targetId &&
      typeof source.url === 'string' && /^app:\/\/-\/index\.html(?:[?#]|$)/.test(source.url) &&
      typeof source.userAgent === 'string' && source.userAgent && typeof source.platform === 'string' && source.platform, 'Missing or incompatible reference source');
  } else {
    check(source?.kind === 'compose-jvm' && source.testClass && source.os && source.javaVersion &&
      /^[a-f0-9]{64}$/.test(evidence.referenceSha256 ?? ''), 'Missing or incompatible actual source/baseline binding');
  }
  for (const state of evidence.contract.states) {
    const value = evidence.states[state];
    check(value?.parts && JSON.stringify(Object.keys(value.parts).sort()) === JSON.stringify([...evidence.contract.parts].sort()), 'Missing or extra parts');
    validateSample({ ...value, meta: evidence.meta }, state);
    check(typeof value.interaction.driver === 'string' && value.interaction.driver, 'Missing state driver');
    const root = value.root.rect;
    for (const part of Object.values(value.parts)) {
      const p = part.rect;
      check(p.x0 >= root.x0 - 0.01 && p.y0 >= root.y0 - 0.01 &&
        p.x0 + p.w <= root.x0 + root.w + 0.01 && p.y0 + p.h <= root.y0 + root.h + 0.01, 'Part lies outside component root');
    }
  }
}
export function verifyComponents(referenceArg, actualArg, reportArg, strictPixel = null) {
  check(strictPixel === null || (Number.isFinite(strictPixel) && strictPixel >= 0 && strictPixel <= 1), 'Invalid strict pixel threshold');
  const referenceDir = realpathSync(referenceArg), actualDir = realpathSync(actualArg), reportDir = canonical(resolve(reportArg));
  check(!inside(referenceDir, actualDir) && !inside(actualDir, referenceDir), 'Actual evidence must be separate from the baseline');
  check(![referenceDir, actualDir].some(dir => inside(dir, reportDir) || inside(reportDir, dir)), 'Reports must be outside both evidence directories');
  check(!existsSync(reportDir), 'Report directory must be NEW');
  const bytes = readFileSync(resolve(referenceDir, 'component.json'));
  const reference = JSON.parse(bytes), actual = JSON.parse(readFileSync(resolve(actualDir, 'component.json')));
  validateEvidence(reference, 'reference'); validateEvidence(actual, 'actual');
  check(actual.referenceSha256 === sha256(bytes), 'Actual was exported against a different reference; export again');
  check(actual.component === reference.component && JSON.stringify(actual.contract) === JSON.stringify(reference.contract), 'Component contract/source mismatch');
  for (const key of ['theme', 'width', 'height']) check(actual.meta[key] === reference.meta[key], `Environment mismatch: ${key}`);
  // Different density may still support CSS-pixel geometry; it NEVER supports strict pixels.
  const sameDensity = actual.meta.density === reference.meta.density;
  const checks = [], pixels = [], images = [];
  const compare = (label, a, b) => checks.push({ label, pass: Math.abs(a - b) <= 1, reference: a, actual: b });
  for (const state of reference.contract.states) {
    const a = reference.states[state], b = actual.states[state];
    for (const key of ['w', 'h']) compare(`${state}.root.${key}`, a.root.rect[key], b.root.rect[key]);
    for (const part of reference.contract.parts) {
      const p = a.parts[part].rect, q = b.parts[part].rect;
      for (const key of ['w', 'h']) compare(`${state}.${part}.${key}`, p[key], q[key]);
      compare(`${state}.${part}.x`, p.x0 - a.root.rect.x0, q.x0 - b.root.rect.x0);
      compare(`${state}.${part}.y`, p.y0 - a.root.rect.y0, q.y0 - b.root.rect.y0);
    }
    const left = readImage(referenceDir, a, reference.meta), right = readImage(actualDir, b, actual.meta);
    const comparable = sameDensity && left.width === right.width && left.height === right.height;
    if (!comparable) {
      pixels.push({ state, comparable: false, reason: 'size/density mismatch' });
      if (strictPixel !== null) checks.push({ label: `${state}.pixels`, pass: false });
    } else {
      const diff = new PNG({ width: left.width, height: left.height });
      const ratio = pixelmatch(left.data, right.data, diff.data, left.width, left.height, { threshold: 0.1 }) / (left.width * left.height);
      pixels.push({ state, comparable: true, ratio });
      images.push([`${state}.diff.png`, PNG.sync.write(diff)]);
      if (strictPixel !== null) checks.push({ label: `${state}.pixels`, pass: ratio <= strictPixel });
    }
  }
  const result = { schema: 'replica-component-report/v1', component: reference.component,
    status: checks.every(c => c.pass) ? 'PASS' : 'DIFF', pixelMode: strictPixel === null ? 'report-only' : 'strict',
    strictPixel, referenceSha256: sha256(bytes), actualSha256: sha256(readFileSync(resolve(actualDir, 'component.json'))),
    boundary: 'Geometry uses root-relative CSS px (tolerance 1); absolute window placement is not compared. Focus is NOT focus-visible. Full app and behavior acceptance remain pending.',
    checks, pixels };
  mkdirSync(dirname(reportDir), { recursive: true }); mkdirSync(reportDir);
  for (const [file, data] of images) writeFileSync(resolve(reportDir, file), data, { flag: 'wx' });
  writeFileSync(resolve(reportDir, 'report.json'), JSON.stringify(result, null, 2) + '\n', { flag: 'wx' });
  writeFileSync(resolve(reportDir, 'report.md'), `# ${result.status}: ${result.component}\n\nPixel mode: ${result.pixelMode}\n\n${result.boundary}\n\n` +
    checks.map(c => `${c.pass ? 'PASS' : 'DIFF'} ${c.label}`).join('\n') + '\n\n' +
    pixels.map(p => `${p.state}: ${p.comparable ? (p.ratio * 100).toFixed(3) + '%' : p.reason}`).join('\n') + '\n', { flag: 'wx' });
  return result;
}
export function main(args) {
  const [reference, actual, report, flag, threshold, ...extra] = args;
  if (!reference || !actual || !report || extra.length ||
    (flag !== undefined && (flag !== '--strict-pixel' || threshold === undefined || threshold.trim() === ''))) throw Error('Usage: verify-components.mjs <reference-dir> <actual-dir> <new-report-dir> [--strict-pixel <0..1>]');
  const result = verifyComponents(reference, actual, report, flag ? Number(threshold) : null);
  console.log(`${result.status}: ${result.component}; pixels ${result.pixelMode}`);
  return result.status === 'PASS' ? 0 : 1;
}
if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  try { process.exitCode = main(process.argv.slice(2)); }
  catch (error) { console.error(error.message); process.exitCode = 2; }
}
