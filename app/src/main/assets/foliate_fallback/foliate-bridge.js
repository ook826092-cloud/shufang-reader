/* ==========================================================================
   随身书房 · foliate-js 第三引擎备用接入包（foliate-bridge.js）
   --------------------------------------------------------------------------
   定位：精简、纯离线、可随时插拔的备用渲染核薄桥接。
   上游：johnfactotum/foliate-js（MIT，commit 78914aef4466eb960965702401634c2cb348e9b1）
   --------------------------------------------------------------------------
   宿主协议（对齐 md-engine 的 ShufangBridge / ShufangNative 风格）：
     Web → Native 事件（同时兼容两种注入）：
       window.ShufangBridge.onReady(payload)          → reader:ready（书名 / 目录 TOC）
       window.ShufangBridge.onRelocate(payload)       → reader:relocate（章节 / 进度 / CFI）
       window.ShufangBridge.onFootnoteTap(payload)    → reader:footnoteTap（脚注弹层数据）
         （也接受别名 onFootnote）
       window.ShufangBridge.onExternalLink(payload)   → reader:linkExternal（外链交 MochiBrowserSheet）
       window.ShufangBridge.onError(payload)          → reader:error
       回退：window.ShufangNative.postMessage(JSON.stringify({v:1,type,payload,ts}))
       同时派发 window CustomEvent：shufangfoliate:<ready|relocate|footnote|externalLink|error>
     Native → Web：
       window.FoliateReader.openBook(url, options)
       window.FoliateReader.goTo(cfiOrFraction)
       window.FoliateReader.prev() / next()
       window.FoliateReader.setTheme({ bg, fg, link, fontSize, lineHeight, fontFamily, flow })
       window.FoliateReader.getState() / getToc() / closeBook() / on(event, fn)
       window.FoliateReader.registerTransformHook(name, fn, options)  ← 奇葩书预处理扩展钩子
       单一入口：window.__shufangFoliate.invoke(method, payloadJsonString)
   ========================================================================== */
import './vendor/foliate-js/view.js';

const ENGINE_VERSION = '1.0.0';
const FOLIATE_COMMIT = '78914aef4466eb960965702401634c2cb348e9b1';
const FOLIATE_VERSION = '0.0.0+78914ae';
const SUPPORTED_FORMATS = new Set(['epub', 'mobi', 'azw3', 'cbz', 'fb2']);
const FOOTNOTE_HTML_LIMIT = 32 * 1024;
const FOOTNOTE_TEXT_LIMIT = 8 * 1024;

/* 受控主题令牌：与 md-engine 同一套冷白 / OLED，零米黄 */
const PRESET_LIGHT = { mode: 'light', bg: '#FFFFFF', fg: '#0B0B0D', link: '#0066CC' };
const PRESET_OLED = { mode: 'oled', bg: '#000000', fg: '#EDEDED', link: '#409CFF' };
const DEFAULT_THEME = {
  ...PRESET_LIGHT,
  fontSize: 18,
  lineHeight: 1.75,
  fontFamily: 'serif',
  flow: 'paginated'
};

const EVENT_BY_METHOD = {
  onReady: 'ready',
  onRelocate: 'relocate',
  onFootnoteTap: 'footnote',
  onExternalLink: 'externalLink',
  onError: 'error'
};
const ENVELOPE_BY_METHOD = {
  onReady: 'reader:ready',
  onRelocate: 'reader:relocate',
  onFootnoteTap: 'reader:footnoteTap',
  onExternalLink: 'reader:linkExternal',
  onError: 'reader:error'
};
/* 主方法名在前；onFootnote 仅作旧桥接别名 */
const METHOD_ALIASES = {
  onReady: ['onReady'],
  onRelocate: ['onRelocate'],
  onFootnoteTap: ['onFootnoteTap', 'onFootnote'],
  onExternalLink: ['onExternalLink'],
  onError: ['onError']
};

/* ==========================================================================
   基础工具
   ========================================================================== */
const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
const round6 = (n) => Math.round((Number(n) || 0) * 1e6) / 1e6;
const textOf = (el) => String(el?.textContent || '').replace(/\s+/g, ' ').trim();
const escapeHtml = (s) => String(s == null ? '' : s)
  .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;').replace(/'/g, '&#39;');

