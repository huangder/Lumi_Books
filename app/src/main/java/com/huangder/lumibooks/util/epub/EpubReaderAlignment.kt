package com.huangder.lumibooks.util.epub

internal const val EPUB_READER_ALIGNMENT_SCRIPT = """
  var readerAlignmentMode = 'natural';
  var readerAlignmentOverrides = [];
  var readerLineSpacing = [];
  var readerShiftedOrnaments = [];
  var readerSpacingSplits = [];
  var readerProseSelector = 'p,div,section,article,aside,blockquote,li,dt,dd,figcaption,td,th';
  var readerHeadingSelector = 'h1,h2,h3,h4,h5,h6,[role="heading"],[epub\\:type~="title"],' +
    '[epub\\:type~="subtitle"],[epub\\:type~="bridgehead"],[type~="title"],[type~="subtitle"]';

  function readerProseBlocks() {
    var blocks = Array.from(document.body.querySelectorAll(readerProseSelector));
    blocks.push(document.body);
    return blocks.filter(function (block) {
      if (block.closest(readerHeadingSelector + ',pre,math,svg') ||
          block.querySelector(readerProseSelector + ',' + readerHeadingSelector + ',pre,math,svg')) return false;
      return block.textContent.trim().length > 0;
    });
  }

  // Identify prose once per document when the reader first takes over spacing.
  // Subsequent slider ticks change one CSS variable, without another chapter walk.
  var paragraphOverrides = null;
  function setReaderParagraphSpacing(enabled) {
    if (enabled === !!paragraphOverrides) return;
    if (!enabled) {
      paragraphOverrides.forEach(function (item) {
        if (item.value) item.node.style.setProperty(item.name, item.value, item.priority);
        else item.node.style.removeProperty(item.name);
      });
      paragraphOverrides = null;
      return;
    }
    var targets = [];
    var excluded = readerHeadingSelector + ',figure,figcaption,pre,table,svg,math,nav,[data-lumi-media-wrapper]';
    var media = 'img,svg,video,audio,picture,canvas,object,iframe,math,hr,input';
    function blank(node) { return !/[^\s\u200b\ufeff]/.test(node.textContent); }
    function adjacent(br, direction) {
      var node = br[direction];
      while (node && (node.nodeType === 8 || node.nodeType === 3 && blank(node))) node = node[direction];
      return node;
    }
    // Read styles before writing them. Preserve images, decorated separators and
    // hard line breaks inside a paragraph, including poetry and addresses.
    document.body.querySelectorAll('p,div,br').forEach(function (node) {
      if (node.closest(excluded)) return;
      if (node.localName === 'br') {
        var prev = adjacent(node, 'previousSibling');
        var next = adjacent(node, 'nextSibling');
        if (prev && prev.localName === 'br' ||
            prev && /^(p|div)$/.test(prev.localName) || next && /^(p|div)$/.test(next.localName)) {
          targets.push([node, 'blank']);
        }
        return;
      }
      var wrapper = node.localName === 'div' && node.firstElementChild &&
        node.firstElementChild === node.lastElementChild && node.firstElementChild.localName === 'p' &&
        Array.prototype.every.call(node.childNodes, function (child) { return child.nodeType !== 3 || blank(child); });
      if (!wrapper && node.querySelector(readerProseSelector + ',' + excluded)) return;
      var empty = blank(node);
      if (empty && node.querySelector(media)) return;
      var style = getComputedStyle(node);
      if (style.display !== 'block' || style.position === 'absolute' || style.position === 'fixed' ||
          style.cssFloat !== 'none' || style.whiteSpace.indexOf('pre') === 0) return;
      if (empty && (style.backgroundImage !== 'none' || parseFloat(style.borderBlockStartWidth) ||
          parseFloat(style.borderBlockEndWidth) || node.querySelector('[style*="background"]') ||
          getComputedStyle(node, '::before').content !== 'none' ||
          getComputedStyle(node, '::after').content !== 'none')) return;
      targets.push([node, empty ? 'blank' : wrapper ? 'wrapper' : 'paragraph']);
    });
    paragraphOverrides = [];
    targets.forEach(function (item) {
      var node = item[0], kind = item[1];
      function override(name, value) {
        paragraphOverrides.push({ node: node, name: name, value: node.style.getPropertyValue(name),
          priority: node.style.getPropertyPriority(name) });
        node.style.setProperty(name, value, 'important');
      }
      if (kind === 'blank') {
        override('display', 'none');
        return;
      }
      override('margin-block-start', '0px');
      override('margin-block-end', kind === 'paragraph' ? 'var(--lumi-paragraph-gap)' : '0px');
      override('padding-block-start', '0px');
      override('padding-block-end', '0px');
    });
  }

  function setReaderAlignment(mode) {
    readerAlignmentMode = mode || 'natural';
    readerAlignmentOverrides.forEach(function (item) {
      if (item.value) item.block.style.setProperty(item.name, item.value, item.priority);
      else item.block.style.removeProperty(item.name);
    });
    readerAlignmentOverrides = [];
    if (!mode || state.fixed) return;
    readerProseBlocks().forEach(function (block) {
      if (getComputedStyle(block).writingMode.indexOf('horizontal') !== 0) return;
      function override(name, value) {
        readerAlignmentOverrides.push({ block: block, name: name,
          value: block.style.getPropertyValue(name), priority: block.style.getPropertyPriority(name) });
        block.style.setProperty(name, value, 'important');
      }
      override('text-align', mode);
      override('text-align-last', mode === 'justify' ? 'start' : 'auto');
      if (mode === 'justify' && window.CSS && CSS.supports('text-justify', 'auto')) override('text-justify', 'auto');
    });
  }

  function removeReaderLineSpacing(spans) {
    spans.forEach(function (span) {
      var parent = span.parentNode;
      if (!parent) return;
      while (span.firstChild) parent.insertBefore(span.firstChild, span);
      parent.removeChild(span);
    });
  }

  function splitReaderSpacingText(node, offset) {
    var suffix = node.splitText(offset);
    readerSpacingSplits.push({ prefix: node, suffix: suffix });
    return suffix;
  }

  function clearReaderLineSpacing() {
    readerShiftedOrnaments.forEach(function (image) { image.style.removeProperty('translate'); });
    readerShiftedOrnaments = [];
    removeReaderLineSpacing(readerLineSpacing);
    // Undo only our splits, in reverse order, so publisher text nodes and
    // their saved source strings for Chinese conversion stay paired.
    for (var i = readerSpacingSplits.length - 1; i >= 0; i--) {
      var part = readerSpacingSplits[i];
      if (part.prefix.nextSibling !== part.suffix) continue;
      part.prefix.appendData(part.suffix.data);
      part.suffix.parentNode.removeChild(part.suffix);
    }
    readerSpacingSplits = [];
    readerLineSpacing = [];
  }

  function readerHasCjkLetter(value) {
    var cp = value.codePointAt(0);
    return cp >= 0x3400 && cp <= 0x9fff || cp >= 0xf900 && cp <= 0xfaff ||
      cp >= 0x20000 && cp <= 0x323af || cp >= 0x3041 && cp <= 0x30fa;
  }

  var readerLineStartPunctuation = '、。，．：；！？）］｝】〕〉》」』”’…—・,.:;!?)]}';

  function readerBlockTextIndex(block) {
    var walker = document.createTreeWalker(block, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT);
    var index = { nodes: [], text: '', breaks: new Set() };
    var node;
    while ((node = walker.nextNode())) {
      if (node.nodeType === Node.TEXT_NODE && node.nodeValue) {
        index.nodes.push({node: node, start: index.text.length, end: index.text.length + node.nodeValue.length});
        index.text += node.nodeValue;
      } else if (node.localName === 'br') index.breaks.add(index.text.length);
    }
    return index;
  }

  function readerLineGraphemes(text) {
    if (typeof Intl.Segmenter === 'function') {
      return Array.from(new Intl.Segmenter(undefined, {granularity: 'grapheme'}).segment(text));
    }
    var offset = 0;
    return Array.from(text).map(function (segment) {
      var item = {index: offset, segment: segment};
      offset += segment.length;
      return item;
    });
  }

  function readerLineRect(index, start, end, measurementRange) {
    var range = rangeAtOffsets(index, start, end, measurementRange);
    var rects = range && range.getClientRects();
    return rects && rects.length === 1 && rects[0].width > 0 ? rects[0] : null;
  }

  function readerRectOnLine(rect, line, fragment) {
    if (!rect || rect.left < fragment.left - 1 || rect.right > fragment.right + 1) return false;
    return Math.min(rect.bottom, line.bottom) - Math.max(rect.top, line.top) > Math.min(rect.height, line.height) / 2;
  }

  function adjustReaderPunctuationLines() {
    if (readerAlignmentMode !== 'natural' || state.fixed || state.writingMode.indexOf('horizontal') !== 0) return;
    var measurementRange = document.createRange();
    readerProseBlocks().forEach(function (block) {
      if (block.querySelector('img,ruby,svg,math,pre,code,script,style')) return;
      var style = getComputedStyle(block);
      if (style.direction !== 'ltr' || !/^(start|left|-webkit-left)$/.test(style.textAlign) ||
          style.writingMode.indexOf('horizontal') !== 0 || !/^(normal|pre-line)$/.test(style.whiteSpace)) return;
      var index = readerBlockTextIndex(block);
      if (!Array.from(readerLineStartPunctuation).some(function (mark) { return index.text.includes(mark); })) return;
      var graphemes = readerLineGraphemes(index.text);
      var fragments = Array.from(block.getClientRects());
      var rightInset = (parseFloat(style.paddingRight) || 0) + (parseFloat(style.borderRightWidth) || 0);
      function rectAt(at, textIndex) {
        var item = graphemes[at];
        return readerLineRect(textIndex, item.index, item.index + item.segment.length, measurementRange);
      }
      var adjustments = [];
      var lowerBound = 0;
      for (var i = 1; i + 1 < graphemes.length; i++) {
        var first = graphemes[i];
        if (index.breaks.has(first.index) || /[\r\n\u2028\u2029]/.test(graphemes[i - 1].segment)) { lowerBound = i; continue; }
        if (!readerHasCjkLetter(first.segment) || !readerLineStartPunctuation.includes(graphemes[i + 1].segment)) continue;
        var preceding = rectAt(i - 1, index), next = rectAt(i, index), punctuation = rectAt(i + 1, index);
        if (!preceding || !next || !punctuation) continue;
        var fragment = fragments.find(function (box) {
          return preceding.right <= box.right + 1 && preceding.left >= box.left - 1 &&
            preceding.top < box.bottom && preceding.bottom > box.top;
        });
        if (!fragment || readerRectOnLine(next, preceding, fragment) || Math.abs(next.top - punctuation.top) > 1) continue;
        var edge = fragment.right - rightInset;
        var gap = edge - preceding.right;
        if (gap < next.width - 0.5 || gap > 2 * next.width || gap < 1) continue;
        var after = i + 2;
        while (after < graphemes.length && readerLineStartPunctuation.includes(graphemes[after].segment) &&
            !index.breaks.has(graphemes[after].index)) after++;
        var group = readerLineRect(index, first.index, after < graphemes.length ? graphemes[after].index : index.text.length, measurementRange);
        if (gap >= (group ? group.width : punctuation.right - next.left) - 0.5) continue;
        var lo = lowerBound, hi = i - 1;
        while (lo < hi) {
          var mid = (lo + hi) >> 1;
          if (readerRectOnLine(rectAt(mid, index), preceding, fragment)) hi = mid;
          else lo = mid + 1;
        }
        while (lo < i - 1 && /^\s+$/.test(graphemes[lo].segment)) lo++;
        if (i - lo < 2) continue;
        adjustments.push({ first: lo, last: i - 1, edge: edge, fragment: fragment, spans: [],
          delta: (gap - 0.35) / (i - lo - 1) });
        lowerBound = i;
      }
      adjustments.reverse().forEach(function (line) {
        var start = graphemes[line.first].index;
        var end = graphemes[line.last].index;
        for (var n = index.nodes.length - 1; n >= 0; n--) {
          var info = index.nodes[n];
          if (info.start >= end) continue;
          if (info.end <= start) break;
          var target = info.node;
          var a = Math.max(start, info.start) - info.start;
          var b = Math.min(end, info.end) - info.start;
          var tracking = parseFloat(getComputedStyle(target.parentElement).letterSpacing) || 0;
          if (b < target.nodeValue.length) splitReaderSpacingText(target, b);
          if (a > 0) target = splitReaderSpacingText(target, a);
          var span = document.createElement('span');
          span.setAttribute('data-lumi-line-spacing', 'true');
          span.style.setProperty('font', 'inherit', 'important');
          span.style.setProperty('display', 'inline', 'important');
          span.style.setProperty('letter-spacing', (tracking + line.delta) + 'px', 'important');
          target.parentNode.insertBefore(span, target);
          span.appendChild(target);
          line.spans.push(span);
        }
      });
      if (!adjustments.length) return;
      var adjusted = readerBlockTextIndex(block);
      var rejected = [];
      adjustments.forEach(function (line) {
        var first = rectAt(line.first, adjusted), last = rectAt(line.last, adjusted);
        var next = rectAt(line.last + 1, adjusted);
        if (!first || !last || !next || !readerRectOnLine(first, last, line.fragment) ||
            readerRectOnLine(next, last, line.fragment) || Math.abs(line.edge - last.right) > 1) {
          rejected.push.apply(rejected, line.spans);
        } else readerLineSpacing.push.apply(readerLineSpacing, line.spans);
      });
      removeReaderLineSpacing(rejected);
    });
  }

  function adjustReaderPageBottom() {
    if (!state.pageBottomAligned || state.total < 2 || !state.writingMode.startsWith('horizontal') || isMediaOnlyPage()) return;
    var pages = new Map();
    var parts = [];
    var range = document.createRange();
    function pageFor(rect) {
      var column = Math.floor((rect.left + rect.right) / 2 / state.pageStep);
      var page = pages.get(column);
      if (!page) {
        page = { distance: Math.abs(column), lines: [], spans: [], blocked: false };
        pages.set(column, page);
      }
      return page;
    }
    function measure(node, start, end) {
      range.setStart(node, start);
      range.setEnd(node, end);
      return Array.from(range.getClientRects()).filter(function (rect) { return rect.width > 0 && rect.height > 0; });
    }
    function collect(node, start, end) {
      var rects = measure(node, start, end);
      if (!rects.length) return;
      var first = rects[0];
      var page = pageFor(first);
      if (end - start > 1 && rects.some(function (rect) {
        return Math.abs(rect.top - first.top) > 1 || pageFor(rect) !== page;
      })) {
        var middle = (start + end) >>> 1;
        // A surrogate pair can produce two identical partial rects.
        if (/[\uDC00-\uDFFF]/.test(node.data.charAt(middle))) middle++;
        if (middle < end) {
          collect(node, start, middle);
          collect(node, middle, end);
          return;
        }
      }
      var line = page.lines.find(function (line) {
        return Math.min(first.bottom, line.bottom) - Math.max(first.top, line.top) >
          Math.min(first.height, line.bottom - line.top) / 2;
      });
      if (!line) {
        line = { top: first.top, bottom: first.bottom, shift: 0 };
        page.lines.push(line);
      }
      line.top = Math.min(line.top, first.top);
      line.bottom = Math.max(line.bottom, first.bottom);
      var left = Math.min.apply(null, rects.map(function (rect) { return rect.left; }));
      var right = Math.max.apply(null, rects.map(function (rect) { return rect.right; }));
      var previous = parts[parts.length - 1];
      if (previous && previous.node === node && previous.end === start && previous.line === line) {
        previous.end = end;
        previous.left = Math.min(previous.left, left);
        previous.right = Math.max(previous.right, right);
      } else {
        parts.push({ node: node, start: start, end: end, page: page, line: line, left: left, right: right, top: first.top });
      }
    }

    // Avoid moving text away from illustrations, ruby, and other authored boxes.
    var media = 'img,svg,video,audio,canvas,math,table,pre,hr,ruby';
    document.body.querySelectorAll(media).forEach(function (element) {
      Array.from(element.getClientRects()).forEach(function (rect) {
        if (rect.width <= 0 || rect.height <= 0) return;
        var page = pageFor(rect);
        if (element.localName === 'img') (page.images || (page.images = [])).push({ element: element, rect: rect });
        else page.blocked = true;
      });
    });
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    var node;
    while ((node = walker.nextNode())) {
      if (!node.data.trim() || node.parentElement.closest(media + ',script,style,noscript,#lumi-gloss-layer')) continue;
      collect(node, 0, node.length);
    }
    var lastPage = state.pageOffsets[state.total - 1];
    var bottom = state.viewportHeight - readerBox().bottom - state.glossBandPx;
    pages.forEach(function (page) {
      var lines = page.lines;
      if (page.blocked || page.distance >= lastPage || lines.length < 2) return;
      lines.sort(function (a, b) { return a.top - b.top; });
      var last = lines[lines.length - 1];
      var gaps = lines.length - 1;
      var typicalLine = (last.top - lines[0].top) / gaps;
      var contentBottom = last.bottom;
      // Leave chapter banners anchored. A standalone divider can sit in a
      // gap or be the final visible content, but must never overlap text.
      if (page.images && !page.images.every(function (image) {
        var rect = image.rect, element = image.element;
        if (rect.bottom <= lines[0].top) return true;
        var next = lines.findIndex(function (line) { return line.top >= rect.bottom; });
        if (rect.height > typicalLine * 2 ||
            element.style.translate || getComputedStyle(element).translate !== 'none' ||
            element.parentElement.textContent.trim() || element.parentElement.childElementCount !== 1) return false;
        if (next === -1 && rect.top >= last.bottom) {
          contentBottom = Math.max(contentBottom, rect.bottom);
          image.index = gaps;
        } else if (next > 0 && lines[next - 1].bottom <= rect.top) image.index = next - 0.5;
        else return false;
        return true;
      })) { page.blocked = true; return; }
      var slack = bottom - contentBottom;
      // A paragraph margin plus widow control can leave more than two lines.
      // Limit the visible change per gap and keep deliberate short pages short.
      if (slack < 0.5 || slack > Math.max(typicalLine * 2, (bottom - lines[0].top) * 0.15) ||
          slack / gaps > typicalLine * 0.5) return;
      lines.forEach(function (line, index) { line.shift = slack * index / gaps; });
    });

    // Relative offsets move the glyphs but never grow the publisher's clip box.
    // Range rects still report the *unclipped* text, so the post-shift geometry
    // check alone cannot catch a half-hidden final line in a nested quotation.
    var clipping = new Map();
    function clipsText(element) {
      if (!element || element === document.body) return false;
      if (!clipping.has(element)) {
        var style = getComputedStyle(element);
        clipping.set(element, style.overflowY !== 'visible' || style.clipPath !== 'none' ||
          /\b(paint|strict|content)\b/.test(style.contain) || clipsText(element.parentElement));
      }
      return clipping.get(element);
    }
    parts.forEach(function (part) {
      if (part.line.shift && !part.page.blocked && clipsText(part.node.parentElement)) {
        part.page.blocked = true;
      }
    });

    // Move only the inline fragments, leaving Chromium's column breaks intact.
    // Work backwards so splitting a text node cannot invalidate earlier offsets.
    for (var i = parts.length - 1; i >= 0; i--) {
      var part = parts[i];
      if (part.page.blocked || !part.line.shift) continue;
      var target = part.node;
      if (part.end < target.length) splitReaderSpacingText(target, part.end);
      if (part.start > 0) target = splitReaderSpacingText(target, part.start);
      var span = document.createElement('span');
      span.setAttribute('data-lumi-page-bottom-spacing', 'true');
      span.style.cssText = 'all:unset!important;display:inline!important;position:relative!important;top:' +
        part.line.shift + 'px!important';
      target.parentNode.insertBefore(span, target);
      span.appendChild(target);
      part.span = span;
      part.page.spans.push(span);
    }
    parts.forEach(function (part) {
      if (!part.span || part.page.blocked) return;
      var target = part.span.firstChild;
      range.selectNodeContents(target);
      var rect = range.getBoundingClientRect();
      if (Math.abs(rect.left - part.left) > 1 || Math.abs(rect.right - part.right) > 1 ||
          Math.abs(rect.top - part.top - part.line.shift) > 1) part.page.blocked = true;
    });
    pages.forEach(function (page) {
      if (page.blocked) removeReaderLineSpacing(page.spans);
      else {
        page.spans.forEach(function (span) { readerLineSpacing.push(span); });
        if (page.images) page.images.forEach(function (image) {
          if (!image.index || !page.spans.length) return;
          var shift = page.lines[1].shift * image.index;
          image.element.style.setProperty('translate', '0 ' + shift + 'px', 'important');
          readerShiftedOrnaments.push(image.element);
        });
      }
    });
  }
"""
