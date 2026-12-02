# Android 更新日志 (v154)

### 修复
- **修复 Android `spider.jar` 插件站（玩偶哥哥、网盘聚合等）搜不到结果的问题**：
  - 加载 `DexClassLoader` 后自动反射调用 `com.github.catvod.spider.Init.init(context)` 完成全局上下文初始化；
  - 修复 `resolveExtString` 误将插件 `ext`（如网站基址 URL）下载成整页 HTML 传入 `init` 的问题；
  - 为插件站搜索放宽单站超时至 `8.5s`，并将 jar 加载/初始化/搜索异常实时输出到「搜索日志」方便排查。