function parseColor(input) {
  if (typeof input !== 'string') return null;
  const s = input.trim().toLowerCase();
  let m = /^#([0-9a-f]{3})$/.exec(s);
  if (m) {
    const r = parseInt(m[1][0] + m[1][0], 16);
    const g = parseInt(m[1][1] + m[1][1], 16);
    const b = parseInt(m[1][2] + m[1][2], 16);
    return { r, g, b, hex: '#' + [r, g, b].map((x) => x.toString(16).padStart(2, '0')).join('').toUpperCase() };
  }
  m = /^#([0-9a-f]{6})([0-9a-f]{2})?$/.exec(s);
  if (m) {
    const h = m[1];
    const r = parseInt(h.slice(0, 2), 16);
    const g = parseInt(h.slice(2, 4), 16);
    const b = parseInt(h.slice(4, 6), 16);
    return { r, g, b, hex: '#' + h.toUpperCase() };
  }
  m = /^rgba?\(\s*([0-9.]+)\s*[,\s]\s*([0-9.]+)\s*[,\s]\s*([0-9.]+)/.exec(s);
  if (m) {
    const r = clamp(Math.round(Number(m[1])), 0, 255);
    const g = clamp(Math.round(Number(m[2])), 0, 255);
    const b = clamp(Math.round(Number(m[3])), 0, 255);
    return { r, g, b, hex: '#' + [r, g, b].map((x) => x.toString(16).padStart(2, '0')).join('').toUpperCase() };
  }
  return null;
}

function luminance(c) {
  const f = (v) => {
    const x = v / 255;
    return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
  };
  return 0.2126 * f(c.r) + 0.7152 * f(c.g) + 0.0722 * f(c.b);
}

/* 米黄 / 羊皮纸 / 棕褐等暖色一律判定为禁用色（要求冷色背景 b >= r 的宽容版） */
function isWarmColor(c) {
  return (c.r - c.b) > 6 && c.r >= c.g - 2 && c.g >= c.b;
}

function sanitizeFontFamily(value) {
  const s = String(value == null ? '' : value).trim().slice(0, 160);
  if (!s) return DEFAULT_THEME.fontFamily;
  if (/^(serif|song|songti|ming|宋体|衬线)$/i.test(s)) return 'serif';
  if (/^(sans|sans-serif|system|ui|sans-serif|黑体|无衬线)$/i.test(s)) return 'sans';
  if (/^(kai|wenkai|楷体|文楷)$/i.test(s)) return 'kai';
  if (/[;{}<>\\]/.test(s) || /url\s*\(/i.test(s) || /@import/i.test(s)) return DEFAULT_THEME.fontFamily;
  return s;
}

function resolveFontStack(value) {
  if (value === 'serif') {
    return '"Noto Serif CJK SC", "Source Han Serif SC", "Songti SC", "STSong", "SimSun", "Noto Serif", serif';
  }
  if (value === 'sans') {
    return 'system-ui, -apple-system, "Noto Sans CJK SC", "Source Han Sans SC", "PingFang SC", "Microsoft YaHei", sans-serif';
  }
  if (value === 'kai') {
    return '"LXGW WenKai", "Kaiti SC", "STKaiti", "KaiTi", "Noto Serif CJK SC", serif';
  }
  return sanitizeFontFamily(value);
}

function normalizeTheme(input, base = DEFAULT_THEME) {
  const result = { ...base };
  let warmRejected = false;

  const applyPreset = (name) => {
    const k = String(name == null ? '' : name).toLowerCase();
    if (/^(oled|night|dark|black|pureblack)$/.test(k)) Object.assign(result, PRESET_OLED);
    else if (/^(light|morning|coolwhite|coolgray|day|daylight|white)$/.test(k)) Object.assign(result, PRESET_LIGHT);
  };

  if (typeof input === 'string') {
    applyPreset(input);
    return { theme: result, warmRejected };
  }
  if (!input || typeof input !== 'object') return { theme: result, warmRejected };

  if (input.mode || input.preset || input.name) applyPreset(input.mode || input.preset || input.name);

  if (input.bg != null) {
    const bg = parseColor(input.bg);
    if (!bg || isWarmColor(bg)) {
      warmRejected = true;
      /* 暖色 / 米黄 / 非法值：保持/回退到受控冷白或 OLED，绝不落暖底 */
    } else {
      result.bg = bg.hex;
      const dark = luminance(bg) < 0.22;
      result.mode = dark ? 'oled' : 'light';
      if (input.fg == null) result.fg = dark ? PRESET_OLED.fg : PRESET_LIGHT.fg;
      if (input.link == null) result.link = dark ? PRESET_OLED.link : PRESET_LIGHT.link;
    }
  }
  if (input.fg != null) {
    const fg = parseColor(input.fg);
    if (fg && !isWarmColor(fg)) result.fg = fg.hex;
  }
  if (input.link != null) {
    const link = parseColor(input.link);
    if (link) result.link = link.hex;
  }
  if (typeof input.fontSize === 'number' && Number.isFinite(input.fontSize)) {
    result.fontSize = clamp(input.fontSize, 12, 30);
  }
  if (typeof input.lineHeight === 'number' && Number.isFinite(input.lineHeight)) {
    result.lineHeight = clamp(input.lineHeight, 1.2, 2.6);
  }
  if (input.fontFamily != null) result.fontFamily = sanitizeFontFamily(input.fontFamily);
  if (input.flow != null) {
    const f = String(input.flow).toLowerCase();
    if (['scrolled', 'scroll', 'continuous'].includes(f)) result.flow = 'scrolled';
    else if (['paginated', 'page', 'paged', 'pages'].includes(f)) result.flow = 'paginated';
  }
  return { theme: result, warmRejected };
}

function buildContentCss(theme, fixedLayout) {
  const bgColor = parseColor(theme.bg) || { r: 255, g: 255, b: 255 };
  const dark = luminance(bgColor) < 0.22;
  if (fixedLayout) {
    /* 固定版式尊重出版方设计盒，只统一底色，避免白底闪屏 */
    return `/* shufang foliate-fallback · fixed-layout */
html, body { background-color: ${theme.bg} !important; }`;
  }
  const family = resolveFontStack(theme.fontFamily);
  return `/* shufang foliate-fallback · theme */
@namespace epub "http://www.idpf.org/2007/ops";
html {
  background-color: ${theme.bg} !important;
  color-scheme: ${dark ? 'dark' : 'light'};
  font-size: ${theme.fontSize}px !important;
}
html, body { background-color: ${theme.bg} !important; color: ${theme.fg} !important; }
body {
  font-family: ${family} !important;
  font-size: 1rem !important;
  line-height: ${theme.lineHeight} !important;
}
p, li, dd, dt, blockquote, td, th { line-height: ${theme.lineHeight} !important; }
a, a:link, a:visited, a:active { color: ${theme.link} !important; }
img, svg, video { max-width: 100% !important; }
/* 语义化脚注正文已在弹层中呈现，正文流里不再重复出现（同 foliate reader.js 约定） */
aside[epub|type~="footnote"], aside[epub|type~="endnote"], aside[epub|type~="rearnote"], aside[epub|type~="note"] { display: none !important; }
/* 中文标点挤压（对应 EpubDocumentTransformer READER_CSS 的 halt 规则，字体不支持时自动退回原样） */
body, body * { font-feature-settings: "halt" 1 !important; }
::selection { background: ${dark ? 'rgba(10,132,255,.32)' : 'rgba(0,122,255,.16)'}; }`;
}

function formatLanguageMap(x) {
  if (x == null) return '';
  if (typeof x === 'string') return x;
  if (Array.isArray(x)) return x.map(formatLanguageMap).filter(Boolean).join('、');
  if (typeof x === 'object') {
    return x.zh || x['zh-CN'] || x['zh-Hans'] || Object.values(x).find(Boolean) || '';
  }
  return String(x);
}

function formatContributor(x) {
  if (x == null) return '';
  if (Array.isArray(x)) return x.map(formatContributor).filter(Boolean).join('、');
  if (typeof x === 'string') return x;
  if (x && typeof x === 'object') return formatLanguageMap(x.name ?? x);
  return String(x);
}

function normalizeToc(items, level = 0) {
  if (!Array.isArray(items)) return [];
  const out = [];
  for (let i = 0; i < items.length; i++) {
    const it = items[i];
    if (!it) continue;
    const children = normalizeToc(it.subitems || it.children || [], level + 1);
    out.push({
      id: it.id != null ? it.id : `${level}-${i}`,
      label: String(it.label == null ? '' : it.label).trim() || '未命名章节',
      href: String(it.href == null ? '' : it.href),
      level,
      children
    });
  }
  return out;
}

function countToc(items) {
  let n = 0;
  for (const it of items || []) n += 1 + countToc(it.children);
  return n;
}

/* ==========================================================================
   全局状态
   ========================================================================== */
const stage = document.getElementById('sf-stage');
const statusEl = document.getElementById('sf-status');
const toastEl = document.getElementById('sf-toast');
const fnSheet = document.getElementById('sf-footnote-sheet');
const fnBackdrop = document.getElementById('sf-footnote-backdrop');
const fnTitle = document.getElementById('sf-fn-title');
const fnBody = document.getElementById('sf-fn-body');
const fnClose = document.getElementById('sf-fn-close');

const state = {
  view: null,
  book: null,
  url: '',
  format: '',
  opening: false,
  ready: false,
  requestSeq: 0,
  pendingRelocate: null,
  lastRelocate: null,
  title: '',
  author: '',
  language: '',
  toc: [],
  sectionCount: 0,
  fixedLayout: false,
  detectFootnotes: true,
  hygiene: true,
  theme: { ...DEFAULT_THEME },
  contentCss: '',
  warmRejected: false,
  hooks: new Map()
};
const listeners = new Map();
let toastTimer = 0;

/* ==========================================================================
   桥接事件派发（ShufangBridge → ShufangNative 信封 → DOM CustomEvent）
   ========================================================================== */
function emit(method, payload) {
  const eventName = EVENT_BY_METHOD[method] || method;
  let delivered = false;

  const bridge = window.ShufangBridge;
  if (bridge) {
    const names = METHOD_ALIASES[method] || [method];
    for (const n of names) {
      if (typeof bridge[n] === 'function') {
        try {
          bridge[n](payload);
          delivered = true;
          break;
        } catch (e) {
          console.warn('[foliate-fallback] ShufangBridge.' + n + ' 异常', e);
        }
      }
    }
  }

  const native = window.ShufangNative;
  if (!delivered && native && typeof native.postMessage === 'function') {
    try {
      native.postMessage(JSON.stringify({
        v: 1,
        type: ENVELOPE_BY_METHOD[method] || method,
        payload,
        ts: Date.now()
      }));
      delivered = true;
    } catch (e) {
      console.warn('[foliate-fallback] ShufangNative.postMessage 异常', e);
    }
  }

  const subs = listeners.get(eventName);
  if (subs && subs.size) {
    for (const fn of Array.from(subs)) {
      try {
        fn(payload);
        delivered = true;
      } catch (e) {
        console.warn('[foliate-fallback] listener 异常', e);
      }
    }
  }

  try {
    window.dispatchEvent(new CustomEvent('shufangfoliate:' + eventName, { detail: payload }));
  } catch (_) { /* ignore */ }

  if (!delivered) showFallbackFor(eventName, payload);
  return delivered;
}

function emitError(stageName, error, extra = {}) {
  const message = String(error?.message || error || '未知错误');
  const payload = {
    event: 'error',
    stage: stageName,
    code: error?.code || extra.code || (/UNSUPPORTED/i.test(message) ? 'UNSUPPORTED_FORMAT' : 'READER_ERROR'),
    message,
    url: state.url || '',
    ...extra
  };
  emit('onError', payload);
  return payload;
}

function showFallbackFor(eventName, payload) {
  if (eventName === 'footnote') showFootnoteSheet(payload);
  else if (eventName === 'externalLink') showToast('外链交由宿主打开：' + (payload?.href || ''));
  else if (eventName === 'error') setStatus('无法打开 · ' + (payload?.message || '未知错误'), true);
}

function setStatus(text, visible) {
  if (!statusEl) return;
  if (!visible || !text) {
    statusEl.hidden = true;
    statusEl.textContent = '';
    return;
  }
  statusEl.textContent = text;
  statusEl.hidden = false;
}

function showToast(text) {
  if (!toastEl) return;
  toastEl.textContent = text;
  toastEl.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { toastEl.hidden = true; }, 2400);
}

function showFootnoteSheet(payload) {
  if (!fnSheet || !fnBackdrop || !fnBody) return;
  fnTitle.textContent = payload?.label ? `脚注 · ${payload.label}` : '脚注';
  fnBody.textContent = payload?.text || String(payload?.html || '').replace(/<[^>]*>/g, ' ').replace(/\s+/g, ' ').trim();
  fnSheet.hidden = false;
  fnBackdrop.hidden = false;
}

function hideFootnoteSheet() {
  if (fnSheet) fnSheet.hidden = true;
  if (fnBackdrop) fnBackdrop.hidden = true;
}

fnClose?.addEventListener('click', hideFootnoteSheet);
fnBackdrop?.addEventListener('click', hideFootnoteSheet);
window.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') hideFootnoteSheet();
});

