package com.example.ipc

import android.net.Uri

object AetherVoxContract {
    const val MODULE_PACKAGE = "com.aistudio.aethervox.kqmxzp"
    const val PROVIDER_AUTHORITY = "com.aistudio.aethervox.kqmxzp.provider"
    const val PREFS_NAME = "aether_vox_prefs"

    val CONFIG_URI: Uri = Uri.parse("content://$PROVIDER_AUTHORITY/config")
    val TELEMETRY_URI: Uri = Uri.parse("content://$PROVIDER_AUTHORITY/telemetry")

    const val ACTION_CONFIG_UPDATED = "com.aistudio.aethervox.kqmxzp.ACTION_CONFIG_UPDATED"

    // SharedPreferences & Cursor columns
    const val COL_ENABLED = "enabled"
    const val COL_PITCH_RATIO = "pitch_ratio"
    const val COL_HIGH_PASS_HZ = "high_pass_hz"
    const val COL_PEAKING_DB = "peaking_db"
    const val COL_MIC_GAIN = "mic_gain"
    const val COL_BYPASS = "bypass"
    const val COL_PRESET_ID = "preset_id"
    const val COL_TARGET_PACKAGES = "target_packages"

    // Telemetry keys
    const val KEY_HOOK_ACTIVE_PKG = "hook_active_pkg"
    const val KEY_HOOK_SAMPLE_RATE = "hook_sample_rate"
    const val KEY_HOOK_FRAMES = "hook_frames"
    const val KEY_HOOK_LAST_SEEN_MS = "hook_last_seen_ms"

    const val DEFAULT_TARGET_PACKAGE = "com.weplay.world"
}
