# 模型更新双端覆盖

2026-11-21，南枫 AI 从 1.0.42 保数据覆盖至 **1.0.43**。

- Android Release 和 Lint 通过。OPPO 上 `com.nanzhufeng.ai` 现装版本码 107，非 Debug，签名与上一版一致。现装 APK SHA-256 与冻结包相同，正常进入前台。首装时间、UID、数据目录、CE／DE inode、无障碍配置及可读的 CHAT 诊断摘要一致。WORK 私有库未核验。Android 安装来源三项读回一致。设备临时 APK 已清理。
- Mac DMG 校验通过。使用同一 Apple Development 叶证书和 Bundle ID 覆盖后，应用窗口正常打开。CHAT 和 WORK 的会话、调用记录指纹一致。1.0.42 App 已留备份。
- 安装包内核对了 GPT-6.2 Astra、RelayCore Gemini 4 Hydrogen／Carbon、Qwen4 Max／Qwen3.8 Flash。真实推理、联网和 RelayCore 实扣未测。GitHub 发布未执行。

| 产物 | 字节数 | SHA-256 |
|---|---:|---|
| Android APK | 28722054 | `3721c0307b97b29c6c4f7e940bcf0f80156f6af14f39d2aa5eeff7524c12878b` |
| Mac DMG | 17597007 | `788fa9e16084688fe23574d9585544c920093d300b4347d1b39f3c4161779a64` |

Mac 现装可执行文件 SHA-256 为 `7f7c79bcc9d36ded1f0a8c4f388075f20254357a6d4b5dbf7212bb1ad1b574c5`。构建来自 `4dfa20e1946e09489bccaedc413f7ee5ddc3f970` 加当前工作树，597 个清单输入在冻结后读回一致。
