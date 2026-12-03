# Android 侧栏磨砂修正版覆盖

2026-12-03，OPPO Find N5（PKH120，Android 17）从 1.0.45（109）保数据覆盖到 **1.0.46（110）**。

- 正式包包含侧栏快速聚焦、聊天底页左重右轻的连续磨砂、无移动分割线和中性浅色基底。 `:app:assembleRelease :app:lintRelease :app:testDebugUnitTest` 通过，JVM 1,610 通过、12 跳过。Lint 0 错误。
- 包名 `com.nanzhufeng.ai`，正式不可调试，APK v2／v3 证书与现装原包一致。冻结包、设备临时包、安装后读回 APK 摘要一致。安装后清理了本轮临时 APK，应用已正常启动并进入前台。
- 首装时间、应用 UID、数据目录、CE／DE inode、安装来源、无障碍配置及可读 CHAT 诊断摘要一致。侧栏动效已在硬件加速的隔离模拟器逐帧核验，OPPO 交互观感与 WORK 私有库未直接核验。
- 冻结文件 `Nanfeng-AI-Android-1.0.46.apk`，28,738,418 字节。SHA-256 `f5bef0f3a24a68dd4c88d9a3d700b2d5a37a4e353049889bc6a6fda6dd12cc10`。源码基线 `6a52898af5b7d5d4da3a285d5e52150b504d990d` 加工作树，411 个应用与构建输入核对一致。GitHub 发布仍为 1.0.44。
