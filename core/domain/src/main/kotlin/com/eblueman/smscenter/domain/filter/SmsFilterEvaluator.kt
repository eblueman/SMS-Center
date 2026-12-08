package com.eblueman.smscenter.domain.filter

import java.text.Normalizer
import java.util.Locale

enum class SmsDirection {
    INBOUND,
    OUTBOUND
}

enum class SmsFilterEffect {
    ALLOW,
    BLOCK,
    QUARANTINE,
    MARK_ONLY
}

enum class RuleMatchMode {
    ALL,
    ANY
}

enum class FilterReasonCode {
    ALLOWLIST_MATCH,
    SENDER_EXACT_MATCH,
    SENDER_PREFIX_MATCH,
    BODY_CONTAINS_MATCH,
    BODY_EXACT_MATCH,
    KEYWORD_MATCH,
    DIRECTION_MATCH,
    RULE_ALL_CONDITIONS_MATCHED,
    RULE_MATCHED,
    NO_RULE_MATCHED,
    INVALID_EVALUATION_TIME,
    TOO_MANY_RULES,
    DUPLICATE_RULE_ID
}

sealed interface SmsFilterCondition {
    data class SenderExact(val address: String) : SmsFilterCondition {
        init {
            require(address.isNotBlank() && address.length <= MAX_SENDER_LENGTH)
        }
    }

    data class SenderPrefix(val prefix: String) : SmsFilterCondition {
        init {
            require(prefix.isNotBlank() && prefix.length <= MAX_SENDER_LENGTH)
        }
    }

    data class BodyContains(val phrase: String) : SmsFilterCondition {
        init {
            require(phrase.isNotBlank() && phrase.length <= MAX_CONDITION_TEXT_LENGTH)
        }
    }

    data class BodyExact(val text: String) : SmsFilterCondition {
        init {
            require(text.isNotBlank() && text.length <= MAX_EXACT_BODY_LENGTH)
        }
    }

    data class KeywordAny(val keywords: List<String>) : SmsFilterCondition {
        private val keywordSnapshot = keywords.toList()

        val values: List<String>
            get() = keywordSnapshot.toList()

        init {
            require(keywordSnapshot.isNotEmpty() && keywordSnapshot.size <= MAX_KEYWORDS)
            require(keywordSnapshot.all { it.isNotBlank() && it.length <= MAX_CONDITION_TEXT_LENGTH })
        }
    }

    data class DirectionIs(val direction: SmsDirection) : SmsFilterCondition
}

class SmsFilterRule(
    val id: String,
    val enabled: Boolean,
    val priority: Int,
    val effect: SmsFilterEffect,
    val matchMode: RuleMatchMode,
    conditions: List<SmsFilterCondition>,
    val expiresAtEpochMillis: Long? = null
) {
    private val conditionSnapshot = conditions.toList()

    val conditions: List<SmsFilterCondition>
        get() = conditionSnapshot.toList()

    init {
        require(id.isNotBlank() && id.length <= MAX_RULE_ID_LENGTH)
        require(conditionSnapshot.isNotEmpty() && conditionSnapshot.size <= MAX_CONDITIONS_PER_RULE)
        require(expiresAtEpochMillis == null || expiresAtEpochMillis >= 0L)
    }

    internal fun matches(message: SmsFilterMessage): FilterReasonCode? {
        val matches = conditionSnapshot.mapNotNull { condition ->
            matchCondition(condition, message)?.let { condition to it }
        }

        return when (matchMode) {
            RuleMatchMode.ALL -> {
                if (matches.size != conditionSnapshot.size) {
                    null
                } else if (conditionSnapshot.size == 1) {
                    matches.first().second
                } else {
                    FilterReasonCode.RULE_ALL_CONDITIONS_MATCHED
                }
            }
            RuleMatchMode.ANY -> matches.firstOrNull()?.second
        }
    }
}

class SmsFilterMessage(
    val senderAddress: String?,
    val body: String,
    val direction: SmsDirection
) {
    init {
        require(body.length <= MAX_MESSAGE_LENGTH)
        require(senderAddress == null || senderAddress.length <= MAX_SENDER_LENGTH)
    }
}

sealed interface SmsFilterDecision {
    data class Matched(
        val ruleId: String,
        val effect: SmsFilterEffect,
        val reasonCode: FilterReasonCode
    ) : SmsFilterDecision

    data object NoMatch : SmsFilterDecision

    data class InvalidConfiguration(
        val reasonCode: FilterReasonCode
    ) : SmsFilterDecision
}

/**
 * Deterministic, platform-independent SMS rule evaluator.
 *
 * The evaluator never performs storage, notification, blocking, or deletion.
 * Callers must map the decision to platform operations separately and report
 * actual outcomes only after those operations have been verified.
 */
