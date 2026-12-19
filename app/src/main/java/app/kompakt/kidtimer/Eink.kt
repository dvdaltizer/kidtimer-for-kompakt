package app.kompakt.kidtimer

import android.content.Context
import android.os.IBinder
import android.os.Parcel
import android.util.Log

/**
 * MuditaOS's E Ink modes (found by testing). Apps not in MuditaOS's own table get "fast dither": the
 * quick A2 waveform with dithering worked out on every update, which leaves fine lines grainy and smears as they
 * move. The kid screen asks for plain fast mode instead (A2, one bit, no dither: the watch face is pure black on
 * white) and lock it so a resume doesn't put dithering back; [release] gives the panel back to MuditaOS.
 *
 * Asked through Mudita's `kompakt-sdk` library, falling back to the `meink` service itself; off a Kompakt (emulator,
 * tests) neither exists and nothing happens.
 */
object Eink {
    private const val TAG = "KidTimerEink"
    /** `com.mudita.sdk.meink.RefreshMode.FAST` (AUTO 0, FAST 1, FAST_DITHER 2, TEXT 3, QUALITY 4): A2, one bit, no dither. */
    const val FAST = 1
    private const val DESCRIPTOR = "android.meink.IMeinkService"
    private const val TX_LOCK = 2
    private const val TX_UNLOCK = 3
    private const val TX_SET_MODE = 5

    fun mode(context: Context, mode: Int) {
        if (!viaSdk(context, "lockCustomDisplayMode") || !viaSdk(context, "setDisplayMode", mode)) {
            viaService(context, TX_LOCK)
            viaService(context, TX_SET_MODE, mode)
        }
    }

    fun release(context: Context) {
        if (!viaSdk(context, "disableCustomDisplayMode")) viaService(context, TX_UNLOCK)
        // MuditaOS sets an app's mode on resume; without one now, ask for the default it would have picked.
        viaSdk(context, "setDisplayModeFromPackage")
    }

    private var manager: Any? = null
    private var sdkMissing = false

    private fun viaSdk(context: Context, name: String, mode: Int? = null): Boolean {
        if (sdkMissing) return false
        return runCatching {
            val m = manager ?: run {
                val factory = Class.forName("com.mudita.sdk.KompaktSdkFactory")
                val sdk = factory.getMethod("create", Context::class.java).invoke(null, context)!!
                sdk.javaClass.getMethod("getMeinkManager").invoke(sdk)!!.also { manager = it }
            }
            if (mode == null) m.javaClass.getMethod(name, Context::class.java).invoke(m, context)
            else m.javaClass.getMethod(name, Context::class.java, Int::class.javaPrimitiveType).invoke(m, context, mode)
            true
        }.getOrElse {
            Log.i(TAG, "kompakt-sdk unavailable for $name: $it")
            if (it is ClassNotFoundException) sdkMissing = true
            false
        }
    }

    private fun viaService(context: Context, code: Int, mode: Int? = null) {
        runCatching {
            val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
                .invoke(null, "meink") as IBinder? ?: return
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(DESCRIPTOR)
                data.writeString(context.packageName)
                if (mode != null) data.writeInt(mode)
                binder.transact(code, data, reply, 0)
                reply.readException()
            } finally {
                data.recycle(); reply.recycle()
            }
        }.onFailure { Log.i(TAG, "meink service unavailable: $it") }
    }
}
