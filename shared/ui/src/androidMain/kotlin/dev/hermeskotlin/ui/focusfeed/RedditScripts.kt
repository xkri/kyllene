package dev.hermeskotlin.ui.focusfeed

/**
 * Keeps Reddit's site dark and to the point: its own top bar, ads, the prompts for its app and what only works signed
 * in (Join, Create Post) go, and so does the strip above a subreddit's name. Age checks, sign-in walls and "are you
 * human" pages are left alone. Runs before the page's own scripts, and again on what the page adds: never on all of a
 * long page for each small change, which made scrolling stutter. A page that Reddit left held still with nothing to be
 * seen over it, as after a prompt that is hidden here, can be scrolled again. What may hold a page that swipes don't
 * move is written to the console for [heldNote].
 */
internal const val REDDIT_LOOK_SCRIPT = """
(function() {
  if (window.__ffLook) { window.__ffLook(); return; }
  var css = [
    ':root, html, body { color-scheme: dark !important; background: #0f0f0f !important; color: #f1f1f1 !important;',
    '  --color-neutral-background: #0f0f0f !important; --color-neutral-background-strong: #0f0f0f !important;',
    '  --color-neutral-background-medium: #161618 !important; --color-neutral-background-weak: #161618 !important;',
    '  --color-neutral-background-hover: #222226 !important; --color-neutral-content: #f1f1f1 !important;',
    '  --color-neutral-content-strong: #ffffff !important; --color-neutral-content-weak: #a1a1aa !important;',
    '  --color-neutral-border: #27272a !important; --color-neutral-border-weak: #27272a !important;',
    '  --color-ui-canvas: #0f0f0f !important; }',
    'body { margin-top: 0 !important; padding-top: 0 !important; }',
    'shreddit-app { --shreddit-header-height: 0px !important; }'
  ].join('\n') + [
    'shreddit-header', 'reddit-header-small', 'reddit-header-large', 'shreddit-top-bar', 'header.v2', '#header-container',
    'shreddit-ad-post', 'shreddit-comments-page-ad', 'shreddit-comment-tree-ad', 'ad-event-tracker', '[promoted]', '.promotedlink',
    '[data-testid="ad-slot"]', '[data-before-content="advertisement"]', '[data-faceplate-tracking-context*=\'"promoted":true\']',
    'xpromo-app-selector', 'xpromo-bottom-sheet', '[id^="configured-xpromo-"]:not([id*="nsfw"])', 'a[href*="open_in_app"]',
    'faceplate-tracker[noun="get_app_button"]', 'shreddit-async-loader[bundlename*="app_selector"]',
    'shreddit-join-button', 'create-post-button', 'shreddit-subreddit-header-buttons', 'faceplate-tracker[noun="create_post"]',
    'a[href${'$'}="/submit"]', 'a[href*="/submit?"]',
    'shreddit-community-banner', '.community-banner', '[class*="community-banner"]', '[data-ff-off]'
  ].map(function(one) { return '\n' + one + ' { display: none !important; }'; }).join('') +
    '\nhtml[data-ff-free]:not(#ff-1):not(#ff-2), body[data-ff-free]:not(#ff-1):not(#ff-2) { overflow-y: visible !important; position: static !important; touch-action: auto !important; }';
  var words = /^(join|create( a)? post|(open|view|continue|read)( this)?( post)?( in| on)?( the)?( reddit)? app|(get|use|try|download)( the)?( reddit)? app)${'$'}/i;
  var written = 'shreddit-comment, [slot="text-body"], [slot="comment"], .md, form';
  var frames = /nsfw|mature|over.?18|age.?(check|gate|verif)/i;
  function off(e) { if (!e.hasAttribute('data-ff-off')) e.setAttribute('data-ff-off', ''); }
  var pressed = 'button, a, [role="button"]';
  var prompts = 'shreddit-experience-tree, div.prompt, shreddit-async-loader[bundlename*="xpromo"]';
  // What changed since the last look; null stands for the whole page.
  var fresh = null;
  function each(sel, act) {
    if (!fresh) return document.querySelectorAll(sel).forEach(act);
    var seen = new Set();
    fresh.forEach(function(e) {
      if (!e.isConnected) return;
      var around = e.closest(sel);
      if (around) seen.add(around);
      e.querySelectorAll(sel).forEach(function(x) { seen.add(x); });
    });
    seen.forEach(act);
  }
  // How Reddit holds the page still, and its light theme, are set on the outermost elements. None is there yet when
  // this first runs.
  var outer = new MutationObserver(function() { plan(); }), watched = [];
  function watch(e) {
    if (watched.indexOf(e) >= 0) return;
    // Those Reddit has since taken away would be kept for ever.
    watched = watched.filter(function(one) { return one.isConnected; });
    watched.push(e);
    outer.observe(e, { attributes: true, attributeFilter: ['class', 'style', 'inert'] });
  }
  // A page that insists on its light theme keeps the class for a while: taking turns with it would never end.
  var turns = 0, turned = 0, strips = [];
  function look() {
    var root = document.documentElement;
    if (!root) return;
    watch(root);
    if (Date.now() - turned > 10000) turns = 0;
    if (turns < 10 && (root.classList.contains('theme-light') || !root.classList.contains('theme-dark'))) {
      turns++;
      turned = Date.now();
      root.classList.remove('theme-light');
      root.classList.add('theme-dark');
    }
    if (!document.getElementById('ff-look')) {
      var style = document.createElement('style');
      style.id = 'ff-look';
      style.textContent = css;
      (document.head || root).appendChild(style);
    }
    if (!document.body) return;
    watch(document.body);
    app().forEach(watch);
    each(pressed, function(e) {
      var text = e.textContent;
      if (text.length < 60 && words.test(text.replace(/\s+/g, ' ').trim()) && !e.closest(written)) off(e);
    });
    each(prompts, function(e) {
      if (frames.test(e.outerHTML)) e.removeAttribute('data-ff-off');
      else if (e.tagName !== 'DIV' || e.querySelector('[name="view-in-app-button"]')) off(e);
    });
    fresh = new Set();
    // A strip across the top with nothing in it. One that fills later comes back.
    strips = strips.filter(function(e) {
      if (!e.textContent.trim() && !e.querySelector('img, video')) return e.isConnected;
      e.removeAttribute('data-ff-off');
    });
    if (window.scrollY < 10 && /^\/r\/[^\/]+\/?${'$'}/.test(location.pathname)) {
      // All are measured before any is hidden, or each one would have the page laid out again.
      outsidePosts().filter(function(e) {
        if (strips.indexOf(e) >= 0) return false;
        var box = e.getBoundingClientRect();
        if (box.top > 220 || box.height < 24 || box.height > 220 || box.width < innerWidth * 0.85 || e.textContent.trim()) return false;
        return !e.shadowRoot && !e.querySelector('img, video, svg, input, button, a') &&
          !Array.prototype.some.call(e.querySelectorAll('*'), function(x) { return x.tagName.indexOf('-') > 0; });
      }).forEach(function(e) { strips.push(e); off(e); });
    }
    letGo();
  }
  /** The page's divs without those of its posts, which are most of a long page. */
  function outsidePosts() {
    var all = [], top = document.querySelector('shreddit-app') || document.querySelector('main');
    if (!top) return all;
    var walk = document.createTreeWalker(top, NodeFilter.SHOW_ELEMENT, function(e) {
      if (/^(SHREDDIT-(POST|COMMENT|AD-POST)|ARTICLE)${'$'}/.test(e.tagName)) return NodeFilter.FILTER_REJECT;
      return e.tagName === 'DIV' ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP;
    });
    while (walk.nextNode()) all.push(walk.currentNode);
    return all;
  }

  // What holds the page still: a dialog, a picture or a menu does so rightly, and only for as long as it is there.
  var heldSince = 0, again = 0, freed = 0, content = [];
  /** What the page's own content is in. Kept while it is there: a long page is slow to search. */
  function app() {
    if (content.length < 2 || !content.every(function(e) { return e.isConnected; })) {
      content = ['shreddit-app', 'main'].map(function(one) { return document.querySelector(one); }).filter(Boolean);
    }
    return content;
  }
  function holds(e) {
    var is = getComputedStyle(e);
    return /hidden|clip/.test(is.overflowY) || is.position === 'fixed' || is.touchAction === 'none' || e.inert;
  }
  function holders() {
    return [document.documentElement, document.body].filter(holds)
      .concat(app().filter(function(e) { return e.inert; }));
  }

  // Styles set on an element itself where the page's own sheets are stronger than this one, and what stood there before.
  var forced = [];
  function force(e, name, value) {
    // The page may have written over it since.
    forced = forced.filter(function(one) { return one[0] !== e || one[1] !== name; });
    forced.push([e, name, e.style.getPropertyValue(name), e.style.getPropertyPriority(name)]);
    e.style.setProperty(name, value, 'important');
  }
  function unforce() {
    forced.forEach(function(one) {
      // What the page has written there since is its own.
      if (one[0].style.getPropertyPriority(one[1]) === 'important') one[0].style.setProperty(one[1], one[2], one[3]);
    });
    forced = [];
  }

  function at(x, y) {
    var e = document.elementFromPoint(x, y), deep = 0;
    while (e && e.shadowRoot && deep++ < 12) {
      var inner = e.shadowRoot.elementFromPoint(x, y);
      if (!inner || inner === e) break;
      e = inner;
    }
    return e;
  }
  /** Whether [e] itself draws anything at a place, before how faint it is. */
  function draws(e, x, y, first) {
    var box = e.getBoundingClientRect(), is = getComputedStyle(e);
    if (x < box.left || x > box.right || y < box.top || y > box.bottom) return false;
    if (first && (/^(img|video|canvas|iframe|input|textarea|svg|path|use)${'$'}/i.test(e.tagName) ||
      Array.prototype.some.call(e.childNodes, function(n) { return n.nodeType === 3 && n.data.trim(); }))) return true;
    if (is.backgroundImage !== 'none' || (is.backdropFilter || 'none') !== 'none') return true;
    var color = is.backgroundColor, alpha = /^rgba|\//.test(color) ? parseFloat(color.split(/[,\/]/).pop()) : color === 'transparent' ? 0 : 1;
    return alpha > 0.05;
  }
  var dialogs = 'dialog[open], [aria-modal="true"], [role="dialog"], [role="alertdialog"], #blocking-modal, [id*="nsfw"], [bundlename*="nsfw"]';
  var menus = '[role="menu"], [role="listbox"], [popover]';
  /** A low strip pinned across the top or the bottom, like the one comments are written in: a part of the page. */
  function bar(e) {
    var box = e.getBoundingClientRect();
    return box.height >= 24 && box.height <= 120 && box.height < innerHeight * 0.6 && box.width >= innerWidth * 0.95 &&
      (box.top <= 1 || box.bottom >= innerHeight - 1);
  }
  /** At how many of the places looked at [e] has to be seen to lie over the page; 0 when it is a part of the page. */
  function needed(e) {
    var is = getComputedStyle(e).position;
    var need = e.matches(dialogs) ? 5 : /fixed|absolute/.test(is) && e.matches(menus) ? 2 : is === 'fixed' && !bar(e) ? 7 : 0;
    return need && e.querySelector('main') ? 0 : need;
  }
  /** What the user sees lying over the page, also inside Reddit's own elements; null when there is nothing. */
  function over() {
    // Most places share what they are in, so each element of the page is looked at once.
    var page = new Set([document.body, document.documentElement]), seen = new Map();
    for (var i = 0; i < 50; i++) {
      var x = innerWidth * (i % 5 + 0.5) / 5, y = innerHeight * (Math.floor(i / 5) + 0.5) / 10;
      var chain = [], need = 0, e = at(x, y);
      while (e && !page.has(e) && !need) {
        chain.push(e);
        need = needed(e);
        if (!need) e = e.assignedSlot || e.parentElement || (e.getRootNode() || {}).host;
      }
      if (!need) { chain.forEach(function(one) { page.add(one); }); continue; }
      if (!chain.some(function(one, n) { return draws(one, x, y, !n); })) continue;
      var clear = 1;
      chain.forEach(function(one) { clear *= getComputedStyle(one).opacity; });
      for (var up = e; (up = up.assignedSlot || up.parentElement || (up.getRootNode() || {}).host);) clear *= getComputedStyle(up).opacity;
      if (clear <= 0.05) continue;
      seen.set(e, (seen.get(e) || 0) + 1);
      if (seen.get(e) >= need) return e;
    }
    return null;
  }

  function free(held) {
    var top = getComputedStyle(document.body).position === 'fixed' ? -parseFloat(document.body.style.top) || 0 : 0;
    held.forEach(function(e) {
      e.inert = false;
      if (e !== document.documentElement && e !== document.body) return;
      e.setAttribute('data-ff-free', '');
      if (!holds(e)) return;
      force(e, 'overflow-y', 'visible');
      force(e, 'position', 'static');
      force(e, 'touch-action', 'auto');
    });
    if (top > 0) window.scrollTo(0, top);
  }
  function letGo() {
    clearTimeout(again);
    var marked = [document.documentElement, document.body].filter(function(e) { return e.hasAttribute('data-ff-free'); }), held = holders();
    if (!marked.length && !held.length && !forced.length) { heldSince = 0; return; }
    var wait = 600;
    if (over()) {
      var body = document.body, y = scrollY, moved = marked.indexOf(body) >= 0;
      marked.forEach(function(e) { e.removeAttribute('data-ff-free'); });
      unforce();
      // Where a fixed body says it stands is from before it was let go: the user may have scrolled since.
      if (moved && body.style.top && getComputedStyle(body).position === 'fixed') body.style.top = -y + 'px';
      heldSince = 0;
    } else if (held.length) {
      // A dialog can come a moment after its page is held, so one look is not enough.
      if (!heldSince) heldSince = Date.now();
      if (Date.now() - heldSince >= 500) {
        heldSince = 0;
        free(held);
        freed = Date.now();
      }
    } else {
      // A sheet inside Reddit's own elements can be drawn after the page was let go, and nothing tells of that.
      if (Date.now() - freed > 5000) return;
      wait = 1200;
    }
    again = setTimeout(function() { try { letGo(); } catch (e) {} }, wait);
  }

  // A page that stands where it stood after the swipe before is stuck: what may hold it is noted, and looked at again.
  // Nothing listens for scrolling or measures while a finger is down: on a long page that alone makes it stutter.
  var from = null, on = null, stood = -1, notes = 0, warn = console.warn;
  function name(e) {
    var is = getComputedStyle(e), box = e.getBoundingClientRect();
    return [e.tagName.toLowerCase(), is.position, is.overflowY, is.touchAction.replace(/ /g, '-'), is.opacity, Math.round(box.width) + 'x' + Math.round(box.height)].join('/');
  }
  // A swipe on a part that scrolls by itself says nothing of the page.
  function scrolls(e) {
    for (; e && e !== document.body && e !== document.documentElement; e = e.assignedSlot || e.parentElement || (e.getRootNode() || {}).host) {
      if (e.scrollHeight > e.clientHeight + 1 && /auto|scroll/.test(getComputedStyle(e).overflowY)) return true;
    }
    return false;
  }
  function stuck(up, target) {
    var before = stood;
    stood = scrollY;
    if (stood !== before || scrolls(target)) return;
    var held = holders(), room = up ? document.documentElement.scrollHeight - innerHeight - scrollY : scrollY;
    // At its end a page rightly stays where it is.
    if (room < 3 && !held.length) return;
    // Only the notes are counted: the page is let go however often it gets stuck.
    if (notes < 8) {
      notes++;
      var seen = over(), spot = at(innerWidth / 2, innerHeight / 2);
      warn.call(console, ['ff-held seen=' + (seen ? name(seen) : 'no'), 'room=' + Math.round(room), 'held=' + held.map(name),
        'html=' + name(document.documentElement), 'body=' + name(document.body), 'spot=' + (spot ? name(spot) : '')].join(' '));
    }
    letGo();
  }
  function hear(what, act) { window.addEventListener(what, act, { capture: true, passive: true }); }
  hear('touchstart', function(event) {
    from = event.touches.length === 1 ? event.touches[0] : null;
    on = event.composedPath()[0];
  });
  hear('touchend', function(event) {
    var to = event.changedTouches[0], down = from && to.clientY - from.clientY, target = on;
    on = null;
    if (!from || Math.abs(down) < 60 || Math.abs(down) < 2 * Math.abs(to.clientX - from.clientX)) return;
    // The page hears of its own scrolling a frame or two later.
    setTimeout(function() { try { stuck(down < 0, target); } catch (e) {} }, 300);
  });

  // The longer a look takes on this phone, the longer the page is left alone after it.
  var due = 0, rest = 80;
  function plan() {
    if (!due) due = setTimeout(function() {
      due = 0;
      var from = performance.now();
      try { look(); } catch (e) { fresh = new Set(); }
      rest = Math.min(2000, Math.max(80, 10 * (performance.now() - from)));
    }, rest);
  }
  function soon() { fresh = null; plan(); }
  window.__ffLook = soon;
  try { look(); } catch (e) {}
  new MutationObserver(function(changes) {
    if (fresh) changes.forEach(function(change) {
      change.addedNodes.forEach(function(e) {
        if (e.nodeType === 1) fresh.add(e);
        else if (e.nodeType === 3 && change.target.nodeType === 1) fresh.add(change.target);
      });
    });
    if (fresh && fresh.size > 400) fresh = null;
    plan();
  }).observe(document, { childList: true, subtree: true });
})();
"""

