# 南枫 AI

本地优先的个人 AI 工作台，支持 Android、macOS 与 Windows。


## Windows

[下载 Windows x64 1.0.53](https://github.com/nanzhufeng/Nanfeng-AI/releases/download/v1.0.53/Nanfeng-AI-Windows-1.0.53-Setup.exe)（未签名）。此版加快长对话、侧栏批量操作和搜索定位，并改善导入聊天的排版与历史卡片显示。

[Windows 发布源码](https://github.com/nanzhufeng/Nanfeng-AI/tree/v1.0.53) · [版本说明](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.53)

下图为同一界面源码的 Windows WebView2 隔离实窗预览，使用合成对话，视口为 1230 × 770。

| 聊天正文与侧栏 | 历史对话搜索 |
| --- | --- |
| ![Windows 聊天正文与侧栏](docs/release-previews/v1.0.53/windows-chat-light.jpg) | ![Windows 历史对话搜索](docs/release-previews/v1.0.53/windows-search.jpg) |

## 下载

- Android 1.0.80 · [下载 APK](https://github.com/nanzhufeng/Nanfeng-AI/releases/download/v1.0.80/Nanfeng-AI-Android-1.0.80.apk)
- macOS 1.0.80 · [下载 DMG](https://github.com/nanzhufeng/Nanfeng-AI/releases/download/v1.0.80/Nanfeng-AI-macOS-1.0.80.dmg)（Apple Development 签名，未公证）

[1.0.80 版本说明](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.80)

## 预览

### Android

| 新对话 | 全屏磨砂侧栏 |
| --- | --- |
| ![Android 新对话](docs/preview/android-conversation-1.0.80.jpg) | ![Android 全屏磨砂侧栏](docs/preview/android-drawer-1.0.80.jpg) |

Android 1.0.80 正式签名 APK，隔离 Android 模拟器（1140 × 2616，442 dpi）。

### macOS

| 新对话 | 设置 |
| --- | --- |
| ![macOS 新对话](docs/preview/macos-conversation-1.0.80.jpg) | ![macOS 设置](docs/preview/macos-settings-1.0.80.jpg) |

macOS 1.0.80，来自同一发布 DMG 对应的独立验收应用（1440 × 900 点），使用合成数据。

## 源码

| 目录 | 内容 |
| --- | --- |
| `app/` | Android |
| `desktop/` | macOS 与 Windows 共用的桌面端 |
| `protocol/` | 跨端协议 |
| `supabase/`、`upload-gateway/` | 可选云端组件 |

Windows 必须在 Windows 原生环境单独构建、签名和验收；macOS 包不能替代 Windows 包。

开发规则与当前状态见 [AGENTS.md](AGENTS.md) 和 [当前交接](docs/CURRENT_HANDOFF.md)。
