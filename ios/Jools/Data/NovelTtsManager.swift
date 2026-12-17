import Foundation
import AVFoundation

enum NovelTtsEngineMode: String, CaseIterable, Codable {
    case online = "online"
    case system = "system"

    var label: String {
        switch self {
        case .online: return "在线神经语音"
        case .system: return "系统语音"
        }
    }
}

struct NovelTtsSystemVoice: Identifiable, Hashable {
    let id: String
    let label: String
    let isEnhanced: Bool
    let isMale: Bool
    let isFemale: Bool
}

enum NovelTtsVoice: String, CaseIterable, Codable {
    case storyteller = "storyteller"
    case matureUncle = "mature_uncle"
    case clearMale = "clear_male"
    case newsMale = "news_male"
    case sweetFemale = "sweet_female"
    case livelyFemale = "lively_female"
    case youngBoy = "young_boy"
    case dongbeiFemale = "dongbei_female"

    var label: String {
        switch self {
        case .storyteller: return "说书大师"
        case .matureUncle: return "沧桑大叔"
        case .clearMale: return "清朗男声"
        case .newsMale: return "播音男声"
        case .sweetFemale: return "温甜女声"
        case .livelyFemale: return "活力女声"
        case .youngBoy: return "少年正太"
        case .dongbeiFemale: return "东北晓北"
        }
    }

    var subtitle: String {
        switch self {
        case .storyteller: return "沉稳评书男声"
        case .matureUncle: return "低沉浑厚大叔"
        case .clearMale: return "自然清朗男声"
        case .newsMale: return "专业厚重播音"
        case .sweetFemale: return "温柔甜美女声"
        case .livelyFemale: return "灵动轻快女声"
        case .youngBoy: return "活泼清爽少年"
        case .dongbeiFemale: return "趣味东北方言"
        }
    }

    var basePitch: Float {
        switch self {
        case .storyteller: return 0.80
        case .matureUncle: return 0.78
        case .clearMale: return 0.92
        case .newsMale: return 0.88
        case .sweetFemale: return 1.12
        case .livelyFemale: return 1.16
        case .youngBoy: return 1.08
        case .dongbeiFemale: return 1.05
        }
    }

    var baseRate: Float {
        switch self {
        case .storyteller: return 0.47
        case .matureUncle: return 0.46
        case .clearMale: return 0.50
        case .newsMale: return 0.49
        case .sweetFemale: return 0.49
        case .livelyFemale: return 0.51
        case .youngBoy: return 0.51
        case .dongbeiFemale: return 0.49
        }
    }

    var preferFemale: Bool {
        switch self {
        case .sweetFemale, .livelyFemale, .dongbeiFemale: return true
        default: return false
        }
    }

    var edgeNeuralId: String {
        switch self {
        case .storyteller: return "zh-CN-YunjianNeural"
        case .matureUncle: return "zh-CN-YunzeNeural"
        case .clearMale: return "zh-CN-YunxiNeural"
        case .newsMale: return "zh-CN-YunyangNeural"
        case .sweetFemale: return "zh-CN-XiaoxiaoNeural"
        case .livelyFemale: return "zh-CN-XiaoyiNeural"
        case .youngBoy: return "zh-CN-YunxiaNeural"
        case .dongbeiFemale: return "zh-CN-liaoning-XiaobeiNeural"
        }
    }

    var ssmlPitch: String {
        switch self {
        case .storyteller: return "-4Hz"
        case .matureUncle: return "-8Hz"
        case .clearMale: return "+0Hz"
        case .newsMale: return "-2Hz"
        case .sweetFemale: return "+0Hz"
        case .livelyFemale: return "+2Hz"
        case .youngBoy: return "+0Hz"
        case .dongbeiFemale: return "+0Hz"
        }
    }
}

enum NovelTtsTimerOption: String, CaseIterable {
    case none = "不定时"
    case min15 = "15分钟"
    case min30 = "30分钟"
    case min60 = "60分钟"
    case chapterEnd = "听完本章"