/* ==========================================================================
   主题与文档注入
   ========================================================================== */
function applyOuterTheme(theme) {
  const c = parseColor(theme.bg) || { r: 255, g: 255, b: 255 };
  const dark = luminance(c) < 0.22;
  const root = document.documentElement;
  root.dataset.theme = dark ? 'oled' : 'light';
  root.style.colorScheme = dark ? 'dark' : 'light';
  root.style.setProperty('--sf-bg', theme.bg);
  root.style.setProperty('--sf-fg', theme.fg);
  root.style.setProperty('--sf-link', theme.link);
  root.style.backgroundColor = theme.bg;
  if (document.body) {
    document.body.style.backgroundColor = theme.bg;
    document.body.style.color = theme.fg;
  }
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', theme.bg);
}

function injectDocTheme(doc) {
  if (!doc || !doc.head) return;
  let style = doc.querySelector('style[data-sf-foliate-theme="1"]');
  if (!style) {
    style = doc.createElement('style');
    style.setAttribute('data-sf-foliate-theme', '1');
    doc.head.appendChild(style);
  }
  if (style.textContent !== state.contentCss) style.textContent = state.contentCss;
}

function refreshRendererTheme({ initial = false } = {}) {
  if (!state.view || !state.view.renderer) return;
  const renderer = state.view.renderer;
  if (!state.fixedLayout && renderer.setAttribute) {
    if (initial || renderer.getAttribute('flow') !== state.theme.flow) {
      renderer.setAttribute('flow', state.theme.flow);
    }
  }
  state.contentCss = buildContentCss(state.theme, state.fixedLayout);
  if (typeof renderer.setStyles === 'function') {
    try { renderer.setStyles(state.contentCss); } catch (e) { console.warn('[foliate-fallback] setStyles 失败', e); }
  }
  try {
    const contents = renderer.getContents ? renderer.getContents() : [];
    for (const item of contents) if (item?.doc) injectDocTheme(item.doc);
  } catch (_) { /* ignore */ }
}

/* ==========================================================================
   奇葩书预处理钩子（统一挂在 book.transformTarget 的 'data' 事件上）
   --------------------------------------------------------------------------
   复用边界：
   - 默认只装一个极轻的 reflow-hygiene：清掉回流章节里会破坏分栏的
     `position: fixed` 内联样式，并把 ≥480px 的写死内联宽度压成 min(100%, Npx)。
   - 固定定位整页缩放、图片等比缩放、畸形 XHTML 退回 HTML 解析、CSS 前缀补丁
     交给 foliate-js 原生（paginator / epub.js）。
   - 其余 EpubDocumentTransformer 规则（私有脚注配对、资源路径大小写、标点
     全半角转换）以 registerTransformHook 钩子预留，见 INTEGRATION.md §5。
   ========================================================================== */
