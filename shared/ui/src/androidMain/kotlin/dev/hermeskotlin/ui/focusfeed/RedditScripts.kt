package dev.hermeskotlin.ui.focusfeed

/**
 * Keeps Reddit's site dark and to the point: its own top bar, ads, the prompts for its app and what only works signed
 * in (Join, Create Post) go, and so does the strip above a subreddit's name. Age checks, sign-in walls and "are you
 * human" pages are left alone. Runs before the page's own scripts, and again on what the page adds: never on all of a
 * long page for each small change, which made scrolling stutter. A page that Reddit left held still with nothing open
 * over it, as after a prompt that is hidden here, can be scrolled again.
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
    '\nhtml[data-ff-free], body[data-ff-free] { overflow-y: visible !important; position: static !important; touch-action: auto !important; }';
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
  // How Reddit holds the page still, and its light theme, are set on the two outermost elements. Neither is there yet
  // when this first runs.
  var outer = new MutationObserver(function() { plan(); }), watched = [];
  function watch(e) {
    if (watched.indexOf(e) >= 0) return;
    watched.push(e);
    outer.observe(e, { attributes: true, attributeFilter: ['class', 'style', 'inert'] });
  }
  function look() {
    var root = document.documentElement;
    if (!root) return;
    watch(root);
    if (root.classList.contains('theme-light')) root.classList.remove('theme-light');
    if (!root.classList.contains('theme-dark')) root.classList.add('theme-dark');
    if (!document.getElementById('ff-look')) {
      var style = document.createElement('style');
      style.id = 'ff-look';
      style.textContent = css;
      (document.head || root).appendChild(style);
    }
    if (!document.body) return;
    watch(document.body);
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
    document.querySelectorAll('[data-ff-strip]').forEach(function(e) {
      if (e.textContent.trim() || e.querySelector('img, video')) { e.removeAttribute('data-ff-strip'); e.removeAttribute('data-ff-off'); }
    });
    if (window.scrollY < 10 && /^\/r\/[^\/]+\/?${'$'}/.test(location.pathname)) {
      // All are measured before any is hidden, or each one would have the page laid out again.
      Array.prototype.filter.call(document.querySelectorAll('main div, shreddit-app div'), function(e) {
        var box = e.getBoundingClientRect();
        if (box.top > 220 || box.height < 24 || box.height > 220 || box.width < innerWidth * 0.85 || e.textContent.trim()) return false;
        return !e.shadowRoot && !e.querySelector('img, video, svg, input, button, a') &&
          !Array.prototype.some.call(e.querySelectorAll('*'), function(x) { return x.tagName.indexOf('-') > 0; });
      }).forEach(function(e) { e.setAttribute('data-ff-strip', ''); off(e); });
    }
    letGo();
  }

  // What holds the page still: a dialog, a picture or a menu does so rightly, and only for as long as it is there.
  var heldSince = 0, again = 0;
  function holders() {
    return [document.documentElement, document.body].filter(function(e) {
      var is = getComputedStyle(e);
      return /hidden|clip/.test(is.overflowY) || is.position === 'fixed' || is.touchAction === 'none' || e.inert;
    });
  }
  /** Whether something lies over the page, also inside Reddit's own elements. */
  function covered() {
    var room = innerWidth * innerHeight;
    var boxes = document.querySelectorAll('dialog[open], [aria-modal="true"], [role="dialog"], [role="alertdialog"], #blocking-modal, [id*="nsfw"], [bundlename*="nsfw"]');
    for (var i = 0; i < boxes.length; i++) {
      var box = boxes[i].getBoundingClientRect();
      if (box.width * box.height > room * 0.1 && getComputedStyle(boxes[i]).visibility !== 'hidden') return true;
    }
    return [[0.5, 0.5], [0.5, 0.15], [0.5, 0.85], [0.05, 0.5]].some(function(spot) {
      var x = innerWidth * spot[0], y = innerHeight * spot[1], e = document.elementFromPoint(x, y), deep = 0;
      while (e && e.shadowRoot && deep++ < 12) {
        var inner = e.shadowRoot.elementFromPoint(x, y);
        if (!inner || inner === e) break;
        e = inner;
      }
      while (e && e !== document.body && e !== document.documentElement) {
        if (getComputedStyle(e).position === 'fixed') {
          var size = e.getBoundingClientRect();
          if (size.width * size.height > room * 0.25) return true;
        }
        e = e.assignedSlot || e.parentElement || (e.getRootNode() || {}).host;
      }
      return false;
    });
  }
  function letGo() {
    clearTimeout(again);
    var marked = document.querySelectorAll('[data-ff-free]'), held = holders();
    if (!marked.length && !held.length) { heldSince = 0; return; }
    if (covered()) {
      marked.forEach(function(e) { e.removeAttribute('data-ff-free'); });
      heldSince = 0;
    } else if (held.length) {
      // A dialog can come a moment after its page is held, so one look is not enough.
      if (!heldSince) heldSince = Date.now();
      if (Date.now() - heldSince >= 500) {
        heldSince = 0;
        var top = getComputedStyle(document.body).position === 'fixed' ? -parseFloat(document.body.style.top) || 0 : 0;
        held.forEach(function(e) { e.inert = false; e.setAttribute('data-ff-free', ''); });
        if (top > 0) window.scrollTo(0, top);
        return;
      }
    } else return;
    again = setTimeout(function() { try { letGo(); } catch (e) {} }, 600);
  }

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
    var fill = posts ? 'Posts' : document.body.innerText.trim().length > 40 ? 'Text' : 'Blank';
    return [performance.timeOrigin, location.href, fill, spots.join(' ')].join('\n');
  } catch (e) { return ''; }
})()
"""

/** Stops what plays, also inside Reddit's own elements. */
internal const val REDDIT_QUIET_SCRIPT = "(function q(r){r.querySelectorAll('*').forEach(function(e){" +
    "if(e.pause)try{e.pause()}catch(x){}if(e.shadowRoot)q(e.shadowRoot)})})(document)"
