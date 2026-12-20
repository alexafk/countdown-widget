# 日历倒计时桌面小工具（Nova Launcher 原生 App Widget）

轻量、零第三方重依赖的原生 Android 桌面倒计时小工具（纯 Java + Android SDK + XML），支持 Android 8.0 ~ Android 15（`minSdkVersion 26` / `targetSdkVersion 35`）。

## 主要功能
- **多实例独立配置**：可在桌面放置多个倒计时组件，每个组件独立设置标题、目标日期与外观。
- **倒计时 / 当天 / 正向已过去天数**：严格按本地自然日计算差值（`java.time.LocalDate`），如 `2026-12-20` → `2027-01-01` 显示 `还有 12 天`；当天显示 `就是今天`；过期后显示 `已过去 X 天`。
- **自由缩放**：默认 `2×1`，支持在 Nova Launcher 横纵自由缩放；缩小至 `1×1` 时自动切换为紧凑布局。
- **外观自定义**：支持跟随系统 / 浅色 / 深色 / 纯透明背景、背景透明度 `0% ~ 100%`、6 种强调色预设，并提供实时预览。
- **跨午夜自动刷新**：`AlarmManager.setAndAllowWhileIdle`（无需敏感权限）+ 系统日期/时间/时区/重启广播 + 定期兜底刷新。

## 通过 GitHub Actions 构建
推送到 `main` 分支或手动触发 `Build Android APK` 工作流，完成后即可在 Actions Artifacts 中下载 `countdown-widget-debug.apk`。

## 安装与使用
```bash
adb install -r countdown-widget-debug.apk
```
1. 长按 Nova Launcher 桌面空白处 → **小工具**。
2. 找到 **日历倒计时** 并拖动到桌面。
3. 在配置页设置标题、目标日期与外观，保存即可。
4. 点击桌面上的小工具可随时重新编辑。
