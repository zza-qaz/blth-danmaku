# BLTH-Danmaku（新模块，独立仓库）

B站直播弹幕自动化 LSPosed 模块。**与旧仓库 `blblhook` 完全无关，独立工程、独立包名。**

- 包名 / applicationId：`com.blth.newdanmaku`
- 入口类（`assets/xposed_init`）：`com.blth.newdanmaku.MainHook`
- 目标应用：`tv.danmaku.bili`（仅主进程）
- 配置通道：`content://com.blth.newdanmaku.config/config`

## 功能

- 打开模块 App → 功能列表式配置页：弹幕内容（一行一条，顺序轮换）、每房条数、轮数、间隔、
  开播跳过、当天去重、常驻房号与常驻间隔、悬浮窗开关
- 保存后打开 B站 自动遍历房间发送；悬浮窗在直播间显示实时状态（单击收起/展开，长按清空当天记录）
- 房间清单可手动填写；扫码拉取粉丝团房间属于下一期

## 编译

1. 新建 GitHub 仓库（公开），把本目录全部文件推上去
2. Actions 会自动执行 `gradle assembleDebug`，artifact 名 `BLTH-Danmaku-debug-apk`
3. 若撞 Maven 429，`settings.gradle` 已预置阿里云镜像，多数情况可绕过；仍失败就 Re-run failed jobs

## 安装

1. LSPosed 里安装模块 APK
2. 在 LSPosed 里勾选作用域：**B站（tv.danmaku.bili）**
3. 重启 B站；先打开模块 App 配置并保存，再打开 B站即可自动运行

## 风险

仅供个人学习使用。自动化发送弹幕可能导致账号被限制或封禁，使用前请自行评估；请勿扩散或用于他人账号。
