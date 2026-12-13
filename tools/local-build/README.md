# 本地构建工具 / Local build tools

上游的 gcnt Maven 私服（`nexuslite.gcnt.net`）目前无法访问（返回 526），`mvn package` 下载不到
`org.bukkit:bukkit` 服务端 jar、`SkyWarsReloaded-Extension`、`perworldinventory-kt` 等依赖，无法构建。
这里的脚本绕开它，直接用 `javac` 构建插件 jar。

The upstream gcnt Maven repository is unreachable, so `mvn package` cannot resolve some dependencies.
`build.sh` builds the plugin jar with `javac` instead.

## 构建方式 / How it works

| 部分 | 来源 |
|---|---|
| 核心模块 `SkyWarsReloadedCore` | 用本仓库源码以 `javac --release 8` 全量编译 |
| 公共依赖（WorldEdit、HolographicDisplays API、PartyAndFriends、json-smart） | 首次运行时从各自的公开仓库下载 |
| Skywars-Extension | 只在 gcnt 私服上有，用 `stubs/` 下的**仅编译用桩**代替，不会打进 jar；运行时只有服务器装了 Extension 才会用到 |
| PerWorldInventory | 公开仓库找不到，用 `PWI_JAR` 指定一个包含 `me/ebonjaeger/perworldinventory/**` 的 jar |
| NMS 适配（`nms/v1_8_R3` … `v1_21_R1`）和 SlimeWorldManager 实现 | 需要各版本 CraftBukkit 才能编译，从已有的 Skywars jar（`BASE_JAR`）中复制 |

打包前会运行 `linkcheck.py`：检查 jar 内所有对插件自身类的方法/字段引用都能解析、具体类实现了接口的全部方法。
有任何问题都不会输出 jar。

## 使用 / Usage

需要：Git Bash（Windows）或 bash、JDK 21、Python 3、curl，
以及 `~/.m2` 里已有 spigot-api 1.12.2、PlaceholderAPI 2.11.6、VaultAPI 1.7、jsr305 1.3.9、jetbrains annotations 22.0.0
（之前跑过一次 Maven 就会有）。

```bash
export JAVA21_HOME="/c/Program Files/Zulu/zulu-21"
export PWI_JAR="/path/to/a/jar/with/perworldinventory.jar"
# 可选: BASE_JAR、M2_REPO、WORK_DIR、OUT_JAR、CENTRAL（Maven 中央仓库镜像，默认阿里云）
bash tools/local-build/build.sh
# 输出: target/SWR-<版本>.jar
```

生成的 jar 核心类为 Java 8 字节码，可在 Java 8 上运行的服务端（如 Paper 1.12.2）使用。

## 测试客户端 / Test client

`mcbot.py` 是一个最简的 1.12.2（协议 340）离线模式客户端，用于在测试服上验证进服、自动加入、选择按钮等流程：
进服、回应心跳和传送确认，记录聊天、标题、换世界、被踢等事件，并可在指定秒数发送命令。

```bash
python mcbot.py 127.0.0.1 25565 BotA 120 bots.log "40:/sw again;60:/sw quit"
```

只能用于离线模式（`online-mode=false`）的测试服务器。
