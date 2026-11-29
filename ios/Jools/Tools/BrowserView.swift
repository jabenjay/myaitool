import SwiftUI
import UIKit
import UniformTypeIdentifiers
import WebKit

private let blankTabURL = "about:blank"

private let cleanModeGuardJS = #"""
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
    
"""#

private let cleanModeLayoutJS = #"""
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
    
"""#

struct BrowserTabModel: Identifiable, Equatable {
    let id: String
    var title: String
    var url: String
}

struct HistoryModel: Identifiable, Codable, Equatable {
    var id: String = UUID().uuidString
    var title: String
    var url: String
    var visitedAt: TimeInterval
}


struct BrowserLongPressTarget: Identifiable {
    let id = UUID().uuidString
    let linkUrl: String
    let imageUrl: String
    let text: String
    let adSelector: String
    let host: String
}

enum JoolsAdBlockSelectorStore {
    private static let key = "jools_blocked_selectors"

    static func all() -> [String: [String]] {
        (UserDefaults.standard.dictionary(forKey: key) as? [String: [String]]) ?? [:]
    }

    static func selectors(for host: String) -> [String] {
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !h.isEmpty else { return [] }
        let dict = all()
        let bare = h.hasPrefix("www.") ? String(h.dropFirst(4)) : h
        let withWww = "www.\(bare)"
        var merged: [String] = []
        for k in [h, bare, withWww] {
            for s in (dict[k] ?? []) where !merged.contains(s) {
                merged.append(s)
            }
        }
        return merged
    }

    static func add(host: String, selector: String) {
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let s = selector.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !h.isEmpty, !s.isEmpty else { return }
        var dict = all()
        var list = dict[h] ?? []
        if !list.contains(s) {
            list.insert(s, at: 0)
            if list.count > 80 { list = Array(list.prefix(80)) }
            dict[h] = list
            UserDefaults.standard.set(dict, forKey: key)
        }
    }

    static func remove(host: String, selector: String) {
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !h.isEmpty else { return }
        var dict = all()
        let updated = (dict[h] ?? []).filter { $0 != selector }
        if updated.isEmpty {
            dict.removeValue(forKey: h)
        } else {
            dict[h] = updated
        }
        UserDefaults.standard.set(dict, forKey: key)
    }

    static func clearAll() {
        UserDefaults.standard.removeObject(forKey: key)
    }

    static func allRecords() -> [(host: String, selector: String)] {
        let dict = all()
        var list: [(host: String, selector: String)] = []
        for h in dict.keys.sorted() {
            for sel in (dict[h] ?? []) {
                list.append((h, sel))
            }
        }
        return list
    }

    static func restoreScript(for host: String, selector: String) -> String? {
        guard let selData = try? JSONEncoder().encode(selector),
              let selJson = String(data: selData, encoding: .utf8) else { return nil }
        let remaining = selectors(for: host)
        let remData = (try? JSONEncoder().encode(remaining)) ?? Data("[]".utf8)
        let remJson = String(data: remData, encoding: .utf8) ?? "[]"
        return #"""
        (function(){
          try {
            document.querySelectorAll(__SEL_JSON__).forEach(function(e){
              e.style.removeProperty('display');
              e.style.removeProperty('visibility');
              e.style.removeProperty('height');
              e.style.removeProperty('max-height');
              e.style.removeProperty('overflow');
              e.style.removeProperty('pointer-events');
            });
            var list = __REM_JSON__;
            window.__joolsBlockedSelectors = list;
            var styleEl = document.getElementById('jools-user-blocked-style');
            if (list.length === 0) {
              if (styleEl) styleEl.textContent = '';
            } else {
              if (!styleEl) {
                styleEl = document.createElement('style');
                styleEl.id = 'jools-user-blocked-style';
                (document.head || document.documentElement).appendChild(styleEl);
              }
              var cssParts = [];
              for (var i = 0; i < list.length; i++) {
                cssParts.push(list[i] + ' { display:none!important;visibility:hidden!important;height:0!important;max-height:0!important;overflow:hidden!important;pointer-events:none!important; }');
              }
              styleEl.textContent = cssParts.join('\n');
            }
          } catch(e) {}
        })();
        """#
            .replacingOccurrences(of: "__SEL_JSON__", with: selJson)
            .replacingOccurrences(of: "__REM_JSON__", with: remJson)
    }

    static func applyScript(for host: String) -> String? {
        let sels = selectors(for: host)
        guard !sels.isEmpty else { return nil }
        guard let data = try? JSONEncoder().encode(sels),
              let jsonStr = String(data: data, encoding: .utf8) else { return nil }
        return #"""
        (function(){
          try {
            var sels = __JSON_STR__;
            window.__joolsBlockedSelectors = sels;
            var applyAll = function() {
              try {
                var list = window.__joolsBlockedSelectors || [];
                var styleEl = document.getElementById('jools-user-blocked-style');
                if (!styleEl) {
                  styleEl = document.createElement('style');
                  styleEl.id = 'jools-user-blocked-style';
                  (document.head || document.documentElement).appendChild(styleEl);
                }
                var cssParts = [];
                for (var i = 0; i < list.length; i++) {
                  var sel = list[i];
                  try {
                    var nodes = document.querySelectorAll(sel);
                    for (var j = 0; j < nodes.length; j++) {
                      var n = nodes[j];
                      n.style.setProperty('display', 'none', 'important');
                      n.style.setProperty('visibility', 'hidden', 'important');
                      n.style.setProperty('height', '0', 'important');
                      n.style.setProperty('max-height', '0', 'important');
                      n.style.setProperty('overflow', 'hidden', 'important');
                      n.style.setProperty('pointer-events', 'none', 'important');
                    }
                    cssParts.push(sel + ' { display:none!important;visibility:hidden!important;height:0!important;max-height:0!important;overflow:hidden!important;pointer-events:none!important; }');
                  } catch(err) {}
                }
                styleEl.textContent = cssParts.join('\n');
              } catch(e) {}
            };
            applyAll();
            if (!window.__joolsBlockedObserver && window.MutationObserver && document.documentElement) {
              var scheduled = false;
              var obs = new MutationObserver(function() {
                if (scheduled) return;
                scheduled = true;
                setTimeout(function() {
                  scheduled = false;
                  applyAll();
                }, 120);
              });
              obs.observe(document.documentElement, { childList: true, subtree: true });
              window.__joolsBlockedObserver = obs;
            }
            setTimeout(applyAll, 350);
            setTimeout(applyAll, 1200);
            setTimeout(applyAll, 2500);
          } catch(e) {}
        })();
        """#.replacingOccurrences(of: "__JSON_STR__", with: jsonStr)
    }
}

final class BrowserWebCoordinator: NSObject, WKNavigationDelegate, WKUIDelegate, WKScriptMessageHandler, UIGestureRecognizerDelegate {
    let tabId: String
    let onStateChange: (String, String?, String?, Bool, Bool, Bool) -> Void
    let onProgressChange: (String, Double) -> Void
    let onVideoDetected: (String, String, VideoAnchorRect?, Double, Int, Int) -> Void
    let onDownloadRequested: (String, String?, String) -> Void
    let onLongPressElement: (BrowserLongPressTarget) -> Void
    var progressObservation: NSKeyValueObservation?

    init(
        tabId: String,
        onStateChange: @escaping (String, String?, String?, Bool, Bool, Bool) -> Void,
        onProgressChange: @escaping (String, Double) -> Void,
        onVideoDetected: @escaping (String, String, VideoAnchorRect?, Double, Int, Int) -> Void,
        onDownloadRequested: @escaping (String, String?, String) -> Void,
        onLongPressElement: @escaping (BrowserLongPressTarget) -> Void
    ) {
        self.tabId = tabId
        self.onStateChange = onStateChange
        self.onProgressChange = onProgressChange
        self.onVideoDetected = onVideoDetected
        self.onDownloadRequested = onDownloadRequested
        self.onLongPressElement = onLongPressElement
    }

    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool {
        true
    }

    @objc func handleWebViewLongPress(_ gesture: UILongPressGestureRecognizer) {
        guard gesture.state == .began, let wv = gesture.view as? WKWebView else { return }
        let pt = gesture.location(in: wv)
        let xr = max(0, min(1, pt.x / max(1, wv.bounds.width)))
        let yr = max(0, min(1, pt.y / max(1, wv.bounds.height)))
        let js = #"""
        (function() {
          try {
            var x = __XR__ * (window.innerWidth || 1);
            var y = __YR__ * (window.innerHeight || 1);
            var el = document.elementFromPoint(x, y);
            if (!el) return '';
            var linkUrl = '';
            var imageUrl = '';
            var text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 120);
            var cur = el;
            for (var i = 0; i < 6 && cur; i++) {
              if (!linkUrl && cur.tagName === 'A') {
                var h = cur.getAttribute('href') || '';
                if (h && h !== '#' && h.indexOf('javascript:') !== 0) {
                  try { linkUrl = new URL(h, location.href).href; } catch(e) { linkUrl = h; }
                }
              }
              if (!imageUrl && cur.tagName === 'IMG') {
                var s = cur.currentSrc || cur.getAttribute('src') || cur.getAttribute('data-src') || '';
                if (s) {
                  try { imageUrl = new URL(s, location.href).href; } catch(e) { imageUrl = s; }
                }
              }
              if (!imageUrl && cur.style && cur.style.backgroundImage) {
                var m = cur.style.backgroundImage.match(/url\(["']?([^"')]+)["']?\)/i);
                if (m && m[1]) {
                  try { imageUrl = new URL(m[1], location.href).href; } catch(e) { imageUrl = m[1]; }
                }
              }
              cur = cur.parentElement;
            }
            if (!imageUrl && el.querySelector) {
              var innerImg = el.querySelector('img');
              if (innerImg) {
                var isrc = innerImg.currentSrc || innerImg.getAttribute('src') || innerImg.getAttribute('data-src') || '';
                if (isrc) {
                  try { imageUrl = new URL(isrc, location.href).href; } catch(e) { imageUrl = isrc; }
                }
              }
            }
            var adEl = el;
            var p = el;
            var vw = window.innerWidth || 360;
            var vh = window.innerHeight || 640;
            for (var k = 0; k < 5 && p && p.tagName !== 'BODY' && p.tagName !== 'HTML' && p.tagName !== 'MAIN'; k++) {
              var idCls = ((p.id || '') + ' ' + (typeof p.className === 'string' ? p.className : '')).toLowerCase();
              var rect = p.getBoundingClientRect ? p.getBoundingClientRect() : { width: 0, height: 0 };
              var reasonableSize = rect.width < vw * 0.98 || rect.height < vh * 0.65;
              if (reasonableSize && (p.tagName === 'INS' || p.tagName === 'IFRAME' || /(^|[-_ ])(ad|ads|advert|banner|popup|float|gg|tuiguang|guanggao|sponsor)([-_ ]|$)/.test(idCls))) {
                adEl = p;
                break;
              }
              if (p.tagName === 'A' && reasonableSize) {
                adEl = p;
              }
              p = p.parentElement;
            }
            function isStableId(id) {
              if (!id || !/^[A-Za-z_][A-Za-z0-9_-]*$/.test(id)) return false;
              if (/\d{4,}/.test(id) || /[0-9a-f]{8,}/i.test(id)) return false;
              return true;
            }
            function attrSelector(tag, attr, val) {
              if (!val) return '';
              var qIdx = val.indexOf('?');
              var clean = (qIdx > 0 ? val.slice(0, qIdx) : val).replace(/[\r\n]/g, '');
              if (!clean || clean.length >= 180) return '';
              var esc = clean.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
              return tag + '[' + attr + (qIdx > 0 ? '^="' : '="') + esc + '"]';
            }
            function buildSelector(node) {
              if (!node || node.tagName === 'BODY' || node.tagName === 'HTML') return '';
              if (isStableId(node.id)) {
                return '#' + node.id;
              }
              if (node.tagName === 'IMG') {
                var rawSrc = node.getAttribute('src') || node.getAttribute('data-src') || '';
                if (rawSrc && rawSrc.indexOf('data:') !== 0) {
                  var s1 = attrSelector('img', 'src', rawSrc);
                  if (s1) return s1;
                }
              }
              if (node.tagName === 'IFRAME') {
                var fSrc = node.getAttribute('src') || '';
                var s2 = attrSelector('iframe', 'src', fSrc);
                if (s2) return s2;
              }
              if (node.tagName === 'A') {
                var aHref = node.getAttribute('href') || '';
                if (aHref && aHref !== '#' && aHref.indexOf('javascript:') !== 0) {
                  var s3 = attrSelector('a', 'href', aHref);
                  if (s3) return s3;
                }
              }
              var parts = [];
              var n = node;
              for (var depth = 0; depth < 6 && n && n.nodeType === 1 && n.tagName !== 'HTML'; depth++) {
                var seg = n.tagName.toLowerCase();
                if (isStableId(n.id)) {
                  parts.unshift('#' + n.id);
                  break;
                }
                var sib = n.previousElementSibling;
                var idx = 1;
                while (sib) {
                  if (sib.tagName === n.tagName) idx++;
                  sib = sib.previousElementSibling;
                }
                if (n.tagName !== 'BODY') {
                  seg += ':nth-of-type(' + idx + ')';
                }
                parts.unshift(seg);
                n = n.parentElement;
              }
              return parts.join(' > ');
            }
            return JSON.stringify({
              linkUrl: linkUrl,
              imageUrl: imageUrl,
              text: text,
              adSelector: buildSelector(adEl),
              host: location.hostname || ''
            });
          } catch (e) {
            return '';
          }
        })();
        """#
            .replacingOccurrences(of: "__XR__", with: "\(xr)")
            .replacingOccurrences(of: "__YR__", with: "\(yr)")
        wv.evaluateJavaScript(js) { [weak self] res, _ in
            guard let self,
                  let jsonStr = res as? String,
                  !jsonStr.isEmpty,
                  let data = jsonStr.data(using: .utf8),
                  let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return }
            let linkUrl = (obj["linkUrl"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let imageUrl = (obj["imageUrl"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let text = (obj["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let adSelector = (obj["adSelector"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let host = ((obj["host"] as? String) ?? wv.url?.host ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if linkUrl.isEmpty && imageUrl.isEmpty && text.isEmpty && adSelector.isEmpty { return }
            let target = BrowserLongPressTarget(
                linkUrl: linkUrl,
                imageUrl: imageUrl,
                text: text,
                adSelector: adSelector,
                host: host
            )
            DispatchQueue.main.async {
                self.onLongPressElement(target)
            }
        }
    }

    deinit {
        progressObservation?.invalidate()
    }

    func observeProgress(of webView: WKWebView) {
        progressObservation?.invalidate()
        progressObservation = webView.observe(\.estimatedProgress, options: [.new]) { [weak self] wv, _ in
            guard let self else { return }
            let val = wv.estimatedProgress
            DispatchQueue.main.async {
                self.onProgressChange(self.tabId, val)
            }
        }
    }

    func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
        onStateChange(tabId, webView.url?.absoluteString, webView.title, true, webView.canGoBack, webView.canGoForward)
    }

    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation!) {
        if let host = webView.url?.host,
           let blockedJs = JoolsAdBlockSelectorStore.applyScript(for: host) {
            webView.evaluateJavaScript(blockedJs, completionHandler: nil)
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        onStateChange(tabId, webView.url?.absoluteString, webView.title, false, webView.canGoBack, webView.canGoForward)
        if let host = webView.url?.host,
           let blockedJs = JoolsAdBlockSelectorStore.applyScript(for: host) {
            webView.evaluateJavaScript(blockedJs, completionHandler: nil)
        }
        if UserDefaults.standard.bool(forKey: "clean_mode_enabled") {
            webView.evaluateJavaScript(cleanModeGuardJS, completionHandler: nil)
            webView.evaluateJavaScript(cleanModeLayoutJS, completionHandler: nil)
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.1) {
                if UserDefaults.standard.bool(forKey: "clean_mode_enabled") {
                    webView.evaluateJavaScript(cleanModeLayoutJS, completionHandler: nil)
                }
            }
        }
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        onStateChange(tabId, webView.url?.absoluteString, webView.title, false, webView.canGoBack, webView.canGoForward)
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        onStateChange(tabId, webView.url?.absoluteString, webView.title, false, webView.canGoBack, webView.canGoForward)
    }

    func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationAction: WKNavigationAction,
        decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
    ) {
        if let url = navigationAction.request.url {
            if UserDefaults.standard.bool(forKey: "clean_mode_enabled") {
                let scheme = url.scheme?.lowercased() ?? ""
                if scheme != "http" && scheme != "https" && url.absoluteString != blankTabURL {
                    decisionHandler(.cancel)
                    return
                }
                let host = url.host?.lowercased() ?? ""
                let adHosts = ["doubleclick.net", "googlesyndication.com", "adsystem.com", "popads.net", "exoclick.com", "juicyads.com", "trafficjunky.net", "adservice.google.com"]
                if adHosts.contains(where: { host.contains($0) }) {
                    decisionHandler(.cancel)
                    return
                }
            }
            let ext = url.pathExtension.lowercased()
            let downloadExts = Set(["ipa", "zip", "rar", "7z", "p12", "mobileprovision", "apk", "dmg", "mp4", "m4a", "mp3", "pdf"])
            if (ext == "ipa") || (downloadExts.contains(ext) && navigationAction.navigationType == .linkActivated) {
                DispatchQueue.main.async {
                    self.onDownloadRequested(url.absoluteString, url.lastPathComponent, "")
                }
                decisionHandler(.cancel)
                return
            }
        }
        decisionHandler(.allow)
    }

    func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationResponse: WKNavigationResponse,
        decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void
    ) {
        let resp = navigationResponse.response
        let mime = resp.mimeType ?? ""
        let disp = (resp as? HTTPURLResponse)?.allHeaderFields["Content-Disposition"] as? String ?? ""
        let isAttachment = disp.lowercased().contains("attachment")
        let ext = resp.url?.pathExtension.lowercased() ?? ""
        if !navigationResponse.canShowMIMEType || isAttachment || ext == "ipa" {
            if let urlStr = resp.url?.absoluteString {
                let suggested = resp.suggestedFilename
                DispatchQueue.main.async {
                    self.onDownloadRequested(urlStr, suggested, mime)
                }
            }
            decisionHandler(.cancel)
            return
        }
        decisionHandler(.allow)
    }

    func webView(
        _ webView: WKWebView,
        createWebViewWith configuration: WKWebViewConfiguration,
        for navigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures
    ) -> WKWebView? {
        if UserDefaults.standard.bool(forKey: "clean_mode_enabled") {
            return nil
        }
        if navigationAction.targetFrame == nil {
            webView.load(navigationAction.request)
        }
        return nil
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptAlertPanelWithMessage message: String,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping () -> Void
    ) {
        completionHandler()
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptConfirmPanelWithMessage message: String,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping (Bool) -> Void
    ) {
        completionHandler(false)
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptTextInputPanelWithPrompt prompt: String,
        defaultText: String?,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping (String?) -> Void
    ) {
        completionHandler(nil)
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        if message.name == "joolsVideo",
           let dict = message.body as? [String: Any],
           let src = dict["src"] as? String,
           src.hasPrefix("http") {
            let title = (dict["title"] as? String) ?? ""
            let dur = (dict["duration"] as? Double) ?? 0
            let w = (dict["width"] as? Int) ?? 0
            let h = (dict["height"] as? Int) ?? 0
            let inVp = (dict["inVp"] as? Bool) ?? false
            let cx = CGFloat((dict["cx"] as? Double) ?? 0.5)
            let cy = CGFloat((dict["cy"] as? Double) ?? 0.36)
            let anchor = VideoAnchorRect(inViewport: inVp, centerXRatio: cx, centerYRatio: cy)
            DispatchQueue.main.async {
                self.onVideoDetected(src, title, anchor, dur, w, h)
            }
        }
    }
}

struct MultiTabWebViewHost: UIViewRepresentable {
    let tabs: [BrowserTabModel]
    let activeTabId: String
    let webViews: [String: WKWebView]
    let makeWebView: (String, String) -> WKWebView

    func makeUIView(context: Context) -> UIView {
        let container = UIView()
        container.backgroundColor = .systemBackground
        return container
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        guard let cur = tabs.first(where: { $0.id == activeTabId }) else { return }
        let target = makeWebView(cur.id, cur.url)
        if target.superview !== uiView {
            target.frame = uiView.bounds
            target.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            uiView.addSubview(target)
        }
        for sub in uiView.subviews {
            sub.isHidden = (sub !== target)
        }
    }
}


private struct PendingBrowserDownload: Identifiable {
    let id = UUID().uuidString
    let urlStr: String
    let fileName: String
    let mimeType: String
    var refererUrl: String? = nil
}

private struct DetectedPageVideo: Identifiable, Equatable {
    var id: String { url }
    let url: String
    var title: String
    var durationSec: Double
    var width: Int
    var height: Int
    var anchor: VideoAnchorRect?
}

private func formatIosVideoDuration(_ sec: Double) -> String {
    guard sec.isFinite && sec > 0 else { return "未知时长" }
    let total = Int(sec)
    let h = total / 3600
    let m = (total % 3600) / 60
    let s = total % 60
    return h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%02d:%02d", m, s)
}

struct BrowserView: View {
    @ObservedObject var prefs: AppPreferences
    @ObservedObject private var bookmarkManager = BookmarkManager.shared
    @ObservedObject private var proxyManager = ProxyManager.shared
    @ObservedObject private var downloadManager = BrowserDownloadManager.shared
    let initialUrl: String
    @Environment(\.dismiss) private var dismiss

    @State private var tabs: [BrowserTabModel] = []
    @State private var activeTabId: String = ""
    @State private var webViewMap: [String: WKWebView] = [:]
    @State private var coordinators: [String: BrowserWebCoordinator] = [:]

    @State private var urlInput: String = ""
    @State private var isEditingAddress = false
    @FocusState private var addressFocused: Bool

    @State private var canGoBack = false
    @State private var canGoForward = false
    @State private var isLoading = false
    @State private var estimatedProgress: Double = 0

    @State private var showTabsSheet = false
    @State private var showMenuSheet = false
    @State private var showLibrarySheet = false
    @State private var showDownloadsSheet = false
    @State private var pendingDownloadPrompt: PendingBrowserDownload?
    @State private var showNewDownloadAlert = false
    @State private var newDownloadUrlInput = ""
    @State private var shareDownloadURL: URL?
    @State private var librarySegment: Int = 0
    @State private var librarySearch: String = ""

    @State private var editingBookmark: BookmarkItem?
    @State private var showAddBookmark = false
    @State private var bookmarkNameInput = ""
    @State private var bookmarkUrlInput = ""

    @State private var history: [HistoryModel] = []
    @State private var adBlockEnabled: Bool = UserDefaults.standard.object(forKey: "adblock_enabled") == nil
        ? true
        : UserDefaults.standard.bool(forKey: "adblock_enabled")
    @State private var cleanModeEnabled: Bool = UserDefaults.standard.bool(forKey: "clean_mode_enabled")
    @State private var showBlockedAdsSheet = false
    @State private var showDevToolsSheet = false
    @State private var extractedCookiesText: String? = nil
    @State private var blockedRecordsVersion = 0
    @State private var undoBlockedBanner: (host: String, selector: String)? = nil
    @State private var undoDismissTask: Task<Void, Never>? = nil

    @State private var activeVideoUrl: String?
    @State private var activeVideoTitle: String = ""
    @State private var detectedVideoUrl: String?
    @State private var detectedVideoTitle: String = ""
    @State private var detectedVideoAnchor: VideoAnchorRect? = nil
    @State private var detectedVideos: [DetectedPageVideo] = []
    @State private var showVideoPickerSheet = false
    @State private var floatingBtnOffset: CGSize = .zero
    @State private var floatingBtnDragStart: CGSize = .zero
    @State private var undoBannerDragX: CGFloat = 0
    @State private var webViewFrame: CGRect = .zero
    @State private var longPressTarget: BrowserLongPressTarget? = nil
    @State private var toastMsg: String?

    private let lastUrlKey = "last_visited_url"
    private let historyKey = "browser_history_json"

    var body: some View {
        let activeTab = tabs.first { $0.id == activeTabId }
        let currentUrl = activeTab?.url ?? blankTabURL
        let isBlank = currentUrl == blankTabURL

        ZStack {
            VStack(spacing: 0) {
                // Safari 顶部极简导航条 + 进度条
                topMinimalBar(activeTab: activeTab, isBlank: isBlank)

                // 主内容区：WebView 或 Safari 起始页
                ZStack(alignment: .bottom) {
                    MultiTabWebViewHost(
                        tabs: tabs,
                        activeTabId: activeTabId,
                        webViews: webViewMap,
                        makeWebView: { tid, start in getOrCreateWebView(tabId: tid, startUrl: start) }
                    )
                    .background(
                        GeometryReader { geo in
                            Color.clear
                                .onAppear { webViewFrame = geo.frame(in: .named("browserRoot")) }
                                .onChange(of: geo.size) { _, _ in webViewFrame = geo.frame(in: .named("browserRoot")) }
                        }
                    )

                    if isBlank {
                        safariStartPage
                    }

                    // 地址输入实时联想浮层
                    if isEditingAddress && !urlInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        suggestionsOverlay
                    }

                    if let banner = undoBlockedBanner {
                        HStack(spacing: 12) {
                            Image(systemName: "hand.raised.slash.fill")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundColor(.white)
                            Text("已屏蔽该则广告")
                                .font(.system(size: 13, weight: .medium))
                                .foregroundColor(.white)
                                .lineLimit(1)
                            Spacer(minLength: 4)
                            Button("撤销") {
                                undoDismissTask?.cancel()
                                let bHost = banner.host
                                let bSel = banner.selector
                                undoBlockedBanner = nil
                                if !bHost.isEmpty {
                                    JoolsAdBlockSelectorStore.remove(host: bHost, selector: bSel)
                                    blockedRecordsVersion += 1
                                }
                                if let restoreJs = JoolsAdBlockSelectorStore.restoreScript(for: bHost, selector: bSel) {
                                    webViewMap[activeTabId]?.evaluateJavaScript(restoreJs, completionHandler: nil)
                                }
                                toastMsg = "已撤销屏蔽"
                            }
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(.yellow)
                            .lineLimit(1)
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(Color.black.opacity(0.84))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                        .shadow(color: .black.opacity(0.22), radius: 8, y: 3)
                        .padding(.horizontal, 10)
                        .padding(.bottom, 12)
                        .offset(x: undoBannerDragX)
                        .opacity(max(0.25, 1.0 - abs(undoBannerDragX) / 220.0))
                        .gesture(
                            DragGesture()
                                .onChanged { value in
                                    undoBannerDragX = value.translation.width
                                }
                                .onEnded { value in
                                    if abs(value.translation.width) > 80 {
                                        undoDismissTask?.cancel()
                                        undoBlockedBanner = nil
                                    }
                                    undoBannerDragX = 0
                                }
                        )
                        .transition(.opacity)
                    }

                    if (detectedVideoUrl != nil || !detectedVideos.isEmpty) && !isBlank {
                        VStack {
                            Spacer()
                            HStack {
                                Spacer()
                                ZStack(alignment: .topTrailing) {
                                    Button {
                                        if detectedVideos.count > 1 {
                                            showVideoPickerSheet = true
                                        } else if let target = detectedVideos.first {
                                            activeVideoTitle = target.title.isEmpty ? detectedVideoTitle : target.title
                                            detectedVideoAnchor = target.anchor
                                            activeVideoUrl = target.url
                                        } else if let dUrl = detectedVideoUrl {
                                            activeVideoTitle = detectedVideoTitle
                                            activeVideoUrl = dUrl
                                        }
                                    } label: {
                                        Image(systemName: "play.circle.fill")
                                            .font(.system(size: 24))
                                            .foregroundColor(.white)
                                            .frame(width: 46, height: 46)
                                            .background(Color.accentColor)
                                            .clipShape(Circle())
                                            .shadow(color: .black.opacity(0.28), radius: 6, y: 3)
                                    }
                                    if detectedVideos.count > 1 {
                                        Text("\(min(99, detectedVideos.count))")
                                            .font(.system(size: 10, weight: .bold))
                                            .foregroundColor(.white)
                                            .frame(width: 18, height: 18)
                                            .background(Color.red)
                                            .clipShape(Circle())
                                            .offset(x: 3, y: -3)
                                    }
                                }
                                .offset(floatingBtnOffset)
                                .gesture(
                                    DragGesture()
                                        .onChanged { value in
                                            floatingBtnOffset = CGSize(
                                                width: min(0, floatingBtnDragStart.width + value.translation.width),
                                                height: min(0, floatingBtnDragStart.height + value.translation.height)
                                            )
                                        }
                                        .onEnded { _ in
                                            floatingBtnDragStart = floatingBtnOffset
                                        }
                                )
                                .padding(.trailing, 14)
                                .padding(.bottom, 14)
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                // Safari 底部悬浮胶囊地址栏 + 5 键工具栏
                safariBottomChrome(currentUrl: currentUrl, isBlank: isBlank)
            }

            if let vUrl = activeVideoUrl {
                BuiltInVideoPlayerView(
                    videoUrl: vUrl,
                    pageTitle: activeVideoTitle,
                    videoAnchor: detectedVideoAnchor,
                    webViewFrame: webViewFrame,
                    onClose: { activeVideoUrl = nil },
                    onDownload: { dl in
                        let rawLast = URL(string: dl)?.lastPathComponent ?? ""
                        let cleanLast = rawLast.lowercased().hasSuffix(".m3u8") ? "video_\(Int(Date().timeIntervalSince1970)).mp4" : rawLast
                        let guessed = cleanLast.isEmpty ? "video_\(Int(Date().timeIntervalSince1970)).mp4" : cleanLast
                        pendingDownloadPrompt = PendingBrowserDownload(urlStr: dl, fileName: guessed, mimeType: "video/mp4", refererUrl: currentUrl)
                    }
                )
            }
            .sheet(isPresented: $showVideoPickerSheet) {
                NavigationView {
                    List(Array(detectedVideos.enumerated()), id: \.element.id) { idx, item in
                        Button {
                            showVideoPickerSheet = false
                            detectedVideoUrl = item.url
                            detectedVideoTitle = item.title
                            detectedVideoAnchor = item.anchor
                            activeVideoTitle = item.title.isEmpty ? "视频 \(idx + 1)" : item.title
                            activeVideoUrl = item.url
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "play.circle.fill")
                                    .font(.system(size: 22))
                                    .foregroundColor(.accentColor)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(item.title.isEmpty ? "视频 \(idx + 1)" : item.title)
                                        .font(.system(size: 14, weight: .semibold))
                                        .foregroundColor(.primary)
                                        .lineLimit(1)
                                    let res = item.height > 0 ? "\(item.height)p" : ""
                                    let dur = formatIosVideoDuration(item.durationSec)
                                    let fmt = item.url.lowercased().contains(".m3u8") ? "HLS" : "视频"
                                    Text([dur, res, fmt].filter { !$0.isEmpty }.joined(separator: " · "))
                                        .font(.system(size: 12))
                                        .foregroundColor(.secondary)
                                        .lineLimit(1)
                                }
                            }
                            .padding(.vertical, 4)
                        }
                    }
                    .navigationTitle("选择视频（\(detectedVideos.count)）")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("取消") { showVideoPickerSheet = false }
                        }
                    }
                }
                .presentationDetents([.medium, .large])
            }
        }
        .coordinateSpace(name: "browserRoot")
        .navigationBarHidden(true)
        .confirmationDialog(
            "网页元素操作",
            isPresented: Binding(
                get: { longPressTarget != nil },
                set: { if !$0 { longPressTarget = nil } }
            ),
            titleVisibility: .visible
        ) {
            if let target = longPressTarget {
                if !target.linkUrl.isEmpty {
                    Button("在新标签页打开") {
                        openNewTab(url: target.linkUrl)
                    }
                    Button("复制链接") {
                        UIPasteboard.general.string = target.linkUrl
                        toastMsg = "已复制链接"
                    }
                }
                if !target.imageUrl.isEmpty {
                    Button("保存图片到本地") {
                        saveWebImageToPhotos(target.imageUrl)
                    }
                    Button("复制图片链接") {
                        UIPasteboard.general.string = target.imageUrl
                        toastMsg = "已复制图片链接"
                    }
                }
                if !target.text.isEmpty {
                    Button("复制文本") {
                        UIPasteboard.general.string = target.text
                        toastMsg = "已复制文本"
                    }
                }
                if !target.adSelector.isEmpty {
                    Button("屏蔽该则广告", role: .destructive) {
                        blockAdElement(target)
                    }
                }
                Button("取消", role: .cancel) {}
            }
        }
        .onAppear { setupInitialTab() }
        .onDisappear {
            saveLastVisited()
            webViewMap.values.forEach { $0.stopLoading() }
        }
        .sheet(isPresented: $showTabsSheet) { tabsGridSheet }
        .sheet(isPresented: $showMenuSheet) { menuSheet }
        .sheet(isPresented: $showBlockedAdsSheet) { blockedAdsSheet }
        .sheet(isPresented: $showDevToolsSheet) { devToolsSheet }
        .sheet(isPresented: $showLibrarySheet) { librarySheet }
        .sheet(isPresented: $showDownloadsSheet) { downloadsSheet }
        .sheet(item: $pendingDownloadPrompt) { prompt in
            BrowserDownloadConfirmSheet(
                prompt: prompt,
                defaultDirPath: downloadManager.defaultDownloadsDisplayPath,
                onConfirm: { finalName, customDirURL, customSubPath in
                    downloadManager.startDownload(
                        urlStr: prompt.urlStr,
                        suggestedName: finalName,
                        mimeType: prompt.mimeType,
                        customDirURL: customDirURL,
                        customSubPath: customSubPath,
                        refererUrl: prompt.refererUrl
                    )
                    pendingDownloadPrompt = nil
                    showDownloadsSheet = true
                    toastMsg = "已开始下载"
                },
                onCancel: {
                    pendingDownloadPrompt = nil
                }
            )
        }
        .alert("新建下载", isPresented: $showNewDownloadAlert) {
            TextField("输入文件或 IPA 下载链接", text: $newDownloadUrlInput)
                .autocapitalization(.none)
                .disableAutocorrection(true)
            Button("下一步") {
                let raw = newDownloadUrlInput.trimmingCharacters(in: .whitespacesAndNewlines)
                if !raw.isEmpty {
                    let rawLast = URL(string: raw)?.lastPathComponent ?? ""
                    let guessed = rawLast.isEmpty ? "download_\(Int(Date().timeIntervalSince1970))" : rawLast
                    pendingDownloadPrompt = PendingBrowserDownload(urlStr: raw, fileName: guessed, mimeType: "")
                }
            }
            Button("取消", role: .cancel) {}
        }
        .sheet(isPresented: $showAddBookmark) {
            bookmarkEditorSheet(isNew: true)
        }
        .sheet(item: $editingBookmark) { item in
            bookmarkEditorSheet(isNew: false, existing: item)
        }
        .alert(toastMsg ?? "", isPresented: Binding(get: { toastMsg != nil }, set: { if !$0 { toastMsg = nil } })) {
            Button("确定", role: .cancel) {}
        }
    }

    // MARK: - Top Minimal Chrome
    @ViewBuilder
    private func topMinimalBar(activeTab: BrowserTabModel?, isBlank: Bool) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 10) {
                Button {
                    saveLastVisited()
                    dismiss()
                } label: {
                    HStack(spacing: 3) {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 13, weight: .semibold))
                        Text("工具箱")
                            .font(.system(size: 14, weight: .medium))
                    }
                    .foregroundColor(.accentColor)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 5)
                    .background(Color.accentColor.opacity(0.10))
                    .clipShape(Capsule())
                }

                Spacer()

                Text(isBlank ? "起始页" : (activeTab?.title.isEmpty == false ? activeTab!.title : displayHost(from: activeTab?.url ?? "")))
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(.primary)
                    .lineLimit(1)

                Spacer()

                HStack(spacing: 10) {
                    if let dUrl = detectedVideoUrl {
                        Button {
                            activeVideoTitle = detectedVideoTitle
                            activeVideoUrl = dUrl
                        } label: {
                            Image(systemName: "play.circle.fill")
                                .font(.system(size: 18))
                                .foregroundColor(.accentColor)
                        }
                    }

                    Button {
                        showDownloadsSheet = true
                    } label: {
                        let activeCount = downloadManager.items.filter { $0.status == .downloading }.count
                        Image(systemName: activeCount > 0 ? "arrow.down.circle.fill" : "arrow.down.circle")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(activeCount > 0 ? .accentColor : .primary)
                            .frame(width: 28, height: 28)
                            .background(Color.primary.opacity(0.06))
                            .clipShape(Circle())
                    }

                    Button {
                        openNewTab()
                    } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundColor(.primary)
                            .frame(width: 28, height: 28)
                            .background(Color.primary.opacity(0.06))
                            .clipShape(Circle())
                    }
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 7)
            .background(.ultraThinMaterial)

            if isLoading && estimatedProgress < 1.0 {
                GeometryReader { geo in
                    Rectangle()
                        .fill(Color.accentColor)
                        .frame(width: max(12, geo.size.width * estimatedProgress), height: 2.2)
                        .animation(.easeOut(duration: 0.2), value: estimatedProgress)
                }
                .frame(height: 2.2)
            } else {
                Divider().opacity(0.45)
            }
        }
    }

    // MARK: - Safari Start Page
    private var safariStartPage: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 24) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("起始页")
                        .font(.system(size: 32, weight: .bold, design: .rounded))
                    Text("Light Browser · Safari 风格浏览体验")
                        .font(.system(size: 13))
                        .foregroundColor(.secondary)
                }
                .padding(.top, 12)

                // 个人收藏（4 列网格，默认含 7 个预设书签）
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("个人收藏")
                            .font(.system(size: 18, weight: .bold))
                        Spacer()
                        Button {
                            bookmarkNameInput = ""
                            bookmarkUrlInput = ""
                            showAddBookmark = true
                        } label: {
                            Label("添加", systemImage: "plus")
                                .font(.system(size: 13, weight: .medium))
                        }
                    }

                    let favCols = Array(repeating: GridItem(.flexible(), spacing: 14), count: 4)
                    LazyVGrid(columns: favCols, spacing: 16) {
                        ForEach(bookmarkManager.bookmarks) { item in
                            Button {
                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                navigateTo(item.url)
                            } label: {
                                VStack(spacing: 7) {
                                    ZStack {
                                        RoundedRectangle(cornerRadius: 15, style: .continuous)
                                            .fill(favoriteGradient(for: item.name))
                                            .frame(width: 58, height: 58)
                                            .shadow(color: Color.black.opacity(0.08), radius: 5, x: 0, y: 3)
                                        Text(String(item.name.prefix(1)))
                                            .font(.system(size: 24, weight: .bold, design: .rounded))
                                            .foregroundColor(.white)
                                    }
                                    Text(item.name)
                                        .font(.system(size: 11.5, weight: .medium))
                                        .foregroundColor(.primary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.8)
                                }
                            }
                            .buttonStyle(JoolsScaleButtonStyle())
                            .contextMenu {
                                Button {
                                    openNewTab(url: item.url)
                                } label: {
                                    Label("在新标签页打开", systemImage: "plus.square.on.square")
                                }
                                Button {
                                    bookmarkManager.setHomeUrl(item.url)
                                    toastMsg = "已将「\(item.name)」设为默认主页"
                                } label: {
                                    Label("设为默认主页", systemImage: "house")
                                }
                                Button {
                                    bookmarkNameInput = item.name
                                    bookmarkUrlInput = item.url
                                    editingBookmark = item
                                } label: {
                                    Label("编辑书签", systemImage: "pencil")
                                }
                                Button(role: .destructive) {
                                    bookmarkManager.deleteBookmark(id: item.id)
                                } label: {
                                    Label("删除", systemImage: "trash")
                                }
                            }
                        }
                    }
                }
                .padding(16)
                .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 22)

                // 最近访问
                if !history.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("最近访问")
                                .font(.system(size: 18, weight: .bold))
                            Spacer()
                            Button("查看全部") {
                                librarySegment = 1
                                showLibrarySheet = true
                            }
                            .font(.system(size: 13))
                        }

                        VStack(spacing: 0) {
                            ForEach(Array(history.prefix(5).enumerated()), id: \.element.id) { idx, h in
                                Button {
                                    navigateTo(h.url)
                                } label: {
                                    HStack(spacing: 12) {
                                        Image(systemName: "clock.arrow.circlepath")
                                            .font(.system(size: 15))
                                            .foregroundColor(.accentColor)
                                            .frame(width: 28, height: 28)
                                            .background(Color.accentColor.opacity(0.1))
                                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(h.title)
                                                .font(.system(size: 14, weight: .medium))
                                                .foregroundColor(.primary)
                                                .lineLimit(1)
                                            Text(displayHost(from: h.url))
                                                .font(.system(size: 11.5))
                                                .foregroundColor(.secondary)
                                                .lineLimit(1)
                                        }
                                        Spacer()
                                        Image(systemName: "chevron.right")
                                            .font(.system(size: 12))
                                            .foregroundColor(.secondary)
                                    }
                                    .padding(.vertical, 10)
                                }
                                .buttonStyle(.plain)
                                if idx < min(4, history.count - 1) {
                                    Divider()
                                }
                            }
                        }
                    }
                    .padding(16)
                    .joolsCard(uiStyle: prefs.uiStyle, cornerRadius: 22)
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 24)
        }
        .background(Color(uiColor: .systemGroupedBackground))
    }

    // MARK: - Safari Bottom Chrome (Floating Address Capsule + 5-Button Bar)
    @ViewBuilder
    private func safariBottomChrome(currentUrl: String, isBlank: Bool) -> some View {
        VStack(spacing: 10) {
            // 地址栏胶囊
            HStack(spacing: 8) {
                if isEditingAddress {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 14))
                        .foregroundColor(.secondary)
                    TextField("搜索或输入网站名称", text: $urlInput)
                        .focused($addressFocused)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                        .keyboardType(.URL)
                        .submitLabel(.go)
                        .font(.system(size: 15))
                        .onSubmit {
                            navigateTo(urlInput)
                            isEditingAddress = false
                            addressFocused = false
                        }

                    if !urlInput.isEmpty {
                        Button {
                            urlInput = ""
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.system(size: 16))
                                .foregroundColor(.secondary)
                        }
                    }

                    Button("取消") {
                        urlInput = isBlank ? "" : currentUrl
                        isEditingAddress = false
                        addressFocused = false
                    }
                    .font(.system(size: 14, weight: .medium))
                    .foregroundColor(.accentColor)
                } else {
                    Button {
                        urlInput = isBlank ? "" : currentUrl
                        isEditingAddress = true
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) {
                            addressFocused = true
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: currentUrl.hasPrefix("https://") ? "lock.fill" : "magnifyingglass")
                                .font(.system(size: 12))
                                .foregroundColor(currentUrl.hasPrefix("https://") ? .secondary : .secondary)
                            Text(isBlank ? "搜索或输入网站名称" : displayHost(from: currentUrl))
                                .font(.system(size: 14.5, weight: .medium))
                                .foregroundColor(isBlank ? .secondary : .primary)
                                .lineLimit(1)
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.plain)

                    if !isBlank {
                        Button {
                            if let wv = webViewMap[activeTabId] {
                                if isLoading {
                                    wv.stopLoading()
                                    isLoading = false
                                    estimatedProgress = 1.0
                                } else {
                                    wv.reload()
                                }
                            }
                        } label: {
                            Image(systemName: isLoading ? "xmark" : "arrow.clockwise")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundColor(.primary)
                                .frame(width: 24, height: 24)
                                .contentShape(Rectangle())
                        }
                    }
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(Color(uiColor: .secondarySystemBackground).opacity(0.9))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(Color.primary.opacity(0.08), lineWidth: 0.8)
            )
            .shadow(color: Color.black.opacity(0.08), radius: 8, x: 0, y: 2)
            .padding(.horizontal, 14)

            // 5 键 Safari 工具栏
            HStack {
                Button { webViewMap[activeTabId]?.goBack() } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .medium))
                        .frame(width: 44, height: 32)
                }
                .disabled(!canGoBack)
                .opacity(canGoBack ? 1 : 0.35)

                Spacer()

                Button { webViewMap[activeTabId]?.goForward() } label: {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 18, weight: .medium))
                        .frame(width: 44, height: 32)
                }
                .disabled(!canGoForward)
                .opacity(canGoForward ? 1 : 0.35)

                Spacer()

                Button {
                    librarySegment = 0
                    showLibrarySheet = true
                } label: {
                    Image(systemName: "book")
                        .font(.system(size: 18, weight: .medium))
                        .frame(width: 44, height: 32)
                }

                Spacer()

                Button {
                    showTabsSheet = true
                } label: {
                    ZStack {
                        Image(systemName: "square.on.square")
                            .font(.system(size: 18, weight: .medium))
                        Text("\(tabs.count)")
                            .font(.system(size: 9, weight: .bold))
                            .offset(x: -2, y: 2)
                    }
                    .frame(width: 44, height: 32)
                }

                Spacer()

                Button {
                    showMenuSheet = true
                } label: {
                    Image(systemName: "ellipsis.circle")
                        .font(.system(size: 19, weight: .medium))
                        .frame(width: 44, height: 32)
                }
            }
            .foregroundColor(.accentColor)
            .padding(.horizontal, 18)
        }
        .padding(.top, 10)
        .padding(.bottom, 8)
        .background(.ultraThinMaterial)
        .overlay(alignment: .top) {
            Divider().opacity(0.45)
        }
    }

    // MARK: - Address Suggestions Overlay
    private var suggestionsOverlay: some View {
        let q = urlInput.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let matchedBookmarks = bookmarkManager.bookmarks.filter {
            $0.name.lowercased().contains(q) || $0.url.lowercased().contains(q)
        }.prefix(4)
        let matchedHistory = history.filter {
            $0.title.lowercased().contains(q) || $0.url.lowercased().contains(q)
        }.prefix(4)

        return Group {
            if !matchedBookmarks.isEmpty || !matchedHistory.isEmpty {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        ForEach(Array(matchedBookmarks)) { b in
                            Button {
                                navigateTo(b.url)
                                isEditingAddress = false
                                addressFocused = false
                            } label: {
                                HStack(spacing: 10) {
                                    Image(systemName: "star.fill")
                                        .font(.system(size: 13))
                                        .foregroundColor(.orange)
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(b.name).font(.system(size: 14, weight: .medium)).foregroundColor(.primary).lineLimit(1)
                                        Text(b.url).font(.system(size: 11)).foregroundColor(.secondary).lineLimit(1)
                                    }
                                    Spacer()
                                }
                                .padding(.horizontal, 14)
                                .padding(.vertical, 10)
                            }
                            Divider()
                        }
                        ForEach(Array(matchedHistory)) { h in
                            Button {
                                navigateTo(h.url)
                                isEditingAddress = false
                                addressFocused = false
                            } label: {
                                HStack(spacing: 10) {
                                    Image(systemName: "clock")
                                        .font(.system(size: 13))
                                        .foregroundColor(.secondary)
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(h.title).font(.system(size: 14, weight: .medium)).foregroundColor(.primary).lineLimit(1)
                                        Text(h.url).font(.system(size: 11)).foregroundColor(.secondary).lineLimit(1)
                                    }
                                    Spacer()
                                }
                                .padding(.horizontal, 14)
                                .padding(.vertical, 10)
                            }
                            Divider()
                        }
                    }
                }
                .frame(maxHeight: 240)
                .background(.ultraThinMaterial)
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                .shadow(color: Color.black.opacity(0.14), radius: 12, x: 0, y: 4)
                .padding(.horizontal, 14)
                .padding(.bottom, 8)
            }
        }
    }

    // MARK: - Safari Grid Tabs Sheet
    private var tabsGridSheet: some View {
        NavigationStack {
            ScrollView {
                let gridCols = [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)]
                LazyVGrid(columns: gridCols, spacing: 12) {
                    ForEach(tabs) { t in
                        let isActive = t.id == activeTabId
                        let isTabBlank = t.url == blankTabURL
                        ZStack(alignment: .topTrailing) {
                            Button {
                                activeTabId = t.id
                                urlInput = isTabBlank ? "" : t.url
                                canGoBack = webViewMap[t.id]?.canGoBack ?? false
                                canGoForward = webViewMap[t.id]?.canGoForward ?? false
                                showTabsSheet = false
                            } label: {
                                VStack(alignment: .leading, spacing: 10) {
                                    HStack(spacing: 6) {
                                        Image(systemName: isTabBlank ? "safari" : "globe")
                                            .font(.system(size: 13))
                                            .foregroundColor(.accentColor)
                                        Text(t.title.isEmpty ? "新标签页" : t.title)
                                            .font(.system(size: 13, weight: .semibold))
                                            .foregroundColor(.primary)
                                            .lineLimit(1)
                                        Spacer()
                                    }
                                    .padding(.trailing, 22)

                                    Spacer()

                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(isTabBlank ? "起始页" : displayHost(from: t.url))
                                            .font(.system(size: 11.5, weight: .medium))
                                            .foregroundColor(.secondary)
                                            .lineLimit(1)
                                        if !isTabBlank {
                                            Text(t.url)
                                                .font(.system(size: 10))
                                                .foregroundColor(.secondary.opacity(0.75))
                                                .lineLimit(2)
                                        }
                                    }
                                }
                                .padding(12)
                                .frame(height: 136)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(Color(uiColor: .secondarySystemGroupedBackground))
                                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                                        .stroke(isActive ? Color.accentColor : Color.primary.opacity(0.08), lineWidth: isActive ? 2.2 : 0.8)
                                )
                            }
                            .buttonStyle(.plain)

                            Button {
                                closeTab(t.id)
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.system(size: 18))
                                    .foregroundColor(.secondary)
                                    .padding(8)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(16)
            }
            .background(Color(uiColor: .systemGroupedBackground))
            .navigationTitle("\(tabs.count) 个标签页")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button {
                        openNewTab()
                    } label: {
                        Label("新建标签页", systemImage: "plus")
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showTabsSheet = false }
                }
            }
        }
    }

    // MARK: - Safari Bookmarks & History Sheet
    private var librarySheet: some View {
        let q = librarySearch.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let filteredBookmarks = bookmarkManager.bookmarks.filter {
            q.isEmpty || $0.name.lowercased().contains(q) || $0.url.lowercased().contains(q)
        }
        let filteredHistory = history.filter {
            q.isEmpty || $0.title.lowercased().contains(q) || $0.url.lowercased().contains(q)
        }

        return NavigationStack {
            VStack(spacing: 0) {
                Picker("分类", selection: $librarySegment) {
                    Text("书签 (\(bookmarkManager.bookmarks.count))").tag(0)
                    Text("历史记录").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.vertical, 10)

                if librarySegment == 0 {
                    List {
                        ForEach(filteredBookmarks) { b in
                            Button {
                                showLibrarySheet = false
                                navigateTo(b.url)
                            } label: {
                                HStack(spacing: 12) {
                                    ZStack {
                                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                                            .fill(favoriteGradient(for: b.name))
                                            .frame(width: 34, height: 34)
                                        Text(String(b.name.prefix(1)))
                                            .font(.system(size: 15, weight: .bold))
                                            .foregroundColor(.white)
                                    }
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(b.name).font(.system(size: 15, weight: .medium)).foregroundColor(.primary)
                                        Text(b.url).font(.system(size: 11.5)).foregroundColor(.secondary).lineLimit(1)
                                    }
                                    Spacer()
                                    if bookmarkManager.homeUrl.lowercased() == b.url.lowercased() {
                                        Text("主页")
                                            .font(.system(size: 10.5, weight: .semibold))
                                            .foregroundColor(.accentColor)
                                            .padding(.horizontal, 7)
                                            .padding(.vertical, 3)
                                            .background(Color.accentColor.opacity(0.12))
                                            .clipShape(Capsule())
                                    }
                                }
                            }
                            .contextMenu {
                                Button {
                                    bookmarkNameInput = b.name
                                    bookmarkUrlInput = b.url
                                    editingBookmark = b
                                } label: {
                                    Label("编辑", systemImage: "pencil")
                                }
                                Button {
                                    bookmarkManager.setHomeUrl(b.url)
                                    toastMsg = "已设为默认主页"
                                } label: {
                                    Label("设为默认主页", systemImage: "house")
                                }
                                Button(role: .destructive) {
                                    bookmarkManager.deleteBookmark(id: b.id)
                                } label: {
                                    Label("删除", systemImage: "trash")
                                }
                            }
                        }
                        .onDelete { offsets in
                            let ids = offsets.map { filteredBookmarks[$0].id }
                            for id in ids { bookmarkManager.deleteBookmark(id: id) }
                        }
                        .onMove { source, destination in
                            if q.isEmpty {
                                bookmarkManager.moveBookmarks(from: source, to: destination)
                            }
                        }
                    }
                    .listStyle(.insetGrouped)
                } else {
                    List {
                        if filteredHistory.isEmpty {
                            Text("暂无最近 14 天浏览记录")
                                .font(.system(size: 14))
                                .foregroundColor(.secondary)
                        } else {
                            ForEach(filteredHistory) { h in
                                Button {
                                    showLibrarySheet = false
                                    navigateTo(h.url)
                                } label: {
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(h.title).font(.system(size: 14.5, weight: .medium)).foregroundColor(.primary).lineLimit(1)
                                        HStack {
                                            Text(displayHost(from: h.url))
                                                .font(.system(size: 11.5))
                                                .foregroundColor(.secondary)
                                                .lineLimit(1)
                                            Spacer()
                                            Text(formatHistoryDate(h.visitedAt))
                                                .font(.system(size: 11))
                                                .foregroundColor(.secondary)
                                        }
                                    }
                                }
                            }
                            .onDelete { offsets in
                                let ids = Set(offsets.map { filteredHistory[$0].id })
                                history.removeAll { ids.contains($0.id) }
                                if let d = try? JSONEncoder().encode(history) {
                                    UserDefaults.standard.set(d, forKey: historyKey)
                                }
                            }
                        }
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .searchable(text: $librarySearch, prompt: librarySegment == 0 ? "搜索书签" : "搜索历史记录")
            .navigationTitle(librarySegment == 0 ? "书签" : "历史记录")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    if librarySegment == 0 {
                        Button {
                            bookmarkNameInput = ""
                            bookmarkUrlInput = ""
                            showAddBookmark = true
                        } label: {
                            Image(systemName: "plus")
                        }
                    } else if !history.isEmpty {
                        Button("清空", role: .destructive) {
                            history.removeAll()
                            UserDefaults.standard.removeObject(forKey: historyKey)
                        }
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    HStack(spacing: 12) {
                        if librarySegment == 0 && q.isEmpty {
                            EditButton()
                        }
                        Button("完成") { showLibrarySheet = false }
                    }
                }
            }
        }
    }

    // MARK: - Menu Sheet
    private var menuSheet: some View {
        let activeTab = tabs.first { $0.id == activeTabId }
        let curUrl = activeTab?.url ?? blankTabURL
        let isBlank = curUrl == blankTabURL
        let bookmarked = !isBlank && bookmarkManager.isBookmarked(curUrl)

        return NavigationStack {
            List {
                Section("当前页面") {
                    Button {
                        showMenuSheet = false
                        navigateTo(bookmarkManager.homeUrl)
                    } label: {
                        Label("前往默认主页 (\(displayHost(from: bookmarkManager.homeUrl)))", systemImage: "house")
                    }

                    if !isBlank {
                        Button {
                            let added = bookmarkManager.toggleBookmark(
                                name: activeTab?.title ?? "",
                                url: curUrl
                            )
                            toastMsg = added ? "已添加到个人收藏" : "已从书签移除"
                            showMenuSheet = false
                        } label: {
                            Label(
                                bookmarked ? "从个人收藏移除" : "添加到个人收藏",
                                systemImage: bookmarked ? "star.slash" : "star"
                            )
                        }

                        Button {
                            bookmarkManager.setHomeUrl(curUrl)
                            toastMsg = "已设为默认主页"
                            showMenuSheet = false
                        } label: {
                            Label("设为默认主页", systemImage: "house.circle")
                        }

                        Button {
                            UIPasteboard.general.string = curUrl
                            toastMsg = "已复制当前网址"
                            showMenuSheet = false
                        } label: {
                            Label("拷贝网址", systemImage: "doc.on.doc")
                        }

                        Button {
                            if let u = URL(string: curUrl) { UIApplication.shared.open(u) }
                            showMenuSheet = false
                        } label: {
                            Label("在 Safari 中打开", systemImage: "safari")
                        }
                    }
                }

                Section("浏览增强") {
                    Button {
                        showMenuSheet = false
                        showDownloadsSheet = true
                    } label: {
                        HStack {
                            Label("下载管理", systemImage: "arrow.down.circle")
                            Spacer()
                            if !downloadManager.items.isEmpty {
                                Text("\(downloadManager.items.count)")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                            }
                        }
                    }

                    Toggle(isOn: $cleanModeEnabled) {
                        Label("清爽模式（视频/小说重排）", systemImage: "sparkles")
                    }
                    .onChange(of: cleanModeEnabled) { _, v in
                        UserDefaults.standard.set(v, forKey: "clean_mode_enabled")
                        if let wv = webViewMap[activeTabId] {
                            if v {
                                wv.evaluateJavaScript(cleanModeGuardJS, completionHandler: nil)
                                wv.evaluateJavaScript(cleanModeLayoutJS, completionHandler: nil)
                            } else {
                                wv.reload()
                            }
                        }
                    }

                    Toggle(isOn: $adBlockEnabled) {
                        Label("广告与弹窗拦截", systemImage: "hand.raised")
                    }
                    .onChange(of: adBlockEnabled) { _, v in
                        UserDefaults.standard.set(v, forKey: "adblock_enabled")
                    }

                    Button {
                        showMenuSheet = false
                        extractedCookiesText = nil
                        showDevToolsSheet = true
                    } label: {
                        HStack {
                            Label("开发者工具", systemImage: "chevron.left.forwardslash.chevron.right")
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(.secondary)
                        }
                    }
                    .foregroundColor(.primary)

                    Button {
                        showMenuSheet = false
                        blockedRecordsVersion += 1
                        showBlockedAdsSheet = true
                    } label: {
                        HStack {
                            Label("已屏蔽元素记录", systemImage: "eye.slash")
                            Spacer()
                            Text("\(JoolsAdBlockSelectorStore.allRecords().count)")
                                .font(.system(size: 12.5))
                                .foregroundColor(.secondary)
                            Image(systemName: "chevron.right")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(.secondary)
                        }
                    }
                    .foregroundColor(.primary)

                    Toggle(isOn: $proxyManager.enabled) {
                        VStack(alignment: .leading, spacing: 2) {
                            Label("应用内代理", systemImage: "network")
                            Text(proxyManager.statusMessage)
                                .font(.system(size: 11.5))
                                .foregroundColor(.secondary)
                        }
                    }
                }

                Section {
                    Button(role: .destructive) {
                        showMenuSheet = false
                        saveLastVisited()
                        dismiss()
                    } label: {
                        Label("退出浏览器返回工具箱", systemImage: "xmark.circle")
                    }
                }
            }
            .navigationTitle("浏览器选项")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showMenuSheet = false }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    // MARK: - Bookmark Editor Sheet
    private func bookmarkEditorSheet(isNew: Bool, existing: BookmarkItem? = nil) -> some View {
        NavigationStack {
            Form {
                Section("书签信息") {
                    TextField("名称（如：文尼导航）", text: $bookmarkNameInput)
                    TextField("网址（https://...）", text: $bookmarkUrlInput)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                        .keyboardType(.URL)
                }
            }
            .navigationTitle(isNew ? "添加书签" : "编辑书签")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") {
                        showAddBookmark = false
                        editingBookmark = nil
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        if let existing {
                            bookmarkManager.updateBookmark(
                                id: existing.id,
                                name: bookmarkNameInput,
                                url: bookmarkUrlInput
                            )
                            editingBookmark = nil
                        } else {
                            bookmarkManager.addBookmark(
                                name: bookmarkNameInput,
                                url: bookmarkUrlInput
                            )
                            showAddBookmark = false
                        }
                    }
                    .disabled(bookmarkUrlInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }

    // MARK: - Tab & WebView Logic
    private func setupInitialTab() {
        loadHistory()
        if tabs.isEmpty {
            let saved = UserDefaults.standard.string(forKey: lastUrlKey) ?? ""
            let firstUrl: String = {
                if !initialUrl.trimmingCharacters(in: .whitespaces).isEmpty { return initialUrl }
                if saved.hasPrefix("http://") || saved.hasPrefix("https://") { return saved }
                return bookmarkManager.homeUrl
            }()
            let first = BrowserTabModel(id: UUID().uuidString, title: "加载中...", url: firstUrl)
            tabs = [first]
            activeTabId = first.id
            urlInput = firstUrl == blankTabURL ? "" : firstUrl
            if let u = URL(string: firstUrl), u.pathExtension.lowercased() == "ipa" {
                let fname = u.lastPathComponent.isEmpty ? "Jools.ipa" : u.lastPathComponent
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                    if pendingDownloadPrompt == nil {
                        pendingDownloadPrompt = PendingBrowserDownload(urlStr: firstUrl, fileName: fname, mimeType: "")
                    }
                }
            }
        }
    }

    private func getOrCreateWebView(tabId: String, startUrl: String) -> WKWebView {
        if let existing = webViewMap[tabId] { return existing }
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        let js = #"""
        (function(){
          if(window.__joolsHooked) return; window.__joolsHooked=true;
          try {
            var cs = document.createElement('style');
            cs.textContent = 'a, img { -webkit-touch-callout: none !important; }';
            (document.head || document.documentElement).appendChild(cs);
          } catch(e){}
          function getRect(el) {
            try {
              var r = el.getBoundingClientRect();
              var vw = window.innerWidth || document.documentElement.clientWidth || 1;
              var vh = window.innerHeight || document.documentElement.clientHeight || 1;
              var inVp = r.width > 20 && r.height > 20 && r.bottom > 0 && r.top < vh && r.right > 0 && r.left < vw;
              return { inVp: !!inVp, cx: (r.left + r.width / 2) / vw, cy: (r.top + r.height / 2) / vh };
            } catch(e) { return { inVp: false, cx: 0.5, cy: 0.36 }; }
          }
          var origPlay = HTMLMediaElement.prototype.play;
          HTMLMediaElement.prototype.play = function(){
            try{
              var s = this.currentSrc || this.src;
              if(s && s.indexOf('http')===0){
                var rc = getRect(this);
                window.webkit.messageHandlers.joolsVideo.postMessage({
                  src:s, title:document.title||'', duration:(isFinite(this.duration)&&this.duration>0)?this.duration:0,
                  width:this.videoWidth||0, height:this.videoHeight||0, inVp:rc.inVp, cx:rc.cx, cy:rc.cy
                });
              }
            }catch(e){}
            return origPlay.apply(this, arguments);
          };
          function scanIosVideos(){
            try{
              var vids = document.querySelectorAll('video');
              for(var i=0;i<vids.length;i++){
                var v = vids[i];
                var s = v.currentSrc || v.src || '';
                if(s && s.indexOf('http')===0){
                  var rc = getRect(v);
                  window.webkit.messageHandlers.joolsVideo.postMessage({
                    src:s, title:document.title||'', duration:(isFinite(v.duration)&&v.duration>0)?v.duration:0,
                    width:v.videoWidth||0, height:v.videoHeight||0, inVp:rc.inVp, cx:rc.cx, cy:rc.cy
                  });
                }
              }
            }catch(e){}
          }
          setTimeout(scanIosVideos, 1200);
          setTimeout(scanIosVideos, 3200);
        })();
        """#
        let script = WKUserScript(source: js, injectionTime: .atDocumentEnd, forMainFrameOnly: false)
        config.userContentController.addUserScript(script)

        if adBlockEnabled {
            let adJs = """
            (function(){
              window.open = function(){ return null; };
              var s = document.createElement('style');
              s.innerHTML = '[id*="ad_"],[class*="ad-banner"],[class*="popup-ad"],iframe[src*="ads"]{display:none !important;}';
              document.documentElement.appendChild(s);
            })();
            """
            config.userContentController.addUserScript(
                WKUserScript(source: adJs, injectionTime: .atDocumentEnd, forMainFrameOnly: false)
            )
        }

        let coord = BrowserWebCoordinator(
            tabId: tabId,
            onStateChange: { tid, u, t, loading, back, fwd in
                DispatchQueue.main.async {
                    if let idx = tabs.firstIndex(where: { $0.id == tid }) {
                        if let u, u != blankTabURL { tabs[idx].url = u }
                        if let t, !t.isEmpty { tabs[idx].title = t }
                    }
                    if tid == activeTabId {
                        isLoading = loading
                        canGoBack = back
                        canGoForward = fwd
                        if let u, u != blankTabURL {
                            if !isEditingAddress { urlInput = u }
                            UserDefaults.standard.set(u, forKey: lastUrlKey)
                            if !loading { recordHistory(title: t ?? u, url: u) }
                        }
                    }
                }
            },
            onProgressChange: { tid, progress in
                if tid == activeTabId {
                    estimatedProgress = progress
                }
            },
            onVideoDetected: { src, title, anchor, dur, w, h in
                if let idx = detectedVideos.firstIndex(where: { $0.url == src }) {
                    if !title.isEmpty { detectedVideos[idx].title = title }
                    if dur > 0 { detectedVideos[idx].durationSec = dur }
                    if w > 0 { detectedVideos[idx].width = w }
                    if h > 0 { detectedVideos[idx].height = h }
                    detectedVideos[idx].anchor = anchor
                } else {
                    detectedVideos.append(DetectedPageVideo(url: src, title: title, durationSec: dur, width: w, height: h, anchor: anchor))
                }
                if detectedVideoUrl == nil {
                    detectedVideoUrl = src
                    detectedVideoTitle = title
                    detectedVideoAnchor = anchor
                }
            },
            onDownloadRequested: { urlStr, suggested, mime in
                let fallbackName = (URL(string: urlStr)?.lastPathComponent).flatMap { $0.isEmpty ? nil : $0 } ?? "download_file"
                let displayName = (suggested?.trimmingCharacters(in: .whitespacesAndNewlines)).flatMap { $0.isEmpty ? nil : $0 } ?? fallbackName
                DispatchQueue.main.async {
                    pendingDownloadPrompt = PendingBrowserDownload(urlStr: urlStr, fileName: displayName, mimeType: mime)
                }
            },
            onLongPressElement: { target in
                longPressTarget = target
            }
        )
        coordinators[tabId] = coord
        config.userContentController.add(coord, name: "joolsVideo")

        let wv = WKWebView(frame: .zero, configuration: config)
        wv.navigationDelegate = coord
        wv.uiDelegate = coord
        wv.allowsBackForwardNavigationGestures = true
        let lp = UILongPressGestureRecognizer(target: coord, action: #selector(BrowserWebCoordinator.handleWebViewLongPress(_:)))
        lp.minimumPressDuration = 0.45
        lp.delegate = coord
        wv.addGestureRecognizer(lp)
        coord.observeProgress(of: wv)
        if startUrl != blankTabURL, let u = URL(string: startUrl) {
            wv.load(URLRequest(url: u))
        }
        DispatchQueue.main.async {
            webViewMap[tabId] = wv
        }
        return wv
    }

    private func navigateTo(_ raw: String) {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let target: String
        if trimmed.hasPrefix("http://") || trimmed.hasPrefix("https://") {
            target = trimmed
        } else if trimmed.contains(".") && !trimmed.contains(" ") {
            target = "https://\(trimmed)"
        } else {
            let q = trimmed.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? trimmed
            target = "https://www.bing.com/search?q=\(q)"
        }
        urlInput = target
        detectedVideoUrl = nil
        detectedVideos = []
        if let idx = tabs.firstIndex(where: { $0.id == activeTabId }) {
            tabs[idx].url = target
        }
        if let u = URL(string: target) {
            webViewMap[activeTabId]?.load(URLRequest(url: u))
        }
    }

    private func saveLastVisited() {
        if let u = webViewMap[activeTabId]?.url?.absoluteString, u.hasPrefix("http") {
            UserDefaults.standard.set(u, forKey: lastUrlKey)
        }
    }

    private func blockAdElement(_ target: BrowserLongPressTarget) {
        if !target.host.isEmpty {
            JoolsAdBlockSelectorStore.add(host: target.host, selector: target.adSelector)
            blockedRecordsVersion += 1
            if let applyJs = JoolsAdBlockSelectorStore.applyScript(for: target.host) {
                webViewMap[activeTabId]?.evaluateJavaScript(applyJs, completionHandler: nil)
            }
        } else if let data = try? JSONEncoder().encode(target.adSelector),
                  let escapedSel = String(data: data, encoding: .utf8) {
            let hideJs = "(function(){try{document.querySelectorAll(\(escapedSel)).forEach(function(e){e.style.setProperty('display','none','important');e.style.setProperty('visibility','hidden','important');e.style.setProperty('height','0','important');e.style.setProperty('pointer-events','none','important');});}catch(err){}})();"
            webViewMap[activeTabId]?.evaluateJavaScript(hideJs, completionHandler: nil)
        }
        undoDismissTask?.cancel()
        withAnimation(.easeInOut(duration: 0.2)) {
            undoBlockedBanner = (target.host, target.adSelector)
        }
        undoDismissTask = Task {
            try? await Task.sleep(nanoseconds: 4_500_000_000)
            if !Task.isCancelled {
                await MainActor.run {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        undoBlockedBanner = nil
                    }
                }
            }
        }
    }

    private var devToolsSheet: some View {
        NavigationStack {
            List {
                Section("调试工具") {
                    Button {
                        extractCurrentPageCookies()
                    } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("提取当前网页 Cookies")
                                    .font(.system(size: 14, weight: .semibold))
                                Text("读取当前站点的 Cookie 键值并支持复制")
                                    .font(.system(size: 11.5))
                                    .foregroundColor(.secondary)
                            }
                            Spacer()
                            Image(systemName: "doc.text.magnifyingglass")
                                .foregroundColor(.accentColor)
                        }
                    }
                    .foregroundColor(.primary)
                }

                if let cookieText = extractedCookiesText {
                    Section("Cookies 结果") {
                        ScrollView {
                            Text(cookieText)
                                .font(.system(size: 11.5, design: .monospaced))
                                .textSelection(.enabled)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .frame(maxHeight: 240)

                        Button {
                            UIPasteboard.general.string = cookieText
                            toastMsg = "已复制 Cookies"
                        } label: {
                            Label("复制 Cookies", systemImage: "doc.on.doc")
                        }
                    }
                }
            }
            .navigationTitle("开发者工具")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { showDevToolsSheet = false }
                }
            }
        }
    }

    private func extractCurrentPageCookies() {
        guard let wv = webViewMap[activeTabId] else {
            extractedCookiesText = "(当前无活跃网页)"
            return
        }
        let curHost = wv.url?.host?.lowercased() ?? ""
        wv.configuration.websiteDataStore.httpCookieStore.getAllCookies { cookies in
            let matched = cookies.filter { cookie in
                let dom = cookie.domain.trimmingCharacters(in: CharacterSet(charactersIn: ".")).lowercased()
                return curHost.isEmpty || curHost == dom || curHost.hasSuffix("." + dom)
            }
            if !matched.isEmpty {
                let formatted = matched.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
                DispatchQueue.main.async {
                    extractedCookiesText = formatted
                }
            } else {
                wv.evaluateJavaScript("document.cookie") { res, _ in
                    let raw = (res as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    DispatchQueue.main.async {
                        extractedCookiesText = raw.isEmpty ? "(当前页面暂无 Cookies)" : raw
                    }
                }
            }
        }
    }

    private var blockedAdsSheet: some View {
        let _ = blockedRecordsVersion
        let records = JoolsAdBlockSelectorStore.allRecords()
        return NavigationStack {
            Group {
                if records.isEmpty {
                    ContentUnavailableView(
                        "暂无屏蔽记录",
                        systemImage: "eye.slash",
                        description: Text("长按网页中的广告元素并选择“屏蔽该则广告”后，记录会保存在这里。")
                    )
                } else {
                    List {
                        ForEach(Array(records.enumerated()), id: \.offset) { _, rec in
                            HStack(spacing: 10) {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(rec.host)
                                        .font(.system(size: 13.5, weight: .semibold))
                                        .lineLimit(1)
                                    Text(rec.selector)
                                        .font(.system(size: 11.5, design: .monospaced))
                                        .foregroundColor(.secondary)
                                        .lineLimit(2)
                                }
                                Spacer(minLength: 6)
                                Button("取消屏蔽") {
                                    JoolsAdBlockSelectorStore.remove(host: rec.host, selector: rec.selector)
                                    blockedRecordsVersion += 1
                                    let curHost = webViewMap[activeTabId]?.url?.host?.lowercased() ?? ""
                                    let recBare = rec.host.hasPrefix("www.") ? String(rec.host.dropFirst(4)) : rec.host
                                    let curBare = curHost.hasPrefix("www.") ? String(curHost.dropFirst(4)) : curHost
                                    if !curHost.isEmpty && curBare == recBare {
                                        if let restoreJs = JoolsAdBlockSelectorStore.restoreScript(for: curHost, selector: rec.selector) {
                                            webViewMap[activeTabId]?.evaluateJavaScript(restoreJs, completionHandler: nil)
                                        }
                                    }
                                }
                                .buttonStyle(.bordered)
                                .controlSize(.small)
                                .lineLimit(1)
                            }
                            .padding(.vertical, 2)
                        }
                    }
                }
            }
            .navigationTitle("已屏蔽元素记录 (\(records.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { showBlockedAdsSheet = false }
                }
                if !records.isEmpty {
                    ToolbarItem(placement: .destructiveAction) {
                        Button("清空", role: .destructive) {
                            JoolsAdBlockSelectorStore.clearAll()
                            blockedRecordsVersion += 1
                            webViewMap[activeTabId]?.evaluateJavaScript(
                                "document.getElementById('jools-user-blocked-style')?.remove();window.__joolsBlockedSelectors=[];",
                                completionHandler: nil
                            )
                            webViewMap[activeTabId]?.reload()
                        }
                    }
                }
            }
        }
    }

    private func saveWebImageToPhotos(_ urlStr: String) {
        if urlStr.lowercased().hasPrefix("data:image/"),
           let commaIdx = urlStr.firstIndex(of: ",") {
            let b64 = String(urlStr[urlStr.index(after: commaIdx)...])
            if let data = Data(base64Encoded: b64, options: .ignoreUnknownCharacters),
               let img = UIImage(data: data) {
                UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
                toastMsg = "图片已保存到相册"
                return
            }
            toastMsg = "图片保存失败"
            return
        }
        guard let url = URL(string: urlStr) else {
            toastMsg = "图片地址无效"
            return
        }
        var req = URLRequest(url: url)
        if let ref = webViewMap[activeTabId]?.url?.absoluteString {
            req.setValue(ref, forHTTPHeaderField: "Referer")
        }
        URLSession.shared.dataTask(with: req) { data, _, _ in
            DispatchQueue.main.async {
                if let data, let img = UIImage(data: data) {
                    UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
                    toastMsg = "图片已保存到相册"
                } else {
                    toastMsg = "图片保存失败"
                }
            }
        }.resume()
    }

    private func openNewTab(url: String = blankTabURL) {
        let t = BrowserTabModel(id: UUID().uuidString, title: url == blankTabURL ? "起始页" : "加载中...", url: url)
        tabs.append(t)
        activeTabId = t.id
        urlInput = url == blankTabURL ? "" : url
        canGoBack = false
        canGoForward = false
        isLoading = false
        detectedVideoUrl = nil
        detectedVideos = []
        showTabsSheet = false
    }

    private func closeTab(_ id: String) {
        webViewMap[id]?.stopLoading()
        webViewMap[id]?.removeFromSuperview()
        webViewMap.removeValue(forKey: id)
        coordinators.removeValue(forKey: id)
        if tabs.count <= 1 {
            let fresh = BrowserTabModel(id: UUID().uuidString, title: "起始页", url: blankTabURL)
            tabs = [fresh]
            activeTabId = fresh.id
            urlInput = ""
        } else {
            tabs.removeAll { $0.id == id }
            if activeTabId == id, let first = tabs.first {
                activeTabId = first.id
                urlInput = first.url == blankTabURL ? "" : first.url
            }
        }
    }

    private func loadHistory() {
        let cutoff = Date().timeIntervalSince1970 - 14 * 86400
        if let d = UserDefaults.standard.data(forKey: historyKey),
           let h = try? JSONDecoder().decode([HistoryModel].self, from: d) {
            history = h.filter { $0.visitedAt >= cutoff }
        }
    }

    private func recordHistory(title: String, url: String) {
        let cutoff = Date().timeIntervalSince1970 - 14 * 86400
        history.removeAll { $0.url == url || $0.visitedAt < cutoff }
        history.insert(HistoryModel(title: title, url: url, visitedAt: Date().timeIntervalSince1970), at: 0)
        if history.count > 500 { history = Array(history.prefix(500)) }
        if let d = try? JSONEncoder().encode(history) {
            UserDefaults.standard.set(d, forKey: historyKey)
        }
    }

    private func displayHost(from urlStr: String) -> String {
        guard let u = URL(string: urlStr), let host = u.host, !host.isEmpty else {
            return urlStr
        }
        return host.hasPrefix("www.") ? String(host.dropFirst(4)) : host
    }

    private func favoriteGradient(for name: String) -> LinearGradient {
        let palette: [[Color]] = [
            [Color(red: 0.16, green: 0.56, blue: 0.98), Color(red: 0.05, green: 0.36, blue: 0.88)],
            [Color(red: 0.48, green: 0.38, blue: 0.96), Color(red: 0.30, green: 0.22, blue: 0.78)],
            [Color(red: 0.18, green: 0.74, blue: 0.48), Color(red: 0.08, green: 0.54, blue: 0.34)],
            [Color(red: 0.96, green: 0.52, blue: 0.20), Color(red: 0.84, green: 0.36, blue: 0.10)],
            [Color(red: 0.92, green: 0.30, blue: 0.52), Color(red: 0.74, green: 0.16, blue: 0.36)],
            [Color(red: 0.14, green: 0.68, blue: 0.84), Color(red: 0.06, green: 0.48, blue: 0.68)]
        ]
        let idx = abs(name.hashValue) % palette.count
        return LinearGradient(colors: palette[idx], startPoint: .topLeading, endPoint: .bottomTrailing)
    }


    private func presentSystemShareSheet(for url: URL) {
        DispatchQueue.main.async {
            guard let scene = UIApplication.shared.connectedScenes
                .compactMap({ $0 as? UIWindowScene })
                .first(where: { $0.activationState == .foregroundActive }) ?? UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first,
                  let root = scene.windows.first(where: { $0.isKeyWindow })?.rootViewController ?? scene.windows.first?.rootViewController else {
                return
            }
            var topVC = root
            while let presented = topVC.presentedViewController {
                topVC = presented
            }
            let avc = UIActivityViewController(activityItems: [url], applicationActivities: nil)
            if let pop = avc.popoverPresentationController {
                pop.sourceView = topVC.view
                pop.sourceRect = CGRect(x: topVC.view.bounds.midX, y: topVC.view.bounds.midY, width: 1, height: 1)
                pop.permittedArrowDirections = []
            }
            topVC.present(avc, animated: true)
        }
    }

    private func formatHistoryDate(_ ts: TimeInterval) -> String {
        let f = DateFormatter()
        f.timeZone = TimeZone.current
        f.dateFormat = "MM-dd HH:mm"
        return f.string(from: Date(timeIntervalSince1970: ts))
    }

    // MARK: - Downloads Sheet
    private var downloadsSheet: some View {
        NavigationStack {
            List {
                if downloadManager.items.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: "arrow.down.doc")
                            .font(.system(size: 32))
                            .foregroundColor(.secondary)
                        Text("暂无下载内容")
                            .font(.system(size: 14, weight: .semibold))
                        Text("网页中点击下载或输入直链下载；.ipa 文件完成后会自动同步到「IPA管理 → 未签名」")
                            .font(.system(size: 12))
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 28)
                } else {
                    ForEach(downloadManager.items) { item in
                        VStack(alignment: .leading, spacing: 8) {
                            HStack(spacing: 10) {
                                Image(systemName: item.fileName.lowercased().hasSuffix(".ipa") ? "shippingbox.fill" : "doc.fill")
                                    .font(.system(size: 20))
                                    .foregroundColor(item.fileName.lowercased().hasSuffix(".ipa") ? .accentColor : .secondary)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.fileName)
                                        .font(.system(size: 14.5, weight: .semibold))
                                        .lineLimit(1)
                                    HStack(spacing: 6) {
                                        if item.status == .downloading {
                                            Text(item.totalBytes > 0
                                                 ? "\(ByteCountFormatter.string(fromByteCount: item.downloadedBytes, countStyle: .file)) / \(ByteCountFormatter.string(fromByteCount: item.totalBytes, countStyle: .file))"
                                                 : ByteCountFormatter.string(fromByteCount: item.downloadedBytes, countStyle: .file))
                                        } else if item.status == .completed {
                                            Text(ByteCountFormatter.string(fromByteCount: item.downloadedBytes, countStyle: .file))
                                        } else {
                                            Text(item.errorMessage ?? "下载失败")
                                                .foregroundColor(.red)
                                        }

                                    }
                                    .font(.system(size: 11.5))
                                    .foregroundColor(.secondary)
                                }
                                Spacer()
                            }
                            .contentShape(Rectangle())
                            .onTapGesture {
                                if item.status == .completed, let localURL = downloadManager.localFileURL(for: item) {
                                    presentSystemShareSheet(for: localURL)
                                }
                            }

                            if item.status == .downloading {
                                ProgressView(value: item.progress)
                            } else if item.status == .completed {
                                HStack(spacing: 10) {

                                    if let localURL = downloadManager.localFileURL(for: item) {
                                        Button {
                                            presentSystemShareSheet(for: localURL)
                                        } label: {
                                            Label("打开 / 分享", systemImage: "square.and.arrow.up")
                                                .font(.system(size: 12, weight: .medium))
                                        }
                                        .buttonStyle(.bordered)
                                    }
                                }
                            } else if item.status == .failed {
                                Button("重试") {
                                    downloadManager.deleteItem(item)
                                    downloadManager.startDownload(urlStr: item.sourceUrl, suggestedName: item.fileName)
                                }
                                .font(.system(size: 12, weight: .semibold))
                                .buttonStyle(.bordered)
                            }
                        }
                        .padding(.vertical, 4)
                    }
                    .onDelete { offsets in
                        for idx in offsets {
                            downloadManager.deleteItem(downloadManager.items[idx])
                        }
                    }
                }
            }
            .listStyle(.insetGrouped)
            .navigationTitle("下载管理")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    HStack(spacing: 12) {
                        Button {
                            newDownloadUrlInput = ""
                            showNewDownloadAlert = true
                        } label: {
                            Image(systemName: "plus")
                        }
                        if downloadManager.items.contains(where: { $0.status != .downloading }) {
                            Button("清空") {
                                downloadManager.clearCompleted()
                            }
                        }
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showDownloadsSheet = false }
                }
            }
        }
    }
}

private struct BrowserShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}


private struct BrowserDownloadConfirmSheet: View {
    let prompt: PendingBrowserDownload
    let defaultDirPath: String
    let onConfirm: (String, URL?, String) -> Void
    let onCancel: () -> Void

    @State private var fileName: String = ""
    @State private var dirPath: String = ""
    @State private var pickedDirURL: URL? = nil
    @State private var showFolderPicker = false

    var body: some View {
        NavigationStack {
            Form {
                Section("文件名称") {
                    TextField("输入保存的文件名", text: $fileName)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                }

                Section("保存目录") {
                    HStack(spacing: 8) {
                        TextField("输入或选择保存目录", text: $dirPath)
                            .autocapitalization(.none)
                            .disableAutocorrection(true)
                            .onChange(of: dirPath) { _, newVal in
                                if let picked = pickedDirURL, newVal != picked.lastPathComponent {
                                    pickedDirURL = nil
                                }
                            }
                        Button {
                            showFolderPicker = true
                        } label: {
                            Label("选择", systemImage: "folder")
                                .font(.system(size: 13, weight: .semibold))
                        }
                        .buttonStyle(.bordered)
                    }
                }
            }
            .navigationTitle("确认下载")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { onCancel() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("开始下载") {
                        let finalName = fileName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                            ? prompt.fileName
                            : fileName.trimmingCharacters(in: .whitespacesAndNewlines)
                        onConfirm(finalName, pickedDirURL, dirPath.trimmingCharacters(in: .whitespacesAndNewlines))
                    }
                }
            }
            .onAppear {
                fileName = prompt.fileName
                dirPath = defaultDirPath
            }
            .sheet(isPresented: $showFolderPicker) {
                BrowserFolderPickerView { url in
                    pickedDirURL = url
                    dirPath = url.lastPathComponent
                }
            }
        }
        .presentationDetents([.medium])
    }
}

private struct BrowserFolderPickerView: UIViewControllerRepresentable {
    let onPick: (URL) -> Void
    @Environment(\.dismiss) private var dismiss

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIViewController(context: Context) -> UIDocumentPickerViewController {
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: [.folder], asCopy: false)
        picker.allowsMultipleSelection = false
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIDocumentPickerViewController, context: Context) {}

    final class Coordinator: NSObject, UIDocumentPickerDelegate {
        private let parent: BrowserFolderPickerView
        init(_ parent: BrowserFolderPickerView) { self.parent = parent }

        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            if let first = urls.first {
                parent.onPick(first)
            }
            parent.dismiss()
        }

        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
            parent.dismiss()
        }
    }
}
