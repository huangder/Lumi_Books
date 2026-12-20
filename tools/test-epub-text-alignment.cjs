// Real Chromium CSS-cascade regression for publisher layout; no Android device/APKs.
// Run: node tools/test-epub-text-alignment.cjs
// Set EPUB_PROBE_BROWSER to use a different Chromium executable.
const assert = require('node:assert/strict');
const { readFileSync, writeFileSync, mkdtempSync, rmSync } = require('node:fs');
const { join, resolve, dirname, basename } = require('node:path');
const { tmpdir } = require('node:os');
const { pathToFileURL } = require('node:url');
const { spawnSync } = require('node:child_process');

const source = readFileSync(join(__dirname,
  '../app/src/main/java/com/huangder/lumibooks/util/epub/EpubDocumentTransformer.kt'), 'utf8');
const alignmentSource = readFileSync(join(__dirname,
  '../app/src/main/java/com/huangder/lumibooks/util/epub/EpubReaderAlignment.kt'), 'utf8');
const alignmentScript = alignmentSource.match(/EPUB_READER_ALIGNMENT_SCRIPT = """([\s\S]*?)"""/)[1];
const scriptParts = [...source.matchAll(/private const val (READER_SCRIPT_PART_\w+) = """([\s\S]*?)"""/g)];
const readerScript = scriptParts
  .map(([, name, script]) => script + (name === 'READER_SCRIPT_PART_1' ? alignmentScript : '')).join('');
const readerCss = source.match(/private const val READER_CSS = """([\s\S]*?)"""/)[1];

