#!/usr/bin/env bash
# 在 BrickKMP 聚合工程里新建一个 app。
#
#   ./scripts/new-app.sh <目录名> <包名/applicationId>
#   ./scripts/new-app.sh notes io.github.lee.kmp.apps.notes
#
# 干了什么：
#   1. 把 templates/app 复制成 apps/<目录名>（core + features/hello + shared + 四个宿主）；
#   2. 目录名 __PKGPATH__ 换成包路径，文件里的 __APP_NAME__ / __APP_ID__ 换成实际值；
#   3. 从本仓库现有 app 复制**二进制**资源（Android 启动图标、iOS 的 Xcode 工程与 xcassets）——
#      这些没法塞进 git patch / 文本模板，所以只能拷；
#   4. 不需要改 settings.gradle.kts：apps/ 下的目录会被 loadApps 自动 include。
#
# 新 app 的所有 brick_* 都是**本地模块依赖**（project(":brick_ui")），改库代码立刻生效。
#
# 注意（踩过的坑，改这个文件前先读）：
#   - 变量引用一律写 ${VAR}。`$APP_SLUG（` 这种"变量紧跟中文/全角标点"的写法，在 macOS 自带的
#     bash 3.2 上会把后面的多字节字符吞进变量名，配合 set -u 直接
#     "APP_SLUG?: unbound variable"（参数其实都传了）。
#   - 包路径用 tr 算，不要用 "${APP_ID//./\/}"：bash 3.2 不把 `\/` 当 `/`，
#     结果会造出名字里带反斜杠的目录（IDE 里显示成 io\.github\.lee...）。
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TEMPLATE="${REPO_ROOT}/templates/app"
ASSET_APP="${REPO_ROOT}/app"

