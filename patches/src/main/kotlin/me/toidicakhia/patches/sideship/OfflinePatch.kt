package me.toidicakhia.patches.sideship

import app.morphe.patcher.patch.*

import me.toidicakhia.patches.shared.Constants.SIDESHIP_COMPATIBILITY
import me.toidicakhia.patches.util.removePermissions

private const val ANDROID_MANIFEST = "AndroidManifest.xml"
private const val INTERNET_PERMISSION = "android.permission.INTERNET"

@Suppress("unused")
val sideShipOfflinePatch = patch(
    name = "Offline mode",
    description = "Removes the INTERNET permission so Android denies all network sockets, including " +
        "loopback and LAN sockets. Cloud uploads/downloads, online accounts, app downloads, QR transfer " +
        "reception and Wi-Fi sharing cannot work while this patch is enabled. Local APK inspection and " +
        "installation remain available.",
    default = true,
) {
    compatibleWith(SIDESHIP_COMPATIBILITY)
    dependsOn(sideShipBypassSignatureCheckPatch)

    execute {
        document(ANDROID_MANIFEST).use { document ->
            document.removePermissions(setOf(INTERNET_PERMISSION))
        }
    }
}
