# Android 侧栏透底与胶囊加宽覆盖

2026-12-03，OPPO Find N5（PKH120，Android 17）从 1.0.46（110）保数据覆盖到 **1.0.47（111）**。

- 本版把中性磨砂盖层由 88% 降至 64%，搜索和设置的独立点击区各为 64dp × 48dp。隔离模拟器已验证相同底页下的磨砂轮廓，以及 413dp 和 320dp 窗口的两项外缘点击。
- `:app:assembleRelease :app:lintRelease :app:testDebugUnitTest` 通过。JVM 1,610 通过、12 跳过。Lint 0 错误。包名 `com.nanzhufeng.ai`，正式 APK 不可调试，v2／v3 证书与现装原包一致。
- 冻结包、设备临时包及现装 APK 摘要相同。首装时间、应用 UID、数据目录、CE／DE inode、安装来源、无障碍配置与可读 CHAT 诊断摘要一致。安装临时文件已清理，应用正常启动并进入前台。OPPO 界面观感和 WORK 私有库未直接核验。
- 冻结文件 `Nanfeng-AI-Android-1.0.47.apk`，28,738,411 字节。SHA-256 `7de5b4e8ae49603ddbcc48b9f1f4900479c4f185bc3b920e6f6cb8f13b0aaddb`。基线 `6a52898af5b7d5d4da3a285d5e52150b504d990d` 加工作树，411 个应用与构建输入核对一致。本次手机安装时，GitHub 发布为 1.0.44。
