import Foundation

enum SshAuthType: String, Codable, CaseIterable, Identifiable {
    case password = "PASSWORD"
    case privateKey = "PRIVATE_KEY"
    var id: String { rawValue }
    var label: String {
        switch self {
        case .password: return "密码认证"
        case .privateKey: return "私钥认证"
        }
    }
}


struct SshQuickCommand: Identifiable, Codable, Equatable {
    var id: String = UUID().uuidString
    var title: String
    var command: String
}

struct SshKeyItem: Identifiable, Codable, Equatable {
    var id: String = UUID().uuidString
    var name: String
    var privateKey: String
    var publicKey: String = ""
    var createdAt: TimeInterval = Date().timeIntervalSince1970

    enum CodingKeys: String, CodingKey {
        case id, name, privateKey, publicKey, createdAt
    }

    init(id: String = UUID().uuidString, name: String, privateKey: String, publicKey: String = "", createdAt: TimeInterval = Date().timeIntervalSince1970) {
        self.id = id
        self.name = name
        self.privateKey = privateKey
        self.publicKey = publicKey
        self.createdAt = createdAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        name = try c.decode(String.self, forKey: .name)
        privateKey = try c.decode(String.self, forKey: .privateKey)
        publicKey = try c.decodeIfPresent(String.self, forKey: .publicKey) ?? ""
        createdAt = try c.decodeIfPresent(TimeInterval.self, forKey: .createdAt) ?? Date().timeIntervalSince1970
    }
}

struct SshServerProfile: Identifiable, Codable, Equatable {
    var id: String = UUID().uuidString
    var name: String
    var host: String
    var port: Int = 22
    var username: String = "root"
    var authType: SshAuthType = .password
    var password: String = ""
    var keyId: String = ""
    var keyPassphrase: String = ""
    var lastConnectedAt: TimeInterval = 0
    var groupName: String = ""
    var tags: [String] = []

    enum CodingKeys: String, CodingKey {
        case id, name, host, port, username, authType, password, keyId, keyPassphrase, lastConnectedAt, groupName, tags
    }

    init(
        id: String = UUID().uuidString,
        name: String,
        host: String,
        port: Int = 22,
        username: String = "root",
        authType: SshAuthType = .password,
        password: String = "",
        keyId: String = "",
        keyPassphrase: String = "",
        lastConnectedAt: TimeInterval = 0,
        groupName: String = "",
        tags: [String] = []
    ) {
        self.id = id
        self.name = name
        self.host = host
        self.port = port
        self.username = username
        self.authType = authType
        self.password = password
        self.keyId = keyId
        self.keyPassphrase = keyPassphrase
        self.lastConnectedAt = lastConnectedAt
        self.groupName = groupName
        self.tags = tags
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        name = try c.decode(String.self, forKey: .name)
        host = try c.decode(String.self, forKey: .host)
        port = try c.decodeIfPresent(Int.self, forKey: .port) ?? 22
        username = try c.decodeIfPresent(String.self, forKey: .username) ?? "root"
        authType = try c.decodeIfPresent(SshAuthType.self, forKey: .authType) ?? .password
        password = try c.decodeIfPresent(String.self, forKey: .password) ?? ""
        keyId = try c.decodeIfPresent(String.self, forKey: .keyId) ?? ""
        keyPassphrase = try c.decodeIfPresent(String.self, forKey: .keyPassphrase) ?? ""
        lastConnectedAt = try c.decodeIfPresent(TimeInterval.self, forKey: .lastConnectedAt) ?? 0
        groupName = try c.decodeIfPresent(String.self, forKey: .groupName) ?? ""
        tags = try c.decodeIfPresent([String].self, forKey: .tags) ?? []
    }
}

@MainActor
final class SshRepository: ObservableObject {
    static let shared = SshRepository()
    private let defaults = UserDefaults.standard
    private let serversKey = "ssh_servers_json"
    private let keysKey = "ssh_keys_json"
    private let quickCmdsKey = "ssh_quick_commands_json"
    private let groupsKey = "ssh_groups_list_v1"
    private let tagsKey = "ssh_tags_list_v1"

    @Published var servers: [SshServerProfile] = []
    @Published var keys: [SshKeyItem] = []
    @Published var quickCommands: [SshQuickCommand] = []
    @Published var groups: [String] = []
    @Published var tags: [String] = []

    private init() {
        loadAll()
        loadQuickCommands()
        loadGroupsAndTags()
    }

    private func loadAll() {
        if let d = defaults.data(forKey: serversKey),
           let decoded = try? JSONDecoder().decode([SshServerProfile].self, from: d) {
            servers = decoded
        }
        if let d = defaults.data(forKey: keysKey),
           let decoded = try? JSONDecoder().decode([SshKeyItem].self, from: d) {
            keys = decoded.sorted { $0.createdAt < $1.createdAt }
        }
    }

