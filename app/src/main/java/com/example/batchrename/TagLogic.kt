package com.example.batchrename

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

// ==================== לוגיקת תיוג MP3 ====================
// שלב ראשון בתהליך: תיוג -> שינוי שמות -> מיון. התיוג כותב לכל קובץ MP3:
//   כותרת = שם השיר (החלק שאחרי " - " בשם הקובץ)
//   אמן + אמן האלבום = שם האמן (החלק שלפני " - ")
//   אלבום = "<אמן> סינגלים"  <- זה בדיוק מה שמסך המיון מחפש בתגיות.
//   שנה = השנה הנוכחית
// הכתיבה עצמה נעשית ב-Id3TagEditor (Java), שמשנה רק ארבעה פריימים ומשאיר
// את כל שאר התגית (תמונת עטיפה וכו') ואת האודיו בדיוק כפי שהם.

// התגיות שכבר קיימות בקובץ (null = אין) - כדי להציג בכרטיס מה בדיוק ישתנה.
data class TagCurrent(
    val title: String?,
    val artist: String?,
    val album: String?,
    val albumArtist: String?,
    val year: String?
)

data class TagItem(
    val documentFile: DocumentFile,
    val fileName: String,
    val current: TagCurrent,
    val artist: MutableState<String>,
    val title: MutableState<String>,
    // null = שם הקובץ בתבנית "אמן - שיר" תקינה; אחרת הסבר מה לא ברור בשם
    val formatIssue: String?,
    val checked: MutableState<Boolean>,
    // בחירת מה ייכתב בשדה האלבום כשיש כמה אמנים: שמות שהוסרו + האם להשאיר את המילה "סינגלים".
    val albumOff: MutableState<Set<String>> = mutableStateOf(emptySet()),
    val albumSingles: MutableState<Boolean> = mutableStateOf(true)
)

// oldFrames = הפריימים הישנים (כותרת/אמן/אלבום/אמן אלבום) בצורה מסודרת - מה שנדרש לביטול מדויק.
data class TagRecord(val fileName: String, val oldFrames: String, val displayTo: String)

data class TagRunResult(val successCount: Int, val failures: List<FailureDetail>, val records: List<TagRecord>, val stopped: Boolean = false)

data class TagScanResult(val items: List<TagItem>, val alreadyTagged: Int)

fun tagAlbumFor(artist: String): String = "$artist $SINGLES_WORD"

// ---------- פיצול שם אמן לכמה אמנים (לבחירה בשדה האלבום) ----------
// names = השמות; seps[i] = המפריד שבין names[i] ל-names[i+1] (כפי שנכתב במקור, למשל "&").
class ArtistParts(val names: List<String>, val seps: List<String>)

private val ARTIST_PART_SPLITTER = Regex("""\s*[,;&+/\\]\s*|\s+(?:feat\.?|ft\.?|and|vs\.?|x)\s+""", RegexOption.IGNORE_CASE)

fun splitArtistParts(artist: String): ArtistParts {
    val a = normalizeName(artist)
    val names = ArrayList<String>()
    val seps = ArrayList<String>()
    var last = 0
    var pendingSep: String? = null
    for (m in ARTIST_PART_SPLITTER.findAll(a)) {
        val seg = a.substring(last, m.range.first).trim()
        if (seg.isNotEmpty()) {
            if (names.isNotEmpty()) seps.add(pendingSep ?: "&")
            names.add(seg)
        }
        pendingSep = m.value.trim()
        last = m.range.last + 1
    }
    val tail = a.substring(last).trim()
    if (tail.isNotEmpty()) {
        if (names.isNotEmpty()) seps.add(pendingSep ?: "&")
        names.add(tail)
    }
    return ArtistParts(names, seps)
}

private fun joinWithSep(sep: String): String = if (sep == "," || sep == ";") "$sep " else " $sep "

// האלבום לפי בחירת המשתמש. בלי שינוי בבחירה - בדיוק כמו קודם ("<אמן> סינגלים").
// אמן יחיד תמיד נשאר בברירת המחדל.
fun tagAlbumFor(artist: String, off: Set<String>, singles: Boolean): String {
    val parts = splitArtistParts(artist)
    if (parts.names.size < 2) return tagAlbumFor(artist)
    val selected = parts.names.indices.filter { parts.names[it] !in off }
    if (selected.isEmpty()) return tagAlbumFor(artist)
    if (selected.size == parts.names.size && singles) return tagAlbumFor(artist)
    val sb = StringBuilder()
    selected.forEachIndexed { k, idx ->
        when {
            k == 0 -> sb.append(parts.names[idx])
            // שני אמנים: מחברים ביניהם ב-"&" תמיד
            selected.size == 2 -> sb.append(" & ").append(parts.names[idx])
            else -> sb.append(joinWithSep(parts.seps[idx - 1])).append(parts.names[idx])
        }
    }
    if (singles) sb.append(' ').append(SINGLES_WORD)
    return sb.toString()
}

