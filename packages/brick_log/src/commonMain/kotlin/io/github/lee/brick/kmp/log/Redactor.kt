package io.github.lee.brick.kmp.log

/**
 * 日志脱敏。
 *
 * 两条路一起用，缺一条都会漏：
 *
 * 1. **登记过的值**（token、数据库口令、一次性签名）整串替换。光靠正则认不出"看起来像 UUID 的 token"，
 *    但知道它是什么值就可以精确抹掉；
 * 2. **常见字段名 / 头**按正则打码。这条兜住"值没登记过"的情况，比如从响应体里顺手打了一整段 JSON。
 *
 * 短于 [MIN_SECRET_LENGTH] 的值不登记：把 `"1"` 或 `"cn"` 也当密钥替换，日志会变成一团 `***`，反而没法排查。
 *
 * 线程模型：`secrets` 是 copy-on-write 的不可变集合，读不加锁；写（[addSecret]）只发生在启动、
 * 登录成功、刷新 token 这几个点，量极小。common 里没有 `synchronized`，与其为这点写去 expect/actual
 * 加锁，不如让读路径永远看到"某一版完整快照"。
 */
class Redactor {

    private var secrets: Set<String> = emptySet()

    private val patterns = listOf(
        // Authorization: Bearer xxx / Basic xxx
        Regex("""(?i)(bearer|basic)\s+[A-Za-z0-9._~+/=-]{8,}"""),
        // "password":"xxx" / "passphrase": "xxx" / token=xxx 这类键值。
        // 值那一组加了负向断言：已经是 *** 的不再套一层，`Bearer` / `Basic` 是认证方案词不是密钥，
        // 否则 `Authorization: Bearer xxx` 会被打成 `Authorization: *** ***`。
        Regex("""(?i)("?(?:password|passwd|passphrase|token|access_token|refresh_token|secret|api[_-]?key|authorization)"?\s*[:=]\s*)("?)(?!(?:bearer|basic)\b)(?!\*\*\*)([^"\s,}]{4,})\2"""),
        // Cookie: a=b; c=d
        Regex("""(?i)(cookie\s*:\s*)(.+)"""),
    )

    /** 登记一个"整串都要抹掉"的值，重复登记没关系。 */
    fun addSecret(value: String?) {
        if (value == null || value.length < MIN_SECRET_LENGTH) return
        val current = secrets
        if (value in current) return
        secrets = current + value
    }

    fun clearSecrets() {
        secrets = emptySet()
    }

    fun redact(text: String): String {
        if (text.isEmpty()) return text
        var out = text
        // 先抹登记过的值：它们最长、最危险，先替换掉就不会被后面的正则拆碎
        for (secret in secrets) {
            out = out.replace(secret, MASK)
        }
        out = patterns[0].replace(out) { m -> "${m.groupValues[1]} $MASK" }
        out = patterns[1].replace(out) { m -> "${m.groupValues[1]}${m.groupValues[2]}$MASK${m.groupValues[2]}" }
        out = patterns[2].replace(out) { m -> "${m.groupValues[1]}$MASK" }
        return out
    }

    companion object {
        const val MASK = "***"

        /** 太短的值当密钥替换会把正常日志打成马赛克。 */
        const val MIN_SECRET_LENGTH = 8
    }
}

/** 把 throwable 的 message 也过一遍脱敏，栈信息原样保留（cause 仍然是原始异常）。 */
class RedactedThrowable(
    message: String,
    cause: Throwable,
) : RuntimeException(message, cause)
