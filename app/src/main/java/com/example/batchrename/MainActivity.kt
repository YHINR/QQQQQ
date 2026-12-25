package com.example.batchrename

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

// ==================== פלטת צבעים (בהיר/כהה) ====================
internal val Primary = Color(0xFF6C5CE7)
private val PrimaryDark = Color(0xFF5646C7)
private val Accent = Color(0xFF00CEC9)

private val BgLight = Color(0xFFF3F0FF)
private val CardBgLight = Color(0xFFFFFFFF)
private val MutedLight = Color(0xFF8A8A9E)
private val OldChipLight = Color(0xFFF1F1F7)
private val NewChipLight = Color(0xFFEDE9FE)
private val WarnChipLight = Color(0xFFFFF3E0)
private val WarnTextLight = Color(0xFFE67E22)

private val BgDark = Color(0xFF17131F)
private val CardBgDark = Color(0xFF241E33)
private val MutedDark = Color(0xFFB8AFD0)
private val OldChipDark = Color(0xFF3E3658)
private val NewChipDark = Color(0xFF5A4A94)
private val WarnChipDark = Color(0xFF4A3420)
private val WarnTextDark = Color(0xFFFFB74D)

private val HeaderGradient = Brush.horizontalGradient(listOf(Primary, PrimaryDark))
private val TileGradient = Brush.linearGradient(listOf(Primary, PrimaryDark))
private val SuccessColor = Color(0xFF2ECC71)
private val ErrorColor = Color(0xFFE74C3C)

data class AppColors(
    val bg: Color,
    val cardBg: Color,
    val mutedText: Color,
    val oldChip: Color,
    val newChip: Color,
    val warnChip: Color,
    val warnText: Color,
    val isDark: Boolean
)

private fun lightAppColors() = AppColors(BgLight, CardBgLight, MutedLight, OldChipLight, NewChipLight, WarnChipLight, WarnTextLight, false)
private fun darkAppColors() = AppColors(BgDark, CardBgDark, MutedDark, OldChipDark, NewChipDark, WarnChipDark, WarnTextDark, true)

val LocalAppColors = staticCompositionLocalOf { lightAppColors() }

private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "wma", "opus")
internal const val SINGLES_WORD = "סינגלים"
internal const val APP_NAME = "החלף בקליק"
internal const val NOTIF_CHANNEL_ID = "batch_rename_channel"
private const val BIG_BATCH_THRESHOLD = 20

enum class AppMode { RENAME, SORT, TAG, TRANSLATE, SETTINGS, HISTORY }

// מחזיק את משימת הסריקה הפעילה ומספר "דור" - ראה refreshSort.
class ScanHandle {
    var gen: Int = 0
    var job: Job? = null
}

data class RenameItem(
    val documentFile: DocumentFile,
    val oldName: String,
    val newName: String,
    val checked: MutableState<Boolean>
)

data class SortItem(
    val documentFile: DocumentFile,
    val fileName: String,
    val artist: String,
    val letter: String,
    val destDisplay: String,
    val willCreateFolder: Boolean,
    val placeDirectlyInArtistFolder: Boolean,
    val checked: MutableState<Boolean>,
    // true = אין בכלל תיקייה לאמן הזה (לא רק חסרה תיקיית "סינגלים" בתוכה)
    val artistFolderMissing: Boolean = false,
    // יעד ידני לשיר הזה (null = לפי ברירת המחדל וההגדרות)
    val route: MutableState<SortRoute?> = mutableStateOf(null)
)

// יעד ידני לשיר בודד במיון.
sealed class SortRoute {
    object Fallback : SortRoute()
    object CreateNew : SortRoute()
    data class Existing(val letter: String, val artist: String, val placeDirectly: Boolean) : SortRoute()
}

// הגדרות ניתוב לריצה: תיקיית ברירת המחדל (אם הוגדרה) והאם לשלוח אליה אוטומטית
// שירים של אמנים בלי תיקייה.
class SortRouting(val fallbackDir: DocumentFile?, val fallbackByDefault: Boolean)

internal class ResolvedDest(val toFallback: Boolean, val letter: String, val artist: String, val placeDirectly: Boolean)

internal fun resolveDest(item: SortItem, routing: SortRouting): ResolvedDest {
    val r = item.route.value
    val fb = routing.fallbackDir
    return when {
        r is SortRoute.Fallback && fb != null -> ResolvedDest(true, item.letter, item.artist, false)
        r is SortRoute.Existing -> ResolvedDest(false, r.letter, r.artist, r.placeDirectly)
        r == null && fb != null && routing.fallbackByDefault && item.willCreateFolder ->
            ResolvedDest(true, item.letter, item.artist, false)
        else -> ResolvedDest(false, item.letter, item.artist, item.placeDirectlyInArtistFolder)
    }
}

data class ArtistFolderRef(val letter: String, val artist: String)

// רשימת כל תיקיות האמנים הקיימות (אות / אמן) לבחירה ידנית.
fun listArtistFolders(context: Context, rootUri: Uri): List<ArtistFolderRef> {
    val root = DocumentFile.fromTreeUri(context, rootUri) ?: return emptyList()
    val out = ArrayList<ArtistFolderRef>()
    try {
        fastListChildren(context, root).filter { it.isDir && it.name.length <= 2 }.forEach { letter ->
            val letterDoc = DocumentFile.fromTreeUri(
                context, DocumentsContract.buildDocumentUriUsingTree(root.uri, letter.docId)
            ) ?: return@forEach
            fastListChildren(context, letterDoc).filter { it.isDir }.forEach { out.add(ArtistFolderRef(letter.name, it.name)) }
        }
    } catch (e: Exception) { }
    return out.sortedBy { it.artist.lowercase() }
}

data class FailureDetail(val fileName: String, val reason: String)

data class MoveRecord(
    val destinationDir: DocumentFile,
    val fileName: String,
    val originalParent: DocumentFile?,
    val originalName: String
)

data class RenameRunResult(val successCount: Int, val failures: List<FailureDetail>, val renameRecords: List<Pair<String, String>>)
data class SortRunResult(val successCount: Int, val failures: List<FailureDetail>, val moveRecords: List<MoveRecord>, val stopped: Boolean = false)

sealed class UndoAction {
    data class Rename(val folderUri: Uri, val newName: String, val oldName: String) : UndoAction()
    data class Move(val record: MoveRecord) : UndoAction()
    data class Tag(val folderUri: Uri, val fileName: String, val oldFrames: String) : UndoAction()
}

data class UndoBatch(
    val id: Long,
    val summary: String,
    val actions: List<UndoAction>,
    val onRefresh: suspend () -> Unit
)

data class DupEntry(val uri: Uri, val name: String)

sealed class ConfirmStep {
    data class Preview(val stats: PreviewStats, val proceed: () -> Unit) : ConfirmStep()
    data class BigBatch(val count: Int, val proceed: () -> Unit) : ConfirmStep()
    data class LowSpace(val neededMb: Long, val availMb: Long, val proceed: () -> Unit) : ConfirmStep()
    // entries = הקבצים הכפולים; onConfirm מקבל את קבוצת ה-URIs שהמשתמש בחר לדרוס (השאר מדולגים)
    data class Duplicates(val entries: List<DupEntry>, val onConfirm: (Set<Uri>) -> Unit) : ConfirmStep()
}

// נתוני "מסך סיכום" המוצגים למשתמש לפני ביצוע פעולה בפועל - תמונת מצב גרפית
// של מה שעומד לקרות, עוד לפני שמגיעים לדיאלוגים הספציפיים (באטץ' גדול/מקום
// פנוי/כפילויות) שמאפשרים החלטה בפועל.
data class PreviewStats(
    val totalFiles: Int,
    val newFoldersCount: Int,
    val duplicatesCount: Int?, // null = הבדיקה עדיין רצה ברקע
    val showDuplicates: Boolean = true // בתיוג אין מושג של כפילויות
)

// תוצאת בדיקות ההכנה למיון - כפילויות וגודל כולל. רצות ברקע מרגע הלחיצה,
// כך שהדיאלוג הראשון מוצג מיד ולא אחרי שניות של המתנה.
private data class SortPrep(val dups: Set<Uri>, val totalBytes: Long)

// פרט בודד בתוך רשומת היסטוריה - שומר גם טקסט לתצוגה וגם URIs לשחזור אפשרי בעתיד.
data class HistoryDetail(
    val kind: String, // "rename" או "move"
    val displayFrom: String,
    val displayTo: String,
    val folderUri: String? = null, // rename: התיקייה שבה בוצע השינוי
    val oldName: String? = null,
    val newName: String? = null,
    val destDirUri: String? = null, // move: תיקיית היעד אליה הועבר הקובץ
    val originalParentUri: String? = null, // move: התיקייה המקורית ממנה הועבר
    val originalName: String? = null,
    val fileName: String? = null,
    val oldFrames: String? = null, // tag: ארבעת פריימי התגית הקודמים (לשחזור מדויק)
    val restored: Boolean = false // כבר שוחזר - לא ישוחזר פעמיים
)

// מיון שהתחיל ועדיין לא הסתיים - נשמר בתחילת הריצה ונמחק רק בסיומה התקין.
// אם האפליקציה נסגרה באמצע, בפתיחה הבאה מציעים להמשיך עם הקבצים שנותרו.
data class PendingSort(val rootUri: String, val folderUri: String, val uris: Set<String>, val total: Int, val time: Long)

data class HistoryEntry(
    val type: String,
    val count: Int,
    val failedCount: Int,
    val timestamp: Long,
    val details: List<HistoryDetail> = emptyList()
)

// ==================== הגדרות + היסטוריה (SharedPreferences) ====================
private const val PREFS_NAME = "batch_rename_prefs"
private const val KEY_DEFAULT_ROOT = "default_root_uri"
private const val KEY_THEME_MODE = "theme_mode"
private const val KEY_HISTORY = "history_entries"
private const val KEY_IGNORE_LIST = "ignore_list"
private const val KEY_PENDING_SORT = "pending_sort"
private const val KEY_APPROVED_ARTISTS = "approved_artists"
private const val KEY_FALLBACK_DIR = "fallback_dir_uri"
private const val KEY_USE_FALLBACK = "use_fallback_dir"
private const val MAX_HISTORY_ENTRIES = 25

object AppPrefs {
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDefaultRoot(context: Context): String? = prefs(context).getString(KEY_DEFAULT_ROOT, null)
    fun setDefaultRoot(context: Context, uri: String?) {
        prefs(context).edit().putString(KEY_DEFAULT_ROOT, uri).apply()
    }

    // רשימת חריגים: שמות קבצים / מילות מפתח / סיומות שהסריקה תמיד תתעלם מהן -
    // התאמה היא "מכיל" (case-insensitive) כנגד שם הקובץ המלא, כך שאותו מנגנון
    // פשוט מכסה גם שם מדויק, גם מילת מפתח חלקית וגם סיומת (למשל ".tmp").
    fun getIgnoreList(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_IGNORE_LIST, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optString(i, null)?.takeIf { it.isNotBlank() } }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun setIgnoreList(context: Context, items: List<String>) {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_IGNORE_LIST, arr.toString()).apply()
    }

    // תיקייה אליה נשלחים שירים של אמנים שאין להם תיקייה (במקום ליצור תיקיית אמן חדשה).
    fun getFallbackDir(context: Context): String? = prefs(context).getString(KEY_FALLBACK_DIR, null)
    fun setFallbackDir(context: Context, uri: String?) {
        prefs(context).edit().putString(KEY_FALLBACK_DIR, uri).apply()
    }
    fun getUseFallback(context: Context): Boolean = prefs(context).getBoolean(KEY_USE_FALLBACK, true)
    fun setUseFallback(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_USE_FALLBACK, value).apply()
    }

    // אמנים שהמשתמש אישר כ"אמן יחיד" (למשל "ארי וויס") - לא יסומנו יותר כחשודים בתיוג.
    fun getApprovedArtists(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_APPROVED_ARTISTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optString(i, null)?.takeIf { it.isNotBlank() } }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun setApprovedArtists(context: Context, items: List<String>) {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_APPROVED_ARTISTS, arr.toString()).apply()
    }

    fun getThemeMode(context: Context): String = prefs(context).getString(KEY_THEME_MODE, "system") ?: "system"
    fun setThemeMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode).apply()
    }

    fun getHistory(context: Context): List<HistoryEntry> {
        val raw = prefs(context).getString(KEY_HISTORY, null) ?: return emptyList()
        val arr = try {
            JSONArray(raw)
        } catch (e: Exception) {
            return emptyList()
        }
        // כל רשומה (וכל פרט בתוכה) מנותחת בנפרד - רשומה אחת פגומה רק מדלגת
        // על עצמה, ולא מוחקת את כל שאר ההיסטוריה.
        val entries = mutableListOf<HistoryEntry>()
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                val detailsArr = o.optJSONArray("details")
                val details = mutableListOf<HistoryDetail>()
                if (detailsArr != null) {
                    for (j in 0 until detailsArr.length()) {
                        try {
                            val d = detailsArr.getJSONObject(j)
                            details.add(
                                HistoryDetail(
                                    kind = d.getString("kind"),
                                    displayFrom = d.getString("from"),
                                    displayTo = d.getString("to"),
                                    folderUri = d.optString("folderUri", null),
                                    oldName = d.optString("oldName", null),
                                    newName = d.optString("newName", null),
                                    destDirUri = d.optString("destDirUri", null),
                                    originalParentUri = d.optString("originalParentUri", null),
                                    originalName = d.optString("originalName", null),
                                    fileName = d.optString("fileName", null),
                                    oldFrames = d.optString("oldFrames", null),
                                    restored = d.optBoolean("restored", false)
                                )
                            )
                        } catch (e: Exception) {
                            // פרט בודד פגום - מדלגים עליו בלבד
                        }
                    }
                }
                entries.add(HistoryEntry(o.getString("type"), o.getInt("count"), o.getInt("failed"), o.getLong("time"), details))
            } catch (e: Exception) {
                // רשומה בודדת פגומה - מדלגים עליה בלבד, לא מאבדים את כל ההיסטוריה
            }
        }
        return entries.reversed()
    }

    fun addHistoryEntry(context: Context, entry: HistoryEntry) {
        val chronological = getHistory(context).reversed().toMutableList()
        chronological.add(entry)
        val trimmed = if (chronological.size > MAX_HISTORY_ENTRIES) chronological.takeLast(MAX_HISTORY_ENTRIES) else chronological
        saveHistory(context, trimmed)
    }

    // מוחק רשומה בודדת (לפי timestamp) - בלי לגעת בשאר.
    fun deleteHistoryEntry(context: Context, timestamp: Long) {
        val chronological = getHistory(context).reversed().filter { it.timestamp != timestamp }
        saveHistory(context, chronological)
    }

    // מסמן פרטים שהצליחו להיות משוחזרים - כדי שלא ישוחזרו שוב ויוצגו כ"שוחזר".
    fun markDetailsRestored(context: Context, timestamp: Long, succeeded: List<HistoryDetail>) {
        if (succeeded.isEmpty()) return
        val chronological = getHistory(context).reversed().map { e ->
            if (e.timestamp != timestamp) e
            else e.copy(details = e.details.map { d -> if (!d.restored && d in succeeded) d.copy(restored = true) else d })
        }
        saveHistory(context, chronological)
    }

    // כתיבה (מהישן לחדש) של כל הרשומות ל-SharedPreferences.
    private fun saveHistory(context: Context, trimmed: List<HistoryEntry>) {
        val arr = JSONArray()
        trimmed.forEach { e ->
            val o = JSONObject()
            o.put("type", e.type)
            o.put("count", e.count)
            o.put("failed", e.failedCount)
            o.put("time", e.timestamp)
            val detailsArr = JSONArray()
            e.details.forEach { d ->
                val dObj = JSONObject()
                dObj.put("kind", d.kind)
                dObj.put("from", d.displayFrom)
                dObj.put("to", d.displayTo)
                d.folderUri?.let { dObj.put("folderUri", it) }
                d.oldName?.let { dObj.put("oldName", it) }
                d.newName?.let { dObj.put("newName", it) }
                d.destDirUri?.let { dObj.put("destDirUri", it) }
                d.originalParentUri?.let { dObj.put("originalParentUri", it) }
                d.originalName?.let { dObj.put("originalName", it) }
                d.fileName?.let { dObj.put("fileName", it) }
                d.oldFrames?.let { dObj.put("oldFrames", it) }
                if (d.restored) dObj.put("restored", true)
                detailsArr.put(dObj)
            }
            o.put("details", detailsArr)
            arr.put(o)
        }
        prefs(context).edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    // נשמר פעם אחת בתחילת המיון (לא אחרי כל קובץ) - מה שנותר מחושב בפתיחה הבאה
    // לפי הקבצים שעדיין נמצאים בתיקיית המיון, כי קובץ שהועבר נמחק מהמקור.
    // commit סינכרוני - חייב להיכתב לדיסק לפני שהמיון מתחיל. לקרוא מ-IO בלבד.
    fun savePendingSort(context: Context, rootUri: String, folderUri: String, uris: List<String>) {
        val o = JSONObject()
        o.put("root", rootUri)
        o.put("folder", folderUri)
        o.put("time", System.currentTimeMillis())
        o.put("total", uris.size)
        val arr = JSONArray()
        uris.forEach { arr.put(it) }
        o.put("uris", arr)
        prefs(context).edit().putString(KEY_PENDING_SORT, o.toString()).commit()
    }

    fun getPendingSort(context: Context): PendingSort? {
        val raw = prefs(context).getString(KEY_PENDING_SORT, null) ?: return null
        return try {
            val o = JSONObject(raw)
            val arr = o.getJSONArray("uris")
            val set = HashSet<String>()
            for (i in 0 until arr.length()) set.add(arr.getString(i))
            PendingSort(o.getString("root"), o.getString("folder"), set, o.optInt("total", set.size), o.optLong("time", 0L))
        } catch (e: Exception) {
            null
        }
    }

    fun clearPendingSort(context: Context) {
        prefs(context).edit().remove(KEY_PENDING_SORT).apply()
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().remove(KEY_HISTORY).apply()
    }
}

// ==================== Activity ====================
// עוקב אחרי מצב קדמה/רקע של האפליקציה - כדי להציג התראה רק כשהמשתמש לא נמצא עליה כרגע.
object AppForegroundState {
    var isInForeground: Boolean = true
}

class MainActivity : ComponentActivity() {
    val initialModeExtra = mutableStateOf<String?>(null)
    var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        initialModeExtra.value = intent?.getStringExtra("mode")
        ensureNotificationChannel(this)

        setContent {
            val context = LocalContext.current
            val themeModeState = remember { mutableStateOf(AppPrefs.getThemeMode(context)) }
            val systemDark = isSystemInDarkTheme()
            val useDark = when (themeModeState.value) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }
            val appColors = if (useDark) darkAppColors() else lightAppColors()
            val colorScheme = if (useDark) {
                darkColorScheme(primary = Primary, secondary = Accent, background = appColors.bg, surface = appColors.cardBg)
            } else {
                lightColorScheme(primary = Primary, secondary = Accent, background = appColors.bg, surface = appColors.cardBg)
            }

            MaterialTheme(colorScheme = colorScheme) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalAppColors provides appColors
                ) {
                    Surface(modifier = Modifier.fillMaxSize(), color = appColors.bg) {
                        AppRoot(initialModeExtra, themeModeState)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppForegroundState.isInForeground = true
    }

    override fun onPause() {
        super.onPause()
        AppForegroundState.isInForeground = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialModeExtra.value = intent.getStringExtra("mode")
    }
}

fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val mgr = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(NOTIF_CHANNEL_ID, "עדכוני פעולות", NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = "התראות כשפעולת שינוי שמות או מיון מסתיימת"
        mgr?.createNotificationChannel(channel)
    }
}

// הופך את אייקון האפליקציה לביטמאפ עגול בצבע המותג, לשימוש כ-largeIcon בהתראה -
// כך ההתראה נראית "של האפליקציה" ולא כמו התראת מערכת גנרית.
private fun brandedNotificationIcon(context: Context): android.graphics.Bitmap? {
    return try {
        val size = 128
        val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = Primary.toArgb()
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)
        drawable?.setBounds(size / 5, size / 5, size - size / 5, size - size / 5)
        drawable?.draw(canvas)
        bitmap
    } catch (e: Exception) {
        null
    }
}

