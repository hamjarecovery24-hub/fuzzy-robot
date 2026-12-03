package com.hamja.applocker.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

data class InstalledApp(
    val packageName: String,
    val label: String
)

/**
 * Loads launchable installed apps and caches downscaled 48dp-friendly icons
 * to keep memory and CPU usage low on entry-level Android devices.
 */
class InstalledAppsRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val ownPackage: String = context.packageName

    private val iconCache = object : LruCache<String, ImageBitmap>(120) {}

    suspend fun loadInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }

        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }

        val seen = HashSet<String>(resolveInfos.size)
        val result = ArrayList<InstalledApp>(resolveInfos.size)
        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == ownPackage || !seen.add(pkg)) continue
            val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                .ifEmpty { pkg }
            result.add(InstalledApp(packageName = pkg, label = label))
        }
        result.sortWith { a, b -> collator.compare(a.label, b.label) }
        result
    }

    suspend fun loadAppIcon(packageName: String, targetSizePx: Int): ImageBitmap? =
        withContext(Dispatchers.IO) {
            iconCache.get(packageName)?.let { return@withContext it }
            val drawable = try {
                packageManager.getApplicationIcon(packageName)
            } catch (_: PackageManager.NameNotFoundException) {
                return@withContext null
            }
            val bitmap = drawableToScaledBitmap(drawable, targetSizePx).asImageBitmap()
            iconCache.put(packageName, bitmap)
            bitmap
        }

    fun getAppLabel(packageName: String): String {
        return try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    private fun drawableToScaledBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val clampedSize = sizePx.coerceIn(48, 192)
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            return if (src.width == clampedSize && src.height == clampedSize) {
                src
            } else {
                Bitmap.createScaledBitmap(src, clampedSize, clampedSize, true)
            }
        }
        val bitmap = Bitmap.createBitmap(clampedSize, clampedSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, clampedSize, clampedSize)
        drawable.draw(canvas)
        return bitmap
    }
}
