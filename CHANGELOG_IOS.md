# iOS Changelog

## v382
- **修复 iOS 端编译错误**：
  - 将 `BrowserView.swift` 中 `extractTocJs` 改为原始多行字符串 `#"""..."""#`，避免 JS 正则转义被 Swift 报错。
  - 修正 `NovelReaderManager.swift` 中 `decodeHTML` 的参数名为 `contentType:`。
