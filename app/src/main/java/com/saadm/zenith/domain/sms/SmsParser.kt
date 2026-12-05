package com.saadm.zenith.domain.sms

import com.saadm.zenith.domain.model.MoneyFormatter
import java.time.DateTimeException
import java.time.LocalDate

/** What a bank SMS says. [amount] is in paise. Null means the field could not be read. */
data class SmsTxn(
    val amount: Long?,
    val isDebit: Boolean?,
    /** Last three or four digits of the account or card. */
    val account: String?,
    /** A UPI ID, or the name the money went to or came from. */
    val counterparty: String?,
    val refNo: String?,
    val date: LocalDate?,
    val isRefund: Boolean,
) {
    val needsLook: Boolean get() = amount == null || isDebit == null
}

enum class SmsDrop { PERSONAL_SENDER, OTP, FAILED, REQUEST, NOT_YET, OFFER, WALLET, NOT_A_TRANSACTION }

sealed interface SmsResult {
    data class Read(val txn: SmsTxn) : SmsResult
    data class Dropped(val reason: SmsDrop) : SmsResult
}

/**
 * Reads one message with no per-bank templates: each field is looked for on its own. The rules are in
 * docs/sms-import/PLAN.md, section 2.
 */
object SmsParser {

    /** [sender] and [received] are null for a pasted or shared message. */
    fun parse(body: String, sender: String? = null, received: LocalDate? = null): SmsResult {
        if (sender != null && sender.none { it.isLetter() }) return drop(SmsDrop.PERSONAL_SENDER)

        // Promises ("will be debited") are removed first, so their verbs never count as having happened.
        val done = NOT_YET.replace(body, " ")
        val verb = DIRECTION.find(done)
        val refund = REFUND.containsMatchIn(done)

        if (OTP_CODE.containsMatchIn(body) || (OTP.containsMatchIn(body) && verb == null)) return drop(SmsDrop.OTP)
        if (FAILED.containsMatchIn(body) && !refund) return drop(SmsDrop.FAILED)
        if (REQUEST.containsMatchIn(body)) return drop(SmsDrop.REQUEST)

        val account = ACCOUNT.find(done)?.groupValues?.get(1)
        val refNo = REFERENCE.find(done)?.groupValues?.get(1)
        // A prepaid wallet, or a shop's account under a phone number, is not a bank account or card.
        if (PHONE_ACCOUNT.containsMatchIn(body) || (account == null && WALLET.containsMatchIn(body))) {
            return drop(SmsDrop.WALLET)
        }
        if (PASSBOOK.containsMatchIn(body)) return drop(SmsDrop.NOT_A_TRANSACTION)
        if (account == null && refNo == null && OFFER.containsMatchIn(body)) return drop(SmsDrop.OFFER)
        if (verb == null && NOT_YET.containsMatchIn(body)) return drop(SmsDrop.NOT_YET)
        // Merchants and apps report payments too. A bank's message names an account, card, bank or reference.
        if (account == null && refNo == null && !FROM_A_BANK.containsMatchIn(body)) return drop(SmsDrop.NOT_A_TRANSACTION)

        val amount = amount(done)
        // With no verb, only an amount tied to an account is worth showing to the user.
        val foreign = FOREIGN.containsMatchIn(done)
        if (verb == null && (account == null || (amount == null && !foreign))) {
            return drop(SmsDrop.NOT_A_TRANSACTION)
        }
        // A verb with no figure, account or reference is ordinary talk ("we received your application").
        if (amount == null && !foreign && account == null && refNo == null) return drop(SmsDrop.NOT_A_TRANSACTION)

        val isDebit = verb?.let { it.groups["debit"] != null }
        return SmsResult.Read(
            SmsTxn(
                amount = amount,
                isDebit = isDebit,
                account = account,
                counterparty = counterparty(done, isDebit),
                refNo = refNo,
                date = date(done, received) ?: received,
                isRefund = refund,
            ),
        )
    }

    private fun drop(reason: SmsDrop) = SmsResult.Dropped(reason)

