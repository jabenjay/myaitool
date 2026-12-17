# iOS 更新日志 (v385)

## 在线神经语音 TTS 与 8 种音色
- **内置在线神经语音引擎（免 Key）**：默认切换为 `在线神经语音`，使用原生 `URLSessionWebSocketTask` 直连 Microsoft Edge 新版 Read-Aloud WebSocket 接口（`api.msedgeservices.com`），配合 `AVAudioPlayer` 播放并自动预加载下一段；异常时自动提示并无缝回退到系统 `AVSpeechSynthesizer`。
- **扩展至 8 种中文神经音色（4列网格）**：新增 `说书大师`（云健）、`沧桑大叔`（云泽）、`清朗男声`（云希）、`播音男声`（云扬）、`温甜女声`（晓晓）、`活力女声`（晓伊）、`少年正太`（云夏）、`东北晓北`（东北方言）。
- **可选自定义 HTTP TTS 接口**：听书面板内支持折叠展开填写 OpenAI 兼容接口地址（`/v1/audio/speech`）及可选 API Key，留空即使用内置 Edge 神经语音。
- **引擎切换与状态提示**：支持在 `在线神经语音` 与 `系统语音` 间实时切换，悬浮播放条同步显示当前引擎前缀（`在线` / `系统`）。
