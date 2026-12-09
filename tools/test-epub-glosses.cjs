// Run: node tools/test-epub-glosses.cjs
const assert = require('node:assert/strict');
const { readFileSync, writeFileSync, mkdtempSync, rmSync } = require('node:fs');
const { join } = require('node:path');
const { tmpdir } = require('node:os');
const { pathToFileURL } = require('node:url');
const { spawnSync } = require('node:child_process');

const sourceDir = join(__dirname, '../app/src/main/java/com/huangder/lumibooks/util/epub');
const source = readFileSync(join(sourceDir, 'EpubDocumentTransformer.kt'), 'utf8');
const css = source.match(/private const val READER_CSS = """([\s\S]*?)"""/)[1];
const alignment = readFileSync(join(sourceDir, 'EpubReaderAlignment.kt'), 'utf8')
  .match(/EPUB_READER_ALIGNMENT_SCRIPT = """([\s\S]*?)"""/)[1];
const readerScript = [...source.matchAll(/private const val (READER_SCRIPT_PART_\w+) = """([\s\S]*?)"""/g)]
  .map(([, name, script]) => script + (name === 'READER_SCRIPT_PART_1' ? alignment : '')).join('');

async function verify(direction) {
  const result = document.getElementById('result');
  try {
    const reader = window.LumiReader;
    const config = {
      flow: 'paginated', progression: direction, transition: 'none', lineHeight: 1.5,
      insets: { top: 15, right: 4, bottom: 15, left: 4 }
    };
    reader.configure(config);
    await new Promise(resolve => setTimeout(resolve, 300));
    const anchors = () => [...document.querySelectorAll('span.anchor')].map(element => {
      const range = document.createRange();
      range.selectNodeContents(element);
      return range.getBoundingClientRect();
    });
    const width = window.innerWidth;
    const pageOf = x => Math.floor(x / width);
    const firstTop = anchors()[0].top;
    let lineGap = anchors()[1].top - firstTop;
    for (const band of [4, 8, 12, 16, 20, 23, 20, 16, 12, 8, 4, 0]) {
      reader.configure({ ...config, glossBandPx: band, typographyPreview: true });
      const [first, second] = anchors();
      const nextGap = second.top - first.top;
      if (Math.abs(nextGap - (30 + band)) > 0.5 || Math.abs(nextGap - lineGap) > 4.5) {
        throw Error('Spacing skipped an intermediate layout: ' + lineGap + ' to ' + nextGap);
      }
      lineGap = nextGap;
    }
    reader.configure({ ...config, glossBandPx: 23 });
    const previousPageLeft = anchors()[0].left;
    if (new Set(anchors().map(rect => pageOf(rect.left))).size < 2) throw Error('Expected multiple columns');

    const style = { bandPx: 23, fontPx: 15, gapPx: 2 };
    function verifyGlossBounds() {
      const words = anchors();
      const glosses = [...document.querySelectorAll('#lumi-gloss-layer lumi-gloss')];
      if (glosses.length === 0) throw Error('Expected some glosses to fit');
      let nearBoundary = false;
      for (const gloss of glosses) {
        const rect = gloss.getBoundingClientRect();
        const owner = words.find(anchor => Math.abs(anchor.left - rect.left) < 1 &&
          Math.abs(anchor.bottom + 2 - rect.top) < 1);
        if (!owner) throw Error('Gloss has no matching word');
        const pageRight = (pageOf(owner.left) + 1) * width;
        if (rect.left > pageRight - 75) nearBoundary = true;
        if (rect.right > pageRight - 4 + 0.5) throw Error('Gloss extended past its page: ' + rect.right + ' > ' + (pageRight - 4));
        if (rect.bottom > window.innerHeight - 15 + 0.5) throw Error('Gloss extended into the footer');
      }
      if (!nearBoundary) throw Error('Expected a gloss near the right edge');
      return glosses.length;
    }
    reader.setGlosses({ anchor: 'A long explanation '.repeat(4) }, style);
    let checked = verifyGlossBounds();
    reader.goToPage(1);
    await new Promise(resolve => setTimeout(resolve, 150));
    if (Math.abs(anchors()[0].left - previousPageLeft) < 1) throw Error('Expected to turn to the next page');
    checked += verifyGlossBounds();
    reader.setGlosses({ anchor: 'A newly looked-up explanation '.repeat(4) }, style);
    checked += verifyGlossBounds();
    reader.setGlosses(null, null);
    if (document.getElementById('lumi-gloss-layer')) throw Error('Gloss layer remained after clearing');
    result.textContent = JSON.stringify({ passed: true, glosses: checked });
  } catch (error) {
    result.textContent = JSON.stringify({ passed: false, error: error.message });
  }
}

