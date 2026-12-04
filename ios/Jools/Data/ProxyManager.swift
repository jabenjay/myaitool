import Foundation

enum ProxyProtocolType: String, Codable, CaseIterable, Identifiable {
    case http = "HTTP"
    case socks = "SOCKS5"
    var id: String { rawValue }
}

struct ProxyNodeItem: Identifiable, Codable, Equatable {
    var id: String = UUID().uuidString
    var name: String
    var host: String
    var port: Int
    var protocolType: ProxyProtocolType = .http
}

@MainActor
final class ProxyManager: ObservableObject {
    static let shared = ProxyManager()
    private let defaults = UserDefaults.standard
    private let nodesKey = "proxy_nodes_json"
    private let selectedIdKey = "proxy_selected_id"
    private let enabledKey = "proxy_enabled"

    @Published var enabled: Bool {
        didSet { defaults.set(enabled, forKey: enabledKey) }
    }
    @Published var nodes: [ProxyNodeItem] {
        didSet { saveNodes() }
    }
    @Published var selectedId: String? {
        didSet { defaults.set(selectedId, forKey: selectedIdKey) }
    }
    @Published var latencies: [String: Int] = [:]

    var selectedNode: ProxyNodeItem? {
        nodes.first { $0.id == selectedId }
    }

    var statusMessage: String {
        if !enabled { return "未开启代理" }
        if let n = selectedNode { return "已启用: \(n.name) (\(n.host):\(n.port))" }
        return "已启用（未选节点）"
    }

    private init() {
        self.enabled = defaults.bool(forKey: enabledKey)
        self.selectedId = defaults.string(forKey: selectedIdKey)
        if let data = defaults.data(forKey: nodesKey),
           let decoded = try? JSONDecoder().decode([ProxyNodeItem].self, from: data) {
            self.nodes = decoded
        } else {
            self.nodes = []
        }
    }

    private func saveNodes() {
        if let data = try? JSONEncoder().encode(nodes) {
            defaults.set(data, forKey: nodesKey)
        }
    }

    func addNode(_ node: ProxyNodeItem) {
        nodes.append(node)
        if selectedId == nil { selectedId = node.id }
    }

    func deleteNode(id: String) {
        nodes.removeAll { $0.id == id }
        if selectedId == id { selectedId = nodes.first?.id }
    }

    func testNode(_ node: ProxyNodeItem) {
        Task {
            let start = Date()
            let config = URLSessionConfiguration.ephemeral
            config.timeoutIntervalForRequest = 6
            if node.protocolType == .http {
                config.connectionProxyDictionary = [
                    kCFNetworkProxiesHTTPEnable as String: 1,
                    kCFNetworkProxiesHTTPProxy as String: node.host,
                    kCFNetworkProxiesHTTPPort as String: node.port,
                    "HTTPSEnable": 1,
                    "HTTPSProxy": node.host,
                    "HTTPSPort": node.port
                ]
            } else {
                config.connectionProxyDictionary = [
                    "SOCKSEnable": 1,
                    "SOCKSProxy": node.host,
                    "SOCKSPort": node.port
                ]
            }
            let session = URLSession(configuration: config)
            if let u = URL(string: "https://www.google.com/generate_204"),
               let (_, resp) = try? await session.data(from: u),
               let http = resp as? HTTPURLResponse, (200...399).contains(http.statusCode) {
                let ms = Int(Date().timeIntervalSince(start) * 1000)
                latencies[node.id] = ms
            } else {
                latencies[node.id] = -1
            }
        }
    }

    func activeConnectionProxyDictionary() -> [AnyHashable: Any]? {
        guard enabled, let node = selectedNode else { return nil }
        if node.protocolType == .http {
            return [
                kCFNetworkProxiesHTTPEnable as String: 1,
                kCFNetworkProxiesHTTPProxy as String: node.host,
                kCFNetworkProxiesHTTPPort as String: node.port,
                "HTTPSEnable": 1,
                "HTTPSProxy": node.host,
                "HTTPSPort": node.port
            ]
        } else {
            return [
                "SOCKSEnable": 1,
                "SOCKSProxy": node.host,
                "SOCKSPort": node.port
            ]
        }
    }

    nonisolated static func makeDownloadSession(
        proxyDict: [AnyHashable: Any]? = nil,
        timeoutSec: TimeInterval = 15,
        resourceTimeoutSec: TimeInterval = 3600
    ) -> URLSession {
        let cfg = URLSessionConfiguration.default
        cfg.httpMaximumConnectionsPerHost = 32
        cfg.httpShouldUsePipelining = true
        cfg.networkServiceType = .responsiveData
        cfg.urlCache = nil
        cfg.waitsForConnectivity = false
        cfg.allowsCellularAccess = true
        cfg.allowsExpensiveNetworkAccess = true
        cfg.allowsConstrainedNetworkAccess = true
        cfg.timeoutIntervalForRequest = timeoutSec
        cfg.timeoutIntervalForResource = resourceTimeoutSec
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        if let proxyDict, !proxyDict.isEmpty {
            cfg.connectionProxyDictionary = proxyDict
        }
        return URLSession(configuration: cfg, delegate: PermissiveDownloadTrustDelegate.shared, delegateQueue: nil)
    }
}

