# 项目开发与交付规范（AGENTS.md）

## 1. 构建与单元测试
- 本项目使用零 Gradle 依赖的本地便携工具链，构建命令：
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\build.ps1
  ```
- 每次修改后必须确保 `build.ps1` 中的单元测试、`aapt2`、`javac`、`d8`、`apksigner` 全部通过。
- 本机签名私钥固定为 `d:\oneplus\_android_tools\local-debug.keystore`，切勿更换，否则手机端覆盖安装会报签名冲突。

## 2. 版本号与 GitHub Release 发布规范（必须执行）
- 每次功能改动或缺陷修复在编译发布前，必须同步递增 `AndroidManifest.xml` 中的 `android:versionCode` 和 `android:versionName`（例如 `v1.11.0`）。
- **每次本机编译完成后，必须使用 `gh` CLI 将 `build\countdown-widget-debug.apk` 发布到 GitHub 对应版本的 Release**（因为 GitHub Actions 可能限流，且本机签名与手机一致）：
  ```powershell
  $tag = "v<versionName>"
  gh release view $tag *> $null
  if ($LASTEXITCODE -eq 0) {
      gh release upload $tag build\countdown-widget-debug.apk --clobber
  } else {
      gh release create $tag build\countdown-widget-debug.apk --title $tag --notes "<中文更新说明>"
  }
  ```
- Release 产物文件名必须保持为 `countdown-widget-debug.apk`，供 App 内置 `AppUpdater` 自动检测与下载。

## 3. 安全与隐私约束
- 禁止将任何账号手机号、短信验证码、`token`、`refreshToken`、`deviceSN`、`VIN` 或服务器私钥提交进 Git 仓库或写入日志。
