# _brick（模块模板）

复制这个目录来开新模块，`_` 前缀只是标记它不是正式模块。

## 复制步骤

```bash
cp -r packages/_brick packages/brick_xxx
rm -rf packages/brick_xxx/build
```

然后改四处，漏一处就编译不过：

| 改哪                            | 从                                            | 到                                               |
|---------------------------------|-----------------------------------------------|--------------------------------------------------|
| 目录名                          | `_brick`                                      | `brick_xxx`                                      |
| `build.gradle.kts` 的 namespace | `io.github.lee.brick.kmp.placeholder`         | `io.github.lee.brick.kmp.xxx`                    |
| 源码包路径                      | `src/**/io/github/lee/brick/kmp/placeholder/` | `.../kmp/xxx/`                                   |
| `packages/_brick/README.md`     | —                                             | 换成真 README，写"解决什么问题 + 为什么这么设计" |

`settings.gradle.kts` 的 `loadLocalAll("packages")` 会自动 include，模块名就是目录名（`:brick_xxx`，**没有 `:packages:` 前缀**）。

## 模板里已经配好的东西

- `jvmToolchain(17)`、`jvmTarget = JVM_11`（跟其余模块一致，别改）
- 目标集：`iosArm64` / `iosSimulatorArm64` / `jvm` / `js { browser() }` / `wasmJs { browser() }` / `android`
- **不要加 `iosX64()`**：`org.jetbrains.androidx.lifecycle:*` 的 iosX64 变体在 Maven 不存在（404），
  加了会在依赖解析阶段失败，报 "Couldn't resolve dependency ... in appleMain"
- `androidResources { enable = false }`：纯逻辑模块不需要 res，需要 Compose 资源再打开

## 按需删目标

只写 common 逻辑、不碰浏览器的模块（比如 storage）可以把 `browser()` 换成 `nodejs()`，减少 CI 的浏览器依赖。