async function verifyAlignment() {
  let checks = 0;
  const equal = (actual, expected, label) => {
    if (actual !== expected) throw Error(label + ': expected ' + expected + ', got ' + actual);
    checks++;
  };
  const fixtures = [...document.querySelectorAll('[data-alignment-fixture]')];
  const baseline = fixtures.map(element => getComputedStyle(element).textAlign);
  const configure = (flow, options) => window.LumiReader.configure({ flow, ...options });
  const original = label => fixtures.forEach((element, index) => {
    equal(getComputedStyle(element).textAlign, baseline[index], label + ' / ' + element.id);
  });
  const typography = {
    fontFamily: 'monospace', textColor: '#123456', bodyFontWeight: 600, letterSpacingDp: 1.25,
    lineHeight: 2, paragraphSpacingDp: 12, firstLineIndent: 1.5,
  };
  const typographyIntact = label => {
    const style = getComputedStyle(document.getElementById('class-heading'));
    equal(style.fontFamily.replace(/["']/g, ''), 'monospace', label + ' font');
    equal(style.color, 'rgb(18, 52, 86)', label + ' color');
    equal(style.fontWeight, '700', label + ' publisher heading weight');
    equal(parseFloat(style.webkitTextStrokeWidth) > 0, true, label + ' reader weight outline');
    equal(style.letterSpacing, '1.25px', label + ' spacing');
    equal(style.lineHeight, (parseFloat(style.fontSize) * 2) + 'px', label + ' line height');
    const paragraph = getComputedStyle(document.getElementById('body-paragraph'));
    equal(paragraph.marginBlockStart, '0px', label + ' paragraph start');
    equal(paragraph.marginBlockEnd, '12px', label + ' paragraph end');
    equal(paragraph.textIndent, (parseFloat(paragraph.fontSize) * 1.5) + 'px', label + ' indent');
  };
  const paragraph = document.getElementById('body-paragraph');
  const spacingProperties = ['lineHeight', 'letterSpacing', 'marginBlockStart', 'marginBlockEnd', 'textIndent'];
  const originalSpacing = spacingProperties.map(property => getComputedStyle(paragraph)[property]);
  const spacingRestored = label => spacingProperties.forEach((property, index) => {
    equal(getComputedStyle(paragraph)[property], originalSpacing[index], label + ' / ' + property);
  });
  try {
    equal(getComputedStyle(document.getElementById('class-heading')).textAlign, 'center',
      'Publisher stylesheet fixture starts centered');
    for (const flow of ['paginated', 'scrolled']) {
      configure(flow, { textAlignment: 'natural' });
      original(flow + ' default');
      spacingRestored(flow + ' default spacing');
      equal(document.getElementById('lumi-reader-overrides'), null, flow + ' no default override');
      configure(flow, { textAlignment: 'natural', ...typography });
      original(flow + ' custom typography');
      typographyIntact(flow);
      // Explicit user choices still work; returning to natural restores every
      // publisher source, including inherited alignment and styled p/div titles.
      for (const textAlignment of ['left', 'center', 'right', 'justify']) {
        configure(flow, { textAlignment, ...typography });
        equal(getComputedStyle(document.getElementById('body-paragraph')).textAlign,
          textAlignment, flow + ' explicit ' + textAlignment);
        configure(flow, { textAlignment: 'natural', ...typography });
        original(flow + ' restore from ' + textAlignment);
        typographyIntact(flow + ' restore');
        configure(flow, { textAlignment });
        configure(flow, { textAlignment: 'natural' });
        original(flow + ' remove override from ' + textAlignment);
        spacingRestored(flow + ' restore publisher spacing');
        equal(document.getElementById('lumi-reader-overrides'), null, flow + ' override removed');
      }
      for (const textAlignment of [undefined, 'invalid']) {
        configure(flow, { textAlignment: 'left' });
        configure(flow, { textAlignment });
        original(flow + ' unspecified or invalid alignment');
      }
      const first = document.getElementById('spaced-first');
      const second = document.getElementById('spaced-next');
      const last = document.getElementById('spaced-last');
      const fixture = document.getElementById('spacing-check');
      const originalText = fixture.textContent;
      const publisherGap = getComputedStyle(first).marginBottom;
      for (const gap of [0, 9, 2, 0]) {
        configure(flow, { paragraphSpacingDp: gap });
        const label = flow + ' override ' + gap;
        const distance = (a, b) => Math.round(b.getBoundingClientRect().top - a.getBoundingClientRect().bottom);
        equal(distance(first, second), gap, label + ' nested paragraph actual gap');
        equal(distance(second, last), gap, label + ' div actual gap');
        equal(getComputedStyle(first).paddingLeft, '9px', label + ' preserve horizontal padding');
        equal(getComputedStyle(first).marginRight, '6px', label + ' preserve horizontal margins');
        equal(getComputedStyle(first).lineHeight, '24px', label + ' retain line height');
        equal(last.offsetHeight, 72, label + ' consecutive hard breaks');
        equal(fixture.querySelector('pre').offsetHeight, 72, label + ' preserve pre');
        equal(getComputedStyle(document.getElementById('picture')).marginBottom, '13px', label + ' picture');
        equal(document.getElementById('poster').offsetHeight, 28, label + ' preserve artwork');
        equal(fixture.textContent, originalText, label + ' preserve nodes');
      }
      configure(flow, {});
      equal(getComputedStyle(first).marginBottom, publisherGap, flow + ' restore important physical margin');
      equal(getComputedStyle(second).paddingTop, '7px', flow + ' restore div padding');
      equal(document.getElementById('spacer').offsetHeight, 31, flow + ' restore blank paragraph');
      equal(last.offsetHeight, 96, flow + ' restore line breaks');
      configure(flow, { lineHeight: 1.8, paragraphSpacingDp: 0, firstLineIndent: 0 });
      const zero = getComputedStyle(paragraph);
      equal(zero.lineHeight, (parseFloat(zero.fontSize) * 1.8) + 'px', flow + ' spacing without other overrides');
      equal(zero.marginBlockEnd, '0px', flow + ' zero paragraph spacing');
      equal(zero.textIndent, '0px', flow + ' zero indent');
      for (const gap of [2, 8, 24]) {
        configure(flow, { paragraphSpacingDp: gap });
        equal(getComputedStyle(paragraph).marginBlockEnd, gap + 'px', flow + ' paragraph spacing ' + gap);
      }
      configure(flow, { lineHeight: 8, paragraphSpacingDp: 80, firstLineIndent: 8 });
      const clamped = getComputedStyle(paragraph);
      equal(clamped.lineHeight, (parseFloat(clamped.fontSize) * 2.5) + 'px', flow + ' clamp line height');
      equal(clamped.marginBlockEnd, '30px', flow + ' clamp paragraph spacing');
      equal(clamped.textIndent, (parseFloat(clamped.fontSize) * 4) + 'px', flow + ' clamp indent');
      configure(flow, {});
      spacingRestored(flow + ' reset spacing');
      equal(document.getElementById('lumi-reader-overrides'), null, flow + ' spacing override removed');
    }
    for (const element of fixtures) element.remove();
    const copy = document.getElementById('bottom-alignment-copy');
    copy.hidden = false;
    const originalText = copy.textContent;
    const reader = window.LumiReader;
    const viewport = { width: 420, height: 605 };
    const margins = { top: 22, bottom: 43, left: 24, right: 24 };
    const applyBottomAlignment = (enabled, flow = 'paginated', insets = margins) => {
      configure(flow, { viewport, insets, pageBottomAligned: enabled, transition: 'none' });
    };
    const pageGeometry = page => {
      reader.goToPage(page);
      const range = document.createRange();
      const visible = [];
      const walker = document.createTreeWalker(copy, NodeFilter.SHOW_TEXT);
      let node;
      while ((node = walker.nextNode())) {
        range.selectNodeContents(node);
        visible.push(...[...range.getClientRects()].filter(rect => rect.left >= 0 && rect.right <= viewport.width && rect.width));
      }
      return { top: Math.min(...visible.map(rect => rect.top)), bottom: Math.max(...visible.map(rect => rect.bottom)) };
    };
    const pageContents = count => Array.from({ length: count }, (_, index) => reader.pageText(index).text.trim());
    applyBottomAlignment(false);
    for (let attempt = 0; attempt < 40 && document.body.style.visibility !== 'visible'; attempt++) {
      await new Promise(resolve => setTimeout(resolve, 25));
    }
    const count = reader.currentPosition().pageCount;
    if (count < 3) throw Error('Bottom alignment fixture requires at least three pages');
    const baseText = pageContents(count);
    const firstPage = pageGeometry(0);
    const chapterEnd = pageGeometry(count - 1);
    pageGeometry(1);
    const anchor = reader.currentLocator();
    applyBottomAlignment(true);
    equal(reader.currentPosition().pageIndex, 1, 'Toggle keeps the current page');
    equal(reader.pageText(1).text.includes(anchor.exact), true, 'Toggle retains the original reading text');
    equal(reader.currentPosition().pageCount, count, 'Alignment preserves the page count');
    equal(JSON.stringify(pageContents(count)), JSON.stringify(baseText), 'Alignment preserves page breaks');
    const alignedPage = pageGeometry(0);
    const target = viewport.height - parseFloat(document.body.style.getPropertyValue('--lumi-inset-bottom'));
    equal(Math.abs(alignedPage.bottom - target) < 1, true, 'Last line reaches the bottom inset');
    equal(alignedPage.bottom - firstPage.bottom > 4, true, 'Extra space moves the last line down');
    equal(alignedPage.top, firstPage.top, 'First line stays at its original position');
    equal(pageGeometry(count - 1).bottom, chapterEnd.bottom, 'Chapter end keeps its natural height');
    const preview = { viewport, insets: margins, pageBottomAligned: true, transition: 'none', lineHeight: 1.7 };
    configure('paginated', { ...preview, typographyPreview: true });
    equal(copy.querySelector('[data-lumi-page-bottom-spacing]'), null, 'Dragging skips per-line shifts');
    const previewPages = reader.currentPosition().pageCount;
    configure('paginated', preview);
    equal(reader.currentPosition().pageCount, previewPages, 'Commit preserves preview pagination');
    equal(Math.abs(pageGeometry(0).bottom - target) < 1, true, 'Commit aligns even at the same line height');
    applyBottomAlignment(true);
    applyBottomAlignment(true, 'paginated', { ...margins, bottom: margins.bottom + 6 });
    equal(Math.abs(pageGeometry(0).bottom - (target - 6)) < 1, true, 'Alignment follows live bottom margin');
    applyBottomAlignment(false);
    equal(pageGeometry(0).bottom, firstPage.bottom, 'Disabling restores publisher spacing');
    equal(copy.querySelector('[data-lumi-page-bottom-spacing]'), null, 'Disabling removes the inline shifts');
    applyBottomAlignment(true);
    applyBottomAlignment(true, 'scrolled');
    equal(copy.querySelector('[data-lumi-page-bottom-spacing]'), null, 'Scrolling uses publisher spacing');
    applyBottomAlignment(true);
    equal(Math.abs(pageGeometry(0).bottom - target) < 1, true, 'Returning to page turns restores alignment');
    equal(copy.textContent, originalText, 'Toggles preserve all publisher text');
    applyBottomAlignment(false);
    const lines = n => Array(n).fill('正文').join('<br>');
    copy.style.lineHeight = '30px';
    copy.innerHTML = '<img style="display:block;width:42px;height:42px" ' +
      'src="data:image/gif;base64,R0lGODlhAQABAAD/ACwAAAAAAQABAAACADs=">' +
      '<p style="margin:0">' + lines(14) + '</p><p style="margin:0">' + lines(10) + '</p>';
    await copy.firstElementChild.decode();
    applyBottomAlignment(false);
    const tail = copy.lastElementChild;
    equal(getComputedStyle(tail).orphans, '1', 'Allow a single line before a page break');
    equal(getComputedStyle(tail).widows, '1', 'Allow a single line after a page break');
    equal(target - pageGeometry(0).bottom < 30, true, 'Natural pagination fills available lines');
    applyBottomAlignment(false, 'scrolled');
    tail.style.orphans = '4';
    applyBottomAlignment(false);
    equal(target - pageGeometry(0).bottom > 60, true, 'Publisher break rule leaves over two lines');
    const breaks = pageContents(2);
    applyBottomAlignment(true);
    equal(Math.abs(pageGeometry(0).bottom - target) < 1, true, 'Align prose below a chapter ornament');
    equal(JSON.stringify(pageContents(2)), JSON.stringify(breaks), 'Keep authored page breaks');
    applyBottomAlignment(false);
    copy.insertBefore(copy.firstElementChild, tail);
    applyBottomAlignment(true);
    equal(copy.querySelector('[data-lumi-page-bottom-spacing]'), null, 'Do not move text through an illustration');
    applyBottomAlignment(false, 'scrolled');
    const divider = document.createElement('div');
    const image = copy.querySelector('img');
    divider.append(image);
    copy.insertBefore(divider, tail);
    applyBottomAlignment(true);
    equal(Math.abs(image.getBoundingClientRect().bottom - target) < 1, true, 'Align a trailing divider');
    applyBottomAlignment(false);
    equal(image.style.translate, '', 'Restore the original divider position');
    applyBottomAlignment(false, 'scrolled');
    copy.firstElementChild.innerHTML = lines(8);
    applyBottomAlignment(true);
    equal(Math.abs(pageGeometry(0).bottom - target) < 1, true, 'Align text below a standalone divider');
    equal(parseFloat(image.style.translate.split(' ')[1]) > 0, true, 'Divider follows the surrounding lines');
    applyBottomAlignment(false, 'scrolled');
    const paragraphs = Array.from({ length: 12 }, (_, i) =>
      '<p style="margin:0 0 12px">' + ('段' + i + '正文').repeat(12) + '</p>').join('');
    copy.innerHTML = '<blockquote style="margin:1em 40px;overflow:hidden">' + paragraphs + '</blockquote>';
    const longQuote = copy.firstElementChild;
    const compact = text => text.replace(/\s/g, '');
    const expected = compact(longQuote.textContent);
    for (const enabled of [false, true]) {
      applyBottomAlignment(enabled);
      const pages = reader.currentPosition().pageCount;
      equal(pages >= 3, true, 'Long hidden-overflow quote fragments across pages');
      for (let i = 0; i < pages; i++) {
        const bounds = pageGeometry(i);
        equal(bounds.top >= margins.top - 1 && bounds.bottom <= target + 1, true,
          'Quote stays inside content area on page ' + i + ', alignment=' + enabled);
      }
      equal(compact(pageContents(pages).join('')), expected, 'Every quote character appears exactly once');
    }
    applyBottomAlignment(false, 'scrolled');
    equal(getComputedStyle(longQuote).overflow, 'hidden', 'Restore long quotation in scroll mode');
    for (const overflow of ['hidden', 'clip']) {
      applyBottomAlignment(false, 'scrolled');
      copy.innerHTML = '<p style="margin:0">' + lines(12) + '</p>' +
        '<blockquote style="margin:0 32px;overflow:' + overflow + ';font-family:serif">' +
        '<p style="margin:0;text-indent:2em">' + lines(5) + '</p></blockquote>' +
        '<p style="margin:0">' + lines(10) + '</p>';
      applyBottomAlignment(false);
      const before = pageContents(2);
      applyBottomAlignment(true);
      const last = pageGeometry(0).bottom;
      const box = copy.querySelector('blockquote').getClientRects()[0];
      equal(last <= box.bottom + 0.5, true, 'Last line stays inside overflow:' + overflow + ' quotation');
      equal(JSON.stringify(pageContents(2)), JSON.stringify(before), 'Quotation keeps its page breaks');
      applyBottomAlignment(false, 'scrolled');
      // A fresh publisher block, before the reader takes its style snapshot.
      const quote = document.createElement('blockquote');
      quote.style.cssText = 'margin:0 32px;overflow:' + overflow + ';font-family:serif;max-height:134px';
      quote.innerHTML = copy.querySelector('blockquote').innerHTML;
      copy.querySelector('blockquote').replaceWith(quote);
      for (const enabled of [false, true]) {
        applyBottomAlignment(enabled);
        equal(pageGeometry(0).bottom <= quote.getClientRects()[0].bottom + 0.5, true,
          'Constrained quotation fits its final line, alignment=' + enabled);
        equal(JSON.stringify(pageContents(2)), JSON.stringify(before), 'No missing text across the page turn');
      }
      applyBottomAlignment(false, 'scrolled');
      equal(getComputedStyle(quote).maxHeight, '134px', 'Restore publisher height outside pagination');
    }
    document.getElementById('alignment-result').textContent = JSON.stringify({ passed: true, checks });
  } catch (error) {
    document.getElementById('alignment-result').textContent = JSON.stringify({ passed: false, checks, error: error.message });
  }
}

const directory = mkdtempSync(join(tmpdir(), 'lumi-epub-alignment-'));
try {
  writeFileSync(join(directory, 'publisher.css'),
    '.chapter-title, .centered { text-align: center; } .signature { text-align: right; }');
  const fixture = join(directory, 'alignment.html');
  writeFileSync(fixture, `<!doctype html><html><head><meta charset="utf-8">
    <link rel="stylesheet" href="publisher.css">
    <style>body { text-align: justify; } .left-copy { text-align: left; }
      #body-paragraph { line-height: 1.4; letter-spacing: 0.5px; margin-block: 7px 9px; text-indent: 0.75em; }</style>
    <style>${readerCss}</style></head><body data-lumi-layout="reflowable">
    <h1 id="class-heading" class="chapter-title" data-alignment-fixture>居中的章标题</h1>
    <h2 id="inline-heading" style="text-align:center" data-alignment-fixture>内联居中标题</h2>
    <p id="paragraph-heading" class="chapter-title" data-alignment-fixture>段落形式的标题</p>
    <div id="division-heading" class="chapter-title" data-alignment-fixture>容器形式的标题</div>
    <section class="centered"><h3 id="inherited-heading" data-alignment-fixture>继承居中的标题</h3>
      <p id="inherited-paragraph" data-alignment-fixture><span>继承居中的副标题</span></p></section>
    <h4 id="legacy-heading" align="center" data-alignment-fixture>旧式居中标题</h4>
    <h5 id="important-heading" style="text-align:center!important" data-alignment-fixture>重要样式标题</h5>
    <p id="signature" class="signature" data-alignment-fixture>右对齐署名</p>
    <p id="left-paragraph" class="left-copy" data-alignment-fixture>左对齐正文</p>
    <p id="body-paragraph" data-alignment-fixture>继承原书两端对齐的正文。</p>
    <section data-alignment-fixture id="spacing-check" style="font:16px/24px sans-serif;text-align:left">
      <div style="margin-block:25px;padding-block:8px"><p id="spaced-first"
        style="margin:19px 6px 23px!important;padding:14px 9px!important">第一段</p></div>
      <p id="spacer" style="height:31px!important"><span>&nbsp;　&#x200b;</span><br></p>
      <div id="spaced-next" style="margin-block:20px!important;padding-block:7px">第二段</div>
      <div id="spaced-last">第三段<br>第四行<br> <br>第五行</div>
      <p id="picture" style="margin-block:13px"><img width="22" height="23" alt="图"></p>
      <div id="poster" style="height:28px;background-image:url(data:image/gif;base64,R0lGODlhAQABAAAAACw=)"></div>
      <pre><span>保留</span><br><br><span>空行</span></pre>
    </section>
    <section id="bottom-alignment-copy" hidden style="font:18px/31px monospace;text-align:left">
      <p>${'The same line of words continues across the chapter. '.repeat(42)}
        <em>${'Italic text remains in the same place on the page. '.repeat(10)}</em>
        ${'The last paragraph has a few lines left. '.repeat(18)}</p>
    </section>
    <pre id="alignment-result" hidden></pre>
    <script>${readerScript}</script><script>(${verifyAlignment.toString()})()</script>
    </body></html>`);
  const result = spawnSync(process.env.EPUB_PROBE_BROWSER ||
    'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', [
      '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--user-data-dir=' + join(directory, 'profile'), '--virtual-time-budget=3000', '--dump-dom', pathToFileURL(fixture).href,
    ], { windowsHide: true, encoding: 'utf8', timeout: 30000, maxBuffer: 8 * 1024 * 1024 });
  if (result.error) throw result.error;
  assert.equal(result.status, 0, result.stderr);
  const match = result.stdout.match(/<pre id="alignment-result"[^>]*>([^<]+)<\/pre>/);
  assert.ok(match, 'Browser did not produce an alignment result');
  const report = JSON.parse(match[1]);
  assert.ok(report.passed, report.error);
  console.log('PASS:', report.checks, 'real-browser publisher alignment checks (paginated and scrolled).');
} finally {
  // Only remove the uniquely created test directory directly inside temp.
  const absolute = resolve(directory);
  assert.equal(dirname(absolute), resolve(tmpdir()));
  assert.ok(basename(absolute).startsWith('lumi-epub-alignment-'));
  rmSync(absolute, { recursive: true, force: true, maxRetries: 5, retryDelay: 100 });
}
