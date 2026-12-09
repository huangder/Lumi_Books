// Run with: node --test app/src/test/js/auto-reading-scroll.test.cjs
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const { test } = require('node:test');

function reader() {
  const source = readFileSync(resolve(__dirname, '../../main/java/com/huangder/lumibooks/util/epub/EpubDocumentTransformer.kt'), 'utf8');
  const start = source.indexOf('  var autoReadingTouchDown = false;');
  const end = source.indexOf('  function pageFromLocator(', start);
  const scrollStart = source.indexOf('  function scrollPageIndex(');
  const scrollEnd = source.indexOf("  document.addEventListener('load'", scrollStart);
  assert.ok(start >= 0 && end > start);
  assert.ok(scrollStart > end && scrollEnd > scrollStart);
  let now = 1000, frame, selected = false;
  const events = {};
  const reports = [];
  const timers = new Map();
  let nextTimer = 0;
  const state = { flow: 'scrolled', fixed: false, ready: true, autoScrollSpeed: 0, page: 0 };
  const window = { scrollY: 100, getSelection: () => ({ isCollapsed: !selected }),
    addEventListener: (name, callback) => { events[name] = callback; },
    scrollBy: (_, y) => { window.scrollY += y; events.scroll(); } };
  const context = { state, window, Date: { now: () => now }, scrollNotifyTimer: 0, pageNotifySerial: 0,
    ttsManualScrollPending: false, scheduleTtsScrollSettled: () => {}, applyScrollability: () => {},
    setTimeout: (callback, delay) => { timers.set(++nextTimer, [now + delay, callback]); return nextTimer; },
    clearTimeout: id => timers.delete(id),
    document: { addEventListener: (name, callback) => { events[name] = callback; }, getElementById: () => null },
    requestAnimationFrame: callback => { frame = callback; return 1; },
    cancelAnimationFrame: () => { frame = null; },
    scrollMetrics: () => ({ nonScrollable: false, scrollY: window.scrollY, maxScrollY: 10000,
      clientHeight: 200, pageCount: 51 }),
    currentPagePayload: () => ({ pageIndex: state.page, locator: { scrollY: window.scrollY } }),
    post: (name, payload) => { if (name === 'page') reports.push(payload); } };
  vm.createContext(context);
  vm.runInContext(source.slice(start, end), context);
  vm.runInContext(source.slice(scrollStart, scrollEnd), context);
  return { state, window, reports, speed: value => context.setAutoScrollSpeed(value),
    touch: () => events.touchstart({}), release: () => events.touchend({ touches: [] }),
    select: value => { selected = value; },
    tick: time => {
      now = time;
      const callback = frame;
      frame = null;
      if (callback) callback(time);
      for (const [id, [due, run]] of timers) {
        if (time >= due) { timers.delete(id); run(); }
      }
    } };
}

test('touch and fling yield then resume at the original speed without a position jump', () => {
  const r = reader();
  r.speed(32); r.tick(1000); r.tick(1100);
  assert.ok(r.window.scrollY > 100);
  r.touch(); r.tick(1200);
  r.window.scrollY = 50; r.release(); r.tick(1300);
  r.window.scrollY = 40; r.tick(1400);
  r.tick(2000); assert.equal(r.window.scrollY, 40);
  r.tick(2100); assert.equal(r.window.scrollY, 40);
  r.tick(2200); assert.ok(r.window.scrollY > 40);
  assert.equal(r.state.autoScrollSpeed, 32);
});

test('explicit pause remains stopped after touch and waiting', () => {
  const r = reader();
  r.speed(32); r.tick(1000); r.speed(0);
  r.touch(); r.release(); r.tick(5000); r.tick(6000);
  assert.equal(r.state.autoScrollSpeed, 0);
  assert.equal(r.window.scrollY, 100);
});

test('selection suspends motion and clearing it resumes without catching up', () => {
  const r = reader();
  r.speed(32); r.tick(1000); r.select(true); r.tick(2000);
  assert.equal(r.window.scrollY, 100);
  r.select(false); r.tick(3000); assert.equal(r.window.scrollY, 100);
  r.tick(3100); assert.ok(r.window.scrollY > 100);
});

test('uninterrupted auto reading reports progress and stopping flushes the live viewport', () => {
  const r = reader();
  r.speed(1000);
  for (let time = 1000; time <= 1510; time += 10) r.tick(time);
  assert.equal(r.reports.length, 1);
  assert.ok(r.reports[0].locator.scrollY < r.window.scrollY);
  const position = r.speed(0);
  assert.equal(position.locator.scrollY, r.window.scrollY);
  assert.equal(position.pageIndex, 3);
  assert.equal(r.reports.length, 2);
  r.tick(2200);
  assert.equal(r.reports.length, 2);
});
