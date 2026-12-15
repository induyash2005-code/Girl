package com.example.ipc

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle

/**
 * Exported ContentProvider bridging Aether Vox DSP parameters & target scope to
 * LSPatch/Xposed-injected target apps (e.g., com.weplay.world) on non-rooted devices.
 */
class VoiceConfigProvider : ContentProvider() {

    private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(AetherVoxContract.PROVIDER_AUTHORITY, "config", CODE_CONFIG)
        addURI(AetherVoxContract.PROVIDER_AUTHORITY, "telemetry", CODE_TELEMETRY)
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        if (uriMatcher.match(uri) != CODE_CONFIG) return null

        val repo = VoiceConfigRepository.getInstance(ctx)
        val state = repo.state.value
        val params = state.params

        val cursor = MatrixCursor(
            arrayOf(
                AetherVoxContract.COL_ENABLED,
                AetherVoxContract.COL_PITCH_RATIO,
                AetherVoxContract.COL_HIGH_PASS_HZ,
                AetherVoxContract.COL_PEAKING_DB,
                AetherVoxContract.COL_CHEST_CUT_DB,
                AetherVoxContract.COL_AIR_BOOST_DB,
                AetherVoxContract.COL_MIC_GAIN,
                AetherVoxContract.COL_BYPASS,
                AetherVoxContract.COL_TARGET_PACKAGES
            )
        )
        cursor.addRow(
            arrayOf<Any>(
                if (params.enabled) 1 else 0,
                params.pitchRatio,
                params.highPassCutoffHz,
                params.peakingGainDb,
                params.chestCutDb,
                params.airBoostDb,
                params.micGain,
                if (params.bypass) 1 else 0,
                state.targetPackages.joinToString(",")
            )
        )
        cursor.setNotificationUri(ctx.contentResolver, uri)
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val ctx = context ?: return null
        if (uriMatcher.match(uri) == CODE_TELEMETRY && values != null) {
            val pkg = values.getAsString(AetherVoxContract.KEY_HOOK_ACTIVE_PKG) ?: return null
            val sr = values.getAsInteger(AetherVoxContract.KEY_HOOK_SAMPLE_RATE) ?: 48000
            val frames = values.getAsLong(AetherVoxContract.KEY_HOOK_FRAMES) ?: 0L
            VoiceConfigRepository.getInstance(ctx).recordRemoteHookTelemetry(pkg, sr, frames)
            return AetherVoxContract.TELEMETRY_URI
        }
        return null
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        if (method == METHOD_REPORT_TELEMETRY && extras != null) {
            val pkg = extras.getString(AetherVoxContract.KEY_HOOK_ACTIVE_PKG) ?: return null
            val sr = extras.getInt(AetherVoxContract.KEY_HOOK_SAMPLE_RATE, 48000)
            val frames = extras.getLong(AetherVoxContract.KEY_HOOK_FRAMES, 0L)
            VoiceConfigRepository.getInstance(ctx).recordRemoteHookTelemetry(pkg, sr, frames)
            return Bundle().apply { putBoolean("ok", true) }
        }
        return super.call(method, arg, extras)
    }

    override fun getType(uri: Uri): String? = when (uriMatcher.match(uri)) {
        CODE_CONFIG -> "vnd.android.cursor.item/vnd.${AetherVoxContract.PROVIDER_AUTHORITY}.config"
        CODE_TELEMETRY -> "vnd.android.cursor.item/vnd.${AetherVoxContract.PROVIDER_AUTHORITY}.telemetry"
        else -> null
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        private const val CODE_CONFIG = 1
        private const val CODE_TELEMETRY = 2
        const val METHOD_REPORT_TELEMETRY = "report_hook_telemetry"
    }
}
