# Android 更新日志 (v395)

- 修复 `BrowserScreen.kt` 第 4031 行正则转义字符 `\d` 导致的 Kotlin 编译错误（改为 `isNotEmpty() && all { it.isDigit() }`）
