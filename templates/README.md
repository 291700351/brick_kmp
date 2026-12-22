# templates/

`app/` 是 `scripts/new-app.sh` 用的骨架，**不参与 Gradle 构建**（`settings.gradle.kts` 不扫这个目录，
所以放占位符也不会把构建弄坏）。

三个占位符，脚本生成时会替换掉：

| 占位符 | 替换成 | 出现位置 |
|---|---|---|
| `__APP_NAME__` | 目录名（也是默认显示名） | 包外的标识：桌面窗口标题、`strings.xml` 的 `app_name`、`index.html` 的 `<title>`、`Config.xcconfig` 的 `PRODUCT_NAME` |
| `__APP_ID__` | 包名 / applicationId | `package` 声明、`namespace`、`applicationId`、`PRODUCT_BUNDLE_IDENTIFIER` |
| `__PKGPATH__` | 包路径目录（`a.b.c` → `a/b/c`） | 源码目录名 |

改骨架后自测一遍：

```bash
./scripts/new-app.sh demo_x io.github.lee.kmp.demo.x
./gradlew :apps:demo_x:shared:compileKotlinJvm :apps:demo_x:desktopApp:compileKotlin
rm -rf apps/demo_x
```
