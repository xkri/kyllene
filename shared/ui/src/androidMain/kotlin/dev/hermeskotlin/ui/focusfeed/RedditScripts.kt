package dev.hermeskotlin.ui.focusfeed

/**
 * Keeps Reddit's site dark and to the point: its own top bar, ads, the prompts for its app and what only works signed
 * in (Join, Create Post) go, and so does the strip above a subreddit's name. Age checks, sign-in walls and "are you
 * human" pages are left alone. Runs before the page's own scripts, and again on what the page adds: never on all of a
 * long page for each small change, which made scrolling stutter. A page left held still is the business of
 * [pageRescueScript].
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
  ].map(function(one) { return '\n' + one + ' { display: none !important; }'; }).join('');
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
  // Reddit's light theme is set on the outermost elements. None is there yet when this first runs.
  var outer = new MutationObserver(function() { plan(); }), watched = [];
  function watch(e) {
    if (watched.indexOf(e) >= 0) return;
    // Those Reddit has since taken away would be kept for ever.
    watched = watched.filter(function(one) { return one.isConnected; });
    watched.push(e);
    outer.observe(e, { attributes: true, attributeFilter: ['class', 'style'] });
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
