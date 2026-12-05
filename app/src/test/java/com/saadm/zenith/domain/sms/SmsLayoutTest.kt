package com.saadm.zenith.domain.sms

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Layouts taken from real messages. Banks, names, UPI IDs, account digits, references, amounts,
 * balances, links and phone numbers are all replaced; spacing and wording are kept.
 */
class SmsLayoutTest {

    private val arrived = LocalDate.of(2026, 12, 5)

    private fun check(
        body: String,
        paise: Long,
        isDebit: Boolean,
        account: String?,
        counterparty: String? = null,
        refNo: String? = null,
        date: String? = null,
        isRefund: Boolean = false,
    ) {
        val expected = SmsTxn(paise, isDebit, account, counterparty, refNo, date?.let(LocalDate::parse) ?: arrived, isRefund)
        assertEquals(body, SmsResult.Read(expected), SmsParser.parse(body, "VM-TESTBK", arrived))
    }

    private fun dropped(reason: SmsDrop, body: String) =
        assertEquals(body, SmsResult.Dropped(reason), SmsParser.parse(body, "VM-TESTBK", arrived))

    @Test
    fun upiSent() {
        check(
            "UPI Mandate:\nSent Rs.321.00\nfrom TEST Bank A/c 1111\nTo Shopname\n05/12/26\nRef 600000000001\nNot You? Call 18000000000/SMS BLOCK UPI to 9000000000",
            32100, true, "1111", "Shopname", "600000000001", "2026-12-05",
        )
        check(
            "Sent Rs.15.25\nFrom TEST Bank A/C *1111\nTo CITY METRO RAIL\nOn 04/12/26\nRef 000000000002\nNot You?\nCall 18000000000/SMS BLOCK UPI to 9000000000",
            1525, true, "1111", "CITY METRO RAIL", "000000000002", "2026-12-04",
        )
        check(
            "Rs. 25 sent from a/c xx2222 on 03-Aug-26 to ASHA ROY K (UPI Ref: 600000000003). Not you? Call 08000000000 - testpay",
            2500, true, "2222", "ASHA ROY K", "600000000003", "2026-08-03",
        )
    }

    @Test
    fun impsToAnotherAccount() = check(
        "IMPS INR 6,500.00\nsent from TEST Bank A/c XX1111 on 21-05-26\nTo A/c xxxxxxxxxx9999\nRef-600000000004\nNot you?Call 18000000000/SMS BLOCK OB to 9000000000",
        650000, true, "1111", refNo = "600000000004", date = "2026-05-21",
    )

    @Test
    fun debitNamingThePayee() = check(
        "Your A/c XX3333 debited by Rs. 25.00 on 23/11/26; A  B COMPANY S18A credited. RRN 600000000005. Available balance Rs. 8,000.00. Team TEST Bank",
        2500, true, "3333", "A B COMPANY S18A", "600000000005", "2026-11-23",
    )

    @Test
    fun cardAndAccountSpends() {
        check(
            "Spent Rs.5.19 From TEST Bank Card x4444 At EXAMPLE CLOUD CYBS SI On 2026-12-04:02:53:33 Bal Rs.3000.00 Not You? Call 18000000000/SMS BLOCK DC  4444 to 9000000000",
            519, true, "4444", "EXAMPLE CLOUD CYBS SI", date = "2026-12-04",
        )
        check(
            "Spent Rs.79.00 from A/C XX3333 at VIDEOSITE on 18/10/26. Not you? Call 180000000/SMS BLOCK (last 4 digit of card) to 9000000. TEST Bank",
            7900, true, "3333", "VIDEOSITE", date = "2026-10-18",
        )
    }

    @Test
    fun bankCharges() {
        // A six-digit mask is cut to its last four, so it matches the short form of the same account.
        check(
            "Dear Customer, Your a/c ending XXXXX773333 is debited by Rs. 11.38 as it did not have the required Average Monthly Balance of Rs. 10,000.00 on 112026. Your New balance is Rs 400.00. Click here to add funds and avoid charges in future : example.com/addfunds . Team TEST Bank.",
            1138, true, "3333",
        )
        check(
            "UPDATE: INR 414.99 debited from TEST Bank A/c XX771111 on 23-JUL-26. For: DEBIT CARD ANNUAL FEE-Jul-2026-ABC0000000000000",
            41499, true, "1111", date = "2026-07-23",
        )
    }

