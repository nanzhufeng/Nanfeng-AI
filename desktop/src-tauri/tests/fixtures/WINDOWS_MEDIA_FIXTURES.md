# Windows 合成媒体夹具

这些文件仅用于离线测试，不包含用户或第三方素材。

- `windows-video-red.mp4`：Windows MediaClip.CreateFromColor，RGBA 230/25/25/255，1秒，H.264 MP4，320×180。
- `windows-video-blue.mp4`：RGBA 25/25/230/255，1秒，180×320。
- `windows-image-red.png` / `windows-image-blue.png`：对应RGB、尺寸的8-bit RGB PNG，逐行filter=0、std zlib压缩。

视频生成器是`desktop_windows_video_thumbnail.rs`中的ignored测试`generate_windows_video_fixtures`，使用Windows自带编码器，不需要ffmpeg。仅在目标两个文件均不存在时显式运行：

```powershell
cargo test --manifest-path desktop/src-tauri/Cargo.toml --locked generate_windows_video_fixtures -- --ignored --nocapture
```

不会覆盖已有夹具。编码器版本可能影响二进制字节，因此以图像尺寸、比例、主色及实际解码行为断言，不断言生成文件的跨机器固定hash。正式回归使用仓库现有文件。