function installBuiltinHooks() {
  state.hooks.set('reflow-hygiene', {
    builtin: 'hygiene',
    kinds: ['html'],
    reflowOnly: true,
    apply(doc) {
      for (const el of doc.querySelectorAll('[style]')) {
        if (el.closest && el.closest('svg')) continue;
        const style = el.getAttribute('style') || '';
        if (!/position\s*:\s*fixed/i.test(style)) continue;
        const cleaned = style
          .replace(/(^|;)\s*position\s*:\s*fixed(?:\s*!important)?\s*(?=;|$)/ig, '$1')
          .replace(/^;+|;+$/g, '')
          .replace(/;{2,}/g, ';');
        if (cleaned.trim()) el.setAttribute('style', cleaned);
        else el.removeAttribute('style');
      }
      for (const el of doc.querySelectorAll('div[style],section[style],article[style],table[style],p[style],blockquote[style],figure[style]')) {
        const style = el.getAttribute('style') || '';
        if (!/(?:^|;)\s*(?:min-)?width\s*:\s*\d{3,}px/i.test(style)) continue;
        const cleaned = style.replace(/\b(min-width|width)\s*:\s*(\d{3,})px/ig, (m, prop, n) =>
          Number(n) >= 480 ? `${prop}: min(100%, ${n}px)` : m);
        if (cleaned !== style) el.setAttribute('style', cleaned);
      }
    }
  });
}

function registerTransformHook(name, fn, options = {}) {
  if (typeof fn !== 'function') throw new TypeError('registerTransformHook(name, fn): fn 必须是函数');
  const key = String(name || ('hook-' + Date.now()));
  const kinds = Array.isArray(options?.kinds)
    ? options.kinds.map((k) => String(k).toLowerCase())
    : ['html'];
  state.hooks.set(key, {
    kinds,
    reflowOnly: options?.reflowOnly === true,
    apply: fn
  });
  return () => { state.hooks.delete(key); };
}

function activeHooks(kind) {
  const out = [];
  for (const hook of state.hooks.values()) {
    if (!hook.kinds.includes(kind)) continue;
    if (hook.reflowOnly && state.fixedLayout) continue;
    if (hook.builtin === 'hygiene' && state.hygiene === false) continue;
    out.push(hook);
  }
  return out;
}

function installTransformTarget(book) {
  const target = book?.transformTarget;
  if (!target || typeof target.addEventListener !== 'function') return;
  target.addEventListener('data', (event) => {
    const detail = event?.detail;
    if (!detail) return;
    detail.data = processTransformData(detail);
  });
}

async function processTransformData(detail) {
  let original;
  try { original = await detail.data; } catch (e) { throw e; }
  try {
    const type = String(detail.type || '').toLowerCase();
    const name = String(detail.name || '');
    if (type === 'text/css') {
      const hooks = activeHooks('css');
      if (!hooks.length || typeof original !== 'string') return original;
      let css = original;
      const ctx = { kind: 'css', name, type, fixedLayout: state.fixedLayout, format: state.format };
      for (const hook of hooks) {
        try {
          const out = await hook.apply(css, ctx);
          if (typeof out === 'string') css = out;
        } catch (e) {
          console.warn('[foliate-fallback] CSS 预处理钩子失败：' + name, e);
        }
      }
      return css;
    }

    const isXhtml = type === 'application/xhtml+xml';
    const isHtml = isXhtml || type === 'text/html';
    if (!isHtml || typeof original !== 'string') return original;
    const hooks = activeHooks('html');
    if (!hooks.length) return original;

    let doc;
    try {
      doc = new DOMParser().parseFromString(original, type);
    } catch (_) {
      return original;
    }
    if (!doc || !doc.documentElement) return original;
    if (isXhtml && doc.querySelector('parsererror')) return original;

    const ctx = { kind: 'html', name, type, fixedLayout: state.fixedLayout, format: state.format };
    for (const hook of hooks) {
      try {
        await hook.apply(doc, ctx);
      } catch (e) {
        console.warn('[foliate-fallback] HTML 预处理钩子失败：' + name, e);
      }
    }
    return new XMLSerializer().serializeToString(doc);
  } catch (e) {
    console.warn('[foliate-fallback] transformTarget 预处理失败，已回退原始资源', e);
    return original;
  }
}

/* ==========================================================================
   格式识别与打开
   ========================================================================== */
function formatFromName(name) {
  const lower = String(name || '').toLowerCase();
  if (lower.endsWith('.epub')) return 'epub';
  if (lower.endsWith('.azw3') || lower.endsWith('.kf8')) return 'azw3';
  if (lower.endsWith('.mobi') || lower.endsWith('.azw') || lower.endsWith('.prc')) return 'mobi';
  if (lower.endsWith('.cbz')) return 'cbz';
  if (lower.endsWith('.fb2') || lower.endsWith('.fb2.zip') || lower.endsWith('.fbz')) return 'fb2';
  return '';
}