    @Test
    fun credits() {
        check(
            "Credit Alert!\nRs.190.00 credited to TEST Bank A/c XX1111 on 30-11-26 from VPA *1234@testaxis (UPI 600000000006)",
            19000, false, "1111", "*1234@testaxis", "600000000006", "2026-11-30",
        )
        check(
            "Credit Alert!\nRs.4100.00 credited to TEST Bank A/c XX1111 on 23-05-26 from VPA asha.roy99-2@testaxis (UPI 600000000007)",
            410000, false, "1111", "asha.roy99-2@testaxis", "600000000007", "2026-05-23",
        )
        check(
            "Your A/C XXXXX773333 is credited with INR 313.00 on 02/07/26 02:22. Your new balance is INR 326.00. Team TEST Bank",
            31300, false, "3333", date = "2026-07-02",
        )
        check(
            "Dear Customer, Payment of Rs. 3,500.00 credited to your Acc No. XXXXX555555 on 02/12/26-TEST",
            350000, false, "5555", date = "2026-12-02",
        )
        check(
            "Monthly interest of INR.9.00 earned on your Savings A/c XX3333 has been credited to your A/C on 30-11-2026. New bal: INR.9.88. TEST Bank",
            900, false, "3333", date = "2026-11-30",
        )
    }

    @Test
    fun cardBillPayments() {
        check(
            "DEAR TESTBANK CARDMEMBER, PAYMENT OF Rs. 700.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 6666 ON 10-7-2026.YOUR AVAILABLE LIMIT IS RS. -400.00",
            70000, false, "6666", date = "2026-07-10",
        )
        check(
            "TEST Bank Cardmember, Payment of Rs 600 was credited to your card ending 6666 on 23/SEP/2026.",
            60000, false, "6666", date = "2026-09-23",
        )
        check(
            "TEST Bank Cardmember, Online Payment of Rs.2190 vide Ref# 075ABCDEFGH3X9H was credited to your card ending 6666 On 16/MAR/2026_value Date 16/MAR/2026",
            219000, false, "6666", refNo = "075ABCDEFGH3X9H", date = "2026-03-16",
        )
    }

    @Test
    fun merchantRefund() = check(
        "Dear user, Refund of Rs 179.00 has been processed for your Shopname order ABCDEFGHI12345. Refund Ref. num. 600000000008. You can check details on Refunds page in the app.",
        17900, false, null, refNo = "600000000008", isRefund = true,
    )

    @Test
    fun alertsThatMovedNoMoney() {
        dropped(SmsDrop.FAILED, "Payment of Rs. 179.00 for shopname order ABCDEFGHI12345 failed. If any amount was deducted, it will be refunded in 5-7 days.")
        dropped(SmsDrop.FAILED, "UPI AutoPay execution of Rs. 59 towards MUSICAPP on 21-Nov-26 has failed - testpay")
        dropped(SmsDrop.NOT_YET, "Your testpay savings a/c XX2222 will be debited by Rs. 59 on 6 Nov '26 for UPI AutoPay towards MUSICAPP.")
        dropped(SmsDrop.NOT_YET, "Alert:\nINR.21.60 will be debited on 29/09/2026 from TEST Bank Card 6666 for Example Commerce")
        dropped(SmsDrop.NOT_YET, "Card Overlimit Alert!\nPay your TEST Bank Credit Card 6666 due of Rs 1290.11 to avoid negative impact.:https://example.com/x Ignore if paid")
        dropped(SmsDrop.NOT_YET, "TEST Bank Credit Card xx6666 Service Update:\n\nBill of Rs. 12000 as on 16-Nov-26 is eligible for conversion to EMI of Rs. 999 p.m.\n\nView details: https://example.com/y\n\nIgnore if paid. *T&C apply.")
        dropped(SmsDrop.NOT_A_TRANSACTION, "Amount Due\nRs.5100 on TEST Bank Credit Card 6666. Pay instantly by 04/JUL/2026 via App > Bill Pay > Credit Card: https://example.com/z")
        dropped(SmsDrop.NOT_A_TRANSACTION, "Alert! TEST Bank A/c XXXX1111 Avg. bal. maintained as on 25-JUN-26: Rs 1100.00 Avoid non-maintenance charges by maintaining Avg. bal. of Rs 2500 in JUL-2026")
        dropped(SmsDrop.NOT_A_TRANSACTION, "UPI AutoPay Mandate is successfully Revoked towards Shopname for INR 2,100.00, UMN abc123@testaxis TEST Bank")
        dropped(SmsDrop.NOT_A_TRANSACTION, "UPI AutoPay aspresented mandate is created towards Shopname from 14/10/2026 to 31/12/2040 for 2,100.00, UMN abc123@testaxis. TEST Bank")
    }

