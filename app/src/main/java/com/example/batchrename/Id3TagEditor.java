package com.example.batchrename;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/**
 * עורך תגיות ID3v2 מינימלי לקבצי MP3 (גרסאות 2.2 / 2.3 / 2.4), בלי תלות חיצונית.
 *
 * העיקרון: קוראים את התגית הקיימת לרשימת פריימים גולמיים, מחליפים רק את
 * הפריימים הרצויים (כותרת / אמן / אלבום / אמן האלבום) ומשאירים את כל השאר
 * בייט-בבייט (תמונת עטיפה, TXXX וכו'), וכותבים תגית חדשה + האודיו המקורי כמות
 * שהוא. טקסט חדש נכתב תמיד כ-UTF-16 עם BOM (קידוד 1) - תקף בכל הגרסאות
 * ונתמך היטב בנגנים, כולל עברית.
 *
 * אם התגית הקיימת לא ניתנת לפענוח בבטחה - נזרקת IOException והקובץ לא נוגע.
 */
public final class Id3TagEditor {
    private Id3TagEditor() {}

    /** פריים גולמי: מזהה, דגלים (0 ב-2.2) ונתונים. */
    public static final class Frame {
        public final String id;
        public final int flags;
        public final byte[] data;

        public Frame(String id, int flags, byte[] data) {
            this.id = id;
            this.flags = flags;
            this.data = data;
        }
    }

    public static final class TagInfo {
        public final boolean hadTag;
        /** 2, 3 או 4 (0 כשאין תגית). */
        public final int major;
        public final List<Frame> frames;
        /** היסט (בבתים) שבו מתחיל האודיו בקובץ המקור. */
        public final long audioStart;

        TagInfo(boolean hadTag, int major, List<Frame> frames, long audioStart) {
            this.hadTag = hadTag;
            this.major = major;
            this.frames = frames;
            this.audioStart = audioStart;
        }
    }

    public static final class AudioStats {
        public final long length;
        public final long crc;

        AudioStats(long length, long crc) {
            this.length = length;
            this.crc = crc;
        }
    }

    /** מזהי הפריימים לפי הסדר: כותרת, אמן, אלבום, אמן האלבום, שנה. */
    public static String[] idsFor(int major) {
        if (major == 2) return new String[]{"TT2", "TP1", "TAL", "TP2", "TYE"};
        if (major == 3) return new String[]{"TIT2", "TPE1", "TALB", "TPE2", "TYER"};
        return new String[]{"TIT2", "TPE1", "TALB", "TPE2", "TDRC"};
    }

    // ---------------------------------------------------------------- קריאה

    /** קורא רק את כותרת התגית וגוף התגית מתוך הזרם (לא את האודיו). */
    public static TagInfo read(InputStream in) throws IOException {
        byte[] h = readUpTo(in, 10);
        if (h.length < 10 || h[0] != 'I' || h[1] != 'D' || h[2] != '3') {
            return new TagInfo(false, 0, new ArrayList<Frame>(), 0);
        }
        int major = h[3] & 0xFF;
        int flags = h[5] & 0xFF;
        if (major < 2 || major > 4 || (h[6] & 0x80) != 0 || (h[7] & 0x80) != 0 || (h[8] & 0x80) != 0 || (h[9] & 0x80) != 0) {
            // לא נראה כמו תגית ID3v2 תקפה - מתייחסים אליו כקובץ בלי תגית
            return new TagInfo(false, 0, new ArrayList<Frame>(), 0);
        }
        if (major == 2 && (flags & 0x40) != 0) {
            throw new IOException("תגית ID3v2.2 דחוסה אינה נתמכת");
        }
        int size = synchsafe(h, 6);
        boolean footer = major == 4 && (flags & 0x10) != 0;
        long audioStart = 10L + size + (footer ? 10 : 0);

        byte[] body = readUpTo(in, size);
        if (body.length < size) throw new IOException("התגית קטועה");

        boolean hasExt = major >= 3 && (flags & 0x40) != 0;
        boolean globalUnsync = (flags & 0x80) != 0 && major < 4;

        // תיקון: לא מנחשים גודל פריים לפי כל פריים בנפרד. מנסים פירוש אחד שלם לכל התגית,
        // ומקבלים רק פירוש שמסתיים נקי. אם אף אחד לא מתאים - זורקים שגיאה והקובץ לא נגע.
        List<Frame> frames = null;
        IOException err = null;
        if (major == 4) {
            // v2.4: גודל פריים אמור להיות סינקסייף; חלק מהכלים כתבו מספר רגיל
            for (boolean ss : new boolean[]{true, false}) {
                try {
                    frames = parseFrames(body, major, hasExt, ss, false);
                    break;
                } catch (IOException e) {
                    err = e;
                }
            }
        } else if (globalUnsync) {
            // v2.2/2.3 עם unsynchronisation: גדלי הפריימים נספרים על הבתים אחרי ההמרה,
            // לכן מפענחים את הגוף הגולמי ומבטלים המרה רק בתוך כל פריים.
            try {
                frames = parseFrames(body, major, hasExt, false, true);
            } catch (IOException e) {
                err = e;
            }
            if (frames == null) {
                try {
                    frames = parseFrames(deUnsync(body), major, hasExt, false, false);
                } catch (IOException e) {
                    err = e;
                }
            }
        } else {
            try {
                frames = parseFrames(body, major, hasExt, false, false);
            } catch (IOException e) {
                err = e;
            }
        }
        if (frames == null) throw (err != null ? err : new IOException("תגית לא ניתנת לפענוח"));
        return new TagInfo(true, major, frames, audioStart);
    }

