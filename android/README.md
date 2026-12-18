# 高中化学练习台 · Android 版

Kotlin + Jetpack Compose 单 Activity 原生 App。默认**纯本地、免登录**；登录是可选能力，登录后与网页版共用 Cloudflare D1 进度。题库与网页版共用同一份数据源（`../bank.js`）。

## 已实现功能（对齐网页版）

- **闯关**：模块 → 每 10 题一小关，60% 达标解锁下一关，模块全通关 +20 分；积分解锁（模块 100 / 小关 50）
- **计时刷题**：1~10 分钟，随机出题，每个时长保留 TOP 10、展示 TOP 5
- **错题本**：以「最近一次作答」判定待攻克 / 已掌握，分页 10 条，支持重练
- **积分与段位**：首次答对 +5、小关首次通关 +20、模块通关 +20；青铜→钻石按掌握度自动升级
- **知识点卡片**：答题页点 kp 标签弹出原生 BottomSheet（**不含** ECharts 关系图谱页）
- **账号与云同步**：登录/注册复用网页版 Cloudflare Functions；任一侧没有数据时自动以有数据的一方为准（本地全空直接拉云端），只有两边都有数据且都发生变化时才弹窗让用户选择覆盖方向

> 未实现：AI 问答、知识图谱关系页、深色模式。

## 构建方式

本机（生成该工程的机器）**没有 Java / Android SDK / Gradle**，因此此工程**未经本地编译验证**，需在具备 Android 开发环境的机器上构建。

工具链版本（已按 Gradle 9.5 / JDK 25 对齐）：

| 组件 | 版本 |
|---|---|
| Gradle wrapper | 9.5 |
| JDK | 25（Gradle 运行 JVM）；源码 jvmTarget 仍为 17 |
| Android Gradle Plugin | 9.0.0 |
| Kotlin | AGP 9 内置（Compose/Serialization 插件版本 2.2.0 带入对应 KGP） |
| Compose Compiler | 2.2.0（由 `org.jetbrains.kotlin.plugin.compose` 自动匹配） |
| KSP | 2.2.10-2.0.2（与 AGP 9 内置 KGP 2.2.10 对齐；Room 注解处理器） |
| Room | 2.7.1（2.6.1 与 KSP2 不兼容，会报 `unexpected jvm signature V`） |
| compileSdk / targetSdk | 36 |
| minSdk | 24 |

构建步骤：

1. 使用 JDK 25 + Android SDK 36（Android Studio 新版本自带，或 SDK Manager 安装）
2. 打开 `android/` 目录（File → Open）
3. 首次打开时 Gradle 会自动下载依赖（需联网）
4. 连接真机或启动模拟器，Run `ChemPractice`

> **AGP 9 内置 Kotlin**：不得再应用 `org.jetbrains.kotlin.android`（会报 `Cannot add extension with name 'kotlin'`）。Kotlin 编译由 AGP 内置完成，Kotlin 版本由 Compose / Serialization / KSP 插件版本带入；顶层 `kotlin { compilerOptions { jvmTarget } }` 是 AGP 9 内置 Kotlin 下配置编译选项的正确位置。AGP 9 起也不再使用 `composeOptions.kotlinCompilerExtensionVersion`。
>
> KSP 在 AGP 9 内置 Kotlin 下仍用 `kotlin.sourceSets` 注册生成目录，会报 `Using kotlin.sourceSets DSL ... is not allowed`，已在 `gradle.properties` 用官方过渡开关 `android.disallowKotlinSourceSets=false` 放行。根治方案是等 KSP 适配 `android.sourceSets` 后升级插件版本；该开关不影响 APK 功能。

命令行构建（在已装 SDK 的机器上）：

```bash
cd android
./gradlew assembleDebug     # 输出 ChemPractice/build/outputs/apk/debug/ChemPractice-debug.apk
```

> 若 `gradlew` 脚本缺失，用 Android Studio 打开一次会自动生成；或执行 `gradle wrapper` 生成。

## 账号与同步（复用网页版 Cloudflare 后端）

不登录时 App 与之前的纯本地版完全一致。登录入口在「我的 → 账号与同步」，只需填用户名和密码。

**服务器地址**：内置为 `https://high-school-chemistry.pages.dev`（见 `AccountStore.DEFAULT_SERVER_URL`，对应 Cloudflare Pages 项目 `high-school-chemistry`），用户无需填写；以后换域名只改这一处常量即可。注意 `wrangler.toml` 里的 `name = "chem-practice"` 只是本地标识，**不是**线上域名——填错会得到 HTTP 405（静态站点不接受 POST）。原生客户端不受浏览器 CORS 限制，可直接调用同源部署的 `/api/*`。`res/xml/network_security_config.xml` 仍对 localhost 放行明文 HTTP，供 `wrangler dev` 本地联调（需要时临时把常量改成 `http://127.0.0.1:8788`）。

**关键行为**：

| 场景 | 行为 |
|---|---|
| 注册新账号 | 云端四键初始为空，本地数据自动全量上传，不需要选择 |
| 登录已存在账号 | 弹出选择：**用云端覆盖本机** / **用本机覆盖云端**；必须二选一（点弹窗外/返回键不会关闭），不会擅自覆盖任何一边 |
| 多端数据都变过 | 服务端 `updated_at` 比同步基线新 + 本地有未同步写操作 → 弹同样的选择框，决策权在用户 |
| 只有一边变 | 自动拉取或推送，不打扰用户 |
| 答题/计时进行中 | 不弹窗、不打断；会话结束后补一次同步 |
| 自动同步 | 写操作后 3 秒防抖上传 + 每 90 秒心跳（与网页版一致） |
| 退出登录 | 吊销服务端会话，清 token 与同步基线；**本地数据保留**，App 继续离线可用 |

