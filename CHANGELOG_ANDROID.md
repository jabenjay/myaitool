# Android 更新日志 (v158)

### 修复
- **修复安卓影视搜索直接闪退的问题**：`TvBoxSpiderManager` 加载 `spider.jar` 前增加 `classes.dex` 完整性校验与失败缓存；并将 `com.github.catvod.spider.Init.init(appContext)` 切换至主线程（`Dispatchers.Main`）安全执行，防止插件内部创建 `Handler` / `WebView` 时在后台线程因缺少 `Looper` 触发崩溃。
