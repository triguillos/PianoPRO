/* Modo Atril: esta página recibe del móvil las órdenes de la partitura y las repite aquí.
   Escrito en ES5 para que funcione en navegadores antiguos (Android 8). */
(function(){
  var BAR = 44;
  var scale = parseFloat(localStorage.getItem('atrilZoom') || '1.4') || 1.4;
  var state = { xml: null, zoom: 0.75, title: '', shade: 'null', wrong: false, hint: false, vis: true, cursor: -1 };
  var rendering = false, renderedXml = null;
  /* Otros ajustes de la página que manda el móvil (notas proporcionales, subdivisiones...): función -> llamada */
  var jsCalls = {};
  var appVersion = null;   /* versión de la app del móvil con la que se abrió esta página */

  var css = document.createElement('style');
  css.textContent = 'body{padding-top:' + BAR + 'px !important}' +
    '#atrilBar{position:fixed;top:0;left:0;right:0;height:' + BAR + 'px;background:#1B2A4A;color:#fff;font-family:sans-serif;' +
    'display:flex;display:-webkit-flex;align-items:center;-webkit-align-items:center;padding:0 8px;z-index:9;box-sizing:border-box}' +
    '#atrilBar b{flex:1;-webkit-flex:1;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;font-size:16px}' +
    '#atrilBar button{background:#2E4372;color:#fff;border:0;border-radius:6px;font-size:16px;margin-left:6px;padding:6px 12px}' +
    '#atrilDot{width:10px;height:10px;border-radius:5px;background:#888;margin-right:8px;display:inline-block}';
  document.head.appendChild(css);
  var bar = document.createElement('div'); bar.id = 'atrilBar';
  bar.innerHTML = '<span id="atrilDot"></span><span id="atrilMs" style="font-size:12px;margin-right:8px;opacity:.8"></span><b id="atrilTitle">PianoPRO · Atril</b>' +
    '<button id="atrilMinus">A−</button><button id="atrilPlus">A+</button><button id="atrilFull">⛶</button>';
  document.body.insertBefore(bar, document.body.firstChild);
  var msg = document.getElementById('msg'); if (msg) msg.innerText = 'Esperando a que el móvil abra una partitura…';

  function $(id){ return document.getElementById(id); }
  function setScale(f){ scale = Math.max(0.5, Math.min(3, Math.round(f * 10) / 10)); localStorage.setItem('atrilZoom', String(scale)); renderedXml = null; apply(); }
  $('atrilMinus').onclick = function(){ setScale(scale - 0.1); };
  $('atrilPlus').onclick = function(){ setScale(scale + 0.1); };
  $('atrilFull').onclick = function(){
    var d = document.documentElement, f = d.requestFullscreen || d.webkitRequestFullscreen;
    if (document.fullscreenElement || document.webkitFullscreenElement) { (document.exitFullscreen || document.webkitExitFullscreen).call(document); }
    else if (f) f.call(d);
  };

  /* Lo que la página de partitura pediría al móvil: aquí solo hace falta desplazar la pantalla */
  window.Android = {
    onHeight: function(){},
    log: function(m){ if (window.console) console.log(m); },
    onNoteTap: function(){},
    onCursor: function(top, h){
      var sc = $('score'); var y = Math.max(0, sc.offsetTop + top - BAR - metroTopH() - 12);
      if (Math.abs(y - window.pageYOffset) > 4) window.scrollTo(0, y);
    }
  };

  /* Aplica el estado: si cambia la partitura la dibuja y, cuando termina, pone cursor y marcas */
  function apply(){
    if (!state.xml) return;
    if (renderedXml !== state.xml + '|' + scale) {
      renderedXml = state.xml + '|' + scale;
      window.__done = false;
      runCalls();   /* con la partitura sin dibujar solo guardan el ajuste */
      render(state.xml, state.zoom * scale);
      waitRender();
      return;
    }
    if (!rendering) extras();
  }
  /* Espera a que la página termine de dibujar y vuelve a poner cursor y marcas */
  function waitRender(){
    rendering = true;
    var t0 = Date.now();
    (function wait(){
      if (window.__done) { rendering = false; extras(); return; }
      if (Date.now() - t0 < 60000) setTimeout(wait, 50);
    })();
  }
  function runCall(c){ try { (0, eval)(c); } catch(e) { if (window.console) console.log(e); } }
  function runCalls(){ for (var k in jsCalls) if (jsCalls.hasOwnProperty(k)) runCall(jsCalls[k]); }
  /* Un ajuste puede hacer que la página se dibuje de nuevo (p. ej. notas proporcionales): entonces se espera */
  function runLive(c){
    var was = window.__done;
    runCall(c);
    if (was && !window.__done) { renderedXml = state.xml + '|' + scale; waitRender(); }
  }
  function extras(){
    runCalls();
    if (!window.__done) { waitRender(); return; }   /* un ajuste ha pedido dibujar de nuevo */
    shade(sh(state.shade));
    setCursorWrong(state.wrong); setCursorHint(state.hint); setCursorVisible(state.vis);
    cursorTo(state.cursor);
  }

  /* El sombreado llega como literal JS (null o una cadena con JSON) */
  function sh(v){ try { return JSON.parse(v); } catch(e) { return null; } }
  function onMsg(m){
    switch (m.t) {
      case 'render': state.xml = m.xml; state.zoom = m.zoom; state.title = m.title || ''; state.cursor = -1;
        $('atrilTitle').innerText = state.title || 'PianoPRO · Atril'; apply(); break;
      case 'shade': state.shade = m.v; if (!rendering) shade(sh(m.v)); break;
      case 'wrong': state.wrong = m.v; if (!rendering) setCursorWrong(m.v); break;
      case 'hint': state.hint = m.v; if (!rendering) setCursorHint(m.v); break;
      case 'vis': state.vis = m.v; if (!rendering) setCursorVisible(m.v); break;
      case 'cursor': state.cursor = m.v; if (!rendering) cursorTo(m.v); break;
      case 'hello':
        /* Si el móvil se ha actualizado, esta página es vieja: se recarga para coger el código nuevo */
        if (appVersion === null) appVersion = m.v; else if (appVersion !== m.v) location.reload();
        break;
      case 'beat': metroBeat(m.p, m.a, m.n); break;
      case 'js': jsCalls[String(m.v).split('(')[0]] = m.v; if (!rendering) runLive(m.v); break;
    }
  }

  function connect(){
    var es = new EventSource('events');
    es.onopen = function(){ $('atrilDot').style.background = '#4CAF50'; };
    es.onerror = function(){ $('atrilDot').style.background = '#E53935'; };
    es.onmessage = function(e){ try { onMsg(JSON.parse(e.data)); } catch(err) { if (window.console) console.log(err); } };
  }
  /* ---------------- Metrónomo visual: barra fija arriba (bajo la barra del atril) o abajo, siempre a la vista.
     Cada golpe que manda el móvil arranca la bolita, que llega al final justo cuando toca el golpe siguiente.
     Se adelanta lo que tarda el mensaje en llegar por la wifi (la mitad del ping más rápido reciente). */
  var metro = { on: false, top: true, size: 28, len: 100, two: false, col: '#1E88E5', acol: '#E53935', fill: false, period: 0, t0: 0, accent: false, n: 1, shown: false, hideAt: 0 };
  var mBox = document.createElement('div'); mBox.id = 'atrilMetro';
  mBox.style.cssText = 'position:fixed;left:0;right:0;z-index:8;background:#F3F5F8;display:none;box-sizing:border-box;padding:3px 10px';
  mBox.innerHTML = '<div id="mTrack" style="position:relative;width:100%;height:100%;background:#DCE2EA;box-sizing:border-box"></div>';
  document.body.appendChild(mBox);
  var mBall = document.createElement('div');
  mBall.style.cssText = 'position:absolute;top:0;left:0;border-radius:50%;background:#1E88E5;will-change:transform;transition:none;-webkit-backface-visibility:hidden;backface-visibility:hidden';
  function mnow(){ return (window.performance && performance.now) ? performance.now() : Date.now(); }
  function metroTopH(){ return metro.shown && metro.top ? metro.size + 6 : 0; }
  function oneWay(){ if (!rtts.length) return 0; var m = 1e9; for (var i = 0; i < rtts.length; i++) m = Math.min(m, rtts[i]); return Math.min(150, m / 2); }
  window.setMetro = function(on, top, size, length, two, color, accentColor, fill){
    metro.on = !!on; metro.top = !!top; metro.size = size || 28; metro.len = length || 100;
    metro.two = !!two; metro.col = color || '#1E88E5'; metro.acol = accentColor || '#E53935'; metro.fill = !!fill;
    mBall.style.background = (metro.two && metro.accent) ? metro.acol : metro.col;
    if (!metro.on) showMetro(false); else if (metro.shown) layoutMetro();
  };
  function layoutMetro(){
    var h = metro.size + 6;
    mBox.style.height = h + 'px';
    mBox.style.top = metro.top ? BAR + 'px' : 'auto';
    mBox.style.bottom = metro.top ? 'auto' : '0';
    document.body.style.setProperty('padding-top', (BAR + (metro.shown && metro.top ? h : 0)) + 'px', 'important');
    document.body.style.paddingBottom = (metro.shown && !metro.top ? h : 0) + 'px';
    var tr = $('mTrack'), d = metro.size, r = d / 2;
    tr.style.borderRadius = r + 'px';
    tr.style.width = Math.max(10, Math.min(100, metro.len || 100)) + '%'; tr.style.minWidth = (2 * d) + 'px'; tr.style.margin = '0 auto';
    var html = '<div style="position:absolute;top:15%;bottom:15%;width:2px;background:#9AA5B4;left:' + (r - 1) + 'px"></div>' +
      '<div style="position:absolute;top:15%;bottom:15%;width:2px;background:#9AA5B4;right:' + (r - 1) + 'px"></div>';
    for (var k = 1; k < metro.n; k++)
      html += '<div style="position:absolute;top:0;bottom:0;width:0;border-left:2px dashed rgba(0,150,136,0.85);left:calc(' + r + 'px + (100% - ' + d + 'px) * ' + (k / metro.n) + ')"></div>';
    tr.innerHTML = html;
    var bd = d * 0.85;
    var mf = document.createElement('div'); mf.id = 'mFill';
    mf.style.cssText = 'position:absolute;left:0;top:0;bottom:0;width:100%;opacity:0.35;transition:none;will-change:transform;-webkit-transform-origin:0 0;transform-origin:0 0;-webkit-transform:scaleX(0);transform:scaleX(0);border-radius:' + r + 'px;display:' + (metro.fill ? 'block' : 'none');
    tr.appendChild(mf);
    mBall.style.width = mBall.style.height = bd + 'px';
    mBall.style.top = (r - bd / 2) + 'px';
    tr.appendChild(mBall);
    metro.lastN = metro.n; metro.lastSize = metro.size;
  }
  function showMetro(v){
    if (metro.shown === v) return;
    metro.shown = v; mBox.style.display = v ? 'block' : 'none';
    if (v) layoutMetro(); else {
      document.body.style.setProperty('padding-top', BAR + 'px', 'important'); document.body.style.paddingBottom = '0';
    }
  }
  // Reloj propio del metrónomo: los avisos llegan por wifi con retrasos variables, así que la bolita
  // sigue un pulso estable que se adelanta solo y los avisos solo lo corrigen un poco (sin saltos).
  function metroBeat(p, a, n){
    if (!(p > 0)) { showMetro(false); return; }
    var arr = mnow() - oneWay();
    var hard = !metro.shown || !(metro.period > 0) || Math.abs(p - metro.period) > 0.03 * metro.period;
    if (!hard) {
      // Pulso previsto más cercano: el que ya se adelantó solo (t0) o el siguiente (t0 + periodo)
      var c1 = metro.t0, c2 = metro.t0 + metro.period;
      var pred = Math.abs(arr - c1) <= Math.abs(arr - c2) ? c1 : c2;
      if (Math.abs(arr - pred) > 0.35 * p) hard = true;
      else metro.t0 = pred + 0.15 * (arr - pred);
    }
    if (hard) metro.t0 = arr;
    metro.period = p; metro.accent = !!a;
    // Compases: cuántos pulsos hay entre acentos, para prever el color al adelantar solo
    if (metro.accent) { if (metro.sinceAcc > 0) metro.barLen = metro.sinceAcc + 1; metro.sinceAcc = 0; }
    else metro.sinceAcc = (metro.sinceAcc || 0) + 1;
    metro.hideAt = metro.t0 + Math.max(1500, p * 2.5);
    var nn = Math.max(1, n | 0), changed = nn !== metro.n; metro.n = nn;
    if (!metro.on) return;
    if (!metro.shown) showMetro(true); else if (changed) layoutMetro();
    mBall.style.background = (metro.two && metro.accent) ? metro.acol : metro.col;
  }
  var raf = window.requestAnimationFrame || window.webkitRequestAnimationFrame || function(f){ return setTimeout(f, 16); };
  (function frame(){
    if (metro.shown) {
      var now = mnow();
      if (now > metro.hideAt || !metro.on) showMetro(false);
      else {
        // Toca pulso y aún no ha llegado el aviso: se adelanta solo (una vez por pulso)
        if (now >= metro.t0 + metro.period) {
          metro.t0 += metro.period;
          // Color previsto (el aviso real, al llegar, manda y lleva la cuenta del compás)
          metro.accent = metro.barLen > 1 ? ((metro.sinceAcc || 0) + 1) % metro.barLen === 0 : false;
          mBall.style.background = (metro.two && metro.accent) ? metro.acol : metro.col;
        }
        var tw = $('mTrack').clientWidth, w = tw - metro.size, f = Math.max(0, Math.min(1, (now - metro.t0) / metro.period));
        var x = (metro.size - metro.size * 0.85) / 2 + w * f;
        mBall.style.transform = mBall.style.webkitTransform = 'translate3d(' + x.toFixed(1) + 'px,0,0)';
        var mf = $('mFill');
        if (mf) { if (metro.fill) { mf.style.display = 'block'; var sx = tw > 0 ? (x + metro.size * 0.85 / 2) / tw : 0; mf.style.transform = mf.style.webkitTransform = 'scaleX(' + sx.toFixed(4) + ')'; mf.style.background = mBall.style.background; } else mf.style.display = 'none'; }
      }
    }
    raf(frame);
  })();

  window.addEventListener('resize', function(){ setTimeout(function(){ if (!rendering && state.cursor >= 0) { var c = state.cursor; cursorTo(-1); cursorTo(c); } }, 400); });
  connect();

  /* Tiempo de ida y vuelta con el móvil, para ver el retraso de la wifi */
  var rtts = [];
  function ping(){
    var x = new XMLHttpRequest(), t0 = Date.now();
    x.open('GET', 'ping?' + t0, true);
    x.timeout = 3000;
    x.onload = function(){ var r = Date.now() - t0; $('atrilMs').innerText = r + ' ms'; rtts.push(r); if (rtts.length > 8) rtts.shift(); };
    x.onerror = x.ontimeout = function(){ $('atrilMs').innerText = '—'; };
    x.send();
  }
  setInterval(ping, 2000); ping();
})();
