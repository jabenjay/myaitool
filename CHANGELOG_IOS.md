# iOS 更新日志 (v138)

### 修复
- **修复 iOS CI 编译报错**：在 `TvBoxView.loadStreamInPlayer` 的本地 `.ts` 异步播放任务中为 `player.seek(to:)` 补充 `await`。
