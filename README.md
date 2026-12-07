# 南枫 AI

本地优先的个人 AI 工作台，支持 Android、macOS 与 Windows。


## Windows

[下载 Windows x64 1.0.44 更新 3](https://github.com/nanzhufeng/Nanfeng-AI/releases/download/v1.0.44-windows.3/Nanfeng-AI-Windows-1.0.44-Setup.exe)（未签名）。此版改进长消息搜索、同一对话逐处定位和侧栏操作。

[Windows 源码](https://github.com/nanzhufeng/Nanfeng-AI/tree/codex/windows-release-1.0.44-windows.3) · [版本说明](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.44-windows.3)

以下两张图来自与发布版前端输入一致的 Windows 隔离实窗，使用合成会话，视口为 1230 × 770。

| 浅色聊天与侧栏 | 历史对话搜索 |
| --- | --- |
| ![Windows 浅色聊天与侧栏](docs/release-previews/v1.0.44-windows.3/windows-chat-light.jpg) | ![Windows 历史对话搜索](docs/release-previews/v1.0.44-windows.3/windows-search.jpg) |

## 下载

- Android 1.0.52 · [下载 APK](https://github.com/nanzhufeng/Nanfeng-AI/releases/download/v1.0.52/Nanfeng-AI-Android-1.0.52.apk)
- macOS 1.0.52 · [下载 DMG](https://github.com/nanzhufeng/Nanfeng-AI/releases/download/v1.0.52/Nanfeng-AI-macOS-1.0.52.dmg)（Apple Development 签名，未公证）

[1.0.52 版本说明](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.52)

## 预览

### Android

| 对话 | 全屏磨砂侧栏 |
| --- | --- |
| ![Android 对话](docs/preview/android-conversation-1.0.52.jpg) | ![Android 全屏磨砂侧栏](docs/preview/android-drawer-1.0.52.jpg) |

Android 1.0.52 正式 APK，Pixel 7 隔离模拟器（1080 × 2400），合成会话。

### macOS

| 对话 | 历史搜索 |
| --- | --- |
| ![macOS 对话](docs/preview/macos-conversation-1.0.52.jpg) | ![macOS 历史搜索](docs/preview/macos-search-1.0.52.jpg) |

macOS 1.0.52，来自同一 DMG 的独立验收应用（约 1440 × 900 点），使用合成数据。

## 源码

| 目录 | 内容 |
| --- | --- |
| `app/` | Android |
| `desktop/` | macOS 与 Windows 共用的桌面端 |
| `protocol/` | 跨端协议 |
| `supabase/`、`upload-gateway/` | 可选云端组件 |

Windows 必须在 Windows 原生环境单独构建、签名和验收；macOS 包不能替代 Windows 包。

开发规则与当前状态见 [AGENTS.md](AGENTS.md) 和 [当前交接](docs/CURRENT_HANDOFF.md)。
