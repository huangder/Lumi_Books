// Exercise the shipped WebView script. Count DOM operations instead of timing a virtual clock.
const assert = require('node:assert/strict');
const { readFileSync, writeFileSync, mkdtempSync, rmSync } = require('node:fs');
const { join } = require('node:path');
const { tmpdir } = require('node:os');
const { pathToFileURL } = require('node:url');
const { spawnSync } = require('node:child_process');
const dir = join(__dirname, '../app/src/main/java/com/huangder/lumibooks/util/epub');
const source = readFileSync(join(dir, 'EpubDocumentTransformer.kt'), 'utf8');
const css = source.match(/private const val READER_CSS = """([\s\S]*?)"""/)[1];
const alignment = readFileSync(join(dir, 'EpubReaderAlignment.kt'), 'utf8')
  .match(/EPUB_READER_ALIGNMENT_SCRIPT = """([\s\S]*?)"""/)[1];
const [first, ...rest] = [...source.matchAll(/private const val READER_SCRIPT_PART_\w+ = """([\s\S]*?)"""/g)]
  .map(match => match[1]);
const script = [first, alignment, ...rest].join('');

async function probe() {
  const result = document.getElementById('result');
  try {
    const reader = window.LumiReader;
    const chapter = document.querySelector('main');
    const marks = [];
    let offset = 0;
    for (let i = 0; i < 100; i++) {
      const p = document.createElement('p');
      const prefix = '章节🌱' + i + ' ';
      const exact = 'reading example';
      p.textContent = prefix + exact + ' 这是仿生阅读测试段落。A longer line with more words to paginate.';
      chapter.appendChild(p);
      const start = offset + prefix.length;
      marks.push({ start: { textPosition: start }, end: { textPosition: start + exact.length },
        exact, generatedByRule: true, type: 'underline', color: '#008800',
        ruleStyle: { highlightMode: 0, underlineMode: 1, fontWeight: 700, textColor: '#008800' } });
      offset += p.textContent.length;
    }
    const original = chapter.textContent;
    reader.configure({ flow: 'paginated', transition: 'none', bionicReading: true,
      insets: { left: 0, right: 0, top: 0, bottom: 0 } });
    await new Promise(resolve => setTimeout(resolve, 350));
    let walks = 0, measurements = 0;
    const walker = document.createTreeWalker.bind(document);
    document.createTreeWalker = (root, ...args) => {
      if (root === document.body) walks++;
      return walker(root, ...args);
    };
    const measure = Range.prototype.getClientRects;
    Range.prototype.getClientRects = function () { measurements++; return measure.call(this); };
    reader.setHighlights(marks);
    const styleWalks = walks;
    const pageCount = reader.currentPosition().pageCount;
    const nodes = chapter.querySelectorAll('[data-lumi-bionic]').length;
    const complete = [...chapter.children].every(p =>
      [...p.querySelectorAll('[data-lumi-rule-style]')].map(s => s.textContent).join('') === marks[0].exact);
    const blocks = document.querySelectorAll('#lumi-highlight-layer .lumi-highlight-block').length;
    const lines = document.querySelectorAll('#lumi-underline-layer svg').length;
    walks = measurements = 0;
    const positions = [];
    for (let page = pageCount - 4; page < pageCount; page++) {
      reader.goToPage(page);
      const { locator, pageIndex } = reader.currentPosition();
      if (pageIndex !== page || !locator.exact || !original.startsWith(locator.exact, locator.textPosition))
        throw Error('Incorrect page locator on page ' + page);
      positions.push(locator.textPosition);
    }
    const turnMeasurements = measurements;
    walks = 0;
    reader.setHighlights(marks, { highlightHeight: 2 });
    const repaintWalks = walks;
    reader.setHighlights([]);
    // Split two overlapping rules inside a single bionic fragment. The later
    // weight should win only where it applies, and clearing must restore text.
    const fragment = [...chapter.querySelectorAll('[data-lumi-bionic]')]
      .find(el => el.firstChild?.nodeType === Node.TEXT_NODE && el.firstChild.length >= 3);
    const text = fragment.firstChild;
    const before = document.createRange();
    before.setStart(chapter, 0);
    before.setEnd(text, 0);
    const base = before.toString().length;
    const rule = (start, fontWeight) => ({ ...marks[0],
      start: { textPosition: base + start }, end: { textPosition: base + start + 2 },
      exact: original.slice(base + start, base + start + 2), ruleStyle: { fontWeight } });
    reader.setHighlights([rule(0, 600), rule(1, 800)]);
    const inner = fragment.querySelector('[data-lumi-rule-style] [data-lumi-rule-style]');
    const overlap = inner?.textContent === original[base + 1] &&
      inner.style.fontWeight === '800' && inner.parentElement.style.fontWeight === '600' &&
      chapter.textContent === original;
    reader.setHighlights([]);
    const cleared = !chapter.querySelector('[data-lumi-rule-style]') &&
      !document.querySelector('#lumi-underline-layer svg') && original === chapter.textContent;
    result.textContent = JSON.stringify({ nodes, pageCount, styleWalks, turnMeasurements, repaintWalks,
      positions, complete, blocks, lines, overlap, cleared });
  } catch (error) { result.textContent = JSON.stringify({ error: error.message }); }
}

const work = mkdtempSync(join(tmpdir(), 'lumi-bionic-'));
try {
  const file = join(work, 'reader.html');
  writeFileSync(file, `<!doctype html><meta charset="utf-8"><style>${css}
    p{font-size:22px;line-height:1.6;margin:0}</style><body data-lumi-layout="reflowable"><main></main><pre hidden id="result"></pre><script>${script}</script><script>(${probe.toString()})()</script></body>`);
  const run = spawnSync(process.env.EPUB_PROBE_BROWSER || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
    ['--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--user-data-dir=' + join(work, 'profile'), '--window-size=480,700', '--virtual-time-budget=5000',
      '--dump-dom', pathToFileURL(file).href], { windowsHide: true, encoding: 'utf8', timeout: 30000, maxBuffer: 8388608 });
  if (run.error) throw run.error;
  assert.equal(run.status, 0, run.stderr);
  const report = JSON.parse(run.stdout.match(/<pre [^>]*id="result"[^>]*>([^<]+)<\/pre>/)[1]);
  console.log(report);
  assert.ok(!report.error, report.error);
  assert.ok(report.nodes > 1000 && report.pageCount > 8);
  assert.ok(report.complete && report.cleared && report.blocks >= 100 && report.lines >= 100);
  assert.equal(report.overlap, true);
  assert.ok(report.positions.every((pos, i, all) => pos > (all[i - 1] || 0)));
  assert.ok(report.styleWalks < 20 && report.repaintWalks < 5);
  assert.ok(report.turnMeasurements < 100);
} finally {
  rmSync(work, { recursive: true, force: true, maxRetries: 5, retryDelay: 100 });
}
