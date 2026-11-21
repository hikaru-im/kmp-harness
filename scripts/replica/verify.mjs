#!/usr/bin/env node
import { createHash } from 'node:crypto';
import { readFileSync, realpathSync, writeFileSync } from 'node:fs';
import { isAbsolute, relative, resolve, sep } from 'node:path';
import { PNG } from 'pngjs';
import pixelmatch from 'pixelmatch';

const tolerance = 1;
const states = ['default', 'hover'];
const targets = {
  'composer-reasoning-menu': { hover: 'slider', parts: ['modelChip', 'slider'] },
  'composer-model-menu': { hover: 'firstRow', parts: ['firstRow', 'selectedRow'] },
};

function verify([baselineArg, actualArg, pixelFlag, pixelArg, ...extra]) {
  const strictPixel = pixelFlag === '--strict-pixel' ? Number(pixelArg) : null;
  if (!baselineArg || !actualArg || extra.length || (pixelFlag !== undefined &&
    (strictPixel === null || !pixelArg || !Number.isFinite(strictPixel) || strictPixel < 0 || strictPixel > 1))) {
    throw new Error('Usage: verify.mjs <baseline-dir> <actual-dir> [--strict-pixel <0..1>]');
  }
  const baselineDir = realpathSync(baselineArg);
  const actualDir = realpathSync(actualArg);
  const pathFromBaseline = relative(baselineDir, actualDir);
  if (!pathFromBaseline || (!isAbsolute(pathFromBaseline) && pathFromBaseline !== '..' && !pathFromBaseline.startsWith('..' + sep))) {
    throw new Error('Actual evidence and reports must be outside the baseline directory');
  }
  const source = readFileSync(resolve(baselineDir, 'composer.json'));
  const reference = JSON.parse(source);
  const actual = JSON.parse(readFileSync(resolve(actualDir, 'composer.json')));
  if (reference.version !== 1 || actual.version !== 1) throw new Error('Unsupported evidence version');
  if (createHash('sha256').update(source).digest('hex') !== actual.referenceSha256) {
    throw new Error('Actual evidence was generated from a different baseline; run the JVM dump again');
  }
  const density = actual.density;
  if (!Number.isFinite(density) || density <= 0 || !Number.isFinite(reference.meta.density) || reference.meta.density <= 0) {
    throw new Error('Invalid evidence density');
  }
  if (reference.meta.theme !== actual.theme) throw new Error('Reference and actual themes differ');
  const lines = [];
  let failures = 0;
  const check = (ok, text) => {
    if (!ok) failures++;
    lines.push(`${ok ? 'PASS' : 'FAIL'} ${text}`);
  };
  const readImage = (dir, name, state) => PNG.sync.read(readFileSync(resolve(dir, `${name}.${state}.png`)));
  const sameSize = (before, after) => before.width === after.width && before.height === after.height;
  const size = image => `${image.width}×${image.height}`;
  const crop = (image, box, density) => {
    const x = Math.max(0, Math.round(box.x * density));
    const y = Math.max(0, Math.round(box.y * density));
    const width = Math.min(image.width - x, Math.round(box.w * density));
    const height = Math.min(image.height - y, Math.round(box.h * density));
    if (width < 1 || height < 1) throw new Error('Hover target outside screenshot');
    const region = new PNG({ width, height });
    PNG.bitblt(image, region, x, y, width, height, 0, 0);
    return region;
  };
  for (const [name, target] of Object.entries(targets)) {
    const referenceMenu = reference.menus[name];
    const actualMenu = actual.menus[name];
    const images = {};
    for (const state of states) {
      lines.push(`\n## ${name} / ${state}`);
      const expected = referenceMenu[state];
      const observed = actualMenu[state];
      check(expected.hovered === (state === 'hover'), 'reference pointer state');
      const compare = (part, referenceRect, actualRect, keys) => {
        for (const key of keys) {
          const value = actualRect[key] / density;
          const delta = value - referenceRect[key];
          check(Math.abs(delta) <= tolerance,
            `${part}.${key}: reference=${referenceRect[key].toFixed(2)} actual=${value.toFixed(2)} Δ=${delta.toFixed(2)} CSS px`);
        }
      };
      compare('root', expected.root.rect, observed.root, ['w', 'h']);
      for (const part of target.parts) compare(part, expected.parts[part].rect, observed.parts[part], ['x', 'y', 'w', 'h']);
      const refImage = readImage(baselineDir, name, state);
      const actualImage = readImage(actualDir, name, state);
      images[state] = { reference: refImage, actual: actualImage };
      if (sameSize(refImage, actualImage) && reference.meta.density === density) {
        const diff = new PNG({ width: refImage.width, height: refImage.height });
        const ratio = pixelmatch(refImage.data, actualImage.data, diff.data, diff.width, diff.height) / (diff.width * diff.height);
        writeFileSync(resolve(actualDir, `${name}.${state}.diff.png`), PNG.sync.write(diff));
        const message = `pixel difference: ${(ratio * 100).toFixed(2)}%`;
        if (strictPixel === null) lines.push(`INFO ${message}`);
        else check(ratio <= strictPixel, `${message} (limit ${(strictPixel * 100).toFixed(2)}%)`);
      } else {
        const message = `pixel comparison unavailable: reference ${size(refImage)} @${reference.meta.density} vs actual ${size(actualImage)} @${density}`;
        if (strictPixel === null) lines.push(`INFO ${message}`);
        else check(false, message);
      }
    }
    for (const side of ['reference', 'actual']) {
      const box = side === 'reference' ? referenceMenu.default.parts[target.hover].rect : actualMenu.default.parts[target.hover];
      const scale = side === 'reference' ? reference.meta.density : density;
      const before = crop(images.default[side], box, scale);
      const after = crop(images.hover[side], box, scale);
      const count = sameSize(before, after)
        ? pixelmatch(before.data, after.data, undefined, before.width, before.height, { includeAA: true, threshold: 0.02 })
        : 0;
      check(count > 0, `${name} ${side} hover changed ${count} pixels inside ${target.hover}`);
    }
  }
  const report = `# Composer replica: ${failures ? `FAIL (${failures} checks)` : 'PASS'}\n` +
    `Theme: ${actual.theme}; geometry tolerance: ${tolerance} CSS px.\n\n${lines.join('\n')}\n`;
  const reportPath = resolve(actualDir, 'report.md');
  writeFileSync(reportPath, report);
  console.log(report + `\nReport → ${reportPath}`);
  return failures ? 1 : 0;
}

try { process.exitCode = verify(process.argv.slice(2)); }
catch (error) { console.error(error.message); process.exitCode = 2; }
