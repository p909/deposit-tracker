package ru.nekrasav.deposits.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.core.app.NotificationManagerCompat

/** Приложению разрешено показывать уведомления. */
fun canPostNotifications(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()

/**
 * Просит включить уведомления: запускает системный запрос разрешения через [launcher];
 * если разрешение уже есть, но уведомления выключены в настройках системы, открывает настройки приложения.
 *
 * @param launcher запускчик `ActivityResultContracts.RequestPermission`
 */
fun requestNotifications(
    context: Context,
    launcher: ManagedActivityResultLauncher<String, Boolean>,
) {
    val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    if (!granted) {
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        runCatching { context.startActivity(intent) }
    }
}
