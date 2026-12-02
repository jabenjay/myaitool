# iOS 更新日志 (v137)

### 优化
- **换源列表严格精确匹配剧名**：`refreshFullscreenSourcePicker` 与 `openFullscreenSourcePicker` 移除模糊包含（`localizedCaseInsensitiveContains`）匹配，仅保留与当前播放剧名完全一致（忽略首尾空格与大小写）的片源，防止换源时误跳到名称相近的其他影片。