    private func saveServers() {
        if let d = try? JSONEncoder().encode(servers) {
            defaults.set(d, forKey: serversKey)
        }
    }

    private func saveKeys() {
        if let d = try? JSONEncoder().encode(keys) {
            defaults.set(d, forKey: keysKey)
        }
    }

    func upsertServer(_ profile: SshServerProfile) {
        if let idx = servers.firstIndex(where: { $0.id == profile.id }) {
            servers[idx] = profile
        } else {
            servers.insert(profile, at: 0)
        }
        saveServers()
    }

    func deleteServer(id: String) {
        servers.removeAll { $0.id == id }
        saveServers()
    }

    func touchLastConnected(id: String) {
        let now = Date().timeIntervalSince1970
        servers = servers.map {
            var copy = $0
            if copy.id == id { copy.lastConnectedAt = now }
            return copy
        }
        saveServers()
    }

    func upsertKey(_ item: SshKeyItem) {
        if let idx = keys.firstIndex(where: { $0.id == item.id }) {
            keys[idx] = item
        } else {
            keys.append(item)
        }
        keys.sort { $0.createdAt < $1.createdAt }
        saveKeys()
    }

    func deleteKey(id: String) {
        keys.removeAll { $0.id == id }
        saveKeys()
    }


    private func loadQuickCommands() {
        if let data = UserDefaults.standard.data(forKey: quickCmdsKey),
           let decoded = try? JSONDecoder().decode([SshQuickCommand].self, from: data) {
            quickCommands = decoded
        } else {
            quickCommands = []
        }
    }

    private func saveQuickCommands() {
        if let data = try? JSONEncoder().encode(quickCommands) {
            UserDefaults.standard.set(data, forKey: quickCmdsKey)
        }
    }

    func upsertQuickCommand(_ item: SshQuickCommand) {
        if let idx = quickCommands.firstIndex(where: { $0.id == item.id }) {
            quickCommands[idx] = item
        } else {
            quickCommands.append(item)
        }
        saveQuickCommands()
    }

    func deleteQuickCommand(id: String) {
        quickCommands.removeAll { $0.id == id }
        saveQuickCommands()
    }

    private func loadGroupsAndTags() {
        let savedGroups = defaults.stringArray(forKey: groupsKey) ?? []
        let serverGroups = servers.map { $0.groupName.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        var gOut: [String] = []
        for g in savedGroups + serverGroups where !g.isEmpty && !gOut.contains(g) {
            gOut.append(g)
        }
        groups = gOut

        let savedTags = defaults.stringArray(forKey: tagsKey) ?? []
        let serverTags = servers.flatMap { $0.tags }.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        var tOut: [String] = []
        for t in savedTags + serverTags where !t.isEmpty && !tOut.contains(t) {
            tOut.append(t)
        }
        tags = tOut
    }

    private func saveGroups() {
        defaults.set(groups, forKey: groupsKey)
    }

    private func saveTags() {
        defaults.set(tags, forKey: tagsKey)
    }

    func addGroup(_ name: String) {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, !groups.contains(clean) else { return }
        groups.append(clean)
        saveGroups()
    }

    func renameGroup(from oldName: String, to newName: String) {
        let clean = newName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, oldName != clean else { return }
        var out: [String] = []
        for g in groups.map({ $0 == oldName ? clean : $0 }) where !out.contains(g) {
            out.append(g)
        }
        groups = out
        saveGroups()
        servers = servers.map { s in
            var copy = s
            if copy.groupName == oldName { copy.groupName = clean }
            return copy
        }
        saveServers()
    }

    func deleteGroup(_ name: String) {
        groups.removeAll { $0 == name }
        saveGroups()
        servers = servers.map { s in
            var copy = s
            if copy.groupName == name { copy.groupName = "" }
            return copy
        }
        saveServers()
    }

    func addTag(_ name: String) {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, !tags.contains(clean) else { return }
        tags.append(clean)
        saveTags()
    }

    func renameTag(from oldName: String, to newName: String) {
        let clean = newName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, oldName != clean else { return }
        var out: [String] = []
        for t in tags.map({ $0 == oldName ? clean : $0 }) where !out.contains(t) {
            out.append(t)
        }
        tags = out
        saveTags()
        servers = servers.map { s in
            var copy = s
            if copy.tags.contains(oldName) {
                var newTags: [String] = []
                for t in copy.tags.map({ $0 == oldName ? clean : $0 }) where !newTags.contains(t) {
                    newTags.append(t)
                }
                copy.tags = newTags
            }
            return copy
        }
        saveServers()
    }

    func deleteTag(_ name: String) {
        tags.removeAll { $0 == name }
        saveTags()
        servers = servers.map { s in
            var copy = s
            copy.tags.removeAll { $0 == name }
            return copy
        }
        saveServers()
    }

    func resolvePrivateKey(for profile: SshServerProfile) -> String {
        keys.first(where: { $0.id == profile.keyId })?.privateKey ?? ""
    }
}