object SmsFilterEvaluator {
    /**
     * Evaluates at most [MAX_RULES] rules. Expiration is exclusive:
     * a rule expires when expiresAtEpochMillis <= nowEpochMillis.
     *
     * By default, any matching ALLOW rule takes precedence over every other
     * rule. If that preference is explicitly disabled, all matching rules
     * compete by priority descending and then rule ID ascending.
     */
    fun evaluate(
        message: SmsFilterMessage,
        rules: List<SmsFilterRule>,
        nowEpochMillis: Long,
        allowlistOverridesRules: Boolean = true
    ): SmsFilterDecision {
        if (nowEpochMillis < 0L) {
            return SmsFilterDecision.InvalidConfiguration(
                FilterReasonCode.INVALID_EVALUATION_TIME
            )
        }
        if (rules.size > MAX_RULES) {
            return SmsFilterDecision.InvalidConfiguration(FilterReasonCode.TOO_MANY_RULES)
        }
        if (rules.map { it.id }.toSet().size != rules.size) {
            return SmsFilterDecision.InvalidConfiguration(FilterReasonCode.DUPLICATE_RULE_ID)
        }

        val activeRules = rules.asSequence()
            .filter { it.enabled }
            .filter { it.expiresAtEpochMillis == null || it.expiresAtEpochMillis > nowEpochMillis }
            .toList()

        val ordered = if (allowlistOverridesRules) {
            val allowRules = activeRules
                .filter { it.effect == SmsFilterEffect.ALLOW }
                .sortedWith(ruleOrder)
            val allowMatch = firstMatch(allowRules, message)
            if (allowMatch != null) {
                return SmsFilterDecision.Matched(
                    ruleId = allowMatch.first.id,
                    effect = SmsFilterEffect.ALLOW,
                    reasonCode = FilterReasonCode.ALLOWLIST_MATCH
                )
            }
            activeRules.filter { it.effect != SmsFilterEffect.ALLOW }.sortedWith(ruleOrder)
        } else {
            activeRules.sortedWith(ruleOrder)
        }

        val match = firstMatch(ordered, message) ?: return SmsFilterDecision.NoMatch
        return SmsFilterDecision.Matched(
            ruleId = match.first.id,
            effect = match.first.effect,
            reasonCode = match.second
        )
    }

    private fun firstMatch(
        rules: List<SmsFilterRule>,
        message: SmsFilterMessage
    ): Pair<SmsFilterRule, FilterReasonCode>? {
        for (rule in rules) {
            val reason = rule.matches(message) ?: continue
            return rule to reason
        }
        return null
    }

    private val ruleOrder = compareByDescending<SmsFilterRule> { it.priority }
        .thenBy { it.id }
}

private fun matchCondition(
    condition: SmsFilterCondition,
    message: SmsFilterMessage
): FilterReasonCode? = when (condition) {
    is SmsFilterCondition.SenderExact -> {
        val sender = message.senderAddress ?: return null
        if (normalizeSender(sender) == normalizeSender(condition.address)) {
            FilterReasonCode.SENDER_EXACT_MATCH
        } else null
    }
    is SmsFilterCondition.SenderPrefix -> {
        val sender = message.senderAddress ?: return null
        if (normalizeSender(sender).startsWith(normalizeSender(condition.prefix))) {
            FilterReasonCode.SENDER_PREFIX_MATCH
        } else null
    }
    is SmsFilterCondition.BodyContains -> {
        if (normalizeText(message.body).contains(normalizeText(condition.phrase))) {
            FilterReasonCode.BODY_CONTAINS_MATCH
        } else null
    }
    is SmsFilterCondition.BodyExact -> {
        if (normalizeText(message.body) == normalizeText(condition.text)) {
            FilterReasonCode.BODY_EXACT_MATCH
        } else null
    }
    is SmsFilterCondition.KeywordAny -> {
        val body = normalizeText(message.body)
        if (condition.values.any { body.contains(normalizeText(it)) }) {
            FilterReasonCode.KEYWORD_MATCH
        } else null
    }
    is SmsFilterCondition.DirectionIs -> {
        if (message.direction == condition.direction) {
            FilterReasonCode.DIRECTION_MATCH
        } else null
    }
}

private fun normalizeText(value: String): String {
    val normalized = Normalizer.normalize(value, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .replace('\u064A', '\u06CC')
        .replace('\u0643', '\u06A9')
        .replace(ARABIC_DIACRITICS, "")
        .replace('\u0640', '\u0000')
        .filter { it != '\u0000' }
        .map { char ->
            val digit = Character.digit(char, 10)
            if (digit in 0..9) ('0'.code + digit).toChar() else char
        }
        .joinToString(separator = "")
    return normalized.replace(WHITESPACE, " ").trim()
}

private fun normalizeSender(value: String): String = normalizeText(value)
    .filterNot { it.isWhitespace() || it == '-' || it == '(' || it == ')' || it == '.' }

private const val MAX_RULES = 512
private const val MAX_RULE_ID_LENGTH = 128
private const val MAX_CONDITIONS_PER_RULE = 16
private const val MAX_KEYWORDS = 32
private const val MAX_SENDER_LENGTH = 128
private const val MAX_CONDITION_TEXT_LENGTH = 512
private const val MAX_EXACT_BODY_LENGTH = 4_096
private const val MAX_MESSAGE_LENGTH = 65_536
private val WHITESPACE = Regex("\\s+")
private val ARABIC_DIACRITICS = Regex("[\\u064B-\\u065F\\u0670]")
