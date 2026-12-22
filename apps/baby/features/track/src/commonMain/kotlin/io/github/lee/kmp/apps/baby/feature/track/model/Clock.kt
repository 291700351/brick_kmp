package io.github.lee.kmp.apps.baby.feature.track.model

/**
 * 当前时间（epoch 毫秒）。
 *
 * 为什么不用 `kotlinx-datetime`：v1 只需要"一个毫秒数"，引入整包日期库只是为了拿 `Clock.System`，
 * 而自然日、时区格式化这些真需要日期库的东西 v1 还没做（摘要按"过去 24 小时"算）。
 * 等要做"按自然日分组"时再一次性引入，那时改的只是摘要层。
 */
internal expect fun nowMillis(): Long
