# AircraftWar2026

用 Android Studio 打开工程根目录。安装 Android SDK 36，使用 Android Studio 内置 JDK 或本机 JDK 17–25，选择 API 30 或更高的模拟器或真机。Windows 上也可以在工程根目录运行 `.\gradlew.bat :app:assembleDebug`。APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

开始前可选择简单、普通或困难，并设置音乐与音效。游戏中拖动英雄机，飞机会自动射击。暂停后可以继续或返回菜单。游戏结束后进入排行榜保存昵称和成绩，也可以跳过保存。排行榜可切换难度并删除单条记录，成绩保存在本机 SQLite 中。

| Git 分支 | 内容 |
| --- | --- |
| `task1` | 开题任务书核对 |
| `task2` | 四步 Android 迁移，保留独立提交 |
| `task3` | 难度选择、跳转、暂停、结算与音频 |
| `task4` | 排行榜和 SQLite 成绩存储 |
| `main` | Task 1–4 完整版本 |

[Task 1 核对](docs/TASK1.md) · [AI 使用日志](docs/AI-USAGE.md)

`.gradle/`、构建目录、IDE 缓存、本机 SDK 路径和密钥不纳入版本控制。Gradle Wrapper 和运行素材随工程提供。
