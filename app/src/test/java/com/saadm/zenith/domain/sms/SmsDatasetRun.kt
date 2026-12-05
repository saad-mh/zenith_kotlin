package com.saadm.zenith.domain.sms

import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Not a check: runs the parser over a message dump kept outside git, and is skipped without one.
 * SMS_DUMP names a file of records split by U+001E, each "sender U+001F text". Outcomes are written
 * beside it, one line per record, to SMS_DUMP.out.
 */
class SmsDatasetRun {

    @Test
    fun run() {
        val path = System.getenv("SMS_DUMP")
        assumeTrue(path != null && File(path).exists())
        val records = File(path!!).readText().split('\u001e')
        File("$path.out").writeText(
            records.joinToString("\n") { record ->
                val (sender, text) = record.split('\u001f', limit = 2)
                when (val result = SmsParser.parse(text, sender)) {
                    is SmsResult.Dropped -> result.reason.name
                    is SmsResult.Read -> result.txn.run {
                        val kind = if (needsLook) "LOOK" else if (isDebit == true) "DEBIT" else "CREDIT"
                        listOf(kind, amount, account, counterparty, refNo, date).joinToString("\t") { it?.toString() ?: "" }
                    }
                }
            },
        )
    }
}
