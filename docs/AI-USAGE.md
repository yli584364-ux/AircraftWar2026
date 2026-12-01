# AI 使用日志

| 求助事项 | 原有方案或代码 | 本次采纳的调整 | 核验方式 |
| --- | --- | --- | --- |
| 盘点可复用的 Windows 逻辑 | Swing 面板统一负责更新、绘图、输入和结算 | 迁移飞机、子弹、道具、工厂和策略，将单帧规则抽到 GameEngine | 核对碰撞、计分、敌机出界和多局独立状态 |
| 迁移画面和输入 | ImageIO 读取工作目录，鼠标更新飞行坐标 | Android 资源与 BitmapFactory，SurfaceView 子线程按 40 ms 更新和绘制，触摸换算为 512×768 逻辑坐标 | 通过 API 30 模拟器检查启动、拖动和暂停 |
| 接入难度和音频 | Swing 页面、Java Sound | Intent 传递难度和开关，主线程 Handler 处理结算，MediaPlayer 播放背景音乐，SoundPool 播放短音效 | 核对难度界面、开关、生命周期和前后台行为 |
| 迁移成绩榜单 | 文件 DAO 与桌面表格 | 复用 DAO 分层，改用 SQLite、ListView、自定义 BaseAdapter，按难度查询并按记录 ID 删除 | 在模拟器验证新增、重进应用保留及删除刷新 |
| 排查资源打包失败 | 在 XML 中配置 ListView 的 itemsCanFocus | 改为在 Activity 中调用 setItemsCanFocus | 重新构建、安装并打开排行榜 |

记录的是本次实际使用 AI 协助的内容，供课程验收时对照代码与验证结果。
