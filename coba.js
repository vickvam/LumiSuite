const { chromium } = require('playwright')
const page = (id, origin) => `<!doctype html><meta name="referrer" content="strict-origin-when-cross-origin"><body style="margin:0"><div id="p"></div><script>
window.log=[];function onYouTubeIframeAPIReady(){window.p=new YT.Player('p',{width:'640',height:'360',videoId:'${id}',playerVars:{autoplay:1,playsinline:1,mute:1,origin:location.origin},events:{onReady:()=>{log.push('siap');p.playVideo()},onStateChange:e=>log.push('k'+e.data),onError:e=>log.push('GALAT'+e.data)}})}
</script><script src="https://www.youtube.com/iframe_api"></script>`
;(async () => {
  const b = await chromium.launch({ channel: 'chrome', headless: true, args: ['--autoplay-policy=no-user-gesture-required'] })
  for (const host of ['com.vickvam.lumitube', 'example.com', 'www.wikipedia.org']) for (const id of ['aqz-KE-bpKQ', 'jNQXAC9IVRw', 'dQw4w9WgXcQ', 'M7lc1UVf-VE']) {
    const c = await b.newContext(); const t = await c.newPage(); let play = ''
    t.on('response', async r => { if (/youtubei\/v1\/player/.test(r.url())) try { const j = await r.json(); play += ' ' + JSON.stringify(j.playabilityStatus).slice(0, 160) } catch (e) {} })
    await t.route('https://' + host + '/**', r => r.fulfill({ status: 200, contentType: 'text/html', body: page(id) }))
    await t.goto('https://' + host + '/'); await t.waitForTimeout(14000)
    const at = await t.evaluate(() => ({ log, t: window.p && p.getCurrentTime ? p.getCurrentTime() : null }))
    let words = ''; for (const f of t.frames()) if (/embed/.test(f.url())) words = (await f.evaluate(() => document.body.innerText + ' ## ' + [...document.querySelectorAll('video')].map(v => v.readyState + ',' + v.paused + ',' + v.currentTime + ',' + (v.error && v.error.message)).join(';')).catch(e => String(e))).replace(/\s+/g, ' ').slice(0, 260)
    console.log('COBA', host, id, JSON.stringify(at), '|', words, '|', play)
    await c.close()
  }
  await b.close()
})()