    /** The first rupee figure that is not a balance, limit or due. */
    private fun amount(text: String): Long? =
        (RUPEES.findAll(text).filterNot { BALANCE_BEFORE.containsMatchIn(text.take(it.range.first)) } +
            BARE_AMOUNT.findAll(text))
            .firstNotNullOfOrNull { MoneyFormatter.parse(it.groupValues[1].replace(EXTRA_ZEROS, "$1")) }

    private fun counterparty(text: String, isDebit: Boolean?): String? {
        UPI_ID.find(text)?.let { return it.value }
        if (isDebit == null) return null
        if (isDebit) PAYEE_CREDITED.find(text)?.let { return it.groupValues[1].trim().replace(SPACES, " ") }
        return (if (isDebit) PAID_TO else CAME_FROM).findAll(text)
            .map { it.groupValues[1].trim().replace(SPACES, " ") }
            .firstOrNull { name -> name.any { it.isLetter() } && !NOT_A_NAME.containsMatchIn(name) }
    }

    /** The first date in the text that exists and is not after the message arrived. */
    private fun date(text: String, received: LocalDate?): LocalDate? =
        DATE.findAll(text).firstNotNullOfOrNull { match ->
            val (isoYear, isoMonth, isoDay, day, _, month, year) = match.destructured
            val date = try {
                if (isoYear.isNotEmpty()) {
                    LocalDate.of(isoYear.toInt(), isoMonth.toInt(), isoDay.toInt())
                } else {
                    val number = month.toIntOrNull() ?: (MONTHS.indexOf(month.take(3).lowercase()) + 1)
                    LocalDate.of(year.toInt().let { if (it < 100) 2000 + it else it }, number, day.toInt())
                }
            } catch (_: DateTimeException) {
                null
            }
            date?.takeIf { received == null || !it.isAfter(received.plusDays(1)) }
        }

