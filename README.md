# AircraftWar2026

用 Android Studio 打开工程根目录。安装 Android SDK 36，使用 Android Studio 内置 JDK 或本机 JDK 17–25，选择 API 30 或更高的模拟器或真机。Windows 上也可以在工程根目录运行 `.\gradlew.bat :app:assembleDebug`。APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

开始前可选择简单、普通或困难，并设置音乐与音效。游戏中拖动英雄机，飞机会自动射击。暂停后可以继续或返回菜单。游戏结束后进入排行榜保存昵称和成绩，也可以跳过保存。排行榜可切换难度并删除单条记录，成绩保存在本机 SQLite 中。

| Git 分支 | 内容 |
| --- | --- |
| `task1` | 开题任务书核对 |
| `task2` | 四步 Android 迁移，保留独立提交 |
| `task3` | 难度选择、跳转、暂停、结算与音频 |
| `task4` | 排行榜和 SQLite 成绩存储 |
| `task5` | 双人房间、分数同步和在线榜单 |
| `task6`、`main` | 增加本机战绩统计、联机回归测试的结项版 |

## 两台设备联机

1. 在装有 JDK 17 或更高版本的电脑上，从项目根目录运行 `.\server\run.bat`，看到 `AircraftWar listening on 8888` 后保留窗口。也可在 `server` 目录运行 `javac -encoding UTF-8 --release 17 -d build src/*.java`，然后运行 `java -cp build GameServer`。结束演示时用 Ctrl+C 停服。启动脚本使用服务器工作目录下的 `scores.bin` 保存榜单。
2. 两台 Android 模拟器均可填 `10.0.2.2`。真机连接同一局域网后填写电脑在该网络中的 IPv4 地址。只填写主机名或 IP，客户端固定使用 TCP 8888。两台设备需能访问同一个服务端。
3. 房主选难度，进入「双人对战」，填昵称，创建房间。另一端填昵称和四位房间号并加入。两人点击准备后，以房主难度开始。每人独立操作自己的飞机，顶部显示对方生命、得分和剩余秒数。
4. 一方阵亡后保留比分并等待。双方阵亡或 120 秒到时，服务器结算并将两条成绩写入「在线 · 对战」。主动离开、进入后台或连接超时按退出处理，对方获胜，退出局不进榜。
5. 单机结束后点「排行榜」保存昵称。在「本机」列表中点「上传」并确认，可通过「服务器」修改地址。失败后保留本机成绩，可再次点击上传。在另一台设备选择「在线 · 单机」及对应难度，点「刷新」。删除仅作用于本机。本机战绩统计只计入已保存的单机成绩。

## 通信和验证

客户端与服务端通过数据流按固定字段顺序交换字符串、整数和布尔值。每条对战连接绑定一个房间席位，首次发送 CREATE 或 JOIN。后续按约 180 ms 加往返耗时的间隔交换准备状态、分数和生命值，服务端返回房间阶段、对手状态、剩余时间及结算结果。单机 UPLOAD 用 UUID 去重，TOP 按难度和模式取前 100 条。服务端面向课程局域网演示，使用明文 TCP，分数由客户端计算。

在 `server` 目录编译测试 `javac -encoding UTF-8 --release 17 -d build src/*.java test/ProtocolTest.java`。用独立端口和**全新**文件启动测试服，例如 `java -cp build GameServer 18889 build/test-scores.bin`。另一个终端在相同目录运行 `java -cp build ProtocolTest 18889`。重复测试时更换文件名。测试覆盖满房拒绝、双方准备、实时成绩、阵亡锁分、平局、断线和重复上传。

[Task 1 核对](docs/TASK1.md) · [AI 使用日志](docs/AI-USAGE.md)

`.gradle/`、构建目录、IDE 缓存、本机 SDK 路径和密钥不纳入版本控制。Gradle Wrapper 和运行素材随工程提供。
