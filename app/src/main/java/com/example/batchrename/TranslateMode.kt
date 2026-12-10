package com.example.batchrename

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Translate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ==================== מצב "תרגום שמות לעברית" ====================
// סורק תיקייה, מתרגם את שמות הקבצים באנגלית לעברית (בלי הסיומת), ומציג תצוגה
// מקדימה עם בחירה לפני שינוי השם בפועל. הכול רץ על המכשיר ובלי אינטרנט:
// מילון מובנה למילים נפוצות + תעתיק פונטי לשאר (ראה HebrewTranslit).

// סורק את התיקייה ומחזיר פריטים לשינוי שם. קבצים בלי אותיות לטיניות בשם
// (כבר בעברית) מדולגים, וכך גם קבצים שהתרגום לא שינה בהם דבר.
internal fun scanTranslateFolder(context: Context, uri: Uri, ignoreList: List<String>): List<RenameItem> {
    val tree = DocumentFile.fromTreeUri(context, uri) ?: return emptyList()
    val result = ArrayList<RenameItem>()
    tree.listFiles().forEach { file ->
        if (!file.isFile) return@forEach
        val name = file.name ?: return@forEach
        if (isIgnoredFile(name, ignoreList)) return@forEach
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        if (!HebrewTranslit.hasLatin(base)) return@forEach
        val newName = normalizeName(HebrewTranslit.translateName(base)) + ext
        if (newName != name) result.add(RenameItem(file, name, newName, mutableStateOf(true)))
    }
    return result
}

// ---------- מעבר דרך Google Translate (בהעתק-הדבק) ----------
// ל-Google Translate אין ממשק לאפליקציות אחרות, אז עובדים דרך הלוח: מעתיקים אליו את
// שמות הקבצים (שורה לקובץ), המשתמש מתרגם שם (גם אופליין, לפי החבילות שהורדו), מעתיק
// את התוצאה וחוזר - ואנחנו מחזירים כל שורה לקובץ שלה.
private const val GOOGLE_TRANSLATE_PACKAGE = "com.google.android.apps.translate"
private const val GOOGLE_CHUNK_CHARS = 4500 // המגבלה של Google Translate היא 5000 תווים
private val HEBREW_LETTER = Regex("[\\u05D0-\\u05EA]")

private fun baseOf(name: String): String {
    val dot = name.lastIndexOf('.')
    return if (dot > 0) name.substring(0, dot) else name
}

private fun extOf(name: String): String {
    val dot = name.lastIndexOf('.')
    return if (dot > 0) name.substring(dot) else ""
}

// קטע באנגלית: מילים (עם גרש פנימי) שמחוברות ביניהן ברווחים או בקו תחתון.
// רק קטעים כאלה נשלחים ל-Google Translate - עברית, מספרים ומפרידים נשארים במקומם.
private val ENGLISH_RUN = Regex("[A-Za-z]+(?:['\u2019][A-Za-z]+)*(?:[ _]+[A-Za-z]+(?:['\u2019][A-Za-z]+)*)*")

// שם קובץ מפורק לחלקים: (true, קטע באנגלית) / (false, כל השאר כמו שהוא)
private class GoogleEntry(val item: RenameItem, val parts: List<Pair<Boolean, String>>) {
    // השורות שנשלחות לתרגום: קו תחתון כרווח, ובלי שורות חדשות בתוך קטע
    val runs: List<String>
        get() = parts.filter { it.first }.map { it.second.replace('_', ' ').replace('\n', ' ').replace('\r', ' ').trim() }
}

// null = אין בשם אף קטע באנגלית, ולכן אין מה לשלוח
private fun googleEntryFor(item: RenameItem): GoogleEntry? {
    val base = baseOf(item.oldName)
    val parts = ArrayList<Pair<Boolean, String>>()
    var pos = 0
    for (m in ENGLISH_RUN.findAll(base)) {
        if (m.range.first > pos) parts.add(false to base.substring(pos, m.range.first))
        parts.add(true to m.value)
        pos = m.range.last + 1
    }
    if (parts.none { it.first }) return null
    if (pos < base.length) parts.add(false to base.substring(pos))
    return GoogleEntry(item, parts)
}