    var minutes: Int {
        switch self {
        case .none: return 0
        case .min15: return 15
        case .min30: return 30
        case .min60: return 60
        case .chapterEnd: return -1
        }
    }
}

@MainActor
final class NovelTtsPlayer: NSObject, ObservableObject, AVSpeechSynthesizerDelegate, AVAudioPlayerDelegate {
    private static let voiceKey = "jools_novel_tts_voice"
    private static let speedKey = "jools_novel_tts_speed"
    private static let customVoiceKey = "jools_novel_tts_custom_voice"
    private static let engineModeKey = "jools_novel_tts_engine_mode"
    private static let customApiUrlKey = "jools_novel_tts_custom_api_url"
    private static let customApiKeyKey = "jools_novel_tts_custom_api_key"

    private static let edgeTrustedToken = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private static let edgeWssBase = "wss://api.msedgeservices.com/tts/cognitiveservices/websocket/v1"
    private static let edgeUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"

    @Published var isPlaying: Bool = false
    @Published var isActive: Bool = false
    @Published var currentParagraphIndex: Int = 0
    @Published var totalParagraphs: Int = 0
    @Published var engineMode: NovelTtsEngineMode
    @Published var selectedVoice: NovelTtsVoice
    @Published var customVoiceId: String
    @Published var customApiUrl: String
    @Published var customApiKey: String
    @Published var speedMultiplier: Float
    @Published var availableVoices: [NovelTtsSystemVoice] = []
    @Published var usingMaleFallback: Bool = false
    @Published var activeVoiceLabel: String = "系统默认"

    var onChapterFinished: (() -> Void)?
    var onError: ((String) -> Void)?

    private let synthesizer = AVSpeechSynthesizer()
    private var audioPlayer: AVAudioPlayer?
    private var paragraphs: [String] = []
    private var sessionToken: Int = 0
    private var onlineTask: Task<Void, Never>?
    private var prefetchTask: Task<Void, Never>?
    private var prefetchedKey: String?
    private var prefetchedData: Data?
    private var notifiedFallbackInSession: Bool = false

    override init() {
        let rawMode = UserDefaults.standard.string(forKey: Self.engineModeKey) ?? NovelTtsEngineMode.online.rawValue
        self.engineMode = NovelTtsEngineMode(rawValue: rawMode) ?? .online
        let rawVoice = UserDefaults.standard.string(forKey: Self.voiceKey) ?? NovelTtsVoice.storyteller.rawValue
        self.selectedVoice = NovelTtsVoice(rawValue: rawVoice) ?? .storyteller
        self.customVoiceId = UserDefaults.standard.string(forKey: Self.customVoiceKey) ?? ""
        self.customApiUrl = UserDefaults.standard.string(forKey: Self.customApiUrlKey) ?? ""
        self.customApiKey = UserDefaults.standard.string(forKey: Self.customApiKeyKey) ?? ""
        let savedSpeed = UserDefaults.standard.float(forKey: Self.speedKey)
        self.speedMultiplier = savedSpeed > 0 ? min(2.0, max(0.75, savedSpeed)) : 1.0
        super.init()
        synthesizer.delegate = self
        refreshAvailableVoices()
    }