private final class SharedStreamSessionPool: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    static let shared = SharedStreamSessionPool()
    private let lock = NSLock()
    private let queue: OperationQueue = {
        let q = OperationQueue()
        q.name = "com.jaben.jools.sharedstream"
        q.maxConcurrentOperationCount = 8
        return q
    }()
    private var currentProxyKey: String = "__init__"
    private var session: URLSession?
    private var handlers: [Int: BackgroundChunkStream] = [:]

    private func proxyKey(_ dict: [AnyHashable: Any]?) -> String {
        guard let dict, !dict.isEmpty else { return "" }
        return dict.keys.map { "\($0)" }.sorted().map { "\($0)=\(dict[$0] ?? "")" }.joined(separator: "&")
    }

    func sessionFor(proxyDict: [AnyHashable: Any]?) -> URLSession {
        let key = proxyKey(proxyDict)
        return lock.withLock {
            if let existing = session, currentProxyKey == key {
                return existing
            }
            session?.finishTasksAndInvalidate()
            let cfg = URLSessionConfiguration.default
            cfg.httpMaximumConnectionsPerHost = 24
            cfg.httpShouldUsePipelining = true
            cfg.networkServiceType = .responsiveData
            cfg.urlCache = nil
            cfg.waitsForConnectivity = true
            cfg.allowsCellularAccess = true
            cfg.allowsExpensiveNetworkAccess = true
            cfg.allowsConstrainedNetworkAccess = true
            cfg.timeoutIntervalForRequest = 25
            cfg.timeoutIntervalForResource = 3600
            cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
            if let proxyDict, !proxyDict.isEmpty {
                cfg.connectionProxyDictionary = proxyDict
            }
            let s = URLSession(configuration: cfg, delegate: self, delegateQueue: queue)
            session = s
            currentProxyKey = key
            return s
        }
    }

    func register(taskId: Int, handler: BackgroundChunkStream) {
        lock.withLock { handlers[taskId] = handler }
    }

    func unregister(taskId: Int) {
        lock.withLock { _ = handlers.removeValue(forKey: taskId) }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse, completionHandler: @escaping (URLSession.ResponseDisposition) -> Void) {
        let h = lock.withLock { handlers[dataTask.taskIdentifier] }
        if let h {
            h.handleResponse(response, completionHandler: completionHandler)
        } else {
            completionHandler(.allow)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        let h = lock.withLock { handlers[dataTask.taskIdentifier] }
        h?.handleData(data)
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        let h = lock.withLock { handlers.removeValue(forKey: task.taskIdentifier) }
        h?.handleComplete(error: error)
    }
}

final class BackgroundChunkStream: NSObject, @unchecked Sendable {
    private var task: URLSessionDataTask?
    private var taskId: Int = -1
    private var responseCont: CheckedContinuation<URLResponse, Error>?
    private var streamCont: AsyncThrowingStream<Data, Error>.Continuation?
    private var finished = false

    func start(request: URLRequest, proxyDict: [AnyHashable: Any]? = nil) async throws -> (URLResponse, AsyncThrowingStream<Data, Error>) {
        let s = SharedStreamSessionPool.shared.sessionFor(proxyDict: proxyDict)

        var continuationRef: AsyncThrowingStream<Data, Error>.Continuation?
        let stream = AsyncThrowingStream<Data, Error> { cont in
            continuationRef = cont
            cont.onTermination = { [weak self] _ in
                self?.cancel()
            }
        }
        self.streamCont = continuationRef

        let dataTask = s.dataTask(with: request)
        self.task = dataTask
        self.taskId = dataTask.taskIdentifier
        SharedStreamSessionPool.shared.register(taskId: dataTask.taskIdentifier, handler: self)

        let response: URLResponse = try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { cont in
                self.responseCont = cont
                dataTask.resume()
            }
        } onCancel: {
            self.cancel()
        }
        return (response, stream)
    }

    func cancel() {
        if taskId >= 0 {
            SharedStreamSessionPool.shared.unregister(taskId: taskId)
        }
        task?.cancel()
        task = nil
    }

    fileprivate func handleResponse(_ response: URLResponse, completionHandler: @escaping (URLSession.ResponseDisposition) -> Void) {
        if let cont = responseCont {
            responseCont = nil
            cont.resume(returning: response)
        }
        completionHandler(.allow)
    }

    fileprivate func handleData(_ data: Data) {
        if !data.isEmpty {
            streamCont?.yield(data)
        }
    }

    fileprivate func handleComplete(error: Error?) {
        if let err = error {
            if let cont = responseCont {
                responseCont = nil
                cont.resume(throwing: err)
            }
            if !finished {
                finished = true
                streamCont?.finish(throwing: err)
            }
        } else {
            if !finished {
                finished = true
                streamCont?.finish()
            }
        }
        task = nil
    }
}


private final class PermissiveDownloadTrustDelegate: NSObject, URLSessionDelegate, @unchecked Sendable {
    static let shared = PermissiveDownloadTrustDelegate()
    func urlSession(
        _ session: URLSession,
        didReceive challenge: URLAuthenticationChallenge,
        completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
    ) {
        if challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
           let trust = challenge.protectionSpace.serverTrust {
            completionHandler(.useCredential, URLCredential(trust: trust))
        } else {
            completionHandler(.performDefaultHandling, nil)
        }
    }
}
