package com.eblueman.smscenter.domain.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsFilterEvaluatorTest {

    @Test
    fun allowlistOverridesHigherPriorityBlockRuleByDefault() {
        val decision = evaluate(
            message = inbound(sender = "+1 (202) 555-0123", body = "promo offer"),
            rules = listOf(
                rule(
                    id = "block",
                    priority = 100,
                    effect = SmsFilterEffect.BLOCK,
                    conditions = listOf(SmsFilterCondition.BodyContains("promo"))
                ),
                rule(
                    id = "trusted",
                    priority = -100,
                    effect = SmsFilterEffect.ALLOW,
                    conditions = listOf(SmsFilterCondition.SenderExact("+12025550123"))
                )
            )
        )

        assertEquals(
            SmsFilterDecision.Matched(
                ruleId = "trusted",
                effect = SmsFilterEffect.ALLOW,
                reasonCode = FilterReasonCode.ALLOWLIST_MATCH
            ),
            decision
        )
    }

    @Test
    fun explicitAllowlistOverridePreferenceCanBeDisabled() {
        val decision = SmsFilterEvaluator.evaluate(
            message = inbound(sender = "+12025550123", body = "promo"),
            rules = listOf(
                rule("allow", -1, SmsFilterEffect.ALLOW, listOf(SmsFilterCondition.SenderExact("+12025550123"))),
                rule("block", 10, SmsFilterEffect.BLOCK, listOf(SmsFilterCondition.BodyContains("promo")))
            ),
            nowEpochMillis = NOW,
            allowlistOverridesRules = false
        )

        assertEquals("block", (decision as SmsFilterDecision.Matched).ruleId)
    }

    @Test
    fun highestPriorityMatchingRuleWinsAndTiesUseRuleId() {
        val message = inbound(body = "sale now")
        val rules = listOf(
            rule("z-rule", 5, SmsFilterEffect.QUARANTINE, listOf(SmsFilterCondition.BodyContains("sale"))),
            rule("b-rule", 5, SmsFilterEffect.BLOCK, listOf(SmsFilterCondition.BodyContains("now"))),
            rule("a-rule", 1, SmsFilterEffect.MARK_ONLY, listOf(SmsFilterCondition.BodyContains("sale")))
        )

        val decision = evaluate(message, rules)

        assertEquals("b-rule", (decision as SmsFilterDecision.Matched).ruleId)
        assertEquals(SmsFilterEffect.BLOCK, (decision as SmsFilterDecision.Matched).effect)
    }

    @Test
    fun allModeRequiresEveryCondition() {
        val allRule = rule(
            id = "all",
            conditions = listOf(
                SmsFilterCondition.SenderPrefix("+1202"),
                SmsFilterCondition.BodyContains("invoice"),
                SmsFilterCondition.DirectionIs(SmsDirection.INBOUND)
            ),
            matchMode = RuleMatchMode.ALL
        )
        val noMatch = evaluate(inbound(sender = "+12025550123", body = "hello"), listOf(allRule))
        val match = evaluate(inbound(sender = "+12025550123", body = "invoice 123"), listOf(allRule))

        assertEquals(SmsFilterDecision.NoMatch, noMatch)
        assertEquals(FilterReasonCode.RULE_ALL_CONDITIONS_MATCHED, (match as SmsFilterDecision.Matched).reasonCode)
    }

    @Test
    fun anyModeUsesFirstMatchingConditionInDeclaredOrder() {
        val rule = rule(
            id = "any",
            conditions = listOf(
                SmsFilterCondition.BodyContains("invoice"),
                SmsFilterCondition.SenderPrefix("+1202")
            ),
            matchMode = RuleMatchMode.ANY
        )

        val decision = evaluate(inbound(sender = "+12025550123", body = "invoice"), listOf(rule))

        assertEquals(FilterReasonCode.BODY_CONTAINS_MATCH, (decision as SmsFilterDecision.Matched).reasonCode)
    }

    @Test
    fun senderExactAndPrefixNormalizeSeparatorsAndPersianDigits() {
        val exact = rule(
            "exact",
            conditions = listOf(SmsFilterCondition.SenderExact("+1 (202) ۵۵۵-۰۱۲۳"))
        )
        val prefix = rule(
            "prefix",
            conditions = listOf(SmsFilterCondition.SenderPrefix("+1-202"))
        )

        assertTrue(evaluate(inbound(sender = "+12025550123"), listOf(exact)) is SmsFilterDecision.Matched)
        assertTrue(evaluate(inbound(sender = "+1 202 555 0123"), listOf(prefix)) is SmsFilterDecision.Matched)
    }

    @Test
    fun textNormalizationHandlesArabicPersianLettersDigitsAndWhitespace() {
        val rule = rule(
            "unicode",
            conditions = listOf(SmsFilterCondition.BodyExact("کد تایید ۱۲۳۴"))
        )

        val decision = evaluate(
            inbound(body = "كـد   تاييد ١٢٣٤"),
            listOf(rule)
        )

        assertTrue(decision is SmsFilterDecision.Matched)
    }

    @Test
    fun keywordMatchingIsCaseInsensitiveAndDoesNotUseRegex() {
        val rule = rule(
            "keywords",
            conditions = listOf(SmsFilterCondition.KeywordAny(listOf("urgent", "invoice")))
        )

        assertTrue(evaluate(inbound(body = "URGENT: call me"), listOf(rule)) is SmsFilterDecision.Matched)
        assertEquals(SmsFilterDecision.NoMatch, evaluate(inbound(body = "u.r.g.e.n.t"), listOf(rule)))
    }

    @Test
    fun disabledAndExpiredRulesAreIgnored() {
        val rules = listOf(
            rule("disabled", 100, SmsFilterEffect.BLOCK, listOf(SmsFilterCondition.BodyContains("offer")), enabled = false),
            rule("expired", 90, SmsFilterEffect.BLOCK, listOf(SmsFilterCondition.BodyContains("offer")), expiresAt = NOW),
            rule("active", 1, SmsFilterEffect.MARK_ONLY, listOf(SmsFilterCondition.BodyContains("offer")), expiresAt = NOW + 1)
        )

        val decision = evaluate(inbound(body = "offer"), rules)

        assertEquals("active", (decision as SmsFilterDecision.Matched).ruleId)
    }

    @Test
    fun directionConditionDistinguishesInboundAndOutbound() {
        val rule = rule(
            "incoming-only",
            conditions = listOf(SmsFilterCondition.DirectionIs(SmsDirection.INBOUND))
        )

        assertTrue(evaluate(inbound(), listOf(rule)) is SmsFilterDecision.Matched)
        assertEquals(
            SmsFilterDecision.NoMatch,
            evaluate(SmsFilterMessage("+12025550123", "hello", SmsDirection.OUTBOUND), listOf(rule))
        )
    }

    @Test
    fun duplicateRuleIdsAreRejectedInsteadOfDependingOnInputOrder() {
        val duplicateRules = listOf(
            rule("same", 1, SmsFilterEffect.BLOCK, listOf(SmsFilterCondition.BodyContains("x"))),
            rule("same", 2, SmsFilterEffect.ALLOW, listOf(SmsFilterCondition.BodyContains("x")))
        )

        assertEquals(
            SmsFilterDecision.InvalidConfiguration(FilterReasonCode.DUPLICATE_RULE_ID),
            evaluate(inbound(body = "x"), duplicateRules)
        )
    }

    @Test
    fun negativeEvaluationTimeIsRejected() {
        assertEquals(
            SmsFilterDecision.InvalidConfiguration(FilterReasonCode.INVALID_EVALUATION_TIME),
            SmsFilterEvaluator.evaluate(inbound(), emptyList(), -1)
        )
    }

    @Test
    fun excessiveRuleCountIsRejected() {
        val rules = List(257) { index ->
            rule("rule-$index", 0, SmsFilterEffect.BLOCK, listOf(SmsFilterCondition.BodyContains("x")))
        }

        assertEquals(
            SmsFilterDecision.InvalidConfiguration(FilterReasonCode.TOO_MANY_RULES),
            evaluate(inbound(), rules)
        )
    }

    @Test
    fun noMatchingRuleReturnsNoMatch() {
        assertEquals(
            SmsFilterDecision.NoMatch,
            evaluate(inbound(body = "hello"), listOf(rule("blocked", conditions = listOf(SmsFilterCondition.BodyContains("spam")))))
        )
    }

    @Test
    fun ruleAndKeywordCollectionsAreDefensiveCopies() {
        val suppliedKeywords = mutableListOf("first", "second")
        val keywordCondition = SmsFilterCondition.KeywordAny(suppliedKeywords)
        val suppliedConditions = mutableListOf<SmsFilterCondition>(keywordCondition)
        val rule = rule("immutable", conditions = suppliedConditions)

        suppliedKeywords.clear()
        suppliedConditions.clear()

        assertEquals(1, rule.conditions.size)
        assertEquals(listOf("first", "second"), (rule.conditions.single() as SmsFilterCondition.KeywordAny).values)
    }

    private fun evaluate(
        message: SmsFilterMessage,
        rules: List<SmsFilterRule>
    ): SmsFilterDecision = SmsFilterEvaluator.evaluate(message, rules, NOW)

    private fun inbound(
        sender: String? = "+12025550123",
        body: String = "hello"
    ) = SmsFilterMessage(sender, body, SmsDirection.INBOUND)

    private fun rule(
        id: String,
        priority: Int = 0,
        effect: SmsFilterEffect = SmsFilterEffect.BLOCK,
        conditions: List<SmsFilterCondition>,
        matchMode: RuleMatchMode = RuleMatchMode.ANY,
        enabled: Boolean = true,
        expiresAt: Long? = null
    ) = SmsFilterRule(
        id = id,
        enabled = enabled,
        priority = priority,
        effect = effect,
        matchMode = matchMode,
        conditions = conditions,
        expiresAtEpochMillis = expiresAt
    )

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
