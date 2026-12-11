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

## 角色动作

安装模组时，客户端和服务端均需安装 Minecraft 1.20.1 Forge 版 GeckoLib 4.8.5。联机时双方使用同一版 GI Action。

所有队伍角色共用第三人称移动动画。GeckoLib 播放 `assets/giaction/animations/player/common.animation.json` 中的片段，按 `assets/giaction/geo/player/common.geo.json` 中的骨骼层级计算姿势，然后应用到原版玩家模型。编辑片段时，关键帧时间使用秒，旋转使用度，位移使用模型像素。骨骼名称需与两份 JSON 对应。角色的队伍皮肤和原版装备层继续由玩家渲染器绘制。

## 导入武器

使用 Python 3.9 或更高版本和 Pillow。在仓库目录运行 `python tools/import_weapons.py`，从同级的 `materials/weapons/` 生成武器表、中英文文本和物品模型。素材位于其他位置时可传入 `--source <目录>`。用 `--check` 验证生成资源是否与源文件一致。

武器物品的 NBT 使用整型 `Level` 和 `Ascension`，默认值分别为 1 和 0。可用 `/give @s giaction:alley-hunter{Level:50,Ascension:3}` 查看完成 50 级突破后的数值。按住 `Shift` 查看故事，故事超出一页时按 `Z` 循环翻页。

## 圣遗物和还圣台

运行 `python tools/import_artifacts.py` 可从同级的 `materials/artifacts/sets/` 重新导入圣遗物。可用 `--source <目录>` 指定套装目录，用 `--check` 检查生成资源。还圣台的 SVG 和预览位于 `art/returning_table/`，用 `python tools/export_returning_table.py` 和 ImageMagick 导出贴图。

用上排两个金块、下方两排各两个木板合成还圣台。把圣遗物放入左侧强化槽，把金制材料或分解用圣遗物放入经验槽，把绿宝石材料放入资金槽。经验和资金按玩家保存在世界中，所有还圣台共用个人余额。普通材料放入即兑换，锁定或强化过的圣遗物需要确认分解。

在还圣台中按住 `Shift`，从金或绿宝石材料所在的物品栏槽位开始按住左键扫过其他材料，即可批量注入。圣遗物分解需单独放入经验槽。

在背包中对圣遗物按 `Ctrl + 左键` 可切换锁定。锁定的圣遗物仍可以丢弃。查看故事时按住 `Shift`，用 `Z` 循环翻页。

OP 权限至少为 2 级时，可使用 `/gi exp get [玩家]`、`/gi exp set <数值> [玩家]` 和 `/gi exp add <数值> [玩家]` 管理圣遗物经验。将 `exp` 换成 `ore` 可管理武器经验，换成 `fund` 可管理资金。玩家执行时默认操作自己，控制台需要指定在线玩家。余额范围为 0～999,999,999，`add` 支持负数，扣至 0 以下时归零，超出上限时拒绝本次操作。

2 级 OP 玩家可使用 `/gi-acs weapon <1–5>` 领取对应星级武器的全套突破耗材，或使用 `/gi-acs character` 领取通用的角色突破耗材。
