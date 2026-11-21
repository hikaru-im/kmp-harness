// Real Chromium regression fixtures, run inside ego-browser nodejs (see replica-components.md).
// All pages are local data: documents, never the original app or user pages.
import assert from 'node:assert/strict';
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { PNG } from 'pngjs';
import { captureComponent } from './components.mjs';

export async function runBrowserRegression(page, output) {
  mkdirSync(output); // NEW directory only; retain fixture images for independent inspection.
  const client = { targetId: 'isolated-local-browser-fixture', send: (method, params) => page.cdp(method, params) };
  const results = [];
  const recipe = { schema: 'replica-selectors/v1', components: {
    'fixture-red': { root: '#component', parts: { button: '#button' }, target: 'button',
      theme: 'light', states: ['default'], before: [], after: [] },
  } };
  const fixture = (style, outerStyle = '') => `<!doctype html><meta charset="utf-8"><title>Local component capture regression</title>
    <style>:root{color-scheme:light}html,body{margin:0;min-height:2200px;background:white}
    #container{position:absolute;left:20px;top:800px;${outerStyle}}
    #component{position:relative;width:100px;height:60px;${style}}
    #button{display:block;width:100px;height:60px;padding:0;border:0;background:rgb(255,0,0)}</style>
    <div id="container"><div id="component"><button id="button" aria-label="local red fixture"></button></div></div>`;
  async function navigate(style, outerStyle = '') {
    await page.goto('data:text/html;charset=utf-8,' + encodeURIComponent(fixture(style, outerStyle)));
    await page.evaluate(() => { window.scrollTo(0, 400); });
    const position = await page.evaluate(() => ({ x: scrollX, y: scrollY, width: innerWidth, height: innerHeight,
      supportsCheckVisibility: typeof document.getElementById('button').checkVisibility === 'function' }));
    assert.equal(position.y, 400); assert(position.height > 460, 'Fixture requires viewport height >460');
    assert(position.supportsCheckVisibility); return position;
  }
  async function accepts(label, style, outerStyle = '') {
    await navigate(style, outerStyle);
    const out = resolve(output, label);
    const result = await captureComponent(client, recipe, 'fixture-red', out);
    assert.equal(result.page.scrollY, 400); assert.equal(result.states.default.root.rect.y0, 400 + (style.includes('top:20px') ? 20 : 0));
    const png = PNG.sync.read(readFileSync(resolve(out, result.states.default.image)));
    const i = (Math.floor(5 * result.meta.density) * png.width + Math.floor(5 * result.meta.density)) * 4;
    assert.deepEqual([...png.data.subarray(i, i + 4)], [255, 0, 0, 255], 'Screenshot must contain the real red component, not white from the wrong page location');
    results.push({ name: label, pass: true, scrollY: result.page.scrollY, rect: result.states.default.root.rect,
      png: { width: png.width, height: png.height, topLeftInsetRgba: [...png.data.subarray(i, i + 4)] } });
  }
  await accepts('scrolled-red', '');
  await accepts('visible-overflow-parent', '', 'overflow:hidden;width:140px;height:100px');
  await accepts('partially-clipped', 'top:20px', 'overflow:hidden;width:100px;height:60px');
  for (const [name, style, outerStyle] of [
    ['transparent-ancestor', '', 'opacity:0'],
    ['fully-clipped', 'top:80px', 'overflow:hidden;width:100px;height:30px'],
  ]) {
    await navigate(style, outerStyle);
    const out = resolve(output, name);
    await assert.rejects(captureComponent(client, recipe, 'fixture-red', out), /not visible|fully clipped/);
    assert.equal(existsSync(out), false); results.push({ name, pass: true, refused: true, published: false });
  }
  await navigate('');
  const aliases = structuredClone(recipe);
  aliases.components['fixture-red'].parts.action = '#component button';
  const aliasResult = await captureComponent(client, aliases, 'fixture-red', resolve(output, 'part-aliases'));
  assert.deepEqual(aliasResult.contract.parts, ['button', 'action']);
  assert.deepEqual(aliasResult.states.default.parts.action, aliasResult.states.default.parts.button);
  results.push({ name: 'part-aliases', pass: true, parts: Object.keys(aliasResult.states.default.parts),
    sameMeasurement: true });
  assert(!readdirSync(output).some(file => file.startsWith('.component-capture-')));
  const environment = await page.evaluate(() => ({ userAgent: navigator.userAgent, platform: navigator.platform, density: devicePixelRatio }));
  writeFileSync(resolve(output, 'results.json'), JSON.stringify({ purpose: 'synthetic local CDP regression; NOT original acceptance',
    environment, tests: results.length, passed: results.length, results }, null, 2) + '\n', { flag: 'wx' });
  return { output, tests: results.length, passed: results.length, results };
}
