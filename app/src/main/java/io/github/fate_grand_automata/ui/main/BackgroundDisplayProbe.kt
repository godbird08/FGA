package io.github.fate_grand_automata.ui.main

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Build

/**
 * User-triggered capability query only. No game launch, frame acquisition,
 * gesture injection, mirroring, new permissions, persistent display or network.
 */
internal object BackgroundDisplayProbe {
    private const val jpPackage = "com.aniplex.fategrandorder"

    fun report(context: Context): String = buildString {
        appendLine("Android API: ${Build.VERSION.SDK_INT}")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            appendLine("起動許可の照会APIに未対応")
            return@buildString
        }

        val pm = context.packageManager
        val secondary = pm.hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS)
        appendLine("セカンダリ画面機能: ${if (secondary) "あり" else "なし"}")
        val launch = pm.getLaunchIntentForPackage(jpPackage)
        if (launch == null) {
            appendLine("日本版FGOの起動情報を確認できません")
            return@buildString
        }

        val dm = context.getSystemService(DisplayManager::class.java)
        val am = context.getSystemService(ActivityManager::class.java)
        if (dm == null || am == null) {
            appendLine("Androidシステムサービスを取得できません")
            return@buildString
        }

        try {
            ImageReader.newInstance(320, 180, PixelFormat.RGBA_8888, 2).use { reader ->
                val display = dm.createVirtualDisplay(
                    "FGA capability probe",
                    320, 180, 160, reader.surface,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                )
                if (display == null) {
                    appendLine("非ミラーの仮想画面: 作成不可")
                    return@use
                }
                try {
                    appendLine("非ミラーの仮想画面: 作成可能")
                    val allowed = am.isActivityStartAllowedOnDisplay(context, display.display.displayId, launch)
                    appendLine("仮想画面でのFGO起動許可: ${if (allowed) "あり（照会のみ）" else "なし"}")
                } finally {
                    display.release()
                }
            }
        } catch (e: Exception) {
            appendLine("診断できませんでした: ${e.javaClass.simpleName}")
        }

        appendLine("※ 許可ありでも描画継続・操作分離・周回を保証しません。")
        append("FGOを起動せず、画面取得や操作も行っていません。")
    }.trim()
}
