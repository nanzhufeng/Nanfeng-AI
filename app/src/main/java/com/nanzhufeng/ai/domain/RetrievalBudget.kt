package com.nanzhufeng.ai.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Device-local, per attempt. Amounts from providers stay in their original currency. */
data class RetrievalBudget(
    val scope: String,
    val granted: Long,
    val currency: String = "",
    val spent: Long = 0,
    val peak: Long = 0,
    val covered: Int = 0,
    val uncertain: Boolean = false,
    val planned: Int = 0,
    val pauseReason: String = "",
) {
    init {
        require(granted in 0..MAX_GRANT && currency in setOf("", "CNY", "USD"))
        require(peak in 0..spent && covered >= 0 && (planned == 0 || planned >= covered) && (currency.isNotEmpty() || spent == 0L))
    }
    private fun cny(amount: Long): Long = if (currency != "USD") amount else
        BigDecimal.valueOf(amount).multiply(BigDecimal("6.7203091455560326320"))
            .setScale(0, RoundingMode.CEILING).min(BigDecimal.valueOf(Long.MAX_VALUE)).longValueExact()

    fun canSearch() = !uncertain && peak <= Long.MAX_VALUE - spent &&
        (granted == 0L || granted > cny(spent) && cny(spent + peak) <= granted)

    fun record(code: String?, amount: Long?): RetrievalBudget {
        if (uncertain || amount == null || amount < 0 || amount > Long.MAX_VALUE - spent ||
            code == null || code !in setOf("USD", "CNY") || currency.isNotEmpty() && currency != code)
            return copy(uncertain = true)
        return copy(currency = code, spent = spent + amount, peak = maxOf(peak, amount))
    }

    fun summary(): String {
        val used = cny(spent)
        if (granted==0L) return "未设检索预算 · 已用 " + when {
            uncertain && currency.isEmpty() -> "未知"
            uncertain -> money(used) + " + 未知"
            else -> money(used)
        }
        if (uncertain && currency.isEmpty()) return "检索预算 ${money(granted)} · 已用 未知 · 剩余待确认"
        val balance = granted - used
        return "检索预算 ${money(granted)} · 已用 ${money(used)}" + when {
            uncertain -> " + 未知 · 剩余待确认"
            balance < 0 -> " · 超出 ${money(-balance)} · 剩余 ¥0"
            else -> " · 剩余 ${money(balance)}"
        }
    }

    companion object {
        const val MAX_GRANT = 9_000_000_000_000_000L
        fun parse(text: String): Long? = text.trim().takeIf { it.matches(Regex("""[0-9]{1,10}(\.[0-9]{1,2})?""")) }
            ?.toBigDecimal()?.movePointRight(6)?.longValueExact()?.takeIf { it in 1..MAX_GRANT }
        fun money(amount: Long) = "¥" + BigDecimal.valueOf(amount, 6).stripTrailingZeros().toPlainString()
    }
}
