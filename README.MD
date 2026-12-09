# DialogLogShowLegacy

为老项目 **TTWMS** 接入网络日志查看工具而单独维护的 AAR 打包工程，基于 **DialogLogShowManager** 提纯裁剪而来。

---

## 1. 项目定位与背景

- **来源项目**：`DialogLogShowManager`
- **目标宿主**：`TTWMS`（老版本 Android 构建链与依赖环境）
- **核心目标**：提纯保留最实用的调试能力，严格对齐老宿主的 AGP / Gradle / JDK / AndroidX 版本，彻底移除网络库依赖，由宿主通过纯接口上报日志，SDK 专注异步持久化存储与调试面板展示，产出零冲突、低版本兼容的 `dialoglogshow-release.aar`。

---

## 2. 提纯与老宿主兼容设计

相较于完整版 `DialogLogShowManager`，本项目做了以下针对性裁剪与兼容约束：

1. **构建链严格对齐**
   - AGP：`3.5.4`
   - Gradle：`5.4.1`
   - 编译字节码：Java 8（`sourceCompatibility / targetCompatibility = 1.8`，输出 class major version 52，兼容 JDK 8 / AGP 3.5.4 / Booster ASM 6.0）
   - Android SDK：`compileSdkVersion 29`、`buildToolsVersion 30.0.3`、`minSdkVersion 19`、`targetSdkVersion 26`
2. **依赖极简、零网络库依赖**
   - 仅依赖 `androidx.appcompat:appcompat:1.1.0` 与 `androidx.recyclerview:recyclerview:1.0.0`
   - **不依赖 OkHttp / Okio / Retrofit 等任何网络库**，彻底杜绝网络库版本冲突与字节码兼容问题
   - 移除 `ViewPager2` 依赖，使用原生 `FrameLayout` 切换 Tab，避免拉高 `RecyclerView` 或 `compileSdk` 版本
3. **零 Manifest 合并冲突**
   - 移除 VPN、前台服务、`FileProvider`、`<queries>` 等高版本或侵入性配置
   - 悬浮球通过 `ActivityLifecycleCallbacks` 自动挂载到当前 `Activity` 的 `DecorView`，无需申请 `SYSTEM_ALERT_WINDOW` 权限
4. **老项目专项兼容**
   - 兼容 Tinker `HotFixApplicationLike`（初始化时直接传入 `getApplication()` 即可）
   - 接口（`HttpLogPayload`、`CustomPanelProvider`）不使用 Java 8 `default` 方法，规避老版本 AGP + Booster ASM 6.0 对 `$-CC` 合成类的潜在兼容风险
   - 矢量图标统一通过 `AppCompatResources.getDrawable()` 加载，兼容 API 19
   - 内置 `consumer-rules.pro`，宿主开启 ProGuard/R8 混淆时自动合并保留 `com.xq.dialoglogshow.**`

---

## 3. 模块结构

```text
DialogLogShowLegacy/
├── dialoglogshow/   # 核心 Library 模块（包名 com.xq.dialoglogshow，versionName: 6.0-legacy），用于产出 AAR
└── app/             # 真机演示与回归验证 Demo（包名 com.xq.dialoglogshow.legacy.demo）
```

---

## 4. 核心功能

- **免权限悬浮球**：自动跟随页面生命周期挂载/卸载，支持边界钳制、松手贴边与跨页面位置记忆，点击呼出调试中枢弹窗。
- **网络日志控制台**（单线程串行异步落盘 + SQLite 持久化，默认保留最新 10000 条，可配置上限 100 ~ 50000）：
  - 按日期切换查看历史日志
  - 平铺 / 接口分组视图切换、时间正序 / 倒序切换
  - 关键词搜索，以及「全部 / 2xx / 失败」快速筛选
  - 查看单条请求的 Header、Request Body、Response Body、耗时、异常堆栈，支持复制 URL / cURL / 当前 Tab 内容
  - 支持单条删除、分组删除、清理当天或清空全部历史日志
  - 默认对敏感请求头脱敏（`Authorization`、`Cookie`、`Set-Cookie`、`token`、`access_token`），支持扩展脱敏头与单条报文大小上限安全截断
