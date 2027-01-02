package com.fevro.browser.engine

/**
 * Lightweight, non-intrusive client-side JS/CSS scripts for rendering speed optimization,
 * cosmetic ad/cookie banner hiding, algorithmic Force Dark web rendering, and Clean Reader View.
 */
object RenderingOptimizerScripts {

    /**
     * Enforces a true desktop layout on responsive sites when Desktop Site is enabled:
     * - Rewrites or inserts <meta name="viewport"> to a 1280px desktop viewport WITHOUT a forced
     *   initial-scale (avoiding clipped/over-zoomed pages on WebViews where screen.width reports
     *   physical pixels) while keeping pinch-zoom up to 5x enabled and preserving existing >=980px viewports.
     * - Aligns navigator.platform, navigator.maxTouchPoints, navigator.userAgentData.mobile, and
     *   window.matchMedia pointer/hover queries with the selected desktop profile.
     */
    fun buildDesktopModeScript(
        navigatorPlatform: String = "Linux x86_64",
        uaPlatform: String = "Linux",
        includeViewportFix: Boolean = true,
        architecture: String = "x86",
        bitness: String = "64"
    ): String {
        val safeNavPlatform = navigatorPlatform.replace("'", "")
        val safeUaPlatform = uaPlatform.replace("'", "")
        val safeArch = architecture.replace("'", "")
        val safeBitness = bitness.replace("'", "")
        return """
        (function() {
          try {
            if (!window.__fevroDesktopShimApplied) {
              window.__fevroDesktopShimApplied = true;
              try {
                Object.defineProperty(navigator, 'platform', { get: function() { return '$safeNavPlatform'; }, configurable: true });
              } catch (e) {}
              try {
                Object.defineProperty(navigator, 'maxTouchPoints', { get: function() { return 0; }, configurable: true });
              } catch (e) {}
              try {
                if (navigator.userAgentData) {
                  var origUad = navigator.userAgentData;
                  var desktopUad = {
                    brands: origUad.brands || [],
                    mobile: false,
                    platform: '$safeUaPlatform',
                    getHighEntropyValues: function(hints) {
                      if (typeof origUad.getHighEntropyValues === 'function') {
                        return origUad.getHighEntropyValues(hints).then(function(res) {
                          return Object.assign({}, res, { mobile: false, platform: '$safeUaPlatform', architecture: '$safeArch', bitness: '$safeBitness', model: '' });
                        }).catch(function() {
                          return { mobile: false, platform: '$safeUaPlatform', architecture: '$safeArch', bitness: '$safeBitness', model: '' };
                        });
                      }
                      return Promise.resolve({ mobile: false, platform: '$safeUaPlatform', architecture: '$safeArch', bitness: '$safeBitness', model: '' });
                    },
                    toJSON: function() {
                      return { brands: origUad.brands || [], mobile: false, platform: '$safeUaPlatform' };
                    }
                  };
                  Object.defineProperty(navigator, 'userAgentData', { get: function() { return desktopUad; }, configurable: true });
                }
              } catch (e) {}
              try {
                if (typeof window.matchMedia === 'function') {
                  var origMatchMedia = window.matchMedia.bind(window);
                  var desktopForceTrue = /^\(\s*(any-)?(pointer\s*:\s*fine|hover\s*:\s*hover)\s*\)$/i;
                  var desktopForceFalse = /^\(\s*(any-)?(pointer\s*:\s*coarse|pointer\s*:\s*none|hover\s*:\s*none)\s*\)$/i;
                  window.matchMedia = function(query) {
                    var mql = origMatchMedia(query);
                    if (typeof query !== 'string') return mql;
                    var q = query.trim();
                    var overrideVal = desktopForceTrue.test(q) ? true : (desktopForceFalse.test(q) ? false : null);
                    if (overrideVal === null) return mql;
                    return {
                      matches: overrideVal,
                      media: mql.media,
                      onchange: null,
                      addListener: function() {},
                      removeListener: function() {},
                      addEventListener: function() {},
                      removeEventListener: function() {},
                      dispatchEvent: function() { return false; }
                    };
                  };
                }
              } catch (e) {}
            }
            if ($includeViewportFix) {
              var applyDesktopViewport = function() {
                try {
                  var head = document.head || document.documentElement;
                  if (!head) return;
                  var DESKTOP_WIDTH = 1280;
                  var contentVal = 'width=' + DESKTOP_WIDTH + ', minimum-scale=0.25, maximum-scale=5.0, user-scalable=yes';
                  var metas = document.querySelectorAll('meta[name="viewport"]');
                  if (metas.length > 0) {
                    var existingContent = metas[0].getAttribute('content') || '';
                    var widthMatch = existingContent.match(/(?:^|[,\s])width\s*=\s*(\d+)/i);
                    var parsedWidth = widthMatch ? parseInt(widthMatch[1], 10) : 0;
                    var isAlreadyDesktop = !isNaN(parsedWidth) && parsedWidth >= 980 && !/device-width/i.test(existingContent);
                    if (isAlreadyDesktop) {
                      if (/user-scalable\s*=\s*(no|0)/i.test(existingContent)) {
                        metas[0].setAttribute('content', existingContent.replace(/user-scalable\s*=\s*(no|0)/gi, 'user-scalable=yes'));
                      }
                      return;
                    }
                    for (var i = 0; i < metas.length; i++) {
                      if (i === 0) {
                        metas[i].setAttribute('content', contentVal);
                      } else {
                        metas[i].remove();
                      }
                    }
                  } else {
                    var meta = document.createElement('meta');
                    meta.name = 'viewport';
                    meta.content = contentVal;
                    head.appendChild(meta);
                  }
                } catch (e) {}
              };
              if (document.head) {
                applyDesktopViewport();
              } else if (!window.__fevroDesktopVpListenerAdded) {
                window.__fevroDesktopVpListenerAdded = true;
                document.addEventListener('DOMContentLoaded', applyDesktopViewport, { once: true });
              }
            }
          } catch (e) {}
        })();
        """.trimIndent()
    }

    val DESKTOP_MODE_JS: String = buildDesktopModeScript()

