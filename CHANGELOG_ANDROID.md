# Android 更新日志

- **修复 Android 编译错误**：修复 `QrCodeHelper.kt` 中 `OutputStorageHelper.saveStream` 传参类型为 `InputStream`，补全 `QrToolScreen.kt` 缺失的 `Icons.Rounded.Image` / `Icons.Rounded.Close` 导入（注意：若远端仓库仍残留 `app/src/main/java/com/github/catvod/crawler/Spider.kt` 需一并删除，以保留的 `Spider.java` 为准）。
