import Foundation
import AVFoundation

enum NovelTtsVoice: String, CaseIterable, Codable {
    case storyteller = "storyteller"
    case clearMale = "clear_male"
    case sweetFemale = "sweet_female"

    var label: String {
        switch self {
        case .storyteller: return "说书大师"
        case .clearMale: return "清朗男声"
        case .sweetFemale: return "温甜女声"
        }
    }

    var subtitle: String {
        switch self {
        case .storyteller: return "沉稳评书韵味"
        case .clearMale: return "自然清朗男声"
        case .sweetFemale: return "温柔甜美女声"
        }
    }

    var basePitch: Float {
        switch self {
        case .storyteller: return 0.85
        case .clearMale: return 0.96
        case .sweetFemale: return 1.15
        }
    }

    var baseRate: Float {
        switch self {
        case .storyteller: return 0.47
        case .clearMale: return 0.50
        case .sweetFemale: return 0.49
        }
    }

    var preferFemale: Bool {
        self == .sweetFemale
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
final class NovelTtsPlayer: NSObject, ObservableObject, AVSpeechSynthesizerDelegate {
    private static let voiceKey = "jools_novel_tts_voice"
    private static let speedKey = "jools_novel_tts_speed"

    @Published var isPlaying: Bool = false
    @Published var isActive: Bool = false
    @Published var currentParagraphIndex: Int = 0
    @Published var totalParagraphs: Int = 0
    @Published var selectedVoice: NovelTtsVoice
    @Published var speedMultiplier: Float

    var onChapterFinished: (() -> Void)?

    private let synthesizer = AVSpeechSynthesizer()
    private var paragraphs: [String] = []
    private var sessionToken: Int = 0

    override init() {
        let rawVoice = UserDefaults.standard.string(forKey: Self.voiceKey) ?? NovelTtsVoice.storyteller.rawValue
        self.selectedVoice = NovelTtsVoice(rawValue: rawVoice) ?? .storyteller
        let savedSpeed = UserDefaults.standard.float(forKey: Self.speedKey)
        self.speedMultiplier = savedSpeed > 0 ? min(2.0, max(0.75, savedSpeed)) : 1.0
        super.init()
        synthesizer.delegate = self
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

    private func pickVoice(for preset: NovelTtsVoice) -> AVSpeechSynthesisVoice? {
        let zhVoices = AVSpeechSynthesisVoice.speechVoices().filter {
            $0.language.lowercased().hasPrefix("zh")
        }
        if !zhVoices.isEmpty {
            let targetGender: AVSpeechSynthesisVoiceGender = preset.preferFemale ? .female : .male
            let genderMatches = zhVoices.filter { $0.gender == targetGender }
            if let enhanced = genderMatches.first(where: { $0.quality == .enhanced }) ?? genderMatches.first {
                return enhanced
            }
            if let enhancedAny = zhVoices.first(where: { $0.quality == .enhanced }) {
                return enhancedAny
            }
            if let first = zhVoices.first {
                return first
            }
        }
        return AVSpeechSynthesisVoice(language: "zh-CN")
    }

    func start(chapterTitle: String, bodyParagraphs: [String], startIndex: Int = 0) {
        var all: [String] = []
        if !chapterTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            all.append(chapterTitle)
        }
        all.append(contentsOf: bodyParagraphs)
        guard !all.isEmpty else { return }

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

    private func speakCurrent() {
        guard isPlaying, currentParagraphIndex >= 0, currentParagraphIndex < paragraphs.count else { return }
        sessionToken += 1
        synthesizer.stopSpeaking(at: .immediate)

        let utterance = AVSpeechUtterance(string: paragraphs[currentParagraphIndex])
        utterance.voice = pickVoice(for: selectedVoice)
        utterance.pitchMultiplier = selectedVoice.basePitch
        let computedRate = selectedVoice.baseRate * (0.68 + 0.32 * speedMultiplier)
        utterance.rate = min(AVSpeechUtteranceMaximumSpeechRate, max(AVSpeechUtteranceMinimumSpeechRate, computedRate))
        utterance.postUtteranceDelay = 0.12
        synthesizer.speak(utterance)
    }

    func pause() {
        isPlaying = false
        sessionToken += 1
        synthesizer.stopSpeaking(at: .immediate)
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
        synthesizer.stopSpeaking(at: .immediate)
    }

    func skipParagraph(delta: Int) {
        guard !paragraphs.isEmpty else { return }
        currentParagraphIndex = min(max(0, currentParagraphIndex + delta), paragraphs.count - 1)
        if isPlaying {
            speakCurrent()
        }
    }

    func setVoice(_ voice: NovelTtsVoice) {
        selectedVoice = voice
        UserDefaults.standard.set(voice.rawValue, forKey: Self.voiceKey)
        if isPlaying {
            speakCurrent()
        }
    }

    func setSpeed(_ speed: Float) {
        speedMultiplier = min(2.0, max(0.75, speed))
        UserDefaults.standard.set(speedMultiplier, forKey: Self.speedKey)
        if isPlaying {
            speakCurrent()
        }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        Task { @MainActor [weak self] in
            guard let self = self, self.isPlaying else { return }
            if self.currentParagraphIndex + 1 < self.paragraphs.count {
                self.currentParagraphIndex += 1
                self.speakCurrent()
            } else {
                self.onChapterFinished?()
            }
        }
    }
}