    private fun regex(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private val NOT_YET = regex(
        """\b(?:will|shall|would|can|could|may|to) be (?:auto[- ]?)?(?:debited|credited|deducted|charged|paid|refunded|reversed)\b|""" +
            """\b(?:is|are|falls?) due\b|\bdue (?:on|by|date)\b|\bignore if (?:already )?paid\b""",
    )

    // The earliest verb wins: "A/c debited; RAVI credited" is a debit.
    private val DIRECTION = regex(
        """\b(?:(?<credit>credited|received|deposited|refund(?:ed)?|reversed|reversal|credit of|(?:sent|paid) you""" +
            """|has (?:a )?credit(?= (?:for|of))|(?:neft|imps|rtgs) inward|credit(?=\s*:))""" +
            """|(?<debit>debited|spent|withdrawn|deducted|charged|sent|paid|purchase|debit of""" +
            """|debit(?=\s*:)|transferred from(?= (?:a/c|acct|account))""" +
            """|(?:transaction|txn) (?:number |of )[^!?]{0,80}?\bdone(?= (?:at|on))))\b""",
    )
    private val REFUND = regex("""\b(?:refund(?:ed)?|reversed|reversal|credited back)\b|/rev\b""")

    private val OTP = regex("""\b(?:otp|one[- ]time (?:password|pin)|verification code)\b""")
    private val OTP_CODE = regex(
        """\b\d{4,8} is (?:your |the )?(?:otp|one[- ]time|verification code)|\botp (?:is |: ?)\d{4,8}\b""",
    )
    private val FAILED = regex(
        """\b(?:failed|declined|unsuccessful|rejected|insufficient (?:funds|balance)|could not be (?:processed|completed))\b""",
    )
    private val REQUEST = regex(
        """\b(?:has requested|is requesting|requested (?:a )?(?:payment|money)|collect request|payment request)\b""",
    )
    private val OFFER = regex("""\b(?:offers?|pre-?approved|apply now|up ?to (?:rs|inr|₹))|% off\b""")

    private val RUPEES = regex("""(?:(?<![a-z])(?:rs|inr)(?![a-z])\.?|₹)\s*:?\s*([0-9][0-9,]*(?:\.\d+)?)""")
    // Some banks leave the currency out: "debited by 500.0".
    private val BARE_AMOUNT = regex("""\b(?:debited|credited) (?:by|for|with) ([0-9][0-9,]*(?:\.\d+)?)(?![\d/-])""")
    // A balance may name its account or date before the figure: "Bal in a/c XX4321 as on 01-12-26 is".
    private val BALANCE_BEFORE = regex(
        """(?:bal|balance|limit|lmt|outstanding|due)\b\.?""" +
            """(?:\s+(?:in|of|for|on)\s+(?:your\s+)?(?:a/c|acct?|account|card)\s*(?:no\.?\s*)?[x*]*\d+)?""" +
            """(?:\s+maintained)?(?:\s+as (?:on|of) [a-z0-9/\-]+)?[a-z :=\-]{0,25}$""",
    )
    private val EXTRA_ZEROS = Regex("(\\.\\d\\d)0+$")
    private val FOREIGN = regex("""\b(?:USD|EUR|GBP|AED|SGD|AUD|CAD|JPY) ?\d""")

    private val ACCOUNT = regex(
        // "A/cX1234" runs into its mask, "91XX1234" starts with digits, and some banks write plain "Ac XXXX1234".
        """(?<![a-z])(?:a/c|acct?|account|card|ac(?=\s+[x*]{2})|sb(?=-x))(?![a-wyz])\.?(?:\s*(?:no\.?|number|ending(?: in| with)?))?""" +
            """\s*[:\-]?\s*(?:\d{1,3}(?=[x*]))?[x*.\-]*\s*\d*?(\d{3,4})(?!\d)""",
    )

    private val REFERENCE = regex(
        """\b(?:ref(?:erence)?|rrn|utr|txn ?id|upi)\.?\s*(?:ref(?:erence)?)?\.?\s*(?:no|num(?:ber)?|id)?""" +
            """[\s.:#/\-]*((?=(?:[a-z]*\d){4})[a-z0-9]{8,})""",
    )

    private val UPI_ID = regex("""[a-z0-9*][a-z0-9._\-]+@[a-z][a-z0-9]+\b(?!\.[a-z])""")
    private val PAYEE_CREDITED = regex(""";\s*([a-z][a-z0-9 &'.\-]{1,40}?) credited\b""")
    private val PAID_TO = nameAfter("to|at")
    private val CAME_FROM = nameAfter("from|by")
    private val NOT_A_NAME = regex("""a/c|\b(?:ac|acct|account|card|your|you|block|report|call|sms|rs\d*|inr\d*)\b""")

    private fun nameAfter(words: String) = regex(
        """\b(?:$words)\b[ :]+(?:vpa )?([a-z0-9*][a-z0-9 &'._\-*/]{1,40}?)""" +
            """(?=\s+(?:on|ref|refno|upi|via|using|avl|bal|for|with|is|has|from|to|at)\b|\.(?:\s|$)|\s*[,;(\n]|\s*$)""",
    )

    private const val MONTH = "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec"
    private val MONTHS = MONTH.split("|")
    private val DATE = regex(
        // A date in figures needs the same separator twice, so amounts and account digits don't pass for one.
        """(?<!\d)(?:(20\d\d)-(\d\d)-(\d\d)|(\d{1,2})(?=([-/.])\d{1,2}\5\d\d|[-/ ]?(?:$MONTH))""" +
            """[-/. ]?(\d{1,2}|(?:$MONTH)[a-z]*)[-/ .,']{0,3}(\d{4}|\d\d))(?!\d)""",
    )
    private val WALLET = regex("""\byour \w*wallet\b|\b(?:paytm|pay) (?:wallet|balance)\b""")
    private val PHONE_ACCOUNT = regex("""\byour account (?:no\.? ?)?[6-9]\d{9}(?!\d)""")
    private val PASSBOOK = regex("""\bpassbook balance\b""")
    // "SB-xxx1234" is a savings account at banks that never write the word.
    private val FROM_A_BANK = regex("""a/c|\b(?:ac|acct|account|card|savings)\b|bank|\bsb-x""")
    private val SPACES = Regex("\\s+")
}
