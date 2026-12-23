package org.aykq.brief

import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.PackageManager
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler

class FakePrefs : SharedPreferences {
    private val values = HashMap<String, Any>()

    override fun getAll(): MutableMap<String, *> = values
    override fun getString(key: String, default: String?): String? = values[key] as String? ?: default
    override fun getStringSet(key: String, default: MutableSet<String>?): MutableSet<String>? = default
    override fun getInt(key: String, default: Int): Int = values[key] as Int? ?: default
    override fun getLong(key: String, default: Long): Long = values[key] as Long? ?: default
    override fun getFloat(key: String, default: Float): Float = values[key] as Float? ?: default
    override fun getBoolean(key: String, default: Boolean): Boolean = values[key] as Boolean? ?: default
    override fun contains(key: String): Boolean = key in values
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private fun put(key: String, value: Any?) = apply { if (value == null) values.remove(key) else values[key] = value }
        override fun putString(key: String, value: String?) = put(key, value)
        override fun putStringSet(key: String, value: MutableSet<String>?) = put(key, value)
        override fun putInt(key: String, value: Int) = put(key, value)
        override fun putLong(key: String, value: Long) = put(key, value)
        override fun putFloat(key: String, value: Float) = put(key, value)
        override fun putBoolean(key: String, value: Boolean) = put(key, value)
        override fun remove(key: String) = put(key, null)
        override fun clear() = apply { values.clear() }
        override fun commit() = true
        override fun apply() = Unit
    }
}

class FakeContext(var breezyGranted: Boolean = false) : ContextWrapper(null) {
    private val prefs = FakePrefs()
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    override fun checkSelfPermission(permission: String): Int =
        if (breezyGranted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
}

// Replaces the JVM's https handler so no test ever reaches the network.
object FakeHttps {
    var status = 200
    var body = ""
    var offline = false
    val requests = mutableListOf<String>()

    private val installed by lazy {
        URL.setURLStreamHandlerFactory { protocol ->
            if (protocol != "https") null else object : URLStreamHandler() {
                override fun openConnection(url: URL): URLConnection = object : HttpURLConnection(url) {
                    override fun connect() = Unit
                    override fun disconnect() = Unit
                    override fun usingProxy() = false
                    override fun getResponseCode(): Int {
                        requests += url.toString()
                        if (offline) throw IOException("offline")
                        return status
                    }
                    override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
                }
            }
        }
    }

    fun reset() {
        installed.let { }
        status = 200
        body = ""
        offline = false
        requests.clear()
    }
}
