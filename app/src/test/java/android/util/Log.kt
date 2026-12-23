package android.util

// Shadows the android.jar stub, which throws from every call and would hide the failure paths.
object Log {
    @JvmStatic fun i(tag: String?, msg: String): Int = 0
    @JvmStatic fun w(tag: String?, msg: String, t: Throwable?): Int = 0
    @JvmStatic fun e(tag: String?, msg: String, t: Throwable?): Int = 0
}
