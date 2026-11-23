#!/usr/bin/env node
// Offline only: no CDP, application launch, Kotlin build, or baseline writes.
import { createHash } from 'node:crypto';
import { readFileSync, realpathSync, writeFileSync } from 'node:fs';
import { isAbsolute, relative, resolve, sep } from 'node:path';
import { PNG } from 'pngjs';
import pixelmatch from 'pixelmatch';

function verify([referenceArg, actualArg, ...extra]) {
  if (!referenceArg || !actualArg || extra.length) throw Error('Usage: verify-empty-reasoning.mjs <reference-dir> <actual-dir>');
  const referenceDir = realpathSync(referenceArg), actualDir = realpathSync(actualArg);
  const rel = relative(referenceDir, actualDir);
  if (!rel || (!isAbsolute(rel) && rel !== '..' && !rel.startsWith('..' + sep))) throw Error('Actual output must be outside the reference');
  const bytes = readFileSync(resolve(referenceDir, 'scenario.json'));
  const reference = JSON.parse(bytes), actual = JSON.parse(readFileSync(resolve(actualDir, 'scenario.json')));
  if (reference.version !== 1 || actual.version !== 1 || reference.synthetic !== true || actual.synthetic !== true) throw Error('Expected explicitly labelled synthetic evidence');
  if (actual.referenceSha256 !== createHash('sha256').update(bytes).digest('hex')) throw Error('Export does not match this reference');
  let differences = 0;
  const lines = [
    '# Synthetic empty reasoning: offline comparison',
    '',
    '合成场景：原版 model/list 查询缓存注入空等级；不是已有模型的真实能力声明。',
    `Compose scope: ${actual.fixtureScope}`,
    'Geometry tolerance: 1 CSS px. Pixel limit: 8%. Absolute window placement is not compared.',
    'Reference entry text is visible DOM text; Compose entry text is semantics. Read the paired screenshots to assess visible wording.',
    '',
  ];
  const check = (ok, text) => { if (!ok) differences++; lines.push(`${ok ? 'PASS' : 'DIFF'} ${text}`); };
  const pathIn = (dir, file) => {
    if (typeof file !== 'string' || file.includes('/') || file.includes('\\') || !file.endsWith('.png')) throw Error('Invalid evidence image name');
    return resolve(dir, file);
  };
  for (const [name, expected] of Object.entries(reference.states)) {
    if (!/^[a-z-]+$/.test(name)) throw Error('Invalid state name');
    const observed = actual.states[name];
    if (!observed) throw Error(`Missing state ${name}`);
    lines.push(`\n## ${name}\n`);
    lines.push(`Reference entry: ${expected.entryText}`, `Compose entry semantics: ${observed.entryText}`);
    if (actual.visibleEntrySemantics === true) check(expected.entryText === observed.entryText, 'visible entry wording');
    if (observed.reopenedAfterSelection) lines.push('INFO Compose closed after model selection; the trigger was clicked again to capture the restored open state. This does not establish matching selection transitions.');
    check(expected.menuKind === observed.menuKind, `menu: reference=${expected.menuKind}; Compose=${observed.menuKind}`);
    check(expected.sliderCount === observed.sliderCount, `slider count: reference=${expected.sliderCount}; Compose=${observed.sliderCount}`);
    if (expected.sliderCount === 1 && observed.sliderCount === 1) {
      lines.push(`INFO slider reference=${JSON.stringify(expected.sliders[0])}; Compose=${JSON.stringify(observed.sliders[0])}`);
      // The default slot is a real UI difference. Do not remap the range to make it match.
      check(Number(expected.sliders[0].max) - Number(expected.sliders[0].min) === Number(observed.sliders[0].max) - Number(observed.sliders[0].min), 'slider stop count');
    }
    for (const part of ['entry', 'menu']) {
      const a = expected[part + 'Rect'], b = observed[part + 'Rect'];
      if (!a && !b) continue;
      if (!a || !b) { check(false, `${part} present on only one side`); continue; }
      for (const axis of ['w', 'h']) check(Math.abs(a[axis] - b[axis]) <= 1, `${part}.${axis}: reference=${a[axis].toFixed(2)} Compose=${b[axis].toFixed(2)}`);
      const refFile = expected[part + 'Image'], actualFile = observed[part + 'Image'];
      const imageA = PNG.sync.read(readFileSync(pathIn(referenceDir, refFile)));
      const imageB = PNG.sync.read(readFileSync(pathIn(actualDir, actualFile)));
      if (imageA.width === imageB.width && imageA.height === imageB.height && actual.density === reference.meta.density) {
        const diff = new PNG({ width: imageA.width, height: imageA.height });
        const ratio = pixelmatch(imageA.data, imageB.data, diff.data, diff.width, diff.height) / (diff.width * diff.height);
        writeFileSync(resolve(actualDir, `${name}-${part}.diff.png`), PNG.sync.write(diff));
        check(ratio <= 0.08, `${part} pixel difference ${(ratio * 100).toFixed(2)}%`);
      } else {
        lines.push(`INFO ${part} pixels not compared: ${imageA.width}×${imageA.height} @${reference.meta.density} vs ${imageB.width}×${imageB.height} @${actual.density}; no resizing or padding.`);
      }
      const refLink = relative(actualDir, pathIn(referenceDir, refFile)).split(sep).map(encodeURIComponent).join('/');
      lines.push(`\nReference ${part}:\n\n![Reference ${part}](${refLink})\n`, `Compose ${part}:\n\n![Compose ${part}](${actualFile})\n`);
    }
  }
  lines.splice(2, 0, `Result: ${differences ? `DIFF (${differences} checks)` : 'PASS'}`, '');
  writeFileSync(resolve(actualDir, 'report.md'), lines.join('\n') + '\n');
  console.log(`${differences} differing checks. Synthetic-scene report → ${resolve(actualDir, 'report.md')}`);
  return differences ? 1 : 0;
}
try { process.exitCode = verify(process.argv.slice(2)); }
catch (error) { console.error(error.message); process.exitCode = 2; }
