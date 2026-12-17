# Android 更新日志 (v394)

- 修复阅读器横向/仿真翻页遇到长段落时整段跳到下一页导致前一页大面积留白的问题，改为按剩余高度拆分长段并优先在标点处断句
- 番茄小说目录改为提取 `bookId` 后直连官方完整目录接口 `https://fanqienovel.com/api/reader/directory/detail?bookId=...`，解决只拿到第 58 章起 50 章的问题
