/* ==========================================================================
   随身书房 · md-engine 演示启动（standalone / 离线样张）
   - HTTP(S) / WebViewAssetLoader：fetch('test_doc.md') 载入样张
   - file:// 双击：回退加载同目录生成的 test_doc.js
   - 支持 ?theme=oled 与 ?restore=<headingId|0.42>
   - 生产宿主可不用本文件：直接调用 window.ShufangMd.open(markdown, opts)
   ========================================================================== */
(function () {
  'use strict';
  function boot() {
    var flow = document.getElementById('sf-flow');
    var params = new URLSearchParams(location.search);
    var initialTheme = params.get('theme') === 'oled' ? 'oled' : 'morning';
    var toggle = document.getElementById('sfThemeToggle');
    if (toggle) {
      toggle.addEventListener('click', function () {
        var next = window.ShufangMd.getTheme() === 'oled' ? 'morning' : 'oled';
        window.ShufangMd.setTheme(next);
        toggle.setAttribute('aria-pressed', next === 'oled' ? 'true' : 'false');
      });
    }
    function start(text) {
      var opts = { theme: initialTheme };
      var rv = params.get('restore');
      if (rv) {
        if (/^[0-9.]+$/.test(rv)) opts.restore = { scrollRatio: parseFloat(rv) };
        else opts.restore = { headingId: rv };
      }
      window.ShufangMd.open(text, opts).then(function () {
        document.documentElement.classList.add('md-ready');
      });
    }
    function fail(msg) {
      if (flow) flow.innerHTML = '<div class="sf-empty">' + msg + '</div>';
    }
    if (location.protocol === 'file:') {
      if (window.__SF_TEST_DOC) { start(window.__SF_TEST_DOC); return; }
      var s = document.createElement('script');
      s.src = 'test_doc.js';
      s.onload = function () {
        if (window.__SF_TEST_DOC) start(window.__SF_TEST_DOC);
        else fail('无法载入演示文稿');
      };
      s.onerror = function () { fail('无法载入演示文稿：请通过本地 HTTP 服务打开 index.html，或用 ShufangMd.open(markdown) 注入正文。'); };
      document.head.appendChild(s);
      return;
    }
    fetch('test_doc.md', { cache: 'no-store' })
      .then(function (res) { if (!res.ok) throw new Error('HTTP ' + res.status); return res.text(); })
      .then(start)
      .catch(function (err) {
        if (window.__SF_TEST_DOC) { start(window.__SF_TEST_DOC); return; }
        fail('无法加载 test_doc.md：' + (err && err.message ? err.message : err));
      });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();
