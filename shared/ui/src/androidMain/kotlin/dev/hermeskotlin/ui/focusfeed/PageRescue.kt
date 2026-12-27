package dev.hermeskotlin.ui.focusfeed

/**
 * Keeps a page from staying held still. On Reddit a lock on the page that nothing visible explains is lifted by itself.
 * On every page a swipe that moved nothing is looked into: what took it is removed, and the page is moved as the finger
 * asked. A dialog, a menu or a picture that can be seen keeps its hold. What was done is written to the console for
 * [heldNote]. See [pageRescueScript].
 */
private const val PAGE_RESCUE = """
(function(eager) {
  if (window !== window.top) return;
  if (window.__ffFree) { window.__ffFree(); return; }
  var doc = document, forced = [], later = 0, checks = [], fights = [], pending = false;

  // ---- reaching into Reddit's own elements, closed ones too
  var closed = new WeakMap(), attach = Element.prototype.attachShadow;
  Element.prototype.attachShadow = function(how) {
    var root = attach.apply(this, arguments);
    if (how && how.mode === 'closed') closed.set(this, root);
    return root;
  };
  function inner(e) { return e.shadowRoot || closed.get(e); }
  function up(e) { return e.assignedSlot || e.parentElement || (e.getRootNode() || {}).host || null; }
  function css(e, part) { return getComputedStyle(e, part); }
  function outermost(e) { return !e || e === doc.body || e === doc.documentElement; }
  function top(root, x, y) {
    var e = root.elementFromPoint(x, y), deep = 0;
    for (var r; e && (r = inner(e)) && deep++ < 12;) {
      var next = r.elementFromPoint(x, y);
      if (!next || next === e) break;
      e = next;
    }
    return e;
  }
  function stack(x, y) {
    var out = [], met = new Set();
    (function go(root, deep) {
      root.elementsFromPoint(x, y).forEach(function(e) {
        if (met.has(e)) return;
        met.add(e);
        if (inner(e) && deep < 12) go(inner(e), deep + 1);
        out.push(e);
      });
    })(doc, 0);
    return out;
  }

  // ---- what lies over the page
  var layered = [':modal', ':popover-open'].filter(function(s) { try { doc.querySelector(s); return true; } catch (e) { return false; } }).join() || 'dialog[open]';
  var dialogs = 'dialog[open], [aria-modal="true"], [role="dialog"], [role="alertdialog"]', menus = '[role="menu"], [role="listbox"], [popover]';
  var ignored = new WeakSet();
  function pageMain() { return doc.querySelector('shreddit-app main') || doc.querySelector('main'); }
  function inContent(e) {
    for (; e; e = up(e)) if (e.matches('main, article')) return true;
    return false;
  }
  /** The layer over the page that [e] is in: {e, said, weak}; null when it is in the page itself. */
  function lid(e) {
    for (var said = null, cover = null; !outermost(e); e = up(e)) {
      if (ignored.has(e)) return null;
      var is = css(e).position, says = e.matches(dialogs) || e.matches(menus);
      if (is === 'fixed' || e.matches(layered)) {
        // What the page itself is in is an app's layout. A viewer with a main of its own is still a layer.
        var page = pageMain();
        return page && (e === page || e.contains(page)) ? cover : { e: e, said: !!said || says };
      }
      // A dialog that takes its place among the posts is a part of the page.
      if (is === 'absolute' && (says || said && said === e.firstElementChild) || is === 'sticky' && e.matches(dialogs)) return { e: e, said: true };
      // An age check, say, that nothing names: raised over the page and not one of its parts. A layer around it wins.
      if (!cover && is === 'absolute' && +css(e).zIndex > 0 && !inContent(e) && !e.querySelector('main, article, shreddit-post, shreddit-comment')) {
        cover = { e: e, said: false, weak: true };
      }
      if (says) said = e;
    }
    return cover;
  }
  function alpha(is) {
    if (is.backgroundImage !== 'none' || (is.backdropFilter || 'none') !== 'none') return 1;
    var c = is.backgroundColor;
    return /^rgba|\//.test(c) ? parseFloat(c.split(/[,\/]/).pop()) : c === 'transparent' ? 0 : 1;
  }
  function draws(e, x, y, first) {
    var box = e.getBoundingClientRect();
    if (x < box.left || x > box.right || y < box.top || y > box.bottom) return false;
    if (first && (/^(img|video|canvas|iframe|input|textarea|svg|path|use)${'$'}/i.test(e.tagName) ||
      Array.prototype.some.call(e.childNodes, function(n) { return n.nodeType === 3 && n.data.trim(); }))) return true;
    if (alpha(css(e)) > 0.05) return true;
    return ['::before', '::after'].some(function(p) { var is = css(e, p); return is.content !== 'none' && is.content !== 'normal' && /absolute|fixed/.test(is.position) && alpha(is) > 0.05; });
  }
  function shows(l, e, x, y) {
    var clear = 1, drawn = false, inside = true;
    for (var c = e, n = 0; c; c = up(c), n++) {
      clear *= css(c).opacity;
      if (inside && !drawn) drawn = draws(c, x, y, !n);
      if (c === l.e) inside = false;
    }
    return drawn && clear > 0.05;
  }
  function within(e, l) { for (; e; e = up(e)) if (e === l) return true; return false; }
  /** The visible layer at a place, also under one that can't be seen; null when that is the page. */
  function layer(x, y) {
    var e = top(doc, x, y), l = lid(e);
    if (!l || shows(l, e, x, y)) return l;
    var all = stack(x, y), gone = [l.e];
    for (var i = 0; i < all.length; i++) {
      if (gone.some(function(g) { return within(all[i], g); })) continue;
      l = lid(all[i]);
      if (!l || shows(l, all[i], x, y)) return l;
      gone.push(l.e);
    }
    return null;
  }
  /** What rightly holds the page: a dialog or menu that says so, or anything that covers much of the screen. */
  function over(any) {
    var count = new Map(), much = Math.min(35, Math.max(20, Math.ceil(50 * 240 / innerHeight)));
    for (var i = 0; i < 50; i++) {
      var l = layer(innerWidth * (i % 5 + 0.5) / 5, innerHeight * (Math.floor(i / 5) + 0.5) / 10);
      if (!l) continue;
      if (any) {
        if (l.weak) continue;
        // A strip along an edge is no menu.
        var b = l.e.getBoundingClientRect();
        if (b.width >= innerWidth * 0.95 && (b.top <= 1 || b.bottom >= innerHeight - 1)) continue;
        return l.e;
      }
      var n = (count.get(l.e) || 0) + 1;
      count.set(l.e, n);
      if (n >= (l.said ? 2 : much)) return l.e;
    }
    return null;
  }

  // ---- what holds the page
  function apps() { return ['shreddit-app', 'main'].map(function(s) { return doc.querySelector(s); }).filter(Boolean); }
  function cut(e) { return /hidden|clip/.test(css(e).overflowY) && e.clientHeight > innerHeight * 0.6 && e.clientHeight <= innerHeight * 1.2 && e.scrollHeight > e.clientHeight + 40; }
  function holders() {
    return [doc.documentElement, doc.body].filter(function(e) {
      var is = css(e);
      return /hidden|clip/.test(is.overflowY) || is.position === 'fixed' || is.touchAction === 'none' || e.inert;
    }).concat(apps().filter(function(e) { return e.inert || forced.some(function(f) { return f[0] === e; }) && /hidden|clip/.test(css(e).overflowY); }));
  }
  function force(e, name, value) {
    forced.push([e, name, e.style.getPropertyValue(name), e.style.getPropertyPriority(name)]);
    e.style.setProperty(name, value, 'important');
  }
  function lift() {
    forced.reverse().forEach(function(f) { if (f[0].style.getPropertyPriority(f[1]) === 'important') f[0].style.setProperty(f[1], f[2], f[3]); });
    forced = [];
  }
  function stuck(e) {
    for (; e && !outermost(e); e = up(e)) if (css(e).position === 'sticky') return true;
    return false;
  }
  /** Sets the page free without moving what the user sees. */
  function free(held, still) {
    var spot = null, before = 0, html = doc.documentElement, body = doc.body;
    if (!still) {
      spot = stack(innerWidth / 2, innerHeight / 2).filter(function(e) { return !outermost(e) && !lid(e) && !apps().includes(e) && !stuck(e); })[0] || (doc.querySelector('main') || body).firstElementChild;
      before = spot ? spot.getBoundingClientRect().top : 0;
    }
    var margin = parseFloat(body.style.marginTop) || 0, wasFixed = [html, body].some(function(e) { return css(e).position === 'fixed'; });
    lift();
    var cuts = held.filter(function(e) { return e !== html && e !== body; });
    held.forEach(function(e) { if (e.inert) e.inert = false; });
    // On the root this is enough even where the page keeps writing its lock on the body.
    force(html, 'overflow-y', 'auto'); force(html, 'position', 'static'); force(html, 'touch-action', 'auto');
    if (fights.length < 5) { force(body, 'overflow-y', 'visible'); force(body, 'position', 'static'); force(body, 'touch-action', 'auto'); }
    cuts.forEach(function(e) { if (!/hidden|clip/.test(css(e).overflowY)) return; force(e, 'overflow-y', 'visible'); force(e, 'height', 'auto'); force(e, 'max-height', 'none'); });
    if (spot) {
      var move = spot.getBoundingClientRect().top - before;
      if (Math.abs(move) < 2 && margin < 0 && scrollY < 2) move = -margin;
      if (Math.abs(move) > 1) scrollBy({ top: move, behavior: 'instant' });
      if (wasFixed) {
        guard = { page: here(), at: scrollY, last: scrollY, top: body.style.top };
        window.addEventListener('scroll', follow, { passive: true });
      }
    }
    outer.takeRecords();
  }

  // A page that closes its unseen sheet late goes back to where that was opened; the user has moved on since.
  var guard = null, until = 0;
  // Listened to only while there is a way back to undo: a scroll listener alone makes a busy page scroll heavily.
  function here() { var asked = new URLSearchParams(location.search); return [location.pathname].concat(['q', 'type', 'sort', 't'].map(function(n) { return asked.get(n); })).join(); }
  function elsewhere() { if (guard && guard.page !== here()) { guard = null; until = 0; } }
  function follow() {
    elsewhere();
    if (until && Date.now() > until) { guard = null; until = 0; }
    if (!guard) return window.removeEventListener('scroll', follow);
    if (until && Math.abs(scrollY - guard.at) < 3 && Math.abs(guard.last - scrollY) > 100) return scrollTo({ top: guard.last, behavior: 'instant' });
    guard.last = scrollY;
  }
  function goesBack() {
    elsewhere();
    if (!guard || until || css(doc.body).position === 'fixed' || doc.body.style.getPropertyPriority('position') === 'important') return;
    until = Date.now() + 1000;
    if (Math.abs(scrollY - guard.at) < 3 && Math.abs(guard.last - scrollY) > 100) scrollTo({ top: guard.last, behavior: 'instant' });
  }

  // ---- when it is looked at
  var watched = [], outer = new MutationObserver(function() { goesBack(); soon(80, true); });
  // A sheet added over a page that was set free says nothing on html or body; its place among their children does.
  var added = new MutationObserver(function() { if (forced.length) soon(80, true); });
  function watch() {
    [doc.documentElement, doc.body].concat(apps()).forEach(function(e) {
      if (!e || watched.indexOf(e) >= 0) return;
      watched = watched.filter(function(w) { return w.isConnected; });
      watched.push(e);
      outer.observe(e, { attributes: true, attributeFilter: ['class', 'style', 'inert'] });
      if (e === doc.body) added.observe(e, { childList: true });
    });
  }
  function soon(ms, changed) {
    pending = pending || changed;
    if (!eager && !forced.length) return;
    // The sooner of the two stands, or a page that never rests is never looked at.
    var then = Date.now() + ms;
    if (later && due <= then) return;
    clearTimeout(later);
    due = then;
    later = setTimeout(function() { later = 0; try { weigh(); } catch (e) {} }, ms);
  }
  var since = 0, due = 0;
  function weigh() {
    if (!doc.body) return;
    watch();
    var now = Date.now();
    fights = fights.filter(function(t) { return now - t < 10000; });
    var changed = pending;
    pending = false;
    if (changed) checks = [100, 300, 600, 1200, 2500, 5000];
    if (forced.length) {
      var held = holders(), y = scrollY, o = over();
      if (!o && !changed) { if (checks.length) soon(checks.shift()); return; }
      if (held.length && !(fights.length >= 5 && held.length === 1 && held[0] === doc.body)) {
        // The page has locked itself anew, over what was forced.
        if (!o) { if (!since) { since = 1; pending = true; return soon(250); } since = 0; fights.push(now); free(held); return soon(100); }
        since = 0; lift(); outer.takeRecords(); return soon(500);
      }
      if (fights.length >= 5) { if (checks.length) soon(checks.shift()); return; }
      var cuts = forced.map(function(f) { return f[0]; });
      lift();
      held = holders().concat(apps().filter(function(e) { return cuts.includes(e) && /hidden|clip/.test(css(e).overflowY); }));
      if (!held.length) { outer.takeRecords(); return; }
      if (o) {
        since = 0;
        if (guard && doc.body.style.top && doc.body.style.top === guard.top) doc.body.style.top = -y + 'px';
        outer.takeRecords();
        return soon(500);
      }
      free(held, true);
      if (checks.length) soon(checks.shift());
      return;
    }
    held = holders().concat(apps().filter(cut));
    if (!held.length) { since = 0; return; }
    if (over()) { since = 0; return soon(500); }
    // A dialog can come a moment after its page is held.
    if (!since) { since = Date.now(); return soon(250); }
    since = 0;
    free(held);
    soon(100);
  }
  // Sheets and menus come from a tap.
  window.addEventListener('click', function() { if (forced.length) { checks = [300, 900, 2000]; soon(120); } }, { capture: true, passive: true });

  // ---- a swipe that moved nothing
  var from = null, misses = 0, gliding = 0, passed = [], hand = null, alert = 0, who = null;
  function place() { return window.visualViewport ? visualViewport.pageTop : scrollY; }
  function glide(far, speed) {
    var start = scrollY, whole = far + speed * 325, begun = performance.now(), last = start;
    cancelAnimationFrame(gliding);
    (function step(t) {
      if (Math.abs(scrollY - last) > 3) return;
      var y = start + whole * (1 - Math.exp(-Math.max(0, t - begun) / 325));
      scrollTo({ top: y, behavior: 'instant' });
      last = scrollY;
      if (Math.abs(start + whole - y) > 0.5 && Math.abs(last - y) < 3) gliding = requestAnimationFrame(step);
    })(begun);
  }
  var passes = new MutationObserver(function() { passed.forEach(function(p) { if (p[0].style.getPropertyValue('pointer-events') === 'none') p[0].style.setProperty('pointer-events', p[1], p[2]); }); passed = []; passes.disconnect(); });
  function pass(e) {
    passed.push([e, e.style.getPropertyValue('pointer-events'), e.style.getPropertyPriority('pointer-events')]);
    e.style.setProperty('pointer-events', 'none', 'important');
    passes.observe(e, { attributes: true, childList: true, subtree: true });
    passes.takeRecords();
  }
  function wide(e) { var b = e.getBoundingClientRect(); return b.width * b.height > innerWidth * innerHeight * 0.6; }
  function everywhere(t) {
    var page = pageMain();
    return t === window || t === doc || t === doc.documentElement || t === doc.body || !!page && !!t.contains && t !== page && t.contains(page);
  }
  function heed(event) {
    event.preventDefault = function() {
      who = this.currentTarget;
      if (alert > 1 && everywhere(who)) return;
      Event.prototype.preventDefault.call(this);
    };
  }
  function drag(event) {
    if (alert) heed(event);
    if (!hand || !from || !from.hand) return;
    var t = event.touches[0];
    scrollBy({ top: from.last - t.clientY, behavior: 'instant' });
    from.last = t.clientY;
  }
  window.addEventListener('touchstart', function(event) {
    cancelAnimationFrame(gliding);
    window.removeEventListener('touchmove', drag, { capture: true });
    if (event.touches.length !== 1) { from = null; return; }
    var t = event.touches[0], on = event.composedPath()[0];
    // A closed element only says that it was touched, not where in it.
    if (closed.has(on)) on = top(doc, t.clientX, t.clientY) || on;
    var me = from = { x: t.clientX, y: t.clientY, last: t.clientY, t: event.timeStamp, on: on, at: null, inside: [] };
    who = null;
    if (hand && me.on.nodeType === 1) { var l = lid(me.on); me.hand = !!l && l.e === hand && !shows(l, me.on, me.x, me.y); }
    if (alert && !(alert > 1 && layer(me.x, me.y))) heed(event); 
    if (alert || me.hand) window.addEventListener('touchmove', drag, { capture: true, passive: true });
    requestAnimationFrame(function() {
      me.at = place();
      me.top = me.on.nodeType === 1 ? me.on.getBoundingClientRect().top : 0;
      me.body = doc.body ? doc.body.scrollTop : 0;
      for (var e = me.on; e && !outermost(e); e = up(e)) if (e.nodeType === 1 && e.scrollHeight > e.clientHeight + 1) me.inside.push([e, e.scrollTop]);
    });
  }, { capture: true, passive: true });
  window.addEventListener('touchend', function(event) {
    var me = from, t = event.changedTouches[0];
    from = null;
    if (!me || event.touches.length) return;
    var down = t.clientY - me.y, speed = -down / Math.max(60, event.timeStamp - me.t);
    if (Math.abs(down) < 60 || Math.abs(down) < 2 * Math.abs(t.clientX - me.x)) return;
    if (me.hand) return glide(0, speed);
    // Looked at before the page's own listeners, which may put back what was dragged.
    if (me.at !== null && Math.abs(place() - me.at) < 1 && dragged(me)) { misses = 0; return; }
    // What the page has moved by is known here only with its next picture.
    requestAnimationFrame(function() { requestAnimationFrame(function() { try { missed(me, down, speed); } catch (e) {} }); });
  }, { capture: true, passive: true });
  // For the log, see heldNote: kinds of elements, their sizes and styles, never text, ids or addresses.
  var notes = 0, warn = console.warn;
  function kind(e) {
    var is = css(e), box = e.getBoundingClientRect();
    return [e.tagName.toLowerCase(), is.position, is.overflowY, is.touchAction.replace(/ /g, '-'), is.opacity, Math.round(box.width) + 'x' + Math.round(box.height)].join('/');
  }
  // What the finger was on went with it: a map, a card being sorted.
  function dragged(me) { return me.on.nodeType === 1 && me.on.isConnected && Math.abs(me.on.getBoundingClientRect().top - me.top) > 3; }
  function visible(e) {
    // Both names of each option: web views before 121 know only the first, before 105 none of it.
    if (e.checkVisibility) return e.checkVisibility({ checkOpacity: true, checkVisibilityCSS: true, opacityProperty: true, visibilityProperty: true });
    if (css(e).visibility !== 'visible') return false;
    for (var clear = 1; e; e = up(e)) clear *= css(e).opacity;
    return clear > 0.05;
  }
  /** Whether words or media in [l] are in view: then it is no unseen layer, wherever in it the finger was. */
  function filled(l) {
    var found = 0;
    (function go(root) {
      if (inner(root)) go(inner(root));
      var all = root.querySelectorAll('*');
      for (var i = 0; i < all.length && !found; i++) {
        var e = all[i];
        if (inner(e)) go(inner(e));
        if (!(/^(img|video|canvas|input)${'$'}/i.test(e.tagName) || Array.prototype.some.call(e.childNodes, function(n) { return n.nodeType === 3 && n.data.trim(); }))) continue;
        var box = e.getBoundingClientRect();
        if (box.width && box.bottom > 0 && box.top < innerHeight && box.right > 0 && box.left < innerWidth && visible(e)) found++;
      }
    })(l);
    return found > 0;
  }
  function missed(me, down, speed) {
    if (me.at === null) { misses = 0; return; }
    // A body that scrolls by itself moves without the window. Once a swipe works, stop listening to the finger.
    if (Math.abs(place() - me.at) >= 1 || doc.body && doc.scrollingElement !== doc.body && doc.body.scrollTop !== me.body || dragged(me)) {
      misses = 0;
      if (alert < 2) alert = 0;
      return;
    }
    if (from || !doc.body || !me.on.isConnected || me.inside.some(function(i) { return i[0].scrollTop !== i[1]; })) return;
    if (String(getSelection())) return;
    watch();
    var held = holders(), l = lid(me.on), o = over(), path = [];
    for (var e = me.on; e && !outermost(e); e = up(e)) path.push(e);
    // A wrapper can only be the lock when the document has nothing of its own to scroll; else it is a part of the page.
    if (doc.documentElement.scrollHeight - innerHeight < 40) held = held.concat(path.filter(cut));
    var room = down < 0 ? doc.documentElement.scrollHeight - innerHeight - scrollY : scrollY;
    if (room < 3 && !held.length) return;
    // An app that scrolls a part of its own instead of the page: at its end it rightly stays.
    if (doc.documentElement.scrollHeight - innerHeight < 40 && path.concat(doc.body).some(function(e) { return /auto|scroll/.test(css(e).overflowY) && e.clientHeight <= innerHeight && e.scrollHeight > e.clientHeight + 1 && wide(e) && visible(e); })) return;
    // Said once for a swipe, before anything is changed.
    var said = false;
    function say(did) {
      if (said || notes >= 8) return;
      said = true;
      notes++;
      var spot = top(doc, innerWidth / 2, innerHeight / 2);
      warn.call(console, ['ff-held did=' + did, 'seen=' + (o ? kind(o) : 'no'), 'room=' + Math.round(room), 'held=' + held.map(kind),
        'html=' + kind(doc.documentElement), 'body=' + kind(doc.body), 'spot=' + (spot ? kind(spot) : '')].join(' '));
    }
    if (o) {
      // A finger on the page itself, again and again: that is no page that a dialog should hold.
      var under = l || layer(me.x, me.y);
      if (under && !under.weak || ++misses < 3) return;
      say('dialog');
      ignored.add(o);
    }
    // Something small is open over a layer that can't be seen: most likely a menu that a tap beside it closes.
    var unseen = l && !shows(l, me.on, me.x, me.y) && wide(l.e) && !filled(l.e), small = unseen && over(true);
    if (small && hand !== l.e && ++misses < 3) return;
    misses = 0;
    if (held.length) { say('free'); free(held); checks = [100, 300, 600, 1200, 2500, 5000]; soon(100); if (!unseen) return glide(-down, speed); }
    if (unseen) {
      say(small ? 'hand' : 'pass');
      if (small) hand = l.e; else pass(l.e);
      return glide(-down, speed);
    }
    if (l) return;
    // What is dragged by itself keeps the finger.
    if (path.some(function(e) { return e.matches('input, textarea, select, canvas, video, iframe, [role="slider"], [role="application"], [contenteditable]'); })) return;
    var bar = path.filter(function(e) { return /^(none|pan-x)/.test(css(e).touchAction); });
    if (bar.length) {
      if (!bar.every(wide)) return;
      say('touch');
      bar.forEach(function(e) { force(e, 'touch-action', 'auto'); });
      return glide(-down, speed);
    }
    if (!alert) { alert = 1; return; }
    if (who && everywhere(who)) { say('event'); alert = 2; return glide(-down, speed); }
    alert = 0;
  }

  window.__ffFree = function() { pending = true; soon(0, true); };
  if (doc.body) weigh(); else doc.addEventListener('DOMContentLoaded', function() { soon(0, true); });
})(EAGER)
"""

/**
 * [PAGE_RESCUE] as a script. It has to run when a document starts, to see into closed shadow roots; a second run only
 * asks for another look. [eager] is for Reddit: other people's sites are only touched after a swipe that moved nothing.
 */
internal fun pageRescueScript(eager: Boolean): String = PAGE_RESCUE.replace("EAGER", eager.toString())
