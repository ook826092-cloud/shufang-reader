/* ==========================================================================
   随身书房 · foliate-js 备用渲染核（预启动队列桩）
   - 经典脚本，先于 ES Module 执行；宿主 onPageFinished 里过早调用
     window.__shufangFoliate.invoke(...) 时先入队，模块加载完自动回放。
   ========================================================================== */
(function (global) {
  'use strict';

  var queue = [];
  var listeners = [];
  var readyResolvers = [];
  var loaded = false;

  function invoke(method, payload) {
    var api = global.__shufangFoliate;
    if (loaded && api && !api.__stub) return api.invoke(method, payload);
    return new Promise(function (resolve, reject) {
      queue.push({ method: method, payload: payload, resolve: resolve, reject: reject });
    });
  }

  function on(event, handler) {
    if (typeof handler !== 'function') return function () {};
    var entry = { event: String(event), handler: handler };
    listeners.push(entry);
    return function off() {
      var index = listeners.indexOf(entry);
      if (index >= 0) listeners.splice(index, 1);
    };
  }

  function whenReady() {
    return loaded ? Promise.resolve() : new Promise(function (resolve) {
      readyResolvers.push(resolve);
    });
  }

  var stub = { __stub: true, invoke: invoke, on: on, whenReady: whenReady };
  global.__shufangFoliate = stub;
  global.FoliateReader = { invoke: invoke, on: on, whenReady: whenReady };

  global.__shufangFoliateBoot = {
    queue: queue,
    listeners: listeners,
    markLoaded: function () {
      loaded = true;
      var resolvers = readyResolvers.splice(0);
      for (var i = 0; i < resolvers.length; i++) {
        try { resolvers[i](); } catch (_) { /* ignore */ }
      }
    }
  };
})(window);
