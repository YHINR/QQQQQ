package com.example.batchrename;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * תרגום שמות מאנגלית לעברית - לגמרי בלי אינטרנט ובלי מודלים.
 *
 * שלוש שכבות, לפי הסדר:
 *  1. מילון מובנה: מילים נפוצות בשמות שירים ("love" -> "אהבה"), מילים עבריות שנכתבות באותיות
 *     לטיניות ("shabbos" -> "שבת") ושמות נפוצים ("avraham" -> "אברהם").
 *  2. כללי דקדוק קטנים: "the/a" נשמטים, "and/in/to" הופכים לאות שמוצמדת למילה הבאה,
 *     "my love" הופך ל"אהבה שלי".
 *  3. כל מילה שאינה במילון עוברת תעתיק פונטי לאותיות עבריות.
 *
 * זה לא תרגום חופשי: סדר המילים נשמר (חוץ מהכללים שלמעלה), והתעתיק הוא הערכה פונטית.
 * המחלקה בלי תלות באנדרואיד, כדי שאפשר יהיה לבדוק אותה בנפרד.
 */
public final class HebrewTranslit {

    private HebrewTranslit() {}

    private static final Pattern WORD = Pattern.compile("[A-Za-z]+(?:'[A-Za-z]+)*");
    private static final Pattern LATIN = Pattern.compile("[A-Za-z]");

    /** האם יש בטקסט אות לטינית (כלומר יש מה לתרגם). */
    public static boolean hasLatin(String s) {
        return LATIN.matcher(s).find();
    }

    // ---------------------------------------------------------------- מילון

    private static final Map<String, String> DICT = new HashMap<>();
    // מילים שמוצמדות כאות למילה הבאה
    private static final Map<String, String> PREFIX = new HashMap<>();
    // כינויי קניין: "my love" -> "אהבה שלי"
    private static final Map<String, String> POSSESSIVE = new HashMap<>();
    // שמות תואר מהמילון: כינוי קניין ("my") מחכה עד שם העצם שאחריהם
    private static final java.util.Set<String> ADJ = new java.util.HashSet<>(java.util.Arrays.asList(
        "good", "bad", "beautiful", "pretty", "big", "great", "small", "little", "tiny", "new", "old",
        "young", "happy", "sad", "holy", "free", "high", "low", "long", "short", "sweet", "golden",
        "real", "true", "strong", "weak", "brave", "wild", "quiet", "silent", "loud", "slow", "fast",
        "hot", "cold", "warm", "white", "black", "red", "blue", "green", "yellow", "pink", "special",
        "perfect", "crazy", "lonely", "eternal", "dear", "best", "better", "full"));
    // מילים שנשמטות לגמרי
    private static final java.util.Set<String> DROP = new java.util.HashSet<>();

    private static void add(String line) {
        int eq = line.indexOf('=');
        String value = line.substring(eq + 1);
        for (String key : line.substring(0, eq).split(",")) DICT.put(key.trim(), value);
    }

