# ⚡ 霓虹五子棋 GomokuNeon

深色科技风 Android 五子棋单机游戏，人机对战，三档 AI 难度。

- **技术栈**：Kotlin + Jetpack Compose + MVVM + Kotlin 协程
- **系统要求**：minSdk 26（Android 8.0），targetSdk 34，全面屏沉浸式，横竖屏自适应
- **AI**：简单（随机 + 基础评分）／普通（启发式评分）／困难（Negamax + Alpha-Beta 剪枝 + 棋型评估）
- **交互**：落子缩放 + 光晕扩散动画、呼吸环、胜利五连高亮 + 粒子特效、悔棋/重开/换先后手、音效 + 震动

---

## 一、项目目录结构

```
GomokuNeon/
├── settings.gradle.kts                  # 仓库与模块配置
├── build.gradle.kts                     # 根级插件（AGP 8.5.2 / Kotlin 1.9.24）
├── gradle.properties
├── gradle/wrapper/gradle-wrapper.properties   # Gradle 8.7
├── README.md
└── app/
    ├── build.gradle.kts                 # Compose 开关、依赖清单（Compose BOM 2024.06）
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml          # VIBRATE 权限；不锁方向，横竖屏自适应
        ├── java/com/neon/gomoku/
        │   ├── MainActivity.kt          # 入口：enableEdgeToEdge + setContent
        │   ├── model/                   # 数据模型层
        │   │   ├── Stone.kt             #   棋子枚举 / 难度枚举
        │   │   └── GameUiState.kt       #   唯一 UI 状态对象（单向数据流）
        │   ├── core/                    # 领域逻辑层
        │   │   └── GameEngine.kt        #   落子、连五判定、悔棋（规则，无 UI/AI 依赖）
        │   ├── ai/                      # AI 引擎层（纯计算，可单测）
        │   │   ├── Evaluator.kt         #   棋型评估 + 选点打分 + 候选生成
        │   │   ├── Zobrist.kt           #   局面哈希（增量 XOR）
        │   │   ├── TranspositionTable.kt#   置换表（EXACT/LOWER/UPPER 三态）
        │   │   ├── SearchContext.kt     #   搜索上下文（增量评估 + 哈希）
        │   │   ├── AiEngine.kt          #   AI 统一接口 + 工厂
        │   │   ├── EasyAi.kt            #   简单：随机 + 基础评分
        │   │   ├── NormalAi.kt          #   普通：启发式评分 + 硬规则前瞻
        │   │   └── HardAi.kt            #   困难：迭代加深 + Negamax + 置换表
        │   ├── viewmodel/
        │   │   └── GameViewModel.kt     #   状态管理；AI 在 Dispatchers.Default 计算
        │   ├── audio/SoundManager.kt    #   ToneGenerator 音效（零资源依赖）
        │   ├── haptics/Haptics.kt       #   VibrationEffect 震动
        │   └── ui/
        │       ├── theme/Theme.kt       #   霓虹深色主题
        │       ├── board/GomokuBoard.kt #   棋盘 Canvas（发光网格/落子动画/胜利连线）
        │       ├── effects/ParticleLayer.kt # 胜利粒子特效（帧驱动）
        │       ├── components/Components.kt # 回合状态栏 / AI 思考动效
        │       └── screens/GameScreen.kt    # 主界面（横竖屏自适应 + 结果弹窗）
        ├── res/                         # 图标 / 主题 / 字符串
        └── test/.../                    # 单元测试：规则 / 评估 / AI / 哈希 / 置换表
```

## 二、构建运行

1. 用 Android Studio（Ladybug 及以上，JDK 17）打开 `GomokuNeon` 根目录（`local.properties` 由 Studio 自动生成），或命令行直接 `./gradlew assembleDebug`（wrapper 已内置）。
2. 直接 Run 到模拟器/真机即可，无需额外配置。
3. 全部音效由 ToneGenerator 程序化生成，无 raw 资源依赖；如需自定义音效，把 `SoundManager` 换成 `SoundPool + res/raw/*.ogg` 即可，接口不变。

## 三、架构说明（MVVM）

```
UI (Compose)                ViewModel                  领域/AI
GameScreen ──事件──▶ GameViewModel ──调用──▶ GameEngine（规则）
    ▲                      │  └───────▶ AiEngine（后台协程计算）
    └────StateFlow────┘
（唯一状态源 GameUiState，单向数据流）
```

