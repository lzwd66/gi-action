# GI Action

GI Action 是一个面向 Minecraft Java 版 1.20.1 的 Forge 模组。当前版本提供基础开发框架。

## 开发环境

使用 64 位 JDK 17 和 Forge 47.4.28。项目自带 Gradle Wrapper，首次构建需要联网下载依赖。

```powershell
.\gradlew.bat build      # 生成 build/libs/giaction-0.1.0.jar
.\gradlew.bat runClient  # 启动开发客户端
.\gradlew.bat runServer  # 启动开发专用服务端
```

在 macOS 或 Linux 上使用 `./gradlew` 执行相同的任务。开发客户端和服务端的运行文件位于 `run/`。