    @Test
    fun prepaidWallet() {
        dropped(SmsDrop.WALLET, "Rs.15.00 debited from your RWallet Account on Nov 29 2026  5:39PM . Available Balance Rs.30.00. Railway")
        dropped(SmsDrop.WALLET, "Rs.60.00 credited to your RWallet Account on Nov 23 2026  2:00PM .Now the Available Balance is Rs.65.00. Railway")
    }

    @Test
    fun otherBanksWording() {
        check("A/c X7777 DEBIT:Rs.1100.00 UPI/TEST/600000000009/Shop Ltd/Ro Bal:Rs.2.00", 110000, true, "7777", refNo = null)
        check("Dear Customer, transaction number 600000000010 for Rs.148.80 by TEST Debit Card X4444 done at 10000000 on 06Jan26 at 15:59:36.", 14880, true, "4444", date = "2026-01-06")
        check("Dear Customer, transaction of INR 139.00 done on TEST Bank Account XX048 on 06-May-26.", 13900, true, "048", date = "2026-05-06")
        check("Rs. 8000.000 credited to your A/c 3XXXXX8888 on 12/07/2026 through NEFT", 800000, false, "8888", date = "2026-07-12")
        check("Rs.167 transferred from A/c ...2222 to:CHARGES. Total Bal:Rs.1000.00CR.", 16700, true, "2222", "CHARGES")
        check("Your A/C XXXXX997777 has credit for CHQ of Rs 1,104.00 on 30/04/26. Avl Bal Rs 3,000.00.-TEST", 110400, false, "7777", date = "2026-04-30")
        check("NEFT Inward to A/c No:XX3333,INR:1,454.46,Rem:SOMECO,Avl Bal INR 2,000.00 -TEST", 145446, false, "3333")
        check("Ac XXXXXXXX00005555 Credited with Rs.74.68,01-02-2026 thru NEFT. Aval Bal 100.00 CR", 7468, false, "5555", date = "2026-02-01")
        check("Paid Rs.90.00 via a/c 91XX6666 to Add Money to Wallet on 26-04-2026.", 9000, true, "6666", "Add Money", date = "2026-04-26")
        check("Rs.900.00 Debited to SB-xxx4444 AcBal:300.00 CLRBal: 300.00 [0000000000 ] TOWN on 25-01-2026 15:25:25.TEST.", 90000, true, "4444", date = "2026-01-25")
        check("Savings No XXXXXXXX83 debited with INR 100.00 towards ATM WDL on 29-01-2026", 10000, true, null, date = "2026-01-29")
        check("Dear UPI User, ur A/cX1212 credited by Rs34 on 05Jan26", 3400, false, "1212", date = "2026-01-05")
    }

    @Test
    fun appsAndShopsAreNotTheBank() {
        dropped(SmsDrop.WALLET, "Paid Rs.115 to A PERSON from Paytm Balance. Updated Balance: Paytm Wallet- Rs 200.")
        dropped(SmsDrop.WALLET, "Rs.900 credited to your account 9000000000. Time to shop on ShopApp!")
        dropped(SmsDrop.NOT_A_TRANSACTION, "You have deposited Rs 136.0 to FoodApp using TEST UPI at 04/26/2026 17:47.")
        dropped(SmsDrop.NOT_A_TRANSACTION, "Congrats, you have successfully withdrawn your GameApp winnings of Rs.101. Transaction ID: AB2026012800000000.")
        dropped(SmsDrop.NOT_A_TRANSACTION, "Dear 100000000000, your passbook balance against ABCDE100000000 is Rs. 9,000/-. Contribution of Rs. 1,000/- has been received.")
    }
}
