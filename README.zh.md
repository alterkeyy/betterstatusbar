# BetterStatusBar

[English](./README.md) | **简体中文** | [开发路线图](./ROADMAP.md)

一个 LSPosed 模块，原先从 [StatusBarBrightnessGesture](https://github.com/mbatthew/StatusBarBrightnessGesture) fork 而来。允许您通过在状态栏上水平滑动来控制屏幕亮度 — 无论通知栏开启还是关闭，甚至在锁屏界面下均可正常工作。

## 2.2.1 更新内容

下拉通知栏后再横移，手势仍由系统处理。取消亮度滑动时清除临时预览，不写入最终亮度。主页会提示设置是否已同步到系统。按下文授权后，点击「同步设置」即可补写现有配置。自定义 Intent 支持相对类名和完整类名。

## 2.2.0 更新内容

应用基于 [oneui-design](https://github.com/tribalfs/oneui-design) 和 SESL 8 开发，加入 One UI 9 风格的悬浮底栏。切换设置、主页和日志时保留各页滚动位置。主页显示模块在应用进程内的激活状态。设置页按电池图标、时钟和状态栏空白处分组，方便配置单击、双击和长按操作。

需要支持 **LibXposed API 102 或更高版本**的框架。作用域中的系统界面负责手势，模块自身用于显示激活状态。更新后请重启设备，当前未启用热重载。

## v2.0.0 (LibXposed) 更新内容

- **迁移至 LibXposed (API 101)**：提升了性能，并能更好地兼容现代版本的 LSPosed。
- **自定义点击操作**：可以为电池图标、时钟或状态栏空白区域分配单击、双击或长按操作。
- **系统快捷切换**：直接从状态栏切换深色模式、省电模式或锁定屏幕。
- **触感反馈**：调节亮度或触发操作时提供细微的震动反馈。
- **相对亮度调节**：可选择基于当前亮度进行增量调节，而非绝对位置调节。
- **滑动灵敏度**：调整相对模式下滑动相同距离时的亮度变化幅度。
- **手势日志**：内置日志查看器，用于调试手势检测和偏好设置更新。

## 运行要求

- **Android 13** 或更高版本 (SDK 33+)
- [Magisk](https://github.com/topjohnwu/Magisk) (已植入 root 权限)
- 提供 **LibXposed API 102 或更高版本**的 LSPosed 或其他框架

## 安装方法

1. 从 [GitHub Releases](https://github.com/alterkeyy/betterstatusbar/releases/latest) 或 [LSPosed 模块仓库](https://modules.lsposed.org/module/dev.module.betterstatusbar/)安装 APK。
2. 打开 LSPosed → 模块 → 启用 **betterstatusbar**。
3. 确保作用域包含 **系统界面 (System UI)**。
4. 重启设备。
5. 打开应用并配置您的偏好设置。

### 一次性 ADB 设置 (确保重启后切换功能持久生效)

通过 ADB 连接您的设备并运行：
```bash
adb shell pm grant dev.module.betterstatusbar android.permission.WRITE_SECURE_SETTINGS
```
授权后返回应用主页，点击「同步设置」。应用会补写已有偏好，并逐项检查系统保存的值。此权限通常在重启和覆盖更新后仍然有效。

## 使用说明

- **向右/左滑动**：在状态栏上水平滑动以增加或降低亮度。
- **点击操作**：
  - **电池图标**：单击查看电池使用情况，或自定义为其他操作。
  - **时钟**：单击查看闹钟，或自定义为其他操作。
  - **空白区域**：双击进入休眠/锁定屏幕（需配置）等。
- **随时随地使用**：在锁屏、通知栏开启或使用应用时均有效。
- **指示器**：一个非侵入性的百分比悬浮窗会跟随您的滑动，颜色采用系统壁纸的强调色。

## 设置选项

打开应用可配置：
- **手势**：启用/禁用亮度滑动和点击操作。
- **亮度模式**：选择绝对调节（基于位置）或相对调节（基于增量）。
- **触感**：调整震动反馈强度（从无到强）。
- **灵敏度**：设置相对模式下的亮度变化幅度。
- **自定义操作**：为以下区域映射单击、双击和长按：
  - 电池图标
  - 时间/时钟
  - 状态栏背景
- **操作类型**：
  - 启动 Intent (系统闹钟、电量使用等)
  - 切换深色模式
  - 切换省电模式
  - 锁定屏幕
  - 更多功能待添加...

## 兼容性

适用于大多数基于 AOSP 的 Android 13+ ROM，包括：
- Pixel 官方系统 (GrapheneOS, CalyxOS)
- LineageOS 及其衍生版 (crDroid, EvolutionX, DerpFest 等)

**注意**：可能不适用于高度定制的 ROM（如 MIUI/HyperOS, OriginOS 等），因为它们通常替换了标准的 SystemUI 状态栏类。

## 历史测试环境（API 102 迁移前）

- Samsung Tab S8, OneUI 8 Android 16, 最新版 LSPosed v2.0.3

API 102 迁移后的版本仍需在支持 API 102 的框架上完成实机验证。

## 构建检查与自动发布

构建需要 JDK 21、Android SDK Platform 37.1 和 Build Tools 37.0.0。应用仍以 Android 16 为目标，最低支持 Android 13。下载 GitHub Packages 依赖时，在 Git 已忽略的 `local.properties` 中设置 `gpr.user` 和 `gpr.key`，或使用环境变量 `GITHUB_ACTOR` 和 `GITHUB_PACKAGES_TOKEN`。令牌需有包读取权限，请勿提交凭据。

```sh
python3 app/src/test/python/test_maintenance_contract.py
./gradlew test lint :app:assembleDebug :app:assembleRelease
```

正式版本采用 `MAJOR.MINOR.PATCH` 语义化版本：不兼容改动升 MAJOR，兼容的新功能升 MINOR，兼容的问题修复升 PATCH。发版前先将 `gradle.properties` 中的 `appVersionName` 更新为新版本，再在已进入 `main` 的提交上打对应标签 `vMAJOR.MINOR.PATCH`。Android 的 `versionCode` 仍使用单调递增的提交计数，只作为安装器内部编号，不再拼进对外版本名。

任意分支 push 和面向 `main` 的 PR 都运行 Debug 与 Release 单测、Lint 与 Debug 构建，并上传带提交 SHA 的 APK artifact。每次推送到 `main` 还会发布签名预发布版，例如 `2.1.122-main.42.1+abcdef0`，不会覆盖最新稳定版。推送已合入 `main` 的 SemVer 标签（如 `v2.1.122`）会发布正式 APK 和 SHA-256 校验文件。发布流程会检查签名密钥兼容性，以及 APK 的包名、版本和签名，确保能升级现有 `2.1.121` 安装包。

仓库 Actions Secrets 已配置为与旧版兼容的 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS` 和 `KEY_PASSWORD`。不要把密钥文件或密码提交到 Git。

发版前检查页面切换、屏幕旋转、设置保存和日志刷新。验证亮度手势需要在支持 API 102 的框架中启用模块并勾选系统界面。

## 贡献

欢迎提交 Pull Request 或开 Issue 讨论新功能和错误修复！

## 致谢

本项目的创建离不开以下优秀的开源项目：
[mbatthew/StatusBarBrightnessGesture: LSPosed 模块 — 在 Android 12+ 上滑动状态栏控制亮度](https://github.com/mbatthew/StatusBarBrightnessGesture)

## 许可证

本项目采用 MIT 许可证 - 详情请参阅 [LICENSE](./LICENSE) 文件。
