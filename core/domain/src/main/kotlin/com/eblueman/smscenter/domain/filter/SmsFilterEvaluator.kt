package com.eblueman.smscenter.domain.filter

import java.text.Normalizer
import java.util.Locale

enum class SmsDirection { INBOUND, OUTBOUND }

enum class SmsFilterEffect { ALLOW, BLOCK, QUARANTINE, MARK_ONLY }

enum class RuleMatchMode { ALL, ANY }

enum class FilterReasonCode {
    ALLOWLIST_MATCH,
    SENDER_EXACT_MATCH,
    SENDER_PREFIX_MATCH,
    BODY_CONTAINS_MATCH,
    BODY_EXACT_MATCH,
    KEYWORD_MATCH,
    DIRECTION_MATCH,
    RULE_ALL_CONDITIONS_MATCHED,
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

    class KeywordAny(keywords: List<String>) : SmsFilterCondition {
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

    internal fun matches(message: NormalizedSmsFilterMessage): FilterReasonCode? {
        val matchedReasons = conditionSnapshot.mapNotNull { condition ->
            matchCondition(condition, message)
        }

        return when (matchMode) {
            RuleMatchMode.ALL -> {
                if (matchedReasons.size != conditionSnapshot.size) {
                    null
                } else if (conditionSnapshot.size == 1) {
                    matchedReasons.first()
                } else {
                    FilterReasonCode.RULE_ALL_CONDITIONS_MATCHED
                }
            }
            RuleMatchMode.ANY -> matchedReasons.firstOrNull()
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

internal data class NormalizedSmsFilterMessage(
    val senderAddress: String?,
    val body: String,
    val direction: SmsDirection
)

/**
 * Deterministic, platform-independent SMS rule evaluator.
 *
 * The evaluator never performs storage, notification, blocking, or deletion.
 * Callers must map the decision to platform operations separately and report
 * actual outcomes only after those operations have been verified. Evaluation
 * must run away from Android's main thread.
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
            return SmsFilterDecision.InvalidConfiguration(FilterReasonCode.INVALID_EVALUATION_TIME)
        }
        if (rules.size > MAX_RULES) {
            return SmsFilterDecision.InvalidConfiguration(FilterReasonCode.TOO_MANY_RULES)
        }
        if (rules.map { it.id }.toSet().size != rules.size) {
            return SmsFilterDecision.InvalidConfiguration(FilterReasonCode.DUPLICATE_RULE_ID)
        }

        val normalizedMessage = NormalizedSmsFilterMessage(
            senderAddress = message.senderAddress?.let(::normalizeSender),
            body = normalizeText(message.body),
            direction = message.direction
        )
        val activeRules = rules.asSequence()
            .filter { it.enabled }
            .filter { it.expiresAtEpochMillis == null || it.expiresAtEpochMillis > nowEpochMillis }
            .toList()

        if (allowlistOverridesRules) {
            val allowMatch = firstMatch(
                activeRules.filter { it.effect == SmsFilterEffect.ALLOW }.sortedWith(ruleOrder),
                normalizedMessage
            )
            if (allowMatch != null) {
                return SmsFilterDecision.Matched(
                    ruleId = allowMatch.first.id,
                    effect = SmsFilterEffect.ALLOW,
                    reasonCode = FilterReasonCode.ALLOWLIST_MATCH
                )
            }
        }

        val candidates = if (allowlistOverridesRules) {
            activeRules.filter { it.effect != SmsFilterEffect.ALLOW }
        } else {
            activeRules
        }
        val match = firstMatch(candidates.sortedWith(ruleOrder), normalizedMessage)
            ?: return SmsFilterDecision.NoMatch

        return SmsFilterDecision.Matched(
            ruleId = match.first.id,
            effect = match.first.effect,
            reasonCode = match.second
        )
    }

    private fun firstMatch(
        rules: List<SmsFilterRule>,
        message: NormalizedSmsFilterMessage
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
    message: NormalizedSmsFilterMessage
): FilterReasonCode? = when (condition) {
    is SmsFilterCondition.SenderExact -> {
        if (message.senderAddress == normalizeSender(condition.address)) {
            FilterReasonCode.SENDER_EXACT_MATCH
        } else null
    }
    is SmsFilterCondition.SenderPrefix -> {
        if (message.senderAddress?.startsWith(normalizeSender(condition.prefix)) == true) {
            FilterReasonCode.SENDER_PREFIX_MATCH
        } else null
    }
    is SmsFilterCondition.BodyContains -> {
        if (message.body.contains(normalizeText(condition.phrase))) {
            FilterReasonCode.BODY_CONTAINS_MATCH
        } else null
    }
    is SmsFilterCondition.BodyExact -> {
        if (message.body == normalizeText(condition.text)) {
            FilterReasonCode.BODY_EXACT_MATCH
        } else null
    }
    is SmsFilterCondition.KeywordAny -> {
        if (condition.values.any { message.body.contains(normalizeText(it)) }) {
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
        .replace("\u0640", "")
        .map { char ->
            val digit = Character.digit(char, 10)
            if (digit in 0..9) ('0'.code + digit).toChar() else char
        }
        .joinToString(separator = "")
    return normalized.replace(WHITESPACE, " ").trim()
}

private fun normalizeSender(value: String): String = normalizeText(value)
    .filterNot { it.isWhitespace() || it == '-' || it == '(' || it == ')' || it == '.' }

private const val MAX_RULES = 256
private const val MAX_RULE_ID_LENGTH = 128
private const val MAX_CONDITIONS_PER_RULE = 8
private const val MAX_KEYWORDS = 16
private const val MAX_SENDER_LENGTH = 128
private const val MAX_CONDITION_TEXT_LENGTH = 256
private const val MAX_EXACT_BODY_LENGTH = 4_096
private const val MAX_MESSAGE_LENGTH = 65_536
private val WHITESPACE = Regex("\\s+")
private val ARABIC_DIACRITICS = Regex("[\\u064B-\\u065F\\u0670]")
