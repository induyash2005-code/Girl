package com.example.xposed

import android.app.Application
import android.media.AudioFormat
import android.media.AudioRecord
import com.example.dsp.FemaleVoiceDspProcessor
import com.example.ipc.AetherVoxContract
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.nio.ByteBuffer
import java.util.Collections
import java.util.WeakHashMap

/**
 * Xposed / LSPatch entry point declared in assets/xposed_init.
 *
 * Hooks android.media.AudioRecord constructors and all AudioRecord.read(...) overloads
 * (byte[], short[], float[], and ByteBuffer) inside target packages such as com.weplay.world.
 */
class AetherVoxHookEntry : IXposedHookLoadPackage {

    private class AudioRecordSession(
        val sampleRate: Int,
        val channelCount: Int,
        val encoding: Int
    ) {
        val dsp = FemaleVoiceDspProcessor(sampleRate = sampleRate, channelCount = channelCount)
    }

    private val sessions = Collections.synchronizedMap(WeakHashMap<AudioRecord, AudioRecordSession>())

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val pkg = lpparam.packageName ?: return
        if (pkg == AetherVoxContract.MODULE_PACKAGE || pkg == "android") return

        XposedBridge.log("AetherVox: Loaded inside package [$pkg]")

        // Attach IPC bridge as soon as Application context is ready
        XposedBridge.hookAllMethods(
            Application::class.java,
            "onCreate",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val app = param.thisObject as? Application ?: return
                    HookConfigBridge.attachContext(app, pkg)
                }
            }
        )

        // Track AudioRecord format on construction
        XposedBridge.hookAllConstructors(
            AudioRecord::class.java,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val record = param.thisObject as? AudioRecord ?: return
                    sessions[record] = createSession(record)
                }
            }
        )

        // Hook all overloaded AudioRecord.read(...) variants
        XposedBridge.hookAllMethods(
            AudioRecord::class.java,
            "read",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val firstArg = param.args.firstOrNull()
                    if (firstArg is ByteBuffer) {
                        param.setObjectExtra(EXTRA_BUFFER_START_POS, firstArg.position())
                    }
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!HookConfigBridge.isPackageTargeted(pkg)) return
                    val params = HookConfigBridge.currentParams
                    if (!params.enabled) return

                    val bytesOrSamplesRead = param.result as? Int ?: return
                    if (bytesOrSamplesRead <= 0) return

                    val record = param.thisObject as? AudioRecord ?: return
                    val session = sessions[record] ?: createSession(record).also { sessions[record] = it }

                    val args = param.args ?: return
                    if (args.size < 3) return

                    val offset = args[1] as? Int ?: 0

                    when (val buf = args[0]) {
                        is ShortArray -> {
                            session.dsp.processShorts(
                                buffer = buf,
                                offset = offset,
                                count = bytesOrSamplesRead,
                                params = params
                            )
                            HookConfigBridge.notifyAudioFrameProcessed(bytesOrSamplesRead, session.sampleRate)
                        }

                        is ByteArray -> {
                            if (session.encoding == AudioFormat.ENCODING_PCM_16BIT) {
                                session.dsp.processBytes16BitLe(
                                    buffer = buf,
                                    offset = offset,
                                    byteCount = bytesOrSamplesRead,
                                    params = params
                                )
                                HookConfigBridge.notifyAudioFrameProcessed(bytesOrSamplesRead / 2, session.sampleRate)
                            }
                        }

                        is FloatArray -> {
                            session.dsp.processFloats(
                                buffer = buf,
                                offset = offset,
                                count = bytesOrSamplesRead,
                                params = params
                            )
                            HookConfigBridge.notifyAudioFrameProcessed(bytesOrSamplesRead, session.sampleRate)
                        }

                        is ByteBuffer -> {
                            val startPos = (param.getObjectExtra(EXTRA_BUFFER_START_POS) as? Int) ?: 0
                            val isFloat = session.encoding == AudioFormat.ENCODING_PCM_FLOAT
                            session.dsp.processByteBuffer16Bit(
                                byteBuffer = buf,
                                startPos = startPos,
                                bytesWritten = bytesOrSamplesRead,
                                params = params,
                                isFloatEncoding = isFloat
                            )
                            val sampleDiv = if (isFloat) 4 else 2
                            HookConfigBridge.notifyAudioFrameProcessed(
                                bytesOrSamplesRead / sampleDiv,
                                session.sampleRate
                            )
                        }
                    }
                }
            }
        )
    }

    private fun createSession(record: AudioRecord): AudioRecordSession {
        val sr = runCatching { record.sampleRate }.getOrDefault(48000).let {
            if (it in 8000..192000) it else 48000
        }
        val ch = runCatching { record.channelCount }.getOrDefault(1).coerceIn(1, 2)
        val enc = runCatching { record.audioFormat }.getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
        return AudioRecordSession(sampleRate = sr, channelCount = ch, encoding = enc)
    }

    companion object {
        private const val EXTRA_BUFFER_START_POS = "aether_bb_start_pos"
    }
}