fun tagAlbumFor(item: TagItem): String =
    tagAlbumFor(normalizeName(item.artist.value), item.albumOff.value, item.albumSingles.value)

// שם האמן בתגיות (אמן ואמן האלבום): כששני אמנים, מחברים ביניהם ב-"&". שלושה ויותר - כמו שנכתב.
fun tagArtistFor(artist: String): String {
    val parts = splitArtistParts(artist)
    return if (parts.names.size == 2) "${parts.names[0]} & ${parts.names[1]}" else artist
}

// השנה הנוכחית (לועזית, 4 ספרות) - נכתבת לשדה השנה בכל קובץ שמתויג.
fun tagYearNow(): String = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()

// ---------- זיהוי "אולי כמה אמנים" ----------
// מפרידים מפורשים בשם האמן: פסיק, &, +, /, ;, או מילים כמו feat / ft / and / x / vs
private val ARTIST_LIST_SEPARATORS = Regex("""[,;&+/\\]|(^|\s)(feat\.?|ft\.?|and|vs\.?|x)(\s|$)""", RegexOption.IGNORE_CASE)

// מחזיר הסבר אם השם נראה כמו כמה אמנים, או null אם הוא נראה כאמן יחיד.
// סדר הבדיקות: (1) תיקיית אמן קיימת באותו שם (2) רשימת אמנים מאושרים (3) זיהוי לפי צורת השם.
// בעברית "ו" מחוברת למילה ("אברהם ומרדכי"), ולכן כל מילה שאינה הראשונה
// ומתחילה ב-ו' נחשבת חשודה - וגם שמות תקינים (למשל "ארי וויס") ייתפסו עד שיאושרו פעם אחת.
fun artistSuspicion(artist: String, knownArtists: Set<String>, approved: Set<String>): String? {
    val key = normalizeName(artist).lowercase()
    if (key.isEmpty()) return "שם האמן ריק"
    if (key in knownArtists || key in approved) return null
    if (ARTIST_LIST_SEPARATORS.containsMatchIn(key)) return "אולי כמה אמנים"
    val words = key.split(' ')
    if (words.drop(1).any { it.startsWith("ו") }) return "אולי כמה אמנים"
    return null
}

// שמות תיקיות האמנים הקיימות בתיקיית האב הקבועה (אות / אמן), באותיות קטנות ומנורמלים.
fun loadKnownArtists(context: Context, rootUriString: String?): Set<String> {
    if (rootUriString == null) return emptySet()
    return try {
        val root = DocumentFile.fromTreeUri(context, Uri.parse(rootUriString)) ?: return emptySet()
        val out = HashSet<String>()
        fastListChildren(context, root).filter { it.isDir }.forEach { letter ->
            val letterDoc = DocumentFile.fromTreeUri(
                context, DocumentsContract.buildDocumentUriUsingTree(root.uri, letter.docId)
            ) ?: return@forEach
            fastListChildren(context, letterDoc).filter { it.isDir }.forEach { out.add(normalizeName(it.name).lowercase()) }
        }
        out
    } catch (e: Exception) {
        emptySet()
    }
}

// ---------- סריקה ----------
// סורקת רק את הקבצים שישירות בתיקייה (כמו מסך שינוי השמות), רק MP3 עם " - " בשם.
// קבצים שכבר מתויגים בדיוק כמו שהיינו כותבים - לא מוצגים (כך אי אפשר לקבל "סינגלים סינגלים").
suspend fun scanTagFolder(
    context: Context,
    folderUri: Uri,
    ignoreList: List<String>,
    knownArtists: Set<String>,
    approvedArtists: Set<String>,
    onProgress: (Int, Int) -> Unit = { _, _ -> }
): TagScanResult {
    val tree = DocumentFile.fromTreeUri(context, folderUri) ?: return TagScanResult(emptyList(), 0)
    val candidates = fastListChildren(context, tree).filter { c ->
        !c.isDir && c.name.endsWith(".mp3", ignoreCase = true) && c.name.contains(" - ") && !isIgnoredFile(c.name, ignoreList)
    }
    val total = candidates.size
    val processed = AtomicInteger(0)
    val already = AtomicInteger(0)
    val semaphore = Semaphore(6)

    val results = coroutineScope {
        candidates.map { c ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val item = try {
                        buildTagItem(context, tree, c, knownArtists, approvedArtists, already)
                    } catch (e: Exception) {
                        null
                    }
                    onProgress(processed.incrementAndGet(), total)
                    item
                }
            }
        }.awaitAll()
    }
    // קודם החשודים (לא מסומנים), אחר כך השאר - לפי שם.
    val items = results.filterNotNull().sortedWith(compareBy<TagItem>({ it.checked.value }, { it.fileName }))
    return TagScanResult(items, already.get())
}

