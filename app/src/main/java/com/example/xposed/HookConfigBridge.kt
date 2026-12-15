package com.example.xposed

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.dsp.DspParameters
import com.example.ipc.AetherVoxContract
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Lock-free parameter bridge running inside the hooked target app process.
 */
object HookConfigBridge {
    @Volatile
    var currentParams: DspParameters = DspParameters()
        private set

    @Volatile
    var targetPackages: Set<String> = setOf(AetherVoxContract.DEFAULT_TARGET_PACKAGE)
        private set

    private val initialized = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "AetherVox-IPC").apply { isDaemon = true }
    }

    private var appContext: Context? = null
    private var hookedPackageName: String = ""
    private val processedFrames = AtomicLong(0L)
    @Volatile
    private var lastReportedSampleRate = 48000

    private val xPrefs: XSharedPreferences? by lazy {
        runCatching {
            XSharedPreferences(AetherVoxContract.MODULE_PACKAGE, AetherVoxContract.PREFS_NAME).apply {
                makeWorldReadable()
                reload()
            }
        }.getOrNull()
    }

    fun isPackageTargeted(packageName: String): Boolean {
        return packageName in targetPackages
    }

    fun notifyAudioFrameProcessed(sampleCount: Int, sampleRate: Int) {
        processedFrames.addAndGet(sampleCount.toLong())
        lastReportedSampleRate = sampleRate
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun attachContext(context: Context, packageName: String) {
        hookedPackageName = packageName
        if (!initialized.compareAndSet(false, true)) return

        val appCtx = context.applicationContext ?: context
        appContext = appCtx

        executor.execute { refreshFromProviderOrPrefs() }

        runCatching {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    executor.execute { refreshFromProviderOrPrefs() }
                }
            }
            appCtx.contentResolver.registerContentObserver(
                AetherVoxContract.CONFIG_URI,
                true,
                observer
            )
        }

        runCatching {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action == AetherVoxContract.ACTION_CONFIG_UPDATED) {
                        applyIntentExtras(intent)
                    }
                }
            }
            val filter = IntentFilter(AetherVoxContract.ACTION_CONFIG_UPDATED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                appCtx.registerReceiver(receiver, filter)
            }
        }

        executor.scheduleWithFixedDelay({
            refreshFromProviderOrPrefs()
            pushTelemetryHeartbeat()
        }, 1200L, 1200L, TimeUnit.MILLISECONDS)
    }

    private fun applyIntentExtras(intent: Intent) {
        val enabled = intent.getBooleanExtra(AetherVoxContract.COL_ENABLED, currentParams.enabled)
        val pitch = intent.getFloatExtra(AetherVoxContract.COL_PITCH_RATIO, currentParams.pitchRatio)
        val hpf = intent.getFloatExtra(AetherVoxContract.COL_HIGH_PASS_HZ, currentParams.highPassCutoffHz)
        val peak = intent.getFloatExtra(AetherVoxContract.COL_PEAKING_DB, currentParams.peakingGainDb)
        val chestCut = intent.getFloatExtra(AetherVoxContract.COL_CHEST_CUT_DB, currentParams.chestCutDb)
        val airBoost = intent.getFloatExtra(AetherVoxContract.COL_AIR_BOOST_DB, currentParams.airBoostDb)
        val gain = intent.getFloatExtra(AetherVoxContract.COL_MIC_GAIN, currentParams.micGain)
        val bypass = intent.getBooleanExtra(AetherVoxContract.COL_BYPASS, currentParams.bypass)
        val pkgs = intent.getStringExtra(AetherVoxContract.COL_TARGET_PACKAGES)

        currentParams = DspParameters(
            enabled = enabled,
            pitchRatio = pitch,
            highPassCutoffHz = hpf,
            peakingGainDb = peak,
            chestCutDb = chestCut,
            airBoostDb = airBoost,
            micGain = gain,
            bypass = bypass
        ).normalized()

        if (!pkgs.isNullOrBlank()) {
            targetPackages = pkgs.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }
    }

    private fun refreshFromProviderOrPrefs() {
        val ctx = appContext
        if (ctx != null) {
            val queried = runCatching {
                ctx.contentResolver.query(AetherVoxContract.CONFIG_URI, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val enabled = c.getInt(c.getColumnIndexOrThrow(AetherVoxContract.COL_ENABLED)) == 1
                        val pitch = c.getFloat(c.getColumnIndexOrThrow(AetherVoxContract.COL_PITCH_RATIO))
                        val hpf = c.getFloat(c.getColumnIndexOrThrow(AetherVoxContract.COL_HIGH_PASS_HZ))
                        val peak = c.getFloat(c.getColumnIndexOrThrow(AetherVoxContract.COL_PEAKING_DB))
                        val chestCutIdx = c.getColumnIndex(AetherVoxContract.COL_CHEST_CUT_DB)
                        val airBoostIdx = c.getColumnIndex(AetherVoxContract.COL_AIR_BOOST_DB)
                        val chestCut = if (chestCutIdx >= 0) c.getFloat(chestCutIdx) else -3.5f
                        val airBoost = if (airBoostIdx >= 0) c.getFloat(airBoostIdx) else 2.5f
                        val gain = c.getFloat(c.getColumnIndexOrThrow(AetherVoxContract.COL_MIC_GAIN))
                        val bypass = c.getInt(c.getColumnIndexOrThrow(AetherVoxContract.COL_BYPASS)) == 1
                        val pkgs = c.getString(c.getColumnIndexOrThrow(AetherVoxContract.COL_TARGET_PACKAGES))

                        currentParams = DspParameters(
                            enabled = enabled,
                            pitchRatio = pitch,
                            highPassCutoffHz = hpf,
                            peakingGainDb = peak,
                            chestCutDb = chestCut,
                            airBoostDb = airBoost,
                            micGain = gain,
                            bypass = bypass
                        ).normalized()

                        if (!pkgs.isNullOrBlank()) {
                            targetPackages = pkgs.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                        }
                        true
                    } else {
                        false
                    }
                } ?: false
            }.getOrDefault(false)

            if (queried) return
        }

        runCatching {
            val prefs = xPrefs ?: return
            prefs.reload()
            val enabled = prefs.getBoolean(AetherVoxContract.COL_ENABLED, true)
            val pitch = prefs.getFloat(AetherVoxContract.COL_PITCH_RATIO, 1.52f)
            val hpf = prefs.getFloat(AetherVoxContract.COL_HIGH_PASS_HZ, 290f)
            val peak = prefs.getFloat(AetherVoxContract.COL_PEAKING_DB, 6.0f)
            val chestCut = prefs.getFloat(AetherVoxContract.COL_CHEST_CUT_DB, -3.5f)
            val airBoost = prefs.getFloat(AetherVoxContract.COL_AIR_BOOST_DB, 2.5f)
            val gain = prefs.getFloat(AetherVoxContract.COL_MIC_GAIN, 1.20f)
            val bypass = prefs.getBoolean(AetherVoxContract.COL_BYPASS, false)
            val pkgs = prefs.getString(AetherVoxContract.COL_TARGET_PACKAGES, AetherVoxContract.DEFAULT_TARGET_PACKAGE)

            currentParams = DspParameters(
                enabled = enabled,
                pitchRatio = pitch,
                highPassCutoffHz = hpf,
                peakingGainDb = peak,
                chestCutDb = chestCut,
                airBoostDb = airBoost,
                micGain = gain,
                bypass = bypass
            ).normalized()

            if (!pkgs.isNullOrBlank()) {
                targetPackages = pkgs.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            }
        }.onFailure {
            XposedBridge.log("AetherVox: XSharedPreferences fallback failed: ${it.message}")
        }
    }

    private fun pushTelemetryHeartbeat() {
        val frames = processedFrames.get()
        if (frames <= 0L) return
        val ctx = appContext ?: return
        runCatching {
            val values = ContentValues().apply {
                put(AetherVoxContract.KEY_HOOK_ACTIVE_PKG, hookedPackageName)
                put(AetherVoxContract.KEY_HOOK_SAMPLE_RATE, lastReportedSampleRate)
                put(AetherVoxContract.KEY_HOOK_FRAMES, frames)
            }
            ctx.contentResolver.insert(AetherVoxContract.TELEMETRY_URI, values)
        }
    }
}
