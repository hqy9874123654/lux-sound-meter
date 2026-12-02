# 感知仪表（LuxSoundMeter）

一个原生 Android 应用，把手机变成**光照强度计**和**环境响度计**。开始记录后持续采样，自动统计一段时间内的最低值、最高值和平均值，并自动保存历史。

---

## 功能

### 核心功能
- **光照强度检测**：调用手机自带光线传感器（`TYPE_LIGHT`），实时显示 lux 值。
- **环境响度检测**：调用手机麦克风（`AudioRecord`），计算 RMS 并换算为相对分贝值。
- **一键开始/停止**：开始后持续记录，页面切换或锁屏都不中断（前台服务保障）。
- **实时统计**：最低 / 最高 / 平均 / 采样点数 / 测量时长。
- **环境等级提示**：根据数值自动判断「很暗 / 室内正常 / 强光」「安静 / 较吵 / 噪声危险」等。

### 额外实用功能
- **实时曲线**：最近 120 个采样点的趋势图，自绘无第三方图表依赖。
- **历史记录**：每次测量结束自动保存，最多保留 200 条。
- **CSV 导出**：一键导出到手机「下载」目录，可用 Excel 打开。
- **阈值提醒**：可分别设置光照和响度阈值，超过时手机震动提醒（2.5 秒冷却，避免频繁震动）。
- **通知栏常驻**：测量时通知栏显示当前值，并提供「停止」快捷按钮。
- **屏幕常亮**：测量时保持屏幕点亮，可在设置中关闭。
- **深色模式**：跟随系统主题自动切换。
- **左右滑动 / 底部导航**：三种页面任意切换。

---

## 构建与安装

> 本环境未提供 Android SDK，因此无法在此直接编译 APK。
>
> **没有 Android Studio？** 不用装。用 GitHub Actions 云端免费编译，详细步骤见 **[云端构建APK.md](云端构建APK.md)**，只需一个 GitHub 账号，上传源码后等几分钟即可下载 APK。
>
> 如果本机有 Android Studio，请按下列步骤生成本地安装包。

### 环境要求
- **JDK 17**（Android Studio 自带，无需单独安装）
- **Android SDK Platform 34**（Android Studio 首次启动会引导安装）
- **Android Studio** Hedgehog（2023.1）或更新版本

### 步骤

1. 打开 Android Studio，选择 **File → Open**，选中本目录 `LuxSoundMeter`。
2. 等待 Gradle 同步完成（首次需要下载依赖，请保持网络畅通）。
3. 用数据线连接 Android 手机，开启「开发者选项」和「USB 调试」。
4. 点击工具栏的 **Run ▶**（App 模块），应用会自动安装到手机上。

### 生成 APK（不连接手机）
- 菜单 **Build → Build Bundle(s) / APK(s) → Build APK(s)**
- 产物位于：`app/build/outputs/apk/debug/app-debug.apk`
- 把这个 APK 传到手机上安装即可。

### 命令行构建（可选）
在项目根目录执行：

```bash
./gradlew assembleDebug
# Windows:
gradlew.bat assembleDebug
```

---

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `RECORD_AUDIO` | 响度计采集麦克风声音（运行时申请） |
| `POST_NOTIFICATIONS` | Android 13+ 显示后台测量通知（运行时申请） |
| `VIBRATE` | 超过阈值时震动提醒 |
| `WAKE_LOCK` | 测量时保持屏幕常亮 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MICROPHONE` | 后台持续采集时的前台服务 |
| `WRITE_EXTERNAL_STORAGE` | 仅 Android 9 及以下导出 CSV 时使用 |

**注意**：所有功能都在本机完成，不联网、不上传任何数据。

---

## 使用提示

- **必须用真机测试**：模拟器通常没有光线传感器，麦克风数据也是模拟的。
- **响度值是估算值**：手机麦克风没有经过声学校准，显示的分贝适合比较相对变化，**不能作为专业声级计或法律计量依据**。界面上已标注这一点。
- **光照仪表盘量程**：0–2000 lux，超过时仪表满格但数字仍显示真实值。
- 如果设备没有光线传感器，光照页会提示「此设备没有光线传感器」。
- 测量中下拉通知栏可查看实时数值并一键停止。

---

## 项目结构

```
LuxSoundMeter/
├── app/src/main/java/com/workbuddy/luxsoundmeter/
│   ├── MainActivity.kt          # 主页、导航、设置弹窗
│   ├── BaseMeterFragment.kt     # 光照/响度页公共逻辑
│   ├── LightMeterFragment.kt    # 光照页
│   ├── SoundMeterFragment.kt    # 响度页
│   ├── MeterEngine.kt           # 传感器引擎与统计（单例）
│   ├── SoundMeter.kt            # 麦克风采集与 dB 计算
│   ├── MeterService.kt          # 前台服务，保障后台持续记录
│   ├── SessionStore.kt          # 历史/设置持久化、CSV 导出
│   ├── MeterData.kt             # 数据模型
│   ├── GaugeView.kt             # 自绘仪表盘
│   └── TrendChartView.kt        # 自绘实时曲线
├── app/src/main/res/            # 布局、图标、颜色、文案（含深色主题）
└── gradle/                      # Gradle Wrapper（已包含 jar，可直接使用）
```

技术栈：Kotlin + Material Design 3 + ViewPager2 + Coroutines/Flow，compileSdk 34，minSdk 24（Android 7.0+）。
