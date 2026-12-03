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

## 导入武器

使用 Python 3.9 或更高版本和 Pillow。在仓库目录运行 `python tools/import_weapons.py`，从同级的 `materials/weapons/` 生成武器表、中英文文本和物品模型。素材位于其他位置时可传入 `--source <目录>`。用 `--check` 验证生成资源是否与源文件一致。

武器物品的 NBT 使用整型 `Level` 和 `Ascension`，默认值分别为 1 和 0。可用 `/give @s giaction:alley-hunter{Level:50,Ascension:3}` 查看完成 50 级突破后的数值。按住 `Shift` 查看故事，故事超出一页时按 `Z` 循环翻页。