function fileNameFromUrl(url, options, format) {
  let base = options?.name ? String(options.name) : '';
  if (!base) {
    try {
      const u = new URL(url, location.href);
      const seg = u.pathname.split('/').filter(Boolean).pop() || '';
      base = decodeURIComponent(seg);
    } catch (_) {
      base = String(url).split(/[?#]/)[0].split('/').pop() || 'book';
    }
  }
  base = base.split(/[?#]/)[0].replace(/[\u0000-\u001f<>:"/\\|*]/g, '_').slice(0, 120) || 'book';
  const ext = { epub: '.epub', mobi: '.mobi', azw3: '.azw3', cbz: '.cbz', fb2: '.fb2' }[format];
  if (ext && formatFromName(base) !== format) base += ext;
  return base;
}

async function detectFormat(file, name, hint) {
  const hintFmt = SUPPORTED_FORMATS.has(String(hint || '').toLowerCase())
    ? String(hint).toLowerCase()
    : '';
  const extFmt = hintFmt || formatFromName(name);
  const bytes = new Uint8Array(await file.slice(0, 1024).arrayBuffer());
  const ascii = (from, to) => {
    let s = '';
    for (let i = from; i < to && i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
    return s;
  };
  const isZipMagic = bytes.length >= 4 && bytes[0] === 0x50 && bytes[1] === 0x4b
    && (bytes[2] === 3 || bytes[2] === 5) && (bytes[3] === 4 || bytes[3] === 6);

  if (bytes.length >= 68 && ascii(60, 68) === 'BOOKMOBI') {
    return extFmt === 'azw3' ? 'azw3' : 'mobi';
  }
  if (isZipMagic) {
    if (extFmt === 'cbz') return 'cbz';
    if (extFmt === 'fb2' && /\.(fb2\.zip|fbz)$/i.test(name)) return 'fb2';
    if (extFmt === 'epub' || !extFmt) return 'epub';
    return extFmt;
  }
  const headText = new TextDecoder('utf-8', { fatal: false }).decode(bytes).replace(/^\uFEFF/, '').trimStart();
  if (/<FictionBook[\s>]/i.test(headText)) return 'fb2';
  if (extFmt) return extFmt;
  throw new Error('UNSUPPORTED_FORMAT');
}

function toLastLocation(initial) {
  if (initial == null) return null;
  if (typeof initial === 'number' && Number.isFinite(initial)) return { fraction: clamp(initial, 0, 1) };
  if (typeof initial === 'string') {
    const s = initial.trim();
    if (!s) return null;
    if (/^epubcfi\(/i.test(s)) return s;
    if (/^(?:0(?:\.\d+)?|1(?:\.0+)?)$/.test(s)) return { fraction: clamp(Number(s), 0, 1) };
    return s;
  }
  if (typeof initial === 'object') {
    if (typeof initial.value === 'string') return toLastLocation(initial.value);
    if (typeof initial.cfi === 'string' && initial.cfi) return initial.cfi;
    if (typeof initial.fraction === 'number' && Number.isFinite(initial.fraction)) {
      return { fraction: clamp(initial.fraction, 0, 1) };
    }
    if (typeof initial.href === 'string' && initial.href) return initial.href;
  }
  return null;
}

function buildReadyPayload() {
  return {
    event: 'ready',
    engine: 'foliate-js',
    engineVersion: ENGINE_VERSION,
    foliateCommit: FOLIATE_COMMIT,
    foliateVersion: FOLIATE_VERSION,
    format: state.format,
    title: state.title,
    author: state.author,
    language: state.language,
    fixedLayout: state.fixedLayout,
    sectionCount: state.sectionCount,
    tocCount: countToc(state.toc),
    toc: state.toc,
    source: state.url,
    capabilities: [
      'epub', 'mobi', 'azw3', 'cbz', 'fb2',
      'cfi', 'fraction', 'toc', 'relocate',
      'footnote', 'externalLink', 'theme', 'flow', 'transformHooks'
    ]
  };
}

function closeBook() {
  state.requestSeq += 1;
  state.ready = false;
  state.opening = false;
  state.pendingRelocate = null;
  state.lastRelocate = null;
  const view = state.view;
  const book = state.book;
  state.view = null;
  state.book = null;
  state.url = '';
  state.format = '';
  state.title = '';
  state.author = '';
  state.language = '';
  state.toc = [];
  state.sectionCount = 0;
  state.fixedLayout = false;
  if (view) {
    try { view.close(); } catch (_) { /* ignore */ }
    try { view.remove(); } catch (_) { /* ignore */ }
  }
  if (book) {
    try { book.destroy?.(); } catch (_) { /* ignore */ }
  }
  if (stage) stage.replaceChildren();
  hideFootnoteSheet();
  setStatus('', false);
}

async function openBook(url, options = {}) {
  if (!url || typeof url !== 'string') {
    const err = new Error('openBook: 需要本地虚拟源 URL');
    err.code = 'INVALID_URL';
    emitError('open', err);
    return { ok: false, error: { code: err.code, message: err.message, stage: 'open' } };
  }
  closeBook();
  const seq = ++state.requestSeq;
  state.opening = true;

  const normalized = normalizeTheme(options.theme, state.theme);
  state.theme = normalized.theme;
  if (normalized.warmRejected) state.warmRejected = true;
  if (options.fontSize != null || options.lineHeight != null || options.fontFamily != null || options.flow != null) {
    const extra = normalizeTheme({
      fontSize: options.fontSize,
      lineHeight: options.lineHeight,
      fontFamily: options.fontFamily,
      flow: options.flow
    }, state.theme);
    state.theme = extra.theme;
  }
  state.detectFootnotes = options.detectFootnotes !== false;
  state.hygiene = options.hygiene !== false;
  state.url = url;
  applyOuterTheme(state.theme);
  setStatus('正在打开…', true);

  try {
    const res = await fetch(url, { credentials: 'same-origin' });
    if (!res.ok) {
      const err = new Error(`HTTP ${res.status} ${res.statusText || ''}`.trim());
      err.code = 'HTTP_ERROR';
      throw err;
    }
    const blob = await res.blob();
    if (seq !== state.requestSeq) return { ok: false, error: { code: 'CANCELLED', message: '已取消' } };

    const probeFormat = await detectFormat(new File([blob], 'probe', { type: blob.type || '' }), options.name || fileNameFromUrl(url, options, ''), options.format);
    const format = probeFormat;
    if (!SUPPORTED_FORMATS.has(format)) throw new Error('UNSUPPORTED_FORMAT');
    const name = fileNameFromUrl(url, options, format);
    const file = new File([blob], name, { type: options.mimeType || blob.type || '' });

    const view = document.createElement('foliate-view');
    stage.replaceChildren(view);
    state.view = view;
    state.format = format;
    state.fixedLayout = false;
    state.sectionCount = 0;
    bindViewEvents(view, seq);

    await view.open(file);
    if (seq !== state.requestSeq) {
      try { view.close(); } catch (_) {}
      return { ok: false, error: { code: 'CANCELLED', message: '已取消' } };
    }

    const book = view.book;
    state.book = book;
    state.fixedLayout = view.isFixedLayout === true || book?.rendition?.layout === 'pre-paginated';
    state.sectionCount = Array.isArray(book?.sections) ? book.sections.length : 0;
    const meta = book?.metadata || {};
    state.title = formatLanguageMap(meta.title) || name.replace(/\.[^.]+$/, '') || '未命名书籍';
    state.author = formatContributor(meta.author);
    state.language = formatLanguageMap(meta.language);
    state.toc = normalizeToc(book?.toc || []);

    installTransformTarget(book);
    refreshRendererTheme({ initial: true });

    const initial = toLastLocation(options.initialLocation ?? options.restore ?? options.locator ?? null);
    if (initial != null) {
      await view.init({ lastLocation: initial, showTextStart: false });
    } else {
      await view.init({ showTextStart: true });
    }
    if (seq !== state.requestSeq) return { ok: false, error: { code: 'CANCELLED', message: '已取消' } };

    state.ready = true;
    state.opening = false;
    setStatus('', false);
    const payload = buildReadyPayload();
    emit('onReady', payload);
    const pending = state.pendingRelocate;
    state.pendingRelocate = null;
    if (pending) emit('onRelocate', pending);
    return { ok: true, ...payload };
  } catch (e) {
    if (seq === state.requestSeq) {
      state.opening = false;
      state.ready = false;
      const error = emitError('open', e);
      return { ok: false, error };
    }
    return { ok: false, error: { code: 'CANCELLED', message: '已取消' } };
  }
}

/* ==========================================================================
   导航与事件载荷
   ========================================================================== */
function buildRelocatePayload(detail) {
  const section = detail?.section || {};
  const loc = detail?.location || {};
  const time = detail?.time || {};
  const toc = detail?.tocItem || {};
  const fraction = clamp(Number(detail?.fraction) || 0, 0, 1);
  return {
    event: 'relocate',
    cfi: String(detail?.cfi || ''),
    fraction: round6(fraction),
    percent: round6(fraction),
    percent100: Math.round(fraction * 1000) / 10,
    sectionIndex: section.current != null ? section.current : 0,
    sectionTotal: section.total != null ? section.total : state.sectionCount,
    chapterIndex: toc.id != null ? toc.id : (section.current != null ? section.current : 0),
    chapterId: toc.id != null ? toc.id : null,
    chapterTitle: toc.label ? String(toc.label) : '',
    chapterHref: toc.href ? String(toc.href) : '',
    page: loc.current != null ? loc.current : 0,
    totalPages: loc.total != null ? loc.total : 0,
    remainingMinutes: time.total != null ? Math.max(1, Math.ceil(Number(time.total) || 0)) : 0,
    atStart: fraction <= 0.0001,
    atEnd: fraction >= 0.9999
  };
}

function resolveExternalHref(anchor, rawHref) {
  let href = '';
  try {
    const base = anchor?.ownerDocument?.baseURI || location.href;
    href = new URL(String(rawHref || anchor?.getAttribute?.('href') || ''), base).href;
  } catch (_) {
    href = String(rawHref || '').trim();
  }
  let parsed;
  try { parsed = new URL(href); } catch (_) { return ''; }
  if (!['http:', 'https:', 'mailto:', 'tel:'].includes(parsed.protocol)) return '';
  return href;
}

function bindViewEvents(view, seq) {
  view.addEventListener('relocate', (e) => {
    if (seq !== state.requestSeq) return;
    const payload = buildRelocatePayload(e.detail);
    state.lastRelocate = payload;
    if (!state.ready) {
      state.pendingRelocate = payload;
      return;
    }
    emit('onRelocate', payload);
  });

  view.addEventListener('load', (e) => {
    if (seq !== state.requestSeq) return;
    const { doc } = e.detail || {};
    if (!doc) return;
    injectDocTheme(doc);
    bindDocInteractions(doc);
  });

  /* 外链：一律拦截并交给宿主 MochiBrowserSheet */
  view.addEventListener('external-link', (e) => {
    if (seq !== state.requestSeq) return;
    e.preventDefault();
    const a = e.detail?.a;
    const href = resolveExternalHref(a, e.detail?.href_);
    if (!href) return;
    emit('onExternalLink', {
      event: 'externalLink',
      href,
      text: textOf(a).slice(0, 300),
      title: String(a?.getAttribute?.('title') || ''),
      source: 'foliate'
    });
  });

  /* 内部链接：若像私有脚注引用则拦下来弹脚注；否则不取消，由 foliate 自己跳转 */
  view.addEventListener('link', (e) => {
    if (seq !== state.requestSeq) return;
    const a = e.detail?.a;
    const href = e.detail?.href;
    if (!state.detectFootnotes || !a || !href) return;
    if (!isFootnoteAnchor(a)) return;
    e.preventDefault();
    handleFootnote(href, a).then((shown) => {
      if (!shown && seq === state.requestSeq && state.view) {
        try { state.view.goTo(href); } catch (_) { /* ignore */ }
      }
    }).catch((err) => {
      console.warn('[foliate-fallback] 脚注提取失败，退回普通跳转', err);
      if (seq === state.requestSeq && state.view) {
        try { state.view.goTo(href); } catch (_) { /* ignore */ }
      }
    });
  });
}

/* ==========================================================================
   私有脚注识别与提取（对照 EpubDocumentTransformer 的启发式，精简保留）
   ========================================================================== */
const EPUB_NS = 'http://www.idpf.org/2007/ops';

function semanticTokens(el) {
  if (!el || !el.getAttribute) return '';
  let epubType = el.getAttribute('epub:type') || '';
  try { epubType += ' ' + (el.getAttributeNS(EPUB_NS, 'type') || ''); } catch (_) { /* ignore */ }
  return `${epubType} ${el.getAttribute('role') || ''} ${el.getAttribute('rel') || ''} ${el.getAttribute('type') || ''}`.toLowerCase();
}

function hasFootnoteSemantics(el, reference) {
  const tokens = semanticTokens(el);
  if (reference && /(^|\s)(noteref|doc-noteref)(\s|$)/.test(tokens)) return true;
  if (!reference && /(^|\s)(footnote|endnote|rearnote|doc-footnote|doc-endnote)(\s|$)/.test(tokens)) return true;
  return false;
}

function hasFootnoteHint(value) {
  const candidate = String(value || '');
  return /(^|[\s_#./-])(footnotes?|endnotes?|rearnotes?|notes?|fn|en)([\s_./-]|\d|$)/i.test(candidate)
    || /(?:footnotebookmark|duokan[-_]footnote|jzyy_[a-z0-9_-]+)/i.test(candidate);
}

function isFootnoteBacklinkHint(value) {
  return /footnotebookmark[-_]?(?:start|back)/i.test(String(value || ''));
}

function hasFootnoteMarkerLabel(anchor) {
  const label = String(anchor?.textContent || '').replace(/\s+/g, '');
  if (!label || label.length > 16) return false;
  if (/^(?:[\[［【〔(（](?:[0-9０-９]{1,3}|[*＊]{1,3})[\]］】〕)）])+$/.test(label)) return true;
  if (/^[*＊]{1,3}$/.test(label)) return true;
  if (/^[①-⑳]$/.test(label)) return true;
  return false;
}

function decodeFragment(href) {
  const raw = String(href || '');
  const idx = raw.indexOf('#');
  if (idx < 0) return '';
  const fragment = raw.slice(idx + 1);
  try { return decodeURIComponent(fragment); } catch (_) { return fragment; }
}

function findFragment(doc, fragment) {
  if (!doc || !fragment) return null;
  const target = doc.getElementById ? doc.getElementById(fragment) : null;
  if (target) return target;
  const named = doc.getElementsByName ? doc.getElementsByName(fragment) : [];
  return named && named.length ? named[0] : null;
}

function isFootnoteAnchor(a) {
  if (!a) return false;
  const rawHref = String(a.getAttribute?.('href') || '').trim();
  if (!rawHref || /^(?:[a-z][a-z0-9+.-]*:|\/\/)/i.test(rawHref)) return false;
  const fragment = decodeFragment(rawHref);
  if (!fragment) return false;
  if (isFootnoteBacklinkHint(fragment) || isFootnoteBacklinkHint(a.id || '')) return false;
  if (/^jz_[a-z0-9_-]+$/i.test(a.id || '') && /^jzyy_[a-z0-9_-]+$/i.test(fragment)) return false;

  const numberedNote = /^(wz|wzyy)_([0-9]+_[0-9]+)$/i.exec(a.id || '');
  if (numberedNote) {
    const prefix = numberedNote[1].toLowerCase();
    const targetId = fragment.toLowerCase();
    if (prefix === 'wz' && targetId === 'wzyy_' + numberedNote[2]) return true;
    if (prefix === 'wzyy' && targetId === 'wz_' + numberedNote[2]) return false;
  }

  if (hasFootnoteSemantics(a, true)) return true;
  if (hasFootnoteMarkerLabel(a)) return true;
  if (hasFootnoteHint(a.getAttribute?.('class') || '') || hasFootnoteHint(a.id || '')
    || hasFootnoteHint(a.getAttribute?.('title') || '') || hasFootnoteHint(fragment)) return true;

  const doc = a.ownerDocument;
  const target = findFragment(doc, fragment);
  if (target && (hasFootnoteSemantics(target, false)
    || hasFootnoteSemantics(target.closest?.('aside,li,section,div'), false))) return true;

  const label = String(a.textContent || '').replace(/\s+/g, '');
  if (a.closest?.('sup') && (/^[0-9０-９]{1,3}$/.test(label) || hasFootnoteHint(fragment))) return true;
  return false;
}

function getReferencedType(el) {
  const tokens = semanticTokens(el).split(/\s+/);
  if (tokens.includes('doc-biblioentry') || tokens.includes('biblioentry')) return 'biblioentry';
  if (tokens.includes('definition') || tokens.includes('glossdef')) return 'definition';
  if (tokens.includes('doc-endnote') || tokens.includes('endnote') || tokens.includes('rearnote')) return 'endnote';
  if (tokens.includes('doc-footnote') || tokens.includes('footnote')) return 'footnote';
  if (tokens.includes('doc-note') || tokens.includes('note')) return 'note';
  return '';
}

function footnoteLeadingText(block, node) {
  const walker = block.ownerDocument.createTreeWalker(block, NodeFilter.SHOW_TEXT, null);
  let text = '';
  let current;
  while ((current = walker.nextNode())) {
    const relation = current.compareDocumentPosition(node);
    if (relation & Node.DOCUMENT_POSITION_CONTAINS) break;
    if (relation & Node.DOCUMENT_POSITION_FOLLOWING) {
      text += String(current.nodeValue || '');
      continue;
    }
    break;
  }
  return /^[\s\[［【〔(（\]］】〕)）\d０-９*＊①-⑳※注:：.、，,；;]*$/.test(text);
}

function footnoteContentElement(target) {
  if (!target) return null;
  const tag = String(target.tagName || '').toUpperCase();
  const inline = ['A', 'SPAN', 'SUP', 'EM', 'I', 'B', 'STRONG', 'FONT', 'SMALL'];
  if (!inline.includes(tag)) return target;
  const block = target.closest?.('p,li,dd,dt,td,blockquote,aside,section,div,figure');
  if (!block || block === target) return target;
  return footnoteLeadingText(block, target) ? block : target;
}

function sanitizeFootnoteElement(el) {
  const clone = el.cloneNode(true);
  clone.querySelectorAll('script,style,noscript,iframe,object,embed,form,input,button,select,textarea,link,meta,base,template').forEach((n) => n.remove());
  const nodes = [clone, ...clone.querySelectorAll('*')];
  for (const node of nodes) {
    if (node.nodeType !== 1 || !node.attributes) continue;
    for (const attr of Array.from(node.attributes)) {
      const name = attr.name.toLowerCase();
      if (name.startsWith('on') || ['id', 'class', 'style', 'hidden', 'aria-hidden', 'target', 'rel', 'srcset'].includes(name)) {
        node.removeAttribute(attr.name);
        continue;
      }
      if (name === 'href' || name === 'src' || name === 'xlink:href') {
        const v = String(attr.value || '').trim().toLowerCase();
        if (v.startsWith('javascript:') || v.startsWith('vbscript:') || v.startsWith('data:text/html')) {
          node.removeAttribute(attr.name);
        }
      }
    }
  }
  let html = clone.innerHTML || '';
  if (html.length > FOOTNOTE_HTML_LIMIT) html = html.slice(0, FOOTNOTE_HTML_LIMIT) + '…';
  let text = String(clone.textContent || '').replace(/\s+/g, ' ').trim();
  if (text.length > FOOTNOTE_TEXT_LIMIT) text = text.slice(0, FOOTNOTE_TEXT_LIMIT) + '…';
  return { html, text };
}

async function handleFootnote(href, anchor) {
  const book = state.book;
  if (!book || typeof book.resolveHref !== 'function') return false;
  let target;
  try { target = await book.resolveHref(href); } catch (_) { return false; }
  if (!target || typeof target.index !== 'number') return false;
  const section = book.sections?.[target.index];
  if (!section || typeof section.createDocument !== 'function') return false;
  const doc = await section.createDocument();
  let el = null;
  try { el = target.anchor ? target.anchor(doc) : null; } catch (_) { return false; }
  if (el && el.startContainer) {
    const sc = el.startContainer;
    el = sc.nodeType === 1 ? sc : sc.parentElement;
  }
  if (!el) return false;
  el = footnoteContentElement(el);
  if (!el) return false;
  const type = getReferencedType(el) || 'footnote';
  const sanitized = sanitizeFootnoteElement(el);
  if (!sanitized.text && !sanitized.html) return false;
  emit('onFootnoteTap', {
    event: 'footnote',
    href: String(href || ''),
    label: textOf(anchor).slice(0, 64) || '脚注',
    title: String(anchor?.getAttribute?.('title') || ''),
    html: sanitized.html,
    text: sanitized.text,
    type,
    hidden: el.matches?.('aside') && type === 'footnote',
    source: 'foliate',
    sectionIndex: target.index,
    cfi: state.lastRelocate?.cfi || ''
  });
  return true;
}

/* Duokan / WeRead 这类非 <a> 的私有脚注标记：捕获点击后直接回传 */
const boundDocs = new WeakSet();
function bindDocInteractions(doc) {
  if (!doc || boundDocs.has(doc)) return;
  boundDocs.add(doc);
  doc.addEventListener('click', (ev) => {
    if (!state.detectFootnotes) return;
    const target = ev.target;
    if (!target || !target.closest) return;
    if (target.closest('a[href]')) return;

    const duokan = target.closest('img.duokan-footnote');
    if (duokan) {
      const alt = String(duokan.getAttribute('alt') || '').trim();
      if (!alt) return;
      ev.preventDefault();
      emit('onFootnoteTap', {
        event: 'footnote', href: '', label: '脚注', title: String(duokan.getAttribute('title') || ''),
        html: '', text: alt.slice(0, FOOTNOTE_TEXT_LIMIT), type: 'footnote', hidden: false,
        source: 'duokan-alt', sectionIndex: state.lastRelocate?.sectionIndex ?? 0, cfi: state.lastRelocate?.cfi || ''
      });
      return;
    }

    const wr = target.closest('span.reader_footer_note[data-wr-footernote]');
    if (wr) {
      const raw = String(wr.getAttribute('data-wr-footernote') || '').trim();
      if (!raw) return;
      ev.preventDefault();
      const text = raw.replace(/<[^>]*>/g, ' ').replace(/\s+/g, ' ').trim();
      emit('onFootnoteTap', {
        event: 'footnote', href: '', label: textOf(wr).slice(0, 64) || '脚注', title: '',
        html: escapeHtml(raw).slice(0, FOOTNOTE_HTML_LIMIT), text: text.slice(0, FOOTNOTE_TEXT_LIMIT),
        type: 'footnote', hidden: false, source: 'weread-attr',
        sectionIndex: state.lastRelocate?.sectionIndex ?? 0, cfi: state.lastRelocate?.cfi || ''
      });
    }
  }, true);
}

/* ==========================================================================
   公开 API
   ========================================================================== */
async function goTo(cfiOrFraction) {
  if (!state.view) return { ok: false, error: { code: 'NOT_OPEN', message: '尚未打开书籍' } };
  let target;
  if (typeof cfiOrFraction === 'number' && Number.isFinite(cfiOrFraction)) {
    target = { fraction: clamp(cfiOrFraction, 0, 1) };
  } else if (typeof cfiOrFraction === 'string') {
    const s = cfiOrFraction.trim();
    if (!s) return { ok: false, error: { code: 'INVALID_TARGET', message: '空目标' } };
    if (/^epubcfi\(/i.test(s)) target = s;
    else if (/^(?:0(?:\.\d+)?|1(?:\.0+)?)$/.test(s)) target = { fraction: clamp(Number(s), 0, 1) };
    else target = s;
  } else if (cfiOrFraction && typeof cfiOrFraction === 'object') {
    if (typeof cfiOrFraction.cfi === 'string' && cfiOrFraction.cfi) target = cfiOrFraction.cfi;
    else if (typeof cfiOrFraction.fraction === 'number' && Number.isFinite(cfiOrFraction.fraction)) {
      target = { fraction: clamp(cfiOrFraction.fraction, 0, 1) };
    } else if (typeof cfiOrFraction.href === 'string' && cfiOrFraction.href) target = cfiOrFraction.href;
    else if (typeof cfiOrFraction.index === 'number') {
      target = { index: cfiOrFraction.index };
      if (typeof cfiOrFraction.anchor === 'number') target.anchor = cfiOrFraction.anchor;
    } else if (typeof cfiOrFraction.value === 'string') return goTo(cfiOrFraction.value);
  }
  if (target == null) return { ok: false, error: { code: 'INVALID_TARGET', message: '无法识别的跳转目标' } };
  try {
    const resolved = await state.view.goTo(target);
    return {
      ok: !!resolved,
      index: resolved && typeof resolved.index === 'number' ? resolved.index : null,
      cfi: state.lastRelocate?.cfi || ''
    };
  } catch (e) {
    const error = emitError('goTo', e);
    return { ok: false, error };
  }
}

async function prev() {
  if (!state.view) return { ok: false, error: { code: 'NOT_OPEN', message: '尚未打开书籍' } };
  try { await state.view.prev(); return { ok: true }; }
  catch (e) { return { ok: false, error: emitError('prev', e) }; }
}

async function next() {
  if (!state.view) return { ok: false, error: { code: 'NOT_OPEN', message: '尚未打开书籍' } };
  try { await state.view.next(); return { ok: true }; }
  catch (e) { return { ok: false, error: emitError('next', e) }; }
}

function setTheme(themeInput) {
  const normalized = normalizeTheme(themeInput, state.theme);
  state.theme = normalized.theme;
  if (normalized.warmRejected) state.warmRejected = true;
  applyOuterTheme(state.theme);
  refreshRendererTheme({ initial: false });
  return { ok: true, theme: { ...state.theme }, warmRejected: normalized.warmRejected || state.warmRejected };
}

function getState() {
  const loc = state.lastRelocate;
  return {
    engine: 'foliate-js',
    engineVersion: ENGINE_VERSION,
    foliateCommit: FOLIATE_COMMIT,
    ready: state.ready,
    opening: state.opening,
    format: state.format,
    url: state.url,
    title: state.title,
    author: state.author,
    language: state.language,
    fixedLayout: state.fixedLayout,
    sectionCount: state.sectionCount,
    tocCount: countToc(state.toc),
    cfi: loc?.cfi || '',
    fraction: loc?.fraction ?? 0,
    percent: loc?.percent ?? 0,
    percent100: loc?.percent100 ?? 0,
    chapterTitle: loc?.chapterTitle || '',
    chapterIndex: loc?.chapterIndex ?? 0,
    sectionIndex: loc?.sectionIndex ?? 0,
    page: loc?.page ?? 0,
    totalPages: loc?.totalPages ?? 0,
    remainingMinutes: loc?.remainingMinutes ?? 0,
    atStart: loc?.atStart ?? false,
    atEnd: loc?.atEnd ?? false,
    theme: { ...state.theme },
    flow: state.theme.flow,
    warmColorRejected: state.warmRejected,
    detectFootnotes: state.detectFootnotes,
    hygiene: state.hygiene,
    hooks: Array.from(state.hooks.keys())
  };
}

function getToc() {
  return state.toc;
}

function on(event, handler) {
  if (typeof handler !== 'function') return () => {};
  const key = String(event || '').toLowerCase();
  if (!listeners.has(key)) listeners.set(key, new Set());
  listeners.get(key).add(handler);
  return () => { listeners.get(key)?.delete(handler); };
}

async function invoke(method, payload) {
  let args = payload;
  if (typeof args === 'string') {
    const trimmed = args.trim();
    if (!trimmed) args = {};
    else {
      try { args = JSON.parse(trimmed); }
      catch (_) { return { ok: false, error: { code: 'INVALID_JSON', message: 'payload 不是合法 JSON' } }; }
    }
  }
  if (args == null) args = {};
  try {
    switch (String(method || '')) {
      case 'openBook': {
        const url = args.url || args.src || '';
        const { url: _u, src: _s, ...options } = args;
        return await openBook(url, options);
      }
      case 'goTo':
        return await goTo(args.cfi ?? args.fraction ?? args.href ?? args.value ?? args.target ?? null);
      case 'prev':
        return await prev();
      case 'next':
        return await next();
      case 'setTheme':
        return setTheme(args.theme ?? args);
      case 'getState':
        return getState();
      case 'getToc':
        return getToc();
      case 'closeBook':
      case 'destroy':
        closeBook();
        return { ok: true };
      case 'whenReady':
        return { ok: true };
      default:
        return { ok: false, error: { code: 'UNKNOWN_METHOD', message: `未知方法：${method}` } };
    }
  } catch (e) {
    const error = emitError(String(method || 'invoke'), e);
    return { ok: false, error };
  }
}

const api = {
  version: ENGINE_VERSION,
  foliateCommit: FOLIATE_COMMIT,
  openBook,
  goTo,
  prev,
  next,
  setTheme,
  getState,
  getToc,
  closeBook,
  destroy: closeBook,
  registerTransformHook,
  on,
  invoke,
  whenReady: () => Promise.resolve()
};

installBuiltinHooks();

window.__shufangFoliate = api;
window.FoliateReader = api;

/* 回放预启动队列与监听器 */
const boot = window.__shufangFoliateBoot;
if (boot && boot !== api) {
  try { boot.markLoaded(); } catch (_) { /* ignore */ }
  for (const entry of boot.listeners.splice(0)) api.on(entry.event, entry.handler);
  for (const item of boot.queue.splice(0)) {
    Promise.resolve(api.invoke(item.method, item.payload)).then(item.resolve, item.reject);
  }
}

/* 手动预览：index.html?book=<encoded url>&theme=oled&flow=scrolled&restore=0.3 */
try {
  const params = new URLSearchParams(location.search);
  const bookUrl = params.get('book');
  if (bookUrl) {
    const options = {};
    if (params.get('theme')) options.theme = params.get('theme');
    if (params.get('flow')) options.flow = params.get('flow');
    if (params.get('format')) options.format = params.get('format');
    if (params.get('restore')) options.initialLocation = params.get('restore');
    api.openBook(bookUrl, options);
  }
} catch (_) { /* ignore */ }
