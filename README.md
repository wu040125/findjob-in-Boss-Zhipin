# BOSS 求职助手

面向 Windows 的本地 BOSS 直聘岗位搜索与首次投递工具。基于 [get_jobs](https://github.com/loks666/get_jobs) 二次开发；当前仅维护 BOSS，不提供后续聊天、AI代聊或其他平台投递。

## 使用

1. 从本仓库 Releases 下载 `BossJobAssistant-2.2.2-win-x64.exe`，双击启动。首次准备运行环境需要一些时间，无需另装 Java、Node 或 Gradle。需要 Windows 10/11 x64、.NET Framework 4.8 和已安装的 Google Chrome。
2. 启动器中可调整“本地每日上限”（默认120），点击保存、开启程序、打开工作台。修改上限不会清空已用次数；低于当天已用次数时剩余为0。这是本地自动化预算，不能改变平台实际限制。
3. 点击“检查登录”。复用本机登录资料；需要登录或验证时由你完成，正常后窗口自动最小化。
4. 填写自己的关键词、城市、薪资和排除条件，保存并确认。初次安装不预填任何人的求职经历或条件。
5. 选择只搜索、搜索并投递、投递本地岗位。后两种模式会联系招聘者，确认条件后由你开始。停止会等待任务线程退出；手动关闭任务浏览器也结束本轮。
6. 通过启动器关闭程序；只关闭网页不会结束后台服务。

本地工作台：`http://127.0.0.1:9527/boss/`。若仍开着旧版，请先通过旧启动器关闭它，再开启新版，避免端口冲突。同一软件升级会复用本机data目录；首次使用通用版时不自动导入原个人版账号或岗位库。

## 岗位与状态

- 只搜索：保存本轮岗位与链接，不联系招聘者，不消耗投递额度。
- 搜索并投递：只投递本轮符合条件的搜索命中。
- 投递本地：不继续搜索，打开当前详情复核条件后处理本地队列。
- 独立详情页可直接返回HTML，不要求一定出现详情JSON请求。薪资、城市、经验、学历和公司字段按当前页面复核；页面不展示职位类型时，仅同一组搜索条件的采集依据可补足这一字段。条件修改后依据不一致、资料不足或已不符合条件的岗位会跳过，请先按新条件搜索。
- 列表状态为待投递、已投递、已跳过、需核实；原因随记录展示。可能已经发送但缺少明确回执的岗位不自动重发。
- 岗位ID、招聘人ID及独立联系历史防重。删除库存明细仍保留联系历史及每日额度；重新搜到时恢复对应结果。直接删除全部数据库会丢失这些历史。
- “查看岗位”复用工具的登录上下文，重复查看复用专用标签；任务结束后再查看或清理。
- 平台明确通知已向BOSS发送消息后不再补发同一句，也不要求对方回复才确认成功。
- 排除词匹配公司名、岗位名、招聘者职位，英文字母不区分大小写；并非对整篇岗位描述做语义判断。薪资口径不明或必要筛选字段不足时跳过自动联系。

## 本地数据与隐私

程序文件：`%LOCALAPPDATA%\BossJobAssistant\app\版本号\`。

账号与个人数据：`%LOCALAPPDATA%\BossJobAssistant\data\`，包括 `browser-data`（Chrome登录资料）、`db/getjobs.db`（岗位/联系/额度/Cookie）及本机日志。不同电脑不会共享登录态。升级版本使用同一个data目录。

软件不包含上传个人数据的功能；正常使用时浏览器仍会向BOSS网站发送搜索或投递所需请求。请勿把data目录、Cookie、数据库、日志、HAR、简历或整个开发工作区公开上传。提交源码前运行隐私检查，构建脚本仅收集规定的运行依赖，不递归打包工作区。

空闲登录检查只观察现有页面，不主动刷新或额外访问站内心跳接口。登录到期或站内验证需要人工处理，程序不承诺不触发验证。

## 从源码构建

需要 JDK 21、Node 20+ 和 pnpm 10。

```powershell
cd front
corepack pnpm install --frozen-lockfile --ignore-scripts
node node_modules/next/dist/bin/next build
node scripts/copy-dist.mjs
cd ..
.\gradlew.bat test bootJar installPatchrightDriver
.\scripts\build-windows.ps1 -JavaHome $env:JAVA_HOME -NodePath (Get-Command node.exe).Source
python scripts/privacy-check.py --jar build/libs/get_jobs-2.2.2.jar --payload artifacts/payload-2.2.2.zip
```

产物在 `release/`，含EXE和SHA-256文件。发布文件由维护者手动上传到Release；不要把EXE或运行数据提交到Git。打包使用Node旁的LICENSE及JDK的legal目录，保留原始第三方声明。

也可传入 `-RuntimeHome 路径`，直接使用已经下载并核对SHA-256的Windows Java 21运行环境（本版为Eclipse Temurin），替代本机JDK的jlink步骤。无界面包验收：`python scripts/package-smoke.py release/BossJobAssistant-2.2.2-win-x64.exe`，只在全新临时目录测试，不登录或投递。

开发启动：`.\gradlew.bat bootRun`。首次自动创建空白数据库；不需要从别人的安装复制数据库。修改本地上限只允许本机启动器令牌接口，并在任务空闲时执行。

## 许可与来源

保留上游 **PolyForm Noncommercial License 1.0.0** 及 Required Notice，仅限非商业用途。依赖遵守各自许可证，见 [LICENSE](LICENSE) 和 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。本项目非BOSS直聘官方软件。
