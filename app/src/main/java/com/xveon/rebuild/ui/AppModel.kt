package com.xveon.rebuild.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xveon.rebuild.data.Backup
import com.xveon.rebuild.data.Profile
import com.xveon.rebuild.data.Store
import com.xveon.rebuild.data.XveonFormat
import com.xveon.rebuild.vpn.Engine

class AppModel(ctx: Context) {
    val store = Store(ctx)
    var profiles by mutableStateOf(store.profiles()); private set
    var theme by mutableStateOf(parseTheme(store.theme)); private set
    var selectedId by mutableStateOf(store.selectedId); private set
    /** Naik setiap kali setelan berubah supaya UI ikut diperbarui. */
    var rev by mutableStateOf(0); private set
    var message by mutableStateOf<String?>(null)
    var pendingRestore by mutableStateOf<ByteArray?>(null)

    private fun parseTheme(s: String) = AppTheme.values().firstOrNull { it.name == s } ?: AppTheme.SYSTEM

    fun <T> s(f: (Store) -> T): T { rev.hashCode(); return f(store) }
    fun edit(f: Store.() -> Unit) { store.f(); rev++ }

    fun upsert(p: Profile) {
        profiles = if (profiles.any { it.id == p.id }) profiles.map { if (it.id == p.id) p else it } else profiles + p
        store.saveProfiles(profiles)
        if (selectedId.isEmpty() || profiles.none { it.id == selectedId }) select(p.id)
    }

    fun delete(id: String) {
        profiles = profiles.filter { it.id != id }
        store.saveProfiles(profiles)
        if (selectedId == id) select(profiles.firstOrNull()?.id.orEmpty())
    }

    fun select(id: String) { selectedId = id; store.selectedId = id }
    fun changeTheme(t: AppTheme) { theme = t; store.theme = t.name; rev++ }
    fun selected(): Profile? = profiles.firstOrNull { it.id == selectedId }

    fun importText(text: String) {
        val list = runCatching { XveonFormat.parse(text) }.getOrElse {
            message = "Format tidak dikenali: ${it.message}"; return
        }
        if (list.isEmpty()) { message = "Tidak ada profil yang ditemukan"; return }
        list.forEach { upsert(it) }
        message = "${list.size} profil diimpor"
    }

    fun exportAll(): String = XveonFormat.export(profiles)

    fun resetTraffic() {
        store.resetTraffic()
        Engine.traffic.value = 0L to 0L
        rev++
    }

    fun resetSettings() {
        store.resetSettings()
        reloadAll()
        message = "Pengaturan dikembalikan ke bawaan"
    }

    // ---- cadangan ----
    fun backup(password: String): ByteArray = Backup.create(profiles, store.exportSettings(), password)

    fun beginRestore(bytes: ByteArray) {
        if (Backup.isEncrypted(bytes)) pendingRestore = bytes else finishRestore(bytes, "")
    }

    fun finishRestore(bytes: ByteArray, password: String) {
        pendingRestore = null
        runCatching {
            val o = Backup.open(bytes, password)
            val arr = o.getJSONArray("profiles")
            val list = (0 until arr.length()).map { Profile.fromJson(arr.getJSONObject(it)) }
            store.saveProfiles(list)
            o.optJSONObject("settings")?.let { store.importSettings(it) }
            if (list.none { it.id == store.selectedId }) store.selectedId = list.firstOrNull()?.id.orEmpty()
            reloadAll()
            message = "Cadangan dipulihkan (${list.size} profil)"
        }.onFailure { message = "Gagal memulihkan: password salah atau file rusak" }
    }

    private fun reloadAll() {
        profiles = store.profiles()
        theme = parseTheme(store.theme)
        selectedId = store.selectedId
        rev++
    }
}
