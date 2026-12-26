# PerfMon 界面预览（v1.1.x）

这些图片由 `PerfMonScreenshotTest` 通过 Robolectric Native Graphics 直接绘制
发布版使用的 Compose UI 得到，分为 393×852dp（xxhdpi，1179×2556 px 输出）和
1280×800dp（mdpi）两种画布。

预览中的设备型号、Root 状态、电量、温度、网络速率、磁盘吞吐、进程与历史曲线来自
`app/src/test/java/com/perfmon/monitor/ui/TestFixtures.kt` 的固定示例状态，
启用 Root 示例是为了展示完整功能，**不是某一台真机的读数**。

| 文件 | 画面 |
| --- | --- |
| `en-01-overview-light.png` | English · overview · light |
| `en-02-overview-dark.png` | English · overview · dark · Root enhanced badge |
| `zh-01-overview-dark.png` | 简体中文 · 性能概览 · 深色 |
| `en-03-cpu-dark.png` | CPU · global stats via root (preview) |
| `en-04-memory-dark.png` | Memory details |
| `en-05-storage-dark.png` | Storage · capacity + Root disk throughput |
| `en-06-network-dark.png` | Network · download/upload dual chart |
| `en-07-battery-dark.png` | Battery details |
| `en-08-processes-dark.png` | Processes · root-only list sorted by CPU |
| `en-09-device-dark.png` | Device & capabilities |
| `en-10-tablet-overview-dark.png` | Tablet landscape · side navigation + four-column overview |

实际采样能力请以设备页的「采样能力」列表为准；未 Root 的设备不会显示进程页，
CPU 页会明确切换到「本应用 CPU 占用」模式，存储页只显示容量与占用趋势。