/** One look at the page for [PageSettling]: the document, its address, how much there is, and what stands where. */
internal const val REDDIT_GLANCE_SCRIPT = """
(function() {
  try {
    if (!document.body || location.protocol.indexOf('http') !== 0) return '';
    var spots = [], columns = 5, rows = 20;
    for (var i = 0; i < columns * rows; i++) {
      var x = innerWidth * (i % columns + 0.5) / columns, y = innerHeight * (Math.floor(i / columns) + 0.5) / rows;
      var e = document.elementFromPoint(x, y), deep = 0;
      while (e && e.shadowRoot && deep++ < 12) {
        var inner = e.shadowRoot.elementFromPoint(x, y);
        if (!inner || inner === e) break;
        e = inner;
      }
      if (!e) { spots.push('-'); continue; }
      var box = e.getBoundingClientRect();
      spots.push([e.tagName, Math.round(box.left), Math.round(box.top), Math.round(box.width), Math.round(box.height), e.childElementCount, e.tagName === 'IMG' ? e.complete : ''].join());
    }
    var posts = document.querySelector('shreddit-post, shreddit-comment, article, [data-testid="search-post-unit"], [data-testid="post-container"]');
    // A picture or a video opened by itself is what was asked for.
    var alone = /^(image|video)\//.test(document.contentType);
    var fill = posts || alone ? 'Posts' : document.body.innerText.trim().length > 40 ? 'Text' : 'Blank';
    return [performance.timeOrigin, location.href, fill, spots.join(' ')].join('\n');
  } catch (e) { return ''; }
})()
"""

/** Stops what plays, also inside Reddit's own elements. */
internal const val REDDIT_QUIET_SCRIPT = "(function q(r){r.querySelectorAll('*').forEach(function(e){" +
    "if(e.pause)try{e.pause()}catch(x){}if(e.shadowRoot)q(e.shadowRoot)})})(document)"