private fun buildGoogleChunks(items: List<RenameItem>): List<List<GoogleEntry>> {
    val chunks = ArrayList<List<GoogleEntry>>()
    var cur = ArrayList<GoogleEntry>()
    var len = 0
    for (entry in items.mapNotNull { googleEntryFor(it) }) {
        val l = entry.runs.sumOf { it.length + 1 }
        if (cur.isNotEmpty() && len + l > GOOGLE_CHUNK_CHARS) {
            chunks.add(cur); cur = ArrayList(); len = 0
        }
        cur.add(entry); len += l
    }
    if (cur.isNotEmpty()) chunks.add(cur)
    return chunks
}

// מנקה שורה מתורגמת לשם קובץ תקין: בלי תווים אסורים ובלי רווחים כפולים.
private fun cleanTranslatedLine(line: String): String =
    normalizeName(line.replace(Regex("[/\\\\:*?\"<>|]"), " "))

private fun readClipboardText(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
    val clip = cm.primaryClip ?: return ""
    if (clip.itemCount == 0) return ""
    return clip.getItemAt(0).coerceToText(context)?.toString() ?: ""
}

// כפתור גלולה בסגנון האפליקציה. solid = סגול מלא עם טקסט לבן (פעולה ראשית) - בולט גם במצב כהה;
// אחרת גלולה אפורה עם מסגרת במצב כהה (כמו "בטל הכל").
@Composable
private fun TranslatePill(label: String, icon: ImageVector? = null, solid: Boolean = true, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val fg = if (solid) Color.White else colors.mutedText
    Surface(
        onClick = onClick, shape = RoundedCornerShape(50),
        color = if (solid) Primary else colors.oldChip,
        border = if (!solid && colors.isDark) BorderStroke(1.dp, colors.mutedText.copy(alpha = 0.35f)) else null,
        shadowElevation = if (solid) 3.dp else 0.dp
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg)
        }
    }
}

