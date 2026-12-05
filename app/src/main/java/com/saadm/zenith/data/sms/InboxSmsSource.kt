package com.saadm.zenith.data.sms

import android.content.Context
import android.provider.Telephony
import com.saadm.zenith.domain.sms.RawSms
import com.saadm.zenith.domain.sms.SmsSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class InboxSmsSource @Inject constructor(
    @ApplicationContext private val context: Context
) : SmsSource {

    override suspend fun read(from: Long, until: Long): List<RawSms> = withContext(Dispatchers.IO) {
        val columns = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            columns,
            "${Telephony.Sms.DATE} >= ? AND ${Telephony.Sms.DATE} < ?",
            arrayOf(from.toString(), until.toString()),
            "${Telephony.Sms.DATE} ASC"
        ) ?: error("The inbox could not be read")
        cursor.use {
            buildList {
                while (it.moveToNext()) {
                    add(RawSms(it.getString(0).orEmpty(), it.getString(1).orEmpty(), it.getLong(2)))
                }
            }
        }
    }
}