    static {
        for (String l : new String[] {
            // --- מילות יסוד ---
            "i=אני", "you=אתה", "we=אנחנו", "they=הם", "he=הוא", "she=היא", "it=זה", "me=אותי",
            "us=אותנו", "this=זה", "that=ההוא", "of=של", "with=עם", "without=בלי", "for=בשביל",
            "on=על", "by=מאת", "or=או", "not=לא", "no=לא", "yes=כן", 
            "who=מי", "what=מה", "why=למה", "when=מתי", "where=איפה", "how=איך", "all=הכל",
            "every=כל", "each=כל", "only=רק", "just=רק", "more=עוד", "most=הכי", "very=מאוד",
            "so=כל כך", "if=אם", "then=אז", "now=עכשיו", "here=כאן", "there=שם", "again=שוב",
            "still=עדיין", "always=תמיד", "never=אף פעם", "forever=לנצח", "today=היום",
            "tomorrow=מחר", "yesterday=אתמול", "up=למעלה", "down=למטה", "out=החוצה", "over=מעל",
            "under=מתחת", "after=אחרי", "before=לפני", "around=מסביב", "away=רחוק", "back=חזרה",
            "one=אחד", "two=שניים", "three=שלוש", "four=ארבע",
            "five=חמש", "six=שש", "seven=שבע", "eight=שמונה", "nine=תשע", "ten=עשר",
            "first=ראשון", "second=שני", "last=אחרון", "other=אחר", "another=עוד אחד",
            "many=הרבה", "much=הרבה", "some=כמה", "any=כל", "again=שוב",

            // --- שמות עצם נפוצים בשירים ---
            "love=אהבה", "heart=לב", "hearts=לבבות", "soul=נשמה", "souls=נשמות", "life=חיים",
            "world=עולם", "time=זמן", "times=זמנים", "day=יום", "days=ימים", "night=לילה",
            "nights=לילות", "morning=בוקר", "evening=ערב", "sun=שמש", "moon=ירח", "star=כוכב",
            "stars=כוכבים", "sky=שמיים", "heaven=שמיים", "earth=אדמה", "light=אור", "dark=חושך",
            "darkness=חושך", "fire=אש", "water=מים", "rain=גשם", "wind=רוח", "sea=ים",
            "ocean=אוקיינוס", "river=נהר", "mountain=הר", "mountains=הרים", "tree=עץ",
            "flower=פרח", "flowers=פרחים", "garden=גן", "field=שדה", "road=דרך", "way=דרך",
            "path=שביל", "door=דלת", "gate=שער", "gates=שערים", "window=חלון", "wall=קיר",
            "home=בית", "house=בית", "city=עיר", "land=ארץ", "country=ארץ", "village=כפר",
            "father=אבא", "dad=אבא", "daddy=אבא", "mother=אמא", "mom=אמא", "mommy=אמא",
            "brother=אח", "brothers=אחים", "sister=אחות", "son=בן", "daughter=בת",
            "child=ילד", "children=ילדים", "kids=ילדים", "kid=ילד", "baby=תינוק",
            "boy=ילד", "boys=ילדים", "girl=ילדה", "girls=ילדות", "man=איש", "men=אנשים",
            "woman=אישה", "women=נשים", "people=אנשים", "person=אדם", "friend=חבר",
            "friends=חברים", "family=משפחה", "wife=אישה", "husband=בעל", "bride=כלה",
            "groom=חתן", "wedding=חתונה", "king=מלך", "kings=מלכים", "queen=מלכה",
            "prince=נסיך", "princess=נסיכה", "angel=מלאך", "angels=מלאכים", "master=אדון",
            "lord=אדון", "god=אלוקים", "dream=חלום", "dreams=חלומות", "wish=משאלה",
            "hope=תקווה", "faith=אמונה", "prayer=תפילה", "prayers=תפילות", "miracle=נס",
            "miracles=ניסים", "blessing=ברכה", "peace=שלום", "war=מלחמה", "freedom=חירות",
            "truth=אמת", "joy=שמחה", "happiness=אושר", "tears=דמעות", "smile=חיוך",
            "voice=קול", "word=מילה", "words=מילים", "name=שם", "story=סיפור", "stories=סיפורים",
            "secret=סוד", "memory=זיכרון", "memories=זיכרונות", "journey=מסע", "wings=כנפיים",
            "bird=ציפור", "birds=ציפורים", "lion=אריה", "horse=סוס", "dove=יונה",
            "gold=זהב", "silver=כסף", "diamond=יהלום", "crown=כתר", "sword=חרב",
            "bread=לחם", "wine=יין", "cup=כוס", "table=שולחן", "candle=נר", "candles=נרות",
            "bell=פעמון", "bells=פעמונים", "train=רכבת", "car=מכונית", "ship=ספינה",
            "money=כסף", "gift=מתנה", "game=משחק", "party=מסיבה", "band=להקה", "show=הצגה",
            "year=שנה", "years=שנים", "week=שבוע", "month=חודש", "hour=שעה", "moment=רגע",
            "end=סוף", "beginning=התחלה", "start=התחלה", "begin=התחלה", "place=מקום",

            // --- שמות תואר ---
            "good=טוב", "bad=רע", "beautiful=יפה", "pretty=יפה", "big=גדול", "great=גדול",
            "small=קטן", "little=קטן", "tiny=זעיר", "new=חדש", "old=ישן", "young=צעיר",
            "happy=שמח", "sad=עצוב", "holy=קדוש", "free=חופשי", "high=גבוה", "low=נמוך",
            "long=ארוך", "short=קצר", "sweet=מתוק", "golden=זהוב", "silver=כסף", "real=אמיתי",
            "true=אמיתי", "strong=חזק", "weak=חלש", "brave=אמיץ", "wild=פראי", "quiet=שקט",
            "silent=שקט", "loud=רועש", "slow=איטי", "fast=מהיר", "hot=חם", "cold=קר",
            "warm=חם", "white=לבן", "black=שחור", "red=אדום", "blue=כחול", "green=ירוק",
            "yellow=צהוב", "pink=ורוד", "special=מיוחד", "perfect=מושלם", "crazy=משוגע",
            "lonely=בודד", "alone=לבד", "together=ביחד", "whole=שלם", "eternal=נצחי",
            "last=אחרון", "dear=יקר", "best=הכי טוב", "better=יותר טוב",

            // --- מונחי מוזיקה / קבצים ---
            "song=שיר", "songs=שירים", "music=מוזיקה", "album=אלבום", "single=סינגל",
            "singles=סינגלים", "track=רצועה", "tracks=רצועות", "dance=ריקוד", "dancing=ריקודים",
            "instrumental=אינסטרומנטלי", "remix=רמיקס", "mix=מיקס", "live=לייב", "clip=קליפ",
            "official=רשמי", "video=וידאו", "audio=אודיו", "lyrics=מילים", "version=גרסה",
            "cover=קאבר", "feat,ft,featuring=פיט", "vol=כרך", "volume=כרך", "part=חלק",
            "medley=מדליי", "choir=מקהלה", "orchestra=תזמורת", "concert=קונצרט",
            "wedding=חתונה", "intro=פתיחה", "outro=סיום", "demo=דמו", "radio=רדיו",
            "edit=עריכה", "acoustic=אקוסטי", "slow=איטי", "version=גרסה", "full=מלא",

            // --- מילים עבריות באותיות לטיניות ---
            "hashem=השם", "hashen=השם", "adon,adone=אדון", "olam=עולם", "melech,melech=מלך",
            "malech=מלך", "shalom=שלום", "chaim,haim,chayim=חיים", "emes,emet=אמת",
            "tefilla,tefila=תפילה", "tefillah=תפילה", "neshama,neshoma=נשמה", "nigun,niggun=ניגון",
            "nigunim=ניגונים", "hodu=הודו", "lecha=לך", "lamah,lama=למה", "ani=אני", "atah,ata=אתה",
            "ahava,ahavah=אהבה", "ahavat=אהבת", "avinu=אבינו", "malkeinu,malkeinu=מלכנו",
            "yerushalayim=ירושלים", "jerusalem=ירושלים", "tzion,zion=ציון", "eretz=ארץ",
            "yisrael,yisroel=ישראל", "israel=ישראל", "elokai=אלוקי", "elokim=אלוקים",
            "elokeinu=אלוקינו", "kadosh=קדוש", "moshiach,mashiach=משיח", "geula,geulah=גאולה",
            "bracha,brocha,brachah=ברכה", "tzaddik,tzadik=צדיק", "rebbe=רבי", "rabbi=רבי",
            "torah=תורה", "tora=תורה", "mitzvah,mitzva=מצווה", "mitzvos,mitzvot=מצוות",
            "shabbos,shabbat,shabbas,shabbes=שבת", "shabbosim=שבתות", "yom=יום", "tov=טוב",
            "mazel,mazal=מזל", "simcha,simchah=שמחה", "simchas,simchat=שמחת", "chuppah,chupa=חופה",
            "chanukah,chanuka,hanukkah,hanukah=חנוכה", "purim=פורים", "pesach=פסח", "passover=פסח",
            "succos,sukkos,sukkot=סוכות", "shavuos,shavuot=שבועות", "rosh=ראש", "hashanah,hashana=השנה",
            "kippur=כיפור", "yamim=ימים", "noraim,noraim=נוראים", "selichos,selichot=סליחות",
            "tishrei=תשרי", "elul=אלול", "nissan=ניסן", "adar=אדר", "av=אב", "tisha=תשעה",
            "chesed=חסד", "rachamim=רחמים", "tzedaka,tzedakah=צדקה", "emunah,emuna=אמונה",
            "bitachon=ביטחון", "teshuva,teshuvah=תשובה", "kedusha,kedushah=קדושה",
            "chassid,chasid=חסיד", "chassidim,chasidim=חסידים", "chassidus,chasidus=חסידות",
            "chabad=חב\"ד", "lubavitch=חב\"ד", "breslov=ברסלב", "bnei=בני", "beit,bais,beis=בית",
            "hamikdash=המקדש", "mikdash=מקדש", "kotel=כותל", "hallel=הלל", "shema=שמע",
            "amen=אמן", "halleluyah,hallelujah=הללויה", "yedid,yedidi=ידיד", "dodi=דודי",
            "yafa,yafe=יפה", "yaffa=יפה", "naomi=נעמי", "ribono,ribon=ריבון", "avoda,avodah=עבודה",
            "gam=גם", "ki=כי", "el=אל", "al=על", "lo=לא", "ken=כן", "od=עוד", "hayom=היום",
            "tamid=תמיד", "layla,laila=לילה", "boker=בוקר", "erev=ערב", "pitom=פתאום",
            "kol=קול", "kolot=קולות", "lev=לב", "libi=ליבי", "nefesh=נפש", "ruach,ruach=רוח",
            "shir=שיר", "shirim=שירים", "shira=שירה", "zemer=זמר", "zemirot,zemiros=זמירות",
            "sod=סוד", "yesh=יש", "ein=אין", "eli=אלי", "elecha=אליך", "ima=אמא", "abba,aba=אבא",
            "tatte,tate,tatty=טאטע", "mame=מאמע", "zeide,zayde,zeidy=זיידע", "bubby=באבע",
            "yiddish=יידיש", "yid,yidden=יהודי", "yiddishkeit=יידישקייט", "gut=גוט",
            "heilige=הייליגע", "heimish=היימיש", "freilach,freilech=פרייליך", "oy=אוי",
            "vey=וויי", "nu=נו", "mamash=ממש", "bs\"d=בס\"ד", "bsd=בס\"ד",

            // --- שמות פרטיים נפוצים ---
            "avraham,abraham=אברהם", "yitzchak,yitzchok,isaac=יצחק", "yaakov,yankel,jacob=יעקב",
            "moshe,moishe,moses=משה", "aharon,aaron=אהרן", "dovid,david=דוד", "shlomo,solomon=שלמה",
            "yosef,yossi,yossef,joseph=יוסף", "yehuda,yehudah,judah=יהודה", "shimon,simon=שמעון",
            "levi=לוי", "binyamin,benjamin=בנימין", "benny,beni=בני", "ben=בן", "mordechai,mordechai=מרדכי",
            "mendy,mendel,menachem=מנחם", "shmuel,samuel=שמואל", "eliyahu,elijah=אליהו",
            "yeshaya=ישעיהו", "yirmiyahu=ירמיהו", "daniel=דניאל", "natan,nosson,nathan=נתן",
            "uri=אורי", "ari=ארי", "avi=אבי", "eli=אלי", "motti,motty,moti=מוטי", "dedi,dedy=דדי",
            "lipa,lippa=ליפא", "yaakov=יעקב", "meir=מאיר", "yisroel=ישראל", "yoel=יואל",
            "chaim=חיים", "baruch=ברוך", "boruch=ברוך", "gershon=גרשון", "zalman=זלמן",
            "sholom=שלום", "efraim,ephraim=אפרים", "tzvi,zvi=צבי", "dov=דב", "shaya=שאיה",
            "sarah,sara=שרה", "rivka,rebecca=רבקה", "rachel=רחל", "leah=לאה", "esther=אסתר",
            "miriam=מרים", "chana,chanah,hannah=חנה", "chaya=חיה", "malka=מלכה", "devorah,deborah=דבורה",
            "fried=פריד", "shwekey,shweky=שוואקי", "schmeltzer,schmelzer=שמלצר", "steinmetz=שטיינמץ",
            "werdyger,werdiger=ורדיגר", "dachs=דקס", "kalish=קאליש", "rosenblum=רוזנבלום",
            "gertner=גרטנר", "greenwald=גרינוולד", "lowy=לואי", "farbstein=פרבשטיין", "levine=לוין",
            "cohen,kohen=כהן", "goldberg=גולדברג", "friedman=פרידמן", "klein=קליין", "shapiro=שפירא",
            "rosen=רוזן", "weiss=וייס", "stern=שטרן", "katz=כץ", "kaplan=קפלן", "rubin=רובין",
            "blumenfeld=בלומנפלד", "epstein=אפשטיין", "hershkowitz=הרשקוביץ", "moskowitz=מוסקוביץ",
            "markowitz=מרקוביץ", "horowitz=הורוביץ", "berkowitz=ברקוביץ", "lieberman=ליברמן",
            "hoffman=הופמן", "goldstein=גולדשטיין", "feldman=פלדמן", "schwartz=שוורץ",
            "brown=בראון", "smith=סמית", "john=ג'ון", "michael=מייקל", "james=ג'יימס",
            "george=ג'ורג'", "paul=פול", "peter=פיטר", "mark=מארק", "tom=טום", "jack=ג'ק",
            "mary=מרי", "jennifer=ג'ניפר", "lisa=ליסה", "anna=אנה", "maria=מריה",
            "elvis=אלביס", "beatles=ביטלס",
        }) {
            add(l);
        }

        // אות/מילה שמוצמדת לתחילת המילה הבאה
        PREFIX.put("and", "ו");
        PREFIX.put("in", "ב");
        PREFIX.put("at", "ב");
        PREFIX.put("to", "ל");
        PREFIX.put("from", "מ");

        POSSESSIVE.put("my", "שלי");
        POSSESSIVE.put("your", "שלך");
        POSSESSIVE.put("his", "שלו");
        POSSESSIVE.put("her", "שלה");
        POSSESSIVE.put("its", "שלו");
        POSSESSIVE.put("our", "שלנו");
        POSSESSIVE.put("their", "שלהם");

        for (String d : new String[] {"the", "a", "an", "is", "are", "am", "be", "been", "do", "does", "did"}) {
            DROP.add(d);
        }
    }

