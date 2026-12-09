package com.fevro.browser.engine

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class ExtractedMediaKind(val label: String) {
    IMAGE("Image"),
    VIDEO("Video"),
    AUDIO("Audio")
}

data class ExtractedPageMedia(
    val url: String,
    val kind: ExtractedMediaKind,
    val width: Int = 0,
    val height: Int = 0,
    val label: String = ""
)

/**
 * Pure-Kotlin JS generators and parsers for Wave 3 WebView tools:
 * - Interactive Element Zapper (tap-to-select & hide/block any DOM element)
 * - HTML5 Video/Audio Playback Speed & Seek controls
 * - Page Media Extractor (images, videos, audio sources)
 */
object ElementZapperScripts {

    val PLAYBACK_SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)

    fun formatSpeedLabel(rate: Float): String {
        val clamped = rate.coerceIn(0.25f, 4.0f)
        return when {
            clamped == 1.0f -> "1x"
            clamped == 2.0f -> "2x"
            clamped == 3.0f -> "3x"
            (clamped * 10f) % 1f == 0f -> String.format(Locale.US, "%.1fx", clamped)
            else -> String.format(Locale.US, "%.2fx", clamped)
        }
    }

    fun nextSpeedPreset(current: Float): Float {
        val idx = PLAYBACK_SPEED_PRESETS.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        if (idx == -1) return 1.25f
        return PLAYBACK_SPEED_PRESETS[(idx + 1) % PLAYBACK_SPEED_PRESETS.size]
    }

    fun buildPlaybackRateJs(rate: Float): String {
        val clamped = rate.coerceIn(0.25f, 4.0f)
        val rateStr = String.format(Locale.US, "%.2f", clamped)
        return """
            (function(){
              try {
                window.__fevroPlaybackRate = $rateStr;
                function applyRate(el){
                  try {
                    if (el && (el.tagName === 'VIDEO' || el.tagName === 'AUDIO')) {
                      el.playbackRate = window.__fevroPlaybackRate;
                      el.defaultPlaybackRate = window.__fevroPlaybackRate;
                    }
                  } catch(e){}
                }
                document.querySelectorAll('video,audio').forEach(applyRate);
                if (!window.__fevroRateBound) {
                  window.__fevroRateBound = true;
                  ['play','playing','loadedmetadata'].forEach(function(ev){
                    document.addEventListener(ev, function(e){
                      if (window.__fevroPlaybackRate && window.__fevroPlaybackRate !== 1) {
                        applyRate(e.target);
                      }
                    }, true);
                  });
                }
              } catch(e){}
            })();
        """.trimIndent()
    }

    fun buildSeekDeltaJs(deltaSeconds: Int): String {
        val clamped = deltaSeconds.coerceIn(-120, 120)
        return """
            (function(){
              try {
                var all = Array.from(document.querySelectorAll('video,audio'));
                var m = document.querySelector('video[data-fevro-pip="1"]')
                  || all.find(function(e){ return !e.paused && !e.ended && e.readyState > 0; })
                  || all.find(function(e){ return e.tagName === 'VIDEO' && e.readyState > 0; })
                  || all[0];
                if (m) {
                  var next = (m.currentTime || 0) + ($clamped);
                  if (isFinite(m.duration) && m.duration > 0) {
                    next = Math.min(m.duration, Math.max(0, next));
                  } else {
                    next = Math.max(0, next);
                  }
                  m.currentTime = next;
                }
              } catch(e){}
            })();
        """.trimIndent()
    }

    fun sanitizeCssSelector(raw: String): String? {
        val trimmed = raw.trim().take(240)
        if (trimmed.isEmpty()) return null
        // Disallow braces, semicolons, comments, or @-rules to prevent CSS injection
        if (trimmed.contains('{') || trimmed.contains('}') || trimmed.contains(';') ||
            trimmed.contains("/*") || trimmed.contains("*/") || trimmed.startsWith("@")
        ) {
            return null
        }
        val lower = trimmed.lowercase(Locale.US)
        if (lower == "html" || lower == "body" || lower == "*" || lower == "head") {
            return null
        }
        return trimmed
    }

    fun buildPermanentBlockCss(selector: String): String? {
        val safe = sanitizeCssSelector(selector) ?: return null
        return "$safe { display: none !important; visibility: hidden !important; }"
    }

    /**
     * Enables interactive tap-to-select Element Zapper on the active main frame.
     * Posts selected CSS selector back over FevroNativeChannel using the per-navigation nonce.
     */
    fun buildEnableZapperJs(nonce: String): String {
        val safeNonce = JSONObject.quote(nonce)
        return """
            (function(){
              try {
                if (window.__fevroZapper && window.__fevroZapper.active) return;
                var NONCE = $safeNonce;
                var state = {
                  active: true,
                  selected: null,
                  hiddenStack: [],
                  overlay: null,
                  onClick: null,
                  onTouch: null
                };
                function cssEsc(s) {
                  if (window.CSS && CSS.escape) return CSS.escape(s);
                  return String(s).replace(/([^a-zA-Z0-9_-])/g, '\\$1');
                }
                function buildSelector(el) {
                  if (!el || el === document.body || el === document.documentElement) return '';
                  if (el.id && el.id.length <= 64 && !/^\d/.test(el.id)) {
                    return '#' + cssEsc(el.id);
                  }
                  var parts = [];
                  var cur = el;
                  var depth = 0;
                  while (cur && cur.nodeType === 1 && cur !== document.body && cur !== document.documentElement && depth < 4) {
                    var tag = cur.tagName.toLowerCase();
                    if (cur.id && cur.id.length <= 64 && !/^\d/.test(cur.id)) {
                      parts.unshift('#' + cssEsc(cur.id));
                      break;
                    }
                    var clsList = (typeof cur.className === 'string' ? cur.className : '')
                      .trim().split(/\s+/)
                      .filter(function(c){ return c && c.length <= 40 && !/^fevro/i.test(c) && !/[:\[\]]/.test(c); })
                      .slice(0, 2);
                    var part = tag;
                    if (clsList.length > 0) {
                      part += '.' + clsList.map(cssEsc).join('.');
                    } else if (cur.parentElement) {
                      var siblings = Array.from(cur.parentElement.children).filter(function(s){ return s.tagName === cur.tagName; });
                      if (siblings.length > 1) {
                        part += ':nth-of-type(' + (siblings.indexOf(cur) + 1) + ')';
                      }
                    }
                    parts.unshift(part);
                    try {
                      var candidate = parts.join(' > ');
                      if (document.querySelectorAll(candidate).length === 1) return candidate;
                    } catch(e){}
                    cur = cur.parentElement;
                    depth++;
                  }
                  return parts.join(' > ');
                }
                function ensureOverlay() {
                  if (state.overlay && state.overlay.isConnected) return state.overlay;
                  var box = document.createElement('div');
                  box.id = '__fevro_zapper_box';
                  box.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483647;border:2px solid #EF4444;background:rgba(239,68,68,0.18);border-radius:6px;transition:all 90ms ease;display:none;box-sizing:border-box;';
                  (document.documentElement || document.body).appendChild(box);
                  state.overlay = box;
                  return box;
                }
                function highlight(el) {
                  var box = ensureOverlay();
                  if (!el || el === document.body || el === document.documentElement) {
                    state.selected = null;
                    box.style.display = 'none';
                    postPick('', '', 0);
                    return;
                  }
                  state.selected = el;
                  var r = el.getBoundingClientRect();
                  box.style.left = Math.max(0, r.left) + 'px';
                  box.style.top = Math.max(0, r.top) + 'px';
                  box.style.width = Math.max(8, r.width) + 'px';
                  box.style.height = Math.max(8, r.height) + 'px';
                  box.style.display = 'block';
                  var sel = buildSelector(el);
                  var count = 0;
                  try { count = sel ? document.querySelectorAll(sel).length : 0; } catch(e){}
                  postPick(sel, el.tagName ? el.tagName.toLowerCase() : '', count);
                }
                function postPick(selector, tagName, matchCount) {
                  if (!window.FevroNativeChannel) return;
                  try {
                    window.FevroNativeChannel.postMessage(JSON.stringify({
                      nonce: NONCE,
                      type: 'zapper_pick',
                      selector: selector,
                      tagName: tagName,
                      matchCount: matchCount,
                      hiddenCount: state.hiddenStack.length
                    }));
                  } catch(e){}
                }
                state.highlight = highlight;
                state.postPick = postPick;
                state.onClick = function(ev) {
                  if (!state.active) return;
                  ev.preventDefault();
                  ev.stopPropagation();
                  ev.stopImmediatePropagation();
                  var t = ev.target;
                  if (t && t.id === '__fevro_zapper_box') return;
                  highlight(t);
                };
                document.addEventListener('click', state.onClick, true);
                window.__fevroZapper = state;
                postPick('', '', 0);
              } catch(e){}
            })();
        """.trimIndent()
    }

    val ZAPPER_SELECT_PARENT_JS: String = """
        (function(){
          try {
            var z = window.__fevroZapper;
            if (!z || !z.active || !z.selected) return;
            var p = z.selected.parentElement;
            if (p && p !== document.body && p !== document.documentElement) {
              z.highlight(p);
            }
          } catch(e){}
        })();
    """.trimIndent()

    val ZAPPER_HIDE_SELECTED_JS: String = """
        (function(){
          try {
            var z = window.__fevroZapper;
            if (!z || !z.active || !z.selected) return;
            var el = z.selected;
            z.hiddenStack.push({ el: el, prevDisplay: el.style.getPropertyValue('display'), prevPriority: el.style.getPropertyPriority('display') });
            el.style.setProperty('display', 'none', 'important');
            z.highlight(null);
          } catch(e){}
        })();
    """.trimIndent()

    val ZAPPER_UNDO_HIDE_JS: String = """
        (function(){
          try {
            var z = window.__fevroZapper;
            if (!z || !z.active || !z.hiddenStack || z.hiddenStack.length === 0) return;
            var entry = z.hiddenStack.pop();
            if (entry && entry.el) {
              if (entry.prevDisplay) {
                entry.el.style.setProperty('display', entry.prevDisplay, entry.prevPriority || '');
              } else {
                entry.el.style.removeProperty('display');
              }
              z.highlight(entry.el);
            }
          } catch(e){}
        })();
    """.trimIndent()

    val DISABLE_ZAPPER_JS: String = """
        (function(){
          try {
            var z = window.__fevroZapper;
            if (!z) return;
            z.active = false;
            if (z.onClick) document.removeEventListener('click', z.onClick, true);
            if (z.overlay && z.overlay.parentNode) z.overlay.parentNode.removeChild(z.overlay);
            window.__fevroZapper = null;
          } catch(e){}
        })();
    """.trimIndent()

    /**
     * Scans active DOM for downloadable/viewable images, videos, and audio sources.
     */
    val EXTRACT_PAGE_MEDIA_JS: String = """
        (function(){
          try {
            var out = [];
            var seen = {};
            function add(url, kind, w, h, label) {
              if (!url || typeof url !== 'string') return;
              var u = url.trim();
              if (!/^https?:\/\//i.test(u)) return;
              if (seen[u]) return;
              seen[u] = true;
              out.push({ url: u, kind: kind, w: w || 0, h: h || 0, label: (label || '').slice(0, 80) });
            }
            Array.from(document.querySelectorAll('video')).forEach(function(v){
              if (v.currentSrc) add(v.currentSrc, 'VIDEO', v.videoWidth || 0, v.videoHeight || 0, v.title || '');
              if (v.src) add(v.src, 'VIDEO', v.videoWidth || 0, v.videoHeight || 0, v.title || '');
              Array.from(v.querySelectorAll('source')).forEach(function(s){
                if (s.src) add(s.src, 'VIDEO', v.videoWidth || 0, v.videoHeight || 0, s.type || '');
              });
              if (v.poster) add(v.poster, 'IMAGE', v.videoWidth || 0, v.videoHeight || 0, 'Video Poster');
            });
            Array.from(document.querySelectorAll('audio')).forEach(function(a){
              if (a.currentSrc) add(a.currentSrc, 'AUDIO', 0, 0, a.title || '');
              if (a.src) add(a.src, 'AUDIO', 0, 0, a.title || '');
              Array.from(a.querySelectorAll('source')).forEach(function(s){
                if (s.src) add(s.src, 'AUDIO', 0, 0, s.type || '');
              });
            });
            var imgs = Array.from(document.querySelectorAll('img'));
            for (var i = 0; i < imgs.length && out.length < 180; i++) {
              var img = imgs[i];
              var src = img.currentSrc || img.src || img.getAttribute('data-src') || '';
              var w = img.naturalWidth || img.width || 0;
              var h = img.naturalHeight || img.height || 0;
              if ((w > 0 && w < 32) && (h > 0 && h < 32)) continue;
              add(src, 'IMAGE', w, h, img.alt || img.title || '');
            }
            return JSON.stringify(out.slice(0, 160));
          } catch(e) {
            return '[]';
          }
        })();
    """.trimIndent()

    fun parseExtractedMediaJson(rawJsResult: String?): List<ExtractedPageMedia> {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") return emptyList()
        val unwrapped = runCatching {
            val trimmed = rawJsResult.trim()
            if (trimmed.startsWith("\"")) {
                JSONObject("{\"v\":$trimmed}").optString("v", "[]")
            } else {
                trimmed
            }
        }.getOrDefault("[]")

        val arr = runCatching { JSONArray(unwrapped) }.getOrNull() ?: return emptyList()
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<ExtractedPageMedia>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url", "").trim()
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                continue
            }
            if (!seen.add(url)) continue
            val kind = runCatching {
                ExtractedMediaKind.valueOf(obj.optString("kind", "IMAGE"))
            }.getOrDefault(ExtractedMediaKind.IMAGE)
            result.add(
                ExtractedPageMedia(
                    url = url,
                    kind = kind,
                    width = obj.optInt("w", 0).coerceAtLeast(0),
                    height = obj.optInt("h", 0).coerceAtLeast(0),
                    label = obj.optString("label", "").trim().take(80)
                )
            )
        }
        return result
    }
}