    /**
     * מפענח את פריימי התגית מגוף התגית. synchsafeSizes מכריע איך נקראים גדלי פריימים (v2.4),
     * perFrameDeunsync מבטל המרה בתוך כל פריים (v2.3 עם דגל unsync כללי).
     * זורק IOException אם הפענוח לא מסתיים נקי - כך שלא כותבים על בסיס פענוח לא בטוח.
     */
    private static List<Frame> parseFrames(byte[] body, int major, boolean hasExt,
                                           boolean synchsafeSizes, boolean perFrameDeunsync) throws IOException {
        int pos = 0;
        if (hasExt) {
            // כותרת מורחבת - מדלגים עליה (לא נשמרת בתגית החדשה)
            if (body.length < 4) throw new IOException("כותרת מורחבת פגומה");
            int ext = major == 3 ? (be32(body, 0) + 4) : synchsafe(body, 0);
            if (ext < 4 || ext > body.length) throw new IOException("כותרת מורחבת פגומה");
            pos = ext;
        }

        int hdr = major == 2 ? 6 : 10;
        int idLen = major == 2 ? 3 : 4;
        List<Frame> frames = new ArrayList<Frame>();
        while (pos + hdr <= body.length) {
            if (body[pos] == 0) {
                // ריפוד - כל מה שנשאר חייב להיות אפסים
                for (int i = pos; i < body.length; i++) {
                    if (body[i] != 0) throw new IOException("תגית עם מידע לא צפוי אחרי הפריימים");
                }
                return frames;
            }
            StringBuilder idb = new StringBuilder(idLen);
            for (int i = 0; i < idLen; i++) {
                char c = (char) (body[pos + i] & 0xFF);
                if (!((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9'))) {
                    throw new IOException("מזהה פריים לא תקין בתגית");
                }
                idb.append(c);
            }
            int fsize;
            int fflags = 0;
            if (major == 2) {
                fsize = ((body[pos + 3] & 0xFF) << 16) | ((body[pos + 4] & 0xFF) << 8) | (body[pos + 5] & 0xFF);
            } else {
                if (major == 3) fsize = be32(body, pos + 4);
                else fsize = synchsafeSizes ? synchsafe(body, pos + 4) : be32(body, pos + 4);
                fflags = ((body[pos + 8] & 0xFF) << 8) | (body[pos + 9] & 0xFF);
            }
            if (fsize < 0 || (long) pos + hdr + fsize > body.length) {
                throw new IOException("גודל פריים לא תקין בתגית");
            }
            byte[] data = new byte[fsize];
            System.arraycopy(body, pos + hdr, data, 0, fsize);
            if (perFrameDeunsync) data = deUnsync(data);
            frames.add(new Frame(idb.toString(), fflags, data));
            pos += hdr + fsize;
        }
        // הגענו לסוף הגוף בלי ריפוד - זה תקין. אם נשארו בתים שאינם מקום לכותרת פריים - פענוח חשוד.
        for (int i = pos; i < body.length; i++) {
            if (body[i] != 0) throw new IOException("תגית קטועה או לא תקינה");
        }
        return frames;
    }

    /** מפענח פריים טקסט למחרוזת (null אם הפריים ריק/לא מפוענח). */
    public static String decodeText(Frame f) {
        if (f == null || f.data.length < 1) return null;
        int enc = f.data[0] & 0xFF;
        int off = 1;
        Charset cs;
        switch (enc) {
            case 0:
                cs = StandardCharsets.ISO_8859_1;
                break;
            case 1:
                if (f.data.length >= 3 && (f.data[1] & 0xFF) == 0xFF && (f.data[2] & 0xFF) == 0xFE) {
                    cs = StandardCharsets.UTF_16LE;
                    off = 3;
                } else if (f.data.length >= 3 && (f.data[1] & 0xFF) == 0xFE && (f.data[2] & 0xFF) == 0xFF) {
                    cs = StandardCharsets.UTF_16BE;
                    off = 3;
                } else {
                    cs = StandardCharsets.UTF_16LE;
                }
                break;
            case 2:
                cs = StandardCharsets.UTF_16BE;
                if (f.data.length >= 3 && (f.data[1] & 0xFF) == 0xFE && (f.data[2] & 0xFF) == 0xFF) off = 3;
                break;
            case 3:
                cs = StandardCharsets.UTF_8;
                break;
            default:
                return null;
        }
        if (off > f.data.length) return null;
        String s = new String(f.data, off, f.data.length - off, cs);
        // מסירים אפסי סיום ו-BOM תועה בתחילת המחרוזת
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '\u0000') end--;
        s = s.substring(0, end);
        if (s.length() > 0 && s.charAt(0) == '﻿') s = s.substring(1);
        return s;
    }

    public static Frame find(List<Frame> frames, String id) {
        for (Frame f : frames) if (f.id.equals(id)) return f;
        return null;
    }

    // ---------------------------------------------------------------- כתיבה

    public static Frame textFrame(String id, String text) {
        byte[] t = text.getBytes(StandardCharsets.UTF_16LE);
        byte[] d = new byte[3 + t.length];
        d[0] = 1;
        d[1] = (byte) 0xFF;
        d[2] = (byte) 0xFE;
        System.arraycopy(t, 0, d, 3, t.length);
        return new Frame(id, 0, d);
    }

    /** פריים טקסט ב-ISO-8859-1 - לערכים ASCII בלבד (למשל שנה), הכי תואם לנגנים. */
    public static Frame latin1Frame(String id, String text) {
        byte[] t = text.getBytes(StandardCharsets.ISO_8859_1);
        byte[] d = new byte[1 + t.length];
        d[0] = 0;
        System.arraycopy(t, 0, d, 1, t.length);
        return new Frame(id, 0, d);
    }

    /**
     * כותב תגית (אם יש פריימים) ואחריה את האודיו של המקור, מהיסט audioStart ועד הסוף.
     * מחזיר אורך ו-CRC של האודיו שהועתק - לאימות מול הקובץ שנכתב.
     * אם frames ריק - לא נכתבת תגית כלל.
     */
    public static AudioStats write(InputStream src, long audioStart, OutputStream dst, int major, List<Frame> frames)
            throws IOException {
        if (!frames.isEmpty()) {
            if (major < 2 || major > 4) throw new IOException("גרסת תגית לא נתמכת");
            int hdr = major == 2 ? 6 : 10;
            long total = 0;
            for (Frame f : frames) total += hdr + f.data.length;
            if (total >= (1L << 28)) throw new IOException("התגית גדולה מדי");

            byte[] head = new byte[10];
            head[0] = 'I';
            head[1] = 'D';
            head[2] = '3';
            head[3] = (byte) major;
            head[4] = 0;
            head[5] = 0;
            putSynchsafe(head, 6, (int) total);
            dst.write(head);

            for (Frame f : frames) {
                byte[] fh = new byte[hdr];
                int idLen = major == 2 ? 3 : 4;
                if (f.id.length() != idLen) throw new IOException("מזהה פריים לא תואם לגרסת התגית");
                for (int i = 0; i < idLen; i++) fh[i] = (byte) f.id.charAt(i);
                int n = f.data.length;
                if (major == 2) {
                    fh[3] = (byte) (n >> 16);
                    fh[4] = (byte) (n >> 8);
                    fh[5] = (byte) n;
                } else {
                    if (major == 3) {
                        fh[4] = (byte) (n >> 24);
                        fh[5] = (byte) (n >> 16);
                        fh[6] = (byte) (n >> 8);
                        fh[7] = (byte) n;
                    } else {
                        putSynchsafe(fh, 4, n);
                    }
                    fh[8] = (byte) (f.flags >> 8);
                    fh[9] = (byte) f.flags;
                }
                dst.write(fh);
                dst.write(f.data);
            }
        }

        long skipped = 0;
        while (skipped < audioStart) {
            long s = src.skip(audioStart - skipped);
            if (s <= 0) {
                if (src.read() < 0) throw new IOException("קובץ המקור קצר מהצפוי");
                s = 1;
            }
            skipped += s;
        }
        CRC32 crc = new CRC32();
        long len = 0;
        byte[] buf = new byte[64 * 1024];
        int r;
        while ((r = src.read(buf)) > 0) {
            dst.write(buf, 0, r);
            crc.update(buf, 0, r);
            len += r;
        }
        return new AudioStats(len, crc.getValue());
    }

    /** אורך ו-CRC של הבתים מהיסט start ועד סוף הזרם (לאימות האודיו). */
    public static AudioStats audioStats(InputStream in, long start) throws IOException {
        long skipped = 0;
        while (skipped < start) {
            long s = in.skip(start - skipped);
            if (s <= 0) {
                if (in.read() < 0) throw new IOException("הקובץ קצר מהצפוי");
                s = 1;
            }
            skipped += s;
        }
        CRC32 crc = new CRC32();
        long len = 0;
        byte[] buf = new byte[64 * 1024];
        int r;
        while ((r = in.read(buf)) > 0) {
            crc.update(buf, 0, r);
            len += r;
        }
        return new AudioStats(len, crc.getValue());
    }

    // ---------------------------------------------------------------- עזר

    private static byte[] readUpTo(InputStream in, int n) throws IOException {
        byte[] b = new byte[n];
        int got = 0;
        while (got < n) {
            int r = in.read(b, got, n - got);
            if (r < 0) break;
            got += r;
        }
        if (got == n) return b;
        byte[] c = new byte[got];
        System.arraycopy(b, 0, c, 0, got);
        return c;
    }

    private static int synchsafe(byte[] b, int o) {
        return ((b[o] & 0x7F) << 21) | ((b[o + 1] & 0x7F) << 14) | ((b[o + 2] & 0x7F) << 7) | (b[o + 3] & 0x7F);
    }

    /** גודל פריים ב-2.4: סינקסייף, אבל חלק מהתוכנות כתבו גודל רגיל - מקבלים גם אותו אם הוא בטווח. */
    private static int synchsafeLoose(byte[] b, int o) {
        boolean safe = (b[o] & 0x80) == 0 && (b[o + 1] & 0x80) == 0 && (b[o + 2] & 0x80) == 0 && (b[o + 3] & 0x80) == 0;
        return safe ? synchsafe(b, o) : be32(b, o);
    }

    private static int be32(byte[] b, int o) {
        return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    private static void putSynchsafe(byte[] b, int o, int v) {
        b[o] = (byte) ((v >> 21) & 0x7F);
        b[o + 1] = (byte) ((v >> 14) & 0x7F);
        b[o + 2] = (byte) ((v >> 7) & 0x7F);
        b[o + 3] = (byte) (v & 0x7F);
    }

    /** מבטל unsynchronisation: כל רצף FF 00 הופך ל-FF. */
    private static byte[] deUnsync(byte[] in) {
        byte[] out = new byte[in.length];
        int n = 0;
        for (int i = 0; i < in.length; i++) {
            out[n++] = in[i];
            if ((in[i] & 0xFF) == 0xFF && i + 1 < in.length && in[i + 1] == 0) i++;
        }
        byte[] r = new byte[n];
        System.arraycopy(out, 0, r, 0, n);
        return r;
    }
}
