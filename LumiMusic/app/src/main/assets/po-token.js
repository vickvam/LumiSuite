// Runs BotGuard inside the WebView and mints PO Tokens. The WebView calls into Kotlin by `Lumi.done` / `Lumi.error`.
// The check comes from YouTube's own home page (window.ytAtN): program, globalName, interpreter, and the visitor it was served for.
var __lumi = {};
__lumi.fns = null;
__lumi.signal = null;
__lumi.minter = null;

__lumi.start = function (program, globalName, eventId) {
  return new Promise(function (resolve, reject) {
    try {
      window.yt = window.yt || {};
      window.yt.config_ = window.yt.config_ || {};
      window.yt.config_.EVENT_ID = eventId;
      var vm = window[globalName];
      if (!vm || !vm.a) return reject(new Error("VM tidak ada"));
      var nop = function () {};
      var cb = function (snapshot, shutdown, passEvent, checkCamera) {
        __lumi.fns = { snapshot: snapshot, shutdown: shutdown };
      };
      vm.a(program, cb, true, undefined, nop, [[], []], undefined, false, [nop, nop, nop, nop, nop]);
      var t0 = Date.now();
      var iv = setInterval(function () {
        if (__lumi.fns && __lumi.fns.snapshot) { clearInterval(iv); resolve("ok"); }
        else if (Date.now() - t0 > 10000) { clearInterval(iv); reject(new Error("VM tidak menjawab")); }
      }, 10);
    } catch (e) { reject(e); }
  });
};

__lumi.snapshot = function (binding) {
  return new Promise(function (resolve, reject) {
    if (!__lumi.fns || !__lumi.fns.snapshot) return reject(new Error("VM belum siap"));
    try {
      __lumi.signal = [];
      __lumi.fns.snapshot(function (answer) {
        resolve(JSON.stringify({ answer: answer, signal: __lumi.signal.length }));
      }, [binding, undefined, __lumi.signal, false]);
    } catch (e) { reject(e); }
  });
};

__lumi.minter = function (tokenB64) {
  return new Promise(function (resolve, reject) {
    try {
      var get = __lumi.signal && __lumi.signal[0];
      if (typeof get !== "function") return reject(new Error("Pembuat token tidak ada"));
      var bin = atob(tokenB64.replace(/-/g, "+").replace(/_/g, "/").replace(/\./g, "="));
      var bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      Promise.resolve(get(bytes)).then(function (cb) {
        if (typeof cb !== "function") return reject(new Error("Kunci token ditolak"));
        __lumi.minter = cb;
        resolve("ok");
      }).catch(reject);
    } catch (e) { reject(e); }
  });
};

__lumi.mint = function (text) {
  return new Promise(function (resolve, reject) {
    try {
      if (typeof __lumi.minter !== "function") return reject(new Error("Pembuat token belum ada"));
      var input = new TextEncoder().encode(text);
      Promise.resolve(__lumi.minter(input)).then(function (out) {
        if (!out || typeof out.length !== "number") return reject(new Error("Token kosong"));
        var s = "";
        for (var i = 0; i < out.length; i++) s += String.fromCharCode(out[i]);
        resolve(btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, ""));
      }).catch(reject);
    } catch (e) { reject(e); }
  });
};
true;