- **UI 与逻辑完全分离**：`GameEngine` 只懂规则，`AiEngine` 只懂计算，二者均无 Android UI 依赖，可直接单元测试。
- **AI 不阻塞 UI**：`maybeStartAi()` 在 `viewModelScope.launch(Dispatchers.Default)` 中执行；`HardAi` 带 3s 时间预算兜底，超时返回当前最优解。
- **悔棋**：AI 思考中悔棋会 `cancel()` 协程并撤掉玩家刚下的一手；普通悔棋一次撤「AI + 玩家」两手；终局后不允许悔棋以保证战绩统计一致。

## 四、AI 关键实现思路

### 1. 棋型评估函数（Evaluator.kt）

把一条线段编码成字符串做**模式匹配**：`'1'`=己方、`'2'`=对方或边界、`'0'`=空。分值表：

| 棋型 | 模式示例 | 分值 |
|---|---|---|
| 成五 | `11111` | 10,000,000 |
| 活四 | `011110` | 1,000,000 |
| 冲四 | `211110` / `11011` / `10111` | 120,000 |
| 活三 | `01110` / `010110` | 60,000 |
| 眠三 | `00111` / `211010` 等 | 6,000 |
| 活二 / 眠二 | `01100` / `211000` | 2,000 / 400 |

- 全局评估 `evaluateFor`：全部 88 条线（行/列/双对角，预计算缓存）各自整线构建一次字符串，按「双空位」分段计分；取 `己方分 − 1.05 × 对方分`（略偏防守）。
- 选点打分 `scorePoint`：假设在该点落子，用 ±4 格窗口累加四个方向新形成的棋型分 + 中心位置加成（保留对双空位远距配合的感知）。
- 细节处理：模式表按匹配优先级排列、取**第一条命中**的模式避免重叠计分；单侧连续空位 ≤2 格（与分段边界上下文匹配）；两端皆堵的假活三 `2011102` 在活三之前降级，而单侧被堵的 `201110`/`011102` 排在活三**之后**，避免把 `2011100` 这类真活三误降级。
- v1.1 优化（取代 v1.0 的「逐连线头部扫描」）：分段后相距超过 2 格的棋团不再互相串扰计分（棋理上它们不可能共同成五），段间共享边界空位保证每段有完整的 2 格开放度上下文；成五点检测只在已有棋子的相邻候选点中进行（约 225 格 → ~40 格）。评估整体提速约 3–5 倍。
- v1.2 优化：`SearchContext` 缓存 88 条线的双方棋型分，`makeMove/unmakeMove` 只重算受影响的 4 条线，叶子评估从 O(88 线全盘重扫) 降为 **O(1) 读数**；测试锁定它与全量评估在任意局面下严格等价。

### 2. 搜索与剪枝（HardAi.kt，Negamax + Alpha-Beta）

1. **搜索前硬规则**（省掉整棵树）：自己一手成五必下 → 对方一手成五必堵（`scanThreats` 一次遍历同时检测双方）。
2. **迭代加深**：从深度 1 逐层加深到 6；每层把上一层的最佳着法排到首位（PV 优先），既提升剪枝率，又保证超时时退回的是**上一层完整结果**而非半截搜索。
3. **置换表**：由 `Zobrist.kt` 提供 O(1) 增量局面哈希，`TranspositionTable` 用 EXACT / LOWER / UPPER 三态标记复用边界结果；mate 分数存入前按 ply 归一化，跨深度命中时仍能正确区分「快赢 / 慢赢」。v1.4 引入**分代替换**：迭代加深每层推进一代，满表时优先淘汰「旧代浅层」条目而非整体清空，保留深层搜索成果。
4. **双四必败判定（v1.3）**：`scanThreats` 发现对方同时有两个成五点时直接返回必败分——堵住一个点对方仍可成五另一个，省掉注定失败的整棵防守子树。
5. **强制手剪枝**：节点内若对方有成五点，只搜堵点这一个分支（单分支 ≈ 省一层）；己方有成五点直接返回 `SCORE_FIVE + (64 - ply)`，越快赢分越高。
6. **静态搜索 Quiescence（v1.3 / v1.4）**：深度用尽的叶子不直接评估，先把成五 / 防五强制手走到局面安静再评估——消除「水平线效应」。v1.4 增加**活四必胜检测**：安静局面下若己方一手可成活四（两端皆空、对方只能堵一端），直接返回胜分而非静态评估。因成五已单独排除、单方向冲四仅 120k，用 `scorePoint >= SCORE_LIVE_FOUR` 判定活四无歧义。
7. **候选与排序全增量（v1.3）**：候选点与成五点检测直接读 `SearchContext` 增量维护的半径 1 / 2 空点集合（旧实现每节点全盘扫 225 格 + 每颗棋子填 25 格）；排序按「TT 着法 > 上一层最佳 > Killer > 启发式分 + 历史分」，Killer 着法在同一深度的兄弟节点间复用剪枝经验。
8. **参数**：最大深度 6、根节点候选 14、节点候选 10、时间预算 3s。实测深度 6 单次约 260ms（桌面 JVM，qsearch 延伸以约 2.6 倍耗时换棋力），手机端余量充足。