    // ---------------------------------------------------------------- תעתיק

    private static boolean isVowel(char c) {
        return c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u';
    }

    private static boolean isSoftNext(String w, int i) {
        if (i >= w.length()) return false;
        char c = w.charAt(i);
        return c == 'e' || c == 'i' || c == 'y';
    }

    // צירופי אותיות, מהארוך לקצר. [תבנית, תוצאה]
    private static final String[][] GROUPS = {
        {"tch", "צ'"}, {"sch", "ש"}, {"tsch", "צ'"},
        {"sh", "ש"}, {"ch", "צ'"}, {"th", "ת"}, {"ph", "פ"}, {"ck", "ק"}, {"kh", "ח"},
        {"tz", "צ"}, {"ts", "צ"}, {"zh", "ז'"}, {"qu", "קו"}, {"ng", "נג"}, {"wh", "ו"},
        {"ee", "י"}, {"ea", "י"}, {"ie", "י"}, {"oo", "ו"}, {"ou", "או"}, {"ow", "או"},
        {"aw", "או"}, {"au", "או"}, {"ai", "יי"}, {"ay", "יי"}, {"ei", "יי"}, {"ey", "יי"},
        {"oi", "וי"}, {"oy", "וי"}, {"oa", "ו"}, {"ia", "יה"}, {"io", "יו"}, {"ew", "יו"},
    };

