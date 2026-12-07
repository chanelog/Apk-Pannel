package com.xveon.rebuild.vpn

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.xveon.rebuild.MainActivity
import com.xveon.rebuild.data.Store

class XveonTileService : TileService() {
    override fun onStartListening() { update() }

    private fun update() {
        val t = qsTile ?: return
        val st = Engine.state.value.status
        t.state = if (st == Status.CONNECTED) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "Xveon"
        t.updateTile()
    }

    private fun openApp() {
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(i)
        }
    }

    override fun onClick() {
        val st = Engine.state.value.status
        if (st == Status.CONNECTED || st == Status.CONNECTING) {
            startService(Intent(this, XveonVpnService::class.java).setAction(XveonVpnService.ACTION_STOP))
            return
        }
        val id = Store(this).selectedId
        if (id.isEmpty() || VpnService.prepare(this) != null) { openApp(); return }
        ContextCompat.startForegroundService(
            this, Intent(this, XveonVpnService::class.java)
                .setAction(XveonVpnService.ACTION_START).putExtra(XveonVpnService.EXTRA_ID, id)
        )
    }
}
