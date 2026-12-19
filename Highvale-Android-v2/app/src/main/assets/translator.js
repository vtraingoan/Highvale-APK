(function () {
  if (window.__HV_TR__) return;

  const VI_REGEX = /[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴÈÉẸẺẼÊỀẾỆỂỄÌÍỊỈĨÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠÙÚỤỦŨƯỪỨỰỬỮỲÝỴỶỸĐ]/;
  const HAS_LETTER = /[A-Za-z]/;
  const SKIP_TAGS = new Set([
    'SCRIPT', 'STYLE', 'NOSCRIPT', 'TEMPLATE', 'CODE', 'PRE', 'SVG', 'PATH', 'IFRAME', 'TEXTAREA'
  ]);
  const ATTRS = ['placeholder', 'title', 'aria-label'];
  const COMPACT_UI_TAGS = new Set([
    'BUTTON', 'A', 'LABEL', 'TH', 'SUMMARY', 'H1', 'H2', 'H3', 'H4', 'SPAN', 'DIV', 'LI', 'P'
  ]);

  const state = {
    enabled: true,
    compact: true,
    canvasEnabled: true,
    cache: new Map(),
    pendingQueue: new Set(),
    inflight: new Set(),
    inflightByReq: new Map(),
    nodeOrig: new WeakMap(),
    nodeApplied: new WeakMap(),
    attrOrig: new WeakMap(),
    trackedNodes: new Set(),
    trackedAttrEls: new Set(),
    fittedEls: new Set(),
    reqCounter: 1,
    flushTimer: null,
    scanTimer: null,
    observer: null,
    canvasHooked: false
  };

  function seedCache(mapObj) {
    if (!mapObj || typeof mapObj !== 'object') return;
    for (const k of Object.keys(mapObj)) {
      const v = mapObj[k];
      if (typeof v === 'string' && v.length > 0) {
        state.cache.set(k, v);
      }
    }
  }

  function shouldTranslate(raw) {
    if (!raw || typeof raw !== 'string') return false;
    const s = raw.trim();
    if (s.length < 2 || s.length > 1200) return false;
    if (!HAS_LETTER.test(s)) return false;
    if (VI_REGEX.test(s)) return false;
    if (/^(https?:\/\/|www\.|mailto:|#[0-9a-fA-F]{3,8}$)/i.test(s)) return false;
    if (/^v?\d+(\.\d+)+$/i.test(s)) return false;
    if (/^[\d\s.,:%+\-*/()\[\]$€£¥!?#@&=_]+$/.test(s)) return false;
    // Bỏ qua ký hiệu phím tắt đơn hoặc chuỗi kỹ thuật thuần
    if (/^(FPS|MS|KB|MB|GB|PX|URL|ID)$/i.test(s)) return false;
    return true;
  }

  function matchCase(orig, vi) {
    if (!vi) return vi;
    const letters = orig.replace(/[^A-Za-z]/g, '');
    if (letters.length >= 2 && letters === letters.toUpperCase()) {
      return vi.toUpperCase();
    }
    if (/^[a-z]/.test(orig)) {
      return vi.charAt(0).toLowerCase() + vi.slice(1);
    }
    return vi;
  }

  function lookupExact(trimmed) {
    if (state.cache.has(trimmed)) return state.cache.get(trimmed);
    const lower = trimmed.toLowerCase();
    if (state.cache.has(lower)) {
      return matchCase(trimmed, state.cache.get(lower));
    }
    return null;
  }

  // Tách nhãn + số động (VD: "Gold: 120", "Day 14", "+25 Wood", "HP 80/100")
  // để HUD/bộ đếm game nhảy số mượt mà 0ms không phải gọi dịch lại
  function splitDynamicPattern(trimmed) {
    // Dạng: "Gold: 120", "Level 5", "HP: 80/100", "Wave 3/10"
    let m = trimmed.match(/^([A-Za-z][A-Za-z\s'\-]{0,24}?)([:\s]+[-+]?\d[\d.,/%:\s]*)$/);
    if (m && m[1].trim().length >= 2) {
      return { prefix: '', core: m[1].trim(), suffix: m[2] };
    }
    // Dạng: "+25 Wood", "100 Gold", "50% Defense"
    m = trimmed.match(/^([-+]?\d[\d.,/%]*\s+)([A-Za-z][A-Za-z\s'\-]{1,24})$/);
    if (m && m[2].trim().length >= 2) {
      return { prefix: m[1], core: m[2].trim(), suffix: '' };
    }
    return null;
  }

  function resolveTranslation(raw, enqueueIfMissing) {
    if (!shouldTranslate(raw)) return null;
    const lead = raw.match(/^\s*/)[0];
    const trail = raw.match(/\s*$/)[0];
    const trimmed = raw.trim();

    const direct = lookupExact(trimmed);
    if (direct) return lead + direct + trail;

    const split = splitDynamicPattern(trimmed);
    if (split && shouldTranslate(split.core)) {
      const coreHit = lookupExact(split.core);
      if (coreHit) {
        return lead + split.prefix + coreHit + split.suffix + trail;
      }
      if (enqueueIfMissing) enqueue(split.core);
      return null;
    }

    if (enqueueIfMissing) enqueue(trimmed);
    return null;
  }

  function enqueue(text) {
    if (!text || state.cache.has(text) || state.inflight.has(text)) return;
    state.pendingQueue.add(text);
    scheduleFlush();
  }

  function scheduleFlush() {
    if (state.flushTimer) return;
    state.flushTimer = setTimeout(flushQueue, 65);
  }

  function flushQueue() {
    state.flushTimer = null;
    if (!state.enabled || state.pendingQueue.size === 0) return;
    if (!window.AndroidTranslator || typeof window.AndroidTranslator.translateBatch !== 'function') {
      return;
    }

    const batch = Array.from(state.pendingQueue).slice(0, 45);
    batch.forEach((t) => {
      state.pendingQueue.delete(t);
      state.inflight.add(t);
    });

    const reqId = state.reqCounter++;
    state.inflightByReq.set(reqId, batch);
    try {
      window.AndroidTranslator.translateBatch(reqId, JSON.stringify(batch));
    } catch (e) {
      state.inflightByReq.delete(reqId);
      batch.forEach((t) => state.inflight.delete(t));
    }

    if (state.pendingQueue.size > 0) {
      scheduleFlush();
    }
  }

  // CSS tinh gọn thông minh cho Tiếng Việt trên màn hình ngang
  function applyCompactCss() {
    const id = 'hv-compact-style';
    let styleEl = document.getElementById(id);
    if (!state.enabled || !state.compact) {
      if (styleEl) styleEl.remove();
      restoreAllFittedElements();
      return;
    }
    if (!styleEl) {
      styleEl = document.createElement('style');
      styleEl.id = id;
      styleEl.textContent = `
        html.hv-vi-compact, html.hv-vi-compact body {
          font-family: system-ui, -apple-system, "Roboto", "Noto Sans", "Segoe UI", sans-serif;
          text-rendering: optimizeSpeed;
          -webkit-font-smoothing: antialiased;
        }
        html.hv-vi-compact button,
        html.hv-vi-compact [role="button"],
        html.hv-vi-compact a,
        html.hv-vi-compact .btn,
        html.hv-vi-compact [class*="button"],
        html.hv-vi-compact [class*="tab"] {
          letter-spacing: -0.012em;
          line-height: 1.18;
          overflow-wrap: break-word;
          word-break: break-word;
        }
        html.hv-vi-compact p,
        html.hv-vi-compact li,
        html.hv-vi-compact td,
        html.hv-vi-compact th,
        html.hv-vi-compact h1,
        html.hv-vi-compact h2,
        html.hv-vi-compact h3,
        html.hv-vi-compact h4 {
          overflow-wrap: break-word;
        }
      `;
      (document.head || document.documentElement).appendChild(styleEl);
    }
    document.documentElement.classList.add('hv-vi-compact');
  }

  function restoreAllFittedElements() {
    document.documentElement.classList.remove('hv-vi-compact');
    state.fittedEls.forEach((el) => {
      if (el && el.dataset && el.dataset.hvOrigFs !== undefined) {
        el.style.fontSize = el.dataset.hvOrigFs;
        delete el.dataset.hvOrigFs;
      }
    });
    state.fittedEls.clear();
  }

  // Tự thu nhỏ nhẹ cỡ chữ nếu bản dịch Tiếng Việt tràn khung nút/HUD
  function autoFitElement(el) {
    if (!state.enabled || !state.compact || !el || el.nodeType !== 1) return;
    if (!COMPACT_UI_TAGS.has(el.tagName)) return;
    if (el.offsetParent === null) return; // đang ẩn

    const cw = el.clientWidth;
    const ch = el.clientHeight;
    if (cw < 28 || ch < 12 || cw > window.innerWidth * 0.65) return;

    const cs = window.getComputedStyle(el);
    const isInteractiveOrTight =
      el.tagName === 'BUTTON' ||
      el.tagName === 'A' ||
      el.tagName === 'TH' ||
      el.getAttribute('role') === 'button' ||
      cs.whiteSpace === 'nowrap' ||
      cs.overflowX === 'hidden' ||
      cs.overflow === 'hidden';

    if (!isInteractiveOrTight) return;

    if (el.dataset.hvOrigFs === undefined) {
      el.dataset.hvOrigFs = el.style.fontSize || '';
    } else {
      el.style.fontSize = el.dataset.hvOrigFs;
    }

    const basePx = parseFloat(window.getComputedStyle(el).fontSize);
    if (!basePx || basePx < 10) return;

    const overflows = () =>
      el.scrollWidth > el.clientWidth + 2 ||
      (cs.whiteSpace === 'nowrap' && el.scrollWidth > el.clientWidth + 1) ||
      (el.tagName === 'BUTTON' && ch <= 52 && el.scrollHeight > ch + 4);

    if (!overflows()) return;

    const factors = [0.92, 0.85, 0.78];
    for (const f of factors) {
      el.style.fontSize = Math.max(9.5, basePx * f).toFixed(1) + 'px';
      state.fittedEls.add(el);
      if (!overflows()) break;
    }
  }

  function isSkippableElement(el) {
    if (!el || el.nodeType !== 1) return false;
    if (SKIP_TAGS.has(el.tagName)) return true;
    if (el.isContentEditable) return true;
    if (el.hasAttribute && el.hasAttribute('data-hv-no-translate')) return true;
    return false;
  }

  function processTextNode(node) {
    const parent = node.parentElement;
    if (!parent || isSkippableElement(parent)) return;

    const current = node.nodeValue || '';
    let orig = state.nodeOrig.get(node);
    const lastApplied = state.nodeApplied.get(node);

    // Nếu game tự cập nhật nội dung text mới (VD: thông báo mới / chỉ số mới)
    if (orig === undefined || (lastApplied !== undefined && current !== lastApplied && current !== orig)) {
      orig = current;
      state.nodeOrig.set(node, orig);
      state.nodeApplied.delete(node);
    }

    if (!state.enabled) {
      if (orig !== undefined && current !== orig) {
        node.nodeValue = orig;
      }
      return;
    }

    if (!shouldTranslate(orig)) return;
    state.trackedNodes.add(node);

    const translated = resolveTranslation(orig, true);
    if (translated && translated !== current) {
      state.nodeApplied.set(node, translated);
      node.nodeValue = translated;
      autoFitElement(parent);
    }
  }

  function processElementAttrs(el) {
    if (!el || el.nodeType !== 1 || isSkippableElement(el)) return;

    let saved = state.attrOrig.get(el);
    const checkAttrs = ATTRS.slice();
    if (el.tagName === 'INPUT' && (el.type === 'button' || el.type === 'submit')) {
      checkAttrs.push('value');
    }

    for (const attr of checkAttrs) {
      const val = el.getAttribute(attr);
      if (!val) continue;
      if (!saved) {
        saved = {};
        state.attrOrig.set(el, saved);
      }
      if (saved[attr] === undefined) {
        saved[attr] = val;
      }

      const orig = saved[attr];
      if (!state.enabled) {
        if (val !== orig) el.setAttribute(attr, orig);
        continue;
      }
      if (!shouldTranslate(orig)) continue;
      state.trackedAttrEls.add(el);

      const translated = resolveTranslation(orig, true);
      if (translated && translated !== val) {
        el.setAttribute(attr, translated);
      }
    }
  }

  function scanTree(root) {
    if (!root) return;
    if (root.nodeType === 3) {
      processTextNode(root);
      return;
    }
    if (root.nodeType !== 1 && root.nodeType !== 9) return;

    const target = root.nodeType === 9 ? root.body || root.documentElement : root;
    if (!target || isSkippableElement(target)) return;

    if (target.nodeType === 1) processElementAttrs(target);

    const walker = document.createTreeWalker(
      target,
      NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT,
      {
        acceptNode(n) {
          if (n.nodeType === 1) {
            if (isSkippableElement(n)) return NodeFilter.FILTER_REJECT;
            return NodeFilter.FILTER_ACCEPT;
          }
          return NodeFilter.FILTER_ACCEPT;
        }
      }
    );

    let curr;
    while ((curr = walker.nextNode())) {
      if (curr.nodeType === 3) {
        processTextNode(curr);
      } else if (curr.nodeType === 1) {
        processElementAttrs(curr);
      }
    }
  }

  function applyCachedToTracked() {
    state.trackedNodes.forEach((node) => {
      if (!node.isConnected) {
        state.trackedNodes.delete(node);
        return;
      }
      processTextNode(node);
    });
    state.trackedAttrEls.forEach((el) => {
      if (!el.isConnected) {
        state.trackedAttrEls.delete(el);
        return;
      }
      processElementAttrs(el);
    });
  }

  function scheduleFullScan() {
    if (state.scanTimer) return;
    state.scanTimer = setTimeout(() => {
      state.scanTimer = null;
      scanTree(document.body || document.documentElement);
    }, 80);
  }

  function hookCanvas() {
    if (state.canvasHooked || typeof CanvasRenderingContext2D === 'undefined') return;
    state.canvasHooked = true;

    const proto = CanvasRenderingContext2D.prototype;
    const origFillText = proto.fillText;
    const origStrokeText = proto.strokeText;
    const origMeasureText = proto.measureText;

    function translateCanvasString(str) {
      if (!state.enabled || !state.canvasEnabled || typeof str !== 'string') return str;
      const vi = resolveTranslation(str, true);
      return vi || str;
    }

    proto.fillText = function (text, x, y, maxWidth) {
      if (state.enabled && state.canvasEnabled && typeof text === 'string') {
        const vi = translateCanvasString(text);
        if (vi !== text) {
          if (maxWidth === undefined) {
            const origW = origMeasureText.call(this, text).width;
            const viW = origMeasureText.call(this, vi).width;
            if (state.compact && origW > 18 && viW > origW * 1.14) {
              return origFillText.call(this, vi, x, y, origW * 1.14);
            }
          }
          return maxWidth === undefined
            ? origFillText.call(this, vi, x, y)
            : origFillText.call(this, vi, x, y, maxWidth);
        }
      }
      return maxWidth === undefined
        ? origFillText.call(this, text, x, y)
        : origFillText.call(this, text, x, y, maxWidth);
    };

    proto.strokeText = function (text, x, y, maxWidth) {
      if (state.enabled && state.canvasEnabled && typeof text === 'string') {
        const vi = translateCanvasString(text);
        if (vi !== text) {
          if (maxWidth === undefined) {
            const origW = origMeasureText.call(this, text).width;
            const viW = origMeasureText.call(this, vi).width;
            if (state.compact && origW > 18 && viW > origW * 1.14) {
              return origStrokeText.call(this, vi, x, y, origW * 1.14);
            }
          }
          return maxWidth === undefined
            ? origStrokeText.call(this, vi, x, y)
            : origStrokeText.call(this, vi, x, y, maxWidth);
        }
      }
      return maxWidth === undefined
        ? origStrokeText.call(this, text, x, y)
        : origStrokeText.call(this, text, x, y, maxWidth);
    };

    proto.measureText = function (text) {
      if (state.enabled && state.canvasEnabled && typeof text === 'string') {
        const vi = translateCanvasString(text);
        if (vi !== text) return origMeasureText.call(this, vi);
      }
      return origMeasureText.call(this, text);
    };
  }

  function startObserver() {
    if (state.observer || !document.documentElement) return;
    state.observer = new MutationObserver((mutations) => {
      if (!state.enabled) return;
      let needsScan = false;
      for (const m of mutations) {
        if (m.type === 'characterData') {
          processTextNode(m.target);
        } else if (m.type === 'childList' && m.addedNodes.length > 0) {
          for (const node of m.addedNodes) {
            if (node.nodeType === 1 && node.id === 'hv-compact-style') continue;
            scanTree(node);
          }
        } else if (m.type === 'attributes') {
          needsScan = true;
        }
      }
      if (needsScan) scheduleFullScan();
    });

    state.observer.observe(document.documentElement, {
      childList: true,
      subtree: true,
      characterData: true
    });
  }

  window.__HV_TR__ = {
    init(config, initialCache) {
      if (config) {
        state.enabled = !!config.enabled;
        state.compact = !!config.compact;
        state.canvasEnabled = !!config.canvasEnabled;
      }
      seedCache(initialCache);
      hookCanvas();
      applyCompactCss();
      startObserver();
      if (state.enabled) {
        scanTree(document.body || document.documentElement);
      }
    },

    setConfig(config) {
      const prevEnabled = state.enabled;
      const prevCompact = state.compact;
      if (config.enabled !== undefined) state.enabled = !!config.enabled;
      if (config.compact !== undefined) state.compact = !!config.compact;
      if (config.canvasEnabled !== undefined) state.canvasEnabled = !!config.canvasEnabled;

      applyCompactCss();

      if (!state.enabled && prevEnabled) {
        // Phục hồi nguyên bản tiếng Anh tức thì không cần tải lại trang
        restoreAllFittedElements();
        applyCachedToTracked();
      } else if (state.enabled) {
        if (prevCompact && !state.compact) {
          restoreAllFittedElements();
        }
        scanTree(document.body || document.documentElement);
      }
    },

    rescan() {
      applyCompactCss();
      scanTree(document.body || document.documentElement);
    },

    clearClientCache(initialGlossary) {
      state.cache.clear();
      state.pendingQueue.clear();
      state.inflight.clear();
      state.inflightByReq.clear();
      seedCache(initialGlossary);
      if (state.enabled) {
        scanTree(document.body || document.documentElement);
      }
    },

    onBatchResult(reqId, resultMap) {
      const sentBatch = state.inflightByReq.get(reqId);
      if (sentBatch) {
        sentBatch.forEach((k) => state.inflight.delete(k));
        state.inflightByReq.delete(reqId);
      }
      if (resultMap && typeof resultMap === 'object') {
        for (const k of Object.keys(resultMap)) {
          state.inflight.delete(k);
          const v = resultMap[k];
          if (typeof v === 'string' && v.length > 0) {
            state.cache.set(k, v);
          }
        }
      }
      if (state.enabled) {
        requestAnimationFrame(() => applyCachedToTracked());
      }
    }
  };
})();