    private static String applyFinalForms(String s) {
        if (s.isEmpty()) return s;
        // האות האחרונה, בלי גרש סופי
        int end = s.length();
        boolean geresh = s.charAt(end - 1) == '\'';
        int idx = geresh ? end - 2 : end - 1;
        if (idx < 0) return s;
        char c = s.charAt(idx);
        char f;
        switch (c) {
            case 'כ': f = 'ך'; break;
            case 'מ': f = 'ם'; break;
            case 'נ': f = 'ן'; break;
            case 'פ': f = 'ף'; break;
            case 'צ': f = 'ץ'; break;
            default: return s;
        }
        return s.substring(0, idx) + f + s.substring(idx + 1);
    }

    // מחזיר אות סופית (ך ם ן ף ץ) לצורתה הרגילה - כשמוסיפים אחריה עוד אות
    private static String removeFinalForm(String s) {
        if (s.isEmpty()) return s;
        int idx = s.charAt(s.length() - 1) == '\'' ? s.length() - 2 : s.length() - 1;
        if (idx < 0) return s;
        char r;
        switch (s.charAt(idx)) {
            case 'ך': r = 'כ'; break;
            case 'ם': r = 'מ'; break;
            case 'ן': r = 'נ'; break;
            case 'ף': r = 'פ'; break;
            case 'ץ': r = 'צ'; break;
            default: return s;
        }
        return s.substring(0, idx) + r + s.substring(idx + 1);
    }