usage() {
    cat <<'EOF'
用法: ./scripts/new-app.sh <目录名> <包名>

  <目录名>  app 目录与 Gradle 模块名，小写字母/数字/下划线，如 notes、my_app
  <包名>    反向域名，同时作为 applicationId 与源码包路径，如 io.github.lee.kmp.apps.notes

例:
  ./scripts/new-app.sh notes io.github.lee.kmp.apps.notes

建好后:
  ./gradlew :apps:notes:desktopApp:run        # 桌面，最快看到效果
  ./gradlew :apps:notes:androidApp:installDebug
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" || $# -ne 2 ]]; then
    usage
    exit 1
fi

APP_SLUG="$1"
APP_ID="$2"

if [[ ! "${APP_SLUG}" =~ ^[a-z][a-z0-9_]*$ ]]; then
    echo "✗ 目录名不合法: ${APP_SLUG}" >&2
    echo "  只允许小写字母开头 + 小写字母/数字/下划线" >&2
    exit 1
fi
if [[ ! "${APP_ID}" =~ ^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$ ]]; then
    echo "✗ 包名不合法: ${APP_ID}" >&2
    echo "  要写成反向域名，如 io.github.lee.kmp.apps.notes" >&2
    exit 1
fi
if [[ ! -d "${TEMPLATE}" ]]; then
    echo "✗ 找不到模板目录: ${TEMPLATE}" >&2
    exit 1
fi

TARGET="${REPO_ROOT}/apps/${APP_SLUG}"
if [[ -e "${TARGET}" ]]; then
    echo "✗ 目标已存在: apps/${APP_SLUG}" >&2
    echo "  换个名字，或先自己删掉" >&2
    exit 1
fi

echo "▸ 复制模板 → apps/${APP_SLUG}"
mkdir -p "${REPO_ROOT}/apps"
cp -R "${TEMPLATE}" "${TARGET}"

# 包路径必须用 tr 算，不能用 "${APP_ID//./\/}"：bash 3.2 会把 `\/` 原样留下，
# mkdir -p 之后磁盘上是一串叫 `io\`、`github\` 的目录（Kotlin 不校验目录名与包名，
# 编译照样过，但 IDE 里整棵树是 `io\.github\.lee...`，导航/重构全别扭）。
PKG_PATH="$(printf '%s' "${APP_ID}" | tr '.' '/')"
if [[ "${PKG_PATH}" != */* || "${PKG_PATH}" == *\\* ]]; then
    echo "✗ 包路径计算异常: '${PKG_PATH}'" >&2
    echo "  期望形如 io/github/xxx" >&2
    exit 1
fi

echo "▸ 包路径 __PKGPATH__ → ${PKG_PATH}"
while IFS= read -r -d '' placeholder; do
    parent="$(dirname "${placeholder}")"
    mkdir -p "${parent}/${PKG_PATH}"
    # 占位目录下可能有多层（core / feature/hello 等），整体搬过去
    ( cd "${placeholder}" && find . -mindepth 1 -maxdepth 1 -exec mv {} "${parent}/${PKG_PATH}/" \; )
    rmdir "${placeholder}"
done < <(find "${TARGET}" -depth -type d -name '__PKGPATH__' -print0)

# 兜底：真生成了含反斜杠的路径就立刻失败，别等 IDE 里才发现
if [[ -n "$(find "${TARGET}" -name '*\\*' -print -quit)" ]]; then
    echo "✗ 生成的源码路径里出现了反斜杠，请把 PKG_PATH 的计算结果报给维护者" >&2
    exit 1
fi

echo "▸ 替换占位符 __APP_NAME__ / __APP_ID__"
find "${TARGET}" -type f \
    \( -name '*.kt' -o -name '*.kts' -o -name '*.xml' -o -name '*.md' -o -name '*.swift' \
       -o -name '*.xcconfig' -o -name '*.plist' -o -name '*.html' -o -name '*.css' -o -name '*.pro' \) \
    -print0 | while IFS= read -r -d '' f; do
    # sed -i 的备份后缀在 GNU / BSD 上写法不同，统一给 .bak 再删，省得判断平台
    sed -i.bak -e "s/__APP_ID__/${APP_ID}/g" -e "s/__APP_NAME__/${APP_SLUG}/g" "${f}"
done
find "${TARGET}" -name '*.bak' -delete

#== 二进制资源：只能从仓库现有的 app 拷 ====================================
# 启动图标是 PNG，Xcode 的 project.pbxproj 又必须整体一致，都不适合放进文本模板
echo "▸ 复制 Android 启动图标"
RES_SRC="${ASSET_APP}/androidApp/src/main/res"
RES_DST="${TARGET}/androidApp/src/main/res"
if [[ -d "${RES_SRC}" ]]; then
    mkdir -p "${RES_DST}/drawable"
    cp -R "${RES_SRC}"/mipmap-* "${RES_DST}/" 2>/dev/null || true
    cp "${RES_SRC}"/drawable/ic_launcher_* "${RES_DST}/drawable/" 2>/dev/null || true
else
    echo "  ! 没找到 ${RES_SRC}，Android 启动图标需要自己放（manifest 里引用了 @mipmap/ic_launcher）" >&2
fi

echo "▸ 复制 iOS Xcode 工程与 xcassets"
IOS_SRC="${ASSET_APP}/iosApp"
if [[ -d "${IOS_SRC}" ]]; then
    mkdir -p "${TARGET}/iosApp"
    [[ -d "${IOS_SRC}/iosApp.xcodeproj" ]] && cp -R "${IOS_SRC}/iosApp.xcodeproj" "${TARGET}/iosApp/"
    [[ -d "${IOS_SRC}/iosApp/Assets.xcassets" ]] && cp -R "${IOS_SRC}/iosApp/Assets.xcassets" "${TARGET}/iosApp/iosApp/"
    [[ -d "${IOS_SRC}/iosApp/Preview Content" ]] && cp -R "${IOS_SRC}/iosApp/Preview Content" "${TARGET}/iosApp/iosApp/"
else
    echo "  ! 没找到 ${IOS_SRC}，iOS 宿主需要在 Xcode 里自己建工程" >&2
fi

cat <<EOF

✓ 完成: apps/${APP_SLUG}
  applicationId = ${APP_ID}

  桌面跑起来   ./gradlew :apps:${APP_SLUG}:desktopApp:run
  Web 跑起来   ./gradlew :apps:${APP_SLUG}:webApp:wasmJsBrowserDevelopmentRun
  Android      ./gradlew :apps:${APP_SLUG}:androidApp:installDebug
  iOS          open apps/${APP_SLUG}/iosApp/iosApp.xcodeproj

  接下来看 apps/${APP_SLUG}/README.md：加页面、加 feature 的步骤都在里面。
EOF