- **纯接口日志上报**：
  - 强契约接口上报：`ShowLog.report(HttpLogPayload)`（由宿主在自身网络层实现 11 个纯抽象方法传入，SDK 自动脱敏、截断、异步入库并刷新 UI）
  - 实体上报：`ShowLog.report(HttpLogRecord)`（支持通过 `HttpLogRecord.Builder` 直接构造上报）
- **自定义扩展面板**：通过 `ShowLog.registerCustomPanel(title, provider)` 在调试中枢中挂载业务自定义页面（如环境切换、账号工具等）。
- **运行期动态开关**：`ShowLog.setEnabled(false)` 关闭后，上报接口直接静默返回且立即隐藏悬浮球。

---

## 5. 打包 AAR

在项目根目录执行（需使用 JDK 8 环境）：

```bash
./gradlew :dialoglogshow:assembleRelease
```

打包产物路径：

```text
dialoglogshow/build/outputs/aar/dialoglogshow-release.aar
```

> 说明：AAR 已自动打包 `consumer-rules.pro` 混淆规则，宿主无需额外手动配置。

---

## 6. 宿主项目（TTWMS）接入指引

### 6.1 引入 AAR

将 `dialoglogshow-release.aar` 放入宿主模块的 `libs/` 目录，并在模块 `build.gradle` 中添加依赖：

```groovy
dependencies {
    implementation files('libs/dialoglogshow-release.aar')
}
```

### 6.2 初始化（Application / Tinker HotFixApplicationLike）

```java
ShowLogConfig config = new ShowLogConfig.Builder()
        .enabled(BuildConfig.DEBUG)     // 生产环境可关闭
        .showFloatingView(true)         // 是否显示免权限悬浮球
        .maxDatabaseLogLimit(5000)      // SQLite 日志保留上限（100 ~ 50000）
        .maxBodyBytes(256 * 1024)       // 单条报文读取上限（默认 256KB）
        .addRedactHeader("X-Auth-Key")  // 可选：追加脱敏请求头
        .build();

ShowLog.init(application, config);
```

### 6.3 接入网络日志上报

在宿主网络层请求完成或异常回调中，实现 `HttpLogPayload` 并调用 `ShowLog.report(payload)`（或使用 `HttpLogRecord.Builder` 构造后调用 `ShowLog.report(record)`）：

```java
ShowLog.report(new HttpLogPayload() {
    @NonNull @Override public String getUrl() { return url; }
    @NonNull @Override public String getMethod() { return method; }
    @Override public int getHttpCode() { return httpCode; }
    @NonNull @Override public String getMessage() { return message; }
    @Override public boolean isSuccess() { return isSuccess; }
    @Override public long getDurationMs() { return durationMs; }
    @Nullable @Override public Map<String, String> getRequestHeaders() { return reqHeaders; }
    @Nullable @Override public Map<String, String> getResponseHeaders() { return respHeaders; }
    @Nullable @Override public JSONObject getRequestBody() { return reqJson; }
    @Nullable @Override public JSONObject getResponseBody() { return respJson; }
    @Nullable @Override public Throwable getThrowable() { return throwable; }
});
```

### 6.4 可选扩展配置

- **注册自定义扩展面板**：`ShowLog.registerCustomPanel("业务环境", provider)`
- **代码主动呼出面板**：
  - `ShowLog.show(activity)`：打开调试中枢（记忆上次 Tab）
  - `ShowLog.showNetworkLogs(activity)` / `ShowLog.showConsole(activity)`：直接打开网络日志 Tab
  - `ShowLog.showCustomPanel(activity)`：直接打开自定义扩展 Tab
- **动态开关**：`ShowLog.setEnabled(boolean)`

完整调用示例见 `app/src/main/java/com/xq/dialoglogshow/legacy/demo/DemoApplication.java` 与 `MainActivity.java`。
