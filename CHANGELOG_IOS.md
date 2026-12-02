# iOS 更新日志 (v153)

### 优化与修复
- **大幅提升剧集提前缓冲能力**：`AVPlayerItem.preferredForwardBufferDuration` 由 `30s` 提升至 `600s`（最多提前预加载 10 分钟后续分片），大幅降低播放途中反复停顿概率。
- **修复转圈缓冲后卡住不自动继续播放的问题**：实时检测已缓冲时长，当 `isPlaybackLikelyToKeepUp` 或前方已缓冲满 `2.5s` 时，自动触发 `playImmediately(atRate:)` 恢复播放，无需手动再点播放键。
