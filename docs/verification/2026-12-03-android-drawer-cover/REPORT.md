# Android 全屏磨砂侧栏覆盖

2026-12-03，OPPO Find N5（PKH120，Android 17）保留数据从 1.0.44（108）升级到 **1.0.45（109）**。

- **构建。** `:app:assembleRelease :app:lintRelease :app:testDebugUnitTest` 通过。JVM 1,608 通过、12 跳过。Lint 0 错误。正式 APK 包名 `com.nanzhufeng.ai`，不可调试，v2／v3 签名与原安装证书一致。基线 `6a52898af5b7d5d4da3a285d5e52150b504d990d` 加工作树，411 个应用源码和构建输入读回一致。
- **覆盖与启动。** 临时 APK 和现装 APK 的 SHA-256 均与冻结本地 APK 一致。安装成功，设备临时 APK 已清理，应用已启动并处于前台。首装时间、应用 UID、数据目录及 CE／DE inode、安装来源、无障碍配置和可读 CHAT 诊断摘要一致。
- **交互边界。** 侧栏滑动和磨砂效果已在隔离模拟器的外屏及展开屏尺寸验证。OPPO 的界面手感与 WORK 私有库未直接核验。
- **冻结文件。** `Nanfeng-AI-Android-1.0.45.apk`，28,738,428 字节。SHA-256 `ab32d49e162abf5eb803c7e5501bc12b91f367f6c84c28161a11057756a50c90`。GitHub Release 仍为 v1.0.44。
