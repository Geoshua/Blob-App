package com.geoshua.childsafety.core.report

/** Payment details the other person named (SPEC-v2.md 8). Each value is quoted as written. */
data class PaymentDetails(
    val amount: String?,
    val methods: List<String>,
    val deadline: String?,
    val ibans: List<String>,
    val paypalLinks: List<String>,
    val wallets: List<String>,
    val emails: List<String>,
) {
    /** Everything that names where the money should go. */
    val identifiers: List<String> get() = (ibans + paypalLinks + wallets + emails).distinct()

    val isEmpty: Boolean get() = amount == null && methods.isEmpty() && deadline == null && identifiers.isEmpty()
}

/**
 * Finds payment details in the saved messages with fixed patterns (ported from First10's
 * ReportBuilder.payment). No model, nothing leaves the phone. It only quotes what is in the
 * text; the child checks the result on the report page.
 */
object PaymentFinder {
    private val AMOUNT = Regex(
        "(\\d[\\d.,]*) ?(€|eur(?:o|os)?|\\$|usd|dollars?|£|₺|tl|lira|грн|₴)(?!\\p{L})|([€\\$£₺]) ?(\\d[\\d.,]*)",
        RegexOption.IGNORE_CASE,
    )

    /** German names: they go into the German statement for the police. */
    private val METHODS = listOf(
        "PayPal" to Regex("pay ?pal|пейпал|باي ?بال|پی ?پل", RegexOption.IGNORE_CASE),
        "Gutscheinkarte" to Regex("gift ?card|gutschein|geschenkkarte|steam|itunes|google play|hediye kart|گیفت ?کارت|بطاقة", RegexOption.IGNORE_CASE),
        "Paysafecard" to Regex("paysafe", RegexOption.IGNORE_CASE),
        "Kryptowährung" to Regex("bitcoin|btc|crypto|krypto|usdt|kripto|біткоїн|крипт|بيتكوين|بیت ?کوین|تتر", RegexOption.IGNORE_CASE),
        "Cash App" to Regex("cash ?app", RegexOption.IGNORE_CASE),
        "Überweisung" to Regex("überweis|ueberweis|bank transfer|iban|havale", RegexOption.IGNORE_CASE),
    )
    private val DEADLINE = Regex(
        "(\\d+) ?(min(?:uten|utes|s)?|stunden?|std|hours?|hrs?|h|dakika|dk|saat|хв(?:илин)?|годин[иу]?)(?!\\p{L})",
        RegexOption.IGNORE_CASE,
    )
    private val IBAN = Regex("\\b[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{4}){3,7}(?: ?[A-Z0-9]{1,3})?\\b")
    private val EMAIL = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]*\\w")
    private val WALLET = Regex("\\b(bc1[a-z0-9]{25,60}|[13][a-km-zA-HJ-NP-Z1-9]{25,34}|0x[a-fA-F0-9]{40})\\b")
    private val PAYPAL_LINK = Regex("paypal\\.(?:me|com/paypalme)/[\\w.-]*\\w", RegexOption.IGNORE_CASE)

    fun find(texts: List<String>): PaymentDetails {
        val all = texts.joinToString("\n")
        fun every(pattern: Regex) = pattern.findAll(all).map { it.value.trim() }.distinct().toList()
        return PaymentDetails(
            amount = AMOUNT.find(all)?.value?.trim(),
            methods = METHODS.filter { it.second.containsMatchIn(all) }.map { it.first },
            deadline = DEADLINE.find(all)?.value?.trim(),
            ibans = every(IBAN),
            paypalLinks = every(PAYPAL_LINK),
            wallets = every(WALLET),
            emails = every(EMAIL),
        )
    }
}
