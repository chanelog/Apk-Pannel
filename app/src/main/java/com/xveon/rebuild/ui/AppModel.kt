package com.xveon.rebuild.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xveon.rebuild.data.Profile
import com.xveon.rebuild.data.Store
import com.xveon.rebuild.data.XveonFormat

class AppModel(ctx: Context) {
    private val store = Store(ctx)
    var profiles by mutableStateOf(store.profiles()); private set
    var theme by mutableStateOf(runCatching { AppTheme.valueOf(store.theme) }.getOrDefault(AppTheme.DARK)); private set
    var selectedId by mutableStateOf(store.selectedId); private set
    var dns1 by mutableStateOf(store.dns1); private set
    var dns2 by mutableStateOf(store.dns2); private set
    var message by mutableStateOf<String?>(null)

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
    fun changeTheme(t: AppTheme) { theme = t; store.theme = t.name }
    fun setDns(a: String, b: String) { dns1 = a; dns2 = b; store.dns1 = a; store.dns2 = b }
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
}
