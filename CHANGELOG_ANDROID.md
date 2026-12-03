# Android 更新日志

- **修复 Android 编译错误**：补全 `TvBoxScreen.kt` 缺失的 `KeyboardArrowRight` 图标导入，并将网盘登录二维码生成调用修正为 `QrCodeHelper.generateStyledQrBitmap`。
- **修复书城搜索历史遮挡搜索框问题**：将书城搜索输入框与历史记录列表的外层容器由 `Box` 改为 `Column`，历史记录正常在搜索框下方展开。
