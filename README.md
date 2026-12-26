# PerfMon · 安卓性能监视器

一款原生 Android 性能监视工具，把 Windows 任务管理器「性能」页的体验带到手机：
按资源切换的实时曲线、醒目的当前读数、明细卡片；现在还能在获得 Root 授权后解锁全机 CPU、磁盘吞吐、热传感器与进程列表，并支持简体中文 / English 即时切换。

![Android 10+](https://img.shields.io/badge/Android-10%2B-3EDDB0?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-AD9BFF?style=flat-square)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-5BCBFF?style=flat-square)
![Version](https://img.shields.io/badge/version-1.1.2-62C8FF?style=flat-square)

## 成品

- 可安装 APK：[PerfMon-1.1.2.apk](dist/PerfMon-1.1.2.apk)（v1.1.2，versionCode 4，release 签名、R8 优化）
- 纯源码包：[PerfMon-1.1.2-source.zip](dist/PerfMon-1.1.2-source.zip)（含工程、测试、文档与预览截图；不包含本地签名私钥与构建缓存）
- 校验值：[SHA256SUMS.txt](dist/SHA256SUMS.txt)
- 支持 Android 10 及以上（minSdk 29，targetSdk / compileSdk 35）
- 手机竖屏、横屏、平板与折叠屏均可用：窄屏使用顶部横向分类栏，宽屏自动切换为左侧导航栏
- 界面语言：跟随系统 / 简体中文 / English；跟随系统、浅色、深色外观；0.5 / 1 / 2 秒采样间隔

### 安装

```bash
adb install -r dist/PerfMon-1.1.2.apk
```

也可以把 APK 发送到手机上，在文件管理器中点击安装（需要允许安装未知来源应用）。
应用包名为 `com.perfmon.monitor`。已安装 1.0.0 / 1.1.0 / 1.1.1 时可直接覆盖升级（同一把签名密钥）。

## 1.1.2 修复：长时间用 Root 后被迫重新授权

1.1.1 把 `su` 改成常驻 shell 后，每次读取指标已不再重新弹窗，但进程列表仍使用旧脚本：它会为每个进程启动 `cat`、`tr` 等子进程，几百个进程时要执行上千次 fork。这是本次排查到最可能导致 Root 会话退出的路径：进程较多的真机上，扫描可能超过 10 秒的命令超时，而超时处理会关闭整个 Root shell；接下来 3 个采样周期的动态读取失败后便回退为普通模式，只能重新授权——表现就是“用一会儿就要重新授权”。

1.1.2 的修复：

- **重写进程列表采集**：改为一次 `ps -A -o PID,UID,RSS,NAME` 读取进程名、UID 与内存（用 `timeout` / `toybox timeout` 限时 3 秒，兼容没有单独 timeout 软链的系统）；CPU ticks 只用 shell 内建 `read` 读 `/proc/<pid>/stat`，不再为每个进程 fork `cat` / `tr`；
- **每个采样脚本的读取开销也降低**：热区与 CPU 频率改用 `IFS= read -r` 读取 sysfs，不再为每个节点启动 `cat`；
- **超时不再杀死 Root 会话**：指标读取、进程扫描与旧脚本回退都在常驻 shell 内改由一个带 `timeout` 的子 shell 执行（子超时分别为 8 / 12 / 22 秒，外层读取多留 2 秒余量）；即使某次 sysfs 读取或 `ps` 卡住，也只丢弃该次读数，父 shell 会继续输出结束标记并保持存活；`ps` 本身另有 3 秒超时；
- **保留旧设备回退**：极少数缺少 `ps -o PID,UID,RSS,NAME` 的旧 toybox 才会回退到旧版 `/proc` 扫描，正常 Android 10+ 设备不会走这条慢路径；
- **状态更明确**：如果 Root 会话真的被外部原因中断，会显示「Root 会话已中断，已回退到普通采样；点击重新申请可恢复 Root 增强」，不再显示成普通的“未授权”；
- README 中关于 1.1.1 的说明保留在本节下方，作为问题修复记录。

> 本次没有重新加入「自动启动 su」的循环：那正是 1.1.0 反复弹窗的来源。修复针对的是会导致 Root 会话被杀的两条路径——进程扫描慢和命令超时处理；只有会话仍被其他外部原因中断时才需要手动点「重新申请 Root 权限」。

## 1.1.1 修复：Magisk 授权后不再重复弹窗 / 不再反复切换 Root 模式

1.1.0 的 Root 实现会在每个采样周期重新启动一次 `su -c`，并且在授权完成后立刻并发做多次 `su` 调用；Magisk 会把这些调用当成新的授权事件反复提示「已授予超级用户权限」。同时每次动态指标命令只有 2.5 秒超时，超时就退回普通模式，导致界面看起来在 Root 与普通模式之间来回切换。

1.1.1 的修复：

- **一次授权，一个常驻 root shell**：授权弹窗只出现一次；后续 CPU、磁盘、温度等读取都通过写入同一个 `su` shell 的带标记命令完成，不再反复启动 `su`；
- **所有 Root 命令串行复用同一 shell**：进程列表扫描合并进主采样循环（约每 5 秒一次），与指标读取不再并发，不再产生多个 `su` 请求互相竞争；
- **瞬时失败不再闪回普通模式**：单次或连续两次 Root 命令失败时沿用上一次成功的 Root 指标，CPU 页、存储页和进程页保持 Root 状态；
- **连续三次失败才回退**：会关闭 Root 状态并恢复无特权数据，同时在设置 / 设备页显示「重新申请 Root 权限」入口；**只有用户主动重试才会再次启动 `su`**，不会自动循环弹窗；
- 增加针对该问题的自动化回归测试（注入伪 `su` shell）：验证一次授权后 `id`、基线、动态指标和两次进程扫描只启动 1 个 shell；模拟 shell 丢失时不会自动重启 `su`，仅在手动重试时启动新的 1 个 shell。

**遇到旧版本反复弹窗时**：先安装本 1.1.1 APK 覆盖升级并强行停止应用，再从 PerfMon 设置里点「关闭」Root 增强，再切回「自动」或点「重新申请 Root 权限」授权一次即可。若 Magisk 中残留多条 PerfMon 的旧超级用户记录，可在 Magisk → 超级用户中删除旧的 PerfMon 记录后只保留一条。

## 1.1.x 新功能

### Root 增强（可选）

默认模式为「自动」：如果系统里能找到 `su`，PerfMon 会在启动时通过设备的 Root 管理器
（Magisk、KernelSU、APatch 等）请求一次授权。**没有 su 的设备不会弹窗，也不会尝试提权。**

授权成功后会自动启用：

- **全机 CPU 利用率与每核利用率**：通过 Root 读取 `/proc/stat`
- **每核实时频率与最高频率**：通过 Root 读取 `cpufreq` sysfs
- **系统平均负载**：`/proc/loadavg`
- **缓存、交换空间**：`/proc/meminfo`（无 Root 被限制时由 Root 补齐）
- **整盘读写吞吐与双曲线**：存储页新增「磁盘吞吐」卡片，数据来自 `/proc/diskstats`
- **热传感器温度**：CPU 详情新增「最高传感器温度」卡片，列出最热的热区读数
- **进程列表**：导航新增「进程」页，可按 CPU 占比或内存（RSS）排序；显示 PID、UID、CPU 占比与常驻内存
- 设备页的「采样能力」会同步更新为可读取 / 受限 / 未开放

未 Root、Root 被拒绝或读取失败时：

- 不显示「进程」标签页，不会留下空页面；
- CPU 页继续显示「本应用 CPU 占用」，并明确标注「系统统计受限」；
- 存储页继续只显示容量与占用趋势；
- 设备页提供 Root 状态、说明与重新申请入口，设置中可随时关闭 Root 增强。

**操作步骤**

1. 打开 PerfMon → 右上角设置（或「设备」页的 Root 增强区域）。
2. 保持「自动（检测到 su 时请求授权）」。首次启动时若设备有 su，会弹出 Root 管理器授权框，请选择允许。
3. 授权完成后：CPU 页徽标变为「Root · 全机」；存储页出现「磁盘吞吐」；导航出现「进程」；CPU 详情出现温度卡片。
4. 如果误点了拒绝或超时：在设置或设备页点击「重新申请 Root 权限」。不需要 Root 时选择「关闭（仅无特权信息）」。

**Root 模式做什么 / 不做什么**

- 仅执行只读的 `su -c` 命令，读取 `/proc/stat`、`/proc/loadavg`、`/proc/meminfo`、`/proc/diskstats`、`/sys/class/thermal/thermal_zone*/{type,temp}`、CPU `cpufreq` 节点和 `/proc/<pid>/{stat,status,cmdline,comm}`；
- 不写入系统分区、不修改内核参数、不加载模块、不收集账号或应用数据、不联网；
- 授权时只启动一次常驻 `su` shell；后续指标读取与约每 5 秒一次的进程扫描都在同一个 shell 中顺序执行，不再重复启动 `su`；进程扫描使用单次 `ps` + shell 内建读取，不再因逐进程 fork 而超时；连续三次 Root 指标读取失败后会安全回退，等待你手动重试；
- 不同厂商内核对上述节点支持不同；读不到的项会显示 `—` 或「受限 / 未开放」，不会编造。

### 中英文语言切换

设置中新增「语言」分组：

- **跟随系统**：系统语言为中文（`zh*`）时显示简体中文，否则显示 English；
- **简体中文**；
- **English**。

切换立即生效并写入本机偏好，重启应用后保持；无需重新安装或单独下载语言包。
全界面（概览、CPU、内存、存储、网络、电池、进程、设备、设置、关于、图表轴标签、无障碍描述与错误提示）均已中英双语化。

## 功能

| 页面 | 主要内容 |
| --- | --- |
| **概览** | CPU、内存、存储、网络的 2×2 实时卡片与迷你曲线，电池电量条、设备入口、Root 增强标识 |
| **CPU** | 全机或本应用利用率曲线、每核利用率、每核实时频率、运行时间、平均负载、本应用 CPU；Root 模式追加最高传感器温度 |
| **内存** | 已用/可用内存、使用率曲线、容量构成条、缓存与缓冲、交换空间、低内存状态与阈值 |
| **存储** | 数据分区已用比例、容量构成、总量/已用/可用/可用比例；Root 模式追加整盘读/写吞吐曲线与实时速率 |
| **网络** | 下载/上传双曲线、实时速率、本次会话流量、开机以来流量、网络类型、系统估算带宽、计量方式 |
| **电池** | 电量曲线、电池状态、充电/放电估算功率、温度、电压、健康度、热状态、电池技术与剩余电荷 |
| **进程**（仅 Root） | 全部进程的 CPU 占比与 RSS 内存，支持按 CPU / 内存排序；显示 PID、UID 与更新时间 |
| **设备** | 型号、Android 版本、安全补丁、SoC、ABI、屏幕、容量；Root 状态与逐项采样能力 |
| **设置** | 采样间隔（0.5 / 1 / 2 秒）、外观（跟随系统 / 浅色 / 深色）、语言（跟随系统 / 简体中文 / English）、Root 增强（自动 / 关闭 / 申请或关闭）、关于 |

交互细节：

- 顶栏「实时 / 已暂停」状态灯与暂停按钮；暂停后曲线与读数保持，继续时重新建立计数器基线，不会把后台间隔误算成尖峰。
- 应用退到后台或息屏后自动停止采样，回到前台后恢复，避免无意义耗电。
- 每个分类保留自己的滚动位置；核心内容全部有中文/英文语义标签与无障碍说明。
- 所有历史曲线为固定窗口：最近 60 个采样点。默认每秒采样，即最近约 60 秒。
- 手机窄屏的顶部标签栏在选中屏幕外的分类时会自动滚动到可见位置。

## 数据从哪里来

PerfMon 使用 Android 公开 API 和系统允许普通应用读取的只读文件；Root 增强只增加额外的只读数据源。

| 数据 | 无特权模式 | Root 增强 |
| --- | --- | --- |
| 总内存 / 已用 / 可用 / 低内存阈值 | `ActivityManager.MemoryInfo` | 相同，稳定可用 |
| 缓存、交换空间等内存明细 | 可选读取 `/proc/meminfo` | 由 Root 读取 `/proc/meminfo` |
| 存储容量、已用、可用 | `StatFs`（应用私有目录所在 `/data` 分区） | 相同 |
| 磁盘实时读/写吞吐 | 不提供（无公开接口） | `/proc/diskstats` 整块物理磁盘扇区计数差分 |
| 网络速率、会话 / 开机累计流量 | `TrafficStats` 全体接口计数器差分 | 相同 |
| 网络类型、计费方式、估算链路带宽 | `ConnectivityManager` / `NetworkCapabilities` | 相同 |
| 电量、状态、温度、电压、健康度、技术 | 系统 `ACTION_BATTERY_CHANGED` 广播 | 相同 |
| 充电 / 放电估算功率 | `BatteryManager` 电流 × 广播电压 | 相同 |
| 热状态 | `PowerManager.getCurrentThermalStatus()`（API 29+） | 相同 |
| 热传感器温度 | 不提供 | `/sys/class/thermal/thermal_zone*/{type,temp}` |
| 全机 CPU 利用率与每核利用率 | 尝试 `/proc/stat`；多数 Android 10+ 设备受限 | Root 读取 `/proc/stat` |
| 本应用 CPU 占用 | `Process.getElapsedCpuTime()` 差分 | 相同，始终可用 |
| CPU 实时 / 最高频率 | 可选读取 `cpufreq` sysfs | Root 读取 `cpufreq` sysfs |
| CPU 平均负载 | 可选读取 `/proc/loadavg` | Root 读取 `/proc/loadavg` |
| 其他应用进程列表 | 不提供（沙箱保护） | `/proc/<pid>/{stat,status,cmdline,comm}` |
| CPU 型号、架构 | `Build.SOC_MODEL`（Android 12+）、`/proc/cpuinfo`、`Build.SUPPORTED_ABIS` 回退 | 相同 |

### Android 平台限制（重要）

1. **全局 CPU 利用率**：从 Android 8 开始，普通应用通常无法读取 `/proc/stat`，Android 10+ 的沙箱继续收紧了系统统计。没有 Root 时 PerfMon 明确标注「系统统计受限」，改为显示**本应用自身的 CPU 占用**（单核占比，0–100%），而不是伪造全机数据；获得 Root 后自动切换到全机统计。
2. **磁盘实时读写**：Android 10+ 没有面向普通应用的磁盘吞吐量与活动时间接口。无 Root 时存储页只展示数据分区容量与占用率趋势；Root 后读取整块物理磁盘计数，排除分区、loop、zram 与 dm 映射以避免重复计数。
3. **其他应用进程**：普通应用无法枚举其他应用的资源占用。只有在 Root 授权后才出现「进程」页；Root 列表使用 `/proc/<pid>/stat` 的 utime+stime 差分除以系统总 CPU jiffies 差分，因此 CPU 占比表示「占全部核心总容量的比例」，内存为 RSS（常驻集）。
4. **厂商差异**：CPU 频率、内存缓存/交换、热区、电池电流和部分电池字段由设备内核与厂商决定是否提供。不可用时界面显示 `—` 并给出原因。
5. **Root 兼容性**：使用 Magisk / KernelSU / APatch 等常见 Root 管理器通用的交互式 `su` shell（授权一次后常驻复用）；不同 ROM 的 su 行为可能略有差异。无 Root 真机时无法在桌面环境验证真实 su 授权流程，详见下方测试说明。

## 权限与隐私

应用自己声明的唯一普通权限：

```xml
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```

它只用于识别当前网络类型、是否按流量计费以及读取系统估算带宽，不会发起网络请求。
合并后的 Manifest 还会出现一条 AndroidX Core 自动生成的
`com.perfmon.monitor.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`：这是 `signature` 级别的应用内部权限，
用于安全地注册不对外导出的系统广播接收器，不会向用户请求授权，也不会被其他应用持有。

- 没有 `INTERNET` 权限，应用无法联网，也没有任何统计/广告 SDK；
- 没有存储、位置、电话、使用情况访问、通知或前台服务权限；
- 没有声明 root 权限；可选 Root 增强完全依赖设备 Root 管理器对 `su` 的授权，可随时在设置中关闭；
- 所有采样数据只保存在内存中，退出进程后清空；仅采样间隔、外观、语言与 Root 开关通过 `SharedPreferences` 保存在本机；
- `allowBackup=false`，并显式排除 Android 12+ 云备份与设备间迁移，不参与备份。

## 界面预览

下面是在发布版同一套 Compose UI 上、用 Robolectric Native Graphics 渲染的 393×852dp（xxhdpi）与 1280×800dp 平板画面。预览状态启用了 Root 示例以便展示完整功能。

**预览中的设备型号、Root 状态、流量、温度、进程等数值是 `TestFixtures.kt` 里的固定示例数据，不是真机读数。** 真实安装后会显示本机采样结果；未 Root 或受限的项目会显示 `—` 或「受限」说明。

| English overview (light) | English overview (dark) | 中文概览（深色） |
| --- | --- | --- |
| ![English overview light](screenshots/en-01-overview-light.png) | ![English overview dark](screenshots/en-02-overview-dark.png) | ![中文概览](screenshots/zh-01-overview-dark.png) |

| CPU（Root 全机统计） | 存储（Root 磁盘吞吐） | 进程（Root） |
| --- | --- | --- |
| ![CPU](screenshots/en-03-cpu-dark.png) | ![Storage](screenshots/en-05-storage-dark.png) | ![Processes](screenshots/en-08-processes-dark.png) |

| 内存 | 网络 | 电池 |
| --- | --- | --- |
| ![Memory](screenshots/en-04-memory-dark.png) | ![Network](screenshots/en-06-network-dark.png) | ![Battery](screenshots/en-07-battery-dark.png) |

| 设备与采样能力 | 平板横屏 · 左侧导航栏 |
| --- | --- |
| ![Device](screenshots/en-09-device-dark.png) | ![Tablet overview](screenshots/en-10-tablet-overview-dark.png) |

渲染验证截图与说明位于 [screenshots/](screenshots/)。

## 工程结构

```
app/src/main/java/com/perfmon/monitor/
├── MainActivity.kt                 # edge-to-edge Activity，前后台生命周期
├── data/
│   ├── Models.kt                   # 快照、历史、语言/Root 状态模型
│   ├── SystemSampler.kt            # 公开 API + 可选 proc/sysfs 采样 + Root 合并
│   ├── RootController.kt           # su 探测/授权、捆绑只读命令、Root 动态指标
│   ├── RootParsers.kt              # diskstats / thermal / 进程解析与 CPU 差分
│   ├── Parsers.kt                  # /proc/stat、/proc/meminfo、/proc/cpuinfo 解析
│   ├── Formatting.kt               # 二进制单位、速率、时间、功率格式化
│   ├── ChartMath.kt                # 十进制/二进制自适应纵轴漂亮刻度
│   └── SettingsStore.kt            # 外观、语言、采样间隔、Root 开关偏好
└── ui/
    ├── PerfMonViewModel.kt         # 采样调度、Root 探测/进程任务、语言/外观状态
    ├── Localization.kt             # AppLanguage → 中英文内容解析；tr(中, 英)
    ├── PerfMonApp.kt               # 顶栏、响应式导航、设置对话框、Root 摘要、关于
    ├── MonitorTab.kt / UiText.kt   # 导航模型、文案映射、Root/电池/热状态文案
    ├── theme/Theme.kt              # 双主题、字体、色板
    ├── components/Charts.kt         # Compose Canvas 实时曲线与迷你曲线
    ├── components/Ui.kt             # 卡片、徽标、指标块、分段条等
    └── screens/                    # 概览、CPU、内存、存储、网络、电池、进程、设备
```

技术栈：Kotlin 2.0.21、Jetpack Compose（BOM 2024.12.01 / Material 3）、AndroidX Lifecycle 2.8.7、AGP 8.7.3、Gradle 8.9。没有第三方运行时库。

## 构建与测试

环境：JDK 17、Android SDK Platform 35、Build-Tools 35.0.0。

```bash
# 全部 JVM 测试
./gradlew testDebugUnitTest

# Debug APK
./gradlew assembleDebug

# Release APK（R8 + 资源压缩 + 本地发布证书）
./gradlew assembleRelease
```

- Windows 可用 `gradlew.bat` 替代 `./gradlew`。
- 如果访问 Maven Central / Gradle Plugin Portal 不稳定，工程已优先配置阿里云 Maven 镜像；Gradle wrapper 无法下载时可把 `gradle/wrapper/gradle-wrapper.properties` 的 `distributionUrl` 换成腾讯云镜像。
- Release 签名配置读取根目录的 `keystore.properties` 并引用 `keystore/perfmon-release.jks`；这些是本次交付附带的本地签名材料，便于直接安装和后续覆盖升级。若发布到应用商店，请替换为你自己的私钥并妥善保管，不要把私钥提交到公开仓库。
- 源码压缩包出于安全考虑不包含 `keystore/`、`keystore.properties`；需要用同一把密钥覆盖升级时，请从本次工作区保留的签名材料重新构建。
- 未提供 `keystore.properties` 时，release 会回退到 debug 签名（仅适合本地试用）。

### 测试概况（v1.1.2 共 41 项，全部通过）

- **26 项纯 JVM 测试**：
  - `/proc/stat`、`/proc/meminfo`、`/proc/cpuinfo` 解析；单位格式化；十进制/二进制曲线刻度；60 点滚动窗口（含 Root 磁盘速率字段）
  - Root 解析：`diskstats` 物理盘过滤与扇区换算、热区温度归一化/去重/排序、进程 stat/status 解析、CPU tick 差分、PID 复用防护（4 项）
  - Root shell 脚本完整性：校验 Kotlin 模板展开后的常驻 shell 脚本包含正确标记、变量转义、关键命令，以及进程扫描不再逐进程 fork（3 项）
- **15 项 Robolectric / Compose 测试**：
  - `SettingsStore` 偏好持久化与非法值回退（2 项）
  - API 35 下真实 `SystemSampler` 的无特权采样与软降级（1 项）
  - 常驻 root shell 回归：单次授权复用同一 shell、瞬时失败保持上次数值（含首次尚无有效读数时）、三次失败回退、只在手动重试时启动新 shell、`ps` 字段不支持时在同一 shell 回退旧脚本（4 项，注入伪 `su` 进程）
  - Activity 冒烟：遍历全部无特权分类、暂停/继续、设置对话框、关于、语言中英切换（3 项）
  - 独立英文系统 Locale 下的完整英文界面与设置（1 项）
  - 全页面英文 i18n 泄漏审计：对 8 个页面（含 Root 示例）全部语义节点检查，确认英文模式无中文 UI 文案（1 项）
  - Native Graphics 渲染测试 3 项：英文 9 个页面、中文概览、1280×800dp 平板侧栏布局，并输出到 `app/build/screenshots/`

Robolectric 依赖 Gradle 配置解析的 `android-all-instrumented:15-robolectric-12650502-i7`（测试时离线使用，不联网下载），测试用临时目录与 Maven 缓存均位于 `app/build/` 内。

**Root 真机验证说明**：当前构建环境没有已 Root 的 Android 设备或可用的硬件加速模拟器。Root 解析器、shell 协议脚本、常驻 shell 回归测试、UI 状态与 Process 页面通过单元测试 / Robolectric 渲染验证；真实 `su` 授权弹窗与各厂商内核节点的兼容性仍需在已 Root 真机上确认。未授权 Root 时，应用会完整回退到无特权模式。

### 本地化说明

界面文案使用 Compose 内的 `tr(中文, English)` 双语助手与 `LocalContentLanguage` CompositionLocal，切换语言即时重组，不依赖系统语言设置或 Activity 重建；`AppLanguage.SYSTEM` 读取当前系统 Locale（中文 `zh*` → 简体中文，其余 → English）。日期/时间仅使用数字时钟格式，不受 Locale 影响。

## 版本

### 1.1.2

- 修复：使用一段时间后 Root 会话退出、被迫重新授权
- 定位：旧进程扫描脚本逐进程 fork，真机上超过 10 秒超时，超时处理关闭了整个持久化 Root shell
- 重写进程扫描为一次 `timeout 3 ps -A -o PID,UID,RSS,NAME` + shell 内建 stat 读取；动态脚本的热区、频率也改用内建 read，不再逐节点 fork
- 每条命令改在带 `timeout` 的子 shell 中执行，超时只丢弃该次读数而不再关闭常驻 Root shell；`ps` 自带 3 秒超时，极旧 toybox 仍保留旧脚本回退
- Root 会话中断时使用独立的「Root 会话已中断」提示；不恢复自动重试循环
- 新增 1 项脚本回归断言；版本号 1.1.2（versionCode 4）

### 1.1.1

- 修复：Magisk 授权后重复弹出「已授予权限」、Root 与普通模式反复切换
- Root 通道重构为单次授权的常驻 `su` shell；所有命令串行复用，不再每采样周期启动 `su`
- 进程扫描并入主采样循环，约每 5 秒顺序执行一次；移除并发的 Root 进程任务
- 动态指标失败增加防抖：前两次沿用上次数值，连续三次才回退并要求手动重试
- 新增常驻 shell 回归测试（注入伪 `su`）；版本号 1.1.1（versionCode 3）

### 1.1.0

- 新增可选 Root 增强：全机 CPU 与每核利用率、负载、Root 频率、内存明细、整盘读/写吞吐、热传感器温度、进程列表
- 新增 Root 探测/授权状态机、设置与设备页状态卡片、重启/关闭/重试入口；无 Root 自动回退
- 新增「进程」标签页（仅 Root 授权后出现），支持按 CPU / 内存排序
- 设置升级为分区对话框；新增语言（跟随系统 / 简体中文 / English）与 Root 增强（自动 / 关闭）
- 全界面中英双语化（含图表轴标签、无障碍描述、错误提示、关于对话框）；中英文 UI 测试与全页面 i18n 审计
- 版本号 1.1.0（versionCode 2）；新增 Root 解析、脚本、设置持久化与本地化测试

### 1.0.0

- 首个版本：概览 + CPU / 内存 / 存储 / 网络 / 电池 / 设备六个详情页
- 实时 60 点曲线、双主题、响应式侧栏/顶栏、采样间隔、暂停/恢复、设置菜单
- 自适应数据源：全局 CPU 不可读时明确回退到本应用 CPU 占用
- 本地 release 签名 APK（约 1.8 MB），纯 JVM 单元测试