    /**
     * Optimizes CSS painting and image decoding without causing synchronous layout thrashing:
     * - Two-pass read-then-write for below-the-fold lazy images & async image decoding
     * - Safe footer content-visibility hint without breaking dynamic SPA section scrolling
     * - Removes empty ad iframes in Turbo Mode
     */
    fun buildPerformanceScript(
        lazyImages: Boolean,
        cssPerfOpt: Boolean,
        turboMode: Boolean
    ): String {
        return """
            (function() {
              try {
                if (${lazyImages}) {
                  var applyImgHints = function() {
                    try {
                      var vh = window.innerHeight || 800;
                      var threshold = vh * 1.25;
                      var imgs = document.querySelectorAll('img');
                      var maxCount = Math.min(imgs.length, 160);
                      var toLazy = [];
                      var toAsync = [];
                      // Pass 1: Read geometry before any DOM writes to avoid forced synchronous reflows
                      for (var i = 0; i < maxCount; i++) {
                        var img = imgs[i];
                        if (!img.complete) {
                          if (!img.getAttribute('decoding')) toAsync.push(img);
                          if (!img.getAttribute('loading') && img.getBoundingClientRect().top > threshold) {
                            toLazy.push(img);
                          }
                        }
                      }
                      // Pass 2: Apply DOM attribute writes in one batch
                      for (var a = 0; a < toAsync.length; a++) {
                        toAsync[a].setAttribute('decoding', 'async');
                      }
                      for (var l = 0; l < toLazy.length; l++) {
                        toLazy[l].setAttribute('loading', 'lazy');
                      }
                    } catch (e) {}
                  };
                  if (typeof window.requestIdleCallback === 'function') {
                    window.requestIdleCallback(applyImgHints, { timeout: 600 });
                  } else {
                    setTimeout(applyImgHints, 60);
                  }
                }
                if (${cssPerfOpt} && !document.getElementById('swiftweb-perf-css')) {
                  var style = document.createElement('style');
                  style.id = 'swiftweb-perf-css';
                  style.textContent = 'footer, .comments, #comments { content-visibility: auto; contain-intrinsic-size: auto 240px; }';
                  (document.head || document.documentElement).appendChild(style);
                }
                if (${turboMode}) {
                  var frames = document.querySelectorAll('iframe[src*="doubleclick.net"], iframe[src*="googlesyndication.com"], iframe[src*="adnxs.com"], iframe[src*="criteo.com"], iframe[id*="google_ads"], iframe[class*="ad-slot"], iframe[class*="ad-banner"]');
                  for (var j = 0; j < frames.length; j++) {
                    frames[j].remove();
                  }
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Two-stage cosmetic ad hiding, empty ad-slot collapse, anti-adblock defusal,
     * popup guard, and intrusive cookie-banner suppressor:
     * 1) Injects an immediate high-specificity stylesheet covering major ad networks, sponsored feeds,
     *    sticky mobile ad bars, and GDPR/consent overlays.
     * 2) Defuses common adblock detection flags so news sites render cleanly without nagging walls.
     * 3) Installs a throttled MutationObserver to collapse newly-injected dynamic ad slots,
     *    empty ad iframes/wrappers, and unlock page scrolling if a hidden consent modal froze body scroll.
     */
    fun buildCosmeticBlockingScript(
        hideAds: Boolean,
        hideAnnoyances: Boolean,
        blockPopups: Boolean = true,
        bridgeNonce: String = ""
    ): String {
        val safeNonce = quoteJsString(bridgeNonce)
        val selectors = mutableListOf<String>()
        if (hideAds) {
            selectors.addAll(
                listOf(
                    ".adsbygoogle",
                    "ins.adsbygoogle",
                    "amp-ad",
                    "amp-auto-ads",
                    "amp-sticky-ad",
                    "iframe[id^='google_ads_iframe']",
                    "div[id^='google_ads_iframe']",
                    "div[id^='div-gpt-ad']",
                    "[id*='taboola']",
                    "[class*='taboola']",
                    "[id*='outbrain']",
                    "[class*='outbrain']",
                    "[id*='mgid']",
                    "[class*='mgid']",
                    "[id*='revcontent']",
                    "[class*='revcontent']",
                    "[id*='zergnet']",
                    "[class*='zergnet']",
                    "[class*='dianomi']",
                    ".ad-banner",
                    ".ad-container",
                    ".ad-slot",
                    ".ad-wrapper",
                    ".ad-placeholder",
                    ".ad-leaderboard",
                    ".ad-sticky",
                    ".sticky-ad",
                    ".mobile-ad",
                    ".banner-ad",
                    ".sponsored-content",
                    ".sponsored-post",
                    ".native-ad",
                    ".promoted-link",
                    ".adthrive-ad",
                    ".mediavine-ad",
                    ".ezoic-ad",
                    "shreddit-ad-post",
                    "div[data-ad-unit]",
                    "div[data-ad-slot]",
                    "div[data-google-query-id]",
                    "div[data-testid='ad-slot']",
                    "aside[aria-label*='Advertisement']",
                    "section[aria-label*='Advertisement']",
                    "iframe[src*='doubleclick.net']",
                    "iframe[src*='googlesyndication.com']",
                    "iframe[src*='amazon-adsystem.com']",
                    "iframe[src*='criteo.com']",
                    "iframe[src*='taboola.com']",
                    "iframe[src*='outbrain.com']",
                    "iframe[src*='adnxs.com']",
                    "iframe[src*='pubmatic.com']"
                )
            )
        }
        if (hideAnnoyances) {
            selectors.addAll(
                listOf(
                    "#onetrust-banner-sdk",
                    "#onetrust-consent-sdk",
                    ".onetrust-pc-dark-filter",
                    "#CybotCookiebotDialog",
                    "#CybotCookiebotDialogBodyUnderlay",
                    ".cookie-banner",
                    ".cookie-consent",
                    ".cookie-notice",
                    "#cookie-notice",
                    "#cookie-law-info-bar",
                    ".cc-window",
                    ".cc-banner",
                    ".fc-consent-root",
                    ".fc-dialog-overlay",
                    ".fc-ab-root",
                    "#didomi-host",
                    "#didomi-popup",
                    ".qc-cmp2-container",
                    "#qc-cmp2-container",
                    "#usercentrics-root",
                    ".truste_overlay",
                    ".truste_box_overlay",
                    "#sp_message_container_",
                    "[id^='sp_message_container']",
                    "[class*='cookie-modal']",
                    "[class*='gdpr-banner']",
                    "[aria-label='cookieconsent']",
                    "[aria-label*='Cookie Consent']",
                    "[role='dialog'][aria-label*='cookie' i]"
                )
            )
        }
        if (selectors.isEmpty()) return ""
        val css = selectors.joinToString(", ") +
            " { display: none !important; visibility: hidden !important; opacity: 0 !important; " +
            "height: 0 !important; min-height: 0 !important; max-height: 0 !important; " +
            "margin: 0 !important; padding: 0 !important; border: 0 !important; overflow: hidden !important; pointer-events: none !important; }"
        val escaped = css.replace("\\", "\\\\").replace("'", "\\'")
        return """
            (function() {
              try {
                var styleId = 'swiftweb-cosmetic-css';
                var styleEl = document.getElementById(styleId);
                if (!styleEl) {
                  styleEl = document.createElement('style');
                  styleEl.id = styleId;
                  (document.head || document.documentElement).appendChild(styleEl);
                }
                styleEl.textContent = '$escaped';

                var hideAds = $hideAds;
                var hideAnnoyances = $hideAnnoyances;
                var blockPopups = $blockPopups;

                // Defuse common anti-adblock detector globals safely
                if (hideAds && !window.__fevroAntiDetectInstalled) {
                  window.__fevroAntiDetectInstalled = true;
                  try { window.canRunAds = true; } catch (e) {}
                  try { window.isAdBlockActive = false; } catch (e) {}
                  try { window.adblock = false; } catch (e) {}
                  try {
                    if (!window.adsbygoogle) {
                      window.adsbygoogle = { loaded: true, push: function() {} };
                    }
                  } catch (e) {}
                }

                // Script-level popunder / ad-popup guard for window.open
                if (blockPopups && window.open && !window.open.__fevroPopupGuard) {
                  var nativeOpen = window.open;
                  var guardedOpen = function(url) {
                    try {
                      var u = (url || '').toString().toLowerCase();
                      if (u && u !== 'about:blank' && (
                          u.indexOf('popads') !== -1 || u.indexOf('popcash') !== -1 ||
                          u.indexOf('propeller') !== -1 || u.indexOf('adclick') !== -1 ||
                          u.indexOf('doubleclick') !== -1 || u.indexOf('popunder') !== -1 ||
                          u.indexOf('clickadu') !== -1 || u.indexOf('exoclick') !== -1)) {
                        if (window === window.top && window.FevroNativeChannel) {
                          window.FevroNativeChannel.postMessage(JSON.stringify({ nonce: $safeNonce, type: 'ad_blocked', source: 'popup-window' }));
                        }
                        return null;
                      }
                    } catch (e) {}
                    return nativeOpen.apply(this, arguments);
                  };
                  guardedOpen.__fevroPopupGuard = true;
                  window.open = guardedOpen;
                }

                function collapseSlots() {
                  try {
                    if (document.hidden) return;
                    if (hideAds) {
                      var adFrames = document.querySelectorAll('iframe[src*="doubleclick"], iframe[src*="googlesyndication"], iframe[src*="adnxs"], iframe[src*="criteo"], iframe[id*="google_ads"], ins.adsbygoogle, div[id^="div-gpt-ad"], amp-ad, amp-sticky-ad');
                      for (var i = 0; i < adFrames.length; i++) {
                        var el = adFrames[i];
                        var parent = el.parentElement;
                        el.style.setProperty('display', 'none', 'important');
                        el.style.setProperty('height', '0px', 'important');
                        if (parent && parent.tagName !== 'BODY' && parent.tagName !== 'MAIN' && parent.tagName !== 'ARTICLE') {
                          var cls = (parent.className || '').toString().toLowerCase();
                          var pid = (parent.id || '').toString().toLowerCase();
                          if ((cls.indexOf('ad') !== -1 || pid.indexOf('ad') !== -1 || cls.indexOf('sponsor') !== -1) && (parent.textContent || '').trim().length < 24) {
                            parent.style.setProperty('display', 'none', 'important');
                            parent.style.setProperty('height', '0px', 'important');
                            parent.style.setProperty('min-height', '0px', 'important');
                            parent.style.setProperty('margin', '0px', 'important');
                            parent.style.setProperty('padding', '0px', 'important');
                          }
                        }
                      }
                    }
                    if (hideAnnoyances) {
                      var body = document.body;
                      var docEl = document.documentElement;
                      var hasConsentOverlay = !!(
                        document.querySelector('#onetrust-banner-sdk, #onetrust-consent-sdk, #CybotCookiebotDialog, #didomi-host, .qc-cmp2-container, .fc-consent-root, #usercentrics-root') ||
                        (body && (body.classList.contains('didomi-popup-open') || body.classList.contains('fc-dialog-open')))
                      );
                      if (hasConsentOverlay) {
                        if (body && (body.style.overflow === 'hidden' || body.classList.contains('didomi-popup-open') || body.classList.contains('fc-dialog-open'))) {
                          body.style.setProperty('overflow', 'auto', 'important');
                          body.style.setProperty('position', 'static', 'important');
                        }
                        if (docEl && docEl.style.overflow === 'hidden') {
                          docEl.style.setProperty('overflow', 'auto', 'important');
                        }
                      }
                    }
                  } catch (e) {}
                }

                collapseSlots();

                if (!window.__swiftShieldObserver && window.MutationObserver && document.documentElement) {
                  var scheduled = false;
                  window.__swiftShieldObserver = new MutationObserver(function(mutations) {
                    if (scheduled || document.hidden) return;
                    var hasAddedElements = false;
                    for (var m = 0; m < mutations.length; m++) {
                      if (mutations[m].addedNodes && mutations[m].addedNodes.length > 0) {
                        hasAddedElements = true;
                        break;
                      }
                    }
                    if (!hasAddedElements) return;
                    scheduled = true;
                    setTimeout(function() {
                      scheduled = false;
                      collapseSlots();
                    }, 750);
                  });
                  window.__swiftShieldObserver.observe(document.documentElement, { childList: true, subtree: true });
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Toggles smart algorithmic dark styling on bright web pages while skipping sites
     * that are already natively dark and preserving images, videos, and canvas media.
     * When [overrideSiteCss] is true, strips `color-scheme: light` / `only light` opt-outs
     * so sites cannot bypass WebView Force Dark / Algorithmic Darkening.
     */
    fun buildForceDarkScript(
        enabled: Boolean,
        overrideSiteCss: Boolean = false,
        nativeDarkeningActive: Boolean = false
    ): String {
        return if (enabled) {
            """
            (function() {
              try {
                var overrideCss = $overrideSiteCss;
                var nativeActive = $nativeDarkeningActive;
                var optedOut = false;
                var metas = document.querySelectorAll('meta[name="color-scheme"], meta[name="supported-color-schemes"]');
                for (var i = 0; i < metas.length; i++) {
                  var c = (metas[i].getAttribute('content') || '').toLowerCase();
                  if (c.indexOf('light') !== -1 && (c.indexOf('only') !== -1 || c.indexOf('dark') === -1)) {
                    optedOut = true;
                    if (overrideCss) metas[i].setAttribute('content', 'dark');
                  }
                }
                var rootScheme = '';
                try { rootScheme = (window.getComputedStyle(document.documentElement).colorScheme || '').toLowerCase(); } catch (e) {}
                if (rootScheme.indexOf('only light') !== -1 || (rootScheme.indexOf('light') !== -1 && rootScheme.indexOf('dark') === -1)) {
                  optedOut = true;
                }
                if (overrideCss) {
                  var schemeStyle = document.getElementById('swiftweb-force-dark-scheme');
                  if (!schemeStyle) {
                    schemeStyle = document.createElement('style');
                    schemeStyle.id = 'swiftweb-force-dark-scheme';
                    schemeStyle.textContent = ':root, html, body { color-scheme: dark !important; }';
                    (document.head || document.documentElement).appendChild(schemeStyle);
                  }
                }
                // When native WebView algorithmic/force darkening is already active and the page did
                // not opt out with light-only CSS, let Chromium darken natively without double-inverting.
                if (nativeActive && !optedOut) {
                  var existing = document.getElementById('swiftweb-force-dark');
                  if (existing) existing.remove();
                  return;
                }
                if (document.getElementById('swiftweb-force-dark')) return;
                var isDarkBg = function(el) {
                  if (!el) return false;
                  var bg = window.getComputedStyle(el).backgroundColor;
                  if (!bg || bg === 'transparent' || bg === 'rgba(0, 0, 0, 0)') return false;
                  var m = bg.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/);
                  if (!m) return false;
                  var lum = (0.299 * parseInt(m[1], 10)) + (0.587 * parseInt(m[2], 10)) + (0.114 * parseInt(m[3], 10));
                  return lum < 88;
                };
                if (isDarkBg(document.body) || isDarkBg(document.documentElement)) return;
                var s = document.createElement('style');
                s.id = 'swiftweb-force-dark';
                s.textContent = 'html { color-scheme: dark !important; filter: invert(0.92) hue-rotate(180deg) !important; background: #0B101B !important; } ' +
                  'img, video, picture, canvas, svg, iframe, [style*="background-image"] { filter: invert(1) hue-rotate(180deg) !important; }';
                (document.head || document.documentElement).appendChild(s);
              } catch (e) {}
            })();
            """.trimIndent()
        } else {
            """
            (function() {
              var el = document.getElementById('swiftweb-force-dark');
              if (el) el.remove();
              var sc = document.getElementById('swiftweb-force-dark-scheme');
              if (sc) sc.remove();
            })();
            """.trimIndent()
        }
    }

    /**
     * Optional browser privacy hardening: WebRTC local IP leak mitigation and
     * canvas/hardware concurrency anti-fingerprinting noise.
     */
    fun buildPrivacyHardeningScript(
        blockWebRtcLeak: Boolean,
        antiFingerprint: Boolean,
        sendDoNotTrack: Boolean = false,
        sendGlobalPrivacyControl: Boolean = false,
        blockTrackers: Boolean = false
    ): String {
        if (!blockWebRtcLeak && !antiFingerprint && !sendDoNotTrack && !sendGlobalPrivacyControl && !blockTrackers) return ""
        return """
            (function() {
              try {
                if ($blockWebRtcLeak && !window.__fevroWebRtcHardened) {
                  window.__fevroWebRtcHardened = true;
                  var OrigPC = window.RTCPeerConnection || window.webkitRTCPeerConnection;
                  if (OrigPC) {
                    if (OrigPC.prototype && typeof OrigPC.prototype.setConfiguration === 'function') {
                      var origSetConfig = OrigPC.prototype.setConfiguration;
                      OrigPC.prototype.setConfiguration = function(cfg) {
                        var safeCfg = cfg ? Object.assign({}, cfg) : {};
                        safeCfg.iceTransportPolicy = 'relay';
                        return origSetConfig.call(this, safeCfg);
                      };
                    }
                    var WrappedPC = function(cfg, constraints) {
                      var safeCfg = cfg ? Object.assign({}, cfg) : {};
                      safeCfg.iceTransportPolicy = 'relay';
                      return new OrigPC(safeCfg, constraints);
                    };
                    WrappedPC.prototype = OrigPC.prototype;
                    window.RTCPeerConnection = WrappedPC;
                    if (window.webkitRTCPeerConnection) window.webkitRTCPeerConnection = WrappedPC;
                  }
                }
                if ($antiFingerprint && !window.__fevroFpHardened) {
                  window.__fevroFpHardened = true;
                  var fpHost = (window.location && window.location.hostname ? window.location.hostname : '').toLowerCase();
                  var isHeavyHost = /(github\.dev|vscode\.dev|codespaces\.new|gitpod\.io|replit\.com|stackblitz\.com|codesandbox\.io|figma\.com|polymarket\.com|hyperliquid\.xyz|dydx\.(exchange|trade)|gmx\.io|drift\.trade|jup\.ag|aevo\.xyz|lighter\.xyz|paradex\.trade|vertexprotocol\.com|tradingview\.com|dexscreener\.com)$/i.test(fpHost);
                  if (!isHeavyHost) {
                    try {
                      Object.defineProperty(navigator, 'deviceMemory', { get: function() { return 4; }, configurable: true });
                      Object.defineProperty(navigator, 'hardwareConcurrency', { get: function() { return 4; }, configurable: true });
                    } catch (e) {}
                  }
                }
                if ($sendDoNotTrack) {
                  try { Object.defineProperty(navigator, 'doNotTrack', { get: function() { return '1'; }, configurable: true }); } catch (e) {}
                }
                if ($sendGlobalPrivacyControl) {
                  try { Object.defineProperty(navigator, 'globalPrivacyControl', { get: function() { return true; }, configurable: true }); } catch (e) {}
                }
                if ($blockTrackers && !window.__fevroTrackerGuardInstalled) {
                  window.__fevroTrackerGuardInstalled = true;
                  var trackerRe = /(google-analytics\.com|googletagmanager\.com|analytics\.google\.com|doubleclick\.net|facebook\.com\/tr|connect\.facebook\.net|pixel\.facebook\.com|clarity\.ms|hotjar\.(com|io)|mixpanel\.com|segment\.(io|com)|amplitude\.com|fullstory\.com|heapanalytics\.com|sentry\.io|nr-data\.net|omtrdc\.net|demdex\.net|cloudflareinsights\.com|plausible\.io|posthog\.com|pendo\.io|scorecardresearch\.com|quantserve\.com|chartbeat\.(com|net)|events\.data\.microsoft\.com|\/g\/collect|\/j\/collect|\/r\/collect|\/mp\/collect|\/_vercel\/insights|\/cdn-cgi\/rum|\/matomo\.php|\/piwik\.php|\/pixel\.gif|\/telemetry\/|\/beacon(\.min)?\.js)/i;
                  if (typeof navigator.sendBeacon === 'function') {
                    var origBeacon = navigator.sendBeacon.bind(navigator);
                    navigator.sendBeacon = function(url, data) {
                      try {
                        var target = typeof url === 'string' ? url : (url && url.href ? url.href : String(url || ''));
                        if (trackerRe.test(target)) {
                          return true;
                        }
                      } catch (e) {}
                      return origBeacon(url, data);
                    };
                  }
                  document.addEventListener('click', function(ev) {
                    try {
                      var a = ev.target && ev.target.closest ? ev.target.closest('a[ping]') : null;
                      if (a) a.removeAttribute('ping');
                    } catch (e) {}
                  }, true);
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Fast DOM probe that checks whether the active web page looks like a readable long-form article
     * so the omnibox can highlight the one-tap Reading Mode pill.
     */
    val READER_ARTICLE_DETECT_JS: String = """
        (function() {
          try {
            if (!document.body) return false;
            var articleRoot = document.querySelector('article, [role="main"] article, main article, .article-body, .post-content, .entry-content, .story-body');
            if (articleRoot) {
              var ap = articleRoot.querySelectorAll('p');
              var alen = 0;
              var apLimit = Math.min(ap.length, 40);
              for (var i = 0; i < apLimit; i++) {
                if (ap[i].closest('nav, header, footer, aside')) continue;
                alen += (ap[i].textContent || '').trim().length;
                if (alen >= 320) return true;
              }
            }
            var ps = document.querySelectorAll('p');
            var goodParagraphs = 0;
            var totalLen = 0;
            var pLimit = Math.min(ps.length, 80);
            for (var j = 0; j < pLimit; j++) {
              var p = ps[j];
              if (p.closest('nav, header, footer, aside, form, .sidebar, .menu, .comments')) continue;
              var t = (p.textContent || '').trim();
              if (t.length >= 60) {
                goodParagraphs++;
                totalLen += t.length;
              }
              if (goodParagraphs >= 3 && totalLen >= 480) return true;
            }
            return false;
          } catch (e) {
            return false;
          }
        })();
    """.trimIndent()

    /**
     * Pure on-device DOM Readability distiller for Reading Mode:
     * 1) Clones document.body so the live page is never mutated.
     * 2) Strips ads, navigation bars, sidebars, related-post rails, social share toolbars,
     *    newsletter popups, comment threads, cookie banners, and hidden nodes.
     * 3) Scores remaining containers by prose density minus link density to isolate the core article.
     * 4) Returns clean structured JSON (headings, paragraphs, quotes, bullet items, code blocks,
     *    author, publish date, hero image URL, and stripped clutter count).
     */
    val READER_EXTRACTOR_JS: String = """
        (function() {
          try {
            var ogTitle = document.querySelector('meta[property="og:title"]');
            var h1El = document.querySelector('article h1, main h1, h1');
            var title = (h1El && h1El.innerText && h1El.innerText.trim().length >= 6 ? h1El.innerText.trim() : '') ||
              (ogTitle && ogTitle.getAttribute('content') ? ogTitle.getAttribute('content').trim() : '') ||
              document.title || 'Untitled Article';

            var authorMeta = document.querySelector('meta[name="author"], meta[property="article:author"], meta[name="parsely-author"]');
            var authorNode = document.querySelector('[rel="author"], .byline, .author-name, [itemprop="author"]');
            var byline = (authorMeta && authorMeta.getAttribute('content')) || (authorNode && authorNode.innerText) || '';
            byline = byline.replace(/^by\s+/i, '').replace(/\s+/g, ' ').trim().slice(0, 80);

            var dateMeta = document.querySelector('meta[property="article:published_time"], meta[name="publish-date"], meta[name="date"]');
            var timeNode = document.querySelector('article time, time[datetime]');
            var rawDate = (dateMeta && dateMeta.getAttribute('content')) || (timeNode && (timeNode.innerText || timeNode.getAttribute('datetime'))) || '';
            var publishedDate = '';
            if (rawDate) {
              var parsedDate = new Date(rawDate);
              if (!isNaN(parsedDate.getTime())) {
                publishedDate = parsedDate.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
              } else {
                publishedDate = rawDate.replace(/\s+/g, ' ').trim().slice(0, 40);
              }
            }

            var siteMeta = document.querySelector('meta[property="og:site_name"]');
            var siteName = (siteMeta && siteMeta.getAttribute('content')) || window.location.hostname.replace(/^www\./, '');

            var leadImageUrl = '';
            var ogImg = document.querySelector('meta[property="og:image"], meta[name="twitter:image"]');
            if (ogImg) {
              var candImg = (ogImg.getAttribute('content') || '').trim();
              if (/^https:\/\//i.test(candImg) && !/doubleclick|googlesyndication|adserver|pixel|spacer|1x1/i.test(candImg)) {
                leadImageUrl = candImg;
              }
            }

            var clone = document.body ? document.body.cloneNode(true) : null;
            if (!clone) {
              return JSON.stringify({ title: title, byline: byline, publishedDate: publishedDate, siteName: siteName, leadImageUrl: leadImageUrl, strippedClutterCount: 0, wordCount: 0, blocks: [] });
            }

            var strippedClutterCount = 0;
            var removeSelectors = [
              'script', 'style', 'noscript', 'iframe', 'svg', 'canvas', 'form', 'button', 'input', 'select', 'textarea',
              'nav', 'header', 'footer', 'aside',
              '[role="navigation"]', '[role="banner"]', '[role="contentinfo"]', '[role="complementary"]', '[role="search"]',
              '.sidebar', '#sidebar', '.side-bar', '.rail', '.right-rail', '.left-rail',
              '.menu', '.nav', '.navbar', '.topbar', '.breadcrumb', '.breadcrumbs',
              '.comments', '#comments', '#disqus_thread', '.comment-section',
              '.related', '.related-posts', '.recommended', '.more-stories', '.read-more',
              '.share', '.social-share', '.share-buttons', '.social-links',
              '.newsletter', '.subscribe', '.signup', '.paywall', '.promo',
              '.ad', '.ads', '.advert', '.advertisement', '.adsbygoogle', '.ad-slot', '.ad-container', '.ad-banner', '.sponsored',
              '[id*="google_ads"]', '[id*="taboola"]', '[class*="taboola"]', '[id*="outbrain"]', '[class*="outbrain"]',
              '[class*="cookie"]', '[id*="cookie"]', '[id*="onetrust"]', '[class*="consent"]', '[aria-hidden="true"]'
            ].join(',');

            var toRemove = Array.from(clone.querySelectorAll(removeSelectors));
            for (var r = 0; r < toRemove.length; r++) {
              if (toRemove[r].parentNode) {
                toRemove[r].parentNode.removeChild(toRemove[r]);
                strippedClutterCount++;
              }
            }

            var negativeHint = /(^|[\s_-])(ad|ads|advert|banner|sponsor|sidebar|side-bar|rail|nav|menu|breadcrumb|social|share|comment|disqus|related|recommend|newsletter|subscribe|promo|popup|modal|cookie|consent|outbrain|taboola|widget|trending|most-popular)($|[\s_-])/i;
            var allDivs = Array.from(clone.querySelectorAll('div, section, ul'));
            for (var d = 0; d < allDivs.length; d++) {
              var el = allDivs[d];
              if (!el.parentNode) continue;
              var metaHint = ((el.className || '') + ' ' + (el.id || '')).toString();
              if (negativeHint.test(metaHint) && el.tagName !== 'ARTICLE' && el.tagName !== 'MAIN') {
                var ownParagraphs = el.querySelectorAll('p').length;
                if (ownParagraphs < 3) {
                  el.parentNode.removeChild(el);
                  strippedClutterCount++;
                }
              }
            }

            function linkDensity(el) {
              var total = (el.innerText || '').trim().length;
              if (total === 0) return 1;
              var links = el.querySelectorAll('a');
              var linkLen = 0;
              for (var k = 0; k < links.length; k++) {
                linkLen += (links[k].innerText || '').trim().length;
              }
              return linkLen / total;
            }

            var candidates = Array.from(clone.querySelectorAll('article, main, [role="main"], .post-content, .article-body, .entry-content, .story-body, section, div'));
            var root = clone;
            var bestScore = 0;
            for (var c = 0; c < candidates.length; c++) {
              var cand = candidates[c];
              var ps = cand.querySelectorAll('p');
              if (ps.length === 0) continue;
              var proseLen = 0;
              var commas = 0;
              for (var pIdx = 0; pIdx < ps.length; pIdx++) {
                var ptxt = (ps[pIdx].innerText || '').trim();
                if (ptxt.length >= 30) {
                  proseLen += ptxt.length;
                  commas += (ptxt.match(/,/g) || []).length;
                }
              }
              if (proseLen < 180) continue;
              var ld = linkDensity(cand);
              if (ld > 0.55) continue;
              var tagBonus = (cand.tagName === 'ARTICLE' || cand.tagName === 'MAIN') ? 1.35 : 1.0;
              var score = (proseLen + commas * 25 + ps.length * 40) * (1 - ld) * tagBonus;
              if (score > bestScore) {
                bestScore = score;
                root = cand;
              }
            }

            if (!leadImageUrl) {
              var firstImg = root.querySelector('img[src^="https://"]');
              if (firstImg) {
                var src = firstImg.getAttribute('src') || '';
                if (!/doubleclick|googlesyndication|pixel|spacer|avatar|icon|logo/i.test(src)) {
                  leadImageUrl = src;
                }
              }
            }

            var nodes = root.querySelectorAll('h2, h3, h4, p, blockquote, li, pre');
            var blocks = [];
            var wordCount = 0;
            var seen = new Set();
            for (var j = 0; j < nodes.length; j++) {
              var node = nodes[j];
              var tag = node.tagName.toLowerCase();
              if (tag === 'p' && node.closest('blockquote, li, pre')) continue;
              var txt = tag === 'pre'
                ? (node.innerText || '').trim()
                : (node.innerText || '').replace(/\s+/g, ' ').trim();
              if (!txt || seen.has(txt)) continue;
              if (txt === title) continue;

              var minLen = (tag === 'h2' || tag === 'h3' || tag === 'h4') ? 4
                : (tag === 'pre' ? 8 : (tag === 'li' ? 14 : 24));
              if (txt.length < minLen) continue;

              // Skip link-heavy navigation remnants inside lists or paragraphs
              if ((tag === 'li' || tag === 'p') && linkDensity(node) > 0.78 && txt.length < 90) continue;

              seen.add(txt);
              var kind = (tag === 'h2' || tag === 'h3' || tag === 'h4') ? 'heading'
                : (tag === 'blockquote' ? 'quote'
                : (tag === 'li' ? 'list_item'
                : (tag === 'pre' ? 'code' : 'paragraph')));
              blocks.push({ kind: kind, text: txt });
              wordCount += txt.split(/\s+/).length;
              if (blocks.length >= 200) break;
            }

            return JSON.stringify({
              title: title,
              byline: byline || '',
              publishedDate: publishedDate || '',
              siteName: siteName || '',
              leadImageUrl: leadImageUrl || '',
              strippedClutterCount: strippedClutterCount,
              wordCount: wordCount,
              blocks: blocks
            });
          } catch (e) {
            return JSON.stringify({ title: document.title || '', byline: '', publishedDate: '', siteName: '', leadImageUrl: '', strippedClutterCount: 0, wordCount: 0, blocks: [] });
          }
        })();
    """.trimIndent()

    /**
     * Observes login forms containing <input type="password"> fields:
     * 1) Notifies native SwiftPasswordBridge when a visible password input is present so
     *    matching local credentials can be offered in the floating autofill bar.
     * 2) Captures username/email + password on form submit, submit-button click, or Enter key
     *    inside a password field and passes them to SwiftPasswordBridge for local encrypted saving.
     */
    val PASSWORD_FORM_OBSERVER_JS: String
        get() = buildPasswordFormObserverScript("")

    fun buildPasswordFormObserverScript(bridgeNonce: String): String {
        val safeNonce = quoteJsString(bridgeNonce)
        return """
        (function() {
          try {
            if (window !== window.top || window.location.protocol !== 'https:' || !window.FevroNativeChannel) return;
            var channelNonce = $safeNonce;

            function querySelectorAllDeep(selector, root, maxDepth) {
              var results = [];
              var visited = [];
              function walk(node, depth) {
                if (!node || depth > maxDepth || visited.indexOf(node) !== -1) return;
                visited.push(node);
                if (node.querySelectorAll) {
                  try {
                    var found = node.querySelectorAll(selector);
                    for (var i = 0; i < found.length; i++) results.push(found[i]);
                    var all = node.querySelectorAll('*');
                    for (var j = 0; j < all.length; j++) {
                      if (all[j].shadowRoot) walk(all[j].shadowRoot, depth + 1);
                    }
                  } catch (e) {}
                }
              }
              walk(root || document, 0);
              return results;
            }

            function isVisible(el) {
              if (!el) return false;
              var style = window.getComputedStyle(el);
              if (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') return false;
              var rect = el.getBoundingClientRect();
              return rect.width >= 20 && rect.height >= 12;
            }

            function getFieldHint(inp) {
              return (
                (inp.name || '') + ' ' +
                (inp.id || '') + ' ' +
                (inp.autocomplete || '') + ' ' +
                (inp.placeholder || '') + ' ' +
                (inp.getAttribute && inp.getAttribute('aria-label') || '')
              ).toLowerCase();
            }

            function isIgnoredInput(inp) {
              if (!inp || inp.disabled || inp.readOnly) return true;
              var ac = (inp.autocomplete || '').toLowerCase();
              if (ac.indexOf('one-time-code') !== -1 || ac.indexOf('cc-') !== -1) return true;
              var hint = getFieldHint(inp);
              if (/(^|[\s_-])(search|otp|totp|2fa|mfa|captcha|pin|cvv|cvc|card|honeypot|bot)([\s_-]|$)/.test(hint)) return true;
              if (inp.getAttribute && inp.getAttribute('aria-hidden') === 'true') return true;
              if (inp.tabIndex === -1 && hint.indexOf('email') === -1 && hint.indexOf('user') === -1) return true;
              return !isVisible(inp);
            }

            function isLikelyUsernameInput(inp) {
              var t = (inp.type || 'text').toLowerCase();
              if (t !== 'email' && t !== 'text' && t !== 'tel') return false;
              if (isIgnoredInput(inp)) return false;
              var ac = (inp.autocomplete || '').toLowerCase();
              if (ac === 'username' || ac === 'email' || ac.indexOf('username') !== -1 || ac.indexOf('email') !== -1) return true;
              if (t === 'email') return true;
              var hint = getFieldHint(inp);
              return /(user|email|e-mail|login|account|phone|mobile|identifier|handle)/.test(hint);
            }

            function findUsernameField(pwdInput) {
              var scope = (pwdInput && (pwdInput.form || (pwdInput.closest && pwdInput.closest('form')))) || document;
              var candidates = querySelectorAllDeep('input', scope, 4).filter(function(inp) {
                var t = (inp.type || 'text').toLowerCase();
                if (t !== 'email' && t !== 'text' && t !== 'tel') return false;
                return !isIgnoredInput(inp);
              });
              if (candidates.length === 0) return null;
              var preferred = candidates.find(isLikelyUsernameInput);
              if (preferred) return preferred;
              if (pwdInput) {
                var allInputs = querySelectorAllDeep('input', scope, 4);
                var pwdIdx = allInputs.indexOf(pwdInput);
                for (var i = pwdIdx - 1; i >= 0; i--) {
                  if (candidates.indexOf(allInputs[i]) !== -1) return allInputs[i];
                }
              }
              return candidates[0];
            }

            function isLikelySubmitControl(target) {
              if (!target) return false;
              var tag = (target.tagName || '').toLowerCase();
              var type = (target.getAttribute('type') || '').toLowerCase();
              if (type === 'reset') return false;
              var meta = (
                (target.getAttribute('aria-label') || '') + ' ' +
                (target.getAttribute('title') || '') + ' ' +
                (target.className || '') + ' ' +
                (target.id || '') + ' ' +
                (target.textContent || '')
              ).toLowerCase();
              if (/(show|hide|toggle|visibility|reveal|eye|clear|cancel|forgot|reset|close|dismiss|back)/.test(meta)) {
                return false;
              }
              if (tag === 'input' && type === 'submit') return true;
              if (tag === 'button' && (type === 'submit' || type === '')) return true;
              return /(sign\s*in|log\s*in|submit|continue|next|register|create\s*account)/.test(meta);
            }

            var lastSentSignature = '';
            function reportCredentials(pwdInput) {
              if (!pwdInput || window.location.protocol !== 'https:') return;
              var password = (pwdInput.value || '');
              if (password.length < 2) return;
              var userInput = findUsernameField(pwdInput);
              var username = userInput ? (userInput.value || '').trim() : '';
              var sig = window.location.hostname + '|' + username + '|' + password;
              if (sig === lastSentSignature) return;
              lastSentSignature = sig;
              try {
                window.FevroNativeChannel.postMessage(JSON.stringify({
                  nonce: channelNonce,
                  type: 'password_submit',
                  url: window.location.href,
                  username: username,
                  password: password
                }));
              } catch (e) {}
            }

            function scanAndNotify() {
              if (document.hidden || window.__swiftPwdDetectedUrl === window.location.href) return;
              var pwds = querySelectorAllDeep('input[type="password"]', document, 4).filter(function(el) {
                var ac = (el.autocomplete || '').toLowerCase();
                if (ac.indexOf('one-time-code') !== -1 || ac.indexOf('cc-') !== -1) return false;
                return !el.disabled && !el.readOnly && isVisible(el);
              });
              var hasUsernameStep = false;
              if (pwds.length === 0) {
                var stepOneCandidates = querySelectorAllDeep('input[autocomplete="username"], input[autocomplete="email"], input[type="email"]', document, 4);
                hasUsernameStep = stepOneCandidates.some(isLikelyUsernameInput);
              }
              if (pwds.length > 0 || hasUsernameStep) {
                window.__swiftPwdDetectedUrl = window.location.href;
                try {
                  window.FevroNativeChannel.postMessage(JSON.stringify({
                    nonce: channelNonce,
                    type: 'password_form',
                    url: window.location.href
                  }));
                } catch (e) {}
              }
            }

            if (!window.__swiftPwdHooksInstalled) {
              window.__swiftPwdHooksInstalled = true;

              document.addEventListener('submit', function(ev) {
                try {
                  var form = ev.target;
                  if (!form || !form.querySelector) return;
                  var pwd = querySelectorAllDeep('input[type="password"]', form, 3)[0];
                  if (pwd && pwd.value) reportCredentials(pwd);
                } catch (e) {}
              }, true);

              document.addEventListener('click', function(ev) {
                try {
                  var path = ev.composedPath ? ev.composedPath() : [];
                  var rawTarget = path.length > 0 ? path[0] : ev.target;
                  var target = rawTarget && rawTarget.closest ? rawTarget.closest('button, input[type="submit"], [role="button"]') : null;
                  if (!target || !isLikelySubmitControl(target)) return;
                  var form = target.form || (target.closest && target.closest('form')) || document;
                  var pwd = querySelectorAllDeep('input[type="password"]', form, 3)[0];
                  if (pwd && pwd.value && pwd.value.length >= 2) {
                    setTimeout(function() { reportCredentials(pwd); }, 60);
                  }
                } catch (e) {}
              }, true);

              document.addEventListener('keydown', function(ev) {
                try {
                  var path = ev.composedPath ? ev.composedPath() : [];
                  var activeTarget = path.length > 0 ? path[0] : ev.target;
                  if (ev.key === 'Enter' && activeTarget && activeTarget.type === 'password' && activeTarget.value) {
                    reportCredentials(activeTarget);
                  }
                } catch (e) {}
              }, true);

              if (window.MutationObserver && document.documentElement) {
                var scanScheduled = false;
                var obs = new MutationObserver(function(mutations) {
                  if (scanScheduled || document.hidden || window.__swiftPwdDetectedUrl === window.location.href) return;
                  var addedAny = false;
                  for (var m = 0; m < mutations.length; m++) {
                    if (mutations[m].addedNodes && mutations[m].addedNodes.length > 0) {
                      addedAny = true;
                      break;
                    }
                  }
                  if (!addedAny) return;
                  scanScheduled = true;
                  setTimeout(function() {
                    scanScheduled = false;
                    scanAndNotify();
                  }, 550);
                });
                obs.observe(document.documentElement, { childList: true, subtree: true });
              }
            }

            window.__swiftPwdDetectedUrl = null;
            scanAndNotify();
          } catch (e) {}
        })();
        """.trimIndent()
    }

    /**
     * Safely auto-fills the active page's visible username/email and password fields using the
     * native HTMLInputElement value setter, React _valueTracker reset, and InputEvent/input/change/blur
     * events so SPA frameworks (React/Vue/Angular/Lit) immediately pick up the credentials.
     * Supports open Shadow DOM and username-first login steps. Strictly refuses non-HTTPS pages,
     * subframes, hidden/honeypot fields, and OTP/credit-card inputs.
     */
    private fun quoteJsString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\'' -> sb.append("\\'")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '<' -> sb.append("\\u003c")
                '>' -> sb.append("\\u003e")
                '\u2028' -> sb.append("\\u2028")
                '\u2029' -> sb.append("\\u2029")
                else -> if (ch.code < 0x20) {
                    sb.append(String.format("\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    fun buildPasswordAutofillScript(
        username: String,
        password: String,
        expectedOrigin: String = ""
    ): String {
        val safeUser = quoteJsString(username)
        val safePass = quoteJsString(password)
        val safeExpectedOrigin = quoteJsString(expectedOrigin.trim().lowercase())
        return """
            (function() {
              try {
                if (window !== window.top || window.location.protocol !== 'https:') return false;
                var expectedOrigin = $safeExpectedOrigin;
                if (expectedOrigin) {
                  var currentOrigin = (window.location.origin || '').toLowerCase();
                  if (currentOrigin !== expectedOrigin) return false;
                }
                var userVal = $safeUser;
                var passVal = $safePass;

                function querySelectorAllDeep(selector, root, maxDepth) {
                  var results = [];
                  var visited = [];
                  function walk(node, depth) {
                    if (!node || depth > maxDepth || visited.indexOf(node) !== -1) return;
                    visited.push(node);
                    if (node.querySelectorAll) {
                      try {
                        var found = node.querySelectorAll(selector);
                        for (var i = 0; i < found.length; i++) results.push(found[i]);
                        var all = node.querySelectorAll('*');
                        for (var j = 0; j < all.length; j++) {
                          if (all[j].shadowRoot) walk(all[j].shadowRoot, depth + 1);
                        }
                      } catch (e) {}
                    }
                  }
                  walk(root || document, 0);
                  return results;
                }

                function setNativeValue(el, val) {
                  if (!el) return;
                  var lastValue = el.value;
                  var proto = window.HTMLInputElement && window.HTMLInputElement.prototype;
                  var desc = proto ? Object.getOwnPropertyDescriptor(proto, 'value') : null;
                  try { el.focus({ preventScroll: true }); } catch (e) {}
                  if (desc && desc.set) {
                    desc.set.call(el, val);
                  } else {
                    el.value = val;
                  }
                  var tracker = el._valueTracker;
                  if (tracker && typeof tracker.setValue === 'function') {
                    tracker.setValue(lastValue);
                  }
                  try {
                    if (typeof InputEvent === 'function') {
                      el.dispatchEvent(new InputEvent('input', { bubbles: true, composed: true, inputType: 'insertReplacementText', data: val }));
                    } else {
                      el.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
                    }
                  } catch (e) {
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                  }
                  el.dispatchEvent(new Event('change', { bubbles: true, composed: true }));
                  el.dispatchEvent(new Event('blur', { bubbles: true, composed: true }));
                }

                function isVisible(el) {
                  if (!el) return false;
                  var st = window.getComputedStyle(el);
                  if (st.display === 'none' || st.visibility === 'hidden' || st.opacity === '0') return false;
                  var r = el.getBoundingClientRect();
                  return r.width >= 20 && r.height >= 12;
                }

                function getFieldHint(inp) {
                  return (
                    (inp.name || '') + ' ' +
                    (inp.id || '') + ' ' +
                    (inp.autocomplete || '') + ' ' +
                    (inp.placeholder || '') + ' ' +
                    (inp.getAttribute && inp.getAttribute('aria-label') || '')
                  ).toLowerCase();
                }

                function isIgnoredInput(inp) {
                  if (!inp || inp.disabled || inp.readOnly) return true;
                  var ac = (inp.autocomplete || '').toLowerCase();
                  if (ac.indexOf('one-time-code') !== -1 || ac.indexOf('cc-') !== -1) return true;
                  var hint = getFieldHint(inp);
                  if (/(^|[\s_-])(search|otp|totp|2fa|mfa|captcha|pin|cvv|cvc|card|honeypot|bot)([\s_-]|$)/.test(hint)) return true;
                  if (inp.getAttribute && inp.getAttribute('aria-hidden') === 'true') return true;
                  return !isVisible(inp);
                }

                var pwds = querySelectorAllDeep('input[type="password"]', document, 4).filter(function(el) {
                  return !isIgnoredInput(el);
                });
                var currentPwd = pwds.find(function(el) {
                  var ac = (el.autocomplete || '').toLowerCase();
                  return ac === 'current-password' || ac.indexOf('current-password') !== -1;
                }) || pwds[0] || null;
                var scope = (currentPwd && (currentPwd.form || (currentPwd.closest && currentPwd.closest('form')))) || document;

                var userCandidates = querySelectorAllDeep('input', scope, 4).filter(function(inp) {
                  var t = (inp.type || 'text').toLowerCase();
                  if (t !== 'email' && t !== 'text' && t !== 'tel') return false;
                  return !isIgnoredInput(inp);
                });

                var userInput = userCandidates.find(function(inp) {
                  var ac = (inp.autocomplete || '').toLowerCase();
                  return ac === 'username' || ac === 'email' || ac.indexOf('username') !== -1 || ac.indexOf('email') !== -1;
                }) || userCandidates.find(function(inp) {
                  var t = (inp.type || '').toLowerCase();
                  var hint = getFieldHint(inp);
                  return t === 'email' || /(user|email|e-mail|login|account|phone|mobile|identifier)/.test(hint);
                }) || (currentPwd ? userCandidates[0] : null);

                var filled = false;
                if (userInput && userVal) {
                  setNativeValue(userInput, userVal);
                  filled = true;
                }
                if (currentPwd && passVal) {
                  setNativeValue(currentPwd, passVal);
                  filled = true;
                }
                return filled;
              } catch (e) {
                return false;
              }
            })();
        """.trimIndent()
    }
}

