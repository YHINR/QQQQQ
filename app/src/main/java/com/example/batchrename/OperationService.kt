package com.example.batchrename

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

// שירות חזית: מחזיק את התהליך "חי" בזמן פעולה ארוכה (מיון/תיוג/שינוי שמות), כך
// שהמערכת לא תסגור את האפליקציה כשעוברים לאפליקציה אחרת או נועלים את המסך.
// העבודה עצמה נשארת במסך הראשי - השירות רק מציג התראה קבועה ומגן על התהליך.
// ההתראה משתמשת באותו מזהה וערוץ של התראת ההתקדמות, כך שהיא מתעדכנת במקום.
class OperationService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: APP_NAME
        ensureNotificationChannel(this)
        val notification: Notification = NotificationCompat.Builder(this, NOTIF_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(Primary.toArgb())
            .setContentTitle(title)
            .setContentText("הפעולה רצה ברקע")
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIF_PROGRESS_ID, notification)
            }
        } catch (e: Exception) {
            // אם המערכת לא מרשה שירות חזית כרגע - הפעולה ממשיכה כרגיל בלי הגנה נוספת.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, title: String) {
            try {
                val intent = Intent(context, OperationService::class.java).putExtra(EXTRA_TITLE, title)
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                // לא קריטי - הפעולה תרוץ גם בלי השירות.
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, OperationService::class.java))
            } catch (e: Exception) { }
        }
    }
}
