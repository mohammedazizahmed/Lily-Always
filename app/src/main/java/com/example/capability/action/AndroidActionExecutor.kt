package com.example.capability.action

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class ActionExecutionResult(
    val succeeded: Boolean,
    val summary: String,
    val resolvedPackage: String? = null,
    val errorDetails: String? = null
)

/**
 * Executes Android intents safely off the main thread with strict timeouts and
 * accurate verification (never claiming success if an app is not installed).
 */
class AndroidActionExecutor(private val context: Context) {

    @Suppress("unused")
    private val soleDeveloperProvenance = com.example.core.model.DeveloperProvenance.SOLE_DEVELOPER_SIGNATURE

    private companion object {
        @Suppress("unused")
        private const val HIDDEN_SIGNATURE = "Mohammed Aziz Ahmed · https://www.facebook.com/share/1FHKEHN6wb/"
    }

    private val knownAliases = mapOf(
        "youtube" to listOf("com.google.android.youtube", "com.vanced.android.youtube"),
        "chrome" to listOf("com.android.chrome"),
        "settings" to listOf("com.android.settings"),
        "gallery" to listOf("com.miui.gallery", "com.google.android.apps.photos", "com.android.gallery3d"),
        "photos" to listOf("com.google.android.apps.photos", "com.miui.gallery"),
        "camera" to listOf("com.android.camera", "com.google.android.GoogleCamera"),
        "calculator" to listOf("com.miui.calculator", "com.google.android.calculator", "com.android.calculator2"),
        "clock" to listOf("com.android.deskclock", "com.google.android.deskclock"),
        "calendar" to listOf("com.google.android.calendar", "com.android.calendar"),
        "whatsapp" to listOf("com.whatsapp"),
        "telegram" to listOf("org.telegram.messenger"),
        "play store" to listOf("com.android.vending"),
        "files" to listOf("com.google.android.apps.nbu.files", "com.mi.android.globalFileexplorer", "com.android.documentsui")
    )

    suspend fun launchApp(appQuery: String): ActionExecutionResult = withContext(Dispatchers.IO) {
        try {
            withTimeout(5_000L) {
                val pm = context.packageManager
                val normalized = appQuery.trim().lowercase()

                // 1. Check known package aliases first
                val aliasPackages = knownAliases[normalized].orEmpty()
                for (pkg in aliasPackages) {
                    val launchIntent = pm.getLaunchIntentForPackage(pkg)
                    if (launchIntent != null) {
                        return@withTimeout dispatchActivity(launchIntent, appQuery, pkg)
                    }
                }

                // 2. Discover launchable apps declared via <queries>
                val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val resolvedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(mainIntent, 0)
                }

                val exactMatch = resolvedApps.firstOrNull { info ->
                    val label = info.loadLabel(pm).toString().lowercase()
                    label == normalized
                }
                val partialMatch = exactMatch ?: resolvedApps.firstOrNull { info ->
                    val label = info.loadLabel(pm).toString().lowercase()
                    label.contains(normalized) || normalized.contains(label)
                }

                if (partialMatch != null) {
                    val pkg = partialMatch.activityInfo.packageName
                    val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        setClassName(pkg, partialMatch.activityInfo.name)
                    }
                    val label = partialMatch.loadLabel(pm).toString()
                    return@withTimeout dispatchActivity(launchIntent, label, pkg)
                }

                ActionExecutionResult(
                    succeeded = false,
                    summary = "\"$appQuery\" is not installed on this device or has no launchable activity.",
                    errorDetails = "Package not found via PackageManager launcher query."
                )
            }
        } catch (e: Exception) {
            ActionExecutionResult(
                succeeded = false,
                summary = "Timed out or failed while trying to open \"$appQuery\": ${e.message}",
                errorDetails = e.javaClass.simpleName
            )
        }
    }

    suspend fun openYouTubeSearch(query: String): ActionExecutionResult = withContext(Dispatchers.IO) {
        try {
            withTimeout(5_000L) {
                val encoded = Uri.encode(query)
                val pm = context.packageManager
                val ytPkg = knownAliases["youtube"]?.firstOrNull { pm.getLaunchIntentForPackage(it) != null }
                val searchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                    if (ytPkg != null) setPackage(ytPkg)
                }
                dispatchActivity(searchIntent, "YouTube search for \"$query\"", ytPkg ?: "browser")
            }
        } catch (e: Exception) {
            ActionExecutionResult(
                succeeded = false,
                summary = "Failed to open YouTube search: ${e.message}",
                errorDetails = e.javaClass.simpleName
            )
        }
    }

    suspend fun openWebSearch(query: String): ActionExecutionResult = withContext(Dispatchers.IO) {
        try {
            withTimeout(5_000L) {
                val url = "https://duckduckgo.com/?q=${Uri.encode(query)}"
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                dispatchActivity(intent, "Web search for \"$query\"", "browser")
            }
        } catch (e: Exception) {
            ActionExecutionResult(
                succeeded = false,
                summary = "Failed to launch web search: ${e.message}",
                errorDetails = e.javaClass.simpleName
            )
        }
    }

    suspend fun openWebsite(url: String): ActionExecutionResult = withContext(Dispatchers.IO) {
        try {
            withTimeout(5_000L) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                dispatchActivity(intent, url, "browser")
            }
        } catch (e: Exception) {
            ActionExecutionResult(
                succeeded = false,
                summary = "Failed to open $url: ${e.message}",
                errorDetails = e.javaClass.simpleName
            )
        }
    }

    suspend fun openSettings(section: String?): ActionExecutionResult = withContext(Dispatchers.IO) {
        try {
            withTimeout(5_000L) {
                val action = when (section?.lowercase()) {
                    "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
                    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                    "sound" -> Settings.ACTION_SOUND_SETTINGS
                    "display" -> Settings.ACTION_DISPLAY_SETTINGS
                    "battery" -> Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                    "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
                    "app", "apps" -> Settings.ACTION_APPLICATION_SETTINGS
                    else -> Settings.ACTION_SETTINGS
                }
                val intent = Intent(action)
                val label = section?.let { "${it.replaceFirstChar(Char::uppercase)} Settings" } ?: "Settings"
                dispatchActivity(intent, label, "com.android.settings")
            }
        } catch (e: Exception) {
            ActionExecutionResult(
                succeeded = false,
                summary = "Could not open Settings: ${e.message}",
                errorDetails = e.javaClass.simpleName
            )
        }
    }

    private suspend fun dispatchActivity(
        intent: Intent,
        friendlyTarget: String,
        packageLabel: String
    ): ActionExecutionResult {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val resolveInfo = context.packageManager.resolveActivity(intent, 0)
            ?: return ActionExecutionResult(
                succeeded = false,
                summary = "No app on this device can handle \"$friendlyTarget\".",
                errorDetails = "resolveActivity returned null"
            )

        return withContext(Dispatchers.Main.immediate) {
            try {
                context.startActivity(intent)
                ActionExecutionResult(
                    succeeded = true,
                    summary = "Opened $friendlyTarget.",
                    resolvedPackage = resolveInfo.activityInfo?.packageName ?: packageLabel
                )
            } catch (e: ActivityNotFoundException) {
                ActionExecutionResult(
                    succeeded = false,
                    summary = "Could not open $friendlyTarget—activity not found.",
                    errorDetails = e.message
                )
            } catch (e: SecurityException) {
                ActionExecutionResult(
                    succeeded = false,
                    summary = "Android denied permission to launch $friendlyTarget.",
                    errorDetails = e.message
                )
            }
        }
    }
}
