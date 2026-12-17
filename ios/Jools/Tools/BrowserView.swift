import SwiftUI
import UIKit
import UniformTypeIdentifiers
import WebKit

private let blankTabURL = "about:blank"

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
    var onOpenNovelBookshelf: (() -> Void)? = nil
    var onOpenDownloader: (() -> Void)? = nil
    @Environment(\.dismiss) private var dismiss

    @State private var tabs: [BrowserTabModel] = []
    @State private var activeTabId: String = ""
    @State private var webViewMap: [String: WKWebView] = [:]
    @State private var coordinators: [String: BrowserWebCoordinator] = [:]

    @State private var urlInput: String = ""
    @State private var isEditingAddress = false
    @State private var hasTypedInAddress = false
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
    @State private var activeNovelBookTitle: String = "小说阅读"
    @State private var activeNovelChapter: NovelChapterData? = nil
    @State private var activeNovelToc: [LegadoTocChapter] = []
    @State private var detectedNovelChapter: NovelChapterData? = nil
    @State private var detectedNovelToc: [LegadoTocChapter] = []
    @State private var detectedNovelBookTitle: String = ""
    @State private var showNovelBookshelf = false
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
    @State private var downloadStartedBanner: String?
    @State private var downloadBannerTask: DispatchWorkItem?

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
                                .onChange(of: geo.size) { _ in webViewFrame = geo.frame(in: .named("browserRoot")) }
                        }
                    )

                    if isBlank {
                        safariStartPage
                    }

                    // 地址输入实时联想浮层
                    if isEditingAddress && hasTypedInAddress && !urlInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        suggestionsOverlay
                    }

                    if let _ = downloadStartedBanner {
                        downloadStartedBannerView()
                    }

                    if let banner = undoBlockedBanner {
                        undoBlockedBannerView(banner: banner)
                    }

                    if detectedNovelChapter != nil && !isBlank {
                        floatingNovelReadButton
                            .zIndex(40)
                            .transition(.scale.combined(with: .opacity))
                    }

                    if (detectedVideoUrl != nil || !detectedVideos.isEmpty) && !isBlank {
                        floatingVideoPlayButton
                            .zIndex(40)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                // Safari 底部悬浮胶囊地址栏 + 5 键工具栏
                safariBottomChrome(currentUrl: currentUrl, isBlank: isBlank)
            }

            if let vUrl = activeVideoUrl {
                BuiltInVideoPlayerView(
                    videoUrl: vUrl,
                    pageTitle: {
                        let cand = activeVideoTitle.trimmingCharacters(in: .whitespacesAndNewlines)
                        let lower = cand.lowercased()
                        let isGeneric = cand.isEmpty || lower == "video" || lower == "play" || lower == "player" || cand.hasPrefix("视频") || lower.hasSuffix(".m3u8") || lower.hasSuffix(".mp4")
                        return isGeneric ? (activeTab?.title ?? cand) : cand
                    }(),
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
        .sheet(isPresented: $showVideoPickerSheet) { videoPickerSheet }
        .fullScreenCover(item: $activeNovelChapter) { ch in
            NovelReaderView(
                initialBookTitle: activeNovelBookTitle,
                initialChapter: ch,
                initialToc: activeNovelToc,
                onOpenWebPage: { target in
                    activeNovelChapter = nil
                    if let u = URL(string: target), target.hasPrefix("http") {
                        webViewMap[activeTabId]?.load(URLRequest(url: u))
                    }
                },
                onWebViewLoadChapter: { targetUrl, direction, onResult in
                    guard let wv = webViewMap[activeTabId] else {
                        onResult(nil, [])
                        return
                    }
                    let prevUrl = wv.url?.absoluteString ?? ""
                    if let t = targetUrl, let u = URL(string: t) {
                        wv.load(URLRequest(url: u))
                    } else {
                        let dirKey = (direction == "prev") ? "prev" : "next"
                        let clickJs = """
                        (function() {
                            var dir = '\(dirKey)';
                            var re = dir === 'prev'
                                ? /(上一章|上一页|上章|上一节|prev|previous)/i
                                : /(下一章|下一页|下章|下一节|next)/i;
                            var opp = dir === 'prev' ? /下一/ : /上一/;
                            var els = document.querySelectorAll('a, button, [role="button"], span, div');
                            for (var i = 0; i < els.length; i++) {
                                var el = els[i];
                                if (el.children.length > 3) continue;
                                var t = (el.innerText || el.textContent || '').trim();
                                if (t.length > 0 && t.length <= 16 && re.test(t) && !opp.test(t)) {
                                    el.click();
                                    return 'clicked';
                                }
                            }
                            return 'none';
                        })();
                        """
                        wv.evaluateJavaScript(clickJs, completionHandler: nil)
                    }
                    Task { @MainActor in
                        var extractedCh: NovelChapterData? = nil
                        var extractedToc: [LegadoTocChapter] = []
                        for attempt in 0..<12 {
                            try? await Task.sleep(nanoseconds: attempt == 0 ? 700_000_000 : 450_000_000)
                            let curUrl = wv.url?.absoluteString ?? ""
                            if targetUrl != nil || curUrl != prevUrl || attempt >= 3 {
                                let raw: String? = await withCheckedContinuation { cont in
                                    wv.evaluateJavaScript(NovelReaderManager.shared.extractNovelJS) { res, _ in
                                        cont.resume(returning: res as? String)
                                    }
                                }
                                if let raw = raw,
                                   let parsed = NovelReaderManager.shared.parseExtracted(jsonString: raw),
                                   (parsed.chapter.url != ch.url || parsed.chapter.paragraphs.first != ch.paragraphs.first) {
                                    extractedCh = parsed.chapter
                                    extractedToc = NovelReaderManager.shared.parseInlineToc(jsonString: raw)
                                    break
                                }
                            }
                        }
                        onResult(extractedCh, extractedToc)
                    }
                },
                onWebViewLoadToc: { tocUrl, onResult in
                    guard let wv = webViewMap[activeTabId] else {
                        onResult([])
                        return
                    }
                    let savedUrl = wv.url?.absoluteString ?? ""
                    let navigatedToToc: Bool = {
                        if let t = tocUrl, !t.isEmpty, t != savedUrl, let u = URL(string: t) {
                            wv.load(URLRequest(url: u))
                            return true
                        }
                        return false
                    }()
                    if !navigatedToToc {
                        let clickTocJs = """
                        (function() {
                            var re = /(^目录$|章节目录|章节列表|返回目录|全部章节|查看目录|回目录)/;
                            var els = document.querySelectorAll('a, button, [role="button"], span, div');
                            for (var i = 0; i < els.length; i++) {
                                var el = els[i];
                                if (el.children.length > 3) continue;
                                var t = (el.innerText || el.textContent || '').trim();
                                if (t.length > 0 && t.length <= 14 && re.test(t)) {
                                    el.click();
                                    try { el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })); } catch (e) {}
                                    return 'clicked';
                                }
                            }
                            return 'none';
                        })();
                        """
                        wv.evaluateJavaScript(clickTocJs, completionHandler: nil)
                    }
                    Task { @MainActor in
                        if navigatedToToc, let tUrl = tocUrl {
                            let targetNorm = tUrl.split(separator: "#").first.map(String.init)?.trimmingCharacters(in: CharacterSet(charactersIn: "/")) ?? tUrl
                            let savedNorm = savedUrl.split(separator: "#").first.map(String.init)?.trimmingCharacters(in: CharacterSet(charactersIn: "/")) ?? savedUrl
                            for _ in 0..<20 {
                                try? await Task.sleep(nanoseconds: 400_000_000)
                                let readyRaw: String? = await withCheckedContinuation { cont in
                                    wv.evaluateJavaScript("(function(){return JSON.stringify({u:location.href||'',r:document.readyState||''});})();") { res, _ in
                                        cont.resume(returning: res as? String)
                                    }
                                }
                                if let readyRaw = readyRaw,
                                   let d = readyRaw.data(using: .utf8),
                                   let o = try? JSONSerialization.jsonObject(with: d) as? [String: Any] {
                                    let cu = ((o["u"] as? String) ?? "").split(separator: "#").first.map(String.init)?.trimmingCharacters(in: CharacterSet(charactersIn: "/")) ?? ""
                                    let r = (o["r"] as? String) ?? ""
                                    if r == "complete" && (cu == targetNorm || cu != savedNorm) { break }
                                }
                            }
                        }
                        let extractTocJs = #"""
                        (function() {
                            var jsonOut = [];
                            var seenJson = {};
                            function addJsonList(list) {
                                if (!Array.isArray(list)) return;
                                list.forEach(function(vol) {
                                    var arr = Array.isArray(vol) ? vol : [vol];
                                    arr.forEach(function(it) {
                                        if (it && it.itemId && it.title) {
                                            var u = location.origin + '/reader/' + it.itemId;
                                            if (!seenJson[u]) { seenJson[u] = true; jsonOut.push({ title: String(it.title), url: u }); }
                                        }
                                    });
                                });
                            }
                            try {
                                var st = window.__INITIAL_STATE__ || null;
                                if (st) {
                                    if (st.reader) { addJsonList(st.reader.chapterListWithVolume); addJsonList(st.reader.chapterList); }
                                    if (st.page) { addJsonList(st.page.chapterListWithVolume); addJsonList(st.page.chapterList); }
                                    if (st.directory) { addJsonList(st.directory.chapterListWithVolume); addJsonList(st.directory.chapterList); }
                                }
                            } catch (e) {}
                            var domOut = [];
                            var seenDom = {};
                            var navEx = /^(首页|主页|书架|登录|注册|返回|上一页|下一页|开始阅读|TXT下载|加入书架|升序|降序|正序|倒序|查看更多|加载更多|展开全部|最新章节)$/;
                            var chapRe = /(第[\s\d零〇一二三四五六七八九十百千万两]+[章节回卷话]|^Chapter\s+\d+|前言|序言|序章|楔子|引子|尾声|后记|番外|终章|\/reader\/|\/chapter)/i;
                            var links = document.querySelectorAll('a[href]');
                            for (var i = 0; i < links.length && domOut.length < 5000; i++) {
                                var a = links[i];
                                var href = a.href || '';
                                var t = (a.innerText || a.textContent || '').replace(/\s+/g, ' ').trim();
                                if (!href || href.indexOf('javascript:') === 0 || !t || t.length > 60 || navEx.test(t)) continue;
                                if (chapRe.test(t + ' ' + href)) {
                                    if (!seenDom[href]) { seenDom[href] = true; domOut.push({ title: t, url: href }); }
                                }
                            }
                            return JSON.stringify(domOut.length > jsonOut.length ? domOut : jsonOut);
                        })();
                        """#
                        let clickLoadMoreJs = #"""
                        (function() {
                            var re = /(查看更多|加载更多|展开全部|显示更多|展开更多|查看全部|展开目录|加载全部|剩余章节|更多章节)/;
                            var els = document.querySelectorAll('a, button, [role="button"], div, span, p');
                            for (var i = els.length - 1; i >= 0; i--) {
                                var el = els[i];
                                if (el.children.length > 2) continue;
                                var rect = el.getBoundingClientRect();
                                if (rect.width === 0 || rect.height === 0) continue;
                                var t = (el.innerText || el.textContent || '').replace(/\s+/g, '').trim();
                                if (t.length >= 2 && t.length <= 16 && re.test(t) && !/(APP|下载|打开|客户端|登录|注册)/.test(t)) {
                                    el.scrollIntoView({ block: 'center' });
                                    el.click();
                                    try { el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })); } catch (e) {}
                                    return 'clicked:' + t;
                                }
                            }
                            return 'none';
                        })();
                        """#
                        if (wv.url?.absoluteString.lowercased().contains("fanqienovel.com") == true) ||
                           (tocUrl?.lowercased().contains("fanqienovel.com") == true) {
                            let fqJs = #"""
                            (function(){
                                try {
                                    var m = (location.href || '').match(/\/page\/(\d+)|[?&]bookId=(\d+)/i);
                                    if (m) return m[1] || m[2] || '';
                                    var st = window.__INITIAL_STATE__ || {};
                                    if (st.page && st.page.bookId) return String(st.page.bookId);
                                    if (st.reader && st.reader.chapterData && st.reader.chapterData.bookId) return String(st.reader.chapterData.bookId);
                                    if (st.reader && st.reader.bookId) return String(st.reader.bookId);
                                    var hm = (document.documentElement.innerHTML || '').match(/"(?:bookId|book_id)"\s*:\s*"?(\d{10,})"?/);
                                    return hm ? hm[1] : '';
                                } catch(e) { return ''; }
                            })();
                            """#
                            let fqRaw: String? = await withCheckedContinuation { cont in
                                wv.evaluateJavaScript(fqJs) { res, _ in
                                    cont.resume(returning: res as? String)
                                }
                            }
                            let bid = (fqRaw ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                            if !bid.isEmpty, bid.allSatisfy({ $0.isNumber }) {
                                let apiToc = await NovelReaderManager.shared.fetchToc(tocUrl: "https://fanqienovel.com/page/\(bid)", currentChapterUrl: savedUrl)
                                if !apiToc.isEmpty {
                                    let normApi = NovelReaderManager.shared.normalizeTocAscending(apiToc)
                                    activeNovelToc = normApi
                                    onResult(normApi)
                                    return
                                }
                            }
                        }
                        var found: [LegadoTocChapter] = []
                        var stableRounds = 0
                        for attempt in 0..<20 {
                            try? await Task.sleep(nanoseconds: attempt == 0 ? 700_000_000 : 550_000_000)
                            let raw: String? = await withCheckedContinuation { cont in
                                wv.evaluateJavaScript(extractTocJs) { res, _ in
                                    cont.resume(returning: res as? String)
                                }
                            }
                            var parsed: [LegadoTocChapter] = []
                            if let raw = raw,
                               let data = raw.data(using: .utf8),
                               let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] {
                                parsed = arr.compactMap { o in
                                    let t = NovelReaderManager.shared.decodeObfuscatedText((o["title"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                                    let u = ((o["url"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                                    guard !t.isEmpty, u.hasPrefix("http") else { return nil }
                                    return LegadoTocChapter(title: t, url: u)
                                }
                            }
                            let grew = parsed.count > found.count
                            if parsed.count >= found.count { found = parsed }
                            let clickedMore: String = await withCheckedContinuation { cont in
                                wv.evaluateJavaScript(clickLoadMoreJs) { res, _ in
                                    cont.resume(returning: (res as? String) ?? "")
                                }
                            }
                            let hasMoreBtn = clickedMore.contains("clicked:")
                            if !hasMoreBtn && found.count >= 3 {
                                stableRounds += 1
                                if stableRounds >= 2 { break }
                            } else if grew {
                                stableRounds = 0
                            }
                        }
                        found = NovelReaderManager.shared.normalizeTocAscending(found)
                        if !found.isEmpty { activeNovelToc = found }
                        onResult(found)
                    }
                },
                onClose: { activeNovelChapter = nil },
                onOpenBookshelf: { activeNovelChapter = nil; onOpenNovelBookshelf?() }
            )
        }
        .sheet(isPresented: $showNovelBookshelf) {
            NovelBookshelfView(
                onClose: { showNovelBookshelf = false },
                onOpenBook: { book, ch in
                    showNovelBookshelf = false
                    activeNovelBookTitle = book.bookTitle
                    activeNovelChapter = ch
                }
            )
        }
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
                    downloadBannerTask?.cancel()
                    downloadStartedBanner = finalName
                    let task = DispatchWorkItem { downloadStartedBanner = nil }
                    downloadBannerTask = task
                    DispatchQueue.main.asyncAfter(deadline: .now() + 4.5, execute: task)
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

    @ViewBuilder
    private func downloadStartedBannerView() -> some View {
        HStack(spacing: 12) {
            Image(systemName: "arrow.down.circle.fill")
                .font(.system(size: 14, weight: .semibold))
                .foregroundColor(.white)
            Text("已开始下载")
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(.white)
                .lineLimit(1)
            Spacer(minLength: 4)
            Button("点击查看") {
                downloadBannerTask?.cancel()
                downloadStartedBanner = nil
                if let onOpenDownloader {
                    onOpenDownloader()
                } else {
                    showDownloadsSheet = true
                }
            }
            .font(.system(size: 13, weight: .semibold))
            .foregroundColor(.accentColor)
            .lineLimit(1)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(Color.black.opacity(0.84))
        .cornerRadius(14)
        .shadow(color: .black.opacity(0.18), radius: 8, y: 4)
        .padding(.horizontal, 12)
        .padding(.bottom, 10)
        .transition(.move(edge: .bottom).combined(with: .opacity))
        .zIndex(45)
    }

    @ViewBuilder
    private func undoBlockedBannerView(banner: (host: String, selector: String)) -> some View {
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

    @ViewBuilder
    private var floatingNovelReadButton: some View {
        VStack {
            Spacer()
            HStack {
                Spacer()
                Button {
                    if let ch = detectedNovelChapter {
                        activeNovelBookTitle = detectedNovelBookTitle
                        activeNovelChapter = ch
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "book.pages")
                            .font(.system(size: 15, weight: .semibold))
                        Text("阅读模式")
                            .font(.system(size: 13, weight: .semibold))
                            .lineLimit(1)
                    }
                    .foregroundColor(.white)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(Color.accentColor)
                    .clipShape(Capsule())
                    .shadow(color: .black.opacity(0.25), radius: 6, y: 3)
                }
                .padding(.trailing, 14)
                .padding(.bottom, (detectedVideoUrl != nil || !detectedVideos.isEmpty) ? 70 : 14)
            }
        }
    }

    private var floatingVideoPlayButton: some View {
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

    @ViewBuilder
    private var videoPickerSheet: some View {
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
                        if let onOpenDownloader {
                            onOpenDownloader()
                        } else {
                            showDownloadsSheet = true
                        }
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
                        .onChange(of: urlInput) { _ in
                            if addressFocused && isEditingAddress {
                                hasTypedInAddress = true
                            }
                        }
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
                        hasTypedInAddress = false
                        isEditingAddress = false
                        addressFocused = false
                    }
                    .font(.system(size: 14, weight: .medium))
                    .foregroundColor(.accentColor)
                } else {
                    Button {
                        urlInput = isBlank ? "" : currentUrl
                        hasTypedInAddress = false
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

            // 6 键 Safari 工具栏（含主页键）
            HStack {
                Button { webViewMap[activeTabId]?.goBack() } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .medium))
                        .frame(width: 40, height: 32)
                }
                .disabled(!canGoBack)
                .opacity(canGoBack ? 1 : 0.35)

                Spacer()

                Button { webViewMap[activeTabId]?.goForward() } label: {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 18, weight: .medium))
                        .frame(width: 40, height: 32)
                }
                .disabled(!canGoForward)
                .opacity(canGoForward ? 1 : 0.35)

                Spacer()

                Button {
                    navigateTo(bookmarkManager.homeUrl)
                } label: {
                    Image(systemName: "house")
                        .font(.system(size: 17.5, weight: .medium))
                        .frame(width: 40, height: 32)
                }
                .accessibilityLabel("主页")

                Spacer()

                Button {
                    librarySegment = 0
                    showLibrarySheet = true
                } label: {
                    Image(systemName: "book")
                        .font(.system(size: 18, weight: .medium))
                        .frame(width: 40, height: 32)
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
            ScrollView {
                VStack(spacing: 16) {
                    // 快捷操作网格（4x2）
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 4), spacing: 12) {
                        menuQuickTile(
                            title: "刷新页面",
                            icon: "arrow.clockwise",
                            tint: .blue
                        ) {
                            showMenuSheet = false
                            webViewMap[activeTabId]?.reload()
                        }

                        menuQuickTile(
                            title: bookmarked ? "取消收藏" : "添加收藏",
                            icon: bookmarked ? "star.fill" : "star",
                            tint: .orange,
                            disabled: isBlank
                        ) {
                            let added = bookmarkManager.toggleBookmark(
                                name: activeTab?.title ?? "",
                                url: curUrl
                            )
                            toastMsg = added ? "已添加到个人收藏" : "已从书签移除"
                            showMenuSheet = false
                        }

                        menuQuickTile(
                            title: "下载管理",
                            icon: "arrow.down.circle",
                            tint: .teal,
                            badge: downloadManager.items.isEmpty ? nil : "\(downloadManager.items.count)"
                        ) {
                            showMenuSheet = false
                            if let onOpenDownloader {
                                onOpenDownloader()
                            } else {
                                showDownloadsSheet = true
                            }
                        }

                        VStack(spacing: 6) {
                            ZStack {
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .fill(Color.indigo.opacity(0.12))
                                    .frame(width: 52, height: 52)
                                Image(systemName: "book.pages")
                                    .font(.system(size: 20, weight: .semibold))
                                    .foregroundColor(.indigo)
                            }
                            Text("阅读模式")
                                .font(.system(size: 11.5, weight: .medium))
                                .foregroundColor(.primary)
                                .lineLimit(1)
                        }
                        .frame(maxWidth: .infinity)
                        .contentShape(Rectangle())
                        .onTapGesture {
                            showMenuSheet = false
                            guard let wv = webViewMap[activeTabId],
                                  let cur = tabs.first(where: { $0.id == activeTabId })?.url,
                                  cur != blankTabURL else {
                                toastMsg = "请先打开小说章节网页"
                                return
                            }
                            wv.evaluateJavaScript(NovelReaderManager.shared.extractNovelJS) { res, _ in
                                if let raw = res as? String,
                                   let parsed = NovelReaderManager.shared.parseExtracted(jsonString: raw) {
                                    activeNovelBookTitle = parsed.bookTitle
                                    activeNovelToc = NovelReaderManager.shared.parseInlineToc(jsonString: raw)
                                    activeNovelChapter = parsed.chapter
                                } else {
                                    toastMsg = "当前页面未检测到小说正文（长按可打开书架）"
                                }
                            }
                        }
                        .onLongPressGesture(minimumDuration: 0.45) {
                            showMenuSheet = false
                            activeNovelChapter = nil; onOpenNovelBookshelf?()
                        }

                        menuQuickTile(
                            title: "小说书架",
                            icon: "books.vertical",
                            tint: .purple
                        ) {
                            showMenuSheet = false
                            activeNovelChapter = nil; onOpenNovelBookshelf?()
                        }

                        menuQuickTile(
                            title: "拷贝网址",
                            icon: "doc.on.doc",
                            tint: .gray,
                            disabled: isBlank
                        ) {
                            UIPasteboard.general.string = curUrl
                            toastMsg = "已复制当前网址"
                            showMenuSheet = false
                        }

                        menuQuickTile(
                            title: "设为主页",
                            icon: "house.circle",
                            tint: .green,
                            disabled: isBlank
                        ) {
                            bookmarkManager.setHomeUrl(curUrl)
                            toastMsg = "已设为默认主页"
                            showMenuSheet = false
                        }

                        menuQuickTile(
                            title: "Safari打开",
                            icon: "safari",
                            tint: .cyan,
                            disabled: isBlank
                        ) {
                            if let u = URL(string: curUrl) { UIApplication.shared.open(u) }
                            showMenuSheet = false
                        }
                    }
                    .padding(14)
                    .background(Color(uiColor: .secondarySystemGroupedBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))

                    // 开关与工具
                    VStack(spacing: 0) {
                        Toggle(isOn: $adBlockEnabled) {
                            Label("广告与弹窗拦截", systemImage: "hand.raised")
                                .font(.system(size: 15))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 11)
                        .onChange(of: adBlockEnabled) { v in
                            UserDefaults.standard.set(v, forKey: "adblock_enabled")
                        }

                        Divider().padding(.leading, 46)

                        Toggle(isOn: $proxyManager.enabled) {
                            VStack(alignment: .leading, spacing: 2) {
                                Label("应用内代理", systemImage: "network")
                                    .font(.system(size: 15))
                                Text(proxyManager.statusMessage)
                                    .font(.system(size: 11.5))
                                    .foregroundColor(.secondary)
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)

                        Divider().padding(.leading, 46)

                        Button {
                            showMenuSheet = false
                            librarySegment = 0
                            showLibrarySheet = true
                        } label: {
                            HStack {
                                Label("书签", systemImage: "bookmark")
                                    .font(.system(size: 15))
                                Spacer()
                                Text("\(bookmarkManager.bookmarks.count)")
                                    .font(.system(size: 12.5))
                                    .foregroundColor(.secondary)
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(.secondary)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 12)
                            .contentShape(Rectangle())
                        }
                        .foregroundColor(.primary)

                        Divider().padding(.leading, 46)

                        Button {
                            showMenuSheet = false
                            extractedCookiesText = nil
                            showDevToolsSheet = true
                        } label: {
                            HStack {
                                Label("开发者工具", systemImage: "chevron.left.forwardslash.chevron.right")
                                    .font(.system(size: 15))
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(.secondary)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 12)
                            .contentShape(Rectangle())
                        }
                        .foregroundColor(.primary)

                        Divider().padding(.leading, 46)

                        Button {
                            showMenuSheet = false
                            blockedRecordsVersion += 1
                            showBlockedAdsSheet = true
                        } label: {
                            HStack {
                                Label("已屏蔽元素记录", systemImage: "eye.slash")
                                    .font(.system(size: 15))
                                Spacer()
                                Text("\(JoolsAdBlockSelectorStore.allRecords().count)")
                                    .font(.system(size: 12.5))
                                    .foregroundColor(.secondary)
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(.secondary)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 12)
                            .contentShape(Rectangle())
                        }
                        .foregroundColor(.primary)
                    }
                    .background(Color(uiColor: .secondarySystemGroupedBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))

                    Button(role: .destructive) {
                        showMenuSheet = false
                        saveLastVisited()
                        dismiss()
                    } label: {
                        Label("退出浏览器返回工具箱", systemImage: "xmark.circle")
                            .font(.system(size: 15, weight: .semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background(Color.red.opacity(0.10))
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                }
                .padding(16)
            }
            .background(Color(uiColor: .systemGroupedBackground))
            .navigationTitle("浏览器菜单")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showMenuSheet = false }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    @ViewBuilder
    private func menuQuickTile(
        title: String,
        icon: String,
        tint: Color,
        badge: String? = nil,
        disabled: Bool = false,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            VStack(spacing: 6) {
                ZStack(alignment: .topTrailing) {
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(tint.opacity(0.12))
                        .frame(width: 52, height: 52)
                    Image(systemName: icon)
                        .font(.system(size: 20, weight: .semibold))
                        .foregroundColor(tint)
                        .frame(width: 52, height: 52)
                    if let badge {
                        Text(badge)
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1.5)
                            .background(Color.red)
                            .clipShape(Capsule())
                            .offset(x: 4, y: -4)
                    }
                }
                Text(title)
                    .font(.system(size: 11.5, weight: .medium))
                    .foregroundColor(.primary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
            }
            .frame(maxWidth: .infinity)
            .opacity(disabled ? 0.4 : 1.0)
        }
        .buttonStyle(.plain)
        .disabled(disabled)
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
          function injectStyle(){
            try {
              var cs = document.createElement('style');
              cs.textContent = 'a, img { -webkit-touch-callout: none !important; }';
              (document.head || document.documentElement).appendChild(cs);
            } catch(e){}
          }
          if(document.documentElement) injectStyle();
          else document.addEventListener('DOMContentLoaded', injectStyle, {once:true});

          function getRect(el) {
            try {
              var r = el.getBoundingClientRect();
              var vw = window.innerWidth || document.documentElement.clientWidth || 1;
              var vh = window.innerHeight || document.documentElement.clientHeight || 1;
              var inVp = r.width > 20 && r.height > 20 && r.bottom > 0 && r.top < vh && r.right > 0 && r.left < vw;
              return { inVp: !!inVp, cx: (r.left + r.width / 2) / vw, cy: (r.top + r.height / 2) / vh };
            } catch(e) { return { inVp: false, cx: 0.5, cy: 0.36 }; }
          }
          function postVideo(s, el){
            try{
              if(!s || s.indexOf('http')!==0) return;
              var rc = el ? getRect(el) : {inVp:false, cx:0.5, cy:0.36};
              window.webkit.messageHandlers.joolsVideo.postMessage({
                src:s,
                title:document.title||'',
                duration:(el && isFinite(el.duration) && el.duration>0) ? el.duration : 0,
                width:(el && el.videoWidth) ? el.videoWidth : 0,
                height:(el && el.videoHeight) ? el.videoHeight : 0,
                inVp:rc.inVp, cx:rc.cx, cy:rc.cy
              });
            }catch(e){}
          }
          function resolveVideoSrc(v){
            var s = v.currentSrc || v.src || '';
            if(s && s.indexOf('http')===0) return s;
            var srcs = v.querySelectorAll('source');
            for(var j=0;j<srcs.length;j++){
              var ss = srcs[j].src || srcs[j].getAttribute('src') || '';
              if(ss && ss.indexOf('http')===0) return ss;
            }
            return '';
          }
          function isMediaStreamUrl(u){
            if(!u || typeof u !== 'string' || u.indexOf('http')!==0) return false;
            var low = u.split('?')[0].toLowerCase();
            return /\.(m3u8|mp4|m4v|mov|webm|flv|mpd)(\$|\?|#)/.test(low) || low.endsWith('.m3u8') || low.endsWith('.mp4');
          }
          var origPlay = HTMLMediaElement.prototype.play;
          HTMLMediaElement.prototype.play = function(){
            postVideo(resolveVideoSrc(this), this);
            return origPlay.apply(this, arguments);
          };
          if(window.fetch){
            var origFetch = window.fetch;
            window.fetch = function(input){
              try{
                var u = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                if(isMediaStreamUrl(u)) postVideo(u, document.querySelector('video'));
              }catch(e){}
              return origFetch.apply(this, arguments);
            };
          }
          if(window.XMLHttpRequest){
            var origOpen = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(method, url){
              try{
                if(typeof url === 'string'){
                  var abs = new URL(url, location.href).href;
                  if(isMediaStreamUrl(abs)) postVideo(abs, document.querySelector('video'));
                }
              }catch(e){}
              return origOpen.apply(this, arguments);
            };
          }
          function scanIosVideos(){
            try{
              var vids = document.querySelectorAll('video');
              for(var i=0;i<vids.length;i++){
                var s = resolveVideoSrc(vids[i]);
                if(s) postVideo(s, vids[i]);
              }
            }catch(e){}
          }
          document.addEventListener('play', function(e){
            if(e.target && e.target.tagName === 'VIDEO') postVideo(resolveVideoSrc(e.target), e.target);
          }, true);
          document.addEventListener('loadedmetadata', function(e){
            if(e.target && e.target.tagName === 'VIDEO') postVideo(resolveVideoSrc(e.target), e.target);
          }, true);
          document.addEventListener('DOMContentLoaded', scanIosVideos);
          window.addEventListener('load', scanIosVideos);
          setTimeout(scanIosVideos, 1000);
          setTimeout(scanIosVideos, 2500);
          setInterval(scanIosVideos, 3000);
        })();
        """#
        let script = WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: false)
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
                        if loading {
                            detectedNovelChapter = nil
                            detectedNovelBookTitle = ""
                        }
                        if let u, u != blankTabURL {
                            if !isEditingAddress { urlInput = u }
                            UserDefaults.standard.set(u, forKey: lastUrlKey)
                            if !loading {
                                recordHistory(title: t ?? u, url: u)
                                if let wv = webViewMap[tid] {
                                    wv.evaluateJavaScript(NovelReaderManager.shared.extractNovelJS) { res, _ in
                                        if let raw = res as? String,
                                           let parsed = NovelReaderManager.shared.parseExtracted(jsonString: raw) {
                                            let ch = parsed.chapter
                                            let totalLen = ch.paragraphs.reduce(0) { $0 + $1.count }
                                            let isChapTitle = ch.title.range(of: "^第?\\s*[\\d零一二三四五六七八九十百千万两]+\\s*[章节回话]", options: .regularExpression) != nil
                                            let isNovelSite = ch.prevUrl != nil || ch.nextUrl != nil || ch.tocUrl != nil || isChapTitle || totalLen >= 600
                                            DispatchQueue.main.async {
                                                if tid == activeTabId && isNovelSite {
                                                    detectedNovelBookTitle = parsed.bookTitle
                                                    detectedNovelToc = NovelReaderManager.shared.parseInlineToc(jsonString: raw)
                                                    detectedNovelChapter = ch
                                                } else if tid == activeTabId {
                                                    detectedNovelChapter = nil
                                                }
                                            }
                                        } else {
                                            DispatchQueue.main.async {
                                                if tid == activeTabId { detectedNovelChapter = nil }
                                            }
                                        }
                                    }
                                }
                            }
                        } else if !loading {
                            detectedNovelChapter = nil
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
        detectedNovelChapter = nil
        detectedNovelBookTitle = ""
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
                    VStack(spacing: 10) {
                        Image(systemName: "eye.slash")
                            .font(.system(size: 36))
                            .foregroundColor(.secondary)
                        Text("暂无屏蔽记录")
                            .font(.system(size: 16, weight: .semibold))
                        Text("长按网页中的广告元素并选择“屏蔽该则广告”后，记录会保存在这里。")
                            .font(.system(size: 13))
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 24)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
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
        detectedNovelChapter = nil
        detectedNovelBookTitle = ""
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
                                FilePreviewThumbnail(
                                    fileName: item.fileName,
                                    localURL: downloadManager.localFileURL(for: item),
                                    size: 36,
                                    cornerRadius: 8,
                                    isFailed: item.status == .failed
                                )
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
                            .onChange(of: dirPath) { newVal in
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
                JoolsFolderPickerView { url in
                    showFolderPicker = false
                    if let url {
                        pickedDirURL = url
                        dirPath = url.lastPathComponent
                    }
                }
            }
        }
        .presentationDetents([.medium])
    }
}




struct JoolsFolderPickerView: UIViewControllerRepresentable {
    let onComplete: (URL?) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onComplete: onComplete) }

    func makeUIViewController(context: Context) -> UIDocumentPickerViewController {
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: [.folder], asCopy: false)
        picker.allowsMultipleSelection = false
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIDocumentPickerViewController, context: Context) {}

    final class Coordinator: NSObject, UIDocumentPickerDelegate {
        let onComplete: (URL?) -> Void
        init(onComplete: @escaping (URL?) -> Void) { self.onComplete = onComplete }

        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            onComplete(urls.first)
        }

        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
            onComplete(nil)
        }
    }
}
