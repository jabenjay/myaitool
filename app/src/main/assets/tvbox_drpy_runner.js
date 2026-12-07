// Jools TVBox JS / drpy2 Runtime Bridge (ES5/ES6 compatible for QuickJS & JavaScriptCore)
(function(global) {
    if (global.__JOOLS_DRPY_READY__) return;
    global.__JOOLS_DRPY_READY__ = true;

    var _kv = {};
    global.local = {
        get: function(key, defVal) { return _kv.hasOwnProperty(key) ? _kv[key] : (defVal || ""); },
        set: function(key, val) { _kv[key] = val; },
        delete: function(key) { delete _kv[key]; }
    };
    if (!global.console) global.console = {};
    global.console.log = global.console.log || function() {};
    global.console.warn = global.console.warn || function() {};
    global.console.error = global.console.error || function() {};

    var _b64chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=";
    if (!global.btoa) {
        global.btoa = function(str) {
            var out = "", i = 0, s = String(str);
            while (i < s.length) {
                var c1 = s.charCodeAt(i++) & 0xff;
                if (i === s.length) {
                    out += _b64chars.charAt(c1 >> 2) + _b64chars.charAt((c1 & 0x3) << 4) + "==";
                    break;
                }
                var c2 = s.charCodeAt(i++) & 0xff;
                if (i === s.length) {
                    out += _b64chars.charAt(c1 >> 2) + _b64chars.charAt(((c1 & 0x3) << 4) | ((c2 & 0xf0) >> 4)) + _b64chars.charAt((c2 & 0xf) << 2) + "=";
                    break;
                }
                var c3 = s.charCodeAt(i++) & 0xff;
                out += _b64chars.charAt(c1 >> 2) + _b64chars.charAt(((c1 & 0x3) << 4) | ((c2 & 0xf0) >> 4)) + _b64chars.charAt(((c2 & 0xf) << 2) | ((c3 & 0xc0) >> 6)) + _b64chars.charAt(c3 & 0x3f);
            }
            return out;
        };
    }
    if (!global.atob) {
        global.atob = function(str) {
            var s = String(str).replace(/=+$/, ""), out = "", i = 0;
            while (i < s.length) {
                var e1 = _b64chars.indexOf(s.charAt(i++));
                var e2 = _b64chars.indexOf(s.charAt(i++));
                var e3 = _b64chars.indexOf(s.charAt(i++));
                var e4 = _b64chars.indexOf(s.charAt(i++));
                var c1 = (e1 << 2) | (e2 >> 4);
                var c2 = ((e2 & 15) << 4) | (e3 >> 2);
                var c3 = ((e3 & 3) << 6) | e4;
                out += String.fromCharCode(c1);
                if (e3 !== 64 && e3 >= 0) out += String.fromCharCode(c2);
                if (e4 !== 64 && e4 >= 0) out += String.fromCharCode(c3);
            }
            return out;
        };
    }

    global.req = function(url, options) {
        try {
            var raw = global.__jools_req(String(url), JSON.stringify(options || {}));
            return JSON.parse(raw || "{}");
        } catch (e) {
            return { code: 0, headers: {}, content: "" };
        }
    };
    global.request = function(url, options) {
        var r = global.req(url, options);
        return r && r.content ? r.content : "";
    };
    global.fetch = global.request;
    global.urlencode = function(s) { return encodeURIComponent(String(s || "")); };
    global.urljoin = function(base, rel) {
        if (!rel) return base || "";
        var r = String(rel).trim();
        if (/^https?:\/\//i.test(r)) return r;
        if (r.indexOf("//") === 0) return "https:" + r;
        var b = String(base || "");
        var m = b.match(/^(https?:\/\/[^\/]+)/i);
        var origin = m ? m[1] : "";
        if (r.charAt(0) === "/") return origin + r;
        var dir = b.replace(/[#?].*$/, "").replace(/\/[^\/]*$/, "/");
        return dir + r;
    };

    function stripTags(html) {
        return String(html || "")
            .replace(/<script[\s\S]*?<\/script>/gi, "")
            .replace(/<style[\s\S]*?<\/style>/gi, "")
            .replace(/<[^>]+>/g, " ")
            .replace(/&nbsp;/gi, " ")
            .replace(/&amp;/gi, "&")
            .replace(/&lt;/gi, "<")
            .replace(/&gt;/gi, ">")
            .replace(/&quot;/gi, '"')
            .replace(/\s+/g, " ")
            .trim();
    }

    function matchSingleSelector(html, sel) {
        sel = String(sel || "").trim();
        if (!sel) return [String(html || "")];
        var eqIdx = -1;
        var eqMatch = sel.match(/:eq\((-?\d+)\)\s*$/);
        if (eqMatch) {
            eqIdx = parseInt(eqMatch[1], 10);
            sel = sel.slice(0, eqMatch.index).trim();
        }
        var tag = "[a-zA-Z0-9]+";
        var idMatch = sel.match(/#([a-zA-Z0-9_-]+)/);
        var clsMatches = [];
        var cm, clsRe = /\.([a-zA-Z0-9_-]+)/g;
        while ((cm = clsRe.exec(sel)) !== null) clsMatches.push(cm[1]);
        var tagMatch = sel.match(/^([a-zA-Z0-9*]+)/);
        if (tagMatch && tagMatch[1] !== "*") tag = tagMatch[1];

        var re = new RegExp("<(" + tag + ")(\\s[^>]*)?>([\\s\\S]*?)<\\/\\1>|<(" + tag + ")(\\s[^>]*?)?\\/?>", "gi");
        var results = [], m;
        var voidTags = { img: 1, br: 1, hr: 1, input: 1, meta: 1, link: 1 };
        while ((m = re.exec(html)) !== null) {
            var tName = (m[1] || m[4] || "").toLowerCase();
            var attrs = m[2] || m[5] || "";
            if (m[4] && !voidTags[tName]) {
                // fallback self-closed only for void tags unless no closing tag
            }
            if (idMatch) {
                var idRe = new RegExp("\\bid\\s*=\\s*[\"']?" + idMatch[1] + "\\b", "i");
                if (!idRe.test(attrs)) continue;
            }
            var ok = true;
            for (var i = 0; i < clsMatches.length; i++) {
                var cRe = new RegExp("\\bclass\\s*=\\s*[\"'][^\"']*\\b" + clsMatches[i] + "\\b", "i");
                if (!cRe.test(attrs)) { ok = false; break; }
            }
            if (ok) results.push(m[0]);
        }
        if (eqIdx >= 0) return eqIdx < results.length ? [results[eqIdx]] : [];
        if (eqIdx < -1) {
            var idx = results.length + eqIdx;
            return (idx >= 0 && idx < results.length) ? [results[idx]] : [];
        }
        return results;
    }

    function queryHtmlList(html, selectorChain) {
        var parts = String(selectorChain || "").trim().split(/\s+/);
        var cur = [String(html || "")];
        for (var i = 0; i < parts.length; i++) {
            var part = parts[i].trim();
            if (!part) continue;
            var next = [];
            for (var j = 0; j < cur.length; j++) {
                var sub = matchSingleSelector(cur[j], part);
                for (var k = 0; k < sub.length; k++) next.push(sub[k]);
            }
            cur = next;
        }
        return cur;
    }

    function extractAttr(elemHtml, attrSpec) {
        var alts = String(attrSpec || "Text").split("||");
        for (var i = 0; i < alts.length; i++) {
            var a = alts[i].trim();
            if (!a || a === "Text") {
                var txt = stripTags(elemHtml);
                if (txt) return txt;
            } else if (a === "Html") {
                return String(elemHtml || "");
            } else {
                var re = new RegExp("\\b" + a + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", "i");
                var m = String(elemHtml || "").match(re);
                if (m) {
                    var val = (m[1] !== undefined ? m[1] : (m[2] !== undefined ? m[2] : m[3])) || "";
                    if (val) return val;
                }
            }
        }
        return "";
    }

    global.pdfa = function(html, ruleStr) {
        if (!html || !ruleStr) return [];
        var r = String(ruleStr).split(";")[0].trim();
        return queryHtmlList(html, r);
    };
    global.pdfh = function(html, ruleStr) {
        if (!html || !ruleStr) return "";
        var parts = String(ruleStr).split("&&");
        var sel = parts[0].trim();
        var attr = parts.length > 1 ? parts[1].trim() : "Text";
        var list = sel ? queryHtmlList(html, sel) : [String(html)];
        if (!list.length) return "";
        return extractAttr(list[0], attr);
    };
    global.pd = function(html, ruleStr, baseUrl) {
        var v = global.pdfh(html, ruleStr);
        return v ? global.urljoin(baseUrl || "", v) : "";
    };
    global.jsp = { pdfa: global.pdfa, pdfh: global.pdfh, pd: global.pd };
    global.parseDomForArray = global.pdfa;
    global.parseDomForHtml = global.pdfh;

    function buildRuleHeaders(r) {
        var h = {
            "User-Agent": "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        };
        if (r && r.headers && typeof r.headers === "object") {
            for (var k in r.headers) {
                if (r.headers.hasOwnProperty(k)) h[k] = String(r.headers[k]);
            }
        }
        return h;
    }

    function parseRuleList(html, ruleDef, host) {
        if (!html || !ruleDef) return [];
        var parts = String(ruleDef).split(";");
        if (parts.length < 2) return [];
        var listSel = parts[0].trim();
        var titleSel = parts[1] || "";
        var picSel = parts[2] || "";
        var descSel = parts[3] || "";
        var linkSel = parts[4] || "";
        var elems = queryHtmlList(html, listSel);
        var out = [];
        for (var i = 0; i < elems.length; i++) {
            var el = elems[i];
            var name = titleSel ? global.pdfh(el, titleSel) : "";
            var pic = picSel ? global.pd(el, picSel, host) : "";
            var rem = descSel ? global.pdfh(el, descSel) : "";
            var url = linkSel ? global.pd(el, linkSel, host) : "";
            if (name && url) {
                out.push({ vod_id: url, vod_name: name, vod_pic: pic, vod_remarks: rem });
            }
        }
        return out;
    }

    function drpyHome(r) {
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var classes = [];
        if (r.class_name && r.class_url) {
            var names = String(r.class_name).split("&");
            var urls = String(r.class_url).split("&");
            for (var i = 0; i < Math.min(names.length, urls.length); i++) {
                if (names[i] && urls[i]) classes.push({ type_id: urls[i], type_name: names[i] });
            }
        }
        var list = [];
        if (host) {
            var html = global.request(host + (r.homeUrl || "/"), { headers: hdrs });
            if (!classes.length && r.class_parse) {
                var cp = String(r.class_parse).split(";");
                if (cp.length >= 3) {
                    var cElems = queryHtmlList(html, cp[0]);
                    for (var j = 0; j < cElems.length; j++) {
                        var cn = global.pdfh(cElems[j], cp[1]);
                        var cu = global.pdfh(cElems[j], cp[2]);
                        if (cn && cu) classes.push({ type_id: cu, type_name: cn });
                    }
                }
            }
            if (r["推荐"]) {
                list = parseRuleList(html, r["推荐"], host);
            }
            if (!list.length && r["一级"]) {
                list = parseRuleList(html, r["一级"], host);
            }
        }
        return { class: classes, list: list };
    }

    function drpyCategory(r, tid, pg) {
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var tpl = String(r.url || "");
        var target = tpl.replace(/fyclass/g, encodeURIComponent(tid)).replace(/fypage/g, String(pg || "1"));
        target = global.urljoin(host + "/", target);
        var html = global.request(target, { headers: hdrs });
        return { list: parseRuleList(html, r["一级"], host) };
    }

    function drpySearch(r, key, pg) {
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var tpl = String(r.searchUrl || "");
        if (!tpl) return { list: [] };
        var target = tpl.replace(/\*\*/g, encodeURIComponent(key)).replace(/fypage/g, String(pg || "1"));
        target = global.urljoin(host + "/", target);
        var html = global.request(target, { headers: hdrs });
        var searchRule = r["搜索"] === "*" ? r["一级"] : r["搜索"];
        return { list: parseRuleList(html, searchRule, host) };
    }

    function drpyDetail(r, ids) {
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var vid = Array.isArray(ids) ? ids[0] : String(ids || "");
        var target = global.urljoin(host + "/", vid);
        var html = global.request(target, { headers: hdrs });
        var vodName = "", vodPic = "", vodContent = "", playFrom = [], playUrl = [];
        var sec = r["二级"];
        if (sec && typeof sec === "object") {
            if (sec.title) vodName = global.pdfh(html, sec.title.split(";")[0]);
            if (sec.img) vodPic = global.pd(html, sec.img, host);
            if (sec.desc) vodContent = global.pdfh(html, sec.desc);
            if (sec.tabs) {
                var tElems = queryHtmlList(html, sec.tabs);
                for (var i = 0; i < tElems.length; i++) playFrom.push(stripTags(tElems[i]) || ("线路" + (i + 1)));
            }
            if (sec.lists) {
                var lSel = String(sec.lists).replace(/#id/g, "");
                var lists = queryHtmlList(html, lSel);
                var group = [];
                for (var j = 0; j < lists.length; j++) {
                    var en = global.pdfh(lists[j], "Text");
                    var eu = global.pd(lists[j], "href", host);
                    if (en && eu) group.push(en + "$" + eu);
                }
                if (group.length) {
                    if (!playFrom.length) playFrom.push("默认线路");
                    playUrl.push(group.join("#"));
                }
            }
        }
        if (!vodName) vodName = global.pdfh(html, "h1") || global.pdfh(html, "title");
        return {
            list: [{
                vod_id: vid,
                vod_name: vodName,
                vod_pic: vodPic,
                vod_content: vodContent,
                vod_play_from: playFrom.join("$$$"),
                vod_play_url: playUrl.join("$$$")
            }]
        };
    }

    function drpyPlay(r, flag, id) {
        var url = String(id || "");
        if (/\.(m3u8|mp4|mkv|flv|ts)(\?|$)/i.test(url)) {
            return { parse: 0, url: url };
        }
        var host = (r.host || "").replace(/\/+$/, "");
        var hdrs = buildRuleHeaders(r);
        var html = global.request(global.urljoin(host + "/", url), { headers: hdrs });
        var m = html.match(/https?:\/\/[^"'\\\s<>]+\.(?:m3u8|mp4)[^"'\\\s<>]*/i);
        if (m) return { parse: 0, url: m[0] };
        return { parse: r.play_parse ? 1 : 0, url: url };
    }

    global.__jools_run = function(method, a1, a2, a3, a4) {
        try {
            var sp = global.__JS_SPIDER__;
            var res = null;
            if (sp) {
                if (method === "init") {
                    if (typeof sp.init === "function") sp.init(a1 || "");
                    return "{}";
                } else if (method === "home") {
                    res = typeof sp.home === "function" ? sp.home(true) : (typeof sp.homeContent === "function" ? sp.homeContent(true) : {});
                } else if (method === "category") {
                    res = typeof sp.category === "function" ? sp.category(a1, a2, true, {}) : (typeof sp.categoryContent === "function" ? sp.categoryContent(a1, a2, true, {}) : {});
                } else if (method === "detail") {
                    res = typeof sp.detail === "function" ? sp.detail(a1) : (typeof sp.detailContent === "function" ? sp.detailContent([a1]) : {});
                } else if (method === "search") {
                    res = typeof sp.search === "function" ? sp.search(a1, false, a2 || "1") : (typeof sp.searchContent === "function" ? sp.searchContent(a1, false, a2 || "1") : {});
                } else if (method === "play") {
                    res = typeof sp.play === "function" ? sp.play(a1, a2, []) : (typeof sp.playerContent === "function" ? sp.playerContent(a1, a2, []) : {});
                }
                return typeof res === "string" ? res : JSON.stringify(res || {});
            }
            var r = global.rule;
            if (r) {
                if (method === "init") {
                    if (typeof r["预处理"] === "function") { try { r["预处理"](); } catch (e) {} }
                    return "{}";
                } else if (method === "home") {
                    res = drpyHome(r);
                } else if (method === "category") {
                    res = drpyCategory(r, a1, a2);
                } else if (method === "detail") {
                    res = drpyDetail(r, [a1]);
                } else if (method === "search") {
                    res = drpySearch(r, a1, a2 || "1");
                } else if (method === "play") {
                    res = drpyPlay(r, a1, a2);
                }
                return JSON.stringify(res || {});
            }
            return "{}";
        } catch (err) {
            return JSON.stringify({ error: String(err) });
        }
    };
})(this);