    /** תעתיק פונטי של מילה אחת (אותיות לטיניות בלבד) לעברית. */
    static String transliterate(String word) {
        String w = word.toLowerCase(Locale.ROOT).replace("'", "");
        StringBuilder sb = new StringBuilder();
        int n = w.length();
        int i = 0;
        outer:
        while (i < n) {
            boolean start = i == 0;
            char c = w.charAt(i);

            // אות כפולה -> אות אחת (ll, ss, tt...)
            if (!isVowel(c) && i + 1 < n && w.charAt(i + 1) == c && c != 'c') {
                i++;
                continue;
            }

            // צירופים
            for (String[] g : GROUPS) {
                if (w.startsWith(g[0], i)) {
                    // "gh" שותק באמצע/סוף מילה - מטופל בנפרד, כאן לא
                    sb.append(g[1]);
                    i += g[0].length();
                    continue outer;
                }
            }
            if (w.startsWith("gh", i)) {
                if (start) sb.append("ג");
                i += 2;
                continue;
            }

            boolean last = i == n - 1;
            switch (c) {
                case 'a':
                    if (start) sb.append("א");
                    else if (last) sb.append("ה");
                    break;
                case 'e':
                    if (start) sb.append("א");
                    // באמצע המילה - נשמט; בסוף ("e" אילמת) - נשמט
                    break;
                case 'i':
                    sb.append(start ? "אי" : "י");
                    break;
                case 'o':
                    sb.append(start ? "או" : "ו");
                    break;
                case 'u':
                    sb.append(start ? "א" : "ו");
                    break;
                case 'y':
                    sb.append("י");
                    break;
                case 'b': sb.append("ב"); break;
                case 'c':
                    sb.append(isSoftNext(w, i + 1) ? "ס" : "ק");
                    break;
                case 'd': sb.append("ד"); break;
                case 'f': sb.append("פ"); break;
                case 'g':
                    sb.append(isSoftNext(w, i + 1) ? "ג'" : "ג");
                    break;
                case 'h': sb.append("ה"); break;
                case 'j': sb.append("ג'"); break;
                case 'k': sb.append("ק"); break;
                case 'l': sb.append("ל"); break;
                case 'm': sb.append("מ"); break;
                case 'n': sb.append("נ"); break;
                case 'p': sb.append("פ"); break;
                case 'q': sb.append("ק"); break;
                case 'r': sb.append("ר"); break;
                case 's': sb.append("ס"); break;
                case 't': sb.append("ט"); break;
                case 'v':
                case 'w': {
                    // בתחילת מילה: ו. בין שני תנועות: וו (כמו "דוויד"). אחרת: ו.
                    boolean between = i > 0 && isVowel(w.charAt(i - 1)) && i + 1 < n && isVowel(w.charAt(i + 1));
                    sb.append(between ? "וו" : "ו");
                    break;
                }
                case 'x': sb.append("קס"); break;
                case 'z': sb.append("ז"); break;
                default: break;
            }
            i++;
        }
        return applyFinalForms(sb.toString());
    }

