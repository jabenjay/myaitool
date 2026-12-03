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

    nonisolated static func makeDownloadSession(proxyDict: [AnyHashable: Any]? = nil, timeoutSec: TimeInterval = 30) -> URLSession {
        let cfg = URLSessionConfiguration.default
        cfg.httpMaximumConnectionsPerHost = 16
        cfg.waitsForConnectivity = true
        cfg.allowsCellularAccess = true
        cfg.allowsExpensiveNetworkAccess = true
        cfg.allowsConstrainedNetworkAccess = true
        cfg.timeoutIntervalForRequest = timeoutSec
        cfg.timeoutIntervalForResource = 3600
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        if let proxyDict, !proxyDict.isEmpty {
            cfg.connectionProxyDictionary = proxyDict
        }
        return URLSession(configuration: cfg)
    }
}

final class BackgroundChunkStream: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    private let queue: OperationQueue = {
        let q = OperationQueue()
        q.name = "com.jaben.jools.bgchunkstream"
        q.maxConcurrentOperationCount = 1
        return q
    }()
    private var session: URLSession?
    private var task: URLSessionDataTask?
    private var responseCont: CheckedContinuation<URLResponse, Error>?
    private var streamCont: AsyncThrowingStream<Data, Error>.Continuation?
    private var finished = false

    func start(request: URLRequest, proxyDict: [AnyHashable: Any]? = nil) async throws -> (URLResponse, AsyncThrowingStream<Data, Error>) {
        let cfg = URLSessionConfiguration.default
        cfg.httpMaximumConnectionsPerHost = 16
        cfg.waitsForConnectivity = true
        cfg.allowsCellularAccess = true
        cfg.allowsExpensiveNetworkAccess = true
        cfg.allowsConstrainedNetworkAccess = true
        cfg.timeoutIntervalForRequest = max(30, request.timeoutInterval)
        cfg.timeoutIntervalForResource = 3600
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        if let proxyDict, !proxyDict.isEmpty {
            cfg.connectionProxyDictionary = proxyDict
        }
        let s = URLSession(configuration: cfg, delegate: self, delegateQueue: queue)
        self.session = s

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
        task?.cancel()
        session?.invalidateAndCancel()
        session = nil
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse, completionHandler: @escaping (URLSession.ResponseDisposition) -> Void) {
        if let cont = responseCont {
            responseCont = nil
            cont.resume(returning: response)
        }
        completionHandler(.allow)
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        if !data.isEmpty {
            streamCont?.yield(data)
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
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
        session.finishTasksAndInvalidate()
        self.session = nil
    }
}