@Composable
fun ColumnScope.TranslateScreen(pickRequest: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current

    var folderUri by remember { mutableStateOf<Uri?>(null) }
    var items by remember { mutableStateOf(listOf<RenameItem>()) }
    var busy by remember { mutableStateOf(false) }          // סריקה + תרגום
    var running by remember { mutableStateOf(false) }       // שינוי שמות בפועל
    var progress by remember { mutableStateOf(0 to 0) }
    var statusText by remember { mutableStateOf("") }
    var statusOk by remember { mutableStateOf(true) }
    var failures by remember { mutableStateOf(listOf<FailureDetail>()) }
    var done by remember { mutableStateOf(false) }

    // ---- מעבר דרך Google Translate ----
    var googleChunks by remember { mutableStateOf(listOf<List<GoogleEntry>>()) }
    var googleIdx by remember { mutableStateOf(0) }          // החלק הנוכחי (ממתין להעתקה או להדבקה)
    var googleWaiting by remember { mutableStateOf(false) }  // החלק הועתק ומחכים להדבקת התרגום
    var googleApplied by remember { mutableStateOf(0) }

    // שירות החזית מגביר את סיכוי ההישרדות של התהליך בזמן שהמשתמש בתוך Google Translate
    val googleActiveNow = rememberUpdatedState(googleChunks.isNotEmpty())
    DisposableEffect(Unit) {
        onDispose { if (googleActiveNow.value) OperationService.stop(context) }
    }

    fun googleCancel() {
        googleChunks = emptyList(); googleIdx = 0; googleWaiting = false; googleApplied = 0
        OperationService.stop(context)
    }

    fun scan(uri: Uri) {
        if (busy || running) return
        scope.launch {
            busy = true
            statusText = ""
            failures = emptyList()
            done = false
            items = emptyList()
            googleCancel()
            try {
                val found = withContext(Dispatchers.IO) { scanTranslateFolder(context, uri, AppPrefs.getIgnoreList(context)) }
                items = found
                if (found.isEmpty()) {
                    statusText = "לא נמצאו קבצים עם שמות באנגלית לתרגום"; statusOk = false
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                statusText = e.message ?: "שגיאה בתרגום"; statusOk = false
            } finally {
                busy = false
            }
        }
    }

    fun googleSend(index: Int) {
        val chunk = googleChunks.getOrNull(index) ?: return
        val text = chunk.flatMap { it.runs }.joinToString("\n")
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm == null) {
            Toast.makeText(context, "לא ניתן לגשת ללוח", Toast.LENGTH_SHORT).show()
            return
        }
        cm.setPrimaryClip(ClipData.newPlainText("names", text))
        googleIdx = index
        googleWaiting = true
        val intent = context.packageManager.getLaunchIntentForPackage(GOOGLE_TRANSLATE_PACKAGE)
        if (intent == null) {
            Toast.makeText(context, "Google Translate לא נמצא במכשיר", Toast.LENGTH_LONG).show()
        } else {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(context, "לא ניתן לפתוח את Google Translate", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun googleStart() {
        if (items.isEmpty() || busy || running) return
        statusText = ""
        failures = emptyList()
        val chunks = buildGoogleChunks(items)
        if (chunks.isEmpty()) {
            statusText = "אין קבצים עם טקסט באנגלית לשליחה"; statusOk = false
            return
        }
        googleChunks = chunks
        googleApplied = 0
        OperationService.start(context, "ממתין לתרגום מ-Google Translate")
        googleSend(0)
    }

    fun googlePaste() {
        val idx = googleIdx
        val chunk = googleChunks.getOrNull(idx) ?: return
        val raw = readClipboardText(context).replace("\r", "")
        var lines = raw.split("\n").map { it.trim() }.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }
        val expected = chunk.sumOf { it.runs.size }
        // Google Translate לפעמים מוסיף שורות ריקות בין שורות - מנסים שוב בלעדיהן
        if (lines.size != expected) lines = lines.filter { it.isNotEmpty() }
        if (lines.size != expected) {
            statusText = "מספר השורות לא תואם: הודבקו ${lines.size}, ציפיתי ל-$expected. העתק שוב את כל התרגום מ-Google Translate"
            statusOk = false
            return
        }
        if (lines.count { HEBREW_LETTER.containsMatchIn(it) } < (lines.size + 1) / 2) {
            statusText = "בלוח אין תרגום לעברית (נראה שהועתק הטקסט המקורי). תרגם ב-Google Translate והעתק את התוצאה"
            statusOk = false
            return
        }
        // מחזירים כל שורה לקטע שלה בתוך שם הקובץ; כל מה שאינו קטע באנגלית נשאר כמו במקור
        val newNames = HashMap<Uri, String>()
        var li = 0
        chunk.forEach { entry ->
            val sb = StringBuilder()
            entry.parts.forEach { (isRun, text) ->
                if (isRun) {
                    val cleaned = cleanTranslatedLine(lines[li++])
                    sb.append(if (cleaned.isNotBlank()) cleaned else text)
                } else {
                    sb.append(text)
                }
            }
            val newBase = normalizeName(sb.toString())
            if (newBase.isNotBlank()) newNames[entry.item.documentFile.uri] = newBase + extOf(entry.item.oldName)
        }
        items = items.map { item -> newNames[item.documentFile.uri]?.let { item.copy(newName = it) } ?: item }
        googleApplied += newNames.size
        googleWaiting = false
        if (idx + 1 < googleChunks.size) {
            googleIdx = idx + 1
            statusText = "חלק ${idx + 1} מתוך ${googleChunks.size} הוחל. נשארו עוד חלקים - העתק את הבא"
            statusOk = true
        } else {
            statusText = "התרגום של Google הוחל על $googleApplied קבצים. בדוק את התצוגה המקדימה ואשר"
            statusOk = true
            googleCancel()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            folderUri = uri
            scan(uri)
        }
    }

    // לחיצה על "החלף תיקייה" בכותרת (רק לחיצה חדשה - לא ערך ישן מכניסה קודמת למצב)
    val initialPickRequest = remember { pickRequest }
    LaunchedEffect(pickRequest) {
        if (pickRequest != initialPickRequest && !busy && !running) picker.launch(null)
    }

    fun runRename(selected: List<RenameItem>) {
        val uri = folderUri ?: return
        if (running || busy) return
        scope.launch {
            var wl: PowerManager.WakeLock? = null
            running = true
            try {
                OperationService.start(context, "מתרגם שמות קבצים...")
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BatchRename:translate")
                wl?.acquire(5 * 60 * 1000L)

                // לא דורסים קבצים קיימים: פריט ששם היעד שלו כבר תפוס (או שמתכנס לאותו שם
                // עם פריט אחר) מדולג, ומדווח למשתמש.
                val dups = withContext(Dispatchers.IO) { findRenameDuplicateTargets(context, uri, selected) }
                val toRun = selected.filter { it.documentFile.uri !in dups }
                val skipped = selected.filter { it.documentFile.uri in dups }
                    .map { FailureDetail(it.oldName, "השם החדש כבר קיים או חוזר בקובץ אחר - דולג") }

                progress = 0 to toRun.size
                val result = withContext(Dispatchers.IO) {
                    performRename(context, uri, toRun) { d, t -> progress = d to t }
                }
                failures = skipped + result.failures
                statusOk = failures.isEmpty()
                statusText = "הושלם: ${result.successCount} הצליחו" + if (failures.isNotEmpty()) ", ${failures.size} לא בוצעו" else ""

                AppPrefs.addHistoryEntry(
                    context,
                    HistoryEntry(
                        "rename", result.successCount, failures.size, System.currentTimeMillis(),
                        details = result.renameRecords.map { (newName, oldName) ->
                            HistoryDetail("rename", oldName, newName, folderUri = uri.toString(), oldName = oldName, newName = newName)
                        }
                    )
                )
                postCompletionNotification(context, APP_NAME, "תרגום שמות הושלם: ${result.successCount} קבצים")
                googleCancel()
                if (result.successCount > 0) {
                    done = true
                    items = emptyList()
                } else {
                    scan(uri)
                }
            } finally {
                OperationService.stop(context)
                wl?.release()
                running = false
            }
        }
    }

    if (folderUri == null) {
        EmptyFolderPrompt(
            icon = Icons.Filled.Translate,
            title = "תרגום שמות לעברית",
            description = "בחר תיקייה, ושמות הקבצים באנגלית יתורגמו לעברית (הסיומת נשארת)",
            tip = "עובד בלי אינטרנט: מילים נפוצות מתורגמות, והשאר מתועתק לעברית. אפשר לבטל קבצים בתצוגה המקדימה",
            onClick = { picker.launch(null) }
        )
        return
    }

    // מוצג רק כשיש מה לתרגם
    if (items.isNotEmpty() && !busy && !running && googleChunks.isEmpty()) {
        Box(modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)) {
            TranslatePill("תרגום דרך Google Translate", Icons.Filled.Translate) { googleStart() }
        }
    }

    if (busy) {
        SkeletonScanningList("מתרגם שמות קבצים...")
        return
    }

    if (statusText.isNotEmpty()) StatusBanner(statusText, statusOk)
    if (failures.isNotEmpty()) FailuresPanel(failures)

    if (googleChunks.isNotEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp), color = colors.cardBg, shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    "Google Translate - חלק ${googleIdx + 1} מתוך ${googleChunks.size}",
                    fontWeight = FontWeight.Bold, fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    if (googleWaiting)
                        "השמות הועתקו ללוח. ב-Google Translate: בחר אנגלית ← עברית, הדבק בשדה, העתק את התרגום וחזור לכאן."
                    else
                        "לחץ כדי להעתיק את החלק הבא ולפתוח את Google Translate.",
                    fontSize = 12.sp, color = colors.mutedText
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (googleWaiting) {
                        TranslatePill("הדבק תרגום") { googlePaste() }
                        TranslatePill("העתק שוב ופתח", solid = false) { googleSend(googleIdx) }
                    } else {
                        TranslatePill("העתק ופתח את Google Translate", Icons.Filled.Translate) { googleSend(googleIdx) }
                    }
                    TranslatePill("בטל", solid = false) { googleCancel() }
                }
            }
        }
    }

    val checkedCount = items.count { it.checked.value }
    val allSelected = items.isNotEmpty() && checkedCount == items.size
    if (items.isNotEmpty()) {
        SelectAllRow(checkedCount, items.size, allSelected) {
            val v = !allSelected
            items.forEach { it.checked.value = v }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    Spacer(modifier = Modifier.height(4.dp))

    when {
        running -> {
            Text("משנה שמות...", color = colors.mutedText, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (progress.second > 0) {
                Text("${progress.first} / ${progress.second}", color = colors.mutedText, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        items.isEmpty() && done -> Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF2ECC71), modifier = Modifier.size(52.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text("תרגום השמות הושלם", fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(onClick = { folderUri?.let { scan(it) } }) {
                Text("סרוק את התיקייה שוב", color = Primary, fontSize = 12.sp)
            }
        }
        items.isEmpty() -> EmptyState(Icons.Filled.SearchOff, "לא נמצאו קבצים לתרגום")
        else -> {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(items) { item -> FileRenameCard(item, haptics) }
            }
            ConfirmButton("תרגם ושנה שמות ($checkedCount)", checkedCount > 0) {
                runRename(items.filter { it.checked.value })
            }
        }
    }
}