Token 用 Android Keystore 中的 AES-256-GCM 密钥加密后存 SharedPreferences，不落明文；密码按网页端 `cyrb53(pw) >>> 0` 生成凭证再过网（服务端做 scrypt 加盐哈希），同一密码在网页和 App 通用。

**字段对齐**（已核对 `functions/api/_utils.js` 的 `DATA_KEYS` 与 Room 实体，无需改表结构）：

| 云端 key | JSON 字段 | Room 表 | 备注 |
|---|---|---|---|
| `records` | `id, bank, qid, correct, date, score` | `answer_records` | 历史 `isDemo` 字段解析时忽略 |
| `points` | `id, type, amount, reason, date` | `point_entries` | `type = earn/spend` |
| `levels` | `id, cleared, unlocked, best, correct, total, plays` | `level_states` | `unlocked` 必须保留，否则积分解锁丢失 |
| `timed` | `id, duration, count, correct, date` | `timed_results` | 拉取后再按每时长 TOP 10 剪枝 |
| — | `deleted_questions` | `deleted_questions` | 与网页版 `K.del` 一样是全局本地数据，**不参与同步** |

> 已知非对称：网页版 `autoSync()` 仍是「先推本地、再拉云端」，不会弹冲突提示。App 的冲突判定在客户端，能保护本机数据不被静默覆盖，但如果网页端先推了旧数据，服务端仍可能被覆盖；要完全对称需同时改 `index.html`，本轮未改。

## 题库更新流程（预留通道）

网页版 `bank.js` 仍是题库唯一数据源。App 只读 `assets/questions.json`，更新步骤：

```bash
# 在 chem-site/ 根目录
node android/tools/export-data.mjs
```

脚本会把 `bank.js` 和 `graph/` 的图谱数据导出到：

- `ChemPractice/src/main/assets/questions.json`（767 题）
- `ChemPractice/src/main/assets/kp-cards.json`（377 个知识点卡片）

重新构建 APK 即可生效。以后若要支持「用户导入题库 / 云端下发」，只需替换 `BankRepository.load()` 的实现，UI 和 ViewModel 不用改。

## 目录结构

```
android/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── ChemPractice/
│   ├── build.gradle.kts              # 依赖与编译配置
│   └── src/main/
│       ├── assets/                   # 题库与知识点数据（由脚本导出）
│       ├── java/com/chem/practice/
│       │   ├── data/
│       │   │   ├── model/            # Question / KpCard 序列化模型
│       │   │   ├── local/            # Room 实体 / DAO / Database
│       │   │   └── repository/       # BankRepository / UserRepository
│       │   ├── domain/GameRules.kt   # 关卡生成 / 解锁 / 段位 / 结算规则
│       │   ├── ui/                   # Compose 主题 / 组件 / 页面
│       │   ├── viewmodel/            # MainViewModel（状态中枢）
│       │   └── MainActivity.kt       # 导航与页面串联
│       └── res/                      # 主题 / 颜色 / 图标
└── tools/export-data.mjs             # 题库导出脚本
```

## 真机验证清单

由于本机无法编译，以下项目需在真机上重点验证：

1. **Unicode 上下标字体覆盖**：H₂SO₄、Fe³⁺、SO₄²⁻ 等字符在某些国产 ROM 字体可能缺失或错位。若发现异常，需改用 `AnnotatedString` 的 `Subscript` / `Superscript` Span 渲染。
2. **Room 数据库**：安装 → 答题 → 杀进程 → 重启，确认答题记录、积分、关卡状态、计时成绩都还在。
3. **计时器精度**：切后台再回来，倒计时是否按 wall-clock 正确推进（`timedEndAt` 用系统时间，理论上没问题）。
4. **BottomSheet**：知识点卡片的长文本（props 表格、points 列表）是否可正常滚动。
5. **题库数据**：首页显示「767 题」、模块列表为 5 个知识点 + 5 个实验模块。
6. **注册上传**：新账号注册后在网页版刷新，应看到 App 已答记录、积分、关卡状态。
7. **首次登录二选一**：在网页版先答几题，再用同账号登录 App，应弹出方向选择；分别验证「云端覆盖本机」和「本机覆盖云端」结果正确。
8. **多端冲突**：两端各答一题后触发同步，应弹二选一冲突框；点弹窗外和按返回键应关不掉，必须选一个方向。
9. **答题中不打断**：闯关/计时过程中不弹同步框，退出后补同步。
10. **API 24 兼容**：在低版本模拟器上登录，不应因密码哈希的 API 级别问题崩溃。
11. **退出登录**：本地答题记录、积分、关卡仍在，且不再联网同步。

## 已知取舍

- 网页版 `deleteQuestion`（永久删题）未开放 UI，但 Room 里保留了 `deleted_questions` 表和 Repository 方法作为通道。
- 网页版的「看板」饼图（`renderStats`）未单独成页，正确率数据已并入「我的」页。
- 段位阈值、解锁成本、积分规则均逐字对齐网页版，若有调整需同步改 `domain/GameRules.kt` 的常量。
