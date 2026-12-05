package com.saadm.zenith.domain.sms

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every message here is made up. They imitate common layouts and are not proof against real ones. */
class SmsParserTest {

    private val arrived = LocalDate.of(2026, 12, 3)
    private val first = LocalDate.of(2026, 12, 1)

    private fun read(body: String, received: LocalDate? = arrived): SmsTxn {
        val result = SmsParser.parse(body, "VM-TESTBK", received)
        assertTrue("$result for $body", result is SmsResult.Read)
        return (result as SmsResult.Read).txn
    }

    private fun dropped(body: String, sender: String? = "VM-TESTBK"): SmsDrop? =
        (SmsParser.parse(body, sender, arrived) as? SmsResult.Dropped)?.reason

    @Test
    fun upiDebitOnSeparateLines() {
        val txn = read("Sent Rs.450.00\nFrom Test Bank A/C *1234\nTo RAVI KUMAR\nOn 01/12/26\nRef 412345678901\nNot you? Call 18000000000")
        assertEquals(SmsTxn(45000, true, "1234", "RAVI KUMAR", "412345678901", first, false), txn)
    }

    @Test
    fun theFirstVerbDecidesWhenBothSidesAreNamed() {
        val txn = read("Test Bank Acct XX123 debited for Rs 1,250.50 on 01-Dec-26; RAVI KUMAR credited. UPI:412345678901.")
        assertEquals(SmsTxn(125050, true, "123", "RAVI KUMAR", "412345678901", first, false), txn)
    }

    @Test
    fun amountWithoutACurrencyAfterDebitedBy() {
        val txn = read("Dear UPI user A/C X1234 debited by 20.0 on date 01Dec26 trf to RAVI KUMAR Refno 412345678901.")
        assertEquals(SmsTxn(2000, true, "1234", "RAVI KUMAR", "412345678901", first, false), txn)
    }

    @Test
    fun cardSpendIgnoresTheLimit() {
        val txn = read("INR 899 spent on Test Bank Credit Card ending 9876 at BIG BAZAAR on 2026-12-01. Avl Lmt: INR 45,000.00")
        assertEquals(SmsTxn(89900, true, "9876", "BIG BAZAAR", null, first, false), txn)
    }

    @Test
    fun balanceBeforeTheAmountIsStillSkipped() {
        val txn = read("A/c XX4321: Avl Bal is Rs 10,000.00 after Rs 500.00 debited")
        assertEquals(50000L, txn.amount)
        assertEquals(500L, read("Bal in a/c XX4321 as on 01-12-26 is Rs 900. Rs 5 debited").amount)
    }

    @Test
    fun creditFromAUpiId() {
        val txn = read("₹2,000 credited to a/c no. XXXXXXXX4321 from ravi.k@okaxis. UPI Ref No. 412345678901")
        assertEquals(SmsTxn(200000, false, "4321", "ravi.k@okaxis", "412345678901", arrived, false), txn)
    }

    @Test
    fun aRefundAfterAFailureIsKeptAndMarked() {
        val txn = read("Rs 300 reversed to your a/c XX4321 as the transaction failed.")
        assertTrue(txn.isRefund)
        assertEquals(false, txn.isDebit)
        assertEquals(30000L, txn.amount)
    }

    @Test
    fun aWarningAboutOtpDoesNotHideADebit() {
        assertEquals(10000L, read("Rs 100 debited from a/c XX4321. Never share your OTP with anyone.").amount)
    }

    @Test
    fun anotherCurrencyNeedsALook() {
        val txn = read("USD 12.50 spent on card XX9876 at EXAMPLE STORE. Avl limit Rs 5,000")
        assertNull(txn.amount)
        assertTrue(txn.needsLook)
    }

    @Test
    fun noDirectionNeedsALook() {
        val txn = read("Transaction of Rs 75 on a/c XX4321. Ref 412345678901")
        assertNull(txn.isDebit)
        assertTrue(txn.needsLook)
    }

    @Test
    fun aDateAfterArrivalOrImpossibleFallsBackToArrival() {
        assertEquals(arrived, read("Rs 10 debited from a/c XX4321 on 31/02/26").date)
        assertEquals(arrived, read("Rs 10 debited from a/c XX4321, valid till 01/01/30").date)
        assertNull(read("Rs 10 debited from a/c XX4321", received = null).date)
    }

    @Test
    fun messagesThatAreNotPaymentsAreDropped() {
        assertEquals(SmsDrop.OTP, dropped("123456 is your OTP for a payment of Rs 500. Do not share it."))
        assertEquals(SmsDrop.OTP, dropped("Use one time password 4455 to approve Rs 500 on card XX9876"))
        assertEquals(SmsDrop.FAILED, dropped("Payment of Rs 500 from a/c XX4321 was declined"))
        assertEquals(SmsDrop.REQUEST, dropped("Ravi has requested money Rs 500 from you on UPI"))
        assertEquals(SmsDrop.NOT_YET, dropped("Rs 999 will be debited from a/c XX4321 on 05/12/26"))
        assertEquals(SmsDrop.NOT_YET, dropped("Your card XX9876 bill of Rs 4,500 is due on 10/12/26"))
        assertEquals(SmsDrop.OFFER, dropped("Pre-approved loan of Rs 5,00,000 can be credited today. Apply now"))
        assertEquals(SmsDrop.NOT_A_TRANSACTION, dropped("Avl Bal in a/c XX4321 is Rs 10,000.00"))
        assertEquals(SmsDrop.NOT_A_TRANSACTION, dropped("We received your application. Thank you."))
        assertEquals(SmsDrop.PERSONAL_SENDER, dropped("I sent you Rs 500", sender = "+919000000000"))
    }
}
