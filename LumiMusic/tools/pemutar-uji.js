// Stands for YouTube's own player in the tests, where YouTube itself can't be relied on: the same calls, a clock for a picture.
// "TERTUTUP123" can't be shown outside of YouTube; every other one lasts 40 seconds.
(function () {
  window.YT = { Player: function (id, o) {
    var me = this, v = o.playerVars || {}, t = v.start || 0, s = -1, box = document.createElement('div'), old = document.getElementById(id), rate = 1, loud = 100
    box.id = id; old.parentNode.replaceChild(box, old)
    box.style.cssText = 'color:#fff;font:600 6vmin sans-serif;display:flex;flex-direction:column;align-items:center;justify-content:center;background:linear-gradient(#333,#111)'
    function draw() { box.innerHTML = '<div>PEMUTAR CONTOH</div><div>' + o.videoId + '</div><div>' + (s == 1 ? 'diputar' : s == 2 ? 'dijeda' : s == 0 ? 'selesai' : 'siap') + ' ' + t.toFixed(0) + ' dtk</div><div>' + innerWidth + ' x ' + innerHeight + '</div>' }
    function to(n) { if (n == s) return; s = n; console.log('PEMUTAR ' + o.videoId + ' keadaan ' + s + ' detik ' + t.toFixed(1)); draw(); o.events.onStateChange({ data: s, target: me }) }
    me.playVideo = function () { if (s == 0) t = 0; to(1) }; me.pauseVideo = function () { if (s == 1) to(2) }; me.seekTo = function (x) { t = x; if (s == 0) to(1); draw() }
    me.getDuration = function () { return 40 }; me.getCurrentTime = function () { return t }; me.getPlayerState = function () { return s }
    me.setPlaybackRate = function (r) { rate = r }; me.setVolume = function (x) { loud = x }; me.unMute = function () {}
    box.onclick = function () { if (s == 1) me.pauseVideo(); else me.playVideo() }
    setInterval(function () { if (s == 1) { t += 0.25 * rate; if (t >= 40) { t = 40; to(0) } else draw() } }, 250)
    setTimeout(function () { draw(); console.log('PEMUTAR ' + o.videoId + ' siap, dari ' + document.location.origin + ', mulai ' + t); if (o.videoId == 'TERTUTUP123') o.events.onError({ data: 150 }); else { o.events.onReady({ target: me }); if (v.autoplay) me.playVideo() } }, 400)
  } }
  setTimeout(function () { window.onYouTubeIframeAPIReady() }, 50)
})()
