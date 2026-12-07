package com.xveon.rebuild.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Status { IDLE, CONNECTING, CONNECTED, ERROR }

data class VpnUi(val status: Status = Status.IDLE, val message: String = "", val since: Long = 0L)

/** Status dan log bersama antara service dan UI (satu proses). */
object Engine {
    val state = MutableStateFlow(VpnUi())
    val logs = MutableStateFlow<List<String>>(emptyList())
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun log(m: String) {
        logs.value = (logs.value + "${fmt.format(Date())}  $m").takeLast(500)
    }

    fun clearLogs() { logs.value = emptyList() }
}
