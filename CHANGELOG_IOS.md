# iOS 更新日志

- **修复 iOS 编译错误**：修复 `LegadoReaderView.swift` 中 `@MainActor` 隔离方法 `getOrderedSubscriptions()` 在 `Task.detached` 中未标记 `await` 导致的 Swift 编译报错。