private fun buildTagItem(
    context: Context,
    tree: DocumentFile,
    child: ChildInfo,
    knownArtists: Set<String>,
    approvedArtists: Set<String>,
    alreadyCounter: AtomicInteger
): TagItem? {
    val doc = DocumentFile.fromTreeUri(context, DocumentsContract.buildDocumentUriUsingTree(tree.uri, child.docId)) ?: return null
    val base = child.name.dropLast(4) // ".mp3"
    val parts = base.split(" - ")
    val artist: String
    val title: String
    val issue: String?
    if (parts.size == 2) {
        artist = parts[0].trim()
        title = parts[1].trim()
        issue = if (artist.isEmpty() || title.isEmpty()) "חסר אמן או שיר בשם הקובץ" else null
    } else {
        // יותר ממקף אחד: אי אפשר לדעת מה האמן ומה השיר. ניחוש ראשוני (עד המקף הראשון), לא מסומן.
        artist = parts.first().trim()
        title = parts.drop(1).joinToString(" - ").trim()
        issue = "יותר ממקף אחד - בדוק אמן ושיר"
    }

    val current = readCurrentTags(context, doc)
    if (issue == null && isAlreadyTagged(current, artist, title)) {
        alreadyCounter.incrementAndGet()
        return null
    }

    val flagged = issue != null || artistSuspicion(artist, knownArtists, approvedArtists) != null
    // כששם האמן מכיל כמה אמנים, המתג "סינגלים" כבוי כברירת מחדל (המשתמש יכול להדליק אותו במסך התיוג)
    val multiArtists = splitArtistParts(normalizeName(artist)).names.size >= 2
    return TagItem(
        doc, child.name, current, mutableStateOf(artist), mutableStateOf(title), issue, mutableStateOf(!flagged),
        mutableStateOf(emptySet()), mutableStateOf(!multiArtists)
    )
}

private fun readCurrentTags(context: Context, doc: DocumentFile): TagCurrent {
    val none = TagCurrent(null, null, null, null, null)
    return try {
        context.contentResolver.openInputStream(doc.uri)?.use { s ->
            val info = Id3TagEditor.read(s)
            if (!info.hadTag) return@use none
            val ids = Id3TagEditor.idsFor(info.major)
            fun text(i: Int): String? =
                Id3TagEditor.decodeText(Id3TagEditor.find(info.frames, ids[i]))?.let { normalizeName(it) }?.takeIf { it.isNotEmpty() }
            TagCurrent(text(0), text(1), text(2), text(3), text(4))
        } ?: none
    } catch (e: Exception) {
        none
    }
}

// כבר מתויג בדיוק כמו שהיינו כותבים. שנה: מספיק שיש ערך כלשהו (כדי שקבצים שתויגו
// בשנה קודמת לא יוצגו שוב בכל שנה).
private fun isAlreadyTagged(cur: TagCurrent, artist: String, title: String): Boolean {
    val a = normalizeName(artist)
    return cur.year != null && cur.title == normalizeName(title) && cur.artist == a &&
        albumMatchesArtist(cur.album, a) && cur.albumArtist == a
}

// האלבום הקיים תואם: או ברירת המחדל, או (כשיש כמה אמנים) הרכב שנבחר מתוכם -
// כדי שקובץ שתויג עם בחירה כזו לא יופיע שוב בסריקה הבאה.
private fun albumMatchesArtist(album: String?, artist: String): Boolean {
    if (album == null) return false
    if (album == tagAlbumFor(artist)) return true
    val parts = splitArtistParts(artist)
    if (parts.names.size < 2) return false
    val all = parts.names.map { it.lowercase() }.toSet()
    var rest = album.trim()
    if (rest.endsWith(SINGLES_WORD)) rest = rest.removeSuffix(SINGLES_WORD).trim()
    if (rest.isEmpty()) return false
    val chosen = splitArtistParts(rest).names
    return chosen.isNotEmpty() && chosen.all { it.lowercase() in all }
}

