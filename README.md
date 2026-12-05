# dsh-idea-bridge-plugin

> **English** — The **IntelliJ IDEA side** of the DeepSeek Harness bridge. Docks the DSH web panel
> into a JCEF tool window, relays the IDE's MCP tools to DSH, and opens file references at an exact
> line through a small local HTTP endpoint (`OpenFileDescriptor(...).navigate(true)`).
> Rebuilt from the published 1.0.8 binary with Fernflower; upstream:
> [Chocomintopia/dsh-jetbrains-plugin](https://github.com/Chocomintopia/dsh-jetbrains-plugin) (MIT).
> Install: copy `releases/dsh-idea-bridge.jar` into `plugins\dsh-ide-bridge\lib\` and restart the IDE.

DeepSeek Harness 的 **IDEA 侧**插件：把 DSH Web 面板嵌进 IDE 工具窗口，并补齐面板需要而
MCP 给不了的能力（打开文件到行）。

## 与 DSH 侧插件的关系

本仓库只包含 **IDEA 侧**的 Java 插件；DSH 侧（Node 插件、Host、面板页面）在同目录的
[`dsh-ide-bridge-host`](https://github.com/463010817/dsh-ide-bridge-host) 仓库：

```
dsh-idea-bridge/
├─ dsh-idea-bridge-plugin/   ← 本仓库（IDEA 侧：JCEF 外壳 + MCP relay + 打开文件）
└─ dsh-ide-bridge-host/     ← DSH 侧（dsh-plugin/…，面板与 Host）
```

两边通过 `%LOCALAPPDATA%\dsh-ide-bridge\` 下的文件通信：

| 文件 | 写方 | 读方 |
|---|---|---|
| `bridge.json` | DSH 侧插件 | 本插件（加载面板 URL） |
| `ide-project.json` | 本插件 | DSH 侧（注册 IDE 项目） |
| `openfile-bridge-<pid>.json` | 本插件 | DSH Host（找端口调打开文件） |

## 功能

- 读取 `bridge.json`，把已运行的 DSH 桌面实例的签名 URL 加载进 JCEF 工具窗口
- 桌面端重启、token 轮换后自动重连（`BridgeWatcher`）
- 把 IDE 的 MCP 工具转发给 DSH（`McpRelayServer`，64343 → 64342）
- 面板主题跟随 IDE 外观与编辑器配色（`PanelTheme`）
- 编辑器右键「发送选中代码到 DSH」（`SendSelectionAction`）
- 无需重启 IDE 直接重载面板（`ReloadPageAction`）
- **打开文件到指定行**（`OpenFileBridge`）：本地 HTTP 服务 `127.0.0.1:64350..64370`，
  `GET /open?path=…&line=…&cwd=…` → `new OpenFileDescriptor(project, file, line - 1, 0).navigate(true)`
  （这一项原先由独立的 `dsh-openfile` 插件提供，现已合并进来）

## 来源与重建方式

本插件基于已发布的 **1.0.8** 二进制 jar：

```
dsh-ide-bridge-idea-1.0.8.jar
```

其上游是 [Chocomintopia/dsh-jetbrains-plugin](https://github.com/Chocomintopia/dsh-jetbrains-plugin)
（MIT）。1.0.8 这个 fork 的源码未公开，因此本仓库的 Java 源码是用 **Fernflower**
（IntelliJ 自带的反编译器）从该 jar 反编译得到，并做了少量手工修补：

- `BridgeWatcher`：lambda 内局部变量与构造参数同名 → 改名
- `DshWebToolWindowFactory`：`AtomicReference.getAndSet` 的擦除泛型 → 显式转换
- `McpRelayServer`：循环变量重名、`List` 缺泛型 → 改名 / 补 `List<String>`
- `PanelTheme`：lambda 内变量与外层同名 → 改名

反编译源码与二进制行为一致（同一份 class 的等价表示）。**MIT 许可允许这种再分发与修改**，
原版权声明保留在 `LICENSE` 中。

合并进本仓库的 `OpenFileBridge` 为新增代码（无上游），逻辑见上文。

## 构建

需要本机安装 IntelliJ IDEA（脚本默认 `D:\Program Files\JetBrains\IntelliJ IDEA 2026.3`，
可用 `-IdeRoot` 覆盖）：

```powershell
powershell -File build.ps1
```

产物：`releases/dsh-idea-bridge.jar`（20 个 class + 6 个图标 + `META-INF/plugin.xml`）。

## 安装

> 路径里的 `IntelliJIdea2026.3` 是**本机 IDE 的配置目录名**，请按自己的版本调整，例如
> `IntelliJIdea2026.4`、`IntelliJIdea2025.3`。不确定时到 `%APPDATA%\JetBrains\` 下找那个
> 带版本号、且包含 `plugins\` 的目录。

**方式 A：替换现有 jar（推荐，保留插件配置）**

```powershell
$lib = "$env:APPDATA\JetBrains\IntelliJIdea2026.3\plugins\dsh-ide-bridge\lib"
Copy-Item "$lib\dsh-ide-bridge-idea-1.0.8.jar" "$lib\dsh-ide-bridge-idea-1.0.8.jar.bak" -Force
Copy-Item "releases\dsh-idea-bridge.jar" "$lib\dsh-ide-bridge-idea-1.0.8.jar" -Force
```

**方式 B：从磁盘安装** → `Settings | Plugins | ⚙ | Install Plugin from Disk`，选
`releases/dsh-idea-bridge.jar`（同插件 id `dsh.web.bridge`，会覆盖旧版）。

替换或安装前请**先完全退出 IDE**：IDE 运行时 jar 被 JVM 映射，Windows 不允许覆盖。

装完重启 IDE。验证：

- `%LOCALAPPDATA%\dsh-ide-bridge\openfile-bridge-<pid>.json` 出现
- `http://127.0.0.1:<port>/open?path=pom.xml&line=12` 返回 `{"ok":true,...}`

## 已知限制

- 行号定位使用 `OpenFileDescriptor`，对**当前打开的项目**生效；多个 IDEA 窗口请保证目标
  项目在对应窗口打开（每个窗口会各占一个端口）
- 反编译重建的代码未经长期运行验证，若某功能异常请对照 1.0.8 原 jar 排查

## 致谢

- 原 IDEA 插件：[Chocomintopia/dsh-jetbrains-plugin](https://github.com/Chocomintopia/dsh-jetbrains-plugin)（MIT）
- DSH 侧桥接：[smynbnb/dsh-ide-bridge](https://github.com/smynbnb/dsh-ide-bridge)（MIT）
- 感谢 DeepSeek Harness 贡献者

## License

MIT，保留原版权声明：`Copyright (c) 2026 DeepSeek Harness contributors`。
