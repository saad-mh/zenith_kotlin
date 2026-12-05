package com.saadm.zenith.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.saadm.zenith.data.entity.PayeeBalancesViewSql

/** Migrations added after version 6. Earlier ones stay in AppDatabase, where they were written. */
object Migrations {

    /**
     * Payee balances now net settlements against dues. The view changes shape, and nothing
     * in the table data does: settlements are new rows of existing (text) types.
     */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP VIEW IF EXISTS payee_balances")
            // Room compares the stored SQL exactly with its own, which has no leading or trailing space.
            db.execSQL("CREATE VIEW `payee_balances` AS ${PayeeBalancesViewSql.SELECT.trim()}")
        }
    }

    /** Accounts get an opening balance. Existing accounts start at zero, which is what they had before. */
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE accounts ADD COLUMN openingBalance INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** SMS import gets its two tables. Nothing existing changes. */
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `sms_records` (`textHash` TEXT NOT NULL, `receivedAt` INTEGER, " +
                    "`sender` TEXT, `refNo` TEXT, `amount` INTEGER, `isDebit` INTEGER, `txnId` INTEGER, " +
                    "`status` TEXT NOT NULL, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_records_textHash` ON `sms_records` (`textHash`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `sms_rules` (`key` TEXT NOT NULL, `name` TEXT, `payeeId` INTEGER, " +
                    "`categoryId` INTEGER, `accountId` INTEGER, PRIMARY KEY(`key`))"
            )
        }
    }
}
