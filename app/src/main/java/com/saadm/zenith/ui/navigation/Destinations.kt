package com.saadm.zenith.ui.navigation

// Shared by the payee details route and the NavHost. The string matches the one used before,
// so back stacks saved by earlier builds still resolve.
const val PAYEE_ID_ARG = "payeeId"

const val SETTINGS_PAGE_ARG = "page"

// Optional on the add route: set to edit that transaction.
const val TXN_ID_ARG = "txnId"

// Optional on the transactions route: which month to open on, counted back from the current one.
const val MONTHS_BACK_ARG = "monthsBack"

// With it, the add route copies that transaction into a new one instead.
const val REPEAT_ARG = "repeat"

// With it, the add route starts from the bank message that is waiting to be added.
const val SMS_ARG = "sms"

/**
 * Every navigable screen. Call sites use these objects rather than literal strings.
 * The route strings are the ones already in use, so saved back stacks keep working.
 */
sealed class Destination(val route: String) {
    /** The page holding the three tabs; the bottom of the stack. */
    data object Tabs : Destination("tabs")
    data object Overview : Destination("home")
    data object Insights : Destination("insights")
    data object Settings : Destination("settings")
    data object Budgets : Destination("budgets")
    data object Transactions : Destination("transactions?$MONTHS_BACK_ARG={$MONTHS_BACK_ARG}")
    data object Payees : Destination("people")
    data object Categories : Destination("categories")
    data object SmsImport : Destination("sms_import")
    data object AddTransaction : Destination("add?$TXN_ID_ARG={$TXN_ID_ARG}&$REPEAT_ARG={$REPEAT_ARG}&$SMS_ARG={$SMS_ARG}")
    data object PayeeDetails : Destination("payee_details/{$PAYEE_ID_ARG}")
    data object SettingsDetail : Destination("settings_page/{$SETTINGS_PAGE_ARG}")

    companion object {
        /** Top-level tabs, in pill order. */
        // Lazy: built eagerly, it captures a null for whichever object triggered this class's initialisation.
        val topLevelTabs: List<Destination> by lazy { listOf(Overview, Insights, Settings) }

        const val ADD_ROUTE = "add"

        const val SMS_ROUTE = "add?$SMS_ARG=true"

        fun editRoute(txnId: Long): String = "add?$TXN_ID_ARG=$txnId"

        fun repeatRoute(txnId: Long): String = "${editRoute(txnId)}&$REPEAT_ARG=true"

        fun transactionsRoute(monthsBack: Int): String = "transactions?$MONTHS_BACK_ARG=$monthsBack"

        fun settingsRoute(page: String): String = "settings_page/$page"

        fun payeeDetailsRoute(payeeId: Long): String = "payee_details/$payeeId"
    }
}
