package io.github.matthuska.tiptoiloader.pen

import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.DocumentsContract

/** How far along the pen is towards being usable. See docs/findings.md, "Connect screen". */
sealed interface PenState {
    /** No USB storage device at all: the pen is off, or the cable/OTG isn't working. */
    data object NoDevice : PenState

    /** A USB storage device is attached, but Android hasn't mounted it (yet). */
    data object NotMounted : PenState

    /** Mounted, but the user hasn't given this app access to it yet. */
    data class NoAccess(val volume: StorageVolume) : PenState

    data class Ready(val treeUri: Uri, val label: String) : PenState
}

/**
 * Works out the [PenState]. Cheap enough to call every second or so.
 *
 * Android-specific background: USB drives are only reachable through the Storage Access
 * Framework (SAF). The user picks the drive once in the system folder picker; we keep that
 * permission ("persisted URI permission") so they don't have to pick it again.
 */
class PenConnection(private val context: Context) {
    private val usbManager = context.getSystemService(UsbManager::class.java)
    private val storageManager = context.getSystemService(StorageManager::class.java)

    fun state(): PenState {
        val volume = mountedUsbVolume()
        if (volume == null) {
            return if (hasUsbStorageDevice()) PenState.NotMounted else PenState.NoDevice
        }
        val grant = grantFor(volume) ?: return PenState.NoAccess(volume)
        return PenState.Ready(grant, volume.getDescription(context) ?: "tiptoi")
    }

    /** Opens the system folder picker at the top of [volume]. Only that folder needs to be confirmed. */
    fun pickerIntent(volume: StorageVolume): Intent = volume.createOpenDocumentTreeIntent()

    /**
     * Keeps access to the folder the user picked. Returns false if they picked something other
     * than the top of a USB drive.
     */
    fun acceptPickedTree(uri: Uri): Boolean {
        if (uri.authority != EXTERNAL_STORAGE_AUTHORITY) return false
        val docId = DocumentsContract.getTreeDocumentId(uri)
        // A drive's top folder has the document ID "<uuid>:"; anything after the colon is a subfolder.
        if (!docId.endsWith(":") || docId == "primary:") return false
        // Drop grants for other drives so the list stays short (Android limits how many an app may keep).
        for (old in context.contentResolver.persistedUriPermissions) {
            if (old.uri != uri) {
                context.contentResolver.releasePersistableUriPermission(old.uri, READ_WRITE)
            }
        }
        context.contentResolver.takePersistableUriPermission(uri, READ_WRITE)
        return true
    }

    private fun mountedUsbVolume(): StorageVolume? =
        storageManager.storageVolumes.firstOrNull {
            it.isRemovable && !it.isPrimary && it.uuid != null && it.state == Environment.MEDIA_MOUNTED
        }

    private fun hasUsbStorageDevice(): Boolean =
        usbManager.deviceList.values.any { device ->
            (0 until device.interfaceCount).any {
                device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE
            }
        }

    private fun grantFor(volume: StorageVolume): Uri? =
        context.contentResolver.persistedUriPermissions.firstOrNull {
            it.isReadPermission && it.isWritePermission &&
                it.uri.authority == EXTERNAL_STORAGE_AUTHORITY &&
                DocumentsContract.getTreeDocumentId(it.uri) == "${volume.uuid}:"
        }?.uri

    companion object {
        const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        private const val READ_WRITE =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
