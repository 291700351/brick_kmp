#!/usr/bin/env bash
#
# 把 build/distributions/brick-kmp-<version>.zip 上传到 Maven Central Portal。
#
# 凭证不是登录密码，是 Portal 的 User Token：central.sonatype.com → 右上角账号 → Generate User Token。
# 用法：
#   CENTRAL_USERNAME=xxx CENTRAL_PASSWORD=yyy scripts/publish-central.sh
#
# 为什么用脚本 + curl 而不是 Gradle 插件：
# Portal 只收整包 bundle，upload 是原子的（失败可以整包重传、不会在远端留下半套仓库）；
# 塞进 Gradle 反而要为一个 HTTP POST 引入第三方插件，还得处理它的签名/校验逻辑。
set -euo pipefail

: "${CENTRAL_USERNAME:?需要 CENTRAL_USERNAME（Maven Central Portal 的 User Token 用户名）}"
: "${CENTRAL_PASSWORD:?需要 CENTRAL_PASSWORD（Maven Central Portal 的 User Token 密码）}"

cd "$(dirname "$0")/.."

# 有签名密钥才会带 .asc；Central 没有 .asc 一定打回，这里先挡一道
if [ -z "${BRICK_SIGNING_KEY:-}" ] && ! grep -qE '^brick\.signing\.key=.+' gradle.properties ~/.gradle/gradle.properties 2>/dev/null; then
    echo "没有找到签名密钥（BRICK_SIGNING_KEY 或 brick.signing.key），Central 会拒绝：先配密钥再发。" >&2
    exit 1
fi

version="$(grep -E '^brick\.version=' gradle.properties | head -1 | cut -d= -f2 | tr -d '[:space:]')"
case "$version" in
    *-SNAPSHOT)
        echo "版本是 $version，SNAPSHOT 不能上 Maven Central。" >&2
        exit 1
        ;;
esac

echo "==> 打包 $version"
./gradlew bundleCentralRepo

zip="build/distributions/brick-kmp-${version}.zip"
[ -f "$zip" ] || { echo "没找到 $zip" >&2; exit 1; }

echo "==> 上传 $(du -h "$zip" | cut -f1) 的 $zip"
deployment_id="$(
    curl --fail-with-body -sS \
        -u "$CENTRAL_USERNAME:$CENTRAL_PASSWORD" \
        -F "bundle=@$zip" \
        "https://central.sonatype.com/api/v1/publisher/upload?publishingType=AUTO_RELEASE"
)"

echo "==> 已提交，deployment id: $deployment_id"
echo "    查状态：curl -sS -u \"\$CENTRAL_USERNAME:\$CENTRAL_PASSWORD\" \\"
echo "      \"https://central.sonatype.com/api/v1/publisher/status?id=$deployment_id\""
echo "    AUTO_RELEASE 会校验通过后自动发布（通常几分钟）；失败时状态里会给出具体是哪条要求没过。"
