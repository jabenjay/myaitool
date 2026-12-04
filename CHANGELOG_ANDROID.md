# Android 更新日志

- 修复安卓端部分在线影视源播放报错（403 / `unexpected end of stream`）并优化本地容器直读：
  - 将 `sharedExoPlayer` 在线数据源升级为基于 `OkHttpClient` 的自定义 `BaseDataSource`，支持宽松 TLS 证书校验、15 秒短连接保活池、失败自动重试以及自动附加 `Referer` / `Origin` 请求头，解决光速/非凡等片源 403 防盗链及长连接复用断开报错。
  - 为 `localExoPlayer` 跳过 `.mp4`/`.mkv`/`.mov` 等标准容器的前导探测逻辑，直接由原生 `DefaultDataSource` 零额外开销读取（旧版转封装受损的 `.mp4` 需删除后重新下载 `.ts` 原流即可满帧流畅播放）。
