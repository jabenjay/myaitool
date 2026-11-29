package com.jaben.tools.data

import android.content.Context

object BrowserCleanModeHelper {
    private const val PREFS_NAME = "jools_browser_prefs"
    private const val KEY_CLEAN_MODE = "clean_mode_enabled"

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CLEAN_MODE, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CLEAN_MODE, enabled)
            .apply()
    }

    val CLEAN_MODE_GUARD_JS: String = """
        (function() {
            if (window.__joolsCleanGuardInstalled) return;
            window.__joolsCleanGuardInstalled = true;
            try {
                window.open = function() { return null; };
                window.alert = function() {};
                window.confirm = function() { return false; };
                window.prompt = function() { return null; };
            } catch (e) {}

            try {
                document.addEventListener('click', function(ev) {
                    var t = ev.target;
                    while (t && t.tagName && t.tagName.toLowerCase() !== 'a') {
                        t = t.parentElement;
                    }
                    if (!t) return;
                    if (t.getAttribute('target') === '_blank') {
                        t.setAttribute('target', '_self');
                    }
                    var href = (t.getAttribute('href') || '').toLowerCase();
                    if (href.indexOf('javascript:void') === 0 || href.indexOf('intent:') === 0 || href.indexOf('market:') === 0) {
                        ev.preventDefault();
                        ev.stopPropagation();
                    }
                }, true);
            } catch (e) {}
        })();
    """.trimIndent()

    val CLEAN_MODE_JS: String = """
        (function() {
            try {
                if (sessionStorage.getItem('__jools_bypass_clean_url') === location.href) {
                    return;
                }
            } catch (e) {}

            function stripAdsAndOverlays() {
                try {
                    window.open = function() { return null; };
                    window.alert = function() {};
                    window.confirm = function() { return false; };
                    window.prompt = function() { return null; };
                } catch (e) {}

                var adSel = '[id*="ad_"],[id*="ads_"],[id^="ad-"],[class*="ad-banner"],[class*="ad_banner"],[class*="popup"],[class*="pop-up"],[class*="float-ad"],[class*="floating-ad"],[class*="bottom-ad"],[class*="top-ad"],[class*="advert"],ins.adsbygoogle,iframe[src*="ads"],iframe[src*="doubleclick"],iframe[src*="pop"],iframe[src*="ad."]';
                var nodes = document.querySelectorAll(adSel);
                for (var i = 0; i < nodes.length; i++) {
                    try { nodes[i].remove(); } catch (e) {}
                }

                var vw = window.innerWidth || 360;
                var vh = window.innerHeight || 640;
                var all = document.querySelectorAll('div, section, aside, a, span');
                for (var j = 0; j < all.length; j++) {
                    var el = all[j];
                    if (!el || el.id === 'jools-clean-root' || (el.closest && el.closest('#jools-clean-root'))) continue;
                    try {
                        var cs = getComputedStyle(el);
                        var pos = cs.position;
                        if (pos === 'fixed' || pos === 'sticky' || pos === 'absolute') {
                            var r = el.getBoundingClientRect();
                            var z = parseInt(cs.zIndex || '0', 10) || 0;
                            var coversScreen = (r.width >= vw * 0.75 && r.height >= vh * 0.55);
                            var isCornerFloat = (pos === 'fixed' && z >= 99 && r.height < vh * 0.25 && r.width > 40 && !el.querySelector('video'));
                            var isInvisibleOverlay = (coversScreen && (parseFloat(cs.opacity || '1') < 0.15 || cs.backgroundColor === 'rgba(0, 0, 0, 0)' || cs.backgroundColor === 'transparent') && !el.querySelector('video,input'));
                            if (isInvisibleOverlay || isCornerFloat) {
                                if (!el.querySelector('video, audio, form')) {
                                    el.remove();
                                }
                            }
                        }
                    } catch (e) {}
                }
            }

            stripAdsAndOverlays();

            if (document.getElementById('jools-clean-root')) {
                return;
            }

            function escHtml(s) {
                return String(s || '')
                    .replace(/&/g, '&amp;')
                    .replace(/</g, '&lt;')
                    .replace(/>/g, '&gt;')
                    .replace(/"/g, '&quot;');
            }

            function absUrl(u) {
                if (!u) return '';
                try { return new URL(u, location.href).href; } catch (e) { return u; }
            }

            function textOf(el) {
                return (el && (el.innerText || el.textContent) || '').replace(/\s+/g, ' ').trim();
            }

            function isAdText(t) {
                var low = t.toLowerCase();
                var bad = ['记住本站', '永久域名', '最新网址', '请收藏', '章节错误', '点此举报', '加入书签', '推荐阅读', '手机阅读', '天才一秒记住', 'app下载', '下载app', '立即下载', '点击下载', '澳门', '威尼斯人', '真人娱乐', '博彩', '开奖'];
                for (var i = 0; i < bad.length; i++) {
                    if (low.indexOf(bad[i]) !== -1) return true;
                }
                return false;
            }

            function findNavLink(patterns) {
                var links = document.querySelectorAll('a[href]');
                for (var i = 0; i < links.length; i++) {
                    var a = links[i];
                    var href = a.getAttribute('href') || '';
                    if (!href || href === '#' || href.indexOf('javascript:') === 0) continue;
                    var txt = textOf(a);
                    if (!txt || txt.length > 18) continue;
                    for (var p = 0; p < patterns.length; p++) {
                        if (txt.indexOf(patterns[p]) !== -1) {
                            return { text: txt, href: absUrl(href) };
                        }
                    }
                }
                return null;
            }

            // 1. Detect Video Playback Page
            function detectVideoPlayer() {
                var videos = document.querySelectorAll('video');
                for (var i = 0; i < videos.length; i++) {
                    var v = videos[i];
                    var src = v.currentSrc || v.getAttribute('src') || '';
                    if (!src) {
                        var sEl = v.querySelector('source[src]');
                        if (sEl) src = sEl.getAttribute('src') || '';
                    }
                    if (src && src.indexOf('blob:') !== 0) {
                        return { type: 'video', src: absUrl(src), poster: absUrl(v.getAttribute('poster') || '') };
                    }
                }
                var iframes = document.querySelectorAll('iframe[src]');
                var playerKw = /player|play|m3u8|mp4|dplayer|ckplayer|artplayer|xgplayer|aliplayer|jx|parse|video|embed/i;
                var adKw = /doubleclick|googlesyndication|adsystem|popads|exoclick|juicyads|trafficjunky|adserver/i;
                for (var j = 0; j < iframes.length; j++) {
                    var f = iframes[j];
                    var fsrc = f.getAttribute('src') || '';
                    if (!fsrc || adKw.test(fsrc)) continue;
                    var meta = (fsrc + ' ' + (f.id || '') + ' ' + (f.className || ''));
                    var r = f.getBoundingClientRect();
                    if (playerKw.test(meta) || (r.width >= 240 && r.height >= 160)) {
                        return { type: 'iframe', src: absUrl(fsrc) };
                    }
                }
                return null;
            }

            // 2. Detect Novel / Article Reading Page
            function detectNovelContent() {
                var preferred = document.querySelector('#content, #chaptercontent, #ChapterContent, .content, .read-content, .chapter-content, .txt, #txt, article');
                var candidates = preferred ? [preferred] : Array.prototype.slice.call(document.querySelectorAll('div, article, main, section'));
                var bestEl = null;
                var bestScore = 0;

                for (var i = 0; i < candidates.length; i++) {
                    var el = candidates[i];
                    if (!el || el.tagName === 'BODY') continue;
                    var clone = el.cloneNode(true);
                    var rm = clone.querySelectorAll('script, style, ins, iframe, nav, header, footer, form, button, .ad, [class*="ad-"]');
                    for (var k = 0; k < rm.length; k++) rm[k].remove();

                    var totalLen = textOf(clone).length;
                    if (totalLen < 260) continue;

                    var linkLen = 0;
                    var aList = clone.querySelectorAll('a');
                    for (var a = 0; a < aList.length; a++) linkLen += textOf(aList[a]).length;
                    if (linkLen / Math.max(1, totalLen) > 0.32) continue;

                    var score = totalLen - linkLen * 2;
                    if (preferred && el === preferred) score += 800;
                    if (score > bestScore) {
                        bestScore = score;
                        bestEl = el;
                    }
                }
                if (!bestEl) return null;

                var c = bestEl.cloneNode(true);
                var badNodes = c.querySelectorAll('script, style, ins, iframe, button, form, a, .ad, [class*="ad-"], [id*="ad_"]');
                for (var b = 0; b < badNodes.length; b++) badNodes[b].remove();

                var html = c.innerHTML
                    .replace(/<br\s*\/?>/gi, '\n')
                    .replace(/<\/(p|div|li|h[1-6])>/gi, '\n');
                var tmp = document.createElement('div');
                tmp.innerHTML = html;
                var rawLines = (tmp.innerText || tmp.textContent || '').split(/\n+/);
                var paras = [];
                var totalChars = 0;
                for (var p = 0; p < rawLines.length; p++) {
                    var line = rawLines[p].replace(/\s+/g, ' ').trim();
                    if (line.length < 2) continue;
                    if (isAdText(line)) continue;
                    paras.push(line);
                    totalChars += line.length;
                }
                if (totalChars < 240 || paras.length < 2) return null;
                return { paragraphs: paras };
            }

            // 3. Detect Video / Novel List Page
            function detectMediaList() {
                var links = document.querySelectorAll('a[href]');
                var cards = [];
                var seen = {};
                var hasImages = 0;
                for (var i = 0; i < links.length; i++) {
                    var a = links[i];
                    var href = absUrl(a.getAttribute('href') || '');
                    if (!href || href === location.href || href.indexOf('javascript:') === 0 || href.indexOf('#') === href.length - 1) continue;
                    if (seen[href]) continue;

                    var imgEl = a.querySelector('img');
                    var imgSrc = '';
                    if (imgEl) {
                        imgSrc = imgEl.getAttribute('data-original') || imgEl.getAttribute('data-src') || imgEl.getAttribute('data-lazy-src') || imgEl.getAttribute('src') || '';
                        if (imgSrc && imgSrc.indexOf('data:image/gif') === 0) imgSrc = '';
                        if (imgSrc) imgSrc = absUrl(imgSrc);
                    }
                    var title = textOf(a) || (a.getAttribute('title') || '') || (imgEl ? (imgEl.getAttribute('alt') || '') : '');
                    title = title.replace(/\s+/g, ' ').trim();
                    if (!title || title.length < 2 || title.length > 72) continue;
                    if (isAdText(title)) continue;
                    if (!imgSrc && title.length <= 4 && /^(首页|登录|注册|更多|换一换|APP|下载|广告)$/i.test(title)) continue;

                    var inContent = !!(imgSrc || (a.closest && a.closest('ul, ol, .list, .vodlist, .module-items, .chapterlist, #list, main, .container, .content')));
                    if (!inContent) continue;

                    seen[href] = true;
                    if (imgSrc) hasImages++;
                    cards.push({ title: title, href: href, img: imgSrc });
                    if (cards.length >= 80) break;
                }
                if (cards.length < 6) return null;

                // Extract search form if present
                var searchForm = null;
                var forms = document.querySelectorAll('form');
                for (var f = 0; f < forms.length; f++) {
                    var inp = forms[f].querySelector('input[type="search"], input[type="text"], input:not([type])');
                    if (inp) {
                        searchForm = {
                            action: absUrl(forms[f].getAttribute('action') || location.href),
                            method: (forms[f].getAttribute('method') || 'GET').toUpperCase(),
                            name: inp.getAttribute('name') || 'wd',
                            placeholder: inp.getAttribute('placeholder') || '搜索视频或小说...'
                        };
                        break;
                    }
                }

                // Extract top nav links
                var navs = [];
                var navSeen = {};
                var navEls = document.querySelectorAll('nav a[href], header a[href], .nav a[href], .menu a[href]');
                for (var n = 0; n < navEls.length; n++) {
                    var nh = absUrl(navEls[n].getAttribute('href') || '');
                    var nt = textOf(navEls[n]);
                    if (!nh || !nt || nt.length < 2 || nt.length > 10 || navSeen[nh]) continue;
                    if (isAdText(nt)) continue;
                    navSeen[nh] = true;
                    navs.push({ title: nt, href: nh });
                    if (navs.length >= 10) break;
                }

                return { cards: cards, hasImages: hasImages >= 3, search: searchForm, navs: navs };
            }

            var pageTitle = textOf(document.querySelector('h1')) || document.title || location.hostname;
            var videoPlayer = detectVideoPlayer();
            var novelData = videoPlayer ? null : detectNovelContent();
            var listData = (!videoPlayer && !novelData) ? detectMediaList() : null;

            if (!videoPlayer && !novelData && !listData) {
                return;
            }

            function buildBaseStyles(isTheater) {
                return '' +
                ':root{--bg:#F7F3E9;--card:#FFFFFF;--text:#24211C;--sub:#6E675C;--border:rgba(0,0,0,0.08);--accent:#1F6FEB;--btn:#EFE9DC;}' +
                '@media(prefers-color-scheme:dark){:root{--bg:#121418;--card:#1B1F26;--text:#E6EAF0;--sub:#9AA3B2;--border:rgba(255,255,255,0.1);--accent:#58A6FF;--btn:#252A34;}}' +
                (isTheater ? ':root{--bg:#0E1015;--card:#171B22;--text:#F0F3F8;--sub:#9AA3B2;--border:rgba(255,255,255,0.1);--accent:#58A6FF;--btn:#222834;}' : '') +
                '*{box-sizing:border-box;-webkit-tap-highlight-color:transparent;}' +
                'html,body{margin:0;padding:0;background:var(--bg);color:var(--text);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Noto Sans SC",sans-serif;}' +
                '#jools-clean-root{min-height:100vh;padding-bottom:48px;}' +
                '.jc-bar{position:sticky;top:0;z-index:9999;display:flex;align-items:center;justify-content:space-between;gap:8px;padding:10px 14px;background:var(--card);border-bottom:1px solid var(--border);backdrop-filter:blur(10px);}' +
                '.jc-badge{font-size:12px;font-weight:600;color:var(--accent);white-space:nowrap;}' +
                '.jc-actions{display:flex;align-items:center;gap:8px;}' +
                '.jc-btn{border:1px solid var(--border);background:var(--btn);color:var(--text);border-radius:999px;padding:5px 11px;font-size:12px;cursor:pointer;text-decoration:none;white-space:nowrap;}' +
                '.jc-wrap{max-width:760px;margin:0 auto;padding:16px 16px 24px;}' +
                '.jc-title{font-size:21px;font-weight:700;line-height:1.35;margin:6px 0 14px;}' +
                '.jc-player{width:100%;aspect-ratio:16/9;background:#000;border-radius:12px;overflow:hidden;border:1px solid var(--border);}' +
                '.jc-player video,.jc-player iframe{width:100%;height:100%;border:0;display:block;}' +
                '.jc-ep-grid{display:flex;flex-wrap:wrap;gap:8px;margin-top:14px;}' +
                '.jc-ep{padding:7px 12px;border-radius:8px;background:var(--card);border:1px solid var(--border);color:var(--text);text-decoration:none;font-size:13px;}' +
                '.jc-nav-row{display:flex;gap:10px;margin:18px 0;}' +
                '.jc-nav-btn{flex:1;text-align:center;padding:11px 10px;border-radius:10px;background:var(--card);border:1px solid var(--border);color:var(--text);text-decoration:none;font-size:14px;font-weight:500;}' +
                '.jc-para{font-size:var(--jc-fs,18px);line-height:1.85;margin:0 0 1.05em;text-align:justify;word-break:break-word;}' +
                '.jc-search{display:flex;gap:8px;margin-bottom:12px;}' +
                '.jc-search input{flex:1;padding:9px 12px;border-radius:10px;border:1px solid var(--border);background:var(--card);color:var(--text);font-size:14px;outline:none;}' +
                '.jc-search button{padding:9px 16px;border-radius:10px;border:0;background:var(--accent);color:#fff;font-size:14px;font-weight:600;cursor:pointer;}' +
                '.jc-chips{display:flex;gap:8px;overflow-x:auto;padding-bottom:8px;margin-bottom:10px;}' +
                '.jc-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px;}' +
                '.jc-card{display:flex;flex-direction:column;background:var(--card);border:1px solid var(--border);border-radius:12px;overflow:hidden;text-decoration:none;color:var(--text);}' +
                '.jc-card img{width:100%;aspect-ratio:3/4;object-fit:cover;background:#222;}' +
                '.jc-card-t{padding:8px 10px;font-size:13px;line-height:1.35;font-weight:500;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;}' +
                '.jc-list{display:flex;flex-direction:column;gap:8px;}' +
                '.jc-list-item{display:block;padding:11px 14px;background:var(--card);border:1px solid var(--border);border-radius:10px;color:var(--text);text-decoration:none;font-size:14px;}';
            }

            var rootHtml = '';
            var isTheater = false;

            if (videoPlayer) {
                isTheater = true;
                var playerHtml = videoPlayer.type === 'video'
                    ? '<video controls playsinline webkit-playsinline preload="metadata" src="' + escHtml(videoPlayer.src) + '"' + (videoPlayer.poster ? ' poster="' + escHtml(videoPlayer.poster) + '"' : '') + '></video>'
                    : '<iframe allowfullscreen allow="autoplay; fullscreen; encrypted-media" src="' + escHtml(videoPlayer.src) + '"></iframe>';

                // Collect episode links
                var eps = [];
                var epSeen = {};
                var aAll = document.querySelectorAll('a[href]');
                for (var e = 0; e < aAll.length; e++) {
                    var ea = aAll[e];
                    var eh = absUrl(ea.getAttribute('href') || '');
                    var et = textOf(ea);
                    if (!eh || !et || epSeen[eh]) continue;
                    var inEpBox = !!(ea.closest && ea.closest('[class*="play"],[id*="play"],[class*="episode"],[class*="anthology"],[class*="num-tab"],.playlist,ul'));
                    if (et.length <= 16 && (/^(第?\d+[集话期]?|HD|BD|抢先|全集|线路\d*|超清|高清|标清)$/i.test(et) || (inEpBox && /\d/.test(et)))) {
                        epSeen[eh] = true;
                        eps.push({ t: et, h: eh });
                        if (eps.length >= 120) break;
                    }
                }
                var prevEp = findNavLink(['上一集', '上集']);
                var nextEp = findNavLink(['下一集', '下集']);

                rootHtml = '<div class="jc-bar"><span class="jc-badge">清爽模式 · 视频影院</span><div class="jc-actions"><button class="jc-btn" id="jc-restore">恢复原网页</button></div></div>' +
                    '<div class="jc-wrap">' +
                    '<div class="jc-player">' + playerHtml + '</div>' +
                    '<div class="jc-title">' + escHtml(pageTitle) + '</div>' +
                    ((prevEp || nextEp) ? '<div class="jc-nav-row">' +
                        (prevEp ? '<a class="jc-nav-btn" href="' + escHtml(prevEp.href) + '">' + escHtml(prevEp.text) + '</a>' : '') +
                        (nextEp ? '<a class="jc-nav-btn" href="' + escHtml(nextEp.href) + '">' + escHtml(nextEp.text) + '</a>' : '') +
                        '</div>' : '') +
                    (eps.length ? '<div class="jc-ep-grid">' + eps.map(function(x) { return '<a class="jc-ep" href="' + escHtml(x.h) + '">' + escHtml(x.t) + '</a>'; }).join('') + '</div>' : '') +
                    '</div>';
            } else if (novelData) {
                var prevCh = findNavLink(['上一章', '上一页', '上章']);
                var tocCh = findNavLink(['目录', '章节列表', '返回目录', '章节目录']);
                var nextCh = findNavLink(['下一章', '下一页', '下章']);
                var navHtml = (prevCh || tocCh || nextCh)
                    ? '<div class="jc-nav-row">' +
                      (prevCh ? '<a class="jc-nav-btn" href="' + escHtml(prevCh.href) + '">' + escHtml(prevCh.text) + '</a>' : '') +
                      (tocCh ? '<a class="jc-nav-btn" href="' + escHtml(tocCh.href) + '">' + escHtml(tocCh.text) + '</a>' : '') +
                      (nextCh ? '<a class="jc-nav-btn" href="' + escHtml(nextCh.href) + '">' + escHtml(nextCh.text) + '</a>' : '') +
                      '</div>'
                    : '';

                rootHtml = '<div class="jc-bar"><span class="jc-badge">清爽模式 · 小说阅读</span><div class="jc-actions"><button class="jc-btn" id="jc-fs-dec">A-</button><button class="jc-btn" id="jc-fs-inc">A+</button><button class="jc-btn" id="jc-restore">恢复原网页</button></div></div>' +
                    '<div class="jc-wrap">' +
                    '<div class="jc-title">' + escHtml(pageTitle) + '</div>' +
                    navHtml +
                    novelData.paragraphs.map(function(p) { return '<p class="jc-para">' + escHtml(p) + '</p>'; }).join('') +
                    navHtml +
                    '</div>';
            } else if (listData) {
                var searchHtml = listData.search
                    ? '<form class="jc-search" action="' + escHtml(listData.search.action) + '" method="' + escHtml(listData.search.method) + '"><input type="search" name="' + escHtml(listData.search.name) + '" placeholder="' + escHtml(listData.search.placeholder) + '"><button type="submit">搜索</button></form>'
                    : '';
                var navChipsHtml = listData.navs.length
                    ? '<div class="jc-chips">' + listData.navs.map(function(n) { return '<a class="jc-btn" href="' + escHtml(n.href) + '">' + escHtml(n.title) + '</a>'; }).join('') + '</div>'
                    : '';
                var bodyHtml = listData.hasImages
                    ? '<div class="jc-grid">' + listData.cards.map(function(c) {
                        return '<a class="jc-card" href="' + escHtml(c.href) + '">' +
                            (c.img ? '<img loading="lazy" src="' + escHtml(c.img) + '" alt="">' : '') +
                            '<div class="jc-card-t">' + escHtml(c.title) + '</div></a>';
                    }).join('') + '</div>'
                    : '<div class="jc-list">' + listData.cards.map(function(c) {
                        return '<a class="jc-list-item" href="' + escHtml(c.href) + '">' + escHtml(c.title) + '</a>';
                    }).join('') + '</div>';

                var prevP = findNavLink(['上一页', '上页']);
                var nextP = findNavLink(['下一页', '下页']);
                var pagerHtml = (prevP || nextP)
                    ? '<div class="jc-nav-row">' +
                      (prevP ? '<a class="jc-nav-btn" href="' + escHtml(prevP.href) + '">' + escHtml(prevP.text) + '</a>' : '') +
                      (nextP ? '<a class="jc-nav-btn" href="' + escHtml(nextP.href) + '">' + escHtml(nextP.text) + '</a>' : '') +
                      '</div>'
                    : '';

                rootHtml = '<div class="jc-bar"><span class="jc-badge">清爽模式 · 资源列表</span><div class="jc-actions"><button class="jc-btn" id="jc-restore">恢复原网页</button></div></div>' +
                    '<div class="jc-wrap">' +
                    '<div class="jc-title">' + escHtml(pageTitle) + '</div>' +
                    searchHtml + navChipsHtml + bodyHtml + pagerHtml +
                    '</div>';
            }

            // Replace document body cleanly while keeping head title/viewport
            var metaVp = document.querySelector('meta[name="viewport"]');
            if (!metaVp && document.head) {
                metaVp = document.createElement('meta');
                metaVp.name = 'viewport';
                metaVp.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0';
                document.head.appendChild(metaVp);
            }
            var oldStyles = document.querySelectorAll('style, link[rel="stylesheet"]');
            for (var s = 0; s < oldStyles.length; s++) {
                try { oldStyles[s].remove(); } catch (e) {}
            }
            var st = document.createElement('style');
            st.id = 'jools-clean-style';
            st.textContent = buildBaseStyles(isTheater);
            (document.head || document.documentElement).appendChild(st);

            document.body.innerHTML = '<div id="jools-clean-root">' + rootHtml + '</div>';

            try {
                var savedFs = parseInt(localStorage.getItem('__jools_clean_fs') || '18', 10) || 18;
                document.documentElement.style.setProperty('--jc-fs', savedFs + 'px');
                var inc = document.getElementById('jc-fs-inc');
                var dec = document.getElementById('jc-fs-dec');
                if (inc) inc.onclick = function() {
                    savedFs = Math.min(28, savedFs + 2);
                    localStorage.setItem('__jools_clean_fs', String(savedFs));
                    document.documentElement.style.setProperty('--jc-fs', savedFs + 'px');
                };
                if (dec) dec.onclick = function() {
                    savedFs = Math.max(14, savedFs - 2);
                    localStorage.setItem('__jools_clean_fs', String(savedFs));
                    document.documentElement.style.setProperty('--jc-fs', savedFs + 'px');
                };
            } catch (e) {}

            var restoreBtn = document.getElementById('jc-restore');
            if (restoreBtn) {
                restoreBtn.onclick = function() {
                    try { sessionStorage.setItem('__jools_bypass_clean_url', location.href); } catch (e) {}
                    location.reload();
                };
            }
        })();
    """.trimIndent()
}