### 3. 三档难度梯度

| 难度 | 策略 |
|---|---|
| 简单 | 评分截断到眠三级 + 大随机扰动；仅 60% 概率堵成五点，60% 从前三随机 |
| 普通 | 成五/防五硬规则 + 攻防综合分（防守权重 0.9），最优点 8% 差距内随机增加变化 |
| 困难 | 迭代加深 6 层 + Alpha-Beta + 置换表 + 静态搜索 + 双四判定 + 增量候选集 + Killer / 历史启发 |

## 五、视觉与动效实现要点

- **发光网格**：Canvas 无原生模糊，用「粗淡 / 中半透 / 细亮」三层描边叠加模拟辉光；边框用青→紫→粉线性渐变。
- **落子动画**：`Animatable` 0→1（300ms FastOutSlowIn），同一进度同时驱动棋子缩放（0.35→1）与光晕扩散（半径 ×2.6 同时透明度衰减）；最后一手额外带 `infiniteTransition` 呼吸环。
- **胜利特效**：获胜五连棋子描发光环、三点式发光连线，`ParticleLayer` 用 `withFrameNanos` 帧循环驱动 70 颗粒子（重力 + 阻尼 + 淡出）。
- **横竖屏**：`BoxWithConstraints` 判定 `maxWidth > maxHeight`——竖屏纵向布局，横屏左棋盘右面板；Manifest 不锁方向。
- **手势**：`detectTapGestures` 点击吸附最近交叉点（0.48 格距以内），`rememberUpdatedState` 保证闭包不捕获过期状态。

## 六、GitHub CI 与正式签名

项目内置两条 GitHub Actions 工作流：

| 工作流 | 触发条件 | 内容 |
|---|---|---|
| `.github/workflows/android-ci.yml` | push 到 main/master、PR | 单元测试 `testDebugUnitTest` + Debug APK 构建 + 产物上传 |
| `.github/workflows/release.yml` | 推送 tag `v*` | 单元测试 → 正式签名 APK/AAB → 签名校验 → 自动创建 GitHub Release 并上传 |

### 1. 生成正式签名 keystore（只需做一次，务必永久妥善保存）

```bash
keytool -genkeypair -v \
  -keystore release-keystore.jks \
  -alias gomoku \
  -keyalg RSA -keysize 2048 -validity 10000

# 转成 Base64（macOS 用：base64 -i release-keystore.jks）
base64 -w0 release-keystore.jks > keystore.b64
```

> ⚠️ keystore 一旦丢失将无法为同一应用发布升级版本，请连同密码一起离线备份。

### 2. 配置仓库 Secrets（Settings → Secrets and variables → Actions）

| Secret 名 | 值 |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | `keystore.b64` 文件的全部内容 |
| `KEYSTORE_PASSWORD` | keystore 密码 |
| `KEY_ALIAS` | 别名（示例：`gomoku`） |
| `KEY_PASSWORD` | key 密码 |

### 3. 发布流程

```bash
# 修改 versionName 后打 tag 推送，即自动完成测试、签名、发布
git tag v1.0.0
git push origin v1.0.0
```

流水线完成后在仓库 **Releases** 页面可下载：`GomokuNeon-v1.0.0.apk`（直接安装）、`GomokuNeon-v1.0.0.aab`（上架 Google Play）、`mapping.txt`（混淆反解）。

### 4. 本地构建签名包（可选）

```bash
export KEYSTORE_FILE_PATH=/path/to/release-keystore.jks
export KEYSTORE_PASSWORD=xxx KEY_ALIAS=gomoku KEY_PASSWORD=xxx
./gradlew assembleRelease
# 或把 release-keystore.jks 直接放到 app/ 目录下，Gradle 会自动检测
```

签名逻辑在 `app/build.gradle.kts`：Gradle 依次从环境变量 `KEYSTORE_FILE_PATH`、`app/release-keystore.jks` 寻找 keystore；**找不到时 release 构建自动降级为未签名**，保证 CI 普通构建不因缺少 Secret 失败。

## 七、可扩展方向

- 静态搜索扩展到**冲四进攻延伸**（当前延伸成五 / 防五强制手 + 活四必胜判定，尚未延伸冲四）
- 增加 **空着裁剪（Null Move Pruning）** 与并行搜索（Lazy SMP）——五子棋中 null move 的 zugzwang 风险与收益需实测评估，暂不引入
- 音效替换为自研合成音（SoundPool + raw 资源）
- 增加本地对战、残局挑战、云端排行
