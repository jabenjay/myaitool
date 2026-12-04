# iOS 更新日志

- 修复 iPad 横屏下退出影视/视频播放器返回主页时偶发自动强制切回竖屏、且旋转设备后无法恢复横屏的问题：
  - 在 `OrientationManager` 中新增 `restoreDefault()`：iPad 端默认支持全方向（`.all`），退出页面或退出全屏时不强制触发 `.portrait` 几何锁定，保持当前横竖屏状态并可随时自由跟随设备旋转；iPhone 端保持退出全屏自动回正竖屏。