async function verifyMatching() {
  const result = document.getElementById('result');
  try {
    const reader = window.LumiReader;
    reader.configure({ flow: 'paginated', lineHeight: 1.5, glossBandPx: 23 });
    await new Promise(resolve => setTimeout(resolve, 300));
    const forms = { first: 'first gloss', second: 'second gloss', fourth: 'fourth gloss',
      sunlight: 'sunlight gloss', i: '我自己', know: 'know gloss' };
    const glosses = () => [...document.querySelectorAll('#lumi-gloss-layer lumi-gloss')]
      .map(element => element.textContent);
    const style = { bandPx: 23, fontPx: 15, gapPx: 2 };
    reader.setGlosses(forms, style);
    for (const word of ['first', 'second', 'fourth', 'sunlight', 'know']) {
      if (!glosses().includes(forms[word])) throw Error('Missing gloss for ' + word);
    }
    const narrow = [...document.querySelectorAll('#lumi-gloss-layer lumi-gloss')]
      .find(element => element.textContent === '我');
    if (!narrow) throw Error('Missing gloss for the narrow word I');
    if (narrow.getBoundingClientRect().right > document.getElementById('next-word').getBoundingClientRect().left) {
      throw Error('Narrow gloss overlaps the next word');
    }
    reader.setGlosses({ ...forms, first: 'updated gloss', gloss: 'overlay text' }, style);
    if (!glosses().includes('updated gloss')) throw Error('Missing updated gloss for the first word');
    if (glosses().includes('overlay text')) throw Error('Glossed text from the previous overlay');
    result.textContent = JSON.stringify({ passed: true, glosses: glosses().length });
  } catch (error) {
    result.textContent = JSON.stringify({ passed: false, error: error.message });
  }
}

const dir = mkdtempSync(join(tmpdir(), 'lumi-epub-glosses-'));
try {
  const lines = '<span class="anchor">anchor</span> <br>'.repeat(80);
  const browser = process.env.EPUB_PROBE_BROWSER || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
  const cases = ['ltr', 'rtl'].map(direction => ({ name: direction, direction, html: `<p>${lines}</p>`,
    script: `(${verify.toString()})(${JSON.stringify(direction)})` }));
  cases.push({ name: 'matching', direction: 'ltr',
    html: '<p>First</p><p>second<br>fourth</p><p>sun<em>light</em> constructor</p><p>I <span id="next-word">know</span>.</p>',
    script: `(${verifyMatching.toString()})()` });
  for (const { name, direction, html, script } of cases) {
    const file = join(dir, `glosses-${name}.html`);
    writeFileSync(file, `<!doctype html><meta charset="utf-8"><style>${css}
      body { direction: ${direction}; }
      p { margin: 0; font: 20px sans-serif; text-align: ${name === 'matching' ? 'left' : 'right'}; }</style>
      <body data-lumi-layout="reflowable">${html}<pre hidden id="result"></pre>
      <script>${readerScript}</script><script>${script}</script></body>`);
    const result = spawnSync(browser, [
      '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--user-data-dir=' + join(dir, 'profile'), '--window-size=480,700',
      '--virtual-time-budget=3000', '--dump-dom', pathToFileURL(file).href
    ], { windowsHide: true, encoding: 'utf8', timeout: 30000, maxBuffer: 8 * 1024 * 1024 });
    if (result.error) throw result.error;
    assert.equal(result.status, 0, result.stderr);
    const match = result.stdout.match(/<pre[^>]*id="result"[^>]*>([^<]+)<\/pre>/);
    assert.ok(match, 'Missing browser report');
    const report = JSON.parse(match[1].replaceAll('&gt;', '>').replaceAll('&quot;', '"'));
    assert.ok(report.passed, `${name}: ${report.error}`);
    console.log(`PASS: ${name} (${report.glosses} EPUB glosses checked).`);
  }
} finally {
  rmSync(dir, { recursive: true, force: true, maxRetries: 5, retryDelay: 100 });
}
