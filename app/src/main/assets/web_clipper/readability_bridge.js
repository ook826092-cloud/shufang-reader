/* ==========================================================================
   随身书房 · 网页剪藏 · MochiBrowserSheet WebView 提取桥接脚本（readability_bridge.js）
   Version: 1.0.0

   用途：
   针对强 JS 渲染的单页应用 / 动态站点，在 MochiBrowserSheet 的 WebView 里读取
   「渲染后的 DOM」，再交给原生 WebClipperService.clipHtml(...) 生成离线 Markdown。

   两种用法（都在 onPageFinished 之后、用户点「存为离线文章」时执行）：
   1) 可选增强：先注入官方 Mozilla Readability.js（Apache-2.0，单文件 Readability.js）：
        webView.evaluateJavascript(readabilitySource, null)
      本脚本检测到 window.Readability 时优先用它提取正文；
   2) 无论是否注入 Readability，都执行本脚本：
        webView.evaluateJavascript(bridgeSource, ValueCallback { raw ->
            val json = WebViewBridgeResultDecoder.decodeEvaluatedString(raw)
            // json 形如：
            // {"ok":true,"engine":"readability","url":"https://…","title":"…","byline":"…",
            //  "siteName":"…","publishedTime":"…","excerpt":"…","html":"<!doctype html>…",
            //  "textLength":1234,"truncated":false}
        })

   说明：
   - 没有 window.Readability 时自动回退为「克隆 DOM → 去噪 → 返回完整 HTML 快照」；
   - 返回值永远是 JSON 字符串（Android evaluateJavascript 会再包一层 JSON 字符串字面量，
     用 WebViewBridgeResultDecoder.decodeEvaluatedString 解包）；
   - 仅做只读 DOM 提取，不发起任何网络请求、不修改当前页面。
   ========================================================================== */
