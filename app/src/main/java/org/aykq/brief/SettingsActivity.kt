package org.aykq.brief

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Html
import android.text.method.LinkMovementMethod
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import android.widget.ScrollView
import android.widget.TextView

class SettingsActivity : Activity() {

    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(24)
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
    }

    override fun onResume() {
        super.onResume()
        render()
        Updater.refreshAsync(this, null)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        render()
        Updater.refreshAsync(this, null)
    }

    private fun render() {
        content.removeAllViews()
        title("Brief")

        val calendar = granted(Manifest.permission.READ_CALENDAR)
        section("Calendar", if (calendar) "Access granted" else "Needed for the event line")
        if (!calendar) button("Allow calendar access") { requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 1) }

        val breezyInstalled = installed(BREEZY_PACKAGE)
        val breezy = granted(BREEZY_PERMISSION)
        section(
            "Breezy Weather",
            when {
                !breezyInstalled -> "Not installed. Brief uses Open-Meteo for the weather instead."
                breezy -> "Access granted. For instant updates, enable Brief in Breezy's update notifier settings."
                else -> "Allow access to show Breezy's weather. Until then Brief uses Open-Meteo."
            },
        )
        if (breezyInstalled && !breezy) button("Allow weather access") { requestPermissions(arrayOf(BREEZY_PERMISSION), 2) }

        val city = Prefs.city(this)
        section(
            "Open-Meteo",
            buildString {
                if (breezy) append("Used only when Breezy Weather is unavailable. ")
                append(
                    when {
                        city != null -> "City: ${city.name}, ${city.region}"
                        breezy -> "No backup city set."
                        else -> "No city set, so the weather is hidden."
                    },
                )
            },
        )
        button(if (city == null) "Set city" else "Change city") { askCity() }
        if (city != null) button("Remove city") {
            Prefs.setCity(this, null)
            Prefs.clearWeather(this)
            render()
            Updater.refreshAsync(this, null)
        }
        note(
            "The chosen city's coordinates are sent to Open-Meteo to fetch the weather. " +
                "Weather data by <a href=\"https://open-meteo.com/\">Open-Meteo.com</a>, " +
                "<a href=\"https://creativecommons.org/licenses/by/4.0/\">CC BY 4.0</a>.",
        )

        val unit = when (Prefs.unit(this)) {
            TempUnit.AUTO -> "Automatic (${if (Prefs.fahrenheit(this)) "Fahrenheit" else "Celsius"})"
            TempUnit.CELSIUS -> "Celsius"
            TempUnit.FAHRENHEIT -> "Fahrenheit"
        }
        section("Temperature unit", unit)
        button("Change") { pickUnit() }

        section("Weather tap opens", appLabel(Prefs.weatherApp(this)))
        button("Change") { pickWeatherApp() }

        val manager = getSystemService(AppWidgetManager::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            section("Widget", "")
            button("Add to home screen") {
                manager.requestPinAppWidget(ComponentName(this, BriefWidget::class.java), null, null)
            }
        }

        note(
            "Weather icons from <a href=\"https://github.com/breezy-weather/breezy-weather\">Breezy Weather</a>, " +
                "resized, <a href=\"https://www.gnu.org/licenses/lgpl-3.0.html\">LGPL-3.0</a>.",
        )
    }

    private fun askCity() {
        val input = EditText(this).apply {
            hint = "City name"
            isSingleLine = true
        }
        val frame = FrameLayout(this).apply {
            val pad = dp(20)
            setPadding(pad, dp(8), pad, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Find city")
            .setView(frame)
            .setPositiveButton("Search") { _, _ -> searchCity(input.text.toString()) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun searchCity(query: String) {
        if (query.isBlank()) return
        Thread {
            val result = runCatching { OpenMeteo.search(query) }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val cities = result.getOrNull()
                when {
                    cities == null -> toast("Search failed. Check the connection and try again.")
                    cities.isEmpty() -> toast("No city found for \"$query\"")
                    else -> AlertDialog.Builder(this)
                        .setTitle("Choose city")
                        .setItems(cities.map { "${it.name}, ${it.region}" }.toTypedArray()) { _, which ->
                            Prefs.setCity(this, cities[which])
                            Prefs.clearWeather(this)
                            render()
                            Updater.refreshAsync(this, null)
                        }
                        .show()
                }
            }
        }.start()
    }

    private fun pickUnit() {
        val units = TempUnit.entries
        val labels = arrayOf("Automatic", "Celsius", "Fahrenheit")
        AlertDialog.Builder(this)
            .setTitle("Temperature unit")
            .setItems(labels) { _, which ->
                Prefs.setUnit(this, units[which])
                render()
                Updater.refreshAsync(this, null)
            }
            .show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun note(html: String) {
        content.addView(TextView(this).apply {
            text = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT)
            movementMethod = LinkMovementMethod.getInstance()
            textSize = 12f
            alpha = 0.6f
            setPadding(0, dp(8), 0, 0)
        })
    }

    private fun pickWeatherApp() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .filter { it.first != packageName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        AlertDialog.Builder(this)
            .setTitle("Weather tap opens")
            .setItems(apps.map { it.second }.toTypedArray()) { _, which ->
                Prefs.setWeatherApp(this, apps[which].first)
                render()
                Updater.refreshAsync(this, null)
            }
            .show()
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun installed(pkg: String) = try {
        packageManager.getPackageInfo(pkg, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun appLabel(pkg: String) = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        "$pkg (not installed)"
    }

    private fun title(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 28f
        })
    }

    private fun section(header: String, body: String) {
        content.addView(TextView(this).apply {
            text = header
            textSize = 18f
            setPadding(0, dp(24), 0, dp(4))
        })
        if (body.isNotEmpty()) content.addView(TextView(this).apply {
            text = body
            textSize = 14f
            alpha = 0.75f
        })
    }

    private fun button(label: String, onClick: () -> Unit) {
        content.addView(Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
