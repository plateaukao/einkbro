// EinkBro userscript GM API shim.
// Templated per-script: __SCRIPT_ID__ and __GM_INFO__ are substituted at inject time.
// Returns a private namespace containing only this script's granted GM APIs.
(function () {

// Some Android System WebView builds don't expose `globalThis` in the injected script
// scope, which breaks modern bundles (e.g. Immersive Translate). Polyfill it first.
if (typeof globalThis === 'undefined') {
    try {
        (typeof self !== 'undefined' ? self : window).globalThis =
            (typeof self !== 'undefined' ? self : window);
    } catch (e) {}
}

// Scripts that route all network through GM_xmlhttpRequest (Immersive Translate deletes
// window.fetch to bypass CORS) wrap each response in `new Response(body, {status})`.
// Null-body statuses (204/205/304) make that throw "Response with null body status
// cannot have body"; subclass so those statuses drop the body.
(function () {
    var Orig = window.Response;
    if (!Orig) return;
    try {
        window.Response = class extends Orig {
            constructor(body, init) {
                init = init || {};
                var s = init.status;
                if (body != null && (s === 204 || s === 205 || s === 304)) super(null, init);
                else super(body, init);
            }
        };
    } catch (e) { /* keep native Response if subclassing unsupported */ }
})();

    var SCRIPT_ID = __SCRIPT_ID__;
    // Per-injection capability token. Native code also checks the current URL and
    // the grant for each API; possession of a token alone is not sufficient.
    var GM_TOKEN = __GM_TOKEN__;
    var GM_INFO = __GM_INFO__;

    // Shared per-page registry with callback maps kept private inside the closure so
    // page scripts cannot read, enumerate, or overwrite registered XHR/menu callbacks.
    var hub = window.__einkbroGM;
    if (!hub) {
        var xhrCallbacks = Object.create(null);
        var menuCallbacks = Object.create(null);
        var seq = 0;
        hub = {
            nextSeq: function () {
                return ++seq;
            },
            registerXhr: function (reqId, cb) {
                if (reqId in xhrCallbacks) return false;
                xhrCallbacks[reqId] = cb;
                return true;
            },
            deleteXhr: function (reqId) {
                delete xhrCallbacks[reqId];
            },
            registerMenu: function (fnId, fn) {
                if (fnId in menuCallbacks) return false;
                menuCallbacks[fnId] = fn;
                return true;
            },
            deleteMenu: function (fnId) {
                delete menuCallbacks[fnId];
            },
            handleXhr: function (reqId, eventName, payload) {
                // Dispatch asynchronously (macrotask). The native bridge delivers this
                // synchronously via evaluateJavascript, which can run inside the same JS
                // turn as a script's `new Promise(executor)` that called GM_xmlhttpRequest.
                // Resolving that promise synchronously from within its own executor leaves
                // it permanently pending in this WebView's V8 — so defer by a turn.
                setTimeout(function () {
                    var cb = xhrCallbacks[reqId];
                    if (!cb) return;
                    var resp;
                    try { resp = JSON.parse(payload); } catch (e) { resp = {}; }
                    if (cb.responseType === 'json' && typeof resp.responseText === 'string') {
                        try { resp.response = JSON.parse(resp.responseText); } catch (e2) {}
                    }
                    try {
                        if (eventName === 'progress') {
                            if (cb.onprogress) cb.onprogress(resp);
                        } else if (eventName === 'error') {
                            if (cb.onerror) cb.onerror(resp);
                        } else if (eventName === 'timeout') {
                            if (cb.ontimeout) cb.ontimeout(resp);
                            else if (cb.onerror) cb.onerror(resp);
                        } else if (eventName === 'load') {
                            // Tampermonkey order: onreadystatechange(readyState 4) then onload.
                            resp.readyState = 4;
                            if (cb.onreadystatechange) cb.onreadystatechange(resp);
                            if (cb.onload) cb.onload(resp);
                        }
                    } catch (cbErr) {
                        console.error('einkbro GM_xhr callback error', cbErr);
                    }
                    if (eventName === 'load' || eventName === 'error' || eventName === 'timeout') {
                        delete xhrCallbacks[reqId];
                    }
                }, 0);
            },
            invokeMenu: function (fnId) {
                var cb = menuCallbacks[fnId];
                if (cb) cb();
            }
        };
        try {
            Object.defineProperty(window, '__einkbroGM', {
                value: Object.freeze(hub),
                writable: false,
                configurable: false,
                enumerable: false
            });
        } catch (e) {
            window.__einkbroGM = hub;
        }
    }

    var bridge = window.einkbroGM;

    function GM_getValue(key, defaultValue) {
        try {
            var raw = bridge.gmGetValue(GM_TOKEN, key);
            if (raw === null || raw === undefined) return defaultValue;
            return JSON.parse(raw);
        } catch (e) {
            return defaultValue;
        }
    }

    function GM_setValue(key, value) {
        bridge.gmSetValue(GM_TOKEN, key, JSON.stringify(value));
    }

    function GM_deleteValue(key) {
        bridge.gmDeleteValue(GM_TOKEN, key);
    }

    function GM_listValues() {
        try {
            return JSON.parse(bridge.gmListValues(GM_TOKEN) || '[]');
        } catch (e) {
            return [];
        }
    }

    function GM_addStyle(css) {
        var style = document.createElement('style');
        style.textContent = css;
        (document.head || document.documentElement).appendChild(style);
        return style;
    }

    function GM_addElement(parentOrTag, tagOrAttrs, maybeAttrs) {
        var parent, tag, attrs;
        if (typeof parentOrTag === 'string') {
            parent = null; tag = parentOrTag; attrs = tagOrAttrs || {};
        } else {
            parent = parentOrTag; tag = tagOrAttrs; attrs = maybeAttrs || {};
        }
        var el = document.createElement(tag);
        for (var k in attrs) {
            if (!attrs.hasOwnProperty(k)) continue;
            if (k === 'textContent') el.textContent = attrs[k];
            else el.setAttribute(k, attrs[k]);
        }
        (parent || document.head || document.documentElement).appendChild(el);
        return el;
    }

    function GM_xmlhttpRequest(details) {
        var reqId = SCRIPT_ID + ':' + hub.nextSeq();
        hub.registerXhr(reqId, {
            onload: details.onload,
            onerror: details.onerror,
            ontimeout: details.ontimeout,
            onprogress: details.onprogress,
            onreadystatechange: details.onreadystatechange,
            responseType: details.responseType || ''
        });
        var wire = {
            method: details.method || 'GET',
            url: details.url,
            headers: details.headers || {},
            data: details.data != null ? details.data : null,
            responseType: details.responseType || '',
            timeout: details.timeout || 0,
            user: details.user || null,
            password: details.password || null
        };
        try {
            bridge.gmXhr(GM_TOKEN, reqId, JSON.stringify(wire));
        } catch (e) {
            hub.deleteXhr(reqId);
            if (details.onerror) details.onerror({ error: String(e) });
        }
        return {
            abort: function () {
                hub.deleteXhr(reqId);
                try { bridge.gmAbortXhr(GM_TOKEN, reqId); } catch (e) {}
            }
        };
    }

    function GM_registerMenuCommand(caption, fn) {
        var fnId = SCRIPT_ID + ':menu:' + hub.nextSeq();
        hub.registerMenu(fnId, fn);
        try { bridge.gmRegisterMenuCommand(GM_TOKEN, String(caption), fnId); } catch (e) {}
        return fnId;
    }

    function GM_unregisterMenuCommand(fnId) {
        hub.deleteMenu(fnId);
        try { bridge.gmUnregisterMenuCommand(GM_TOKEN, fnId); } catch (e) {}
    }

    function GM_openInTab(url, options) {
        var active = true;
        if (typeof options === 'boolean') active = !options; // legacy: openInBackground
        else if (options && typeof options === 'object') active = options.active !== false;
        try { bridge.gmOpenInTab(GM_TOKEN, url, active); } catch (e) {}
        return { closed: false, close: function () {} };
    }

    function GM_setClipboard(text) {
        try { bridge.gmSetClipboard(GM_TOKEN, String(text)); } catch (e) {}
    }

    function GM_log() {
        try { bridge.gmLog(GM_TOKEN, Array.prototype.join.call(arguments, ' ')); } catch (e) {}
    }

    function GM_notification(textOrDetails) {
        var text = typeof textOrDetails === 'object' ? textOrDetails.text : textOrDetails;
        try { bridge.gmNotification(GM_TOKEN, String(text)); } catch (e) {}
    }

    function promisify(fn) {
        return function () {
            var args = arguments;
            return new Promise(function (resolve, reject) {
                try { resolve(fn.apply(null, args)); } catch (e) { reject(e); }
            });
        };
    }

    // GM.xmlHttpRequest must support BOTH styles, exactly like Tampermonkey:
    //  - callback style: caller passes details.onload/onerror; we fire those and return a
    //    control object. Immersive Translate's GM_fetch polyfill uses THIS style.
    //  - promise style: when no onload is given, return a thenable resolving to the response.
    // Implementing only the promise form silently swallows callback-style callers, leaving
    // their wrapping promise pending forever.
    function GM_xmlhttpRequestDual(details) {
        details = details || {};
        if (details.onload || details.onerror || details.onreadystatechange) {
            return GM_xmlhttpRequest(details); // callback style
        }
        // promise style — wire resolve/reject as the callbacks
        return new Promise(function (resolve, reject) {
            var d = {};
            for (var k in details) d[k] = details[k];
            d.onload = resolve;
            d.onerror = reject;
            d.ontimeout = reject;
            GM_xmlhttpRequest(d);
        });
    }

    // Keep privileged closures private to this userscript, never on window.
    var grants = GM_INFO.script.grant || [];
    var api = { GM_info: GM_INFO, unsafeWindow: window };
    var modern = { info: GM_INFO };
    function expose(name, fn, modernFn, modernName) {
        modernName = modernName || name;
        if (grants.indexOf('none') !== -1) return;
        if (grants.indexOf('GM_' + name) === -1 &&
            grants.indexOf('GM.' + name) === -1 &&
            grants.indexOf('GM.' + modernName) === -1) return;
        api['GM_' + name] = fn;
        modern[modernName] = modernFn || fn;
    }
    expose('getValue', GM_getValue, promisify(GM_getValue));
    expose('setValue', GM_setValue, promisify(GM_setValue));
    expose('deleteValue', GM_deleteValue, promisify(GM_deleteValue));
    expose('listValues', GM_listValues, promisify(GM_listValues));
    expose('addStyle', GM_addStyle, promisify(GM_addStyle));
    expose('addElement', GM_addElement, promisify(GM_addElement));
    expose('xmlhttpRequest', GM_xmlhttpRequest, GM_xmlhttpRequestDual, 'xmlHttpRequest');
    if (modern.xmlHttpRequest) modern.xmlhttpRequest = modern.xmlHttpRequest;
    expose('registerMenuCommand', GM_registerMenuCommand);
    expose('unregisterMenuCommand', GM_unregisterMenuCommand);
    expose('openInTab', GM_openInTab);
    expose('setClipboard', GM_setClipboard, promisify(GM_setClipboard));
    expose('log', GM_log);
    expose('notification', GM_notification, promisify(GM_notification));
    api.GM = modern;
    return api;
})();
