# Gemini 4 Neon 双端覆盖

2026-11-20，Android 和 macOS 正式版从 1.0.41 覆盖到 **1.0.42**。

- 深度档使用 `google/gemini-4-neon`，Argon 负责已有音视频识读。OpenRouter 标准估价为每百万输入、输出、缓存读取 Token 3、15、0.15 USD。真实对话与联网待验。
- Android Release 和 Lint 通过。OPPO 使用原签名不可调试 APK（code106）覆盖，现装哈希与候选匹配，启动后进入前台。首装时间、UID、数据目录、CE／DE inode、无障碍配置以及可读的 CHAT 诊断摘要一致。WORK 诊断摘要未取得。设备临时 APK 已清理。
- Mac DMG 校验通过。使用原 Apple Development 叶证书和 Bundle ID 覆盖，窗口正常打开。CHAT 和 WORK 会话及调用记录指纹一致。原 1.0.41 App 已备份。
- Android APK SHA-256 `034c1350f2eb654a4b05a24c823618e298caf423aa39f8e0b11ad93ec41cd5c7`。Mac DMG SHA-256 `2fa1f2ecb2dd4103372870a9b9e053e1f7b2cd5e953e420f49467737b284f4c2`，现装可执行文件 SHA-256 `26013b74747a5562fc5540647248506e2d3f0264189661beb9e158bc4e245c6f`。
