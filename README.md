# NotePad 记事本应用（期中实验）

基于 Google 官方早期示例 [NotePad](https://github.com/fjnu-cse/NotePad) 源码进行**现代化改造 + 功能扩展**的 Android 记事本应用。

原工程是 2010 年前后的 Eclipse 结构、依赖 `managedQuery` / `LinedEditText` / Holo 主题，在 Android 15+ 真机上会出现构建失败、文字显示错位、列表被标题栏遮挡等问题。本项目在不改动原有数据模型的前提下重写了构建体系与界面，并补齐了全部考核功能。

---

## 一、功能清单

| 类别       | 功能                  | 实现位置                                         |
| -------- | ------------------- | -------------------------------------------- |
| **基本功能** | 笔记列表显示时间戳           | `NotesList.java` + `noteslist_item.xml`      |
| **基本功能** | 笔记内容查询（标题 / 正文实时搜索） | `notes_list.xml` + `NotesList.refreshList()` |
| 扩展 1     | 笔记置顶 / 取消置顶         | `NotePad.java` + `NotePadProvider` + 长按菜单    |
| 扩展 2     | 三种排序方式（修改时间 / 标题 / 分类） | `list_options_menu.xml` + `NotesList`        |
| 扩展 3     | 编辑页实时字数 / 行数统计      | `note_editor.xml` + `NoteEditor`             |
| 扩展 4     | 分享笔记为纯文本            | `editor_options_menu.xml` + `NoteEditor`     |
| 扩展 5     | UI 美化（主题色 + 卡片式列表）   | `colors.xml` / `styles.xml` / `noteslist_item.xml` |
| 扩展 6     | 笔记分类（选择 / 筛选 / 彩色标签） | `NoteCategory.java` + `NotePadProvider` + 列表/编辑页 |
| 文档       | README 图文说明         | 本文件                                          |

---

## 二、功能说明

### 基本功能 1：列表显示时间戳

列表项由单行标题改为**双行布局**：第一行加粗标题，第二行灰色小字显示 `yyyy-MM-dd HH:mm` 格式的最后修改时间。

通过 `SimpleCursorAdapter.ViewBinder` 把数据库里的 `modified`（毫秒时间戳）用 `android.text.format.DateFormat` 格式化；标题为空时显示「(无标题)」。

### 基本功能 2：笔记查询

列表顶部常驻搜索框，输入时通过 `TextWatcher` 实时过滤，无需点搜索按钮。

查询条件为 `(title LIKE ? OR note LIKE ?)`，即用 `selectionArgs` 参数化匹配**标题或正文**，随输入即时刷新列表；无结果时显示「没有匹配的笔记」，右侧一键清空按钮可复位。

### 扩展 1：笔记置顶

数据库新增 `pinned INTEGER DEFAULT 0` 列，长按笔记弹出「置顶 / 取消置顶」，置顶项标题前显示 ★ 并始终排在最前（排序规则 `pinned DESC, ...`）。

**升级策略**：`DATABASE_VERSION` 由 2 升到 3，`onUpgrade()` 使用 `PRAGMA table_info` 判断后用 `ALTER TABLE ... ADD COLUMN` 就地加列，**不删表、保留全部已有笔记**。

### 扩展 2：排序切换

标题栏排序按钮在三种方式间循环切换，切换后即时刷新并给出 Toast 提示：

- **按修改时间**（默认）：`pinned DESC, modified DESC`，置顶优先、最新编辑在最上
- **按标题**：`pinned DESC, title COLLATE NOCASE ASC`
- **按分类**：`pinned DESC, category COLLATE NOCASE ASC, modified DESC`

### 扩展 3：字数 / 行数统计

编辑页底部统计栏通过 `TextWatcher.afterTextChanged()` 实时显示「共 N 字 · M 行」，行数按换行符切分统计。

### 扩展 4：分享笔记

编辑页菜单提供「分享」，以 `Intent.ACTION_SEND` + `text/plain` 把当前笔记正文送往系统分享面板（微信、备忘录等），带 `ActivityNotFoundException` 兜底。

### 扩展 5：UI 美化

针对评分细则反复强调的「UI 设计友好」，把原本纯白底 + 灰色分隔线的朴素界面重做：

- **主题色**：新增 `colors.xml` / `styles.xml`，全应用统一靛蓝 `AppTheme`（`colorPrimary` / `colorPrimaryDark` / `colorAccent`），标题栏、状态栏、导航条配色一致。
- **卡片式列表项**：`noteslist_item.xml` 改为圆角白卡片 + 细描边，外层留白形成卡片间距；左对齐彩色分类徽标，右侧标题加粗、下方分类标签 + 灰色时间戳，信息层次清晰。
- **搜索栏 / 统计栏**：搜索框改用圆角胶囊背景，编辑页统计栏与分类选择条用浅色工具栏 + 分隔线，整体风格统一。
- 徽标与分类标签的颜色在 `ViewBinder` 中用 `GradientDrawable` 按分类动态生成，不额外引第三方库。

### 扩展 6：笔记分类

- 数据库新增 `category TEXT DEFAULT '未分类'` 列，`DATABASE_VERSION` 由 3 升到 4，`onUpgrade()` 沿用 `PRAGMA table_info` + `ALTER TABLE ADD COLUMN` 就地加列，**不删表、保留全部已有笔记**；升级后旧笔记统一归到「未分类」。
- 分类名称与配色集中在 `NoteCategory.java` 管理（工作 / 学习 / 生活 / 灵感 / 未分类），避免各处硬编码。
- **设置分类**：编辑页顶部下拉框可选分类并在保存时写回；长按笔记也可通过「修改分类」对话框直接改。
- **按分类筛选**：列表顶部一行横向滚动的筛选 chip（全部 + 各分类），点选后与搜索条件用 `AND` 组合查询；筛选「未分类」时兼容 `NULL` / 空串等旧数据。
- **可视化**：列表项的分类圆形徽标（首字）与彩色标签随分类变色，并提供「按分类排序」。

---

## 三、技术实现要点

| 问题                             | 处理                                                                                                                     |
| ------------------------------ | ---------------------------------------------------------------------------------------------------------------------- |
| Eclipse / 旧 Gradle 构建失败        | 换成 Kotlin DSL：`build.gradle.kts`、`settings.gradle.kts`、`libs.versions.toml`，Gradle 9.5.0 / AGP 9.3.3，阿里云镜像             |
| AGP 禁止 Manifest 的 `package` 属性 | 删除 `package`，改用 `namespace com.example.android.notepad`；4 个组件补 `android:exported`                                      |
| 编辑页文字跑出屏幕、被状态栏遮挡               | 弃用自定义 `LinedEditText`，改普通 `EditText` + `fitsSystemWindows="true"` + `windowSoftInputMode="stateVisible\|adjustResize"` |
| 列表第一条被标题栏「Notes」盖住             | 自定义 `notes_list.xml`，根布局加 `fitsSystemWindows`，`setContentView()` 早于 `getListView()`                                    |
| 主题混乱                           | 统一 `Theme.Material.Light.DarkActionBar`，并自定义靛蓝 `AppTheme`                                                        |

**代码零侵入原则**：`NotePadProvider` 的 ContentProvider / SQLite 数据模型、`NoteEditor` 的保存逻辑均沿用官方实现，仅在其上叠加功能，便于对照学习。

### 数据层

- 契约类 `NotePad.Notes` 定义表 `notes`：`_id / title / note / created / modified / pinned / category`。
- `NotePadProvider.query()` 用 `SQLiteQueryBuilder` + projectionMap，把上层的 `selection` 与 `sortOrder` 透传给 SQLite，因此搜索、分类筛选和排序都无需改动 Provider 主体。
- **安全升级**：`DATABASE_VERSION` 2 → 3 加 `pinned`、3 → 4 加 `category`。`onUpgrade()` 抽成 `addColumnIfMissing()`，用 `PRAGMA table_info` 判重后 `ALTER TABLE ADD COLUMN`，支持跨版本补齐且始终不删表。
- 列表刷新用 `getContentResolver().query()` + `SimpleCursorAdapter.changeCursor()`，自动关闭旧 Cursor，避免泄漏；`onResume()` 重新查询以保证编辑返回后数据即时更新。

### 目录结构

```
app/src/main/
├── java/com/example/android/notepad/
│   ├── NotePad.java          契约类（列常量、URI、排序常量）
│   ├── NotePadProvider.java  ContentProvider + SQLite（含安全升级）
│   ├── NoteCategory.java     分类名称与配色（工作/学习/生活/灵感/未分类）
│   ├── NotesList.java        列表页：时间戳 / 搜索 / 置顶 / 排序 / 分类筛选
│   ├── NoteEditor.java       编辑页：字数统计 / 分享 / 分类选择
│   ├── TitleEditor.java      修改标题
│   └── NotesLiveFolder.java  旧版 LiveFolder（保留）
├── res/
│   ├── layout/  notes_list.xml / noteslist_item.xml / note_editor.xml / title_editor.xml
│   ├── menu/    list_options_menu.xml / list_context_menu.xml / editor_options_menu.xml
│   ├── drawable/ bg_search.xml / bg_note_card.xml / bg_chip_normal.xml /
│   │            bg_chip_selected.xml / ic_search.xml / ic_clear.xml / ic_sort.xml / ic_share.xml
│   └── values/  strings.xml / colors.xml / styles.xml
└── AndroidManifest.xml
```

---

## 四、运行截图

> 真机截图（Android 15+）存放于 `screenshots/` 目录，按下列 5 个功能点分组展示。

### 1. 笔记列表：卡片式界面 + 时间戳 + 置顶 + 分类

卡片式列表项显示标题、`yyyy-MM-dd HH:mm` 修改时间、彩色分类徽标与标签；置顶笔记标题前带 ★ 并排在最前。顶部有常驻搜索框与一行分类筛选 chip，筛选/搜索无结果时给出提示。

![笔记列表主界面](screenshots/01_list.jpg)

*图 1　卡片式列表主界面：靛蓝标题栏、圆角搜索框、分类筛选 chip，以及彩色分类徽标 + 分类标签 + 灰色时间戳的笔记卡片*

### 2. 笔记查询：标题 / 正文实时搜索

在搜索框输入关键字，列表随输入即时按标题或正文过滤，无需点搜索按钮，右侧一键清空可复位。

![实时搜索](screenshots/02_search.jpg)

*图 2　输入关键字「h」后，列表即时过滤为标题 / 正文匹配的笔记，右侧 ✕ 一键清空*

### 3. 长按菜单：置顶、分类与排序切换

长按笔记弹出「置顶 / 取消置顶」「修改分类」；标题栏排序按钮在「按修改时间 / 按标题 / 按分类」三种方式间循环切换，并给出 Toast 提示。

![置顶与分类效果](screenshots/03_pin.jpg)

*图 3-1　置顶笔记标题前显示 ★ 并排在最前；把笔记改为「灵感」分类后，徽标 / 标签同步变为紫色并弹出 Toast 提示*

![长按菜单](screenshots/04_context_menu.jpg)

*图 3-2　长按笔记弹出的上下文菜单：Open、Copy、置顶、修改分类、Delete、Edit title*

### 4. 编辑页：分类选择 + 字数 / 行数统计

编辑页顶部下拉框可选择笔记分类，底部实时显示「共 N 字 · M 行」，正文从白纸左上角正常起排，不再被状态栏遮挡；选中某个分类 chip 后列表只显示该分类笔记。

![分类筛选结果](screenshots/05_category_filter.jpg)

*图 4-1　选中「灵感」分类筛选 chip 后，列表仅显示该分类的置顶笔记*

![编辑页与统计栏](screenshots/06_editor.jpg)

*图 4-2　编辑页：顶部分类选择下拉框、正文正常起排、底部「共 5 字 · 2 行」实时统计栏与分享入口*

### 5. 分享笔记为纯文本

编辑页菜单「分享」把当前笔记正文以 `text/plain` 送往系统分享面板（微信、备忘录等）。

![系统分享面板](screenshots/07_share.jpg)

*图 5　点击分享后弹出的系统分享面板（便签、信息、云服务、一加互传等目标应用）*

---

## 五、构建与运行

- Android Studio（JDK 21），`minSdk 24 / targetSdk 37 / compileSdk 37`，纯框架实现、无第三方依赖。
- 命令行打包：`./gradlew.bat :app:assembleDebug`，产物 `app/build/outputs/apk/debug/app-debug.apk`。
- 真机安装：`adb install -r app-debug.apk`。