(function () {
  'use strict';

  var VERSION = '1.0.0';
  var MAX_HTML_CHARS = 1500000; // 1.5M 字符上限，超出截断并标记 truncated
  var MIN_READABILITY_TEXT = 120;

  var NOISE_SELECTOR = [
    'script', 'style', 'noscript', 'template', 'iframe', 'frame', 'frameset',
    'object', 'embed', 'applet', 'form', 'button', 'select', 'textarea', 'option', 'optgroup',
    'svg', 'canvas', 'video', 'audio', 'source', 'track', 'map', 'area', 'dialog',
    'nav', 'footer', 'aside', '[hidden]', '[aria-hidden="true"]',
    '[role="navigation"]', '[role="banner"]', '[role="contentinfo"]', '[role="complementary"]',
    '[role="search"]', '[role="menu"]', '[role="menubar"]', '[role="toolbar"]',
    '[role="dialog"]', '[role="alertdialog"]',
    'ins.adsbygoogle', 'amp-ad', 'amp-embed', 'amp-sticky-ad',
    '[data-ad]', '[data-ad-slot]', '[data-google-query-id]', '[data-ad-client]'
  ].join(',');

  var NOISE_WORD = new RegExp(
    '(?:^|[\\s_-])(?:' +
      'ad|ads|adv|advert(?:isement|ising|orial)?|adsbygoogle|adbox|adwrap|ad-slot|ad-unit|ad-container|' +
      'sponsor(?:ed|ship)?|promo(?:ted|tion)?|banner|coupon|' +
      'popup|modal|overlay-mask|lightbox|cookie|consent|gdpr|ccpa|' +
      'newsletter|subscribe|subscription|paywall|' +
      'share|sharing|social|socials|sns|follow|' +
      'comment|comments|commentlist|disqus|reply|respond|' +
      'related|relate|recommend(?:ed|ation)?|trending|popular|hot-list|read-more|more-stories|' +
      'sidebar|widget|breadcrumb(?:s)?|pagination|pager|paging|toolbar|navbar|navigation|nav|menu|' +
      'footer|site-footer|masthead|' +
      'outbrain|taboola|mgid|dable|' +
      'qrcode|download-app|app-download|livechat|chat-widget|' +
      'author-bio|about-author|tags|tag-list|post-tags' +
    ')(?:$|[\\s_-])',
    'i'
  );
  var STRONG_NOISE = /(?:ad|ads|advert|adsbygoogle|ad-slot|ad-unit|ad-container|sponsor|promo|comment|comments|disqus|related|recommend|share|sharing|social|newsletter|subscribe|cookie|consent|popup|modal|widget|outbrain|taboola|mgid|dable|banner|paywall|coupon)/i;
  var WRAPPER_HINT = /(?:^|[\s_-])(?:layout|wrapper|container|shell|page|site|root|app|has|with|main)(?:$|[\s_-])/i;
  var POSITIVE_WORD = /(?:^|[\s_-])(?:article|post|entry|content|contents|main|story|prose|markdown|rich_media|richmedia|articlebody|article-body|post-content|entry-content|blog-post|post-body|detail|text-body|body-text)(?:$|[\s_-])/i;
  var TRACKING_IMG = /(?:doubleclick\.net|googlesyndication\.com|google-analytics\.com|googletagmanager\.com|scorecardresearch\.com|quantserve\.com|pixel\.wp\.com|facebook\.com\/tr|amazon-adsystem\.com|taboola\.com|outbrain\.com|mgid\.com|dable\.io|(?:^|[\/_.-])(?:pixel|spacer|blank|transparent|tracking|beacon|1x1|loading)(?:[\/_.-]|$))/i;

  function escHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }
  function escAttr(value) { return escHtml(value); }

  function cleanText(value) {
    return String(value == null ? '' : value).replace(/[\s\u00A0\u3000]+/g, ' ').trim();
  }

  function absoluteHttpUrl(raw) {
    var text = String(raw == null ? '' : raw).trim();
    if (!text || text.length > 4096) return '';
    if (/^(?:data|javascript|vbscript|file|blob|about|content|intent):/i.test(text)) return '';
    try {
      var parsed = new URL(text, document.baseURI || location.href);
      if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return '';
      return parsed.href;
    } catch (err) {
      return '';
    }
  }

  function metaContent(selectors) {
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (!el) continue;
      var value = cleanText(el.getAttribute('content') || el.getAttribute('href') || '');
      if (value) return value;
    }
    return '';
  }

  function captureMeta() {
    var byline = metaContent([
      'meta[name="author"]', 'meta[property="article:author"]', 'meta[name="parsely-author"]'
    ]);
    if (!byline) {
      var authorEl = document.querySelector('[rel="author"], [itemprop="author"] [itemprop="name"], .byline, [class*="byline"], [class*="author-name"]');
      if (authorEl) byline = cleanText(authorEl.textContent || '');
    }
    var timeEl = document.querySelector('article time[datetime], time[datetime]');
    return {
      title: metaContent(['meta[property="og:title"]', 'meta[name="twitter:title"]']) || cleanText(document.title || ''),
      byline: byline,
      siteName: metaContent(['meta[property="og:site_name"]', 'meta[name="application-name"]']),
      publishedTime: metaContent(['meta[property="article:published_time"]', 'meta[name="pubdate"]', 'meta[name="date"]']) || (timeEl ? cleanText(timeEl.getAttribute('datetime') || timeEl.textContent || '') : ''),
      excerpt: metaContent(['meta[property="og:description"]', 'meta[name="twitter:description"]', 'meta[name="description"]']),
      heroImage: absoluteHttpUrl(metaContent([
        'meta[property="og:image"]', 'meta[property="og:image:url"]', 'meta[name="twitter:image"]', 'link[rel="image_src"]'
      ]))
    };
  }

  function isHidden(el) {
    if (!el || !el.getAttribute) return false;
    if (el.hasAttribute('hidden')) return true;
    if (String(el.getAttribute('aria-hidden') || '').toLowerCase() === 'true') return true;
    var style = String(el.getAttribute('style') || '').toLowerCase().replace(/\s+/g, '');
    return style.indexOf('display:none') >= 0 || style.indexOf('visibility:hidden') >= 0;
  }

  function isNoiseElement(el, bodyTextLength) {
    var tag = String(el.tagName || '').toLowerCase();
    if (tag === 'body' || tag === 'html' || tag === 'article' || tag === 'main') return false;
    var classId = ((el.getAttribute('class') || '') + ' ' + (el.getAttribute('id') || '')).toLowerCase().trim();
    if (!classId || !NOISE_WORD.test(classId)) return false;
    if (POSITIVE_WORD.test(classId)) return false;
    if (el.querySelector && el.querySelector('article, main')) return false;
    if (!STRONG_NOISE.test(classId) && WRAPPER_HINT.test(classId)) return false;
    if (bodyTextLength > 0 && el.querySelectorAll && el.querySelectorAll('p').length >= 4) {
      var textLen = cleanText(el.textContent || '').length;
      if (textLen >= bodyTextLength * 0.6) return false;
    }
    return true;
  }

  function cleanTree(root) {
    if (!root || !root.querySelectorAll) return;
    var bodyTextLength = cleanText(root.textContent || '').length;
    var noiseNodes = Array.prototype.slice.call(root.querySelectorAll(NOISE_SELECTOR));
    for (var i = 0; i < noiseNodes.length; i++) {
      var node = noiseNodes[i];
      if (node.parentNode) node.parentNode.removeChild(node);
    }
    var all = Array.prototype.slice.call(root.querySelectorAll('*'));
    for (var j = 0; j < all.length; j++) {
      var el = all[j];
      if (!el.parentNode) continue;
      if (isHidden(el)) { el.parentNode.removeChild(el); continue; }
      if (isNoiseElement(el, bodyTextLength)) { el.parentNode.removeChild(el); continue; }
    }
    var imgs = Array.prototype.slice.call(root.querySelectorAll('img'));
    for (var k = 0; k < imgs.length; k++) {
      var img = imgs[k];
      if (!img.parentNode) continue;
      var w = parseFloat(img.getAttribute('width') || '');
      var h = parseFloat(img.getAttribute('height') || '');
      if ((!isNaN(w) && w <= 2) || (!isNaN(h) && h <= 2)) { img.parentNode.removeChild(img); continue; }
      var style = String(img.getAttribute('style') || '').toLowerCase();
      if (/(?:^|;)\s*(?:width|height)\s*:\s*[0-2](?:\.\d+)?px/.test(style)) { img.parentNode.removeChild(img); continue; }
      var src = String(img.getAttribute('src') || img.getAttribute('data-src') || '');
      if (src && TRACKING_IMG.test(src)) img.parentNode.removeChild(img);
    }
  }

  function runReadability() {
    if (typeof window.Readability !== 'function') return null;
    try {
      var sourceDoc = document.cloneNode(true);
      if (sourceDoc.body) cleanTree(sourceDoc.body);
      var reader = new window.Readability(sourceDoc, { charThreshold: 300, keepClasses: false });
      var parsed = reader.parse();
      if (!parsed || !parsed.content) return null;
      var plainText = cleanText(String(parsed.content).replace(/<[^>]+>/g, ' '));
      if (plainText.length < MIN_READABILITY_TEXT) return null;
      var meta = captureMeta();
      var title = cleanText(parsed.title || meta.title || document.title);
      var byline = cleanText(parsed.byline || meta.byline);
      var siteName = cleanText(parsed.siteName || meta.siteName);
      var published = cleanText(parsed.publishedTime || meta.publishedTime);
      var excerpt = cleanText(parsed.excerpt || meta.excerpt);
      var lang = String(document.documentElement.getAttribute('lang') || '').trim();
      var html = '<!doctype html><html' + (lang ? ' lang="' + escAttr(lang) + '"' : '') + '><head>'
        + '<meta charset="utf-8">'
        + '<title>' + escHtml(title) + '</title>'
        + '<meta property="og:title" content="' + escAttr(title) + '">'
        + (byline ? '<meta name="author" content="' + escAttr(byline) + '">' : '')
        + (siteName ? '<meta property="og:site_name" content="' + escAttr(siteName) + '">' : '')
        + (published ? '<meta property="article:published_time" content="' + escAttr(published) + '">' : '')
        + (excerpt ? '<meta name="description" content="' + escAttr(excerpt) + '">' : '')
        + (meta.heroImage ? '<meta property="og:image" content="' + escAttr(meta.heroImage) + '">' : '')
        + '</head><body><article class="readability-content">' + parsed.content + '</article></body></html>';
      return {
        engine: 'readability',
        title: title,
        byline: byline,
        siteName: siteName,
        publishedTime: published,
        excerpt: excerpt,
        html: html,
        textLength: plainText.length
      };
    } catch (err) {
      return { error: String((err && err.message) || err) };
    }
  }

  function fallbackSnapshot() {
    var clone = document.documentElement.cloneNode(true);
    var body = clone.querySelector('body');
    if (body) cleanTree(body);
    var dirty = Array.prototype.slice.call(clone.querySelectorAll('script, style, noscript, template, iframe, object, embed, link[rel="preload"], link[rel="prefetch"]'));
    for (var i = 0; i < dirty.length; i++) {
      var node = dirty[i];
      if (node.parentNode) node.parentNode.removeChild(node);
    }
    var meta = captureMeta();
    var text = body ? cleanText(body.textContent || '') : '';
    return {
      engine: 'dom-snapshot',
      title: cleanText(meta.title || document.title || ''),
      byline: meta.byline || '',
      siteName: meta.siteName || '',
      publishedTime: meta.publishedTime || '',
      excerpt: meta.excerpt || '',
      html: '<!doctype html>\n' + clone.outerHTML,
      textLength: text.length
    };
  }

  function extractPayload() {
    var meta = captureMeta();
    var result = null;
    var readabilityError = '';
    var readabilityResult = runReadability();
    if (readabilityResult && readabilityResult.error) {
      readabilityError = readabilityResult.error;
    } else if (readabilityResult) {
      result = readabilityResult;
    }
    if (!result) result = fallbackSnapshot();
    var html = String(result.html || '');
    var truncated = false;
    if (html.length > MAX_HTML_CHARS) {
      html = html.slice(0, MAX_HTML_CHARS);
      truncated = true;
    }
    var payload = {
      ok: true,
      engine: result.engine || 'dom-snapshot',
      version: VERSION,
      url: String(location.href || ''),
      title: result.title || meta.title || cleanText(document.title || ''),
      byline: result.byline || meta.byline || '',
      siteName: result.siteName || meta.siteName || '',
      publishedTime: result.publishedTime || meta.publishedTime || '',
      excerpt: result.excerpt || meta.excerpt || '',
      html: html,
      textLength: result.textLength || 0,
      truncated: truncated
    };
    if (readabilityError) payload.readabilityError = readabilityError;
    return JSON.stringify(payload);
  }

  try {
    window.__shufangClipperBridge = {
      version: VERSION,
      extract: extractPayload
    };
    return extractPayload();
  } catch (err) {
    return JSON.stringify({
      ok: false,
      engine: 'dom-snapshot',
      version: VERSION,
      error: String((err && err.message) || err)
    });
  }
})()
