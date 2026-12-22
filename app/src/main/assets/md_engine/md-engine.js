/* ==========================================================================
   随身书房 · 离线 Markdown 渲染核（md-engine） v1.0.0
   - 100% 离线：marked 12 / KaTeX 0.19 / Pele 1.13 / highlight.js 11 / DOMPurify 3
   - 纯上下连续滚动（禁分页）
   - 四枚克制空间锚点：
       ① 右侧 2px 章节刻度轨（H1/H2，可点按 / 拖动）
       ② 顶部极淡微字（§n 节名 · 约剩 N 分钟）
       ③ 章节留白 + 极细收束线
       ④ 跳转 / 恢复进度时，目标轻闪 1.2s 淡蓝提示锚线
   - 分块渐进渲染：按 H1/H2 与顶层块切分，IntersectionObserver 懒水合
   - JSBridge：window.ShufangBridge?.onSvgTap / onExternalLink / onFootnoteTap …
                同时兼容 window.ShufangNative.postMessage 信封（附录 B 契约）
   ========================================================================== */
(function (global) {
  'use strict';

  var ENGINE_VERSION = '1.0.0';
  var READING_SPEED = 480;          // 字 / 分钟（用于“约剩 N 分钟”粗估）
  var MAX_CHUNK_CHARS = 4200;       // 普通块再切分阈值（字符）
  var TOP_OFFSET = 64;              // 跳转后标题距视口顶部
  var DOCUMENT = global.document;

  /* ======================================================================
     基础工具
     ====================================================================== */
  function esc(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }
  function clamp(v, a, b) { return v < a ? a : (v > b ? b : v); }
  function toArray(list) { return Array.prototype.slice.call(list || []); }
  function textOf(el) {
    if (!el) return '';
    return String(el.textContent || '').replace(/\s+/g, ' ').trim();
  }
  function slugify(text) {
    // 与原生 MarkdownRenderer.slug 保持完全一致：NFC → 小写 → 删除非字母/数字/组合符/空白/_/-
    // → 连续空白或下划线折成连字符；绝不按 30 字符截断。目录 anchor 才能直接命中标题。
    var t = String(text || '');
    try { if (t.normalize) t = t.normalize('NFC'); } catch (e) { /* keep */ }
    t = t.toLowerCase()
      .replace(/%%SF_[A-Z_]+_\d+%%/g, '')
      .trim();
    var s;
    try { s = t.replace(/[^\p{L}\p{N}\p{M}\s_-]/gu, '').replace(/[\s_]+/g, '-'); }
    catch (e) { s = t.replace(/[^\w\u4e00-\u9fff\s-]+/g, '').replace(/[\s_]+/g, '-'); }
    return s || 'heading';
  }
  function shorten(s, n) {
    s = String(s || '');
    return s.length > n ? s.slice(0, n - 1) + '…' : s;
  }
  function debounceRaf(fn) {
    var scheduled = false;
    return function () {
      if (scheduled) return;
      scheduled = true;
      global.requestAnimationFrame(function () { scheduled = false; fn(); });
    };
  }

  /* ======================================================================
     常量表：Callout / 代码语言 / 图标
     ====================================================================== */
  var CALLOUT_TYPES = {
    note: '笔记', tip: '提示', warning: '注意', info: '信息', danger: '危险',
    important: '重要', caution: '警告',
    success: '成功', question: '疑问', example: '示例', quote: '引用'
  };
  var CALLOUT_ALIASES = {
    note: 'note', abstract: 'note', summary: 'note', tldr: 'note', todo: 'note',
    info: 'info', tip: 'tip', hint: 'tip', important: 'important',
    warning: 'warning', caution: 'caution', attention: 'warning',
    danger: 'danger', error: 'danger', bug: 'danger', failure: 'danger', fail: 'danger', missing: 'danger',
    success: 'success', check: 'success', done: 'success',
    question: 'question', help: 'question', faq: 'question',
    example: 'example', quote: 'quote', cite: 'quote'
  };
  var CALLOUT_ICONS = {
    note: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>',
    tip: '<path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.6.5.6 1.2.6 2.2h6c0-1 0-1.7.6-2.2A6 6 0 0 0 12 3Z"/>',
    warning: '<path d="M12 4 3.5 19h17L12 4Z"/><path d="M12 10v4M12 17h.01"/>',
    important: '<path d="M12 3.5 14.6 9l6 .7-4.4 4.1 1.2 5.9L12 16.8 6.6 19.7l1.2-5.9L3.4 9.7l6-.7L12 3.5Z"/>',
    caution: '<circle cx="12" cy="12" r="9"/><path d="M12 8v5M12 16.5h.01"/>',
    danger: '<path d="M8.5 3h7L21 8.5v7L15.5 21h-7L3 15.5v-7L8.5 3Z"/><path d="M12 8v5M12 16h.01"/>',
    success: '<circle cx="12" cy="12" r="9"/><path d="m8.5 12.5 2.4 2.4 4.6-5"/>',
    question: '<circle cx="12" cy="12" r="9"/><path d="M9.5 9.5a2.5 2.5 0 1 1 4 2c-.9.6-1.5 1.2-1.5 2.5M12 17h.01"/>',
    example: '<path d="M4 5h16v14H4z"/><path d="m10 9 4 3-4 3V9Z"/>',
    quote: '<path d="M7 7h4v4c0 3-2 5-4 6M15 7h4v4c0 3-2 5-4 6"/>'
  };

  var LANG_ALIASES = {
    js: 'javascript', jsx: 'javascript', mjs: 'javascript', cjs: 'javascript',
    ts: 'typescript', tsx: 'typescript', py: 'python', sh: 'bash', shell: 'bash', zsh: 'bash',
    yml: 'yaml', md: 'markdown', kt: 'kotlin', kts: 'kotlin', kts_: 'kotlin',
    'c++': 'cpp', cxx: 'cpp', hpp: 'cpp', cs: 'csharp', htm: 'xml', html: 'xml',
    rb: 'ruby', rs: 'rust', golang: 'go', objc: 'objectivec', plain: 'plaintext', text: 'plaintext', txt: 'plaintext'
  };
  var LANG_LABELS = {
    javascript: 'JavaScript', typescript: 'TypeScript', kotlin: 'Kotlin', python: 'Python',
    bash: 'Bash', shell: 'Shell', json: 'JSON', yaml: 'YAML', xml: 'XML', html: 'HTML',
    css: 'CSS', scss: 'SCSS', less: 'Less', sql: 'SQL', java: 'Java', c: 'C', cpp: 'C++',
    csharp: 'C#', go: 'Go', rust: 'Rust', swift: 'Swift', markdown: 'Markdown', diff: 'Diff',
    ruby: 'Ruby', php: 'PHP', lua: 'Lua', r: 'R', dart: 'Dart', objectivec: 'Objective-C',
    ini: 'INI', makefile: 'Makefile', graphql: 'GraphQL', vbnet: 'VB.NET', fortran: 'Fortran',
    plaintext: '纯文本', text: '纯文本'
  };
  function resolveHljsLang(raw) {
    var l = String(raw || '').toLowerCase();
    if (!l) return '';
    if (global.hljs && global.hljs.getLanguage(l)) return l;
    if (LANG_ALIASES[l]) return LANG_ALIASES[l];
    return l;
  }
  function langLabel(raw) {
    var l = String(raw || '').toLowerCase();
    if (!l) return '纯文本';
    if (LANG_LABELS[l]) return LANG_LABELS[l];
    var a = LANG_ALIASES[l];
    if (a && LANG_LABELS[a]) return LANG_LABELS[a];
    return l.toUpperCase();
  }

  /* ======================================================================
     DOMPurify 配置（严格 XSS 净化）
     ====================================================================== */
  var PURIFY_CONFIG = {
    FORBID_TAGS: [
      'script', 'style', 'iframe', 'frame', 'frameset', 'object', 'embed', 'form',
      'link', 'meta', 'base', 'template', 'svg', 'math', 'foreignObject',
      'audio', 'video', 'canvas', 'dialog', 'noscript'
    ],
    FORBID_ATTR: ['style', 'srcset', 'formaction', 'xlink:href', 'action', 'ping', 'background', 'poster'],
    ALLOW_DATA_ATTR: false,
    ALLOW_ARIA_ATTR: true,
    ALLOW_UNKNOWN_PROTOCOLS: false
  };
  var purifyHooked = false;
  function ensurePurifyHook() {
    if (purifyHooked || !global.DOMPurify || typeof global.DOMPurify.addHook !== 'function') return;
    purifyHooked = true;
    // 外链图片在策略判定前绝不保留 src，避免 detached DOM 提前触发外网请求（防追踪）。
    global.DOMPurify.addHook('afterSanitizeAttributes', function (node) {
      if (!node || node.nodeName !== 'IMG') return;
      var s = node.getAttribute('src') || '';
      var external = /^\s*(?:https?:)?\/\//i.test(s);
      var otherScheme = /^\s*[a-z][a-z0-9+.-]*:/i.test(s) && !/^\s*data:image\//i.test(s);
      if (external || otherScheme) {
        node.removeAttribute('src');
        node.setAttribute('data-sf-raw-src', s);
      }
    });
  }
  function sanitizeHtml(html) {
    if (global.DOMPurify && typeof global.DOMPurify.sanitize === 'function') {
      try { ensurePurifyHook(); return global.DOMPurify.sanitize(String(html || ''), PURIFY_CONFIG); }
      catch (e) { /* 落到纯文本兜底 */ }
    }
    // 没有 DOMPurify 时：只保留转义后的纯文本，绝不直接挂 HTML
    // 只匹配不含 '<' 的标签片段，防止嵌套尖括号绕过；随后 esc() 再做实体转义。
    return '<p>' + esc(String(html || '').replace(/<[^<]*>/g, '')) + '</p>';
  }

  /* ======================================================================
     JSBridge：ShufangBridge 直接方法 + ShufangNative 信封
     ====================================================================== */
  var BRIDGE_ENVELOPE = {
    onReady: 'reader:ready',
    onToc: 'reader:toc',
    onRelocate: 'reader:relocate',
    onSvgTap: 'media:openLightbox',
    onImageTap: 'media:openLightbox',
    onFootnoteTap: 'reader:footnoteTap',
    onExternalLink: 'reader:linkExternal',
    onLinkInternal: 'reader:linkInternal',
    onCopyText: 'reader:copyText',
    onTaskToggle: 'reader:taskToggle',
    onExternalSvgRequest: 'media:externalSvgRequest',
    onRequestExternalImages: 'reader:requestExternalImages',
    onError: 'reader:error'
  };
  function bridgeEmit(method, payload) {
    var handled = false;
    var b = global.ShufangBridge;
    if (b && typeof b[method] === 'function') {
      try { b[method](payload); handled = true; }
      catch (e) { if (global.console && console.warn) console.warn('[md-engine] ShufangBridge.' + method + ' 异常', e); }
    }
    var native = global.ShufangNative;
    var type = BRIDGE_ENVELOPE[method];
    if (!handled && native && typeof native.postMessage === 'function' && type) {
      try {
        native.postMessage(JSON.stringify({ v: 1, type: type, payload: payload, ts: Date.now() }));
        handled = true;
      } catch (e) { /* ignore */ }
    }
    try {
      global.dispatchEvent(new CustomEvent('shufangmd:' + method, { detail: payload }));
    } catch (e) { /* ignore */ }
    return handled;
  }

  /* ======================================================================
     全局状态
     ====================================================================== */
  var state = {
    ready: false,
    source: '',
    options: {},
    theme: 'morning',
    flow: null,
    chunks: [],
    headings: [],
    chapters: [],
    ticks: [],
    mathBlocks: [],
    callouts: [],
    defLists: [],
    taskDefs: [],
    taskStates: {},
    pendingSvg: {},
    svgSeq: 0,
    footEntries: [],
    footDefsRaw: {},
    totalChars: 0,
    layout: { docH: 0, vh: 0, ticks: [] },
    activeChapter: null,
    activeTickIdx: -1,
    lastHintKey: '',
    lastLocatorKey: '',
    lastRelocateSent: 0,
    overlays: null,
    observer: null,
    resizeObserver: null,
    drag: null,
    flashTimers: new WeakMap(),
    hintTimer: null,
    toastTimer: null,
    pin: null,
    pinTimer: null,
    eventsBound: false,
    scrollRaf: false,
    layoutScheduled: false
  };

  /* ======================================================================
     预处理：保护代码、抽取公式 / Callout / 脚注
     ====================================================================== */
  function preprocess(src) {
    var text = String(src || '').replace(/^\uFEFF/, '').replace(/\r\n?/g, '\n');
    // YAML frontmatter at the very start is metadata, never body text.
    var frontMatter = null;
    var fmMatch = text.match(/^---[ \t]*\n([\s\S]*?)\n---[ \t]*(?:\n|$)/);
    if (fmMatch) { frontMatter = fmMatch[1]; text = text.slice(fmMatch[0].length); }
    var rawLines = text.split('\n');
    var mathBlocks = [];
    var callouts = [];
    var defLists = [];
    var taskDefs = [];
    var taskKeyCounts = {};
    var footIndex = {};       // id -> num (按首次引用顺序编号)
    var footOrderIds = [];    // num-1 -> id
    var footDefsRaw = {};     // id -> processed markdown
    var linkDefs = {};        // normalized label -> definition line
    var linkDefOrder = [];

    function addMath(tex, display) {
      mathBlocks.push({ tex: String(tex == null ? '' : tex).trim(), display: !!display });
      var idx = mathBlocks.length - 1;
      return display ? ('%%SF_MATH_B_' + idx + '%%') : ('%%SF_MATH_I_' + idx + '%%');
    }
    function footnoteRef(id) {
      var key = String(id || '').trim();
      if (!key) return '^';
      if (!Object.prototype.hasOwnProperty.call(footIndex, key)) {
        footIndex[key] = footOrderIds.length + 1;
        footOrderIds.push(key);
      }
      var num = footIndex[key];
      return '<sup class="sf-fnref-wrap"><a class="sf-fnref" href="#fn-' + num + '" id="fnref-' + num + '">' + num + '</a></sup>';
    }

    // 单行：保护行内代码，抽取 \( \) / $...$ / $$...$$ / [^id]
    function processInline(line) {
      var out = '';
      var i = 0, n = line.length;
      while (i < n) {
        var ch = line.charAt(i);
        // 行内代码：整段原样保留
        if (ch === '`') {
          var run = 1;
          while (i + run < n && line.charAt(i + run) === '`') run++;
          var ticks = new Array(run + 1).join('`');
          var close = line.indexOf(ticks, i + run);
          if (close >= 0) { out += line.slice(i, close + run); i = close + run; continue; }
          out += line.slice(i, i + run); i += run; continue;
        }
        // 转义 \$
        if (ch === '\\' && line.charAt(i + 1) === '$') { out += '\\$'; i += 2; continue; }
        // \( ... \)
        if (ch === '\\' && line.charAt(i + 1) === '(') {
          var endParen = line.indexOf('\\)', i + 2);
          if (endParen >= 0) {
            var texP = line.slice(i + 2, endParen);
            if (texP.trim()) { out += addMath(texP, false); i = endParen + 2; continue; }
          }
        }
        // 行内 $$...$$
        if (ch === '$' && line.charAt(i + 1) === '$') {
          var endDD = line.indexOf('$$', i + 2);
          if (endDD >= 0 && line.slice(i + 2, endDD).trim()) {
            out += addMath(line.slice(i + 2, endDD), false); i = endDD + 2; continue;
          }
          out += '$$'; i += 2; continue;
        }
        // 行内 $...$：开 $ 后不能是空白；闭 $ 前不能是空白；同一行内闭合
        if (ch === '$') {
          var nextCh = line.charAt(i + 1);
          if (nextCh && !/\s/.test(nextCh) && nextCh !== '$') {
            var j = i + 1, found = -1;
            while (j < n) {
              if (line.charAt(j) === '\\') { j += 2; continue; }
              if (line.charAt(j) === '$') {
                var prevCh = line.charAt(j - 1);
                // 遇到第一个未转义的 $：只有它前面不是空白才算合法闭合；
                // 否则放弃这个开头（避免“$5 … $x … $”把货币与后面的公式吞进一个公式）
                if (prevCh && !/\s/.test(prevCh)) found = j;
                break;
              }
              j++;
            }
            if (found > i + 1) {
              var inner = line.slice(i + 1, found);
              if (inner.trim()) { out += addMath(inner, false); i = found + 1; continue; }
            }
          }
          out += '$'; i++; continue;
        }
        // ==高亮==（扩展语法）
        if (ch === '=' && line.charAt(i + 1) === '=') {
          var endEq = line.indexOf('==', i + 2);
          if (endEq > i + 2) {
            var eqInner = line.slice(i + 2, endEq);
            if (eqInner.trim() && eqInner.indexOf('\n') < 0) {
              out += '<mark class="sf-mark">' + eqInner + '</mark>';
              i = endEq + 2;
              continue;
            }
          }
          out += '=='; i += 2; continue;
        }
        // H~2~O 下标（单波浪线，避开 ~~删除线~~）
        if (ch === '~' && line.charAt(i + 1) !== '~' && line.charAt(i - 1) !== '~') {
          var subTail = line.slice(i + 1);
          var subM = subTail.match(/^([^\s~](?:[^~\n]*?[^\s~])?)~/);
          if (subM) {
            out += '<sub>' + subM[1] + '</sub>';
            i += subM[0].length + 1;
            continue;
          }
        }
        // x^2^ 上标（避开转义与空内容）
        if (ch === '^' && line.charAt(i - 1) !== '\\' && line.charAt(i + 1) !== '^' && !/\s/.test(line.charAt(i + 1) || '')) {
          var supTail = line.slice(i + 1);
          var supM = supTail.match(/^([^\s^](?:[^\^\n]*?[^\s^])?)\^/);
          if (supM) {
            out += '<sup>' + supM[1] + '</sup>';
            i += supM[0].length + 1;
            continue;
          }
        }
        // 脚注引用 [^id]
        if (ch === '[' && line.charAt(i + 1) === '^') {
          var endBr = line.indexOf(']', i + 2);
          if (endBr > i + 2) {
            var fid = line.slice(i + 2, endBr);
            if (fid.indexOf('[') < 0 && fid.indexOf(' ') < 0) {
              out += footnoteRef(fid); i = endBr + 1; continue;
            }
          }
        }
        out += ch; i++;
      }
      return out;
    }

    // 逐行处理：围栏代码 / 块级公式 / Callout / 脚注定义
    function processLines(lines, nested) {
      var res = [];
      var i = 0;
      while (i < lines.length) {
        var line = lines[i];

        // 1) 围栏代码块（原样保留）
        var fenceOpen = line.match(/^ {0,3}(`{3,}|~{3,})/);
        if (fenceOpen) {
          var fch = fenceOpen[1].charAt(0);
          var flen = fenceOpen[1].length;
          res.push(line);
          i++;
          while (i < lines.length) {
            res.push(lines[i]);
            var t = lines[i].trim();
            if (t && t.charAt(0) === fch) {
              var runLen = 0;
              while (runLen < t.length && t.charAt(runLen) === fch) runLen++;
              if (runLen >= flen && /^(`+|~+)\s*$/.test(t)) { i++; break; }
            }
            i++;
          }
          continue;
        }

        // 2) 块级公式 $$ ... $$（可跨行）
        if (/^\s*\$\$/.test(line)) {
          var p0 = line.indexOf('$$');
          var rest = line.slice(p0 + 2);
          var closeSingle = rest.indexOf('$$');
          if (closeSingle >= 0) {
            var tail = rest.slice(closeSingle + 2).trim();
            if (!tail) {
              res.push('');
              res.push(addMath(rest.slice(0, closeSingle), true));
              res.push('');
              i++;
              continue;
            }
          } else {
            var texLines = [rest];
            var j2 = i + 1, closed = false;
            while (j2 < lines.length) {
              var cp = lines[j2].indexOf('$$');
              if (cp >= 0) { texLines.push(lines[j2].slice(0, cp)); closed = true; j2++; break; }
              texLines.push(lines[j2]); j2++;
            }
            if (closed) {
              res.push('');
              res.push(addMath(texLines.join('\n'), true));
              res.push('');
              i = j2;
              continue;
            }
          }
        }

        // 3) 块级公式 \[ ... \]（可跨行）
        if (/^\s*\\\[/.test(line)) {
          var s0 = line.indexOf('\\[');
          var rest2 = line.slice(s0 + 2);
          var closeB = rest2.indexOf('\\]');
          if (closeB >= 0) {
            var tail2 = rest2.slice(closeB + 2).trim();
            if (!tail2) {
              res.push('');
              res.push(addMath(rest2.slice(0, closeB), true));
              res.push('');
              i++;
              continue;
            }
          } else {
            var texLines2 = [rest2];
            var j3 = i + 1, closed2 = false;
            while (j3 < lines.length) {
              var cp2 = lines[j3].indexOf('\\]');
              if (cp2 >= 0) { texLines2.push(lines[j3].slice(0, cp2)); closed2 = true; j3++; break; }
              texLines2.push(lines[j3]); j3++;
            }
            if (closed2) {
              res.push('');
              res.push(addMath(texLines2.join('\n'), true));
              res.push('');
              i = j3;
              continue;
            }
          }
        }

        // 4) Obsidian Callout（非嵌套）
        var cm = line.match(/^\s{0,3}>\s?\[!([A-Za-z][\w-]*)\]([+-]?)\s*(.*)$/);
        if (cm && !nested) {
          var rawType = cm[1].toLowerCase();
          var ctype = CALLOUT_ALIASES[rawType] || 'note';
          if (!CALLOUT_TYPES[ctype]) ctype = 'note';
          var ctitle = cm[3].trim();
          var innerLines = [];
          i++;
          while (i < lines.length && /^\s{0,3}>/.test(lines[i])) {
            innerLines.push(lines[i].replace(/^\s{0,3}>\s?/, ''));
            i++;
          }
          var innerOut = processLines(innerLines, true);
          callouts.push({
            type: ctype,
            title: ctitle || CALLOUT_TYPES[ctype] || '笔记',
            fold: cm[2] === '+' ? 'open' : (cm[2] === '-' ? 'closed' : ''),
            inner: innerOut.join('\n').trim()
          });
          res.push('');
          res.push('%%SF_CALLOUT_' + (callouts.length - 1) + '%%');
          res.push('');
          continue;
        }

        // 5) 脚注定义 [^id]: ...
        var fdm = line.match(/^\s{0,3}\[\^([^\]]+)\]:\s*(.*)$/);
        if (fdm && !nested) {
          var fkey = fdm[1].trim();
          var bodyLines = [fdm[2]];
          i++;
          while (i < lines.length) {
            if (/^( {2,}|\t)/.test(lines[i])) {
              bodyLines.push(lines[i].replace(/^( {1,4}|\t)/, ''));
              i++;
            } else if (!lines[i].trim() && i + 1 < lines.length && /^( {2,}|\t)/.test(lines[i + 1])) {
              bodyLines.push('');
              i++;
            } else if (!lines[i].trim() && i + 1 < lines.length && lines[i + 1].trim() &&
                       !/^\s{0,3}(?:#{1,6}\s|>|`{3,}|~{3,}|[-*+]\s|\d+[.)]\s|\[[^\]]+\]:|\||%%SF_|---|\*\*\*|___|:)/.test(lines[i + 1])) {
              // Lazy continuation: a plain paragraph directly after a footnote definition belongs to it.
              bodyLines.push('');
              i++;
              while (i < lines.length && lines[i].trim() &&
                     !/^\s{0,3}(?:#{1,6}\s|>|`{3,}|~{3,}|[-*+]\s|\d+[.)]\s|\[[^\]]+\]:|\||%%SF_)/.test(lines[i])) {
                bodyLines.push(lines[i]);
                i++;
              }
            } else {
              break;
            }
          }
          var bodyOut = processLines(bodyLines, true);
          footDefsRaw[fkey] = bodyOut.join('\n').trim();
          continue;
        }

        // 5b) 链接引用定义 [label]: url "title"（样张中紧跟使用处且无空行）
        var refDef = line.match(/^\s{0,3}\[([^\]^][^\]]*)\]:\s*(\S+)(?:\s+(?:"[^"]*"|'[^']*'|\([^)]*\)))?\s*$/);
        if (refDef && !nested) {
          var refKey = refDef[1].trim().toLowerCase().replace(/\s+/g, ' ');
          if (!Object.prototype.hasOwnProperty.call(linkDefs, refKey)) {
            linkDefs[refKey] = line.trim();
            linkDefOrder.push(refKey);
          }
          // Keep the definition in its own chunk (chunks are parsed independently) as a block.
          res.push('');
          res.push('');
          res.push(line.trim());
          res.push('');
          i++;
          continue;
        }

        // 5c) 同类型有序列表被空行隔开且显式从非 1 编号重启时，插入分隔块让 marked 生成新的 <ol start=…>
        if (!nested) {
          var olm = line.match(/^\s{0,3}(\d+)[.)]\s+/);
          if (olm && parseInt(olm[1], 10) > 1) {
            var back = i - 1;
            while (back >= 0 && !lines[back].trim()) back--;
            if (back >= 0 && /^\s{0,3}\d+[.)]\s+/.test(lines[back])) {
              res.push('');
              res.push('%%SF_LISTBREAK%%');
              res.push('');
            }
          }
        }

        // 6) 定义列表（扩展）：术语行后跟一个或多个 ": 释义"
        if (!nested && line.trim() && !/^\s{0,4}(?:[-*+]|\d+[.)])\s/.test(line) &&
            i + 1 < lines.length && /^\s{0,3}:\s+\S/.test(lines[i + 1])) {
          var defTerm = processInline(line.trim());
          var defs = [];
          i++;
          while (i < lines.length && /^\s{0,3}:\s+/.test(lines[i])) {
            defs.push(processInline(lines[i].replace(/^\s{0,3}:\s+/, '')));
            i++;
          }
          if (defs.length) {
            defLists.push({ term: defTerm, defs: defs });
            res.push('');
            res.push('%%SF_DEFLIST_' + (defLists.length - 1) + '%%');
            res.push('');
            continue;
          }
        }

        // 7) 普通行：任务标记归一化（兼容 "- []" 与 "- [ ]"），并挂上稳定任务 ID
        var normLine = line;
        var taskM = normLine.match(/^(\s*)([-*+]|\d+[.)])\s+\[([ xX]?)\](?=\s|$)(.*)$/);
        if (taskM) {
          var taskChecked = taskM[3].toLowerCase() === 'x';
          var taskRest = taskM[4].replace(/^\s+/, '');
          var taskId = taskDefs.length;
          var taskNormText = taskRest.replace(/\s+/g, ' ').trim();
          var taskBaseKey = 't:' + taskNormText;
          var taskOccurrence = taskKeyCounts[taskBaseKey] || 0;
          taskKeyCounts[taskBaseKey] = taskOccurrence + 1;
          taskDefs.push({ id: taskId, text: taskRest, defaultChecked: taskChecked,
            key: taskBaseKey + '#' + taskOccurrence });
          normLine = taskM[1] + taskM[2] + ' [' + (taskChecked ? 'x' : ' ') + '] %%SF_TASK_' + taskId + '%%' +
            (taskRest ? ' ' + taskRest : '');
        }
        res.push(processInline(normLine));
        i++;
      }
      return res;
    }

    var outLines = processLines(rawLines, false);
    var md = outLines.join('\n');
    var footEntries = [];
    for (var k = 0; k < footOrderIds.length; k++) {
      var id = footOrderIds[k];
      footEntries.push({
        num: k + 1,
        id: id,
        md: Object.prototype.hasOwnProperty.call(footDefsRaw, id) ? footDefsRaw[id] : '（未找到脚注定义）'
      });
    }
    return {
      md: md,
      mathBlocks: mathBlocks,
      callouts: callouts,
      defLists: defLists,
      taskDefs: taskDefs,
      frontMatter: frontMatter,
      footEntries: footEntries
    };
  }

  /* ======================================================================
     文档分析：标题大纲、章节编号、分块（按 H1/H2 与顶层块）
     ====================================================================== */
  function estimateChars(md) {
    var s = String(md || '')
      .replace(/%%SF_MATH_[BI]_\d+%%/g, 'x')
      .replace(/%%SF_CALLOUT_\d+%%/g, '')
      .replace(/```[\s\S]*?```/g, '')
      .replace(/`[^`]*`/g, 'x')
      .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
      .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
      .replace(/<[^<]*>/g, '')
      .replace(/^#{1,6}\s+/gm, '')
      .replace(/^\s*>\s?/gm, '')
      .replace(/[*_~|#>-]/g, '')
      .replace(/\s+/g, '');
    try { return Array.from(s).length; } catch (e) { return s.length; }
  }

  function estimateChunkHeight(md) {
    var lines = String(md || '').split('\n');
    var chars = estimateChars(md);
    var h1 = 0, h2 = 0, h3 = 0, fences = 0, mermaid = 0, mathB = 0, callouts = 0, tables = 0, paras = 0;
    var inFence = false;
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i];
      var t = line.trim();
      if (/^ {0,3}(`{3,}|~{3,})/.test(line)) {
        if (!inFence) {
          inFence = true; fences++;
          if (/^ {0,3}(`{3,}|~{3,})\s*mermaid\b/i.test(line)) mermaid++;
        } else { inFence = false; }
        continue;
      }
      if (inFence) continue;
      var hm = line.match(/^(#{1,3})\s+/);
      if (hm) { var lv = hm[1].length; if (lv === 1) h1++; else if (lv === 2) h2++; else h3++; continue; }
      if (/\%\%SF_MATH_B_\d+\%\%/.test(line)) mathB++;
      if (/\%\%SF_CALLOUT_\d+\%\%/.test(line)) callouts++;
      if (/^\s*\|.*\|\s*$/.test(line)) tables++;
      if (t && !/^[-*+]\s|^\d+[.)]\s|^\s*\|/.test(t)) paras++;
    }
    var codeBlocks = Math.max(0, fences - mermaid);
    var est = Math.ceil(chars / 18) * 34
      + paras * 18
      + h1 * 170 + h2 * 110 + h3 * 80
      + codeBlocks * 135 + mermaid * 330 + mathB * 100 + callouts * 70;
    if (tables > 0) est += 110;
    return Math.max(120, Math.round(est));
  }

  function analyze(md) {
    var lines = md.split('\n');
    var headings = [];
    var usedSlugs = {};
    var inFence = false;
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i];
      if (/^ {0,3}(`{3,}|~{3,})/.test(line)) { inFence = !inFence; continue; }
      if (inFence) continue;
      var hm = line.match(/^(#{1,6})\s+(.+?)\s*#*\s*$/);
      if (hm) {
        var level = hm[1].length;
        var title = hm[2]
          .replace(/<[^<]*>/g, '')
          .replace(/%%SF_[A-Z_]+_\d+%%/g, '')
          .replace(/`([^`]*)`/g, '$1')
          // 只剥离成对强调标记；词内下划线（foo_bar）按 CommonMark 原样保留给 slugify 折成连字符。
          .replace(/(^|[\s(])_([^_]+)_($|[\s).,!?:;，。！？：；）])/g, '$1$2$3')
          .replace(/[*~]/g, '')
          .trim();
        var idx = headings.length;
        var baseSlug = slugify(title) || 'heading';
        var slug = baseSlug;
        var duplicate = 2;
        while (usedSlugs[slug]) slug = baseSlug + '-' + (duplicate++);
        usedSlugs[slug] = true;
        headings.push({
          index: idx,
          id: 'h-' + idx + '-' + slug,
          slug: slug,
          level: level,
          text: title || ('第 ' + (idx + 1) + ' 节'),
          chapterNumber: 0,
          chunkIndex: -1,
          el: null,
          tickEl: null
        });
      }
    }

    // 章级：优先 H1；若通篇无 H1，则取 H2
    var h1Count = headings.filter(function (h) { return h.level === 1; }).length;
    var chapterLevel = h1Count > 0 ? 1 : (headings.some(function (h) { return h.level === 2; }) ? 2 : 0);
    var chapters = [];
    var cnum = 0;
    headings.forEach(function (h) {
      if (chapterLevel && h.level === chapterLevel) {
        cnum++;
        h.chapterNumber = cnum;
        chapters.push(h);
      }
    });

    // 分块
    var chunks = [];
    var curLines = [];
    var curLen = 0;
    var fIn = false;
    var fch = '', flen = 0;

    function flush() {
      while (curLines.length && !curLines[0].trim()) curLines.shift();
      while (curLines.length && !curLines[curLines.length - 1].trim()) curLines.pop();
      if (!curLines.length) { curLines = []; curLen = 0; return; }
      var cmd = curLines.join('\n');
      var firstLevel = 0;
      for (var k = 0; k < curLines.length; k++) {
        var mh = curLines[k].match(/^(#{1,6})\s+/);
        if (mh) { firstLevel = mh[1].length; break; }
      }
      var textChars = estimateChars(cmd);
      chunks.push({
        index: chunks.length,
        md: cmd,
        textChars: textChars,
        estPx: estimateChunkHeight(cmd),
        startsH1: firstLevel === 1,
        isFirst: chunks.length === 0,
        isFootnotes: false,
        headingStartIdx: -1,
        headingCount: 0,
        el: null,
        rendered: false
      });
      curLines = [];
      curLen = 0;
    }

    for (var li = 0; li < lines.length; li++) {
      var ln = lines[li];
      var t = ln.trim();
      if (fIn) {
        curLines.push(ln); curLen += ln.length;
        if (t && t.charAt(0) === fch) {
          var rl = 0; while (rl < t.length && t.charAt(rl) === fch) rl++;
          if (rl >= flen && /^(`+|~+)\s*$/.test(t)) fIn = false;
        }
        continue;
      }
      var fo = ln.match(/^ {0,3}(`{3,}|~{3,})/);
      if (fo) {
        fIn = true; fch = fo[1].charAt(0); flen = fo[1].length;
        curLines.push(ln); curLen += ln.length;
        continue;
      }
      var hm2 = ln.match(/^(#{1,2})\s+/);
      if (hm2) {
        flush();
        curLines.push(ln); curLen += ln.length;
        continue;
      }
      if (!t) {
        curLines.push(ln); curLen += ln.length;
        if (curLen > MAX_CHUNK_CHARS) {
          var next = '';
          for (var nx = li + 1; nx < lines.length; nx++) { if (lines[nx].trim()) { next = lines[nx]; break; } }
          var continues = next && /^(\s{2,}|\t|[-*+]\s|\d+[.)]\s|>|\|)/.test(next);
          if (!continues) flush();
        }
        continue;
      }
      curLines.push(ln); curLen += ln.length;
    }
    flush();

    // 每个块内的标题归属（按顺序、忽略围栏）
    var hCursor = 0;
    for (var ci = 0; ci < chunks.length; ci++) {
      var c = chunks[ci];
      c.headingStartIdx = hCursor;
      var clines = c.md.split('\n');
      var inF2 = false, cnt = 0;
      for (var j = 0; j < clines.length; j++) {
        var cl = clines[j];
        if (/^ {0,3}(`{3,}|~{3,})/.test(cl)) { inF2 = !inF2; continue; }
        if (inF2) continue;
        if (/^(#{1,6})\s+/.test(cl)) {
          if (hCursor < headings.length) {
            headings[hCursor].chunkIndex = ci;
            hCursor++;
            cnt++;
          }
        }
      }
      c.headingCount = cnt;
    }

    return { headings: headings, chapters: chapters, chunks: chunks, chapterLevel: chapterLevel };
  }

  /* ======================================================================
     Markdown → 已净化、已增强的 DOM
     ====================================================================== */
  function markedHtml(md) {
    if (global.marked && typeof global.marked.parse === 'function') {
      try {
        var res = global.marked.parse(String(md || ''), { gfm: true, breaks: false });
        if (typeof res === 'string') return res;
        return String(res);
      } catch (e) { /* fall through */ }
    }
    return '<p>' + esc(md) + '</p>';
  }

  function katexHtml(tex, display) {
    var src = String(tex == null ? '' : tex);
    if (global.katex && typeof global.katex.renderToString === 'function') {
      try {
        return global.katex.renderToString(src, {
          displayMode: !!display,
          throwOnError: false,
          strict: 'ignore',
          output: 'htmlAndMathml',
          trust: false
        });
      } catch (e) { /* fall through */ }
    }
    return '<span class="sf-math-error">' + esc(src) + '</span>';
  }

  function findChunkForHeading(h) {
    if (!h) return null;
    if (h.chunkIndex >= 0 && state.chunks[h.chunkIndex]) return state.chunks[h.chunkIndex];
    return null;
  }

  /* ---------- Callout ---------- */
  function buildCallout(callout) {
    var aside = DOCUMENT.createElement('aside');
    aside.className = 'sf-callout';
    aside.setAttribute('data-type', callout.type);

    var title = DOCUMENT.createElement('div');
    title.className = 'sf-callout__title';
    var icon = DOCUMENT.createElement('span');
    icon.style.display = 'inline-flex';
    icon.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true">' +
      (CALLOUT_ICONS[callout.type] || CALLOUT_ICONS.note) + '</svg>';
    var label = DOCUMENT.createElement('span');
    label.textContent = callout.title || CALLOUT_TYPES[callout.type] || '笔记';
    title.appendChild(icon);
    title.appendChild(label);

    if (callout.fold) {
      aside.classList.add('sf-callout--foldable');
      title.setAttribute('role', 'button');
      title.setAttribute('tabindex', '0');
      var expanded = callout.fold === 'open';
      title.setAttribute('aria-expanded', expanded ? 'true' : 'false');
      if (!expanded) aside.classList.add('is-collapsed');
      var chev = DOCUMENT.createElement('span');
      chev.className = 'sf-callout__chevron';
      chev.setAttribute('aria-hidden', 'true');
      chev.innerHTML = '<svg viewBox="0 0 24 24"><path d="m6 9 6 6 6-6"/></svg>';
      title.appendChild(chev);
    }

    var body = DOCUMENT.createElement('div');
    body.className = 'sf-callout__body';
    if (callout.inner) {
      var innerRoot = parseMarkdownToRoot(callout.inner, { nested: true });
      while (innerRoot.firstChild) body.appendChild(innerRoot.firstChild);
    }
    aside.appendChild(title);
    aside.appendChild(body);
    return aside;
  }

  function buildDefList(def) {
    var dl = DOCUMENT.createElement('dl');
    dl.className = 'sf-deflist';
    var dt = DOCUMENT.createElement('dt');
    var termRoot = parseMarkdownToRoot(def.term, { nested: true });
    while (termRoot.firstChild) dt.appendChild(termRoot.firstChild);
    dl.appendChild(dt);
    def.defs.forEach(function (d) {
      var dd = DOCUMENT.createElement('dd');
      var defRoot = parseMarkdownToRoot(d, { nested: true });
      while (defRoot.firstChild) dd.appendChild(defRoot.firstChild);
      dl.appendChild(dd);
    });
    return dl;
  }

  /* ---------- 图片：四模式 + SVG 三级放行 ---------- */
  function makeImgPlaceholder(kind, message, enableAction) {
    var card = DOCUMENT.createElement('div');
    card.className = 'sf-img-placeholder';
    card.setAttribute('data-kind', kind || 'blocked');
    var text = DOCUMENT.createElement('span');
    text.className = 'sf-img-placeholder__text';
    text.textContent = message;
    card.appendChild(text);
    if (enableAction) {
      var btn = DOCUMENT.createElement('button');
      btn.type = 'button';
      btn.className = 'sf-ext-img-enable';
      btn.setAttribute('data-sf-ext-enable', '1');
      btn.textContent = '显示外链图片';
      card.appendChild(btn);
    }
    return card;
  }
  function replaceImgWithPlaceholder(img, kind, message, enableAction) {
    var card = makeImgPlaceholder(kind, message, enableAction);
    if (img && img.parentNode) img.parentNode.replaceChild(card, img);
    return card;
  }
  function wrapImageElement(img) {
    img.setAttribute('loading', 'lazy');
    img.setAttribute('decoding', 'async');
    img.setAttribute('data-sf-media', 'image');
    var parent = img.parentNode;
    if (parent && parent.nodeName === 'P' && parent.childNodes.length === 1) {
      var fig = DOCUMENT.createElement('figure');
      fig.className = 'sf-figure';
      parent.parentNode.insertBefore(fig, parent);
      fig.appendChild(img);
      if (parent.parentNode) parent.parentNode.removeChild(parent);
    }
  }
  function isDynamicSvgText(text) {
    if (!text) return false;
    return /<\s*(script|animate|animatetransform|animatemotion|set|foreignobject|iframe|object|embed|handler|listener)\b|on[a-z]+\s*=|javascript\s*:|vbscript\s*:|<!ENTITY|<!DOCTYPE[^>]*\[|<\?xml-stylesheet/i.test(text);
  }
  function sanitizeExternalSvg(text) {
    if (!text || text.length > 2 * 1024 * 1024) return { ok: false, reason: 'too_large' };
    if (isDynamicSvgText(text)) return { ok: false, reason: 'dynamic' };
    // 拒绝外链资源引用（追踪像素 / 远程样式）
    if (/(?:href|src)\s*=\s*["']\s*(?:https?:)?\/\//i.test(text) || /url\(\s*["']?\s*(?:https?:)?\/\//i.test(text)) {
      return { ok: false, reason: 'external_ref' };
    }
    if (!global.DOMPurify || typeof global.DOMPurify.sanitize !== 'function') return { ok: false, reason: 'no_sanitizer' };
    var clean = '';
    try {
      clean = global.DOMPurify.sanitize(text, {
        USE_PROFILES: { svg: true, svgFilters: true },
        FORBID_TAGS: ['script', 'foreignObject', 'iframe', 'object', 'embed', 'animate', 'animateTransform', 'animateMotion', 'set', 'handler', 'listener'],
        FORBID_ATTR: ['onload', 'onerror', 'onclick', 'onmouseover', 'onfocus', 'onbegin', 'onend', 'onrepeat'],
        ALLOW_DATA_ATTR: false
      });
    } catch (e) { return { ok: false, reason: 'sanitize_error' }; }
    if (!/<svg[\s>]/i.test(clean || '') || isDynamicSvgText(clean)) return { ok: false, reason: 'invalid_or_dynamic' };
    if (!/xmlns\s*=/.test(clean)) clean = clean.replace(/<svg/i, '<svg xmlns="http://www.w3.org/2000/svg"');
    return { ok: true, svg: clean };
  }
  function requestExternalSvg(img, src, alt) {
    var id = 'svg' + (++state.svgSeq);
    img.setAttribute('data-ext-svg', id);
    img.setAttribute('data-sf-alt', alt || '');
    img.setAttribute('data-sf-src', src);
    img.classList.add('sf-img-pending');
    state.pendingSvg[id] = { img: img, alt: alt, url: src };
    var payload = { id: id, url: src };
    var handled = bridgeEmit('onExternalSvgRequest', payload);
    if (!handled) {
      if (typeof global.fetch === 'function') {
        global.fetch(src, { cache: 'no-store', credentials: 'omit', referrerPolicy: 'no-referrer' })
          .then(function (r) { if (!r.ok) throw new Error('HTTP ' + r.status); return r.text(); })
          .then(function (t) { receiveExternalSvg(id, 'ok', t); })
          .catch(function (e) { receiveExternalSvg(id, 'error', String(e && e.message || e)); });
      } else {
        receiveExternalSvg(id, 'error', 'fetch unavailable');
      }
    }
  }
  function receiveExternalSvg(id, status, payload) {
    var pending = state.pendingSvg && state.pendingSvg[id];
    if (!pending) return false;
    delete state.pendingSvg[id];
    var img = pending.img;
    if (!img || !img.isConnected) return false;
    if (status !== 'ok') {
      var msg = status === 'dynamic' ? '外链动态 SVG 已拦截（含脚本或动画）'
        : status === 'blocked' ? '外链 SVG 已被安全策略拦截'
        : '外链 SVG 加载失败';
      replaceImgWithPlaceholder(img, status || 'blocked', msg + (pending.alt ? ' · ' + pending.alt : ''));
      return false;
    }
    var result = sanitizeExternalSvg(String(payload || ''));
    if (!result.ok) {
      var failMsg = result.reason === 'dynamic' || result.reason === 'invalid_or_dynamic'
        ? '外链动态 SVG 已拦截（含脚本或动画）'
        : result.reason === 'external_ref' ? '外链 SVG 引用了远程资源，已拦截'
        : '外链 SVG 未能通过净化，已拦截';
      replaceImgWithPlaceholder(img, 'blocked', failMsg + (pending.alt ? ' · ' + pending.alt : ''));
      return false;
    }
    img.classList.remove('sf-img-pending');
    img.setAttribute('src', 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(result.svg));
    img.setAttribute('referrerpolicy', 'no-referrer');
    img.setAttribute('data-sf-ext-img', '1');
    img.setAttribute('data-sf-svg-level', 'external-static-sanitized');
    img.setAttribute('data-sf-media', 'image');
    return true;
  }
  function applyImagePolicy(root) {
    var externalAllowed = !!state.options.externalImages;
    var assetBase = state.options.assetBase || '';
    toArray(root.querySelectorAll('img')).forEach(function (img) {
      if (img.closest('.sf-diagram, .sf-lightbox, .sf-fn-sheet')) return;
      var rawSrc = img.getAttribute('data-sf-raw-src');
      var src = (rawSrc || img.getAttribute('src') || '').trim();
      var alt = img.getAttribute('alt') || '';
      if (rawSrc) img.removeAttribute('data-sf-raw-src');
      if (!src) {
        replaceImgWithPlaceholder(img, 'missing', '图片地址为空' + (alt ? ' · ' + alt : ''));
        return;
      }
      if (/^data:image\//i.test(src)) {
        if (/^data:image\/svg\+xml/i.test(src)) {
          var rawSvg = '';
          try { rawSvg = /;base64,/i.test(src) ? atob(src.split(',').pop()) : decodeURIComponent(src.split(',').pop()); } catch (e) { rawSvg = ''; }
          if (rawSvg && isDynamicSvgText(rawSvg)) {
            replaceImgWithPlaceholder(img, 'blocked', '内嵌动态 SVG 已拦截（含脚本或动画）');
            return;
          }
          img.setAttribute('data-sf-svg-level', 'embedded-static');
        }
        wrapImageElement(img);
        return;
      }
      if (/^https?:\/\//i.test(src)) {
        if (!/^https:\/\//i.test(src)) {
          replaceImgWithPlaceholder(img, 'insecure', '仅支持 HTTPS 外链图片' + (alt ? ' · ' + alt : ''));
          return;
        }
        if (!externalAllowed) {
          replaceImgWithPlaceholder(img, 'off', '外链图片已关闭' + (alt ? ' · ' + alt : ''), true);
          return;
        }
        if (/\.svg(?:[?#]|$)/i.test(src)) {
          requestExternalSvg(img, src, alt);
          return;
        }
        img.setAttribute('src', src);
        img.setAttribute('referrerpolicy', 'no-referrer');
        img.setAttribute('data-sf-ext-img', '1');
        img.addEventListener('error', function () {
          if (img.isConnected) replaceImgWithPlaceholder(img, 'error', '外链图片加载失败' + (alt ? ' · ' + alt : ''));
        });
        wrapImageElement(img);
        return;
      }
      if (/^\/\//.test(src) || (/^[a-z][a-z0-9+.-]*:/i.test(src))) {
        replaceImgWithPlaceholder(img, 'blocked', '不支持的图片地址协议' + (alt ? ' · ' + alt : ''));
        return;
      }
      // 相对路径：ZIP 包 / SAF Vault 文件夹 → 快照 assets 目录
      var relRaw = src;
      var parts = relRaw.replace(/\\/g, '/').split('#')[0].split('?')[0].split('/')
        .filter(function (p) { return p && p !== '.'; });
      if (!parts.length || parts.some(function (p) { return p === '..'; })) {
        replaceImgWithPlaceholder(img, 'blocked', '图片相对路径不安全，已拦截' + (alt ? ' · ' + alt : ''));
        return;
      }
      var rel = parts.join('/');
      if (assetBase) {
        img.setAttribute('src', assetBase.replace(/\/?$/, '/') + parts.map(encodeURIComponent).join('/'));
      }
      if (/\.svg(?:[?#]|$)/i.test(rel)) {
        img.setAttribute('data-sf-svg-level', 'local-static');
        img.addEventListener('error', function () {
          if (img.isConnected) replaceImgWithPlaceholder(img, 'blocked', 'SVG 无法显示（可能含动态脚本或文件缺失）' + (alt ? ' · ' + alt : ''));
        });
      }
      wrapImageElement(img);
    });
  }

  /* ---------- 代码块 / 流程图 ---------- */
  function highlightCodeEl(codeEl, lang) {
    if (!global.hljs || typeof global.hljs.highlight !== 'function') return;
    var raw = codeEl.textContent || '';
    var resolved = resolveHljsLang(lang);
    try {
      if (resolved && global.hljs.getLanguage(resolved)) {
        var out = global.hljs.highlight(raw, { language: resolved, ignoreIllegals: true });
        codeEl.innerHTML = out.value;
        codeEl.className = 'hljs language-' + resolved;
      } else {
        codeEl.textContent = raw;
        codeEl.className = 'hljs';
      }
    } catch (e) {
      codeEl.textContent = raw;
      codeEl.className = 'hljs';
    }
  }

  function makeDiagram(pre, src) {
    var fig = DOCUMENT.createElement('figure');
    fig.className = 'sf-diagram';
    fig.setAttribute('data-sf-diagram', '1');

    var bar = DOCUMENT.createElement('div');
    bar.className = 'sf-diagram-bar';
    var kind = DOCUMENT.createElement('span');
    kind.className = 'sf-diagram-kind';
    kind.textContent = '流程图';
    var hint = DOCUMENT.createElement('span');
    hint.className = 'sf-diagram-hint';
    hint.textContent = '点按全屏';
    bar.appendChild(kind);
    bar.appendChild(hint);

    var canvas = DOCUMENT.createElement('div');
    canvas.className = 'sf-diagram-canvas';
    fig.appendChild(bar);
    fig.appendChild(canvas);
    pre.parentNode.replaceChild(fig, pre);

    try {
      if (!global.pele || typeof global.pele.mount !== 'function') throw new Error('Pele 未加载');
      canvas.innerHTML = '';
      global.pele.mount(canvas, src);
      var svg = canvas.querySelector('svg');
      if (!svg) throw new Error('流程图渲染结果为空');
      svg.setAttribute('data-pele-svg', '1');
      svg.setAttribute('role', 'img');
      svg.setAttribute('aria-label', '流程图');
      svg.classList.add('sf-pele-svg');
      fig.setAttribute('data-rendered', '1');
    } catch (e) {
      fig.setAttribute('data-render-error', '1');
      canvas.innerHTML = '';
      var fb = DOCUMENT.createElement('pre');
      fb.className = 'sf-code-fallback';
      fb.textContent = '流程图渲染失败：' + (e && e.message ? e.message : e) + '\n\n' + src;
      canvas.appendChild(fb);
    }
    return fig;
  }

  function enhanceCodePre(pre) {
    var code = pre.querySelector('code');
    var cls = (code && code.className) || '';
    var reg = String(cls).match(/(?:language|lang)-([\w+#.-]+)/i);
    var lang = reg ? reg[1].toLowerCase() : '';
    var src = code ? (code.textContent || '') : (pre.textContent || '');

    if (lang === 'mermaid' || (!lang && /^(flowchart|graph)\s+(TD|TB|LR|RL|BT)\b/.test(src.trim()))) {
      return makeDiagram(pre, src.trim());
    }

    var wrapper = DOCUMENT.createElement('div');
    wrapper.className = 'sf-code';
    wrapper.setAttribute('data-lang', lang || 'text');
    var bar = DOCUMENT.createElement('div');
    bar.className = 'sf-code-bar';
    var label = DOCUMENT.createElement('span');
    label.className = 'sf-code-lang';
    label.textContent = langLabel(lang);
    var btn = DOCUMENT.createElement('button');
    btn.type = 'button';
    btn.className = 'sf-copy-btn';
    btn.setAttribute('data-sf-copy', '1');
    btn.setAttribute('aria-label', '复制代码');
    btn.textContent = '复制';
    bar.appendChild(label);
    bar.appendChild(btn);

    pre.parentNode.insertBefore(wrapper, pre);
    wrapper.appendChild(bar);
    wrapper.appendChild(pre);

    if (code) highlightCodeEl(code, lang);
    return wrapper;
  }

  /* ---------- 公式占位符替换 ---------- */
  function replaceMathInTree(root) {
    if (!root) return;
    // 块级：<p>%%SF_MATH_B_n%%</p>
    toArray(root.querySelectorAll('p')).forEach(function (p) {
      if (p.closest('.sf-code, pre, .sf-math-block')) return;
      var txt = (p.textContent || '').trim();
      var m = txt.match(/^%%SF_MATH_B_(\d+)%%$/);
      if (!m) return;
      var blk = state.mathBlocks[Number(m[1])];
      if (!blk) return;
      var div = DOCUMENT.createElement('div');
      div.className = 'sf-math-block';
      div.setAttribute('data-math-index', m[1]);
      div.innerHTML = katexHtml(blk.tex, true);
      if (div.querySelector('.katex-error')) div.classList.add('is-error');
      p.parentNode.replaceChild(div, p);
    });

    // 行内：文本节点中的 %%SF_MATH_I_n%%
    var walker = DOCUMENT.createTreeWalker(root, NodeFilter.SHOW_TEXT, {
      acceptNode: function (node) {
        if (!/%%SF_MATH_[BI]_\d+%%/.test(node.nodeValue || '')) return NodeFilter.FILTER_SKIP;
        var p = node.parentNode;
        while (p && p !== root) {
          var tag = p.nodeName;
          if (tag === 'CODE' || tag === 'PRE' || tag === 'SCRIPT' || tag === 'STYLE' || tag === 'SVG' || tag === 'MATH' || tag === 'TEXTAREA') return NodeFilter.FILTER_REJECT;
          if (p.classList && (p.classList.contains('katex') || p.classList.contains('sf-math-block') || p.classList.contains('sf-diagram'))) return NodeFilter.FILTER_REJECT;
          p = p.parentNode;
        }
        return NodeFilter.FILTER_ACCEPT;
      }
    });
    var nodes = [];
    var n;
    while ((n = walker.nextNode())) nodes.push(n);
    nodes.forEach(function (node) {
      var text = node.nodeValue || '';
      var re = /%%SF_MATH_([BI])_(\d+)%%/g;
      var frag = DOCUMENT.createDocumentFragment();
      var last = 0, m;
      while ((m = re.exec(text))) {
        if (m.index > last) frag.appendChild(DOCUMENT.createTextNode(text.slice(last, m.index)));
        var blk = state.mathBlocks[Number(m[2])];
        var span = DOCUMENT.createElement('span');
        span.className = 'sf-math-inline';
        if (m[1] === 'B') span.setAttribute('data-display', '1');
        span.innerHTML = blk ? katexHtml(blk.tex, m[1] === 'B') : '';
        if (span.querySelector('.katex-error')) span.classList.add('is-error');
        last = m.index + m[0].length;
        // 行内公式后紧跟的句读标点与公式同组不换行，避免句号掉到下一行变孤点
        var pm = text.slice(last).match(/^[。，、；：？！,.;:!?）)】」』》]{1,2}/);
        if (pm) {
          var tail = DOCUMENT.createElement('span');
          tail.className = 'sf-math-tail';
          tail.appendChild(span);
          tail.appendChild(DOCUMENT.createTextNode(pm[0]));
          frag.appendChild(tail);
          last += pm[0].length;
        } else {
          frag.appendChild(span);
        }
      }
      if (last < text.length) frag.appendChild(DOCUMENT.createTextNode(text.slice(last)));
      node.parentNode.replaceChild(frag, node);
    });
  }

  function removeTextToken(root, token) {
    if (!root || !token) return;
    var walker = DOCUMENT.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
    var nodes = [], n;
    while ((n = walker.nextNode())) { if ((n.nodeValue || '').indexOf(token) >= 0) nodes.push(n); }
    nodes.forEach(function (node) {
      node.nodeValue = (node.nodeValue || '').replace(token, '').replace(/ {2,}/g, ' ');
    });
  }

  /* ---------- 主增强管线（在已净化的 DOM 上编程式加壳） ---------- */
  function enhanceTree(root, opts) {
    opts = opts || {};

    // 1) Callout / 定义列表占位段落
    toArray(root.querySelectorAll('p')).forEach(function (p) {
      if (p.closest('.sf-code, .sf-diagram, .sf-callout, .sf-deflist')) return;
      var txt = (p.textContent || '').trim();
      var m = txt.match(/^%%SF_CALLOUT_(\d+)%%$/);
      if (m) {
        var co = state.callouts[Number(m[1])];
        if (co) p.parentNode.replaceChild(buildCallout(co), p);
        return;
      }
      var dm = txt.match(/^%%SF_DEFLIST_(\d+)%%$/);
      if (dm) {
        var def = state.defLists[Number(dm[1])];
        if (def) p.parentNode.replaceChild(buildDefList(def), p);
      }
    });

    // 2) 标题：分配稳定 id / 章号 / 锚点引用
    var headingEls = toArray(root.querySelectorAll('h1, h2, h3, h4, h5, h6'));
    if (opts.chunk && !opts.nested) {
      var c = opts.chunk;
      for (var hi = 0; hi < headingEls.length; hi++) {
        var hEl = headingEls[hi];
        var entry = state.headings[c.headingStartIdx + hi];
        if (!entry) continue;
        hEl.id = entry.id;
        hEl.setAttribute('data-sf-heading-index', String(entry.index));
        if (entry.level === 1 && entry.chapterNumber) {
          hEl.setAttribute('data-chapter-num', String(entry.chapterNumber));
        }
        entry.el = hEl;
      }
    } else if (opts.nested) {
      // 嵌套内容里的标题不占大纲，给个局部 id 方便无跳转
      headingEls.forEach(function (el, i) { if (!el.id) el.id = 'sub-' + i; });
    }

    // 3) 任务清单复选框 → 可点击真交互按钮（状态可持久化）
    toArray(root.querySelectorAll('input')).forEach(function (inp) {
      if (inp.type === 'checkbox') {
        var li = inp.closest('li');
        var taskId = -1;
        if (li) {
          var tokenMatch = (li.textContent || '').match(/%%SF_TASK_(\d+)%%/);
          if (tokenMatch) {
            taskId = Number(tokenMatch[1]);
            removeTextToken(li, '%%SF_TASK_' + taskId + '%%');
          }
        }
        var def = taskId >= 0 ? state.taskDefs[taskId] : null;
        var checked = (inp.checked || inp.hasAttribute('checked'));
        if (def && def.key && state.taskStates && Object.prototype.hasOwnProperty.call(state.taskStates, def.key)) {
          checked = !!state.taskStates[def.key];
        } else if (taskId >= 0 && state.taskStates && Object.prototype.hasOwnProperty.call(state.taskStates, String(taskId))) {
          checked = !!state.taskStates[String(taskId)];
        }
        var btn = DOCUMENT.createElement('button');
        btn.type = 'button';
        btn.className = 'sf-task';
        btn.setAttribute('role', 'checkbox');
        btn.setAttribute('data-checked', checked ? '1' : '0');
        btn.setAttribute('aria-checked', checked ? 'true' : 'false');
        if (taskId >= 0) {
          btn.setAttribute('data-sf-task', String(taskId));
          btn.setAttribute('aria-label', (checked ? '已完成：' : '未完成：') + (def && def.text ? shorten(def.text, 40) : '任务'));
        } else {
          btn.setAttribute('data-sf-task', '-1');
          btn.setAttribute('aria-label', checked ? '已完成' : '未完成');
        }
        if (li) li.classList.add('sf-task-item');
        inp.parentNode.replaceChild(btn, inp);
      } else if (inp.parentNode) {
        inp.parentNode.removeChild(inp);
      }
    });

    // 4) 表格包一层横向滚动容器
    toArray(root.querySelectorAll('table')).forEach(function (tbl) {
      if (tbl.parentNode && tbl.parentNode.classList && tbl.parentNode.classList.contains('sf-table-wrap')) return;
      var wrap = DOCUMENT.createElement('div');
      wrap.className = 'sf-table-wrap';
      tbl.parentNode.insertBefore(wrap, tbl);
      wrap.appendChild(tbl);
    });

    // 5) 链接分类与消毒
    toArray(root.querySelectorAll('a[href]')).forEach(function (a) {
      var href = (a.getAttribute('href') || '').trim();
      if (/^\s*(javascript|vbscript|data)\s*:/i.test(href)) {
        a.removeAttribute('href');
        return;
      }
      if (href.charAt(0) === '#') {
        if (a.classList.contains('sf-fnref') || /^#fn-\d+$/.test(href)) {
          a.classList.add('sf-fnref');
          var fm = href.match(/^#fn-(\d+)$/);
          if (fm) {
            a.setAttribute('data-sf-fn', fm[1]);
            a.setAttribute('aria-label', '脚注 ' + fm[1]);
          }
        } else {
          a.classList.add('sf-link-anchor');
          a.setAttribute('data-sf-anchor', href.slice(1));
        }
      } else if (/^https?:\/\//i.test(href) || /^(mailto:|tel:)/i.test(href)) {
        a.classList.add('sf-link-ext');
        a.setAttribute('data-sf-ext', href);
        a.setAttribute('rel', 'noopener noreferrer');
      } else {
        // 相对路径等：统一交给外部路由兜底
        a.classList.add('sf-link-ext');
        a.setAttribute('data-sf-ext', href);
        a.setAttribute('rel', 'noopener noreferrer');
      }
    });

    // 6) 图片：单文件 data / ZIP & SAF 相对路径 / 外链开关 / SVG 三级放行
    applyImagePolicy(root);

    // 7) 代码块 / 流程图（先于公式替换：代码文本里的占位符不参与公式）
    toArray(root.querySelectorAll('pre')).forEach(function (pre) {
      if (pre.closest('.sf-code, .sf-diagram')) return;
      enhanceCodePre(pre);
    });

    // 8) 公式占位符 → KaTeX
    replaceMathInTree(root);

    // 9) 其他小清理：删除空段落与列表分隔占位
    toArray(root.querySelectorAll('p')).forEach(function (p) {
      if (p.closest('.sf-code, .sf-diagram, .sf-math-block, .sf-callout')) return;
      if (p.textContent.trim() === '%%SF_LISTBREAK%%') {
        if (p.parentNode) p.parentNode.removeChild(p);
        return;
      }
      if (!p.textContent.trim() && !p.querySelector('img, br, .katex')) {
        if (p.parentNode) p.parentNode.removeChild(p);
      }
    });

    // 10) 超长无空格路径 / URL → 取消两端对齐，避免前一行只剩几个汉字被拉成巨宽间距
    var longToken = /[^\s\u3000-\u303F\u4E00-\u9FFF\uFF00-\uFFEF]{24,}/;
    toArray(root.querySelectorAll('p, li')).forEach(function (el) {
      if (el.closest('.sf-code, .sf-diagram, .sf-math-block, .sf-callout, .sf-table-wrap, pre')) return;
      if (longToken.test(el.textContent || '')) el.classList.add('sf-long-token');
    });
  }

  function parseMarkdownToRoot(md, opts) {
    var raw = markedHtml(md);
    var clean = sanitizeHtml(raw);
    var root = DOCUMENT.createElement('div');
    root.innerHTML = clean;
    enhanceTree(root, opts || {});
    return root;
  }

  /* ======================================================================
     分块渲染与水合
     ====================================================================== */
  function renderChunkContent(c) {
    if (c.isFootnotes) {
      var sec = DOCUMENT.createElement('section');
      sec.className = 'footnotes';
      sec.id = 'footnotes';
      var ol = DOCUMENT.createElement('ol');
      state.footEntries.forEach(function (fe) {
        var li = DOCUMENT.createElement('li');
        li.id = 'fn-' + fe.num;
        var body = parseMarkdownToRoot(fe.md, { nested: true });
        while (body.firstChild) li.appendChild(body.firstChild);
        ol.appendChild(li);
      });
      sec.appendChild(ol);
      return sec;
    }
    var root = parseMarkdownToRoot(c.md, { chunk: c });
    var frag = DOCUMENT.createDocumentFragment();
    while (root.firstChild) frag.appendChild(root.firstChild);
    return frag;
  }

  function hydrateChunk(idx) {
    var c = state.chunks[idx];
    if (!c || c.rendered) return;
    c.rendered = true;
    var node;
    try {
      node = renderChunkContent(c);
    } catch (e) {
      node = DOCUMENT.createElement('pre');
      node.className = 'sf-code-fallback';
      node.textContent = '渲染失败：' + (e && e.message ? e.message : e);
      if (global.console && console.error) console.error('[md-engine] chunk render failed:', e);
    }
    while (c.el.firstChild) c.el.removeChild(c.el.firstChild);
    c.el.appendChild(node);
    c.el.setAttribute('data-rendered', '1');
    scheduleLayoutRefresh();
  }

  function hydrateInitial() {
    var targetBottom = (global.innerHeight || 844) * 2.4;
    for (var i = 0; i < state.chunks.length; i++) {
      hydrateChunk(i);
      var c = state.chunks[i];
      if (c.el.getBoundingClientRect().bottom + getScrollY() >= targetBottom) break;
      if (i > 24) break;
    }
  }

  function setupObserver() {
    if (state.observer) { state.observer.disconnect(); state.observer = null; }
    if (!('IntersectionObserver' in global)) return;
    var io = new IntersectionObserver(function (entries) {
      var pending = [];
      entries.forEach(function (en) {
        if (en.isIntersecting) {
          pending.push(Number(en.target.getAttribute('data-chunk')));
          io.unobserve(en.target);
        }
      });
      if (!pending.length) return;
      // 每帧最多水合 2 块，避免长任务
      var run = function () {
        var a = pending.shift();
        if (a != null) hydrateChunk(a);
        if (pending.length) {
          if (global.requestIdleCallback) global.requestIdleCallback(run, { timeout: 200 });
          else global.setTimeout(run, 16);
        }
      };
      if (global.requestIdleCallback) global.requestIdleCallback(run, { timeout: 200 });
      else global.setTimeout(run, 0);
    }, { root: null, rootMargin: '140% 0px 140% 0px', threshold: 0 });
    state.chunks.forEach(function (c, i) {
      if (!c.rendered) io.observe(c.el);
    });
    state.observer = io;
  }

  /* ======================================================================
     布局测量 / 刻度轨 / 顶部微字
     ====================================================================== */
  function getScrollY() {
    return global.pageYOffset || DOCUMENT.documentElement.scrollTop || DOCUMENT.body.scrollTop || 0;
  }
  function getViewportH() {
    return global.innerHeight || DOCUMENT.documentElement.clientHeight || 844;
  }
  function getDocH() {
    return Math.max(DOCUMENT.body.scrollHeight, DOCUMENT.documentElement.scrollHeight);
  }
  function getMaxScroll() {
    return Math.max(1, getDocH() - getViewportH());
  }
  function getScrollRatio() {
    return clamp(getScrollY() / getMaxScroll(), 0, 1);
  }

  function getHeadingY(h) {
    if (!h) return 0;
    var c = findChunkForHeading(h);
    if (!c || !c.el) return 0;
    if (h.el && h.el.isConnected) {
      var r = h.el.getBoundingClientRect();
      return r.top + getScrollY();
    }
    var base = c.el.getBoundingClientRect().top + getScrollY();
    if (c.startsH1 && !c.isFirst) base += 121; // ::before 留白收束线 + margin
    else if (c.isFirst) base += 6;
    return base;
  }

  function refreshLayout() {
    if (!state.flow) return;
    var docH = getDocH();
    var vh = getViewportH();
    var ticks = [];
    state.headings.forEach(function (h) {
      if (h.level > 2) return;
      var y = getHeadingY(h);
      var ratio = clamp(y / Math.max(1, docH), 0, 1);
      ticks.push({ heading: h, y: y, ratio: ratio });
      if (h.tickEl) h.tickEl.style.top = (ratio * 100).toFixed(3) + '%';
    });
    state.ticks = ticks;
    state.layout = { docH: docH, vh: vh, ticks: ticks };
  }

  function scheduleLayoutRefresh() {
    if (state.layoutScheduled) return;
    state.layoutScheduled = true;
    global.requestAnimationFrame(function () {
      state.layoutScheduled = false;
      refreshLayout();
      applyPin();
      updateScrollUi(true);
    });
  }

  // 恢复进度后短暂钉住目标块：附近分块懒水合导致高度变化时保持视线不漂移
  function clearPin() {
    state.pin = null;
    if (state.pinTimer) { global.clearTimeout(state.pinTimer); state.pinTimer = null; }
  }
  function setPin(el, topPx) {
    clearPin();
    if (!el || !el.isConnected) return;
    state.pin = { el: el, top: topPx };
    state.pinTimer = global.setTimeout(function () {
      state.pin = null;
      state.pinTimer = null;
    }, 1800);
  }
  function applyPin() {
    if (!state.pin) return;
    var el = state.pin.el;
    if (!el || !el.isConnected) { clearPin(); return; }
    var cur = el.getBoundingClientRect().top;
    var delta = cur - state.pin.top;
    if (Math.abs(delta) > 1.5) {
      var next = getScrollY() + delta;
      global.scrollTo(0, Math.max(0, next));
    }
  }

  function findChapterForLine(lineY) {
    var chapters = state.chapters;
    if (!chapters.length) return null;
    // 用布局缓存里的 y（若有），否则即时读取
    var active = chapters[0];
    for (var i = 0; i < chapters.length; i++) {
      var h = chapters[i];
      var y = 0;
      var found = false;
      for (var k = 0; k < state.ticks.length; k++) {
        if (state.ticks[k].heading === h) { y = state.ticks[k].y; found = true; break; }
      }
      if (!found) y = getHeadingY(h);
      if (y <= lineY) active = h; else break;
    }
    return active;
  }

  function findSectionForLine(lineY) {
    var best = null;
    for (var i = 0; i < state.ticks.length; i++) {
      if (state.ticks[i].y <= lineY) best = state.ticks[i].heading; else break;
    }
    if (best) return best;
    return state.chapters.length ? state.chapters[0] : null;
  }

  function headingLabel(h) {
    if (!h) return '';
    if (h.level === state.chapterLevel && h.chapterNumber) return '§' + h.chapterNumber + ' ' + h.text;
    // H2：找所属章
    var parent = null;
    for (var i = state.chapters.length - 1; i >= 0; i--) {
      if (state.chapters[i].index <= h.index) { parent = state.chapters[i]; break; }
    }
    var prefix = parent && parent.chapterNumber ? ('§' + parent.chapterNumber + ' · ') : '';
    return prefix + h.text;
  }

  function remainingMinutes(ratio) {
    var remainChars = state.totalChars * (1 - clamp(ratio, 0, 1));
    if (remainChars < READING_SPEED * 0.22) return '即将读完';
    return '约剩 ' + Math.max(1, Math.round(remainChars / READING_SPEED)) + ' 分钟';
  }

  function updateTopHint(activeSection, ratio) {
    var hint = state.overlays && state.overlays.topHint;
    if (!hint) return;
    var sy = getScrollY();
    var show = sy > 96 && activeSection;
    if (!show) {
      hint.classList.remove('is-visible');
      return;
    }
    var secText = headingLabel(activeSection);
    var timeText = remainingMinutes(ratio);
    var key = secText + '|' + timeText;
    if (key !== state.lastHintKey) {
      state.lastHintKey = key;
      while (hint.firstChild) hint.removeChild(hint.firstChild);
      var s1 = DOCUMENT.createElement('span');
      s1.className = 'sf-tophint-sec';
      s1.textContent = secText;
      var dot = DOCUMENT.createElement('span');
      dot.className = 'sf-tophint-dot';
      dot.textContent = '·';
      var s2 = DOCUMENT.createElement('span');
      s2.textContent = timeText;
      hint.appendChild(s1);
      hint.appendChild(dot);
      hint.appendChild(s2);
    }
    hint.classList.add('is-visible');
  }

  function updateActiveTick(lineY) {
    if (!state.ticks.length) return;
    var idx = -1;
    for (var i = 0; i < state.ticks.length; i++) {
      if (state.ticks[i].y <= lineY) idx = i; else break;
    }
    if (idx === state.activeTickIdx) return;
    state.activeTickIdx = idx;
    for (var j = 0; j < state.ticks.length; j++) {
      var el = state.ticks[j].heading.tickEl;
      if (el) el.classList.toggle('is-active', j === idx);
    }
  }

  function emitRelocate(activeChapter, ratio, force) {
    var now = Date.now();
    if (!force && now - state.lastRelocateSent < 300) return;
    state.lastRelocateSent = now;
    var payload = {
      type: 'DOM_RANGE',
      value: JSON.stringify({
        scrollRatio: Number(ratio.toFixed(4)),
        headingId: activeChapter ? activeChapter.id : '',
        block: state.activeTickIdx
      }),
      percent: Number(ratio.toFixed(4)),
      chapterIndex: activeChapter ? Math.max(0, state.chapters.indexOf(activeChapter)) : 0,
      chapterTitle: activeChapter ? activeChapter.text : '',
      page: 0,
      totalPages: 0,
      remainingMinutes: Math.max(1, Math.round(state.totalChars * (1 - ratio) / READING_SPEED))
    };
    if (typeof state.options.onRelocate === 'function') {
      try { state.options.onRelocate(payload); } catch (e) { /* ignore */ }
    }
    bridgeEmit('onRelocate', payload);
  }

  function updateScrollUi(force) {
    if (!state.flow || !state.overlays) return;
    var sy = getScrollY();
    var vh = getViewportH();
    var docH = state.layout.docH || getDocH();
    var maxScroll = Math.max(1, docH - vh);
    var ratio = clamp(sy / maxScroll, 0, 1);

    // 右侧当前位置指示线
    if (state.overlays.railPos) {
      var posRatio = clamp((sy + Math.min(72, vh * 0.16)) / Math.max(1, docH), 0, 1);
      state.overlays.railPos.style.top = (posRatio * 100).toFixed(3) + '%';
    }

    var lineY = sy + 108;
    var activeChapter = findChapterForLine(lineY);
    state.activeChapter = activeChapter;
    updateActiveTick(lineY);
    var activeSection = findSectionForLine(lineY) || activeChapter;
    updateTopHint(activeSection, ratio);
    emitRelocate(activeChapter, ratio, force);
  }

  /* ======================================================================
     跳转 / 恢复 / 闪显
     ====================================================================== */
  function flashEl(el) {
    if (!el) return;
    var old = state.flashTimers.get(el);
    if (old) global.clearTimeout(old);
    el.classList.remove('sf-anchor-flash');
    // 强制重排以重启动画
    void el.offsetWidth;
    el.classList.add('sf-anchor-flash');
    var t = global.setTimeout(function () {
      el.classList.remove('sf-anchor-flash');
      state.flashTimers.delete(el);
    }, 1400);
    state.flashTimers.set(el, t);
  }

  function scrollToAndFlash(dest, targetEl, smooth, pinTop) {
    if (!smooth) {
      global.scrollTo(0, dest);
      flashEl(targetEl);
      if (pinTop != null) setPin(targetEl, pinTop);
      updateScrollUi(true);
      return;
    }
    global.scrollTo({ top: dest, behavior: 'smooth' });
    var start = (global.performance && performance.now) ? performance.now() : Date.now();
    var stable = 0;
    var done = false;
    function finish() {
      if (done) return;
      done = true;
      if (targetEl) flashEl(targetEl);
      if (pinTop != null && targetEl) setPin(targetEl, targetEl.getBoundingClientRect().top);
      updateScrollUi(true);
    }
    function tick() {
      if (done) return;
      var y = getScrollY();
      if (Math.abs(y - dest) <= 2) stable++; else stable = 0;
      var now = (global.performance && performance.now) ? performance.now() : Date.now();
      if (stable >= 3 || now - start > 1000) { finish(); return; }
      global.requestAnimationFrame(tick);
    }
    global.requestAnimationFrame(tick);
  }

  function jumpToHeading(h, opts) {
    opts = opts || {};
    if (!h) return false;
    if (!opts.keepPin) clearPin();
    var c = findChunkForHeading(h);
    if (c) hydrateChunk(c.index);
    refreshLayout();
    var y = getHeadingY(h);
    var dest = Math.max(0, y - TOP_OFFSET);
    var targetEl = h.el || (c && c.el);
    var smooth = opts.smooth !== false && !(global.matchMedia && global.matchMedia('(prefers-reduced-motion: reduce)').matches);
    if (opts.flash === false) {
      if (smooth) global.scrollTo({ top: dest, behavior: 'smooth' });
      else global.scrollTo(0, dest);
      if (opts.pin) setPin(targetEl, TOP_OFFSET);
      updateScrollUi(true);
    } else {
      scrollToAndFlash(dest, targetEl, smooth, opts.pin ? TOP_OFFSET : null);
    }
    bridgeEmit('onLinkInternal', { href: '#' + h.id, locator: { headingId: h.id, scrollRatio: Number(clamp(dest / getMaxScroll(), 0, 1).toFixed(4))} });
    return true;
  }

  function goToAnchor(idOrHash, opts) {
    opts = opts || {};
    var key = String(idOrHash == null ? '' : idOrHash).replace(/^#/, '');
    try { key = decodeURIComponent(key); } catch (e) { /* keep */ }
    if (!key) return false;

    // 标题：id / slug / 文本 三路匹配
    var h = null;
    for (var i = 0; i < state.headings.length; i++) {
      var x = state.headings[i];
      if (x.id === key || x.slug === key || x.text === key) { h = x; break; }
    }
    if (h) return jumpToHeading(h, opts);

    var el = DOCUMENT.getElementById(key);
    if (!el) {
      // 脚注位置
      if (/^fn-\d+$/.test(key)) {
        var fc = state.chunks.find(function (c) { return c.isFootnotes; });
        if (fc) hydrateChunk(fc.index);
        el = DOCUMENT.getElementById(key);
      }
    }
    if (!el) return false;
    // 若元素在未水合的块中，先找到并水合该块
    var holder = el.closest ? el.closest('.sf-chunk') : null;
    if (holder) {
      var idx = Number(holder.getAttribute('data-chunk'));
      hydrateChunk(idx);
      refreshLayout();
    }
    var rect = el.getBoundingClientRect();
    var dest = Math.max(0, rect.top + getScrollY() - TOP_OFFSET);
    scrollToAndFlash(dest, el, opts.smooth !== false);
    return true;
  }

  function restore(payload) {
    payload = payload || {};
    if (typeof payload === 'string') payload = { value: payload };
    if (payload.locator && typeof payload.locator === 'object') payload = Object.assign({}, payload.locator, payload);

    var headingId = payload.headingId || payload.heading || null;
    if (!headingId && payload.value) {
      try {
        var parsed = typeof payload.value === 'string' ? JSON.parse(payload.value) : payload.value;
        if (parsed && typeof parsed === 'object') {
          headingId = parsed.headingId || null;
          if (parsed.scrollRatio != null && payload.scrollRatio == null) payload.scrollRatio = parsed.scrollRatio;
          if (parsed.block != null && payload.block == null) payload.block = parsed.block;
        }
      } catch (e) { /* ignore */ }
    }

    if (headingId) {
      var h = null;
      for (var i = 0; i < state.headings.length; i++) {
        if (state.headings[i].id === headingId) { h = state.headings[i]; break; }
      }
      if (h) {
        jumpToHeading(h, { smooth: payload.smooth === true, flash: payload.flash !== false, pin: true });
        return true;
      }
    }

    var ratio = Number(payload.scrollRatio);
    if (isNaN(ratio)) ratio = Number(payload.percent);
    if (isNaN(ratio)) ratio = 0;
    ratio = clamp(ratio, 0, 1);

    // 先找到该比例附近的块并水合，保证滚动高度接近真实
    var destGuess = ratio * getMaxScroll();
    var targetDocY = destGuess + TOP_OFFSET + 24;
    var hit = null;
    for (var ci = 0; ci < state.chunks.length; ci++) {
      var c = state.chunks[ci];
      var top = c.el.getBoundingClientRect().top + getScrollY();
      var hgt = c.el.getBoundingClientRect().height;
      if (targetDocY <= top + hgt) { hit = c; break; }
    }
    if (hit) hydrateChunk(hit.index);
    refreshLayout();
    var dest = clamp(ratio * getMaxScroll(), 0, getMaxScroll());
    global.scrollTo(0, dest);
    state.lastLocatorKey = '';
    updateScrollUi(true);

    // 找当前阅读线下的第一块正文元素，轻闪它并把目标块对齐到顶部；
    // 懒水合附近块时钉住它防止视线漂移
    var flashTarget = null;
    if (hit && hit.rendered) {
      var blocks = hit.el.querySelectorAll('h1, h2, h3, h4, p, li, blockquote, figure, .sf-code, .sf-callout, .sf-math-block');
      var lineTop = getScrollY() + TOP_OFFSET + 24;
      for (var bi = 0; bi < blocks.length; bi++) {
        var r = blocks[bi].getBoundingClientRect();
        if (r.bottom + getScrollY() > lineTop) { flashTarget = blocks[bi]; break; }
      }
    }
    if (flashTarget) {
      var curTop = flashTarget.getBoundingClientRect().top + getScrollY();
      var alignedY = Math.max(0, curTop - (TOP_OFFSET + 12));
      if (Math.abs(alignedY - getScrollY()) > 4) {
        global.scrollTo(0, alignedY);
        updateScrollUi(true);
      }
      if (payload.flash !== false) flashEl(flashTarget);
      setPin(flashTarget, TOP_OFFSET + 12);
    }
    return true;
  }

  /* ======================================================================
     交互：SVG 灯箱 / 脚注 / 外链 / 复制 / 脚注卡
     ====================================================================== */
  function resolveSvgForLightbox(svgEl) {
    var fig = svgEl.closest ? (svgEl.closest('.sf-diagram') || svgEl.parentElement) : svgEl.parentElement;
    var cs = global.getComputedStyle(fig || svgEl);
    function v(name, fb) {
      var val = cs.getPropertyValue(name);
      val = val ? val.trim() : '';
      return val || fb;
    }
    var map = {
      '--pele-bg': v('--pele-bg', '#FFFFFF'),
      '--pele-fg': v('--pele-fg', '#0B0B0D'),
      '--pele-muted': v('--pele-muted', '#6E6E73'),
      '--pele-line': v('--pele-line', '#AEAEB2'),
      '--pele-surface': v('--pele-surface', '#FFFFFF'),
      '--pele-surface-alt': v('--pele-surface-alt', '#F7F7FA'),
      '--pele-border': v('--pele-border', '#D1D1D6'),
      '--pele-accent': v('--pele-accent', '#007AFF'),
      '--pele-radius': v('--pele-radius', '8'),
      '--pele-font': "'Noto Sans CJK SC','PingFang SC',sans-serif",
      '--pele-font-mono': 'monospace'
    };
    map['--_bg'] = map['--pele-bg'];
    map['--_fg'] = map['--pele-fg'];
    map['--_m'] = map['--pele-muted'];
    map['--_l'] = map['--pele-line'];
    map['--_s'] = map['--pele-surface'];
    map['--_a'] = map['--pele-surface-alt'];
    map['--_b'] = map['--pele-border'];
    map['--_c'] = map['--pele-accent'];
    map['--_r'] = String(parseFloat(map['--pele-radius']) || 8);
    map['--_fm'] = 'monospace';

    var s = svgEl.outerHTML || '';
    for (var pass = 0; pass < 2; pass++) {
      s = s.replace(/var\(\s*(--[\w-]+)\s*(?:,\s*([^()]*(?:\([^()]*\)[^()]*)*))?\)/g, function (m, name, fb) {
        if (Object.prototype.hasOwnProperty.call(map, name)) return map[name];
        if (fb != null) return fb.trim();
        return m;
      });
    }
    return s;
  }

  function handleSvgTap(svgEl) {
    if (!svgEl) return;
    var outerSvg = svgEl.closest && svgEl.closest('[data-pele-svg]') || svgEl;
    var svgs = toArray(state.flow.querySelectorAll('.sf-diagram .sf-diagram-canvas > svg'));
    var index = svgs.indexOf(outerSvg);
    if (index < 0) index = 0;
    var total = Math.max(1, svgs.length);
    var svgStr = resolveSvgForLightbox(outerSvg);
    var title = '流程图 ' + (index + 1) + '/' + total;
    var payload = {
      kind: 'svg',
      svg: svgStr,
      title: title,
      index: index,
      total: total,
      anchor: { scrollRatio: Number(getScrollRatio().toFixed(4)), blockId: 'chunk-' + (outerSvg.closest('.sf-chunk') ? outerSvg.closest('.sf-chunk').getAttribute('data-chunk') : '0') }
    };
    var handled = bridgeEmit('onSvgTap', payload);
    if (!handled) openLightbox(svgStr, title);
  }

  function handleImageTap(imgEl) {
    if (!imgEl) return;
    var src = imgEl.getAttribute('src') || '';
    var payload = {
      kind: 'image',
      src: src,
      title: imgEl.getAttribute('alt') || '图片',
      index: 0,
      total: 1,
      anchor: { scrollRatio: Number(getScrollRatio().toFixed(4)) }
    };
    var handled = bridgeEmit('onImageTap', payload);
    if (!handled) showToast('图片预览交由原生灯箱');
  }

  function handleFootnoteTap(fnEl) {
    if (!fnEl) return;
    var num = fnEl.getAttribute('data-sf-fn');
    if (!num) {
      var m = (fnEl.getAttribute('href') || '').match(/^#fn-(\d+)$/);
      if (m) num = m[1];
    }
    if (!num) return;
    var fe = null;
    for (var i = 0; i < state.footEntries.length; i++) {
      if (String(state.footEntries[i].num) === String(num)) { fe = state.footEntries[i]; break; }
    }
    if (!fe) return;
    // 按需渲染脚注内容（受控净化）
    var root = parseMarkdownToRoot(fe.md, { nested: true });
    var html = root.innerHTML || esc(fe.md);
    var text = (root.textContent || '').replace(/\s+/g, ' ').trim();
    var payload = {
      href: '#fn-' + fe.num,
      title: '脚注 ' + fe.num,
      html: html,
      text: text,
      source: 'md'
    };
    var handled = bridgeEmit('onFootnoteTap', payload);
    if (!handled) openFootnoteSheet(payload.title, html);
  }

  function toggleTask(btn) {
    if (!btn) return;
    var id = Number(btn.getAttribute('data-sf-task'));
    var next = btn.getAttribute('data-checked') !== '1';
    btn.setAttribute('data-checked', next ? '1' : '0');
    btn.setAttribute('aria-checked', next ? 'true' : 'false');
    var def = (id >= 0 && state.taskDefs[id]) ? state.taskDefs[id] : null;
    var text = def ? def.text : '';
    btn.setAttribute('aria-label', (next ? '已完成：' : '未完成：') + (text ? shorten(text, 40) : '任务'));
    var stableKey = (def && def.key) ? def.key : ('task-' + id);
    if (id >= 0) state.taskStates[String(id)] = next;
    state.taskStates[stableKey] = next;
    bridgeEmit('onTaskToggle', { id: id, checked: next, text: text, key: stableKey });
  }

  function toggleCallout(aside) {
    if (!aside) return;
    var collapsed = aside.classList.toggle('is-collapsed');
    var title = aside.querySelector('.sf-callout__title');
    if (title) title.setAttribute('aria-expanded', collapsed ? 'false' : 'true');
  }

  function requestExternalImages() {
    var handled = bridgeEmit('onRequestExternalImages', { enabled: true });
    if (!handled) setExternalImages(true);
  }

  function handleLinkClick(a) {
    if (!a) return;
    var href = (a.getAttribute('href') || '').trim();
    if (!href) return;
    var text = shorten(textOf(a), 120);
    if (href.charAt(0) === '#') {
      var ok = goToAnchor(href, { smooth: true, flash: true });
      if (!ok) showToast('本书没有这个跳转');
      return;
    }
    if (/^\s*(javascript|vbscript|data)\s*:/i.test(href)) return;
    var payload = { href: href, text: text };
    var handled = bridgeEmit('onExternalLink', payload);
    if (!handled) {
      var pretty = href.replace(/^https?:\/\//i, '');
      showToast('外链交由宿主打开：' + shorten(pretty, 34));
    }
  }

  function legacyCopy(text) {
    try {
      var ta = DOCUMENT.createElement('textarea');
      ta.value = text;
      ta.setAttribute('readonly', '');
      ta.style.position = 'fixed';
      ta.style.top = '-9999px';
      ta.style.opacity = '0';
      DOCUMENT.body.appendChild(ta);
      ta.select();
      var ok = DOCUMENT.execCommand('copy');
      DOCUMENT.body.removeChild(ta);
      return !!ok;
    } catch (e) { return false; }
  }
  function copyTextBrowser(text) {
    if (global.navigator && navigator.clipboard && typeof navigator.clipboard.writeText === 'function' && global.isSecureContext) {
      try {
        return navigator.clipboard.writeText(text).then(function () { return true; }).catch(function () { return legacyCopy(text); });
      } catch (e) { return Promise.resolve(legacyCopy(text)); }
    }
    return Promise.resolve(legacyCopy(text));
  }
  function handleCopyClick(btn) {
    var wrap = btn.closest ? btn.closest('.sf-code') : null;
    var code = wrap ? wrap.querySelector('code') : null;
    var text = code ? (code.textContent || '') : '';
    var bridged = bridgeEmit('onCopyText', { text: text });
    copyTextBrowser(text).then(function (ok) {
      var okFinal = ok || bridged;
      btn.textContent = okFinal ? '已复制' : '复制失败';
      btn.classList.toggle('is-copied', okFinal);
      if (!bridged) showToast(okFinal ? '代码已复制' : '复制失败，请长按选择');
      global.setTimeout(function () {
        if (!btn.isConnected) return;
        btn.textContent = '复制';
        btn.classList.remove('is-copied');
      }, 1400);
    });
  }

  /* ======================================================================
     覆盖层：顶部微字 / 刻度轨 / 灯箱 / 脚注卡 / Toast
     ====================================================================== */
  function ensureOverlays() {
    if (state.overlays && state.overlays.topHint && state.overlays.topHint.isConnected) return state.overlays;
    var o = {};

    // 顶部微字
    var hint = DOCUMENT.getElementById('sfTopHint');
    if (!hint) {
      hint = DOCUMENT.createElement('div');
      hint.id = 'sfTopHint';
      hint.className = 'sf-tophint';
      hint.setAttribute('aria-live', 'off');
      DOCUMENT.body.appendChild(hint);
    }
    o.topHint = hint;

    // 右侧刻度轨
    var rail = DOCUMENT.getElementById('sfRail');
    if (!rail) {
      rail = DOCUMENT.createElement('div');
      rail.id = 'sfRail';
      rail.className = 'sf-rail';
      rail.setAttribute('role', 'navigation');
      rail.setAttribute('aria-label', '章节刻度轨');
      rail.setAttribute('tabindex', '0');
      var track = DOCUMENT.createElement('div');
      track.className = 'sf-rail-track';
      var ticks = DOCUMENT.createElement('div');
      ticks.className = 'sf-rail-ticks';
      var pos = DOCUMENT.createElement('div');
      pos.className = 'sf-rail-pos';
      rail.appendChild(track);
      rail.appendChild(ticks);
      rail.appendChild(pos);
      DOCUMENT.body.appendChild(rail);
    }
    o.rail = rail;
    o.railTicks = rail.querySelector('.sf-rail-ticks');
    o.railPos = rail.querySelector('.sf-rail-pos');

    var bubble = DOCUMENT.getElementById('sfRailBubble');
    if (!bubble) {
      bubble = DOCUMENT.createElement('div');
      bubble.id = 'sfRailBubble';
      bubble.className = 'sf-rail-bubble';
      DOCUMENT.body.appendChild(bubble);
    }
    o.bubble = bubble;

    // 降级灯箱
    var lbox = DOCUMENT.getElementById('sfLightbox');
    if (!lbox) {
      lbox = DOCUMENT.createElement('div');
      lbox.id = 'sfLightbox';
      lbox.className = 'sf-lightbox';
      lbox.setAttribute('role', 'dialog');
      lbox.setAttribute('aria-modal', 'true');
      lbox.setAttribute('aria-label', '全屏查看流程图');
      lbox.setAttribute('aria-hidden', 'true');
      var close = DOCUMENT.createElement('button');
      close.type = 'button';
      close.className = 'sf-lightbox-close';
      close.setAttribute('aria-label', '关闭预览');
      close.textContent = '×';
      var inner = DOCUMENT.createElement('div');
      inner.className = 'sf-lightbox-inner';
      var cap = DOCUMENT.createElement('div');
      cap.className = 'sf-lightbox-cap';
      cap.textContent = '点按空白处或 × 关闭';
      lbox.appendChild(close);
      lbox.appendChild(inner);
      lbox.appendChild(cap);
      DOCUMENT.body.appendChild(lbox);
      lbox.addEventListener('click', function (ev) {
        if (ev.target === lbox || ev.target === close || ev.target === inner) closeLightbox();
      });
    }
    o.lightbox = lbox;

    // 脚注预览卡（降级）
    var scrim = DOCUMENT.getElementById('sfScrim');
    if (!scrim) {
      scrim = DOCUMENT.createElement('div');
      scrim.id = 'sfScrim';
      scrim.className = 'sf-scrim';
      DOCUMENT.body.appendChild(scrim);
      scrim.addEventListener('click', function () { closeFootnoteSheet(); });
    }
    o.scrim = scrim;
    var sheet = DOCUMENT.getElementById('sfFnSheet');
    if (!sheet) {
      sheet = DOCUMENT.createElement('div');
      sheet.id = 'sfFnSheet';
      sheet.className = 'sf-fn-sheet';
      sheet.setAttribute('role', 'dialog');
      sheet.setAttribute('aria-modal', 'true');
      sheet.setAttribute('aria-label', '脚注预览');
      var head = DOCUMENT.createElement('div');
      head.className = 'sf-fn-sheet-head';
      var titleSp = DOCUMENT.createElement('span');
      titleSp.className = 'sf-fn-sheet-title';
      titleSp.textContent = '脚注';
      var xbtn = DOCUMENT.createElement('button');
      xbtn.type = 'button';
      xbtn.className = 'sf-fn-sheet-close';
      xbtn.setAttribute('aria-label', '关闭脚注');
      xbtn.textContent = '×';
      head.appendChild(titleSp);
      head.appendChild(xbtn);
      var body = DOCUMENT.createElement('div');
      body.className = 'sf-fn-sheet-body';
      sheet.appendChild(head);
      sheet.appendChild(body);
      DOCUMENT.body.appendChild(sheet);
      xbtn.addEventListener('click', function () { closeFootnoteSheet(); });
    }
    o.fnSheet = sheet;
    o.fnSheetTitle = sheet.querySelector('.sf-fn-sheet-title');
    o.fnSheetBody = sheet.querySelector('.sf-fn-sheet-body');

    // Toast
    var toast = DOCUMENT.getElementById('sfToast');
    if (!toast) {
      toast = DOCUMENT.createElement('div');
      toast.id = 'sfToast';
      toast.className = 'sf-toast';
      toast.setAttribute('role', 'status');
      DOCUMENT.body.appendChild(toast);
    }
    o.toast = toast;

    state.overlays = o;
    return o;
  }

  function openLightbox(svgString, title) {
    var o = ensureOverlays();
    var lbox = o.lightbox;
    var inner = lbox.querySelector('.sf-lightbox-inner');
    inner.innerHTML = svgString || '';
    lbox.classList.add('is-open');
    lbox.setAttribute('aria-hidden', 'false');
    var prevOverflow = DOCUMENT.body.style.overflow;
    lbox._prevOverflow = prevOverflow;
    DOCUMENT.body.style.overflow = 'hidden';
  }
  function closeLightbox() {
    if (!state.overlays) return;
    var lbox = state.overlays.lightbox;
    if (!lbox) return;
    lbox.classList.remove('is-open');
    lbox.setAttribute('aria-hidden', 'true');
    var inner = lbox.querySelector('.sf-lightbox-inner');
    if (inner) inner.innerHTML = '';
    DOCUMENT.body.style.overflow = lbox._prevOverflow || '';
  }
  function openFootnoteSheet(title, html) {
    var o = ensureOverlays();
    o.fnSheetTitle.textContent = title || '脚注';
    o.fnSheetBody.innerHTML = html || '';
    o.scrim.classList.add('is-open');
    o.fnSheet.classList.add('is-open');
  }
  function closeFootnoteSheet() {
    if (!state.overlays) return;
    if (state.overlays.scrim) state.overlays.scrim.classList.remove('is-open');
    if (state.overlays.fnSheet) state.overlays.fnSheet.classList.remove('is-open');
  }
  function showToast(msg) {
    var o = ensureOverlays();
    o.toast.textContent = msg;
    o.toast.classList.add('is-visible');
    if (state.toastTimer) global.clearTimeout(state.toastTimer);
    state.toastTimer = global.setTimeout(function () {
      if (o.toast) o.toast.classList.remove('is-visible');
    }, 2000);
  }

  /* ======================================================================
     刻度轨交互（点按 / 拖动）
     ====================================================================== */
  function pickNearestTick(clientY) {
    var rail = state.overlays.rail;
    var rect = rail.getBoundingClientRect();
    if (!rect.height) return null;
    var ratio = clamp((clientY - rect.top) / rect.height, 0, 1);
    var best = null, bestDist = Infinity;
    state.ticks.forEach(function (t) {
      var d = Math.abs(t.ratio - ratio);
      if (d < bestDist) { bestDist = d; best = t; }
    });
    return best;
  }
  function setBubble(tick, clientY) {
    var o = state.overlays;
    if (!tick || !tick.heading) { o.bubble.classList.remove('is-visible'); return; }
    o.bubble.textContent = headingLabel(tick.heading);
    var railRect = o.rail.getBoundingClientRect();
    var y = clamp(clientY, railRect.top + 10, railRect.bottom - 10);
    o.bubble.style.top = y + 'px';
    o.bubble.classList.add('is-visible');
  }
  function onRailPointerDown(ev) {
    if (ev.button != null && ev.button !== 0 && ev.pointerType === 'mouse') return;
    if (!state.ticks.length) return;
    ev.preventDefault();
    var tick = pickNearestTick(ev.clientY);
    if (!tick) return;
    state.drag = { pointerId: ev.pointerId, tick: tick };
    try { state.overlays.rail.setPointerCapture(ev.pointerId); } catch (e) { /* ignore */ }
    setBubble(tick, ev.clientY);
    state.overlays.rail.addEventListener('pointermove', onRailPointerMove);
    state.overlays.rail.addEventListener('pointerup', onRailPointerUp);
    state.overlays.rail.addEventListener('pointercancel', onRailPointerCancel);
  }
  function onRailPointerMove(ev) {
    if (!state.drag) return;
    var tick = pickNearestTick(ev.clientY);
    if (tick) { state.drag.tick = tick; setBubble(tick, ev.clientY); }
  }
  function endRailDrag(commit, ev) {
    if (!state.drag) return;
    var tick = state.drag.tick;
    var rail = state.overlays.rail;
    try { rail.releasePointerCapture(state.drag.pointerId); } catch (e) { /* ignore */ }
    rail.removeEventListener('pointermove', onRailPointerMove);
    rail.removeEventListener('pointerup', onRailPointerUp);
    rail.removeEventListener('pointercancel', onRailPointerCancel);
    state.drag = null;
    if (state.overlays.bubble) state.overlays.bubble.classList.remove('is-visible');
    if (commit && tick && tick.heading) {
      jumpToHeading(tick.heading, { smooth: true, flash: true });
    }
  }
  function onRailPointerUp() { endRailDrag(true); }
  function onRailPointerCancel() { endRailDrag(false); }
  function onRailKeyDown(ev) {
    if (ev.key !== 'ArrowUp' && ev.key !== 'ArrowDown' && ev.key !== 'Home' && ev.key !== 'End') return;
    if (!state.ticks.length) return;
    ev.preventDefault();
    var idx = Math.max(0, state.activeTickIdx);
    if (ev.key === 'ArrowUp') idx = Math.max(0, idx - 1);
    else if (ev.key === 'ArrowDown') idx = Math.min(state.ticks.length - 1, idx + 1);
    else if (ev.key === 'Home') idx = 0;
    else if (ev.key === 'End') idx = state.ticks.length - 1;
    var tick = state.ticks[idx];
    if (tick && tick.heading) jumpToHeading(tick.heading, { smooth: true, flash: true });
  }

  /* ======================================================================
     全局事件绑定
     ====================================================================== */
  function onFlowClick(ev) {
    if (!state.ready) return;
    var t = ev.target;
    if (!t || !t.closest) return;

    var taskBtn = t.closest('[data-sf-task]');
    if (taskBtn) { ev.preventDefault(); toggleTask(taskBtn); return; }

    var enableBtn = t.closest('[data-sf-ext-enable]');
    if (enableBtn) { ev.preventDefault(); requestExternalImages(); return; }

    var calloutTitle = t.closest('.sf-callout--foldable > .sf-callout__title');
    if (calloutTitle) { ev.preventDefault(); toggleCallout(calloutTitle.parentNode); return; }

    var copyBtn = t.closest('[data-sf-copy]');
    if (copyBtn) { ev.preventDefault(); handleCopyClick(copyBtn); return; }

    var fn = t.closest('.sf-fnref');
    if (fn) { ev.preventDefault(); ev.stopPropagation(); handleFootnoteTap(fn); return; }

    var svgEl = t.closest('[data-pele-svg], .sf-diagram svg');
    if (svgEl) {
      if (!t.closest('a')) { ev.preventDefault(); handleSvgTap(svgEl); return; }
    }
    var imgEl = t.closest('img[data-sf-media]');
    if (imgEl) {
      if (!t.closest('a')) { ev.preventDefault(); handleImageTap(imgEl); return; }
    }
    var a = t.closest('a[href]');
    if (a) {
      ev.preventDefault();
      handleLinkClick(a);
    }
  }

  function onScrollThrottled() {
    if (state.scrollRaf) return;
    state.scrollRaf = true;
    global.requestAnimationFrame(function () {
      state.scrollRaf = false;
      if (state.ready) updateScrollUi(false);
    });
  }

  function bindGlobalEvents() {
    if (state.eventsBound) return;
    state.eventsBound = true;
    global.addEventListener('scroll', onScrollThrottled, { passive: true });
    // 用户一旦主动滚动 / 触摸，立即解除恢复锚定
    global.addEventListener('wheel', function () { if (state.pin) clearPin(); }, { passive: true });
    global.addEventListener('touchstart', function (ev) {
      if (!state.pin) return;
      if (state.overlays && state.overlays.rail && ev.target && state.overlays.rail.contains(ev.target)) return;
      clearPin();
    }, { passive: true });
    global.addEventListener('pointerdown', function (ev) {
      if (!state.pin) return;
      if (state.flow && ev.target && state.flow.contains(ev.target)) clearPin();
    }, { passive: true });
    global.addEventListener('resize', debounceRaf(function () {
      if (!state.ready) return;
      refreshLayout();
      updateScrollUi(true);
    }), { passive: true });
    global.addEventListener('keydown', function (ev) {
      if ((ev.key === 'Enter' || ev.key === ' ') && ev.target && ev.target.closest) {
        var foldTitle = ev.target.closest('.sf-callout--foldable > .sf-callout__title');
        if (foldTitle) { ev.preventDefault(); toggleCallout(foldTitle.parentNode); return; }
      }
      if (ev.key === 'Escape') {
        if (state.overlays && state.overlays.lightbox && state.overlays.lightbox.classList.contains('is-open')) {
          closeLightbox(); return;
        }
        if (state.overlays && state.overlays.fnSheet && state.overlays.fnSheet.classList.contains('is-open')) {
          closeFootnoteSheet(); return;
        }
      }
    });
  }

  /* ======================================================================
     样式 / 主题
     ====================================================================== */
  function normalizeTheme(name) {
    var n = String(name || '').toLowerCase();
    if (n === 'oled' || n === 'black' || n === 'dark' || n === 'night' || n === 'graphite') return 'oled';
    return 'morning';
  }
  function setTheme(name) {
    var theme = normalizeTheme(name);
    state.theme = theme;
    DOCUMENT.documentElement.setAttribute('data-theme', theme);
    var meta = DOCUMENT.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', theme === 'oled' ? '#000000' : '#FFFFFF');
    if (state.ready) {
      scheduleLayoutRefresh();
      // 已渲染的 Pele SVG 使用 CSS 变量，主题切换自动跟随；灯箱内的已解析 SVG 若开着则关闭
      if (state.overlays && state.overlays.lightbox && state.overlays.lightbox.classList.contains('is-open')) closeLightbox();
    }
    return theme;
  }
  function applyStyle(style) {
    if (typeof style === 'string') {
      try { style = JSON.parse(style); } catch (e) { style = {}; }
    }
    style = style || {};
    if (style.theme) setTheme(style.theme);
    var root = DOCUMENT.documentElement;
    if (style.fontSize != null) {
      var fs = Number(style.fontSize);
      if (!isNaN(fs)) root.style.setProperty('--sf-fs', clamp(fs, 14, 26) + 'px');
    }
    if (style.lineHeight != null) {
      var lh = Number(style.lineHeight);
      if (!isNaN(lh)) root.style.setProperty('--sf-lh', String(clamp(lh, 1.4, 2.4)));
    }
    if (style.paragraphSpacing != null) {
      var ps = Number(style.paragraphSpacing);
      if (!isNaN(ps)) root.style.setProperty('--sf-ps', String(clamp(ps, 0, 2)) + 'em');
    }
    if (style.marginX != null) {
      var mx = Number(style.marginX);
      if (!isNaN(mx)) root.style.setProperty('--sf-margin-x', clamp(mx, 12, 64) + 'px');
    }
    if (style.indent != null) {
      if (style.indent === false || style.indent === 0) root.style.setProperty('--sf-indent', '0px');
      else if (typeof style.indent === 'number') root.style.setProperty('--sf-indent', clamp(style.indent, 0, 3) + 'em');
      else root.style.setProperty('--sf-indent', '2em');
    }
    if (style.fontFamily) {
      var ff = String(style.fontFamily).toLowerCase();
      if (ff === 'sans' || ff === 'sans-serif') root.style.setProperty('--sf-font-reading', 'var(--sf-font-sans)');
      else if (ff === 'serif') root.style.setProperty('--sf-font-reading', '"LXGW WenKai", "Noto Serif CJK SC", "Noto Serif CJK KR", "Noto Serif SC", "Source Han Serif SC", "Songti SC", "STSong", "SimSun", serif');
    }
    if (state.ready) {
      scheduleLayoutRefresh();
      updateScrollUi(true);
    }
    return true;
  }

  function setExternalImages(flag) {
    state.options = Object.assign({}, state.options, { externalImages: !!flag });
    if (!state.ready) return false;
    var ratio = getScrollRatio();
    var opts = Object.assign({}, state.options, {
      externalImages: !!flag,
      restore: { scrollRatio: Number(ratio.toFixed(4)), flash: false }
    });
    delete opts.locator;
    open(state.source, opts);
    return true;
  }

  /* ======================================================================
     打开 / 关闭
     ====================================================================== */
  function getOrCreateFlow() {
    var flow = DOCUMENT.getElementById('sf-flow');
    if (!flow) {
      flow = DOCUMENT.createElement('main');
      flow.id = 'sf-flow';
      DOCUMENT.body.appendChild(flow);
    }
    flow.classList.add('sf-flow');
    return flow;
  }

  function buildChunkDom(flow) {
    var o = ensureOverlays();
    // 清空旧刻度
    if (o.railTicks) while (o.railTicks.firstChild) o.railTicks.removeChild(o.railTicks.firstChild);
    if (flow) while (flow.firstChild) flow.removeChild(flow.firstChild);
    state.headings.forEach(function (h) { h.el = null; h.tickEl = null; });
    state.activeTickIdx = -1;
    state.lastHintKey = '';
    state.lastLocatorKey = '';

    // 块骨架
    state.chunks.forEach(function (c) {
      var sec = DOCUMENT.createElement('section');
      sec.className = 'sf-chunk' +
        (c.startsH1 ? ' sf-chapter-start' : '') +
        (c.isFirst ? ' is-first' : '');
      sec.id = 'chunk-' + c.index;
      sec.setAttribute('data-chunk', String(c.index));
      var slot = DOCUMENT.createElement('div');
      slot.className = 'sf-slot';
      slot.style.minHeight = Math.max(120, c.estPx) + 'px';
      for (var b = 0; b < 3; b++) {
        var bar = DOCUMENT.createElement('div');
        bar.className = 'sf-slot-bar';
        slot.appendChild(bar);
      }
      sec.appendChild(slot);
      flow.appendChild(sec);
      c.el = sec;
      c.rendered = false;
    });

    // 刻度（H1 / H2）
    state.ticks = [];
    state.headings.forEach(function (h) {
      if (h.level > 2) return;
      var tick = DOCUMENT.createElement('span');
      tick.className = 'sf-rail-tick' + (h.level === 2 ? ' is-h2' : ' is-h1');
      tick.setAttribute('data-heading-id', h.id);
      tick.setAttribute('aria-hidden', 'true');
      h.tickEl = tick;
      o.railTicks.appendChild(tick);
    });
  }

  function getToc() {
    return state.headings.map(function (h) {
      return {
        id: h.id,
        label: h.text,
        level: h.level,
        href: '#' + h.id,
        chapterNumber: h.chapterNumber || 0
      };
    });
  }

  function open(source, options) {
    options = options || {};
    state.options = options;
    state.source = String(source == null ? '' : source);
    state.ready = false;
    state.drag = null;
    clearPin();
    state.activeChapter = null;
    state.lastHintKey = '';
    if (state.observer) { state.observer.disconnect(); state.observer = null; }
    if (state.resizeObserver) { state.resizeObserver.disconnect(); state.resizeObserver = null; }

    var flow = getOrCreateFlow();
    state.flow = flow;
    ensureOverlays();
    bindGlobalEvents();
    if (!state.flow._sfClickBound) {
      flow.addEventListener('click', onFlowClick);
      state.flow._sfClickBound = true;
    }
    // 刻度轨指针 / 键盘绑定（只绑一次）
    var o = state.overlays;
    if (!o.rail._sfBound) {
      o.rail._sfBound = true;
      o.rail.addEventListener('pointerdown', onRailPointerDown);
      o.rail.addEventListener('keydown', onRailKeyDown);
    }

    if (options.theme) setTheme(options.theme);
    else if (!DOCUMENT.documentElement.getAttribute('data-theme')) setTheme('morning');
    else state.theme = normalizeTheme(DOCUMENT.documentElement.getAttribute('data-theme'));
    if (options.style) applyStyle(options.style);

    // 预处理 + 分析
    var pp = preprocess(state.source);
    state.mathBlocks = pp.mathBlocks;
    state.callouts = pp.callouts;
    state.defLists = pp.defLists || [];
    state.taskDefs = pp.taskDefs || [];
    state.taskStates = (options.taskStates && typeof options.taskStates === 'object') ? Object.assign({}, options.taskStates) : {};
    state.pendingSvg = {};
    state.footEntries = pp.footEntries;
    var an = analyze(pp.md);
    state.headings = an.headings;
    state.chapters = an.chapters;
    state.chapterLevel = an.chapterLevel;
    state.chunks = an.chunks;

    // 文末脚注块
    if (state.footEntries.length) {
      state.chunks.push({
        index: state.chunks.length,
        md: '',
        textChars: 0,
        estPx: 180 + state.footEntries.length * 40,
        startsH1: false,
        isFirst: false,
        isFootnotes: true,
        headingStartIdx: -1,
        headingCount: 0,
        el: null,
        rendered: false
      });
    }
    state.totalChars = state.chunks.reduce(function (sum, c) { return sum + (c.isFootnotes ? 0 : c.textChars); }, 0);

    buildChunkDom(flow);

    // 首屏同步水合
    hydrateInitial();
    refreshLayout();
    updateScrollUi(true);
    setupObserver();
    if (global.ResizeObserver) {
      var ro = new ResizeObserver(debounceRaf(function () {
        if (!state.ready) return;
        refreshLayout();
        updateScrollUi(true);
      }));
      ro.observe(flow);
      state.resizeObserver = ro;
    }
    state.ready = true;
    if (DOCUMENT.fonts && DOCUMENT.fonts.ready && DOCUMENT.fonts.ready.then) {
      DOCUMENT.fonts.ready.then(function () {
        if (!state.ready) return;
        refreshLayout();
        updateScrollUi(true);
      });
    }

    // 恢复进度
    if (options.restore) restore(options.restore);
    else if (options.locator) restore(options.locator);

    // 通知宿主
    var tocItems = getToc();
    if (typeof options.onToc === 'function') { try { options.onToc(tocItems); } catch (e) { /* ignore */ } }
    bridgeEmit('onToc', { items: tocItems });
    var readyPayload = {
      engineVersion: ENGINE_VERSION,
      capabilities: ['md', 'katex', 'pele', 'hljs', 'dompurify', 'chunkedMd', 'spatialAnchors', 'footnote', 'callout', 'mark', 'sub', 'sup', 'deflist', 'taskToggle', 'collapsibleCallout', 'externalImages', 'svgSanitize'],
      tocCount: state.headings.length,
      chunkCount: state.chunks.length
    };
    if (typeof options.onReady === 'function') { try { options.onReady(readyPayload); } catch (e) { /* ignore */ } }
    bridgeEmit('onReady', readyPayload);

    return Promise.resolve(state);
  }

  function openUrl(url, options) {
    if (!global.fetch) return Promise.reject(new Error('fetch 不可用'));
    return global.fetch(url, { cache: 'no-store' }).then(function (res) {
      if (!res.ok) throw new Error('加载文档失败：HTTP ' + res.status);
      return res.text();
    }).then(function (text) {
      return open(text, options);
    });
  }

  function goTo(arg) {
    if (arg == null) return false;
    if (typeof arg === 'string') return goToAnchor(arg);
    if (typeof arg === 'number') {
      var h = state.headings[arg];
      return h ? jumpToHeading(h, { smooth: true, flash: true }) : false;
    }
    if (typeof arg === 'object') {
      if (arg.locator || arg.headingId != null || arg.scrollRatio != null || arg.value != null) return restore(arg);
      if (arg.id) return goToAnchor(arg.id);
    }
    return false;
  }

  function destroy() {
    state.ready = false;
    if (state.observer) { state.observer.disconnect(); state.observer = null; }
    if (state.resizeObserver) { state.resizeObserver.disconnect(); state.resizeObserver = null; }
    if (state.toastTimer) { global.clearTimeout(state.toastTimer); state.toastTimer = null; }
    closeLightbox();
    closeFootnoteSheet();
    if (state.overlays && state.overlays.bubble) state.overlays.bubble.classList.remove('is-visible');
    if (state.overlays && state.overlays.topHint) state.overlays.topHint.classList.remove('is-visible');
    if (state.flow) { while (state.flow.firstChild) state.flow.removeChild(state.flow.firstChild); }
    state.chunks = [];
    state.headings = [];
    state.chapters = [];
    state.ticks = [];
    state.mathBlocks = [];
    state.callouts = [];
    state.footEntries = [];
  }

  function getState() {
    var ratio = getScrollRatio();
    var active = state.activeChapter;
    return {
      engineVersion: ENGINE_VERSION,
      ready: state.ready,
      theme: state.theme,
      scrollRatio: Number(ratio.toFixed(4)),
      percent: Number((ratio * 100).toFixed(1)),
      headingId: active ? active.id : '',
      chapterTitle: active ? active.text : '',
      chapterIndex: active ? state.chapters.indexOf(active) : 0,
      remainingMinutes: Math.max(0, Math.round(state.totalChars * (1 - ratio) / READING_SPEED)),
      totalChars: state.totalChars,
      chunks: state.chunks.length,
      hydratedChunks: state.chunks.filter(function (c) { return c.rendered; }).length,
      tocCount: state.headings.length,
      chapterCount: state.chapters.length
    };
  }

  /* ======================================================================
     Native → Web 入口（window.__shufangMd.invoke）
     ====================================================================== */
  function invoke(method, payloadJson) {
    var payload = {};
    try {
      payload = typeof payloadJson === 'string' ? JSON.parse(payloadJson || '{}') : (payloadJson || {});
    } catch (e) { payload = {}; }
    switch (method) {
      case 'open':
        try {
          if (payload.url && !payload.markdown && !payload.text) {
            return openUrl(payload.url, payload).catch(function (e) {
              bridgeEmit('onError', { stage: 'open', message: String(e && e.message ? e.message : e) });
              return null;
            });
          }
          return open(payload.markdown != null ? payload.markdown : (payload.text != null ? payload.text : ''), payload);
        } catch (e) {
          bridgeEmit('onError', { stage: 'open', message: String(e && e.message ? e.message : e) });
          return null;
        }
      case 'applyStyle': return applyStyle(payload);
      case 'setTheme': return setTheme(payload.theme || payload);
      case 'goTo': return goTo(payload.locator || payload);
      case 'restore': return restore(payload);
      case 'setLayoutMode': return null; // 强制纯上下连续滚动，无分页模式
      case 'nextPage':
      case 'prevPage': return null;
      case 'destroy': return destroy();
      case 'setExternalImages': return setExternalImages(payload.enabled !== false && payload.enabled !== 'false');
      case 'receiveExternalSvg': return receiveExternalSvg(payload.id, payload.status, payload.svg || payload.payload);
      case 'trim': return null;
      default: return null;
    }
  }

  global.ShufangMd = {
    version: ENGINE_VERSION,
    open: open,
    openUrl: openUrl,
    applyStyle: applyStyle,
    setTheme: setTheme,
    getTheme: function () { return state.theme; },
    goTo: goTo,
    goToAnchor: goToAnchor,
    goToHeading: function (idOrIndex, opts) {
      if (typeof idOrIndex === 'number') {
        var h = state.headings[idOrIndex];
        return h ? jumpToHeading(h, opts || { smooth: true, flash: true }) : false;
      }
      return goToAnchor(idOrIndex, opts || { smooth: true, flash: true });
    },
    restore: restore,
    getToc: getToc,
    getState: getState,
    setExternalImages: setExternalImages,
    receiveExternalSvg: receiveExternalSvg,
    destroy: destroy,
    showToast: showToast
  };
  global.__shufangMd = { invoke: invoke };
})(typeof window !== 'undefined' ? window : this);