fun postCompletionNotification(context: Context, title: String, text: String) {
    // מציגים התראה רק כשהמשתמש לא נמצא כרגע על האפליקציה.
    if (AppForegroundState.isInForeground) return

    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    try {
        val builder = NotificationCompat.Builder(context, NOTIF_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(Primary.toArgb())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        brandedNotificationIcon(context)?.let { builder.setLargeIcon(it) }

        NotificationManagerCompat.from(context).notify(System.currentTimeMillis().toInt(), builder.build())
    } catch (e: SecurityException) {
        // הרשאה נדחתה - מתעלמים בשקט
    }
}

// התראת התקדמות חיה (progress bar) בזמן פעולה ארוכה ברקע - מזהה קבוע כדי
// שכל עדכון יחליף את אותה התראה במקום ליצור חדשה בכל פעם, ומבוטלת במפורש
// כשהפעולה מסתיימת (cancelProgressNotification) כדי לא להישאר תקועה על המסך.
internal const val NOTIF_PROGRESS_ID = 9001

fun postProgressNotification(context: Context, title: String, current: Int, max: Int) {
    if (AppForegroundState.isInForeground) return
    if (max <= 0) return
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    try {
        val builder = NotificationCompat.Builder(context, NOTIF_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(Primary.toArgb())
            .setContentTitle(title)
            .setContentText("$current מתוך $max")
            .setProgress(max, current, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        NotificationManagerCompat.from(context).notify(NOTIF_PROGRESS_ID, builder.build())
    } catch (e: SecurityException) {
        // הרשאה נדחתה - מתעלמים בשקט
    }
}

fun cancelProgressNotification(context: Context) {
    try {
        NotificationManagerCompat.from(context).cancel(NOTIF_PROGRESS_ID)
    } catch (e: Exception) {
        // לא קריטי - ההתראה פשוט תישאר עד שהמערכת תנקה אותה
    }
}

// מסך הכניסה היחיד עכשיו הוא ה-Splash הנייטיבי של אנדרואיד (מונפש דרך
// windowSplashScreenAnimatedIcon ב-themes.xml) - אין יותר מסך ביניים נוסף בתוך Compose.
@Composable
fun AppRoot(initialModeExtra: MutableState<String?>, themeModeState: MutableState<String>) {
    BatchRenameScreen(initialModeExtra, themeModeState)
}

@Composable
fun BatchRenameScreen(initialModeExtra: MutableState<String?>, themeModeState: MutableState<String>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current

    var mode by remember { mutableStateOf<AppMode?>(null) }
    // לחיצה על אייקון התיקייה בכותרת במצב תרגום - המסך עצמו מפעיל את בורר התיקיות
    var translatePickRequest by remember { mutableStateOf(0) }

    // ---- מצב שינוי שמות ----
    var renameItems by remember { mutableStateOf(listOf<RenameItem>()) }
    var renameFolderUri by remember { mutableStateOf<Uri?>(null) }
    var hasRenameFolder by remember { mutableStateOf(false) }
    var isScanningRename by remember { mutableStateOf(false) }
    var renameStatusText by remember { mutableStateOf("") }
    var renameStatusOk by remember { mutableStateOf(true) }
    var renameQuery by remember { mutableStateOf("") }
    var underscoreToSpace by remember { mutableStateOf(false) }
    var renameProgress by remember { mutableStateOf(0 to 0) }
    var renameFailures by remember { mutableStateOf(listOf<FailureDetail>()) }

    // ---- מצב מיון סינגלים ----
    var sortRootUri by remember { mutableStateOf<Uri?>(null) }
    var sortFolderUri by remember { mutableStateOf<Uri?>(null) }
    var hasSortRoot by remember { mutableStateOf(false) }
    var hasSortFolder by remember { mutableStateOf(false) }
    var sortItems by remember { mutableStateOf(listOf<SortItem>()) }
    var isScanningSort by remember { mutableStateOf(false) }
    var sortStatusText by remember { mutableStateOf("") }
    var sortStatusOk by remember { mutableStateOf(true) }
    var sortQuery by remember { mutableStateOf("") }
    var sortProgress by remember { mutableStateOf(0 to 0) }
    var sortFailures by remember { mutableStateOf(listOf<FailureDetail>()) }

    var renameDone by remember { mutableStateOf(false) }

    // ---- תיקייה לאמנים ללא תיקייה (מיון) ----
    var fallbackDirUri by remember { mutableStateOf(AppPrefs.getFallbackDir(context)) }
    var useFallbackDir by remember { mutableStateOf(AppPrefs.getUseFallback(context)) }
    val fallbackName = remember(fallbackDirUri) {
        fallbackDirUri?.let { raw ->
            try { DocumentFile.fromTreeUri(context, Uri.parse(raw))?.name } catch (e: Exception) { null } ?: "תיקיית אמנים ללא תיקייה"
        }
    }
    // הגדרות הניתוב שנקבעו לריצה הנוכחית (נקבעות ברגע האישור ונקראות בביצוע)
    var pendingRouting by remember { mutableStateOf(SortRouting(null, false)) }
    // דיאלוג בחירת יעד לשיר בודד + רשימת תיקיות האמנים הקיימות (נטענת בפתיחה)
    var destDialogItem by remember { mutableStateOf<SortItem?>(null) }
    var artistRefs by remember { mutableStateOf<List<ArtistFolderRef>?>(null) }
    // עצירת פעולה: דגל ביטול שנבדק בין קבצים + מצבי הכפתור בדיאלוג ההתקדמות
    val cancelFlag = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var operationCanStop by remember { mutableStateOf(false) }
    var operationStopping by remember { mutableStateOf(false) }

    // ---- מצב תיוג MP3 ----
    var tagFolderUri by remember { mutableStateOf<Uri?>(null) }
    var hasTagFolder by remember { mutableStateOf(false) }
    var tagItems by remember { mutableStateOf(listOf<TagItem>()) }
    var isScanningTag by remember { mutableStateOf(false) }
    var tagProgress by remember { mutableStateOf(0 to 0) }
    var tagStatusText by remember { mutableStateOf("") }
    var tagStatusOk by remember { mutableStateOf(true) }
    var tagQuery by remember { mutableStateOf("") }
    var tagFailures by remember { mutableStateOf(listOf<FailureDetail>()) }
    var tagAlreadyCount by remember { mutableStateOf(0) }
    var tagDone by remember { mutableStateOf(false) }
    var knownArtists by remember { mutableStateOf(setOf<String>()) }
    var approvedArtists by remember { mutableStateOf(setOf<String>()) }

    // ---- אישור/דיאלוגים ----
    var confirmStep by remember { mutableStateOf<ConfirmStep?>(null) }
    // תיקיות מקור שהתרוקנו לגמרי אחרי מיון - מוצגות למשתמש בדיאלוג נפרד,
    // עם אפשרות לבחור אילו מהן למחוק (ולא מחיקה אוטומטית).
    var emptyFolderCandidates by remember { mutableStateOf<List<DocumentFile>>(emptyList()) }

    // ---- פעולה פעילה (שינוי שמות/מיון בפועל) - חוסם התחלת פעולה נוספת ----
    var isOperationRunning by remember { mutableStateOf(false) }
    var operationTitle by remember { mutableStateOf("") }
    var operationProgress by remember { mutableStateOf(0 to 0) }
    // המתנה לבדיקות ההכנה (כפילויות/גודל) אחרי שהמשתמש כבר אישר - מציג חיווי ולא "קופא".
    var isPreparing by remember { mutableStateOf(false) }
    // ---- המשך מיון שהופסק: הצעה בפתיחה + קבצים לסימון אחרי הסריקה ----
    var pendingResume by remember { mutableStateOf<PendingSort?>(null) }
    var resumeUris by remember { mutableStateOf<Set<String>?>(null) }

    // ---- חיפוש בסרגל + תפריט החלפת תיקייה ----
    var searchExpanded by remember { mutableStateOf(false) }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    // סוגר את חלונית החיפוש בכל מעבר מסך (כולל יציאה חזרה למסך הראשי) - כדי
    // שלא תישאר פתוחה כשהיא כבר לא רלוונטית במסך החדש.
    // ---- היסטוריה: חיפוש וניקוי מופעלים מכפתורי הסרגל העליון ----
    var historySearchQuery by remember { mutableStateOf("") }
    var historyRefreshKey by remember { mutableStateOf(0) }
    var showHistoryClearConfirm by remember { mutableStateOf(false) }
    val historyHasItems = remember(historyRefreshKey, mode) { mode == AppMode.HISTORY && AppPrefs.getHistory(context).isNotEmpty() }

    LaunchedEffect(mode) {
        searchExpanded = false
        historySearchQuery = ""
    }

    // ---- ביטול פעולה (Undo) ----
    var undoBatch by remember { mutableStateOf<UndoBatch?>(null) }

    // ---- הרשאת התראות ----
    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // ---- ייצוא ההיסטוריה לקובץ CSV ----
    val historyExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { exportHistoryCsv(context, uri) }
                Toast.makeText(context, if (ok) "ההיסטוריה יוצאה לקובץ" else "הייצוא נכשל", Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // בפתיחה: אם נשאר מיון שלא הסתיים (האפליקציה נסגרה באמצע) - מציעים להמשיך.
    LaunchedEffect(Unit) {
        val pending = withContext(Dispatchers.IO) { AppPrefs.getPendingSort(context) }
        if (pending != null) pendingResume = pending
    }

    // כפתור/קיצור מהמסך הראשי - קפיצה ישירה למצב מבוקש.
    // מאפסים את הערך מיד אחרי הצריכה - אחרת לחיצה חוזרת על אותו קיצור-דרך
    // (אותה מחרוזת "RENAME"/"SORT" בדיוק) לא הייתה מפעילה את ה-LaunchedEffect
    // שוב, כי המפתח שלו לא היה משתנה, והקיצור היה נראה "לא עובד" בפעם השנייה.
    LaunchedEffect(initialModeExtra.value) {
        when (initialModeExtra.value) {
            "RENAME" -> mode = AppMode.RENAME
            "SORT" -> mode = AppMode.SORT
            "TAG" -> mode = AppMode.TAG
        }
        if (initialModeExtra.value != null) initialModeExtra.value = null
    }

    // ביטול אוטומטי של Undo אחרי 6 שניות
    LaunchedEffect(undoBatch?.id) {
        if (undoBatch != null) {
            delay(6000)
            undoBatch = null
        }
    }

    // כפתור חזור פיזי: אם בתוך מצב פעולה - חזור לבית. אם בבית - יציאה רגילה.
    BackHandler(enabled = mode != null) {
        mode = null
    }

    val renameFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            renameFolderUri = uri
            hasRenameFolder = true
            renameStatusText = ""
            renameFailures = emptyList()
            renameDone = false
            scope.launch {
                isScanningRename = true
                val result = withContext(Dispatchers.IO) {
                    scanRenameFolder(context, uri, underscoreToSpace, AppPrefs.getIgnoreList(context))
                }
                renameItems = result
                isScanningRename = false
                if (result.isEmpty()) { renameStatusText = "לא נמצאו קבצים בתבנית המתאימה"; renameStatusOk = false }
            }
        }
    }

    val sortRootPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            sortRootUri = uri
            hasSortRoot = true
        }
    }

    val sortFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            sortFolderUri = uri
            hasSortFolder = true
        }
    }

    val settingsRootPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            AppPrefs.setDefaultRoot(context, uri.toString())
        }
    }

    val fallbackDirPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            AppPrefs.setFallbackDir(context, uri.toString())
            fallbackDirUri = uri.toString()
        }
    }

    // סריקת תיקיית התיוג: טוען את רשימת האמנים המאושרים + תיקיות האמנים הקיימות
    // (מתיקיית האב הקבועה בהגדרות, אם יש) כדי לזהות אמנים שאינם "חשודים".
    fun refreshTag(uri: Uri) {
        if (isScanningTag) return
        scope.launch {
            isScanningTag = true
            tagProgress = 0 to 0
            try {
                val approved = withContext(Dispatchers.IO) {
                    AppPrefs.getApprovedArtists(context).map { normalizeName(it).lowercase() }.toSet()
                }
                approvedArtists = approved
                val known = withContext(Dispatchers.IO) { loadKnownArtists(context, AppPrefs.getDefaultRoot(context)) }
                knownArtists = known
                val result = withContext(Dispatchers.IO) {
                    scanTagFolder(context, uri, AppPrefs.getIgnoreList(context), known, approved) { done, total -> tagProgress = done to total }
                }
                tagItems = result.items
                tagAlreadyCount = result.alreadyTagged
            } finally {
                isScanningTag = false
            }
        }
    }

    val tagFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            tagFolderUri = uri
            hasTagFolder = true
            tagStatusText = ""
            tagFailures = emptyList()
            tagDone = false
            tagItems = emptyList()
            refreshTag(uri)
        }
    }

    // אם יש תיקיית אב קבועה בהגדרות - נטען אותה אוטומטית כשנכנסים למצב מיון
    LaunchedEffect(mode) {
        if (mode == AppMode.SORT && sortRootUri == null) {
            val saved = AppPrefs.getDefaultRoot(context)
            if (saved != null) {
                try {
                    val uri = Uri.parse(saved)
                    sortRootUri = uri
                    hasSortRoot = true
                } catch (e: Exception) { /* מתעלמים */ }
            }
        }
    }

    // סריקת מיון: משימה אחת פעילה בכל רגע. סריקה חדשה מבטלת את הקודמת, ורק הסריקה
    // האחרונה (לפי gen) רשאית לעדכן את המסך. בלי זה, סריקה שבוטלה באמצע (למשל כשתיקיית
    // האב הקבועה נטענת בזמן שהסריקה כבר רצה) השאירה את המסך "תקוע על סריקה" לצמיתות.
    val sortScan = remember { ScanHandle() }
    fun refreshSort(folder: Uri, root: Uri, forceRefresh: Boolean, reportEmpty: Boolean = false) {
        sortScan.job?.cancel()
        val myGen = ++sortScan.gen
        isScanningSort = true
        sortProgress = 0 to 0
        sortScan.job = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    scanSortFolder(context, folder, root, forceRefresh, AppPrefs.getIgnoreList(context)) { done, total ->
                        if (myGen == sortScan.gen) sortProgress = done to total
                    }
                }
                if (myGen == sortScan.gen) {
                    sortItems = result
                    if (reportEmpty && result.isEmpty()) {
                        sortStatusText = "לא נמצאו שירים עם התגית \"$SINGLES_WORD\" בתיקייה. ודא שהקבצים תויגו בשלב 1"
                        sortStatusOk = false
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (myGen == sortScan.gen) {
                    sortItems = emptyList()
                    sortStatusText = "הסריקה נכשלה: ${e.message ?: "שגיאה לא ידועה"}"
                    sortStatusOk = false
                }
            } finally {
                if (myGen == sortScan.gen) isScanningSort = false
            }
        }
    }

    // מריץ סריקה אוטומטית ברגע ששתי התיקיות (אב + מיון) נבחרו.
    LaunchedEffect(sortRootUri, sortFolderUri) {
        val root = sortRootUri
        val folder = sortFolderUri
        if (root != null && folder != null) {
            sortStatusText = ""
            sortFailures = emptyList()
            refreshSort(folder, root, false, reportEmpty = true)
        }
    }

    fun refreshRename(uri: Uri) {
        scope.launch {
            isScanningRename = true
            renameItems = withContext(Dispatchers.IO) {
                scanRenameFolder(context, uri, underscoreToSpace, AppPrefs.getIgnoreList(context))
            }
            isScanningRename = false
        }
    }

    // בכל כניסה חדשה למצב (למשל אחרי חזרה למסך הבית ושוב פנימה), מרעננים את
    // הרשימה מחדש - כדי למנוע מצב שבו רואים רשימה ישנה/לא מעודכנת אחרי פעולה.
    LaunchedEffect(mode) {
        if (mode == AppMode.RENAME && hasRenameFolder) {
            renameFolderUri?.let { refreshRename(it) }
        } else if (mode == AppMode.SORT && hasSortRoot && hasSortFolder) {
            val root = sortRootUri
            val folder = sortFolderUri
            if (root != null && folder != null) refreshSort(folder, root, true, reportEmpty = true)
        } else if (mode == AppMode.TAG && hasTagFolder) {
            tagFolderUri?.let { refreshTag(it) }
        }
    }

    // שינוי האופציה "המר קו תחתון לרווח" מרענן מיד את הרשימה אם כבר נבחרה תיקייה
    LaunchedEffect(underscoreToSpace) {
        if (hasRenameFolder) {
            renameFolderUri?.let { refreshRename(it) }
        }
    }

    // יוצאים ממצב מיון - מבטלים בחירה ממתינה של "המשך מיון".
    LaunchedEffect(mode) {
        if (mode != AppMode.SORT) resumeUris = null
    }

    // אחרי שהסריקה הסתיימה - מסמנים רק את הקבצים שנותרו מהמיון שהופסק.
    LaunchedEffect(sortItems, isScanningSort, resumeUris) {
        val wanted = resumeUris
        if (wanted != null && !isScanningSort && sortItems.isNotEmpty()) {
            var matched = 0
            sortItems.forEach { item ->
                val selected = item.documentFile.uri.toString() in wanted
                item.checked.value = selected
                if (selected) matched++
            }
            resumeUris = null
            sortStatusOk = matched > 0
            sortStatusText = if (matched > 0) "המשך מיון: נבחרו $matched קבצים שנותרו מהפעולה שהופסקה"
            else "כל הקבצים מהפעולה שהופסקה כבר הועברו"
        }
    }

    // ---- ביצוע שינוי שמות בפועל ----
    fun runRename(items: List<RenameItem>) {
        // חוסם התחלת פעולה נוספת כל עוד פעולה קודמת עדיין רצה.
        if (isOperationRunning) return
        scope.launch {
            var wl: PowerManager.WakeLock? = null
            try {
                isOperationRunning = true
                operationCanStop = false
                operationStopping = false
                operationTitle = "משנה שמות קבצים..."
                operationProgress = 0 to items.size
                OperationService.start(context, "משנה שמות קבצים...")

                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BatchRename:rename")
                wl?.acquire(5 * 60 * 1000L)

                renameProgress = 0 to items.size
                val folderUriForRun = renameFolderUri
                // מעדכנים את התראת ההתקדמות לכל היותר כ-20 פעמים לאורך הפעולה
                // (לא בכל קובץ בודד) - כדי לא להציף את NotificationManager בבאטץ' גדול.
                val notifyStep = maxOf(1, items.size / 20)
                val result = withContext(Dispatchers.IO) {
                    if (folderUriForRun != null) {
                        performRename(context, folderUriForRun, items) { done, total ->
                            renameProgress = done to total
                            operationProgress = done to total
                            if (done == total || done % notifyStep == 0) {
                                postProgressNotification(context, "משנה שמות קבצים...", done, total)
                            }
                        }
                    } else {
                        RenameRunResult(0, items.map { FailureDetail(it.oldName, "לא נבחרה תיקייה") }, emptyList())
                    }
                }
                cancelProgressNotification(context)
                renameFailures = result.failures
                renameStatusOk = result.failures.isEmpty()
                renameStatusText = "הושלם: ${result.successCount} הצליחו" + if (result.failures.isNotEmpty()) ", ${result.failures.size} נכשלו" else ""

                if (result.successCount > 0) {
                    renameDone = true
                    val uri = renameFolderUri
                    if (uri != null) {
                        undoBatch = UndoBatch(
                            id = System.currentTimeMillis(),
                            summary = "שונו שמות ל-${result.successCount} קבצים",
                            actions = result.renameRecords.map { (newName, oldName) -> UndoAction.Rename(uri, newName, oldName) },
                            onRefresh = { renameDone = false; refreshRename(uri) }
                        )
                    }
                }

                AppPrefs.addHistoryEntry(
                    context,
                    HistoryEntry(
                        "rename", result.successCount, result.failures.size, System.currentTimeMillis(),
                        details = renameFolderUri?.let { uri ->
                            result.renameRecords.map { (newName, oldName) ->
                                HistoryDetail("rename", oldName, newName, folderUri = uri.toString(), oldName = oldName, newName = newName)
                            }
                        } ?: emptyList()
                    )
                )
                postCompletionNotification(context, APP_NAME, "שינוי שמות הושלם: ${result.successCount} קבצים")

                if (result.successCount > 0) {
                    // לא מציגים שוב את הרשימה: ההיפוך סימטרי, וסריקה חוזרת הייתה מציעה
                    // להפוך את אותם קבצים בחזרה - וזה מבלבל. "סרוק שוב" זמין במסך.
                    renameItems = emptyList()
                } else {
                    renameFolderUri?.let { refreshRename(it) }
                }
            } finally {
                cancelProgressNotification(context)
                OperationService.stop(context)
                wl?.release()
                isOperationRunning = false
            }
        }
    }

    // ---- המתנה לבדיקות ההכנה שרצות ברקע מרגע הלחיצה ----
    // אם הן כבר הסתיימו (המצב הרגיל, בזמן שהמשתמש קורא את הסיכום) - חוזר מיד.
    // אחרת מציג חיווי "בודק קבצים..." במקום להשאיר את המסך ללא תגובה.
    suspend fun <T> awaitPrep(job: Deferred<T>): T? {
        if (!job.isCompleted) {
            operationTitle = "בודק קבצים..."
            operationProgress = 0 to 0
            isPreparing = true
        }
        return try {
            job.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            isPreparing = false
        }
    }

    fun continueAfterRenameDuplicateCheck(items: List<RenameItem>, prep: Deferred<Set<Uri>>) {
        scope.launch {
            val dupUris = awaitPrep(prep) ?: emptySet()
            if (dupUris.isNotEmpty()) {
                confirmStep = ConfirmStep.Duplicates(
                    entries = items.filter { it.documentFile.uri in dupUris }.map { DupEntry(it.documentFile.uri, it.oldName) },
                    onConfirm = { overwrite ->
                        confirmStep = null
                        val toRun = items.filter { it.documentFile.uri !in dupUris || it.documentFile.uri in overwrite }
                        if (toRun.isNotEmpty()) runRename(toRun)
                    }
                )
            } else {
                runRename(items)
            }
        }
    }

    fun afterRenamePreview(items: List<RenameItem>, prep: Deferred<Set<Uri>>) {
        if (items.size > BIG_BATCH_THRESHOLD) {
            confirmStep = ConfirmStep.BigBatch(items.size) {
                confirmStep = null
                continueAfterRenameDuplicateCheck(items, prep)
            }
        } else {
            continueAfterRenameDuplicateCheck(items, prep)
        }
    }

    // ---- מסך סיכום (Preview) לפני תחילת התהליך ----
    // הדיאלוג מוצג מיידית בלחיצה. בדיקת הכפילויות רצה במקביל ברקע, והתוצאה
    // מתעדכנת בדיאלוג כשהיא מוכנה (ונשמרת לשימוש בהמשך התהליך - בלי לחשב פעמיים).
    fun startRenameConfirmFlow(items: List<RenameItem>) {
        if (isOperationRunning || isPreparing) return
        val uri = renameFolderUri
        val prep: Deferred<Set<Uri>> = scope.async(Dispatchers.IO) {
            try {
                if (uri != null) findRenameDuplicateTargets(context, uri, items) else emptySet()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptySet()
            }
        }
        fun previewWith(dupCount: Int?): ConfirmStep.Preview =
            ConfirmStep.Preview(PreviewStats(totalFiles = items.size, newFoldersCount = 0, duplicatesCount = dupCount)) {
                confirmStep = null
                afterRenamePreview(items, prep)
            }
        val first = previewWith(null)
        confirmStep = first
        scope.launch {
            val count = try { prep.await().size } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            if (count != null && confirmStep === first) confirmStep = previewWith(count)
        }
    }

    // ---- ביצוע מיון בפועל ----
    fun runSort(items: List<SortItem>, root: Uri, folder: Uri) {
        // חוסם התחלת פעולה נוספת כל עוד פעולה קודמת עדיין רצה.
        if (isOperationRunning) return
        scope.launch {
            var wl: PowerManager.WakeLock? = null
            try {
                isOperationRunning = true
                cancelFlag.set(false)
                operationStopping = false
                operationCanStop = true
                operationTitle = "ממיין סינגלים..."
                operationProgress = 0 to items.size
                OperationService.start(context, "ממיין סינגלים...")

                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BatchRename:sort")
                wl?.acquire(10 * 60 * 1000L)

                sortProgress = 0 to items.size
                // שומרים את המיון לפני שמתחילים - אם האפליקציה תיסגר באמצע, אפשר יהיה להמשיך.
                withContext(Dispatchers.IO) {
                    AppPrefs.savePendingSort(context, root.toString(), folder.toString(), items.map { it.documentFile.uri.toString() })
                }
                val notifyStep = maxOf(1, items.size / 20)
                val result = withContext(Dispatchers.IO) {
                    performSort(context, root, items, pendingRouting, { cancelFlag.get() }) { done, total ->
                        sortProgress = done to total
                        operationProgress = done to total
                        if (done == total || done % notifyStep == 0) {
                            postProgressNotification(context, "ממיין סינגלים...", done, total)
                        }
                    }
                }
                // הגענו לסיום תקין (לא נקטע) - אין יותר מה להמשיך.
                AppPrefs.clearPendingSort(context)
                cancelProgressNotification(context)
                sortFailures = result.failures
                sortStatusOk = result.failures.isEmpty()
                sortStatusText = (if (result.stopped) "הופסק: ${result.successCount} הועברו מתוך ${items.size}" else "הושלם: ${result.successCount} הועברו") +
                    if (result.failures.isNotEmpty()) ", ${result.failures.size} נכשלו" else ""

                if (result.successCount > 0) {
                    undoBatch = UndoBatch(
                        id = System.currentTimeMillis(),
                        summary = "הועברו ${result.successCount} שירים",
                        actions = result.moveRecords.map { UndoAction.Move(it) },
                        onRefresh = { refreshSort(folder, root, true) }
                    )
                }

                // נתיב יעד מלא להצגה בהיסטוריה ("א / אמן / סינגלים") - עולים במעלה
                // עץ התיקיות עד תיקיית האב שנבחרה (או לכל היותר 3 רמות).
                // מחושב פעם אחת לכל תיקיית יעד (ב-IO) - לא לכל קובץ - כי כל שאילתת SAF איטית.
                val destPaths: Map<Uri, String> = withContext(Dispatchers.IO) {
                    val rootName = DocumentFile.fromTreeUri(context, root)?.name
                    result.moveRecords.map { it.destinationDir }.distinctBy { it.uri }.associate { dir ->
                        val names = mutableListOf<String>()
                        var cur: DocumentFile? = dir
                        while (cur != null && names.size < 3) {
                            val n = cur.name ?: break
                            if (n == rootName) break
                            names.add(n)
                            cur = cur.parentFile
                        }
                        dir.uri to names.reversed().joinToString(" / ").ifBlank { dir.name ?: "?" }
                    }
                }
                fun destPathOf(dir: DocumentFile): String = destPaths[dir.uri] ?: (dir.name ?: "?")

                AppPrefs.addHistoryEntry(
                    context,
                    HistoryEntry(
                        "sort", result.successCount, result.failures.size, System.currentTimeMillis(),
                        details = result.moveRecords.map { r ->
                            HistoryDetail(
                                "move", r.fileName, destPathOf(r.destinationDir),
                                destDirUri = r.destinationDir.uri.toString(),
                                originalParentUri = r.originalParent?.uri?.toString(),
                                originalName = r.originalName,
                                fileName = r.fileName
                            )
                        }.filter { it.originalParentUri != null }
                    )
                )
                postCompletionNotification(context, APP_NAME, "מיון סינגלים הושלם: ${result.successCount} שירים")

                // בדיקה האם תיקיית המקור של קבצים שהועברו נותרה ריקה לגמרי -
                // אם כן, מציעים למשתמש (ולא מוחקים אוטומטית) למחוק אותה. לעולם
                // לא בודקים/מציעים על תיקיית המיון שנבחרה במפורש (folder).
                if (result.successCount > 0) {
                    val emptyNow = withContext(Dispatchers.IO) {
                        result.moveRecords.mapNotNull { it.originalParent }
                            .distinctBy { it.uri }
                            .filter { it.uri != folder }
                            .filter { parent -> try { parent.listFiles().isEmpty() } catch (e: Exception) { false } }
                    }
                    if (emptyNow.isNotEmpty()) {
                        emptyFolderCandidates = emptyNow
                    }
                }

                refreshSort(folder, root, true)
            } finally {
                cancelProgressNotification(context)
                OperationService.stop(context)
                operationCanStop = false
                wl?.release()
                isOperationRunning = false
            }
        }
    }

    fun continueAfterSpaceCheck(items: List<SortItem>, root: Uri, folder: Uri, dupUris: Set<Uri>) {
        if (dupUris.isNotEmpty()) {
            confirmStep = ConfirmStep.Duplicates(
                entries = items.filter { it.documentFile.uri in dupUris }.map { DupEntry(it.documentFile.uri, it.fileName) },
                onConfirm = { overwrite ->
                    confirmStep = null
                    val toRun = items.filter { it.documentFile.uri !in dupUris || it.documentFile.uri in overwrite }
                    if (toRun.isNotEmpty()) runSort(toRun, root, folder)
                }
            )
        } else {
            runSort(items, root, folder)
        }
    }

    fun continueAfterBigBatch(items: List<SortItem>, root: Uri, folder: Uri, prep: Deferred<SortPrep>) {
        scope.launch {
            val p = awaitPrep(prep) ?: SortPrep(emptySet(), 0L)
            val totalBytes = p.totalBytes
            val stat = try { StatFs(Environment.getExternalStorageDirectory().path) } catch (e: Exception) { null }
            val availableBytes = stat?.availableBytes ?: Long.MAX_VALUE
            if (totalBytes > availableBytes) {
                confirmStep = ConfirmStep.LowSpace(
                    neededMb = totalBytes / (1024 * 1024),
                    availMb = availableBytes / (1024 * 1024),
                    proceed = {
                        confirmStep = null
                        continueAfterSpaceCheck(items, root, folder, p.dups)
                    }
                )
            } else {
                continueAfterSpaceCheck(items, root, folder, p.dups)
            }
        }
    }

    fun afterSortPreview(items: List<SortItem>, root: Uri, folder: Uri, prep: Deferred<SortPrep>) {
        if (items.size > BIG_BATCH_THRESHOLD) {
            confirmStep = ConfirmStep.BigBatch(items.size) {
                confirmStep = null
                continueAfterBigBatch(items, root, folder, prep)
            }
        } else {
            continueAfterBigBatch(items, root, folder, prep)
        }
    }

    // הדיאלוג הראשון מוצג מיידית; כפילויות וגודל כולל מחושבים ברקע במקביל.
    fun startSortConfirmFlow(items: List<SortItem>, root: Uri, folder: Uri) {
        if (isOperationRunning || isPreparing) return
        // תיקיית ברירת המחדל נטענת תמיד כשהוגדרה (גם כשהשליחה האוטומטית כבויה) -
        // כי אפשר לבחור אותה ידנית לשיר בודד.
        val fallback: DocumentFile? = fallbackDirUri?.let { raw ->
            try { DocumentFile.fromTreeUri(context, Uri.parse(raw)) } catch (e: Exception) { null }
        }
        val routing = SortRouting(fallback, useFallbackDir)
        pendingRouting = routing
        val newFolders = items.filter { it.willCreateFolder && it.route.value !is SortRoute.Existing && !resolveDest(it, routing).toFallback }
            .map { "${it.letter}/${it.artist}" }.distinct().size
        val prep: Deferred<SortPrep> = scope.async(Dispatchers.IO) {
            try {
                SortPrep(findDuplicateTargets(context, root, items, routing), sumFileSizes(items))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SortPrep(emptySet(), 0L)
            }
        }
        fun previewWith(dupCount: Int?): ConfirmStep.Preview =
            ConfirmStep.Preview(PreviewStats(totalFiles = items.size, newFoldersCount = newFolders, duplicatesCount = dupCount)) {
                confirmStep = null
                afterSortPreview(items, root, folder, prep)
            }
        val first = previewWith(null)
        confirmStep = first
        scope.launch {
            val count = try { prep.await().dups.size } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            if (count != null && confirmStep === first) confirmStep = previewWith(count)
        }
    }

    // ---- ביצוע תיוג בפועל ----
    fun runTag(items: List<TagItem>) {
        if (isOperationRunning) return
        val folderUriForRun = tagFolderUri ?: return
        scope.launch {
            var wl: PowerManager.WakeLock? = null
            try {
                isOperationRunning = true
                cancelFlag.set(false)
                operationStopping = false
                operationCanStop = true
                operationTitle = "מתייג קבצים..."
                operationProgress = 0 to items.size
                OperationService.start(context, "מתייג קבצים...")

                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BatchRename:tag")
                wl?.acquire(10 * 60 * 1000L)

                val notifyStep = maxOf(1, items.size / 20)
                val result = withContext(Dispatchers.IO) {
                    performTag(context, items, { cancelFlag.get() }) { done, total ->
                        operationProgress = done to total
                        if (done == total || done % notifyStep == 0) {
                            postProgressNotification(context, "מתייג קבצים...", done, total)
                        }
                    }
                }
                cancelProgressNotification(context)
                tagFailures = result.failures
                tagStatusOk = result.failures.isEmpty()
                tagStatusText = (if (result.stopped) "הופסק: ${result.successCount} תויגו מתוך ${items.size}" else "הושלם: ${result.successCount} תויגו") +
                    if (result.failures.isNotEmpty()) ", ${result.failures.size} נכשלו" else ""

                if (result.successCount > 0) {
                    tagDone = true
                    undoBatch = UndoBatch(
                        id = System.currentTimeMillis(),
                        summary = "תויגו ${result.successCount} קבצים",
                        actions = result.records.map { UndoAction.Tag(folderUriForRun, it.fileName, it.oldFrames) },
                        onRefresh = { tagDone = false; refreshTag(folderUriForRun) }
                    )
                }

                AppPrefs.addHistoryEntry(
                    context,
                    HistoryEntry(
                        "tag", result.successCount, result.failures.size, System.currentTimeMillis(),
                        details = result.records.map { r ->
                            HistoryDetail(
                                "tag", r.fileName, r.displayTo,
                                folderUri = folderUriForRun.toString(),
                                fileName = r.fileName,
                                oldFrames = r.oldFrames
                            )
                        }
                    )
                )
                postCompletionNotification(context, APP_NAME, "תיוג הושלם: ${result.successCount} קבצים")

                refreshTag(folderUriForRun)
            } finally {
                cancelProgressNotification(context)
                OperationService.stop(context)
                operationCanStop = false
                wl?.release()
                isOperationRunning = false
            }
        }
    }

    fun startTagConfirmFlow(items: List<TagItem>) {
        if (isOperationRunning || isPreparing) return
        confirmStep = ConfirmStep.Preview(
            PreviewStats(totalFiles = items.size, newFoldersCount = 0, duplicatesCount = 0, showDuplicates = false)
        ) {
            confirmStep = null
            if (items.size > BIG_BATCH_THRESHOLD) {
                confirmStep = ConfirmStep.BigBatch(items.size) {
                    confirmStep = null
                    runTag(items)
                }
            } else {
                runTag(items)
            }
        }
    }

    val renameCheckedCount = renameItems.count { it.checked.value }
    val sortCheckedCount = sortItems.count { it.checked.value }

    val filteredRename = remember(renameItems, renameQuery) {
        if (renameQuery.isBlank()) renameItems
        else renameItems.filter { it.oldName.contains(renameQuery, true) || it.newName.contains(renameQuery, true) }
    }
    val renameFilteredChecked = filteredRename.count { it.checked.value }
    val renameAllFilteredSelected = filteredRename.isNotEmpty() && renameFilteredChecked == filteredRename.size

    val filteredSort = remember(sortItems, sortQuery) {
        if (sortQuery.isBlank()) sortItems
        else sortItems.filter { it.fileName.contains(sortQuery, true) || it.artist.contains(sortQuery, true) }
    }
    val sortFilteredChecked = filteredSort.count { it.checked.value }
    val sortAllFilteredSelected = filteredSort.isNotEmpty() && sortFilteredChecked == filteredSort.size

    val tagCheckedCount = tagItems.count { it.checked.value }
    val filteredTag = remember(tagItems, tagQuery) {
        if (tagQuery.isBlank()) tagItems
        else tagItems.filter { it.fileName.contains(tagQuery, true) || it.artist.value.contains(tagQuery, true) }
    }
    val tagFilteredChecked = filteredTag.count { it.checked.value }
    val tagAllFilteredSelected = filteredTag.isNotEmpty() && tagFilteredChecked == filteredTag.size

    val groupedSort = remember(filteredSort) {
        val groups = filteredSort.groupBy { it.artist }
        groups.keys.sortedWith(
            compareByDescending<String> { artist -> groups[artist]!!.any { it.willCreateFolder } }.thenBy { it }
        ).map { artist -> artist to groups[artist]!!.sortedWith(compareBy({ !it.willCreateFolder }, { it.fileName })) }
    }

    Column(modifier = Modifier.fillMaxSize()) {

        // ---------- כותרת מודרנית: פינות תחתונות מעוגלות + צל ----------
        // כשיש רשימת תוצאות על המסך, הכותרת מצטמצמת כדי לפנות מקום לתוכן.
        val hasListShowing = (mode == AppMode.RENAME && renameItems.isNotEmpty()) || (mode == AppMode.SORT && sortItems.isNotEmpty()) ||
            (mode == AppMode.TAG && tagItems.isNotEmpty())
        val headerVPad = if (hasListShowing && !searchExpanded) 10.dp else 16.dp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 10.dp, shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp))
                .clip(RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp))
                .background(HeaderGradient)
                .padding(horizontal = 18.dp, vertical = headerVPad)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (mode != null) {
                            IconButton(onClick = { mode = null }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = "חזרה", tint = Color.White)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        } else {
                            Box(
                                modifier = Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Column {
                            Text(
                                when (mode) {
                                    AppMode.RENAME -> "שינוי שמות קבצים"
                                    AppMode.SORT -> "מיון סינגלים"
                                    AppMode.TAG -> "תיוג קבצי MP3"
                                    AppMode.TRANSLATE -> "תרגום שמות לעברית"
                                    AppMode.SETTINGS -> "הגדרות"
                                    AppMode.HISTORY -> "היסטוריית פעולות"
                                    null -> APP_NAME
                                },
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when (mode) {
                                AppMode.RENAME -> if (renameItems.isNotEmpty()) "${renameItems.size} קבצים" else null
                                AppMode.SORT -> if (sortItems.isNotEmpty()) "${sortItems.size} שירים" else null
                                AppMode.TAG -> if (tagItems.isNotEmpty()) "${tagItems.size} קבצים" else null
                                else -> null
                            }
                            if (subtitle != null && !hasListShowing) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.18f)) {
                                    Text(
                                        subtitle,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (mode == null) {
                            HeaderIconButton(Icons.Filled.History, "היסטוריה") { mode = AppMode.HISTORY }
                            HeaderIconButton(Icons.Filled.Settings, "הגדרות") { mode = AppMode.SETTINGS }
                        }
                        if ((mode == AppMode.RENAME && renameItems.isNotEmpty()) || (mode == AppMode.SORT && sortItems.isNotEmpty()) ||
                            (mode == AppMode.TAG && tagItems.isNotEmpty())
                        ) {
                            HeaderIconButton(Icons.Filled.Search, "חיפוש") { searchExpanded = !searchExpanded }
                        }
                        if (historyHasItems) {
                            HeaderIconButton(Icons.Filled.Search, "חיפוש בהיסטוריה") { searchExpanded = !searchExpanded }
                            HeaderIconButton(Icons.Filled.FileDownload, "ייצוא היסטוריה") {
                                historyExportLauncher.launch("היסטוריה_" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) + ".csv")
                            }
                            HeaderIconButton(Icons.Filled.DeleteSweep, "נקה היסטוריה") { showHistoryClearConfirm = true }
                        }
                        if (mode == AppMode.RENAME && hasRenameFolder) {
                            HeaderIconButton(Icons.Filled.FolderOpen, "החלף תיקייה") { renameFolderPicker.launch(null) }
                        }
                        if (mode == AppMode.TAG && hasTagFolder) {
                            HeaderIconButton(Icons.Filled.FolderOpen, "החלף תיקייה") { tagFolderPicker.launch(null) }
                        }
                        if (mode == AppMode.TRANSLATE) {
                            HeaderIconButton(Icons.Filled.FolderOpen, "החלף תיקייה") { translatePickRequest++ }
                        }
                        if (mode == AppMode.SORT && (hasSortRoot || hasSortFolder)) {
                            Box {
                                HeaderIconButton(Icons.Filled.FolderOpen, "החלף תיקייה") { folderMenuExpanded = true }
                                DropdownMenu(expanded = folderMenuExpanded, onDismissRequest = { folderMenuExpanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text("שנה תיקיית אב") },
                                        leadingIcon = { Icon(Icons.Filled.AccountTree, contentDescription = null) },
                                        onClick = { folderMenuExpanded = false; sortRootPicker.launch(null) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("שנה תיקיית מיון") },
                                        leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null) },
                                        onClick = { folderMenuExpanded = false; sortFolderPicker.launch(null) }
                                    )
                                }
                            }
                        }
                    }
                }

                // שורת חיפוש מורחבת בתוך הכותרת עצמה - נפתחת/נסגרת בלחיצה על כפתור החיפוש
                AnimatedVisibility(visible = searchExpanded) {
                    Column {
                        Spacer(modifier = Modifier.height(10.dp))
                        val (queryValue, onQueryChange, placeholder) = when (mode) {
                            AppMode.RENAME -> Triple(renameQuery, { s: String -> renameQuery = s }, "חפש קובץ...")
                            AppMode.SORT -> Triple(sortQuery, { s: String -> sortQuery = s }, "חפש שיר או אמן...")
                            AppMode.TAG -> Triple(tagQuery, { s: String -> tagQuery = s }, "חפש קובץ או אמן...")
                            AppMode.HISTORY -> Triple(historySearchQuery, { s: String -> historySearchQuery = s }, "חיפוש לפי שם קובץ בכל ההיסטוריה...")
                            else -> Triple("", { _: String -> }, "")
                        }
                        HeaderSearchField(queryValue, placeholder, onQueryChange)
                    }
                }
            }
        }

        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                val forward = initialState == null && targetState != null
                val backward = targetState == null && initialState != null
                when {
                    forward -> (slideInHorizontally(tween(260)) { w -> w / 4 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(220)) { w -> -w / 6 } + fadeOut(tween(180)))
                    backward -> (slideInHorizontally(tween(260)) { w -> -w / 4 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(220)) { w -> w / 6 } + fadeOut(tween(180)))
                    else -> fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                }
            },
            label = "modeTransition",
            modifier = Modifier.weight(1f)
        ) { targetMode ->
            val currentMode = targetMode // תמונת מצב קבועה לאורך כל האנימציה הנוכחית
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
            when (currentMode) {

                // ---------- מסך בית ----------
                null -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // קישוט רקע עדין שממלא את השטח הפנוי למטה, כדי שהמסך לא
                        // יישאר עם שטח ריק גדול מתחת לתוכן במסכים גבוהים.
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = colors.newChip.copy(alpha = if (colors.isDark) 0.35f else 0.55f),
                            modifier = Modifier.size(300.dp).align(Alignment.BottomCenter).offset(y = 90.dp, x = 60.dp)
                        )

                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(52.dp).clip(CircleShape).background(TileGradient),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_launcher_foreground),
                                        contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text("ברוך הבא", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("בחר פעולה כדי להתחיל", fontSize = 12.sp, color = colors.mutedText)
                                }
                            }

                            Spacer(modifier = Modifier.height(28.dp))
                            Text("פעולות זמינות", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.mutedText)
                            Spacer(modifier = Modifier.height(10.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ActionTile(
                                    icon = Icons.Filled.LocalOffer,
                                    title = "תיוג MP3",
                                    subtitle = "אמן, שיר, אלבום ושנה",
                                    gradient = Brush.linearGradient(listOf(PrimaryDark, Accent)),
                                    modifier = Modifier.weight(1f)
                                ) { mode = AppMode.TAG }

                                ActionTile(
                                    icon = Icons.Filled.DriveFileRenameOutline,
                                    title = "שינוי שמות",
                                    subtitle = "החלפת סדר בשמות קבצים",
                                    gradient = TileGradient,
                                    modifier = Modifier.weight(1f)
                                ) { mode = AppMode.RENAME }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ActionTile(
                                    icon = Icons.Filled.LibraryMusic,
                                    title = "מיון סינגלים",
                                    subtitle = "מיון שירים לפי תגיות",
                                    gradient = Brush.linearGradient(listOf(Accent, Primary)),
                                    modifier = Modifier.weight(1f)
                                ) { mode = AppMode.SORT }

                                ActionTile(
                                    icon = Icons.Filled.Translate,
                                    title = "תרגום שמות",
                                    subtitle = "מאנגלית לעברית",
                                    gradient = Brush.linearGradient(listOf(Primary, Accent)),
                                    modifier = Modifier.weight(1f)
                                ) { mode = AppMode.TRANSLATE }
                            }

                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }

                // ---------- מצב שינוי שמות ----------
                AppMode.RENAME -> {
                    if (!hasRenameFolder) {
                        EmptyFolderPrompt(
                            icon = Icons.Filled.FolderOpen,
                            title = "בחר תיקייה",
                            description = "בחר את התיקייה שבה נמצאים הקבצים לשינוי שם",
                            tip = "אפשר לבחור כל תיקייה שמכילה קבצים עם מקף (\" - \") בשם שלהם",
                            onClick = { renameFolderPicker.launch(null) }
                        )
                    } else {
                        RenameOptionsRow(
                            underscoreToSpace = underscoreToSpace,
                            onToggle = { underscoreToSpace = it }
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        if (isScanningRename) {
                            SkeletonScanningList("סורק קבצים בתיקייה...")
                        } else {
                            if (renameStatusText.isNotEmpty()) StatusBanner(renameStatusText, renameStatusOk)
                            if (renameFailures.isNotEmpty()) FailuresPanel(renameFailures)

                            if (renameItems.isNotEmpty()) {
                                SelectAllRow(renameFilteredChecked, filteredRename.size, renameAllFilteredSelected) {
                                    val newValue = !renameAllFilteredSelected
                                    filteredRename.forEach { it.checked.value = newValue }
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            when {
                                filteredRename.isEmpty() && renameItems.isNotEmpty() -> EmptyState(Icons.Filled.SearchOff, "אין תוצאות לחיפוש")
                                renameItems.isEmpty() && renameDone -> Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SuccessColor, modifier = Modifier.size(52.dp))
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("שינוי השמות הושלם", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    TextButton(onClick = { renameFolderUri?.let { refreshRename(it) } }) {
                                        Text("סרוק את התיקייה שוב", color = Primary, fontSize = 12.sp)
                                    }
                                }
                                renameItems.isEmpty() -> EmptyState(Icons.Filled.SearchOff, "לא נמצאו קבצים תואמים")
                                else -> LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(bottom = 18.dp)
                                ) {
                                    items(filteredRename) { item -> FileRenameCard(item, haptics) }
                                }
                            }
                        }
                    }
                }

                // ---------- מצב מיון סינגלים ----------
                AppMode.SORT -> {
                    if (!hasSortRoot || !hasSortFolder) {
                        if (!hasSortRoot) {
                            EmptyFolderPrompt(
                                icon = Icons.Filled.AccountTree,
                                title = "בחר תיקיית אב",
                                description = "התיקייה עם האותיות א׳ ב׳ ג׳ שבתוכן תיקיות האמנים",
                                buttonLabel = "בחר תיקיית אב",
                                tip = "תיקיית האב היא זו שבה כבר יש תיקיות לפי אותיות (א, ב, ג...) ובתוכן תיקיות האמנים",
                                badge = "שלב 1 מתוך 2",
                                onClick = { sortRootPicker.launch(null) }
                            )
                        } else {
                            EmptyFolderPrompt(
                                icon = Icons.Filled.LibraryMusic,
                                title = "בחר תיקיית מיון",
                                description = "התיקייה עם השירים שיש לסרוק ולמיין",
                                buttonLabel = "בחר תיקיית מיון",
                                tip = "אפשר לבחור כל תיקייה עם שירים שיש בתגיות שלהם את המילה \"$SINGLES_WORD\"",
                                badge = "שלב 2 מתוך 2",
                                onClick = { sortFolderPicker.launch(null) }
                            )
                        }
                    } else if (isScanningSort) {
                        SkeletonScanningList("סורק שירים ובודק תגיות... (${sortProgress.first}/${sortProgress.second})")
                    } else {
                        if (sortStatusText.isNotEmpty()) StatusBanner(sortStatusText, sortStatusOk)
                        if (sortFailures.isNotEmpty()) FailuresPanel(sortFailures)

                        if (sortItems.isNotEmpty()) {
                            SelectAllRow(sortFilteredChecked, filteredSort.size, sortAllFilteredSelected) {
                                val newValue = !sortAllFilteredSelected
                                filteredSort.forEach { it.checked.value = newValue }
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        when {
                            filteredSort.isEmpty() && sortItems.isNotEmpty() -> EmptyState(Icons.Filled.SearchOff, "אין תוצאות לחיפוש")
                            sortItems.isEmpty() -> EmptyState(Icons.Filled.SearchOff, "לא נמצאו שירים עם התגית \"$SINGLES_WORD\"")
                            else -> LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 18.dp)
                            ) {
                                groupedSort.forEach { (artist, songs) ->
                                    if (songs.size > 1) {
                                        item { GroupHeader(artist, songs.size) }
                                    }
                                    items(songs) { item ->
                                        SortCard(item, haptics, fallbackName, useFallbackDir) {
                                            destDialogItem = item
                                            artistRefs = null
                                            scope.launch {
                                                artistRefs = withContext(Dispatchers.IO) {
                                                    sortRootUri?.let { listArtistFolders(context, it) } ?: emptyList()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ---------- מצב תיוג MP3 ----------
                AppMode.TAG -> {
                    if (!hasTagFolder) {
                        EmptyFolderPrompt(
                            icon = Icons.Filled.LocalOffer,
                            title = "בחר תיקייה",
                            description = "התיקייה עם קבצי ה-MP3 ששמם בתבנית \"אמן - שיר\"",
                            tip = "התיוג כותב כותרת (השיר), אמן, אמן האלבום ואלבום בצורה \"אמן $SINGLES_WORD\". אחריו ממשיכים לשינוי שמות ולמיון",
                            onClick = { tagFolderPicker.launch(null) }
                        )
                    } else if (isScanningTag) {
                        SkeletonScanningList("סורק קבצים ובודק תגיות... (${tagProgress.first}/${tagProgress.second})")
                    } else {
                        val tagFinishedClean = tagItems.isEmpty() && tagDone && tagFailures.isEmpty()
                        if (tagStatusText.isNotEmpty() && !tagFinishedClean) StatusBanner(tagStatusText, tagStatusOk)
                        if (tagFailures.isNotEmpty()) FailuresPanel(tagFailures)

                        if (tagItems.isNotEmpty()) {
                            SelectAllRow(tagFilteredChecked, filteredTag.size, tagAllFilteredSelected) {
                                val newValue = !tagAllFilteredSelected
                                filteredTag.forEach { it.checked.value = newValue }
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            if (tagAlreadyCount > 0) {
                                Text(
                                    "$tagAlreadyCount קבצים כבר מתויגים ודולגו",
                                    fontSize = 11.sp, color = colors.mutedText, modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        when {
                            filteredTag.isEmpty() && tagItems.isNotEmpty() -> EmptyState(Icons.Filled.SearchOff, "אין תוצאות לחיפוש")
                            tagItems.isEmpty() && tagDone -> Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SuccessColor, modifier = Modifier.size(52.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(tagStatusText.ifBlank { "התיוג הושלם" }, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            tagItems.isEmpty() -> EmptyState(
                                if (tagAlreadyCount > 0) Icons.Filled.CheckCircle else Icons.Filled.SearchOff,
                                if (tagAlreadyCount > 0) "כל הקבצים ($tagAlreadyCount) כבר מתויגים" else "לא נמצאו קבצי MP3 בתבנית \"אמן - שיר\""
                            )
                            else -> LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 18.dp)
                            ) {
                                items(filteredTag) { item ->
                                    TagCard(
                                        item = item,
                                        haptics = haptics,
                                        suspicionOf = { a -> artistSuspicion(a, knownArtists, approvedArtists) },
                                        onApproveArtist = {
                                            val name = normalizeName(item.artist.value)
                                            approvedArtists = approvedArtists + name.lowercase()
                                            AppPrefs.setApprovedArtists(
                                                context,
                                                (AppPrefs.getApprovedArtists(context) + name).distinctBy { it.lowercase() }
                                            )
                                            item.checked.value = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // ---------- מצב תרגום שמות לעברית ----------
                AppMode.TRANSLATE -> {
                    TranslateScreen(pickRequest = translatePickRequest)
                }

                // ---------- מסך הגדרות ----------
                AppMode.SETTINGS -> {
                    SettingsScreen(
                        context = context,
                        themeModeState = themeModeState,
                        onPickDefaultRoot = { settingsRootPicker.launch(null) },
                        fallbackName = if (fallbackDirUri != null) fallbackName else null,
                        onPickFallbackDir = { fallbackDirPicker.launch(null) },
                        onClearFallbackDir = {
                            AppPrefs.setFallbackDir(context, null)
                            fallbackDirUri = null
                        }
                    )
                }

                // ---------- מסך היסטוריה ----------
                AppMode.HISTORY -> {
                    HistoryScreen(context = context, refreshKey = historyRefreshKey, searchQuery = historySearchQuery)
                }
            }
            }
        }

        // ---------- שורת ביטול (Undo) ----------
        AnimatedVisibility(visible = undoBatch != null) {
            val batch = undoBatch
            if (batch != null) {
                Surface(color = colors.cardBg, shadowElevation = 6.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(batch.summary, fontSize = 13.sp, color = colors.mutedText, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { performUndo(context, batch) }
                                batch.onRefresh()
                                undoBatch = null
                            }
                        }) {
                            Icon(Icons.Filled.Undo, contentDescription = null, tint = Primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("בטל", color = Primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // ---------- כפתור תחתון ----------
        val showConfirm = when (mode) {
            AppMode.RENAME -> hasRenameFolder && renameItems.isNotEmpty()
            AppMode.SORT -> hasSortRoot && hasSortFolder && sortItems.isNotEmpty()
            AppMode.TAG -> hasTagFolder && tagItems.isNotEmpty()
            else -> false
        }
        // כפתורי "המשך" בין השלבים: תיוג -> שינוי שמות -> מיון (אחד אחרי השני, לא אשף).
        val showContinue = (mode == AppMode.TAG && hasTagFolder && tagDone) ||
            (mode == AppMode.RENAME && hasRenameFolder && renameDone)
        AnimatedVisibility(visible = showConfirm || showContinue) {
            Surface(shadowElevation = 12.dp, color = colors.cardBg) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mode == AppMode.TAG && showContinue) {
                        ContinueButton("המשך לשינוי שמות", Icons.Filled.DriveFileRenameOutline, !isOperationRunning) {
                            renameFolderUri = tagFolderUri
                            hasRenameFolder = true
                            renameItems = emptyList()
                            renameStatusText = ""
                            renameFailures = emptyList()
                            renameDone = false
                            mode = AppMode.RENAME
                        }
                    } else if (mode == AppMode.RENAME && showContinue) {
                        ContinueButton("המשך למיון סינגלים", Icons.Filled.LibraryMusic, !isOperationRunning) {
                            sortFolderUri = renameFolderUri
                            hasSortFolder = true
                            sortItems = emptyList()
                            sortStatusText = ""
                            sortFailures = emptyList()
                            mode = AppMode.SORT
                        }
                    }
                    if (showConfirm) {
                        if (mode == AppMode.RENAME) {
                            ConfirmButton("אשר ורץ ($renameCheckedCount)", renameCheckedCount > 0 && !isOperationRunning) {
                                startRenameConfirmFlow(renameItems.filter { it.checked.value })
                            }
                        } else if (mode == AppMode.SORT) {
                            ConfirmButton("אשר והעבר ($sortCheckedCount)", sortCheckedCount > 0 && !isOperationRunning) {
                                val root = sortRootUri ?: return@ConfirmButton
                                val folder = sortFolderUri ?: return@ConfirmButton
                                startSortConfirmFlow(sortItems.filter { it.checked.value }, root, folder)
                            }
                        } else if (mode == AppMode.TAG) {
                            ConfirmButton("תייג ($tagCheckedCount)", tagCheckedCount > 0 && !isOperationRunning) {
                                startTagConfirmFlow(tagItems.filter { it.checked.value })
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------- דיאלוגי אישור (מנת גודל / שטח פנוי / כפילויות) ----------
    val step = confirmStep
    if (step != null) {
        when (step) {
            is ConfirmStep.Preview -> PreviewDashboardDialog(
                stats = step.stats,
                onDismiss = { confirmStep = null },
                onProceed = step.proceed
            )
            is ConfirmStep.BigBatch -> AlertDialog(
                onDismissRequest = { confirmStep = null },
                title = { Text("פעולה על כמות גדולה") },
                text = { Text("בחרת ${step.count} קבצים. זו פעולה בלתי הפיכה (אך ניתנת לביטול לזמן קצר לאחר הביצוע). להמשיך?") },
                confirmButton = { TextButton(onClick = step.proceed) { Text("המשך") } },
                dismissButton = { TextButton(onClick = { confirmStep = null }) { Text("ביטול") } }
            )
            is ConfirmStep.LowSpace -> AlertDialog(
                onDismissRequest = { confirmStep = null },
                title = { Text("שטח אחסון נמוך") },
                text = { Text("נדרשים כ-${step.neededMb}MB, פנויים במכשיר כ-${step.availMb}MB (הערכה). להמשיך בכל זאת?") },
                confirmButton = { TextButton(onClick = step.proceed) { Text("המשך") } },
                dismissButton = { TextButton(onClick = { confirmStep = null }) { Text("ביטול") } }
            )
            is ConfirmStep.Duplicates -> DuplicatesDialog(
                entries = step.entries,
                onDismiss = { confirmStep = null },
                onConfirm = step.onConfirm
            )
        }
    }

    // ---------- דיאלוג "תיקיות מקור התרוקנו" (אחרי מיון) ----------
    if (emptyFolderCandidates.isNotEmpty()) {
        EmptyFoldersDialog(
            folders = emptyFolderCandidates,
            onDismiss = { emptyFolderCandidates = emptyList() },
            onConfirmDelete = { toDelete ->
                scope.launch {
                    val deletedCount = withContext(Dispatchers.IO) {
                        toDelete.count { folder -> try { folder.delete() } catch (e: Exception) { false } }
                    }
                    emptyFolderCandidates = emptyList()
                    if (deletedCount > 0) {
                        sortStatusText = sortStatusText + " · $deletedCount תיקיות ריקות נמחקו"
                    }
                }
            }
        )
    }

    // ---------- אישור ניקוי היסטוריה (מופעל מכפתור הסרגל העליון) ----------
    if (showHistoryClearConfirm) {
        AlertDialog(
            onDismissRequest = { showHistoryClearConfirm = false },
            title = { Text("ניקוי היסטוריה") },
            text = { Text("למחוק את כל היסטוריית הפעולות? לא ניתן לבטל פעולה זו.") },
            confirmButton = {
                TextButton(onClick = {
                    AppPrefs.clearHistory(context)
                    showHistoryClearConfirm = false
                    searchExpanded = false
                    historySearchQuery = ""
                    historyRefreshKey++
                }) { Text("מחק", color = ErrorColor) }
            },
            dismissButton = { TextButton(onClick = { showHistoryClearConfirm = false }) { Text("ביטול") } }
        )
    }

    // ---------- הצעה להמשיך מיון שהופסק ----------
    val resume = pendingResume
    if (resume != null) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("מיון שלא הסתיים") },
            text = {
                Text(
                    "מיון של ${resume.total} קבצים (${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("he")).format(Date(resume.time))}) " +
                        "הופסק באמצע. להמשיך עם הקבצים שנותרו?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingResume = null
                    sortRootUri = Uri.parse(resume.rootUri)
                    sortFolderUri = Uri.parse(resume.folderUri)
                    hasSortRoot = true
                    hasSortFolder = true
                    sortItems = emptyList()
                    sortStatusText = ""
                    resumeUris = resume.uris
                    mode = AppMode.SORT
                }) { Text("המשך", color = Primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = {
                    AppPrefs.clearPendingSort(context)
                    pendingResume = null
                }) { Text("התעלם") }
            }
        )
    }

    // ---------- דיאלוג "פעולה מתבצעת" - חוסם את כל המסך כל עוד שינוי שמות
    // או מיון רצים בפועל, כדי שלא ניתן יהיה להתחיל פעולה נוספת במקביל ----
    if (isOperationRunning || isPreparing) {
        val onStopClick: () -> Unit = { operationStopping = true; cancelFlag.set(true) }
        OperationProgressDialog(
            title = operationTitle, progress = operationProgress,
            onStop = if (operationCanStop && isOperationRunning) onStopClick else null,
            stopping = operationStopping
        )
    }

    // ---------- דיאלוג בחירת יעד לשיר בודד במיון ----------
    destDialogItem?.let { target ->
        SortDestDialog(
            item = target, fallbackName = fallbackName, folders = artistRefs,
            onPick = { route -> target.route.value = route; destDialogItem = null },
            onPickExisting = { ref ->
                destDialogItem = null
                scope.launch {
                    val placeDirectly = withContext(Dispatchers.IO) {
                        val rootTree = sortRootUri?.let { DocumentFile.fromTreeUri(context, it) }
                        if (rootTree != null) {
                            try { resolveArtistPlacement(context, rootTree, ref.letter, ref.artist).placeDirectly } catch (e: Exception) { false }
                        } else false
                    }
                    target.route.value = SortRoute.Existing(ref.letter, ref.artist, placeDirectly)
                }
            },
            onDismiss = { destDialogItem = null }
        )
    }
}

// ==================== רכיבי UI כלליים ====================

// מסך סיכום גרפי לפני ביצוע - תמונת מצב של מה שעומד לקרות, מוצג ראשון בתור
// (לפני דיאלוגי "באטץ' גדול"/"שטח פנוי"/"כפילויות" הספציפיים), כדי שהמשתמש
// יראה תמונה מלאה לפני שמתחילים לשאול אותו שאלות נקודתיות.
@Composable
fun PreviewDashboardDialog(stats: PreviewStats, onDismiss: () -> Unit, onProceed: () -> Unit) {
    val colors = LocalAppColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = colors.cardBg, shadowElevation = 8.dp) {
            Column(modifier = Modifier.padding(22.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(TileGradient),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Insights, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("סיכום לפני ביצוע", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(modifier = Modifier.height(18.dp))

                PreviewStatRow(
                    icon = Icons.Filled.InsertDriveFile,
                    label = "קבצים ישפיעו",
                    value = "${stats.totalFiles}",
                    tint = Primary
                )
                if (stats.newFoldersCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    PreviewStatRow(
                        icon = Icons.Filled.CreateNewFolder,
                        label = "תיקיות חדשות ייווצרו",
                        value = "${stats.newFoldersCount}",
                        tint = Accent
                    )
                }
                if (stats.showDuplicates) {
                Spacer(modifier = Modifier.height(10.dp))
                val dupCount = stats.duplicatesCount
                if (dupCount == null) {
                    // הבדיקה רצה ברקע - הדיאלוג כבר מוצג והמשתמש יכול להמשיך
                    Surface(shape = RoundedCornerShape(14.dp), color = colors.newChip, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = Primary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("בודק כפילויות...", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        }
                    }
                } else {
                    PreviewStatRow(
                        icon = if (dupCount > 0) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                        label = if (dupCount > 0) "כפילויות זוהו בדרך" else "לא זוהו כפילויות",
                        value = if (dupCount > 0) "$dupCount" else "✓",
                        tint = if (dupCount > 0) colors.warnText else SuccessColor,
                        warn = dupCount > 0
                    )
                }
                }

                Spacer(modifier = Modifier.height(22.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("ביטול", color = colors.mutedText) }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = onProceed) { Text("אשר והמשך", color = Primary, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun PreviewStatRow(icon: ImageVector, label: String, value: String, tint: Color, warn: Boolean = false) {
    val colors = LocalAppColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (warn) colors.warnChip else colors.newChip,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = tint)
        }
    }
}

// דיאלוג כפילויות: בחירה לכל קובץ כפול בנפרד - מסומן = לדרוס את הקיים ביעד,
// לא מסומן = לדלג עליו. ברירת המחדל בטוחה (הכל מדולג), ויש כפתורים לבחירה גורפת.
@Composable
fun DuplicatesDialog(entries: List<DupEntry>, onDismiss: () -> Unit, onConfirm: (Set<Uri>) -> Unit) {
    val colors = LocalAppColors.current
    val overwrite = remember(entries) { mutableStateListOf<Boolean>().apply { addAll(entries.map { false }) } }
    val overwriteCount = overwrite.count { it }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = colors.cardBg, shadowElevation = 8.dp) {
            Column(modifier = Modifier.padding(22.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.warnChip),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = colors.warnText, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("נמצאו קבצים כפולים", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${entries.size} קבצים כבר קיימים ביעד", fontSize = 12.sp, color = colors.mutedText)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text("סמן את הקבצים שברצונך לדרוס. קבצים שלא יסומנו ידולגו.", fontSize = 12.sp, color = colors.mutedText)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { for (i in overwrite.indices) overwrite[i] = true }) {
                        Text("דרוס הכל", fontSize = 12.sp, color = Primary, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { for (i in overwrite.indices) overwrite[i] = false }) {
                        Text("דלג על הכל", fontSize = 12.sp, color = colors.mutedText, fontWeight = FontWeight.Bold)
                    }
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(entries) { index, entry ->
                        Surface(
                            onClick = { overwrite[index] = !overwrite[index] },
                            shape = RoundedCornerShape(12.dp),
                            color = if (overwrite[index]) colors.warnChip else colors.newChip,
                            border = BorderStroke(1.dp, Primary.copy(alpha = if (colors.isDark) 0.5f else 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = overwrite[index], onCheckedChange = { overwrite[index] = it }, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (overwrite[index]) "ידרוס את הקיים" else "ידולג",
                                        fontSize = 10.sp,
                                        color = if (overwrite[index]) colors.warnText else colors.mutedText,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("ביטול", color = colors.mutedText) }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = {
                        onConfirm(entries.filterIndexed { i, _ -> overwrite[i] }.map { it.uri }.toSet())
                    }) {
                        Text(
                            if (overwriteCount == 0) "המשך (דלג על כולם)" else "המשך (דריסה: $overwriteCount)",
                            color = Primary, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

// דיאלוג שמוצג מיד אחרי מיון, רק כאשר תיקיית מקור כלשהי התרוקנה לגמרי -
// מציע למחוק אותה (עם בחירה פרטנית), ולא מוחק שום דבר אוטומטית.
@Composable
fun EmptyFoldersDialog(folders: List<DocumentFile>, onDismiss: () -> Unit, onConfirmDelete: (List<DocumentFile>) -> Unit) {
    val colors = LocalAppColors.current
    val checkedStates = remember(folders) { folders.map { mutableStateOf(true) } }
    val selectedCount = checkedStates.count { it.value }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = colors.cardBg, shadowElevation = 8.dp) {
            Column(modifier = Modifier.padding(22.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.warnChip),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.FolderDelete, contentDescription = null, tint = colors.warnText, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("תיקיות מקור התרוקנו", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            if (folders.size == 1) "כל הקבצים הועברו ממנה" else "כל הקבצים הועברו מהן",
                            fontSize = 12.sp, color = colors.mutedText
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "לא נותר בהן אף קובץ. למחוק אותן?",
                    fontSize = 13.sp, color = colors.mutedText
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    folders.forEachIndexed { index, folder ->
                        Surface(
                            onClick = { checkedStates[index].value = !checkedStates[index].value },
                            shape = RoundedCornerShape(12.dp), color = colors.newChip
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checkedStates[index].value, onCheckedChange = { checkedStates[index].value = it })
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    folder.name ?: "תיקייה",
                                    fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "שים לב: קובץ שתיקיית המקור שלו נמחקה לא ניתן יהיה לשחזר יותר (גם לא דרך היסטוריה).",
                    fontSize = 11.sp, color = colors.warnText
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("לא עכשיו") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirmDelete(folders.filterIndexed { i, _ -> checkedStates[i].value }) },
                        enabled = selectedCount > 0
                    ) { Text("מחק ($selectedCount)") }
                }
            }
        }
    }
}

// דיאלוג "פעולה מתבצעת" - לא ניתן לסגירה (לא בלחיצה מחוץ לו, ולא בכפתור
// חזרה), כדי לחסום לגמרי כל אפשרות להתחיל פעולה נוספת עד שהנוכחית מסתיימת.
@Composable
fun OperationProgressDialog(title: String, progress: Pair<Int, Int>, onStop: (() -> Unit)? = null, stopping: Boolean = false) {
    val colors = LocalAppColors.current
    val (done, total) = progress
    val fraction = if (total > 0) done.toFloat() / total.toFloat() else 0f
    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(shape = RoundedCornerShape(24.dp), color = colors.cardBg, shadowElevation = 8.dp) {
            Column(
                modifier = Modifier.padding(26.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(56.dp).clip(CircleShape).background(TileGradient),
                    contentAlignment = Alignment.Center
                ) {
                    if (total > 0) {
                        CircularProgressIndicator(
                            progress = { fraction },
                            color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(32.dp)
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    if (total > 0) "$done מתוך $total" else "מתחיל...",
                    fontSize = 12.sp, color = colors.mutedText
                )
                Spacer(modifier = Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = Primary, trackColor = colors.newChip
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (onStop != null) {
                    TextButton(onClick = onStop, enabled = !stopping) {
                        Text(
                            if (stopping) "עוצר אחרי הקובץ הנוכחי..." else "עצור",
                            color = if (stopping) colors.mutedText else Primary, fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Text(
                        "אנא המתן עד לסיום - לא ניתן להתחיל פעולה נוספת בינתיים",
                        fontSize = 11.sp, color = colors.mutedText, textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun HeaderIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.padding(start = 4.dp).size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
            Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun ActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    gradient: Brush = TileGradient,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    // גובה נקבע לפי התוכן (ולא ריבוע קשיח) - כדי שהטקסט לעולם לא ייחתך גם
    // בגדלי גופן גדולים יותר (הגדרות נגישות) או שמות ארוכים יותר.
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = colors.cardBg, shadowElevation = 4.dp, modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.size(58.dp).clip(CircleShape).background(gradient), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, softWrap = true
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(subtitle, fontSize = 11.sp, color = colors.mutedText, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// מסך "ריק" מעוצב מחדש: אייקון-רקע ענק ועדין ממלא את השטח הפנוי (כדי שלא
// יישאר "שטח מת" ריק לגמרי כמו קודם), אווטאר בגרדיאנט, וכפתור פעולה בולט
// בצורת גלולה במקום כרטיס שורה שטוח. badge אופציונלי מציג "שלב X מתוך Y".
@Composable
fun EmptyFolderPrompt(
    icon: ImageVector,
    title: String,
    description: String,
    buttonLabel: String = "בחר תיקייה",
    tip: String? = null,
    badge: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(modifier = Modifier.fillMaxSize()) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.newChip.copy(alpha = if (colors.isDark) 0.5f else 0.7f),
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.BottomCenter)
                .offset(y = 70.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 30.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (badge != null) {
                Surface(shape = RoundedCornerShape(50), color = colors.newChip) {
                    Text(
                        badge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Primary
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
            }

            Box(
                modifier = Modifier
                    .size(92.dp)
                    .shadow(elevation = 10.dp, shape = CircleShape, ambientColor = Primary, spotColor = Primary)
                    .clip(CircleShape)
                    .background(TileGradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                description, fontSize = 13.sp, color = colors.mutedText, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 36.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))

            Surface(onClick = onClick, shape = RoundedCornerShape(50), color = Primary, shadowElevation = 6.dp) {
                Row(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(buttonLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            if (tip != null) {
                Spacer(modifier = Modifier.height(22.dp))
                Surface(shape = RoundedCornerShape(14.dp), color = colors.cardBg, shadowElevation = 1.dp, modifier = Modifier.padding(horizontal = 28.dp)) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = colors.warnText, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tip, fontSize = 11.sp, color = colors.mutedText)
                    }
                }
            }
        }
    }
}

// שדה חיפוש בתוך הכותרת הסגולה - ללא גובה קבוע (מונע חיתוך טקסט), טקסט לבן על רקע שקוף.
@Composable
fun HeaderSearchField(value: String, placeholder: String, onChange: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Surface(shape = RoundedCornerShape(14.dp), color = Color.White.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = Color.White),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.weight(1f).padding(vertical = 12.dp).focusRequester(focusRequester),
                decorationBox = { innerTextField ->
                    Box {
                        if (value.isEmpty()) {
                            Text(placeholder, fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
                        }
                        innerTextField()
                    }
                }
            )
            if (value.isNotEmpty()) {
                IconButton(onClick = { onChange("") }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "נקה", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

// אפשרות נוספת למצב שינוי שמות: המרת קו תחתון (_) לרווח בשם הקובץ.
@Composable
fun RenameOptionsRow(underscoreToSpace: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = LocalAppColors.current
    Surface(shape = RoundedCornerShape(14.dp), color = colors.cardBg, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.SpaceBar, contentDescription = null, tint = if (underscoreToSpace) Primary else colors.mutedText, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "המר קו תחתון ( _ ) לרווח",
                fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (underscoreToSpace) Primary else colors.mutedText,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = underscoreToSpace,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Primary)
            )
        }
    }
}

@Composable
fun SelectAllRow(checkedCount: Int, total: Int, allSelected: Boolean, onToggle: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onToggle, shape = RoundedCornerShape(50), color = if (allSelected) colors.oldChip else Primary,
            border = if (colors.isDark && allSelected) BorderStroke(1.dp, colors.mutedText.copy(alpha = 0.35f)) else null
        ) {
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (allSelected) Icons.Filled.RemoveDone else Icons.Filled.DoneAll,
                    contentDescription = null, tint = if (allSelected) colors.mutedText else Color.White, modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (allSelected) "בטל הכל" else "בחר הכל",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (allSelected) colors.mutedText else Color.White
                )
            }
        }
        Surface(shape = RoundedCornerShape(50), color = Primary) {
            Text("$checkedCount / $total", modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
fun ConfirmButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(16.dp),
        color = if (enabled) Primary else colors.mutedText.copy(alpha = 0.3f), modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, text: String) {
    val colors = LocalAppColors.current
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, contentDescription = null, tint = colors.mutedText, modifier = Modifier.size(52.dp))
        Spacer(modifier = Modifier.height(10.dp))
        Text(text, color = colors.mutedText, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
    }
}

// שורת מצב קומפקטית (אייקון מסתובב + טקסט) שמוצגת מעל רשימת השלדים בזמן סריקה.
@Composable
fun ScanningStatusRow(text: String) {
    val colors = LocalAppColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "scanIcon")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(1100, easing = LinearEasing)), label = "rotation"
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
        Icon(Icons.Filled.Autorenew, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation })
        Spacer(modifier = Modifier.width(8.dp))
        Text(text, color = colors.mutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

// כרטיס "שלד" בודד - מחקה את מבנה FileRenameCard/SortCard עם מלבנים אפורים
// פועמים, במקום ספינר יחיד באמצע המסך. נותן תחושת מהירות וקונקרטיות.
@Composable
fun SkeletonCard() {
    val colors = LocalAppColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "skeletonPulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.35f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(animation = tween(750, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    Surface(shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(colors.mutedText.copy(alpha = alpha * 0.3f)))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.fillMaxWidth(0.68f).height(11.dp).clip(RoundedCornerShape(4.dp)).background(colors.mutedText.copy(alpha = alpha * 0.25f)))
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth(0.48f).height(11.dp).clip(RoundedCornerShape(4.dp)).background(colors.mutedText.copy(alpha = alpha * 0.22f)))
            }
        }
    }
}

// הרשימה המלאה שמוצגת בזמן סריקה - שורת סטטוס + כמה כרטיסי שלד.
@Composable
fun SkeletonScanningList(text: String) {
    Column(modifier = Modifier.fillMaxSize()) {
        ScanningStatusRow(text)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(7) { SkeletonCard() }
        }
    }
}

@Composable
fun AnimatedStatusIcon(ok: Boolean) {
    val scale = remember { Animatable(0f) }
    LaunchedEffect(Unit) { scale.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) }
    Icon(
        if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
        contentDescription = null,
        tint = if (ok) SuccessColor else ErrorColor,
        modifier = Modifier.size(18.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }
    )
}

@Composable
fun StatusBanner(text: String, ok: Boolean) {
    val colors = LocalAppColors.current
    Row(modifier = Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedStatusIcon(ok)
        Spacer(modifier = Modifier.width(6.dp))
        Text(text, fontSize = 13.sp, color = colors.mutedText)
    }
}

@Composable
fun FailuresPanel(failures: List<FailureDetail>) {
    var expanded by remember { mutableStateOf(false) }
    val colors = LocalAppColors.current
    Surface(shape = RoundedCornerShape(12.dp), color = colors.warnChip, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${failures.size} קבצים נכשלו - הצג פירוט", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.warnText)
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null, tint = colors.warnText, modifier = Modifier.size(18.dp)
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                failures.forEach { f ->
                    Text("• ${f.fileName}: ${f.reason}", fontSize = 11.sp, color = colors.warnText, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }
    }
}

@Composable
fun GroupHeader(artist: String, count: Int) {
    val colors = LocalAppColors.current
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Person, contentDescription = null, tint = colors.mutedText, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("$artist ($count שירים)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.mutedText)
    }
}

@Composable
fun FileRenameCard(item: RenameItem, haptics: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    val colors = LocalAppColors.current
    Surface(
        onClick = { item.checked.value = !item.checked.value; haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
        shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = item.checked.value, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Primary, uncheckedColor = colors.mutedText, checkmarkColor = Color.White))
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                // שמות מלאים (בלי חיתוך), באותו אופן כמו נתיב היעד בכרטיס המיון.
                NameRow("לפני", item.oldName, false, maxLines = Int.MAX_VALUE, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(3.dp))
                NameRow("אחרי", item.newName, true, maxLines = Int.MAX_VALUE, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun SortCard(
    item: SortItem,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
    fallbackName: String?,
    fallbackByDefault: Boolean,
    onChangeDest: () -> Unit
) {
    val colors = LocalAppColors.current
    val route = item.route.value
    val manual = route != null
    // יעד "תיקיית ברירת מחדל": נבחר ידנית, או אוטומטית לאמן בלי תיקייה כשהמתג דלוק
    val toFallback = fallbackName != null &&
        (route is SortRoute.Fallback || (route == null && fallbackByDefault && item.willCreateFolder))
    val existing = route as? SortRoute.Existing
    val destText = when {
        toFallback -> "$fallbackName / ${item.fileName}"
        existing != null -> "${existing.letter} / ${existing.artist} / " + (if (existing.placeDirectly) "" else "$SINGLES_WORD / ") + item.fileName
        else -> item.destDisplay
    }
    Surface(
        onClick = { item.checked.value = !item.checked.value; haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
        shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Row(modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = item.checked.value, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Primary, uncheckedColor = colors.mutedText, checkmarkColor = Color.White))
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                NameRow("קובץ", item.fileName, false)
                Spacer(modifier = Modifier.height(3.dp))
                NameRow("יעד", destText, true, maxLines = Int.MAX_VALUE, fontSize = 12.sp)
                if (toFallback || existing != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = colors.newChip) {
                        Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.FolderSpecial, contentDescription = null, tint = Primary, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                when {
                                    toFallback && manual -> "נבחר ידנית: יישלח ל-$fallbackName"
                                    toFallback && item.artistFolderMissing -> "אין תיקיית אמן - יישלח ל-$fallbackName"
                                    toFallback -> "אין תיקיית סינגלים - יישלח ל-$fallbackName"
                                    else -> "נבחר ידנית: אמן קיים"
                                },
                                fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Primary
                            )
                        }
                    }
                } else if (item.willCreateFolder) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = colors.warnChip) {
                        Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = colors.warnText, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("תיקייה חדשה תיווצר", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.warnText)
                        }
                    }
                }
            }
            IconButton(onClick = onChangeDest, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Edit, contentDescription = "שנה יעד", tint = if (manual) Primary else colors.mutedText, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// דיאלוג בחירת יעד לשיר בודד: ברירת מחדל / תיקיית ברירת המחדל / תיקייה חדשה / אמן קיים (עם חיפוש).
@Composable
fun SortDestDialog(
    item: SortItem,
    fallbackName: String?,
    folders: List<ArtistFolderRef>?,
    onPick: (SortRoute?) -> Unit,
    onPickExisting: (ArtistFolderRef) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val current = item.route.value
    val filtered = remember(folders, query) {
        val q = query.trim()
        (folders ?: emptyList()).filter { q.isEmpty() || it.artist.contains(q, ignoreCase = true) }.take(80)
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = colors.cardBg, shadowElevation = 8.dp) {
            Column(modifier = Modifier.padding(18.dp).fillMaxWidth()) {
                Text("יעד לשיר", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text(item.fileName, fontSize = 12.sp, color = colors.mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(10.dp))
                DestOptionRow(Icons.Filled.Refresh, "לפי ההגדרות", "ברירת המחדל לשיר הזה", current == null) { onPick(null) }
                if (fallbackName != null) {
                    DestOptionRow(Icons.Filled.FolderSpecial, "שלח ל-$fallbackName", null, current is SortRoute.Fallback) { onPick(SortRoute.Fallback) }
                }
                if (item.willCreateFolder) {
                    DestOptionRow(
                        Icons.Filled.CreateNewFolder,
                        if (item.artistFolderMissing) "צור תיקייה חדשה לאמן" else "צור תיקיית סינגלים",
                        item.artist,
                        current is SortRoute.CreateNew
                    ) { onPick(SortRoute.CreateNew) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("חפש אמן קיים...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (folders == null) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("טוען תיקיות אמנים...", fontSize = 12.sp, color = colors.mutedText)
                    }
                } else if (filtered.isEmpty()) {
                    Text("לא נמצאו תיקיות אמנים", fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.padding(12.dp))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(filtered) { ref ->
                            val selected = current is SortRoute.Existing && current.letter == ref.letter && current.artist == ref.artist
                            DestOptionRow(Icons.Filled.Folder, ref.artist, ref.letter, selected) { onPickExisting(ref) }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("סגור") }
                }
            }
        }
    }
}

@Composable
private fun DestOptionRow(icon: ImageVector, label: String, sub: String?, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Surface(
        onClick = onClick, shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.newChip else Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub != null) Text(sub, fontSize = 11.sp, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun NameRow(label: String, name: String, isNew: Boolean, maxLines: Int = 2, fontSize: androidx.compose.ui.unit.TextUnit = 14.sp) {
    val colors = LocalAppColors.current
    Row(verticalAlignment = Alignment.Top) {
        Surface(shape = RoundedCornerShape(6.dp), color = if (isNew) colors.newChip else colors.oldChip, modifier = Modifier.padding(top = 1.dp)) {
            Text(
                label, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isNew) Primary else colors.mutedText
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            name, fontSize = fontSize, fontWeight = if (isNew) FontWeight.Bold else FontWeight.Normal,
            color = if (isNew) Primary else colors.mutedText, maxLines = maxLines,
            overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Visible else TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

// כרטיס תיוג: שם הקובץ, שדות אמן/שיר הניתנים לעריכה, האלבום שייכתב, ותג אזהרה
// כשהשם נראה כמו כמה אמנים (עם כפתור "זה אמן אחד" ששומר אותו ברשימת המאושרים).
@Composable
fun TagCard(
    item: TagItem,
    haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
    suspicionOf: (String) -> String?,
    onApproveArtist: () -> Unit
) {
    val colors = LocalAppColors.current
    var editing by remember(item) { mutableStateOf(false) }
    val artist = normalizeName(item.artist.value)
    val title = normalizeName(item.title.value)
    val reason = item.formatIssue ?: suspicionOf(artist)
    Surface(
        onClick = { item.checked.value = !item.checked.value; haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
        shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
            Checkbox(
                checked = item.checked.value, onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = Primary, uncheckedColor = colors.mutedText, checkmarkColor = Color.White)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f).padding(top = 2.dp)) {
                // שם הקובץ - ממנו נגזרים האמן והשיר
                Text(item.fileName, fontSize = 11.sp, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(6.dp))
                if (editing) {
                    EditableNameRow("אמן", item.artist)
                    Spacer(modifier = Modifier.height(4.dp))
                    EditableNameRow("שיר", item.title)
                    Spacer(modifier = Modifier.height(6.dp))
                } else {
                    TagFieldLine("כותרת", title, item.current.title)
                    TagFieldLine("אמן", artist, item.current.artist)
                }
                if (splitArtistParts(artist).names.size >= 2) {
                    AlbumPickerLine(item, artist)
                } else {
                    TagFieldLine("אלבום", tagAlbumFor(artist), item.current.album)
                }
                TagFieldLine("שנה", tagYearNow(), item.current.year)
                if (reason != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(6.dp), color = colors.warnChip) {
                            Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = colors.warnText, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(reason, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.warnText)
                            }
                        }
                        if (item.formatIssue == null) {
                            TextButton(onClick = onApproveArtist, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                Text("זה אמן אחד", fontSize = 11.sp, color = Primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            IconButton(onClick = { editing = !editing }, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (editing) Icons.Filled.Check else Icons.Filled.Edit,
                    contentDescription = if (editing) "סיום עריכה" else "ערוך",
                    tint = if (editing) Primary else colors.mutedText, modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// שורת שדה בכרטיס התיוג: תווית, הערך שייכתב, ומתחתיו (אם יש ושונה) מה שהיה קודם בקובץ.
@Composable
private fun TagFieldLine(label: String, newValue: String, oldValue: String?) {
    val colors = LocalAppColors.current
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 1.dp)) {
        Text(label, fontSize = 11.sp, color = colors.mutedText, modifier = Modifier.width(44.dp).padding(top = 1.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(newValue, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Primary)
            if (oldValue != null && oldValue != newValue) {
                Text("היה: $oldValue", fontSize = 10.sp, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// שורת אלבום כשיש כמה אמנים: כל שם וגם "סינגלים" הם מילים שנלחצות (כמו קישור).
// מילה מסומנת = תיכתב באלבום; לחיצה נוספת מסירה אותה. נשאר תמיד לפחות אמן אחד.
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AlbumPickerLine(item: TagItem, artist: String) {
    val colors = LocalAppColors.current
    val parts = splitArtistParts(artist)
    val off = item.albumOff.value.filter { it in parts.names }.toSet()
    val singlesOn = item.albumSingles.value
    val album = tagAlbumFor(artist, off, singlesOn)

    @Composable
    fun Pick(label: String, on: Boolean, onClick: () -> Unit) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (on) Primary else colors.mutedText.copy(alpha = 0.7f),
            textDecoration = if (on) androidx.compose.ui.text.style.TextDecoration.Underline
                else androidx.compose.ui.text.style.TextDecoration.LineThrough,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 3.dp, vertical = 2.dp)
        )
    }

    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 1.dp)) {
        Text("אלבום", fontSize = 11.sp, color = colors.mutedText, modifier = Modifier.width(44.dp).padding(top = 3.dp))
        Column(modifier = Modifier.weight(1f)) {
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                parts.names.forEachIndexed { i, name ->
                    if (i > 0) {
                        Text(parts.seps[i - 1], fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.padding(top = 3.dp))
                    }
                    val on = name !in off
                    Pick(name, on) {
                        val newOff = if (on) off + name else off - name
                        // לא מאפשרים להסיר את כל האמנים
                        if (parts.names.any { it !in newOff }) item.albumOff.value = newOff
                    }
                }
                Pick(SINGLES_WORD, singlesOn) { item.albumSingles.value = !singlesOn }
            }
            Text("ייכתב: $album", fontSize = 10.sp, color = colors.mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!singlesOn) {
                Text(
                    "בלי \"$SINGLES_WORD\" המיון לא יזהה את הקובץ",
                    fontSize = 10.sp, color = colors.warnText, fontWeight = FontWeight.Bold
                )
            }
            val old = item.current.album
            if (old != null && old != album) {
                Text("היה: $old", fontSize = 10.sp, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun EditableNameRow(label: String, state: MutableState<String>) {
    val colors = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(6.dp), color = colors.oldChip) {
            Text(
                label, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.mutedText
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        BasicTextField(
            value = state.value,
            onValueChange = { state.value = it },
            textStyle = androidx.compose.ui.text.TextStyle(
                fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (colors.isDark) Color.White else Color.Black
            ),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.oldChip.copy(alpha = 0.6f))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

// כפתור משני ("המשך לשלב הבא") - מתחת/מעל כפתור האישור הראשי.
@Composable
fun ContinueButton(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(16.dp),
        color = if (enabled) Primary else colors.mutedText.copy(alpha = 0.3f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
    }
}

// ==================== מסך הגדרות ====================
@Composable
fun SettingsScreen(
    context: Context,
    themeModeState: MutableState<String>,
    onPickDefaultRoot: () -> Unit,
    fallbackName: String?,
    onPickFallbackDir: () -> Unit,
    onClearFallbackDir: () -> Unit
) {
    val colors = LocalAppColors.current
    val defaultRoot = AppPrefs.getDefaultRoot(context)
    val defaultRootName = remember(defaultRoot) {
        defaultRoot?.let { raw ->
            try { DocumentFile.fromTreeUri(context, Uri.parse(raw))?.name } catch (e: Exception) { null }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 48.dp)
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Text("הגדרות", fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text(
            "כאן קובעים איך האפליקציה מסדרת את הקבצים שלך",
            fontSize = 15.sp,
            color = colors.mutedText,
            modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(modifier = Modifier.height(32.dp))

        SettingsSection(title = "תיקיות", description = "לאן הקבצים נשמרים אחרי המיון") {
            SettingsCard {
                SettingsItem(
                    icon = Icons.Filled.AccountTree,
                    title = "תיקיית הבסיס",
                    subtitle = "נפתחת אוטומטית בכל מיון של סינגלים",
                    value = defaultRootName ?: if (defaultRoot == null) "לא נבחרה" else "נבחרה",
                    onClick = onPickDefaultRoot
                )
                SettingsDivider()
                SettingsItem(
                    icon = Icons.Filled.FolderSpecial,
                    title = "תיקייה לאמנים בלי תיקייה",
                    subtitle = "שירים של אמנים שאין להם תיקייה יישמרו כאן",
                    value = fallbackName ?: "לא נבחרה",
                    onClick = onPickFallbackDir,
                    onClear = if (fallbackName != null) onClearFallbackDir else null
                )
            }
        }

        SettingsSection(
            title = "אמנים מאושרים",
            description = "שמות של אמן אחד שמכילים מילה נוספת, למשל ארי וויס. הם לא יסומנו כחשודים בתיוג"
        ) {
            ApprovedArtistsSection(context)
        }

        SettingsSection(
            title = "קבצים שמתעלמים מהם",
            description = "קבצים ששמם מכיל אחת מהמילים האלה ידולגו בכל סריקה"
        ) {
            IgnoreListSection(context)
        }

        SettingsSection(title = "ניקוי", description = "מה קורה לתיקיות שהתרוקנו") {
            AutoCleanupSection(context)
        }

        StorageStatsSection(context)
        Spacer(modifier = Modifier.height(32.dp))

        SettingsSection(title = "מראה", description = "בחרי את המראה שנוח לך") {
            SettingsCard {
                ThemeSelector(context = context, themeModeState = themeModeState)
            }
        }
    }
}

// כותרת של קבוצת הגדרות: כותרת גדולה, תיאור קצר ואז התוכן
@Composable
private fun SettingsSection(
    title: String,
    description: String?,
    content: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        if (description != null) {
            Text(
                description,
                fontSize = 13.sp,
                color = colors.mutedText,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        content()
    }
    Spacer(modifier = Modifier.height(32.dp))
}

// כרטיס מעוגל שמכיל שורות
@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val colors = LocalAppColors.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.cardBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) { content() }
    }
}

// שורה לחיצה: אייקון, כותרת, תיאור, ערך נוכחי וחץ (או כפתור הסרה)
@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: String?,
    onClick: () -> Unit,
    onClear: (() -> Unit)? = null
) {
    val colors = LocalAppColors.current
    Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(3.dp))
                Text(subtitle, fontSize = 13.sp, color = colors.mutedText, lineHeight = 18.sp)
                if (value != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        value,
                        fontSize = 13.sp,
                        color = Primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (onClear != null) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Close, contentDescription = "הסר", tint = colors.mutedText)
                }
            } else {
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = colors.mutedText)
            }
        }
    }
}

// קו מפריד שמתחיל אחרי האייקון
@Composable
private fun SettingsDivider() {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 80.dp, end = 18.dp)
            .height(1.dp)
            .background(colors.newChip)
    )
}

// בחירת ערכת נושא: שלושה כפתורים גדולים באותה שורה
@Composable
private fun ThemeSelector(context: Context, themeModeState: MutableState<String>) {
    val colors = LocalAppColors.current
    val options = listOf("system" to "אוטומטי", "light" to "בהיר", "dark" to "כהה")
    Row(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val key = option.first
            val label = option.second
            val selected = themeModeState.value == key
            Surface(
                onClick = {
                    themeModeState.value = key
                    AppPrefs.setThemeMode(context, key)
                },
                shape = RoundedCornerShape(18.dp),
                color = if (selected) Primary else colors.newChip,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color.White else colors.mutedText
                    )
                }
            }
        }
    }
}

// תצוגת אחסון חיה: נפח פנוי במכשיר מול הנפח הכולל, ומספר הקבצים שטופלו
// לאחרונה (לפי ההיסטוריה השמורה) - חיווי גרפי פשוט ומהיר לקריאה.
@Composable
fun StorageStatsSection(context: Context) {
    val colors = LocalAppColors.current
    val stats = remember {
        try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            Triple(stat.totalBytes, stat.availableBytes, stat.totalBytes - stat.availableBytes)
        } catch (e: Exception) {
            null
        }
    }
    val historyCount = remember { AppPrefs.getHistory(context).sumOf { it.count } }

    // כרטיס זיכרון חיצוני (microSD) - אם קיים כזה במכשיר. getExternalFilesDirs
    // מחזיר את כל כרטיסי האחסון החיצוניים (אינדקס 0 הוא תמיד האחסון הפנימי
    // המשותף), ו-isExternalStorageRemovable מזהה איזה מהם בפועל כרטיס נשלף.
    val sdStats = remember {
        try {
            context.getExternalFilesDirs(null)
                .drop(1)
                .filterNotNull()
                .firstOrNull { dir -> try { Environment.isExternalStorageRemovable(dir) } catch (e: Exception) { false } }
                ?.let { dir ->
                    val stat = StatFs(dir.path)
                    Triple(stat.totalBytes, stat.availableBytes, stat.totalBytes - stat.availableBytes)
                }
        } catch (e: Exception) {
            null
        }
    }

    SectionHeader(Icons.Filled.Storage, "אחסון במכשיר")
    Spacer(modifier = Modifier.height(8.dp))

    if (stats != null) {
        val (total, available, used) = stats
        val usedFraction = if (total > 0) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

        // שני כרטיסים נפרדים - "תפוס" ו"פנוי" - כדי שהמספרים יהיו ברורים
        // במבט חטוף, ולא רק כטקסט רציף אחד ("X פנויים מתוך Y").
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StorageStatCard(
                icon = Icons.Filled.Storage,
                label = "תפוס",
                value = formatBytes(used),
                tint = if (usedFraction > 0.9f) ErrorColor else Primary,
                modifier = Modifier.weight(1f)
            )
            StorageStatCard(
                icon = Icons.Filled.FolderOpen,
                label = "פנוי",
                value = formatBytes(available),
                tint = colors.mutedText,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "סה\"כ ${formatBytes(total)}",
                        fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.weight(1f)
                    )
                    Text("${(usedFraction * 100).toInt()}% בשימוש", fontSize = 11.sp, color = colors.mutedText)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(colors.newChip)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(usedFraction)
                            .clip(RoundedCornerShape(50))
                            .background(if (usedFraction > 0.9f) ErrorColor else Primary)
                    )
                }
                if (historyCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("$historyCount קבצים טופלו לאחרונה (ב-$MAX_HISTORY_ENTRIES הפעולות האחרונות)", fontSize = 11.sp, color = colors.mutedText)
                }
            }
        }
    } else {
        Surface(shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Text("לא ניתן לקרוא נתוני אחסון", fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.padding(14.dp))
        }
    }

    Spacer(modifier = Modifier.height(20.dp))
    SectionHeader(Icons.Filled.SdCard, "כרטיס זיכרון חיצוני")
    Spacer(modifier = Modifier.height(8.dp))

    if (sdStats != null) {
        val (sdTotal, sdAvailable, sdUsed) = sdStats
        val sdUsedFraction = if (sdTotal > 0) (sdUsed.toFloat() / sdTotal.toFloat()).coerceIn(0f, 1f) else 0f

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StorageStatCard(
                icon = Icons.Filled.SdCard,
                label = "תפוס",
                value = formatBytes(sdUsed),
                tint = if (sdUsedFraction > 0.9f) ErrorColor else Primary,
                modifier = Modifier.weight(1f)
            )
            StorageStatCard(
                icon = Icons.Filled.FolderOpen,
                label = "פנוי",
                value = formatBytes(sdAvailable),
                tint = colors.mutedText,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "סה\"כ ${formatBytes(sdTotal)}",
                        fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.weight(1f)
                    )
                    Text("${(sdUsedFraction * 100).toInt()}% בשימוש", fontSize = 11.sp, color = colors.mutedText)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(colors.newChip)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(sdUsedFraction)
                            .clip(RoundedCornerShape(50))
                            .background(if (sdUsedFraction > 0.9f) ErrorColor else Primary)
                    )
                }
            }
        }
    } else {
        Surface(shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Text("לא זוהה כרטיס זיכרון חיצוני במכשיר", fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.padding(14.dp))
        }
    }
}

// כרטיס קטן אחד מתוך זוג "תפוס/פנוי" - אייקון בגרדיאנט עדין, תווית וערך.
@Composable
private fun StorageStatCard(icon: ImageVector, label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    Surface(shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 1.dp, modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(colors.newChip), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(label, fontSize = 12.sp, color = colors.mutedText)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

private fun formatBytes(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1) String.format(Locale.US, "%.1fGB", gb) else "${bytes / (1024 * 1024)}MB"
}

// הסבר ניקוי: האפליקציה לא מוחקת תיקיות לבד. אחרי מיון שבו תיקייה התרוקנה, היא מציעה למחוק אותה
@Composable
fun AutoCleanupSection(context: Context) {
    val colors = LocalAppColors.current
    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.FolderDelete, contentDescription = null, tint = Primary, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                "כשתיקייה מתרוקנת לגמרי אחרי מיון, האפליקציה תשאל אם למחוק אותה. היא לעולם לא תמחק בלי אישור",
                fontSize = 13.sp,
                color = colors.mutedText,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// רשימה ניתנת לעריכה: שדה הוספה, וכל פריט בשורה משלו עם כפתור הסרה
@Composable
private fun PreferenceListEditor(
    placeholder: String,
    emptyText: String,
    load: () -> List<String>,
    normalize: (String) -> String,
    save: (List<String>) -> Unit
) {
    val colors = LocalAppColors.current
    var items by remember { mutableStateOf(load()) }
    var input by remember { mutableStateOf("") }

    SettingsCard {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.newChip,
                    modifier = Modifier.weight(1f)
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontSize = 15.sp,
                            color = if (colors.isDark) Color.White else Color.Black
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Primary),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                        decorationBox = { innerTextField ->
                            Box {
                                if (input.isEmpty()) {
                                    Text(placeholder, fontSize = 15.sp, color = colors.mutedText)
                                }
                                innerTextField()
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    onClick = {
                        val v = normalize(input.trim())
                        if (v.isNotEmpty() && items.none { it.equals(v, ignoreCase = true) }) {
                            items = items + v
                            save(items)
                            input = ""
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = Primary,
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = "הוסף", tint = Color.White)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (items.isEmpty()) {
                Text(emptyText, fontSize = 13.sp, color = colors.mutedText, modifier = Modifier.padding(vertical = 4.dp))
            } else {
                items.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.newChip)
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(entry, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            items = items.filter { it != entry }
                            save(items)
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "הסר", tint = colors.mutedText, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

// חריגים: קבצים שמתעלמים מהם בכל סריקה
@Composable
fun IgnoreListSection(context: Context) {
    PreferenceListEditor(
        placeholder = "למשל: .tmp או demo",
        emptyText = "עדיין לא הוספת חריגים",
        load = { AppPrefs.getIgnoreList(context) },
        normalize = { it },
        save = { AppPrefs.setIgnoreList(context, it) }
    )
}

// אמנים מאושרים: שמות שאינם "כמה אמנים" למרות המילה הנוספת בשם
@Composable
fun ApprovedArtistsSection(context: Context) {
    PreferenceListEditor(
        placeholder = "למשל: ארי וויס",
        emptyText = "עדיין לא הוספת אמנים",
        load = { AppPrefs.getApprovedArtists(context) },
        normalize = { normalizeName(it) },
        save = { AppPrefs.setApprovedArtists(context, it) }
    )
}

// כותרת סקשן בסגנון מודרני: אייקון קטן וטקסט אפור דק, בלי עיגולים כבדים.
@Composable
fun SectionHeader(icon: ImageVector, title: String, description: String? = null) {
    val colors = LocalAppColors.current
    Row(modifier = Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = colors.mutedText, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.mutedText)
    }
    if (description != null) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(description, fontSize = 11.sp, color = colors.mutedText, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = if (selected) Primary else colors.cardBg, shadowElevation = if (selected) 2.dp else 1.dp) {
        Text(
            label, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else colors.mutedText
        )
    }
}

// ==================== מסך היסטוריה ====================
@Composable
fun HistoryScreen(context: Context, refreshKey: Int, searchQuery: String) {
    // החיפוש וניקוי ההיסטוריה עברו לכפתורים בסרגל העליון - ה-state שלהם
    // (searchQuery, refreshKey ודיאלוג האישור) חי ב-AppRoot ומועבר לכאן.
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    // localRefresh - רענון פנימי אחרי מחיקת רשומה בודדת / סימון "שוחזר"
    var localRefresh by remember { mutableStateOf(0) }
    val history = remember(refreshKey, localRefresh) { AppPrefs.getHistory(context) }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("he")) }

    var expandedId by remember { mutableStateOf<Long?>(null) }
    // סינון לפי סוג פעולה: all / rename / sort / failed
    var typeFilter by remember { mutableStateOf("all") }
    // ה-List<HistoryDetail> הוא הסט שבאמת ישוחזר - או כל הפרטים של הרשומה
    // (שחזור מלא) או רק תת-קבוצה שנבחרה (שחזור פרטני).
    var restoreTarget by remember { mutableStateOf<Pair<HistoryEntry, List<HistoryDetail>>?>(null) }
    var restoreResultText by remember { mutableStateOf<String?>(null) }

    // חיפוש גלובלי לפי שם קובץ על פני כל הרשומות - בודק גם את שם הקובץ "לפני"
    // וגם "אחרי" בכל פרט בתוך כל רשומה, לא רק את כותרת הרשומה עצמה.
    val filteredHistory = remember(history, searchQuery, typeFilter) {
        history
            .filter { entry ->
                when (typeFilter) {
                    "rename" -> entry.type == "rename"
                    "sort" -> entry.type == "sort"
                    "tag" -> entry.type == "tag"
                    "failed" -> entry.failedCount > 0
                    else -> true
                }
            }
            .filter { entry ->
                searchQuery.isBlank() || entry.details.any { d ->
                    d.displayFrom.contains(searchQuery, ignoreCase = true) || d.displayTo.contains(searchQuery, ignoreCase = true)
                }
            }
    }

    // קיבוץ לפי יום: היום / אתמול / השבוע (2-6 ימים אחורה) / מוקדם יותר.
    val listItems = remember(filteredHistory) {
        fun dayStart(ts: Long): Long = Calendar.getInstance().apply {
            timeInMillis = ts
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayStart = dayStart(System.currentTimeMillis())
        val dayMs = 24L * 60 * 60 * 1000
        fun labelOf(ts: Long): String {
            val diffDays = ((todayStart - dayStart(ts)) / dayMs).toInt()
            return when {
                diffDays <= 0 -> "היום"
                diffDays == 1 -> "אתמול"
                diffDays < 7 -> "השבוע"
                else -> "מוקדם יותר"
            }
        }
        val out = mutableListOf<HistoryListItem>()
        var lastLabel: String? = null
        filteredHistory.forEach { e ->
            val label = labelOf(e.timestamp)
            if (label != lastLabel) { out.add(HistoryListItem.Header(label)); lastLabel = label }
            out.add(HistoryListItem.Entry(e))
        }
        out
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "פעולות אחרונות (עד $MAX_HISTORY_ENTRIES)",
            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.mutedText
        )
        if (history.isNotEmpty()) {
            Text(
                "החלק רשומה הצידה כדי למחוק אותה",
                fontSize = 11.sp, color = colors.mutedText, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
            )
            // צ'יפים לסינון לפי סוג פעולה
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeChip("הכל", typeFilter == "all") { typeFilter = "all" }
                ThemeChip("תיוג", typeFilter == "tag") { typeFilter = "tag" }
                ThemeChip("שינוי שמות", typeFilter == "rename") { typeFilter = "rename" }
                ThemeChip("מיון", typeFilter == "sort") { typeFilter = "sort" }
                ThemeChip("עם כשלונות", typeFilter == "failed") { typeFilter = "failed" }
            }
        }

        if (restoreResultText != null) {
            StatusBanner(restoreResultText!!, true)
        }

        if (history.isEmpty()) {
            EmptyState(Icons.Filled.History, "אין פעולות עדיין")
        } else if (filteredHistory.isEmpty()) {
            EmptyState(Icons.Filled.SearchOff, "אין תוצאות")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listItems, key = { item ->
                    when (item) {
                        is HistoryListItem.Header -> "h_${item.label}"
                        is HistoryListItem.Entry -> "e_${item.entry.timestamp}"
                    }
                }) { item ->
                    when (item) {
                        is HistoryListItem.Header -> Text(
                            item.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.mutedText,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                        is HistoryListItem.Entry -> {
                            val entry = item.entry
                            SwipeToDeleteBox(onDelete = {
                                AppPrefs.deleteHistoryEntry(context, entry.timestamp)
                                if (expandedId == entry.timestamp) expandedId = null
                                localRefresh++
                            }) {
                                HistoryRow(
                                    entry = entry,
                                    dateFormat = dateFormat,
                                    expanded = expandedId == entry.timestamp || searchQuery.isNotBlank(),
                                    onToggleExpand = { expandedId = if (expandedId == entry.timestamp) null else entry.timestamp },
                                    onRestoreAllClick = { restoreTarget = entry to entry.details.filter { !it.restored } },
                                    onRestoreSelectedClick = { selected -> restoreTarget = entry to selected }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val target = restoreTarget
    if (target != null) {
        val (targetEntry, targetDetails) = target
        val isPartial = targetDetails.size != targetEntry.details.count { !it.restored }
        AlertDialog(
            onDismissRequest = { restoreTarget = null },
            title = { Text(if (isPartial) "שחזור פרטני" else "שחזור פעולה") },
            text = {
                Text(
                    if (isPartial) "לשחזר ${targetDetails.size} מתוך ${targetEntry.details.count { !it.restored }} קבצים? הם יוחזרו למיקומם/לשמם הקודם."
                    else "לשחזר את הפעולה הזו (${targetDetails.size} קבצים)? הקבצים יוחזרו למיקומם/לשמם הקודם."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    restoreTarget = null
                    scope.launch {
                        val (ok, failed, succeeded) = withContext(Dispatchers.IO) { restoreHistoryDetails(context, targetDetails) }
                        AppPrefs.markDetailsRestored(context, targetEntry.timestamp, succeeded)
                        localRefresh++
                        restoreResultText = "שוחזרו $ok קבצים" + if (failed > 0) ", $failed נכשלו" else ""
                    }
                }) { Text("שחזר") }
            },
            dismissButton = { TextButton(onClick = { restoreTarget = null }) { Text("ביטול") } }
        )
    }
}

@Composable
fun HistoryRow(
    entry: HistoryEntry,
    dateFormat: SimpleDateFormat,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onRestoreAllClick: () -> Unit,
    onRestoreSelectedClick: (List<HistoryDetail>) -> Unit
) {
    val colors = LocalAppColors.current
    // מצב "בחירה פרטנית" מקומי לרשומה הזו - מאופס אם הרשומה עצמה מתחלפת
    // (timestamp שונה, למשל אחרי ניקוי/הוספה להיסטוריה).
    var selectMode by remember(entry.timestamp) { mutableStateOf(false) }
    // פרטים שכבר שוחזרו מתחילים כלא-מסומנים ואי אפשר לסמן אותם שוב.
    val checkedStates = remember(entry) { entry.details.map { mutableStateOf(!it.restored) } }
    val selectedCount = checkedStates.count { it.value }
    val activeCount = entry.details.count { !it.restored }
    val allRestored = entry.details.isNotEmpty() && activeCount == 0
    val context = LocalContext.current
    fun openFolderOf(d: HistoryDetail) {
        val target = if (d.kind == "move") d.destDirUri else d.folderUri
        if (!openFolderInFiles(context, target)) {
            Toast.makeText(context, "לא ניתן לפתוח את התיקייה באפליקציית הקבצים", Toast.LENGTH_SHORT).show()
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp), color = colors.cardBg, shadowElevation = 1.dp,
        border = BorderStroke(1.5.dp, Primary.copy(alpha = if (colors.isDark) 0.65f else 0.45f)),
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(enabled = entry.details.isNotEmpty(), onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val icon = when (entry.type) {
                    "rename" -> Icons.Filled.DriveFileRenameOutline
                    "tag" -> Icons.Filled.LocalOffer
                    else -> Icons.Filled.LibraryMusic
                }
                Box(modifier = Modifier.size(38.dp).clip(CircleShape).background(colors.newChip), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        when (entry.type) {
                            "rename" -> "שונו שמות של ${entry.count} קבצים"
                            "tag" -> "תויגו ${entry.count} קבצים"
                            else -> "${entry.count} שירים הועברו לתיקיות אמנים"
                        },
                        fontSize = 13.sp, fontWeight = FontWeight.Bold
                    )
                    Text(friendlyHistoryDate(entry.timestamp, dateFormat), fontSize = 11.sp, color = colors.mutedText)
                    // שורת תקציר - מה בפועל בוצע, גם כשהרשומה סגורה: הדוגמה הראשונה
                    // + כמה נוספים, כדי שלא יהיה צורך לפתוח כל רשומה כדי להבין אותה.
                    val first = entry.details.firstOrNull()
                    if (!expanded && first != null) {
                        val more = entry.details.size - 1
                        val preview = if (first.kind == "move") "${first.displayFrom}  ←  ${historyDestPath(first)}"
                        else "${first.displayFrom}  ←  ${first.displayTo}"
                        Text(
                            preview + if (more > 0) "  (+$more)" else "",
                            fontSize = 11.sp, color = colors.mutedText.copy(alpha = 0.85f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                if (allRestored) {
                    Surface(shape = RoundedCornerShape(50), color = colors.newChip) {
                        Text("שוחזרה", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 10.sp, color = Primary, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                if (entry.failedCount > 0) {
                    Surface(shape = RoundedCornerShape(50), color = colors.warnChip) {
                        Text("${entry.failedCount} נכשלו", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 10.sp, color = colors.warnText, fontWeight = FontWeight.Bold)
                    }
                }
                if (entry.details.isNotEmpty()) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null, tint = colors.mutedText, modifier = Modifier.size(18.dp).padding(start = 4.dp)
                    )
                }
            }

            if (expanded && entry.details.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))

                if (!selectMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        entry.details.forEach { d -> HistoryDetailLine(d, colors, onOpenFolder = { openFolderOf(d) }) }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                    ) {
                        val allSelected = selectedCount == activeCount
                        TextButton(onClick = {
                            val newValue = !allSelected
                            checkedStates.forEachIndexed { i, s -> if (!entry.details[i].restored) s.value = newValue }
                        }) {
                            Text(if (allSelected) "בטל הכל" else "בחר הכל", fontSize = 11.sp, color = Primary)
                        }
                        Text("$selectedCount / $activeCount נבחרו", fontSize = 11.sp, color = colors.mutedText)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        entry.details.forEachIndexed { index, d ->
                            Surface(
                                onClick = { if (!d.restored) checkedStates[index].value = !checkedStates[index].value },
                                shape = RoundedCornerShape(10.dp),
                                color = if (checkedStates[index].value) colors.newChip else colors.bg,
                                border = BorderStroke(1.dp, Primary.copy(alpha = if (colors.isDark) 0.5f else 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checkedStates[index].value,
                                        onCheckedChange = { checkedStates[index].value = it },
                                        enabled = !d.restored,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    HistoryDetailLine(d, colors, modifier = Modifier.weight(1f), framed = false)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (allRestored) {
                        Text("כל הקבצים ברשומה זו כבר שוחזרו", fontSize = 11.sp, color = colors.mutedText, modifier = Modifier.padding(vertical = 8.dp))
                    } else if (!selectMode) {
                        TextButton(onClick = onRestoreAllClick) {
                            Icon(Icons.Filled.Undo, contentDescription = null, tint = Primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (activeCount < entry.details.size) "שחזר את הנותרים ($activeCount)" else "שחזר הכל", color = Primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        if (activeCount > 1) {
                            TextButton(onClick = { selectMode = true }) {
                                Icon(Icons.Filled.Checklist, contentDescription = null, tint = colors.mutedText, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("בחר קבצים לשחזור", color = colors.mutedText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    } else {
                        TextButton(
                            onClick = {
                                val selected = entry.details.filterIndexed { index, _ -> checkedStates[index].value }
                                onRestoreSelectedClick(selected)
                                selectMode = false
                            },
                            enabled = selectedCount > 0
                        ) {
                            Icon(Icons.Filled.Undo, contentDescription = null, tint = if (selectedCount > 0) Primary else colors.mutedText, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("שחזר נבחרים ($selectedCount)", color = if (selectedCount > 0) Primary else colors.mutedText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        TextButton(onClick = { selectMode = false }) {
                            Text("ביטול", color = colors.mutedText, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

// שורת פרט בודד בתוך היסטוריה - "לפני" ו"אחרי" מופרדים בבירור (שני שטחים
// נפרדים עם רקע עדין לכל אחד, וחץ ביניהם), במקום טקסט "מ ← ל" רציף אחד
// שקשה להבחין בו איפה נגמר השם הישן ואיפה מתחיל החדש.
@Composable
private fun HistoryDetailLine(
    d: HistoryDetail, colors: AppColors, modifier: Modifier = Modifier,
    onOpenFolder: (() -> Unit)? = null,
    framed: Boolean = true
) {
    // שתי שורות מוערמות (ולא שני צ'יפים זה לצד זה שחותכים את השם): למעלה "מה
    // היה", למטה "מה נהיה" - כל אחת עם תווית מפורשת. שמות מלאים בלי חיתוך.
    // פרט שכבר שוחזר מוצג עמום עם תגית "שוחזר"; כפתור תיקייה פותח אותה בקבצים.
    val isMove = d.kind == "move"
    val isTag = d.kind == "tag"
    val frameModifier = if (framed) {
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Primary.copy(alpha = if (colors.isDark) 0.5f else 0.3f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    } else Modifier
    Row(modifier = modifier.fillMaxWidth().then(frameModifier), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier.weight(1f).graphicsLayer { alpha = if (d.restored) 0.5f else 1f },
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    if (isMove || isTag) "קובץ" else "לפני", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = colors.mutedText, modifier = Modifier.width(34.dp).padding(top = 1.dp)
                )
                Text(d.displayFrom, fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    if (isMove) "אל" else if (isTag) "תגיות" else "אחרי", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = Primary, modifier = Modifier.width(34.dp).padding(top = 1.dp)
                )
                Text(
                    if (isMove) historyDestPath(d) else d.displayTo,
                    fontSize = 12.sp, color = Primary, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)
                )
            }
            if (d.restored) {
                Text("✓ שוחזר", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Primary)
            }
        }
        if (onOpenFolder != null) {
            IconButton(onClick = onOpenFolder, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.FolderOpen, contentDescription = "פתח תיקייה", tint = colors.mutedText, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// פריט ברשימת ההיסטוריה המקובצת: כותרת יום או רשומה.
private sealed class HistoryListItem {
    data class Header(val label: String) : HistoryListItem()
    data class Entry(val entry: HistoryEntry) : HistoryListItem()
}

// עוטף רשומה בהחלקה הצידה (לשני הכיוונים) למחיקה: גוררים מעבר לסף - נמחקת,
// אחרת חוזרת למקומה. מאחורי הכרטיס נחשף רקע אדום עם אייקון פח.
@Composable
private fun SwipeToDeleteBox(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var widthPx by remember { mutableStateOf(1f) }
    val currentOnDelete by rememberUpdatedState(onDelete)
    Box(modifier = Modifier.fillMaxWidth().onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }) {
        Box(
            modifier = Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)).background(ErrorColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (kotlin.math.abs(offsetX.value) > widthPx * 0.4f) {
                                    val dir = if (offsetX.value > 0) 1f else -1f
                                    offsetX.animateTo(dir * widthPx, tween(150))
                                    currentOnDelete()
                                } else {
                                    offsetX.animateTo(0f, tween(150))
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offsetX.animateTo(0f, tween(150)) } }
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                    }
                }
        ) { content() }
    }
}

// נתיב היעד להצגה של פרט מיון. רשומות חדשות שומרות ב-displayTo רק את הנתיב
// ("א / אמן / סינגלים"); רשומות ישנות שמרו "תיקייה / שם קובץ" - מסירים את שם
// הקובץ מהסוף כדי שלא יוצג פעמיים.
private fun historyDestPath(d: HistoryDetail): String {
    val file = d.fileName ?: d.displayFrom
    return d.displayTo.removeSuffix(" / $file").ifBlank { d.displayTo }
}

// תאריך ידידותי: "היום 14:30" / "אתמול 09:12", ואחרת התאריך המלא.
private fun friendlyHistoryDate(timestamp: Long, fullFormat: SimpleDateFormat): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance()
    val time = SimpleDateFormat("HH:mm", Locale("he")).format(Date(timestamp))
    fun sameDay(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    if (sameDay(cal, today)) return "היום $time"
    today.add(Calendar.DAY_OF_YEAR, -1)
    if (sameDay(cal, today)) return "אתמול $time"
    return fullFormat.format(Date(timestamp))
}

// ==================== לוגיקת שינוי שמות ====================

// בודק אם שם קובץ תואם לאחת מרשומות רשימת החריגים (ignoreList) - התאמת "מכיל",
// לא תלוית רישיות, כך שאותו מנגנון פשוט מכסה שם מדויק, מילת מפתח או סיומת.
fun isIgnoredFile(fileName: String, ignoreList: List<String>): Boolean {
    if (ignoreList.isEmpty()) return false
    val lower = fileName.lowercase()
    return ignoreList.any { pattern -> pattern.isNotBlank() && lower.contains(pattern.trim().lowercase()) }
}

// מספר בסוגריים בשם הקובץ, למשל " (2)" או "(12)" - ייתכן שנוצר ע"י העתקה חוזרת של קובץ
private val NUMBER_SUFFIX_REGEX = Regex("""\s*\(\d+\)""")

// החלת שני השלבים (היפוך סביב " - " והמרת קו תחתון לרווח) על שם הבסיס בלבד - לא על הסיומת
private fun buildRenamedBase(base: String, convertUnderscoreToSpace: Boolean): String {
    // שלב 1: היפוך סביב " - " - רק כשיש בדיוק מפריד אחד כזה בשם.
    // אם יש יותר ממפריד אחד (למשל "01 - אמן - שיר.mp3") אין דרך חד-משמעית
    // להחליט מה "החלק הראשון" ומה "השני", אז מדלגים על שלב ההיפוך הזה
    // במקום להציע שם הפוך/שגוי - שלב 2 (קו תחתון) עדיין יכול לחול בנפרד.
    var newBaseName = base
    val parts = base.split(" - ")
    if (parts.size == 2) {
        newBaseName = "${parts[1]} - ${parts[0]}"
    }

    // שלב 2: המרת קו תחתון לרווח (אופציונלי)
    if (convertUnderscoreToSpace && newBaseName.contains('_')) {
        newBaseName = newBaseName.replace('_', ' ')
    }
    return newBaseName
}

fun scanRenameFolder(
    context: Context,
    uri: Uri,
    convertUnderscoreToSpace: Boolean = false,
    ignoreList: List<String> = emptyList()
): List<RenameItem> {
    val tree = DocumentFile.fromTreeUri(context, uri) ?: return emptyList()
    val result = mutableListOf<RenameItem>()
    val children = tree.listFiles()

    // שמות קיימים בתיקייה (בהשוואה בלי רישיות ורווחים מיותרים). משמשים לבדוק אם
    // הסרת מספר "(N)" תיצור התנגשות. שמות שכבר נבחרו ליעד באותה סריקה נוספים
    // לסט, כדי ששני קבצים שמתכנסים לאותו שם לא יתנגשו זה בזה.
    val takenKeys = children.mapNotNull { it.name }.map { normalizeName(it).lowercase() }.toMutableSet()

    children.forEach { file ->
        if (file.isFile) {
            val name = file.name ?: return@forEach
            if (isIgnoredFile(name, ignoreList)) return@forEach

            val dotIndex = name.lastIndexOf('.')
            val hasExtension = dotIndex > 0
            val baseName = if (hasExtension) name.substring(0, dotIndex) else name
            val extension = if (hasExtension) name.substring(dotIndex) else ""

            // שלב 0: הסרת "(N)" משם הקובץ - רק אם השם המתקבל לא מתנגש בקובץ קיים.
            // אם מתנגש - משאירים את השם כמו שהוא (עם המספר).
            val hasNumberSuffix = NUMBER_SUFFIX_REGEX.containsMatchIn(baseName)
            val strippedBase = normalizeName(baseName.replace(NUMBER_SUFFIX_REGEX, ""))
            val canStrip = hasNumberSuffix && strippedBase.isNotEmpty() &&
                normalizeName(buildRenamedBase(strippedBase, convertUnderscoreToSpace) + extension).lowercase() !in takenKeys

            val chosenBase = if (canStrip) strippedBase else baseName
            val newName = buildRenamedBase(chosenBase, convertUnderscoreToSpace) + extension
            if (canStrip) takenKeys.add(normalizeName(newName).lowercase())

            if (newName != name) {
                result.add(RenameItem(file, name, newName, mutableStateOf(true)))
            }
        }
    }
    return result
}

// ---- רשימת ילדים מהירה ----
// DocumentFile.listFiles() מחזיר רק מזהים, וכל קריאה ל-.name אחר כך היא שאילתת SAF
// נפרדת לכל קובץ - באלפי קבצים זה לוקח שניות. כאן שליפה אחת (cursor) שמחזירה
// מזהה + שם + סוג לכל הילדים בבת אחת.
internal data class ChildInfo(val name: String, val docId: String, val isDir: Boolean)

internal fun fastListChildren(context: Context, dir: DocumentFile): List<ChildInfo> {
    try {
        val dirUri = dir.uri
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(dirUri, DocumentsContract.getDocumentId(dirUri))
        val cursor = context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            ),
            null, null, null
        )
        if (cursor != null) {
            val out = ArrayList<ChildInfo>()
            cursor.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    out.add(ChildInfo(name, id, c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR))
                }
            }
            return out
        }
    } catch (e: Exception) {
        // ממשיכים לנתיב הגיבוי האיטי יותר
    }
    return try {
        dir.listFiles().mapNotNull { f ->
            val n = f.name ?: return@mapNotNull null
            ChildInfo(n, DocumentsContract.getDocumentId(f.uri), f.isDirectory)
        }
    } catch (e: Exception) {
        emptyList()
    }
}

// בודק כפילויות לפני שינוי שמות בפועל: (א) שני פריטים נבחרים שמתכנסים לאותו שם
// חדש בדיוק, (ב) שם היעד כבר קיים בתיקייה כקובץ "זר" שלא שייך לאף פריט אחר
// בבאטץ'. חילוף הדדי בין שני פריטים נבחרים (כמו "A - B" ⇄ "B - A") לא נחשב
// כפילות כאן - הוא מטופל בבטחה בתוך performRename עצמה (ראה שם).
fun findRenameDuplicateTargets(context: Context, folderUri: Uri, items: List<RenameItem>): Set<Uri> {
    val tree = DocumentFile.fromTreeUri(context, folderUri) ?: return emptySet()
    val dup = mutableSetOf<Uri>()

    // השוואה אחידה (בלי רגישות לרישיות וברווחים מיותרים) - כמו בבדיקת הקיום בפועל.
    fun key(name: String) = normalizeName(name).lowercase()

    val byNewName = items.groupBy { key(it.newName) }
    byNewName.values.filter { it.size > 1 }.forEach { group -> dup.addAll(group.map { it.documentFile.uri }) }

    val batchOldNames = items.map { key(it.oldName) }.toSet()
    val existingNames = fastListChildren(context, tree).map { key(it.name) }.toSet()
    items.forEach { item ->
        val k = key(item.newName)
        // שינוי שם שמשנה רק רישיות של אותו קובץ עצמו אינו כפילות.
        if (k in existingNames && k !in batchOldNames && k != key(item.oldName)) {
            dup.add(item.documentFile.uri)
        }
    }
    return dup
}

fun performRename(context: Context, folderUri: Uri, items: List<RenameItem>, onProgress: (Int, Int) -> Unit): RenameRunResult {
    val tree = DocumentFile.fromTreeUri(context, folderUri)
    var success = 0
    val failures = mutableListOf<FailureDetail>()
    val records = mutableListOf<Pair<String, String>>()
    val total = items.size

    // שלב ביניים: אם שם היעד של פריט כלשהו שווה לשם המקור של פריט אחר בבאטץ'
    // (למשל חילוף הדדי "A - B" ⇄ "B - A"), ביצוע ישיר עלול להתנגש עם קובץ
    // שעדיין לא הוזז מהדרך. כדי למנוע זאת לגמרי - בלי קשר למספר הפריטים
    // המעורבים או לסדר ביניהם - מעבירים קודם את כולם לשם זמני ייחודי, ורק
    // אחר כך לשם הסופי. כך אף שניים לא "נלחמים" על אותו שם בשום שלב.
    val oldNames = items.map { it.oldName }.toSet()
    val batchOldKeys = items.map { normalizeName(it.oldName).lowercase() }.toSet()
    val needsTwoPhase = items.any { it.newName in oldNames }
    // השם הזמני של כל פריט שהועבר בשלב הראשון (null = לא הועבר). נשמר כדי לאתר את הקובץ
    // גם אם מזהה המסמך ב-SAF השתנה אחרי השינוי, ולהחזיר אותו אם השינוי הסופי נכשל.
    val tempNames = arrayOfNulls<String>(items.size)
    if (needsTwoPhase) {
        items.forEachIndexed { index, item ->
            val tmp = "__tmp_rename_${System.currentTimeMillis()}_$index"
            try {
                if (item.documentFile.renameTo(tmp)) tempNames[index] = tmp
            } catch (e: Exception) {
                // אם זה נכשל, ננסה בכל זאת את השינוי הסופי בהמשך - עדיף ניסיון מאשר ויתור
            }
        }
    }

    items.forEachIndexed { index, item ->
        onProgress(index + 1, total)
        val tmp = tempNames[index]
        val current: DocumentFile =
            (if (tmp != null) tree?.findChildByName(tmp) else null) ?: item.documentFile
        // מחזיר את הפריט לשמו המקורי אם השינוי הסופי נכשל (כדי שלא יישאר בשם זמני)
        fun restoreTemp() {
            if (tmp != null) {
                try { current.renameTo(item.oldName) } catch (e: Exception) { }
            }
        }
        // קובץ זר שתפוס בשם היעד: מועבר לשם זמני ונמחק רק אחרי שהשינוי הסופי הצליח
        var parked: DocumentFile? = null
        try {
            // אם קובץ "זר" (לא שייך לבאטץ' הזה) כבר תפוס בשם היעד - המשתמש כבר
            // אישר לדרוס אותו בדיאלוג הכפילויות (אחרת הפריט הזה היה מסונן
            // החוצה לפני שהגענו לכאן). בטיחות: נוגעים אך ורק בקובץ ששמו זהה בדיוק לשם היעד,
            // ושאינו חלק מהבאטץ' עצמו. קובץ ב"שם דומה" (רישיות/רווחים שונים) או פריט מהבאטץ'
            // לא נמחקים בשקט; הפריט נכשל עם הודעה, והנתונים נשארים.
            val conflicting = tree?.findChildByName(item.newName)
            if (conflicting != null && conflicting.uri != current.uri) {
                val conflictName = conflicting.name ?: ""
                val keyName = normalizeName(conflictName).lowercase()
                if (conflictName != item.newName) {
                    restoreTemp()
                    failures.add(FailureDetail(item.oldName, "קיים קובץ בשם דומה: $conflictName"))
                    return@forEachIndexed
                }
                if (keyName in batchOldKeys) {
                    restoreTemp()
                    failures.add(FailureDetail(item.oldName, "היעד תפוס בקובץ אחר מהקבוצה הנוכחית"))
                    return@forEachIndexed
                }
                val parkName = "__tmp_conflict_${System.currentTimeMillis()}_$index"
                if (!conflicting.renameTo(parkName)) {
                    restoreTemp()
                    failures.add(FailureDetail(item.oldName, "לא ניתן להחליף את הקובץ הקיים"))
                    return@forEachIndexed
                }
                parked = tree?.findChildByName(parkName) ?: conflicting
            }

            if (current.renameTo(item.newName)) {
                // השינוי הצליח - רק עכשיו מוחקים את הקובץ שנדרס
                parked?.delete()
                success++
                records.add(item.newName to item.oldName)
            } else {
                // השינוי נכשל - מחזירים את הקובץ הזר ואת הפריט לשמותיהם המקוריים
                parked?.renameTo(item.newName)
                restoreTemp()
                failures.add(FailureDetail(item.oldName, "שינוי השם נכשל"))
            }
        } catch (e: Exception) {
            try { parked?.renameTo(item.newName) } catch (ex: Exception) { }
            restoreTemp()
            failures.add(FailureDetail(item.oldName, e.message ?: "שגיאה לא ידועה"))
        }
    }
    return RenameRunResult(success, failures, records)
}

// ==================== לוגיקת מיון סינגלים ====================

private fun isAudioFile(name: String?): Boolean {
    if (name == null) return false
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in AUDIO_EXTENSIONS
}

private fun collectAudioFiles(dir: DocumentFile, acc: MutableList<DocumentFile>) {
    dir.listFiles().forEach { f ->
        if (f.isDirectory) collectAudioFiles(f, acc)
        else if (f.isFile && isAudioFile(f.name)) acc.add(f)
    }
}

private fun extractArtistFromTags(context: Context, uri: Uri): String? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val candidates = listOf(
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE),
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_WRITER),
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
        )
        val tag = candidates.firstOrNull { it != null && it.contains(SINGLES_WORD) }
        tag?.replace(SINGLES_WORD, "")?.trim()?.trim(',')?.trim()
            ?.let { normalizeName(it) }?.let { sanitizeFileName(it) }?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    } finally {
        try { retriever.release() } catch (e: Exception) { }
    }
}

// מנרמל שם: מסיר רווחים כפולים/מובילים, כדי שהתאמת תיקיות תהיה עקבית
// גם אם בתגית יש רווחים נוספים שלא נראים לעין.
internal fun normalizeName(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

// מחליף תווים שאסורים/בעייתיים בשמות קבצים ותיקיות (כמו "/" באמן בשם "AC/DC")
// בתו בטוח - כדי שספק האחסון לא "ינקה" אותם בעצמו בשקט בזמן יצירת תיקייה. בלי
// זה, חיפוש התיקייה בפעם הבאה (לפי השם המקורי מהתגית) לא היה מוצא את התיקייה
// שבאמת נוצרה (עם השם המנוקה), ויוצר תיקיית אמן כפולה בכל סריקה.
private fun sanitizeFileName(raw: String): String = raw.replace(Regex("[/\\\\:*?\"<>|]"), "_")

// מחפש תת-תיקייה לפי שם, בהתעלם מרווחים מיותרים ומרישיות.
internal fun DocumentFile.findChildByName(name: String): DocumentFile? {
    val target = normalizeName(name)
    return listFiles().firstOrNull { child ->
        val childName = child.name ?: return@firstOrNull false
        normalizeName(childName).equals(target, ignoreCase = true)
    }
}

// מזהה אם לתיקיית האמן כבר יש תת-תיקיית "סינגלים", ואם לא - האם יש בה
// (ישירות, לא ברקורסיה) קבצי אודיו "יתומים" שכבר מתויגים כ"סינגלים". אם כן,
// זה סימן שהמוסכמה לאמן הזה היא לשים סינגלים ישירות בתיקייה שלו, לא בתת-תיקייה.
private data class ArtistPlacement(val artistDir: DocumentFile?, val placeDirectly: Boolean, val willCreateFolder: Boolean)

// מטמון קבוע (לא נמחק בין סריקות) לפי URI של תיקיית האמן. בכל שימוש חוזר
// משווים "חתימה" זולה (תאריך שינוי אחרון + מספר קבצים ישירים בתיקייה) -
// אם היא זהה לפעם הקודמת, מניחים שכלום לא השתנה חיצונית ומשתמשים בתוצאה
// השמורה; אם היא שונה (גם אם השינוי נעשה מאפליקציה אחרת), מחשבים מחדש -
// אבל תמיד רק עבור תיקיית האמן הספציפית הזו, לא כל תיקיית האב.
private data class PlacementCacheEntry(val signature: String, val placement: ArtistPlacement)
private val placementCache = java.util.concurrent.ConcurrentHashMap<String, PlacementCacheEntry>()

private fun resolveArtistPlacement(context: Context, rootTree: DocumentFile, letter: String, artist: String): ArtistPlacement {
    val letterDir = rootTree.findChildByName(letter)
    val artistDir = letterDir?.findChildByName(artist)

    if (artistDir == null) {
        // אין עדיין תיקיית אמן בכלל - אין מה לשמור במטמון, תמיד תיווצר מחדש.
        return ArtistPlacement(null, placeDirectly = false, willCreateFolder = true)
    }

    val cacheKey = artistDir.uri.toString()
    val children = artistDir.listFiles()
    // חתימה מבוססת על רשימת השמות בפועל (לא רק lastModified) - בחלק מספקי
    // האחסון (בעיקר כרטיסי FAT32 חיצוניים) תאריך השינוי של תיקייה לא תמיד
    // מתעדכן כששמות הקבצים בתוכה משתנים (למשל שינוי שם קובץ ללא שינוי במספרם),
    // ואז חתימה שמבוססת רק עליו עלולה "לפספס" שינוי אמיתי. חישוב רשימת השמות
    // כבר זול - אין צורך לקרוא תגיות אודיו בשבילו, רק listFiles() שכבר בוצע.
    val namesSignature = children.sortedBy { it.name ?: "" }
        .joinToString("|") { "${it.name}:${if (it.isDirectory) "d" else "f"}" }
        .hashCode()
    val signature = "${children.size}:$namesSignature"

    placementCache[cacheKey]?.let { cached ->
        if (cached.signature == signature) return cached.placement
    }

    val singlesDir = children.firstOrNull { c ->
        val n = c.name ?: return@firstOrNull false
        c.isDirectory && normalizeName(n).equals(SINGLES_WORD, ignoreCase = true)
    }

    val result = if (singlesDir != null) {
        ArtistPlacement(artistDir, placeDirectly = false, willCreateFolder = false)
    } else {
        val hasLooseSingles = children.any { f ->
            f.isFile && isAudioFile(f.name) && extractArtistFromTags(context, f.uri) != null
        }
        if (hasLooseSingles) {
            ArtistPlacement(artistDir, placeDirectly = true, willCreateFolder = false)
        } else {
            ArtistPlacement(artistDir, placeDirectly = false, willCreateFolder = true)
        }
    }
    placementCache[cacheKey] = PlacementCacheEntry(signature, result)
    return result
}

// סריקה מקבילית (עד 6 קבצים בו-זמנית) עם מטמון תוצאות בזיכרון.
// סורקת אך ורק את תיקיית המיון שנבחרה - לא את כל תיקיית האב - כדי להישאר מהירה.
suspend fun scanSortFolder(
    context: Context,
    folderUri: Uri,
    rootUri: Uri,
    forceRefresh: Boolean = false,
    ignoreList: List<String> = emptyList(),
    onProgress: (Int, Int) -> Unit = { _, _ -> }
): List<SortItem> {
    val folderTree = DocumentFile.fromTreeUri(context, folderUri) ?: return emptyList()
    val rootTree = DocumentFile.fromTreeUri(context, rootUri) ?: return emptyList()

    // forceRefresh=true מנקה לגמרי את מטמון מיקומי האמן, כדי לאפשר רענון מלא
    // ומכוון (למשל אחרי כניסה חדשה למצב מיון) שלא תלוי בזיהוי האוטומטי של
    // שינויים - שהוא כן אמין, אבל זה עדיין נותן למשתמש דרך לכפות בדיקה מחדש.
    if (forceRefresh) {
        placementCache.clear()
    }

    val audioFiles = mutableListOf<DocumentFile>()
    collectAudioFiles(folderTree, audioFiles)
    if (ignoreList.isNotEmpty()) {
        audioFiles.removeAll { isIgnoredFile(it.name ?: "", ignoreList) }
    }

    val total = audioFiles.size
    val processed = AtomicInteger(0)
    val semaphore = Semaphore(6)

    val results = coroutineScope {
        audioFiles.map { file ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val name = file.name
                    val item = if (name != null) {
                        val artist = extractArtistFromTags(context, file.uri)
                        val letter = artist?.firstOrNull()?.toString()
                        if (artist != null && letter != null) {
                            val placement = resolveArtistPlacement(context, rootTree, letter, artist)
                            val destDisplay = if (placement.placeDirectly) "$letter / $artist / $name" else "$letter / $artist / $SINGLES_WORD / $name"
                            SortItem(
                                file, name, artist, letter, destDisplay, placement.willCreateFolder, placement.placeDirectly,
                                mutableStateOf(true), artistFolderMissing = placement.artistDir == null
                            )
                        } else null
                    } else null
                    onProgress(processed.incrementAndGet(), total)
                    item
                }
            }
        }.awaitAll()
    }

    return results.filterNotNull()
}

private fun guessAudioMime(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "mp3" -> "audio/mpeg"; "m4a" -> "audio/mp4"; "aac" -> "audio/aac"; "wav" -> "audio/wav"
        "flac" -> "audio/flac"; "ogg" -> "audio/ogg"; "wma" -> "audio/x-ms-wma"; "opus" -> "audio/opus"
        else -> "audio/*"
    }
}

// סכום גדלי הקבצים - כל length() היא שאילתת SAF נפרדת, לכן רצות במקביל (עד 8 בו-זמנית).
private suspend fun sumFileSizes(items: List<SortItem>): Long = coroutineScope {
    val semaphore = Semaphore(8)
    items.map { item ->
        async(Dispatchers.IO) {
            semaphore.withPermit { runCatching { item.documentFile.length() }.getOrDefault(0L) }
        }
    }.awaitAll().sum()
}

fun findDuplicateTargets(context: Context, rootUri: Uri, items: List<SortItem>, routing: SortRouting): Set<Uri> {
    val rootTree = DocumentFile.fromTreeUri(context, rootUri) ?: return emptySet()
    val dup = mutableSetOf<Uri>()

    // התנגשויות בתוך ה-batch עצמו: כמה פריטים נבחרו יחד ומתכנסים לאותו יעד בדיוק
    // (אותה אות + אמן + מיקום + שם קובץ). בלי הבדיקה הזו, הפריט הראשון היה מועבר
    // ונמחק מהמקור, והפריט השני היה דורס אותו בשקט בזמן הביצוע - אובדן קובץ.
    val seenTargetKeys = mutableMapOf<String, MutableList<Uri>>()
    items.forEach { item ->
        val d = resolveDest(item, routing)
        val key = if (d.toFallback) "FALLBACK/${normalizeName(item.fileName).lowercase()}"
        else "${normalizeName(d.letter).lowercase()}/${normalizeName(d.artist).lowercase()}/${d.placeDirectly}/${normalizeName(item.fileName).lowercase()}"
        seenTargetKeys.getOrPut(key) { mutableListOf() }.add(item.documentFile.uri)
    }
    seenTargetKeys.values.filter { it.size > 1 }.forEach { uris -> dup.addAll(uris) }

    // בדיקת קיום ביעד - כל תיקייה (אות / אמן / סינגלים) נשלפת פעם אחת בלבד לכל
    // הבאטץ' ונשמרת, במקום שליפה מחדש (איטית) לכל קובץ בנפרד.
    val childMapCache = HashMap<String, Map<String, ChildInfo>>()
    fun nameKey(name: String) = normalizeName(name).lowercase()
    fun childMap(dir: DocumentFile): Map<String, ChildInfo> = childMapCache.getOrPut(dir.uri.toString()) {
        val m = HashMap<String, ChildInfo>()
        fastListChildren(context, dir).forEach { m.putIfAbsent(nameKey(it.name), it) }
        m
    }
    fun childDir(dir: DocumentFile?, name: String): DocumentFile? {
        if (dir == null) return null
        val info = childMap(dir)[nameKey(name)] ?: return null
        return DocumentFile.fromTreeUri(context, DocumentsContract.buildDocumentUriUsingTree(dir.uri, info.docId))
    }
    val dirCache = HashMap<String, DocumentFile?>()
    fun cachedDir(key: String, compute: () -> DocumentFile?): DocumentFile? {
        if (dirCache.containsKey(key)) return dirCache[key]
        val v = compute()
        dirCache[key] = v
        return v
    }

    items.forEach { item ->
        val d = resolveDest(item, routing)
        if (d.toFallback) {
            val fb = routing.fallbackDir ?: return@forEach
            if (childMap(fb)[nameKey(item.fileName)] != null) dup.add(item.documentFile.uri)
            return@forEach
        }
        val letterDir = cachedDir("L/${d.letter}") { childDir(rootTree, d.letter) }
        val artistDir = cachedDir("A/${d.letter}/${d.artist}") { childDir(letterDir, d.artist) }
        val targetDir = if (d.placeDirectly) artistDir
        else cachedDir("S/${d.letter}/${d.artist}") { childDir(artistDir, SINGLES_WORD) }
        if (targetDir != null && childMap(targetDir)[nameKey(item.fileName)] != null) {
            dup.add(item.documentFile.uri)
        }
    }
    return dup
}

fun performSort(
    context: Context, rootUri: Uri, items: List<SortItem>, routing: SortRouting,
    shouldCancel: () -> Boolean = { false }, onProgress: (Int, Int) -> Unit
): SortRunResult {
    val rootTree = DocumentFile.fromTreeUri(context, rootUri)
        ?: return SortRunResult(0, items.map { FailureDetail(it.fileName, "לא ניתן לגשת לתיקיית האב") }, emptyList())

    var success = 0
    val failures = mutableListOf<FailureDetail>()
    val records = mutableListOf<MoveRecord>()
    val total = items.size

    // תיקיית היעד נשמרת לפי (אות / אמן / מיקום) - אותו אמן עם כמה שירים לא מחפש
    // ולא יוצר את אותן תיקיות מחדש בכל קובץ.
    val targetDirCache = HashMap<String, DocumentFile>()

    var stopped = false
    items.forEachIndexed { index, item ->
        if (stopped) return@forEachIndexed
        if (shouldCancel()) { stopped = true; return@forEachIndexed }
        onProgress(index + 1, total)
        try {
            val d = resolveDest(item, routing)
            val fallbackDir = routing.fallbackDir
            val targetKey = if (d.toFallback) "FALLBACK" else "${d.letter}/${d.artist}/${d.placeDirectly}"
            val targetDir = targetDirCache[targetKey] ?: run {
                if (d.toFallback && fallbackDir != null) {
                    targetDirCache[targetKey] = fallbackDir
                    return@run fallbackDir
                }
                val letterDir = rootTree.findChildByName(d.letter) ?: rootTree.createDirectory(d.letter)
                val artistDir = letterDir?.findChildByName(d.artist) ?: letterDir?.createDirectory(d.artist)
                val resolved = if (d.placeDirectly) {
                    artistDir
                } else {
                    artistDir?.findChildByName(SINGLES_WORD) ?: artistDir?.createDirectory(SINGLES_WORD)
                }
                if (resolved != null) targetDirCache[targetKey] = resolved
                resolved
            }

            if (targetDir == null) {
                failures.add(FailureDetail(item.fileName, "לא ניתן ליצור את תיקיית היעד"))
                return@forEachIndexed
            }

            val mime = guessAudioMime(item.fileName)
            val existingAtTarget = targetDir.findChildByName(item.fileName)
            if (existingAtTarget != null && existingAtTarget.uri == item.documentFile.uri) {
                failures.add(FailureDetail(item.fileName, "הקובץ כבר נמצא ביעד"))
                return@forEachIndexed
            }

            // בטיחות: אם כבר יש קובץ ביעד, לא כותבים עליו ישירות (פתיחה לכתיבה
            // מקצרת אותו מיד). כותבים לקובץ זמני באותה תיקייה, מאמתים, ורק אז
            // מחליפים. אם משהו נכשל - הקובץ הישן נשאר שלם.
            val writeName = if (existingAtTarget != null) {
                val base = item.fileName.substringBeforeLast('.', item.fileName)
                val ext = item.fileName.substringAfterLast('.', "")
                "$base.part" + if (ext.isNotEmpty()) ".$ext" else ""
            } else item.fileName
            targetDir.findChildByName(writeName)?.takeIf { existingAtTarget != null }?.delete()
            val newFile = targetDir.createFile(mime, writeName)

            if (newFile == null) {
                failures.add(FailureDetail(item.fileName, "יצירת קובץ היעד נכשלה"))
                return@forEachIndexed
            }

            val input = context.contentResolver.openInputStream(item.documentFile.uri)
            if (input == null) {
                newFile.delete()
                failures.add(FailureDetail(item.fileName, "לא ניתן לקרוא את קובץ המקור"))
                return@forEachIndexed
            }
            val output = context.contentResolver.openOutputStream(newFile.uri)
            if (output == null) {
                input.close()
                newFile.delete()
                failures.add(FailureDetail(item.fileName, "לא ניתן לכתוב לקובץ היעד"))
                return@forEachIndexed
            }
            val srcCrc = java.util.zip.CRC32()
            val bytesCopied = input.use { inp -> output.use { out -> java.util.zip.CheckedInputStream(inp, srcCrc).copyTo(out) } }

            // בדיקת תקינות: משווים את כמות הבתים שבאמת הועתקו מול גודל קובץ
            // היעד בפועל (גודל המקור מה-SAF לא אמין - חלק מהספקים מדווחים 0).
            val destLength = newFile.length()
            if (destLength != bytesCopied) {
                newFile.delete()
                failures.add(FailureDetail(item.fileName, "אימות תקינות נכשל - הגדלים אינם תואמים (המקור לא נפגע)"))
                return@forEachIndexed
            }

            // אימות תוכן: משווים CRC של היעד מול המקור (אורך בלבד לא מספיק - העתקה פגומה באורך נכון עוברת).
            val destCrc = try {
                context.contentResolver.openInputStream(newFile.uri)?.use { s ->
                    val c = java.util.zip.CRC32()
                    val buf = ByteArray(64 * 1024)
                    var r: Int
                    while (s.read(buf).also { r = it } > 0) c.update(buf, 0, r)
                    c.value
                }
            } catch (e: Exception) { null }
            if (destCrc == null || destCrc != srcCrc.value) {
                newFile.delete()
                failures.add(FailureDetail(item.fileName, "אימות תוכן נכשל - ה-CRC אינו תואם (המקור לא נפגע)"))
                return@forEachIndexed
            }

            // ההעתקה אומתה: מחליפים את הקובץ הישן (אם היה) בזמני.
            if (existingAtTarget != null) {
                if (!existingAtTarget.delete()) {
                    newFile.delete()
                    failures.add(FailureDetail(item.fileName, "לא ניתן להחליף את הקובץ הקיים ביעד (לא שונה)"))
                    return@forEachIndexed
                }
                if (!newFile.renameTo(item.fileName)) {
                    failures.add(FailureDetail(item.fileName, "הקובץ הישן הוחלף אך שינוי השם הסופי נכשל; ההעתקה נשמרה בשם $writeName והמקור לא נמחק"))
                    return@forEachIndexed
                }
            }

            val originalParent = item.documentFile.parentFile
            val originalName = item.fileName

            item.documentFile.delete()
            success++
            records.add(MoveRecord(targetDir, item.fileName, originalParent, originalName))
        } catch (e: Exception) {
            failures.add(FailureDetail(item.fileName, e.message ?: "שגיאה לא ידועה"))
        }
    }

    return SortRunResult(success, failures, records, stopped)
}

// ==================== ייצוא היסטוריה ====================

private fun csvCell(raw: String): String {
    // תא שמתחיל בתו נוסחה מקבל גרש מוביל, כדי שגיליון אלקטרוני לא יפרש אותו כנוסחה.
    val safe = if (raw.isNotEmpty() && raw[0] in "=+@\t") "'$raw" else raw
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

// כותב את כל ההיסטוריה ל-CSV בקידוד UTF-8 עם BOM (כדי שאקסל יציג עברית נכון).
fun exportHistoryCsv(context: Context, uri: Uri): Boolean {
    return try {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        val sb = StringBuilder()
        sb.append("תאריך,סוג,קובץ,מקור / לפני,יעד / אחרי,שוחזר\r\n")
        AppPrefs.getHistory(context).forEach { entry ->
            val date = fmt.format(java.util.Date(entry.timestamp))
            val type = when (entry.type) {
                "rename" -> "שינוי שמות"
                "sort" -> "מיון"
                "tag" -> "תיוג"
                else -> entry.type
            }
            if (entry.details.isEmpty()) {
                sb.append(listOf(date, type, "", "", "(ללא פירוט: ${entry.count} הצליחו, ${entry.failedCount} נכשלו)", "").joinToString(",") { csvCell(it) }).append("\r\n")
            } else {
                entry.details.forEach { d ->
                    val file = d.fileName ?: d.displayFrom
                    val from = if (d.kind == "move") (d.originalName ?: d.displayFrom) else d.displayFrom
                    sb.append(listOf(date, type, file, from, d.displayTo, if (d.restored) "כן" else "לא").joinToString(",") { csvCell(it) }).append("\r\n")
                }
            }
        }
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
        } != null
    } catch (e: Exception) {
        false
    }
}

// ==================== ביטול פעולה (Undo) ====================

fun undoRename(context: Context, folderUri: Uri, newName: String, oldName: String): Boolean {
    return try {
        val folder = DocumentFile.fromTreeUri(context, folderUri) ?: return false
        val file = folder.findChildByName(newName) ?: return false
        file.renameTo(oldName)
    } catch (e: Exception) {
        false
    }
}

fun undoMove(context: Context, record: MoveRecord): Boolean {
    return try {
        val parent = record.originalParent ?: return false
        val movedFile = record.destinationDir.findChildByName(record.fileName) ?: return false
        val mime = guessAudioMime(record.fileName)

        // אם כבר יש קובץ בשם המקורי בתיקיית המקור (למשל נוצר שם קובץ חדש
        // באותו שם אחרי ההעברה, או שהביטול מופעל זמן רב אחרי מההיסטוריה) -
        // לא דורסים אותו בשקט. Undo הוא פעולה אוטומטית בלי דיאלוג כפילויות
        // משלה, אז העדיפות הבטוחה ביותר היא להיכשל במפורש ולא לאבד מידע.
        if (parent.findChildByName(record.originalName) != null) return false
        val restored = parent.createFile(mime, record.originalName) ?: return false

        val input = context.contentResolver.openInputStream(movedFile.uri) ?: return false
        val output = context.contentResolver.openOutputStream(restored.uri)
        if (output == null) {
            input.close()
            return false
        }
        val bytesCopied = input.use { inp -> output.use { out -> inp.copyTo(out) } }

        // בדיקת תקינות לפני מחיקה - משווים את כמות הבתים שבאמת הועתקו (ולא
        // מטא-דאטה של גודל המקור, שעלולה לדווח 0 גם כשהקובץ לא ריק) מול גודל
        // היעד בפועל, בדיוק כמו בביצוע המקורי (performSort).
        val restoredLength = restored.length()
        if (restoredLength != bytesCopied) {
            return false
        }

        movedFile.delete()
        true
    } catch (e: Exception) {
        false
    }
}

fun performUndo(context: Context, batch: UndoBatch) {
    batch.actions.forEach { action ->
        when (action) {
            is UndoAction.Rename -> undoRename(context, action.folderUri, action.newName, action.oldName)
            is UndoAction.Move -> undoMove(context, action.record)
            is UndoAction.Tag -> undoTag(context, action.folderUri, action.fileName, action.oldFrames)
        }
    }
}

// שחזור קבוצת פרטים שמורה בהיסטוריה - עובד דרך URIs שמורים, לא דורש שהאפליקציה
// עדיין תחזיק הפניות חיות, ולכן עובד גם אחרי סגירת האפליקציה/זמן רב. מקבל
// רשימת פרטים (לא רשומה שלמה) כדי לאפשר גם שחזור פרטני של חלק מהקבצים בלבד.
fun restoreHistoryDetails(context: Context, details: List<HistoryDetail>): Triple<Int, Int, List<HistoryDetail>> {
    var success = 0
    var failed = 0
    val succeeded = mutableListOf<HistoryDetail>()
    details.forEach { d ->
        if (d.restored) return@forEach // כבר שוחזר בעבר - מדלגים (לא נספר ככישלון)
        val ok = try {
            when (d.kind) {
                "rename" -> {
                    val folderUri = d.folderUri?.let { Uri.parse(it) }
                    val newName = d.newName
                    val oldName = d.oldName
                    if (folderUri != null && newName != null && oldName != null) {
                        undoRename(context, folderUri, newName, oldName)
                    } else false
                }
                "move" -> {
                    val destDirUri = d.destDirUri?.let { Uri.parse(it) }
                    val originalParentUri = d.originalParentUri?.let { Uri.parse(it) }
                    val fileName = d.fileName
                    val originalName = d.originalName
                    if (destDirUri != null && originalParentUri != null && fileName != null && originalName != null) {
                        // fromSingleUri עטף את ה-URI כקובץ בודד לקריאה בלבד (listFiles/createFile
                        // לא נתמכים ותמיד נכשלים) - fromTreeUri כן תומך בניווט תיקייה מלא, וזה
                        // עובד גם על URI של תת-תיקייה (לא רק שורש העץ), כי ה-URI כבר מכיל את
                        // מזהה העץ ואת מזהה המסמך של התיקייה הספציפית הזו.
                        val destDir = DocumentFile.fromTreeUri(context, destDirUri)
                        val originalParent = DocumentFile.fromTreeUri(context, originalParentUri)
                        if (destDir != null && originalParent != null) {
                            undoMove(context, MoveRecord(destDir, fileName, originalParent, originalName))
                        } else false
                    } else false
                }
                "tag" -> {
                    val folderUri = d.folderUri?.let { Uri.parse(it) }
                    val fileName = d.fileName
                    val oldFrames = d.oldFrames
                    if (folderUri != null && fileName != null && oldFrames != null) {
                        undoTag(context, folderUri, fileName, oldFrames)
                    } else false
                }
                else -> false
            }
        } catch (e: Exception) {
            false
        }
        if (ok) { success++; succeeded.add(d) } else failed++
    }
    return Triple(success, failed, succeeded)
}

// פותח תיקייה באפליקציית הקבצים של המכשיר. מחזיר false אם אין אפליקציה שיודעת
// לפתוח (או שהמערכת מסרבת) - הקורא מציג הודעה.
fun openFolderInFiles(context: Context, uriString: String?): Boolean {
    if (uriString == null) return false
    return try {
        val uri = Uri.parse(uriString)
        val docUri = if (DocumentsContract.isDocumentUri(context, uri)) uri
        else DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }
}