// ---------- כתיבה / ביטול ----------

internal class Mp3RewritePlan(val major: Int, val frames: List<Id3TagEditor.Frame>)

fun serializeFrames(frames: List<Id3TagEditor.Frame>): String =
    frames.joinToString("\n") { "${it.id}|${it.flags}|${Base64.encodeToString(it.data, Base64.NO_WRAP)}" }

fun deserializeFrames(s: String): List<Id3TagEditor.Frame> =
    s.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
        val p = line.split('|')
        if (p.size != 3) null
        else try {
            Id3TagEditor.Frame(p[0], p[1].toInt(), Base64.decode(p[2], Base64.NO_WRAP))
        } catch (e: Exception) {
            null
        }
    }.toList()

fun performTag(context: Context, items: List<TagItem>, shouldCancel: () -> Boolean = { false }, onProgress: (Int, Int) -> Unit): TagRunResult {
    var success = 0
    val failures = mutableListOf<FailureDetail>()
    val records = mutableListOf<TagRecord>()
    val total = items.size

    cleanStaleTagTemp(context)

    var stopped = false
    items.forEachIndexed { index, item ->
        if (stopped) return@forEachIndexed
        if (shouldCancel()) { stopped = true; return@forEachIndexed }
        onProgress(index + 1, total)
        val artist = normalizeName(item.artist.value)
        val title = normalizeName(item.title.value)
        if (artist.isEmpty() || title.isEmpty()) {
            failures.add(FailureDetail(item.fileName, "חסר שם אמן או שם שיר"))
            return@forEachIndexed
        }
        val album = tagAlbumFor(item)
        val year = tagYearNow()
        var oldSerialized = ""
        val error = rewriteMp3(context, item.documentFile) { info ->
            val major = if (info.hadTag) info.major else 3
            val ids = Id3TagEditor.idsFor(major)
            oldSerialized = serializeFrames(info.frames.filter { it.id in ids })
            val kept = info.frames.filter { it.id !in ids }
            Mp3RewritePlan(
                major,
                kept + listOf(
                    Id3TagEditor.textFrame(ids[0], title),
                    Id3TagEditor.textFrame(ids[1], tagArtistFor(artist)),
                    Id3TagEditor.textFrame(ids[2], album),
                    Id3TagEditor.textFrame(ids[3], tagArtistFor(artist)),
                    Id3TagEditor.latin1Frame(ids[4], year)
                )
            )
        }
        if (error == null) {
            success++
            // שם התיקייה לאמן (בלי המילה "סינגלים"), כמו שהמיון מחפש אותו
            val folderName = sanitizeFileName(normalizeName(album.replace(SINGLES_WORD, "").trim().trim(',').trim()))
            if (folderName.isNotBlank()) AppPrefs.rememberTagged(context, item.documentFile.uri.toString(), folderName)
            records.add(TagRecord(item.fileName, oldSerialized, "כותרת: $title · אמן: $artist · אלבום: $album · שנה: $year"))
        } else {
            failures.add(FailureDetail(item.fileName, error))
        }
    }
    return TagRunResult(success, failures, records, stopped)
}

// מחזיר את התגיות הקודמות של הקובץ (חמשת הפריימים שהוחלפו, כולל השנה). אם לא היו - הם פשוט מוסרים,
// ואם לא נשאר בתגית כלום - התגית כולה מוסרת (כמו שהקובץ היה לפני התיוג).
fun undoTag(context: Context, folderUri: Uri, fileName: String, oldFrames: String): Boolean {
    return try {
        val folder = DocumentFile.fromTreeUri(context, folderUri) ?: return false
        val file = folder.findChildByName(fileName) ?: return false
        val old = deserializeFrames(oldFrames)
        rewriteMp3(context, file) { info ->
            val major = if (info.hadTag) info.major else 3
            val ids = Id3TagEditor.idsFor(major)
            val idLen = if (major == 2) 3 else 4
            val kept = info.frames.filter { it.id !in ids }
            Mp3RewritePlan(major, kept + old.filter { it.id.length == idLen })
        } == null
    } catch (e: Exception) {
        false
    }
}

