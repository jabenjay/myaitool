# iOS 更新日志 (v365)

- 修复 `TvBoxRepository.swift` 中 `syncMergedSitePoolInBackground` 并发任务闭包内调用 `@MainActor` 方法 `cachedConfig(for:)` 及在 `??` 操作符内使用 `await` 导致的 Swift 编译报错。