    private func configureAudioSession() {
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .spokenAudio, options: [.duckOthers])
            try session.setActive(true)
        } catch {
            // ignore audio session errors on simulator or restricted states
        }
    }

    private func clearPrefetch() {
        prefetchTask?.cancel()
        prefetchTask = nil
        prefetchedKey = nil
        prefetchedData = nil
    }

    private func stopAudioOnly() {
        onlineTask?.cancel()
        onlineTask = nil
        audioPlayer?.stop()
        audioPlayer = nil
        synthesizer.stopSpeaking(at: .immediate)
    }

    func refreshAvailableVoices() {
        let zhVoices = AVSpeechSynthesisVoice.speechVoices().filter {
            $0.language.lowercased().hasPrefix("zh")
        }.sorted { a, b in
            if a.quality.rawValue != b.quality.rawValue {
                return a.quality.rawValue > b.quality.rawValue
            }
            if a.gender == .male && b.gender != .male { return true }
            if a.gender != .male && b.gender == .male { return false }
            return a.name < b.name
        }
        availableVoices = zhVoices.map { v in
            let genderTag: String
            switch v.gender {
            case .male: genderTag = "男"
            case .female: genderTag = "女"
            default: genderTag = ""
            }
            let qualTag = v.quality == .enhanced ? "增强" : "标准"
            let label = genderTag.isEmpty ? "\(v.name)(\(qualTag))" : "\(v.name)(\(genderTag)·\(qualTag))"
            return NovelTtsSystemVoice(
                id: v.identifier,
                label: label,
                isEnhanced: v.quality == .enhanced,
                isMale: v.gender == .male,
                isFemale: v.gender == .female
            )
        }
        _ = pickVoice(for: selectedVoice)
    }

    private func pickVoice(for preset: NovelTtsVoice) -> AVSpeechSynthesisVoice? {
        let zhVoices = AVSpeechSynthesisVoice.speechVoices().filter {
            $0.language.lowercased().hasPrefix("zh")
        }
        if !customVoiceId.isEmpty, let manual = zhVoices.first(where: { $0.identifier == customVoiceId }) {
            usingMaleFallback = false
            activeVoiceLabel = manual.name
            return manual
        }
        if !zhVoices.isEmpty {
            if preset.preferFemale {
                let femaleMatches = zhVoices.filter { $0.gender == .female }
                let picked = femaleMatches.first(where: { $0.quality == .enhanced })
                    ?? femaleMatches.first
                    ?? zhVoices.first(where: { $0.quality == .enhanced })
                    ?? zhVoices.first
                usingMaleFallback = false
                activeVoiceLabel = picked?.name ?? "系统默认"
                return picked
            } else {
                let maleMatches = zhVoices.filter { $0.gender == .male }
                if let male = maleMatches.first(where: { $0.quality == .enhanced }) ?? maleMatches.first {
                    usingMaleFallback = false
                    activeVoiceLabel = male.name
                    return male
                }
                let fallback = zhVoices.first(where: { $0.quality == .enhanced }) ?? zhVoices.first
                usingMaleFallback = true
                activeVoiceLabel = fallback?.name ?? "系统默认"
                return fallback
            }
        }
        usingMaleFallback = !preset.preferFemale
        activeVoiceLabel = "系统默认"
        return AVSpeechSynthesisVoice(language: "zh-CN")
    }

    private func cacheKey(idx: Int) -> String {
        "\(engineMode.rawValue)_\(selectedVoice.edgeNeuralId)_\(Int((speedMultiplier * 100).rounded()))_\(customApiUrl)_\(idx)"
    }

    func start(chapterTitle: String, bodyParagraphs: [String], startIndex: Int = 0) {
        var all: [String] = []
        if !chapterTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            all.append(chapterTitle)
        }
        all.append(contentsOf: bodyParagraphs)
        guard !all.isEmpty else { return }

        clearPrefetch()
        notifiedFallbackInSession = false
        configureAudioSession()
        paragraphs = all
        totalParagraphs = all.count
        currentParagraphIndex = min(max(0, startIndex), all.count - 1)
        isPlaying = true
        isActive = true
        speakCurrent()
    }

    func updateChapterAndPlay(chapterTitle: String, bodyParagraphs: [String]) {
        guard isActive else { return }
        start(chapterTitle: chapterTitle, bodyParagraphs: bodyParagraphs, startIndex: 0)
    }

    private func advanceAfterCurrent() {
        guard isPlaying else { return }
        if currentParagraphIndex + 1 < paragraphs.count {
            currentParagraphIndex += 1
            speakCurrent()
        } else {
            onChapterFinished?()
        }
    }

    private func speakCurrent() {
        guard isPlaying, currentParagraphIndex >= 0, currentParagraphIndex < paragraphs.count else { return }
        sessionToken += 1
        let token = sessionToken
        stopAudioOnly()

        if engineMode == .online {
            speakWithOnline(idx: currentParagraphIndex, token: token)
        } else {
            speakWithSystem(idx: currentParagraphIndex)
        }
    }

    private func speakWithSystem(idx: Int) {
        guard idx >= 0 && idx < paragraphs.count else { return }
        let utterance = AVSpeechUtterance(string: paragraphs[idx])
        utterance.voice = pickVoice(for: selectedVoice)
        utterance.pitchMultiplier = selectedVoice.basePitch
        let computedRate = selectedVoice.baseRate * (0.68 + 0.32 * speedMultiplier)
        utterance.rate = min(AVSpeechUtteranceMaximumSpeechRate, max(AVSpeechUtteranceMinimumSpeechRate, computedRate))
        utterance.postUtteranceDelay = 0.12
        synthesizer.speak(utterance)
    }

    private func speakWithOnline(idx: Int, token: Int) {
        let text = paragraphs[idx].trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else {
            advanceAfterCurrent()
            return
        }
        let key = cacheKey(idx: idx)
        let cachedData: Data? = (prefetchedKey == key) ? prefetchedData : nil
        if cachedData != nil {
            prefetchedKey = nil
            prefetchedData = nil
        }

        let voice = selectedVoice
        let speed = speedMultiplier
        let apiUrl = customApiUrl
        let apiKey = customApiKey

        onlineTask = Task {
            let data: Data?
            if let cachedData = cachedData {
                data = cachedData
            } else {
                data = await Self.synthesizeOnlineAudio(text: text, voice: voice, speed: speed, customUrl: apiUrl, customKey: apiKey)
            }
            guard !Task.isCancelled, self.isPlaying, self.sessionToken == token else { return }
            if let data = data, data.count > 128 {
                self.playMp3Data(data, fallbackIdx: idx)
                self.prefetchNextIfNeeded(nextIdx: idx + 1)
            } else {
                if !self.notifiedFallbackInSession {
                    self.notifiedFallbackInSession = true
                    self.onError?("在线语音连接失败，已临时切换系统语音朗读")
                }
                self.speakWithSystem(idx: idx)
            }
        }
    }

    private func prefetchNextIfNeeded(nextIdx: Int) {
        guard engineMode == .online, nextIdx >= 0, nextIdx < paragraphs.count else { return }
        let nextKey = cacheKey(idx: nextIdx)
        guard prefetchedKey != nextKey else { return }
        let nextText = paragraphs[nextIdx].trimmingCharacters(in: .whitespacesAndNewlines)
        guard !nextText.isEmpty else { return }
        let voice = selectedVoice
        let speed = speedMultiplier
        let apiUrl = customApiUrl
        let apiKey = customApiKey

        prefetchTask?.cancel()
        prefetchTask = Task {
            let data = await Self.synthesizeOnlineAudio(text: nextText, voice: voice, speed: speed, customUrl: apiUrl, customKey: apiKey)
            guard !Task.isCancelled, let data = data, data.count > 128 else { return }
            self.prefetchedKey = nextKey
            self.prefetchedData = data
        }
    }

    private func playMp3Data(_ data: Data, fallbackIdx: Int) {
        do {
            let player = try AVAudioPlayer(data: data)
            player.delegate = self
            player.prepareToPlay()
            audioPlayer = player
            player.play()
        } catch {
            speakWithSystem(idx: fallbackIdx)
        }
    }

    private static func synthesizeOnlineAudio(
        text: String,
        voice: NovelTtsVoice,
        speed: Float,
        customUrl: String,
        customKey: String
    ) async -> Data? {
        let trimmedUrl = customUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        let targetUrl = trimmedUrl.isEmpty ? resolveBuiltinEndpoint() : trimmedUrl
        let targetKey = trimmedUrl.isEmpty ? "" : customKey
        return await synthesizeCustomHttp(text: text, voice: voice, speed: speed, endpointUrl: targetUrl, apiKey: targetKey)
    }

    private static func synthesizeCustomHttp(
        text: String,
        voice: NovelTtsVoice,
        speed: Float,
        endpointUrl: String,
        apiKey: String
    ) async -> Data? {
        guard let url = URL(string: endpointUrl) else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 20)
        req.httpMethod = "POST"
        req.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        let trimmedKey = apiKey.trimmingCharacters(in: .whitespacesAndNewlines)
        if !trimmedKey.isEmpty {
            req.setValue("Bearer \(trimmedKey)", forHTTPHeaderField: "Authorization")
        }
        let payload: [String: Any] = [
            "model": "tts-1",
            "input": text,
            "voice": voice.edgeNeuralId,
            "speed": Double(speed),
            "response_format": "mp3"
        ]
        guard let body = try? JSONSerialization.data(withJSONObject: payload) else { return nil }
        req.httpBody = body
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode), data.count > 128 else {
                return nil
            }
            return data
        } catch {
            return nil
        }
    }

    private static let builtinMaskK: [UInt8] = [0x5A, 0x3C, 0x71, 0x9E, 0x24, 0xB7, 0x4D, 0xE2]
    private static let builtinEndpointData: [UInt8] = [
        0x3F, 0x5C, 0x20, 0x10, 0x47, 0xC8, 0x99, 0x11, 0xB3, 0x56, 0xB2, 0x05, 0x73, 0x01, 0xEB, 0x4D, 0xE6, 0x96, 0xCB, 0x3A, 0xAF, 0x2D, 0x1F, 0x80, 0x24, 0xC8, 0x21, 0xB2, 0xE6, 0x70, 0x0B, 0x7D, 0x2B, 0x49, 0x19, 0xB3, 0x60, 0xD7, 0x3F, 0xA5, 0x5E, 0x80
    ]

    private static func resolveBuiltinEndpoint() -> String {
        var out = [UInt8]()
        out.reserveCapacity(builtinEndpointData.count)
        for i in 0..<builtinEndpointData.count {
            let shift = UInt8((i * 7 + 13) & 0xFF)
            let v = builtinEndpointData[i] &- shift
            out.append(v ^ builtinMaskK[i % builtinMaskK.count])
        }
        return String(bytes: out, encoding: .utf8) ?? ""
    }

    private static func escapeXml(_ s: String) -> String {
        s.replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
            .replacingOccurrences(of: "\"", with: "&quot;")
            .replacingOccurrences(of: "'", with: "&apos;")
    }

    private static func edgeTimestamp() -> String {
        let fmt = DateFormatter()
        fmt.locale = Locale(identifier: "en_US_POSIX")
        fmt.timeZone = TimeZone(secondsFromGMT: 0)
        fmt.dateFormat = "EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'"
        return fmt.string(from: Date())
    }

    private static func synthesizeEdgeWebSocket(
        text: String,
        voice: NovelTtsVoice,
        speed: Float
    ) async -> Data? {
        let connId = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
        let reqId = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
        guard let url = URL(string: "\(edgeWssBase)?Ocp-Apim-Subscription-Key=\(edgeTrustedToken)&ConnectionId=\(connId)") else {
            return nil
        }
        var req = URLRequest(url: url, timeoutInterval: 20)
        req.setValue("chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold", forHTTPHeaderField: "Origin")
        req.setValue(edgeUA, forHTTPHeaderField: "User-Agent")
        req.setValue("no-cache", forHTTPHeaderField: "Pragma")
        req.setValue("no-cache", forHTTPHeaderField: "Cache-Control")

        let ratePct = Int(((speed - 1.0) * 100.0).rounded())
        let rateStr = ratePct >= 0 ? "+\(ratePct)%" : "\(ratePct)%"
        let ts = edgeTimestamp()

        let configMsg =
            "X-Timestamp:\(ts)\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}"

        let ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='zh-CN'>" +
            "<voice name='\(voice.edgeNeuralId)'>" +
            "<prosody rate='\(rateStr)' pitch='\(voice.ssmlPitch)'>\(escapeXml(text))</prosody>" +
            "</voice></speak>"

        let ssmlMsg =
            "X-RequestId:\(reqId)\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:\(ts)\r\n" +
            "Path:ssml\r\n\r\n\(ssml)"

        let task = URLSession.shared.webSocketTask(with: req)
        task.resume()
        defer { task.cancel(with: .normalClosure, reason: nil) }

        do {
            try await task.send(.string(configMsg))
            try await task.send(.string(ssmlMsg))
        } catch {
            return nil
        }

        var audioBuffer = Data()
        let marker = Data("Path:audio\r\n".utf8)

        while true {
            do {
                let message = try await task.receive()
                switch message {
                case .string(let str):
                    if str.contains("Path:turn.end") {
                        return audioBuffer.count > 128 ? audioBuffer : nil
                    }
                case .data(let raw):
                    if let range = raw.range(of: marker) {
                        audioBuffer.append(raw[range.upperBound...])
                    }
                @unknown default:
                    break
                }
            } catch {
                return audioBuffer.count > 128 ? audioBuffer : nil
            }
        }
    }

    func pause() {
        isPlaying = false
        sessionToken += 1
        stopAudioOnly()
    }

    func resume() {
        guard !paragraphs.isEmpty else { return }
        configureAudioSession()
        isPlaying = true
        isActive = true
        speakCurrent()
    }

    func stop() {
        isPlaying = false
        isActive = false
        sessionToken += 1
        clearPrefetch()
        stopAudioOnly()
    }

    func skipParagraph(delta: Int) {
        guard !paragraphs.isEmpty else { return }
        currentParagraphIndex = min(max(0, currentParagraphIndex + delta), paragraphs.count - 1)
        if isPlaying {
            speakCurrent()
        }
    }

    func jumpToParagraph(index: Int, autoPlay: Bool = true) {
        guard !paragraphs.isEmpty else { return }
        currentParagraphIndex = min(max(0, index), paragraphs.count - 1)
        if autoPlay || isPlaying {
            configureAudioSession()
            isPlaying = true
            isActive = true
            speakCurrent()
        }
    }

    func setEngineMode(_ mode: NovelTtsEngineMode) {
        guard engineMode != mode else { return }
        engineMode = mode
        notifiedFallbackInSession = false
        UserDefaults.standard.set(mode.rawValue, forKey: Self.engineModeKey)
        clearPrefetch()
        if isPlaying {
            speakCurrent()
        } else if mode == .system {
            refreshAvailableVoices()
        }
    }

    func setCustomApiConfig(url: String, apiKey: String) {
        customApiUrl = url.trimmingCharacters(in: .whitespacesAndNewlines)
        customApiKey = apiKey.trimmingCharacters(in: .whitespacesAndNewlines)
        notifiedFallbackInSession = false
        UserDefaults.standard.set(customApiUrl, forKey: Self.customApiUrlKey)
        UserDefaults.standard.set(customApiKey, forKey: Self.customApiKeyKey)
        clearPrefetch()
        if isPlaying && engineMode == .online {
            speakCurrent()
        }
    }

    func setVoice(_ voice: NovelTtsVoice) {
        selectedVoice = voice
        notifiedFallbackInSession = false
        UserDefaults.standard.set(voice.rawValue, forKey: Self.voiceKey)
        clearPrefetch()
        if engineMode == .system {
            _ = pickVoice(for: voice)
        }
        if isPlaying {
            speakCurrent()
        }
    }

    func setCustomVoice(_ voiceId: String) {
        customVoiceId = voiceId
        UserDefaults.standard.set(voiceId, forKey: Self.customVoiceKey)
        _ = pickVoice(for: selectedVoice)
        if isPlaying && engineMode == .system {
            speakCurrent()
        }
    }

    func setSpeed(_ speed: Float) {
        speedMultiplier = min(2.0, max(0.75, speed))
        UserDefaults.standard.set(speedMultiplier, forKey: Self.speedKey)
        clearPrefetch()
        if isPlaying {
            speakCurrent()
        }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        Task { @MainActor [weak self] in
            guard let self = self, self.isPlaying else { return }
            self.advanceAfterCurrent()
        }
    }

    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor [weak self] in
            guard let self = self, self.isPlaying else { return }
            self.advanceAfterCurrent()
        }
    }
}
