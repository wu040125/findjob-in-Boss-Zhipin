# 第三方软件与来源

本项目基于 [loks666/get_jobs](https://github.com/loks666/get_jobs) 修改，保留原始 `LICENSE` 中的 Required Notice 与 PolyForm Noncommercial License 1.0.0。此衍生版本继续按该许可分发，仅限非商业用途，不声明为 BOSS 直聘官方软件。

Windows分发包包括以下运行依赖，各依赖仍适用其自身许可证：

- OpenJDK（本版使用 Eclipse Temurin）的 Java 21运行环境：GPLv2 with Classpath Exception；完整各模块声明位于 `runtime/legal/`，根目录声明随运行环境保留。
- Node.js：MIT及所带第三方许可，完整文本位于 `node/LICENSE`。
- Patchright：Apache-2.0及随包第三方声明，位于 `patchright-driver/package/LICENSE` 与包内相关文件。
- Playwright、Spring Boot、MyBatis-Plus、SQLite JDBC、Jackson等Java依赖：各自许可证随依赖JAR或项目提供。打包保留其原始依赖文件。

Chrome由用户自行安装，本分发包不包含Chrome、浏览器用户资料、账号Cookie、个人简历或岗位记录。