// כתיבה בטוחה של קובץ MP3 דרך SAF:
//  1. מעתיקים את המקור לקובץ זמני (גיבוי) ב-cache.
//  2. כותבים קובץ חדש (תגית חדשה + האודיו המקורי) ל-cache ומאמתים: התגית נקראת בחזרה
//     בדיוק כפי שנכתבה, והאודיו זהה בייט-בבייט (אורך + CRC).
//  3. כותבים את הקובץ החדש על המקור ומאמתים שוב מול מה שנקרא בפועל מהיעד.
//  4. אם משהו נכשל אחרי שהתחלנו לכתוב על המקור - משחזרים אותו מהגיבוי.
// מחזיר null בהצלחה, אחרת הודעת שגיאה.
internal fun rewriteMp3(context: Context, doc: DocumentFile, plan: (Id3TagEditor.TagInfo) -> Mp3RewritePlan): String? {
    val dir = File(context.cacheDir, "tagwork")
    dir.mkdirs()
    var orig: File? = null
    var out: File? = null
    var destTouched = false
    try {
        val origFile = File.createTempFile("orig", ".mp3", dir).also { orig = it }
        val outFile = File.createTempFile("new", ".mp3", dir).also { out = it }

        val input = context.contentResolver.openInputStream(doc.uri) ?: return "לא ניתן לקרוא את הקובץ"
        input.use { i -> FileOutputStream(origFile).use { o -> i.copyTo(o) } }

        val info = FileInputStream(origFile).use { Id3TagEditor.read(it) }
        val p = plan(info)

        val stats = FileInputStream(origFile).use { src ->
            BufferedOutputStream(FileOutputStream(outFile)).use { dst ->
                Id3TagEditor.write(src, info.audioStart, dst, p.major, p.frames)
            }
        }

        // אימות הקובץ החדש לפני שנוגעים במקור
        val info2 = FileInputStream(outFile).use { Id3TagEditor.read(it) }
        val expectedStart: Long
        if (p.frames.isEmpty()) {
            expectedStart = 0L
        } else {
            if (!info2.hadTag || info2.frames.size != p.frames.size) return "אימות התגית נכשל"
            for (k in p.frames.indices) {
                val a = p.frames[k]
                val b = info2.frames[k]
                if (a.id != b.id || a.flags != b.flags || !a.data.contentEquals(b.data)) return "אימות התגית נכשל"
            }
            expectedStart = info2.audioStart
        }
        val chk = FileInputStream(outFile).use { Id3TagEditor.audioStats(it, expectedStart) }
        if (chk.length != stats.length || chk.crc != stats.crc) return "אימות האודיו נכשל"

        val outStats = FileInputStream(outFile).use { Id3TagEditor.audioStats(it, 0) }

        destTouched = true
        val os = context.contentResolver.openOutputStream(doc.uri, "wt")
        if (os == null) {
            destTouched = false
            return "לא ניתן לכתוב לקובץ"
        }
        os.use { o -> FileInputStream(outFile).use { it.copyTo(o) } }

        if (!destMatches(context, doc, outStats.length, outStats.crc)) {
            return if (restoreOriginal(context, doc, origFile)) "הכתיבה נכשלה - הקובץ המקורי שוחזר"
            else "הכתיבה נכשלה והקובץ עלול להיות פגום"
        }
        return null
    } catch (e: Exception) {
        val o = orig
        if (destTouched && o != null) {
            return if (restoreOriginal(context, doc, o)) "הכתיבה נכשלה - הקובץ המקורי שוחזר"
            else "הכתיבה נכשלה והקובץ עלול להיות פגום"
        }
        return e.message ?: "שגיאה לא ידועה"
    } finally {
        try { orig?.delete() } catch (e: Exception) { }
        try { out?.delete() } catch (e: Exception) { }
    }
}

private fun destMatches(context: Context, doc: DocumentFile, length: Long, crc: Long): Boolean {
    return try {
        context.contentResolver.openInputStream(doc.uri)?.use { s ->
            val st = Id3TagEditor.audioStats(s, 0)
            st.length == length && st.crc == crc
        } ?: false
    } catch (e: Exception) {
        false
    }
}

private fun restoreOriginal(context: Context, doc: DocumentFile, orig: File): Boolean {
    return try {
        val st = FileInputStream(orig).use { Id3TagEditor.audioStats(it, 0) }
        val os = context.contentResolver.openOutputStream(doc.uri, "wt") ?: return false
        os.use { o -> FileInputStream(orig).use { it.copyTo(o) } }
        destMatches(context, doc, st.length, st.crc)
    } catch (e: Exception) {
        false
    }
}

// קבצים זמניים שנשארו מריצה שנקטעה (למשל האפליקציה נהרגה באמצע) - מנקים ישנים.
private fun cleanStaleTagTemp(context: Context) {
    try {
        val cutoff = System.currentTimeMillis() - 60L * 60 * 1000
        File(context.cacheDir, "tagwork").listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    } catch (e: Exception) {
        // לא קריטי
    }
}