    // ---------------------------------------------------------------- תרגום שם

    private static boolean isAcronym(String word) {
        if (word.length() < 2 || word.length() > 4) return false;
        for (int k = 0; k < word.length(); k++) {
            if (!Character.isUpperCase(word.charAt(k))) return false;
        }
        return true;
    }

    private static String translateWord(String word, boolean allCapsName) {
        String lower = word.toLowerCase(Locale.ROOT);
        String hit = DICT.get(lower);
        if (hit != null) return hit;
        // סיומת קניין 's: "Yaakov's" -> מילון/תעתיק של "yaakov" + ס
        if (lower.endsWith("'s") && lower.length() > 2) {
            String baseWord = word.substring(0, word.length() - 2);
            return removeFinalForm(translateWord(baseWord, allCapsName)) + "ס";
        }
        if (!allCapsName && isAcronym(word)) return word; // ר"ת כמו DJ / TV נשארים
        return transliterate(word);
    }

    /**
     * מתרגם שם בסיס של קובץ (בלי סיומת). טקסט שאינו אותיות לטיניות (מספרים, מפרידים,
     * עברית קיימת) נשמר כמו שהוא, וגם הסדר הכללי של השם.
     */
    public static String translateName(String base) {
        String text = base.replace('_', ' ');
        boolean allCaps = text.equals(text.toUpperCase(Locale.ROOT)) && hasLatin(text);

        // פירוק למקטעים: מילה / כל השאר
        List<String> seg = new ArrayList<>();
        List<Boolean> isWord = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        int pos = 0;
        while (m.find()) {
            if (m.start() > pos) { seg.add(text.substring(pos, m.start())); isWord.add(false); }
            seg.add(m.group()); isWord.add(true);
            pos = m.end();
        }
        if (pos < text.length()) { seg.add(text.substring(pos)); isWord.add(false); }

        StringBuilder out = new StringBuilder();
        String pendingPrefix = "";
        String pendingPossessive = "";
        for (int k = 0; k < seg.size(); k++) {
            String s = seg.get(k);
            if (!isWord.get(k)) {
                // מפריד: אם מחכה אות קידומת/כינוי קניין והמפריד אינו רווח בלבד - משחררים אותם כמילה
                if (!pendingPrefix.isEmpty() && !s.trim().isEmpty()) { out.append(pendingPrefix); pendingPrefix = ""; }
                if (!pendingPossessive.isEmpty() && !s.trim().isEmpty()) { out.append(' ').append(pendingPossessive); pendingPossessive = ""; }
                // רווחים אחרי קידומת/מילה שנשמטה לא מודפסים (כדי שהאות תיצמד למילה הבאה)
                if (!pendingPrefix.isEmpty() && s.trim().isEmpty()) continue;
                out.append(s);
                continue;
            }

            String lower = s.toLowerCase(Locale.ROOT);
            if (DROP.contains(lower) && !(lower.equals("a") && seg.size() == 1)) {
                // אחרי מילה שנשמטה מוחקים גם את הרווח שאחריה (נעשה בניקוי הסופי)
                continue;
            }
            if (PREFIX.containsKey(lower)) { pendingPrefix = PREFIX.get(lower); continue; }
            if (POSSESSIVE.containsKey(lower)) { pendingPossessive = POSSESSIVE.get(lower); continue; }

            String he = translateWord(s, allCaps);
            out.append(pendingPrefix).append(he);
            pendingPrefix = "";
            if (!pendingPossessive.isEmpty() && !ADJ.contains(lower)) {
                out.append(' ').append(pendingPossessive);
                pendingPossessive = "";
            }
        }
        if (!pendingPrefix.isEmpty()) out.append(pendingPrefix);
        if (!pendingPossessive.isEmpty()) out.append(' ').append(pendingPossessive);

        String result = out.toString();
        // ניקוי: רווחים כפולים, רווח לפני/אחרי קצוות, " - " עם רווחים שנשארו תלויים
        result = result.replaceAll("\\s+", " ").trim();
        result = result.replaceAll("^(- )+", "").replaceAll("( -)+$", "");
        return result.isEmpty() ? base : result;
    }
}
