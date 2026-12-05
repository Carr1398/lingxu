# 玲序 · Lingxu

一个跑在 Android 上的本地 Galgame 收藏库：封面墙、一键启动、游玩时长统计、截图归档、备份与桌面小组件。

> 自己用的小工具，没有上架商店，用 GitHub Actions 之外的极简方式（aapt2 + javac + d8）直接构建。

## 截图

<p align="center">
  <img src="docs/screen-1-list.jpg" width="240" alt="封面墙" />
  <img src="docs/screen-2-detail.jpg" width="240" alt="详情页" />
  <img src="docs/screen-3-settings.jpg" width="240" alt="设置" />
</p>

## 功能

- **封面墙**：3:4 卡片，封面、状态、评分、时长一眼可见
- **一键启动**：调用目标游戏的 Launcher Intent，直接进游戏（不经过浏览器跳转）
- **自动计时**：启动即开始计时，回到玲序时结算；支持查看单个作品的游玩记录
- **详情页**：名称、会社、年份、标签、1–5 星评分、备注、简介
- **联网补全**：按标题查 VNDB，补齐简介、发售日、评分、开发商与外链
- **翻译**：英文简介一键翻成中文（MyMemory 接口）
- **截图归档**：按游玩时间段自动匹配截图，可设封面、可复制到 `Pictures/玲序/`
- **统计**：总时长、本月、通关数、时长排行、近 6 个月柱状图、月度回顾卡片
- **备份**：手动导出/导入 JSON，数据变动自动备份（最多保留 10 份）
- **个性化**：深色/浅色/跟随系统、四种强调色、网格/列表、小/标准/大字号、内置霞鹜文楷
- **桌面小组件**：2–6 行自适应，每行带应用图标，点击直接启动

## 技术栈

- 原生 Android（Java），单个 Activity + WebView 承载界面
- 界面用 HTML/CSS/JS 写在 `assets/index.html`，通过 `AndroidLib` JS 桥接调用原生能力
- 无 Gradle：`aapt2` 编译资源、`javac` 编译、`d8` 生成 dex、`apksigner` 签名
- minSdk 23 / targetSdk 34

## 构建

需要：JDK 17、Android SDK 的 `android-34` 平台与 `build-tools 34.0.0`、以及能在你机器上运行的 `aapt2`、`zipalign`。

```sh
# 修改 build.sh 顶部的路径后
./build.sh build/reichapter.apk
```

> 注意：Google 官方 build-tools 只提供 x86_64 的 `aapt2`。本项目在 arm64 设备上构建时，使用 Debian/Ubuntu 的 `android-libaapt`、`zipalign`、`apksigner` 等 arm64 包。

签名：请使用你自己的 keystore，**不要**把 `.jks` 提交到仓库。

也可以直接用环境变量指定签名：

```sh
KEYSTORE=/path/to/your.jks KS_PASS=你的密码 ./build.sh dist/lingxu.apk
```

## 自动构建

`.github/workflows/build.yml` 会在每次 push 到 `main` 或打标签时，用 GitHub 的 Ubuntu runner 自动构建 APK，产物在 Actions 的 Artifacts 里下载。CI 用的是临时签名证书，仅供构建验证，请勿用于正式分发。

## 隐私

- 数据默认只存在本机（`SharedPreferences` + 应用私有目录）
- 联网仅用于：VNDB 资料补全、翻译、以及你主动触发的操作
- 不收集、不上传任何使用数据

## 免责声明

本项目不包含任何游戏内容，只管理与已安装在设备上的游戏。请支持正版。

## License

MIT

## 第三方资源

- 字体：[霞鹜文楷 Lite](https://github.com/lxgw/LxgwWenKai)（SIL Open Font License 1.1，见 `assets/fonts/OFL.txt`）
- 封面图：来自 VNDB，版权归各自开发商所有，仅用于界面展示
