package app.ridge.launcher.extras;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The Day button (from My TV Home): reads the user's Google Calendar through its private iCal link(s)
 * (assets/calendar.txt, put there by the Gradle build from calendar-link.txt) and sends today's and
 * tomorrow's events to the app as {ok, events: [{k, t, w, s, e, a}]}
 * (key, title, where, start ms, end ms, all-day).
 *
 * Privacy: the link and event names are never written to the log; only counts are.
 * Repeating events are expanded here (daily / weekly / monthly / yearly, with INTERVAL, COUNT,
 * UNTIL, BYDAY, BYMONTHDAY, EXDATE and moved or cancelled single occurrences).
 */
public final class Agenda {

    public interface Listener { void onResult(String json); }

    private static final String TAG = "RidgeCalendar";
    private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final String[] DAYS = { "MO", "TU", "WE", "TH", "FR", "SA", "SU" };

    private final Context ctx;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean busy = new AtomicBoolean(false);

    public Agenda(Context ctx, Listener listener) {
        this.ctx = ctx;
        this.listener = listener;
    }

    /** Fetches in the background; the answer comes back through the listener on the main thread. */
    public void refresh() {
        if (!busy.compareAndSet(false, true)) return;
        new Thread(new Runnable() {
            public void run() {
                String out;
                try {
                    out = load();
                } catch (Throwable e) {
                    // Only the kind of error: some messages would contain the private link.
                    // (Our own "HTTP <code>" messages are safe to show.)
                    String m = e.getMessage();
                    boolean http = m != null && m.startsWith("HTTP ");
                    Log.w(TAG, "calendar failed: " + (http ? m : e.getClass().getSimpleName()));
                    boolean refused = http && (m.equals("HTTP 403") || m.equals("HTTP 429") || m.startsWith("HTTP 5"));
                    out = "{\"ok\":false,\"error\":\"" + (refused ? "refused" : "network") + "\"}";
                }
                final String json = out;
                busy.set(false);
                main.post(new Runnable() { public void run() { listener.onResult(json); } });
            }
        }, "agenda").start();
    }

    // ---------------- Loading ----------------

    private List<String> links() {
        List<String> out = new ArrayList<>();
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open("calendar.txt"), StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.replace("﻿", "").trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("webcal://")) line = "https://" + line.substring(9);
                if (line.startsWith("https://") || line.startsWith("http://")) out.add(line);
            }
            r.close();
        } catch (IOException ignored) { }
        return out;
    }

    private static String fetch(String link) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(link).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            in.close();
            return new String(buf.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }

    private String load() throws Exception {
        List<String> links = links();
        if (links.isEmpty()) return "{\"ok\":false,\"error\":\"no-link\"}";
        ZoneId zone = ZoneId.systemDefault();
        ZonedDateTime from = LocalDate.now(zone).atStartOfDay(zone), to = from.plusDays(2);
        JSONArray events = new JSONArray();
        int total = 0;
        for (String link : links) {
            List<Ev> evs = parse(fetch(link));
            total += evs.size();
            collect(evs, zone, from, to, events);
        }
        Log.i(TAG, "calendar: " + events.length() + " events today/tomorrow (of " + total + " in "
                + links.size() + " calendar(s))");
        return new JSONObject().put("ok", true).put("events", events).toString();
    }

    // ---------------- Reading the iCal file ----------------

    private static final class Ev {
        String uid = "", title = "", where = "";
        String startParams = "", startVal, endParams = "", endVal, duration, rrule, recurParams = "", recurId;
        final List<String[]> exdates = new ArrayList<>();
        boolean cancelled;
    }

    private static List<Ev> parse(String text) {
        List<Ev> list = new ArrayList<>();
        Ev cur = null;
        int inner = 0;   // inside a VALARM (reminder) block within an event: ignore its lines
        String prev = null;
        // Long lines are folded: a line starting with a space continues the one before.
        List<String> lines = new ArrayList<>();
        for (String raw : text.split("\r?\n")) {
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && prev != null) {
                prev = prev + raw.substring(1);
                lines.set(lines.size() - 1, prev);
            } else {
                lines.add(raw);
                prev = raw;
            }
        }
        for (String line : lines) {
            if (line.equals("BEGIN:VEVENT")) { cur = new Ev(); inner = 0; continue; }
            if (line.equals("END:VEVENT")) { if (cur != null) list.add(cur); cur = null; continue; }
            if (cur == null) continue;
            if (line.startsWith("BEGIN:")) { inner++; continue; }
            if (line.startsWith("END:")) { inner = Math.max(0, inner - 1); continue; }
            if (inner > 0) continue;

            int colon = -1;
            boolean quoted = false;
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == '"') quoted = !quoted;
                else if (ch == ':' && !quoted) { colon = i; break; }
            }
            if (colon < 0) continue;
            String head = line.substring(0, colon), value = line.substring(colon + 1);
            int semi = head.indexOf(';');
            String name = (semi < 0 ? head : head.substring(0, semi)).toUpperCase(Locale.ROOT);
            String params = semi < 0 ? "" : head.substring(semi + 1);
            switch (name) {
                case "UID": cur.uid = value; break;
                case "SUMMARY": cur.title = unescape(value); break;
                case "LOCATION": cur.where = unescape(value); break;
                case "DTSTART": cur.startParams = params; cur.startVal = value; break;
                case "DTEND": cur.endParams = params; cur.endVal = value; break;
                case "DURATION": cur.duration = value; break;
                case "RRULE": cur.rrule = value; break;
                case "RECURRENCE-ID": cur.recurParams = params; cur.recurId = value; break;
                case "EXDATE": cur.exdates.add(new String[] { params, value }); break;
                case "STATUS": cur.cancelled = "CANCELLED".equalsIgnoreCase(value.trim()); break;
                default: break;
            }
        }
        return list;
    }

    private static String unescape(String v) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length(); i++) {
            char ch = v.charAt(i);
            if (ch == '\\' && i + 1 < v.length()) {
                char n = v.charAt(++i);
                sb.append(n == 'n' || n == 'N' ? ' ' : n);
            } else sb.append(ch);
        }
        return sb.toString().trim();
    }

    private static String param(String params, String key) {
        for (String p : params.split(";")) {
            int i = p.indexOf('=');
            if (i > 0 && p.substring(0, i).equalsIgnoreCase(key)) return p.substring(i + 1).replace("\"", "");
        }
        return null;
    }

    private static boolean isDate(String params, String v) {
        v = v.trim();
        return v.length() == 8 || (params.toUpperCase(Locale.ROOT).contains("VALUE=DATE") && !v.contains("T"));
    }

    /** A date or date-time; all-day dates start at midnight on the TV. Times keep their own zone. */
    private static ZonedDateTime when(String params, String v, ZoneId zone) {
        v = v.trim();
        if (isDate(params, v)) return LocalDate.parse(v.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay(zone);
        boolean utc = v.endsWith("Z");
        LocalDateTime t = LocalDateTime.parse(v.substring(0, 15), LOCAL);
        if (utc) return t.atZone(ZoneOffset.UTC).withZoneSameInstant(zone);
        ZoneId z = zone;
        String tz = param(params, "TZID");
        if (tz != null) {
            try { z = ZoneId.of(tz); } catch (Exception ignored) { }
        }
        return t.atZone(z);
    }

    private static Duration icsDuration(String v) {
        v = v.trim();
        boolean neg = v.startsWith("-");
        if (neg || v.startsWith("+")) v = v.substring(1);
        Duration d;
        if (v.contains("W")) d = Duration.ofDays(7L * Long.parseLong(v.replaceAll("[^0-9]", "")));
        else d = Duration.parse(v);
        return neg ? d.negated() : d;
    }

    // ---------------- Today's and tomorrow's events ----------------

    private static void collect(List<Ev> evs, ZoneId zone, ZonedDateTime from, ZonedDateTime to, JSONArray out) {
        long fromMs = from.toInstant().toEpochMilli(), toMs = to.toInstant().toEpochMilli();
        // Single occurrences of a repeating event that were moved or cancelled replace the original.
        Set<String> overridden = new HashSet<>();
        for (Ev e : evs) {
            if (e.recurId == null) continue;
            try { overridden.add(e.uid + "|" + when(e.recurParams, e.recurId, zone).toInstant().toEpochMilli()); }
            catch (Exception ignored) { }
        }
        for (Ev e : evs) {
            try {
                if (e.cancelled || e.startVal == null) continue;
                boolean allDay = isDate(e.startParams, e.startVal);
                ZonedDateTime start = when(e.startParams, e.startVal, zone);
                long days = 0;
                Duration dur = Duration.ZERO;
                if (allDay) {
                    days = e.endVal != null && isDate(e.endParams, e.endVal)
                            ? ChronoUnit.DAYS.between(start.toLocalDate(), when(e.endParams, e.endVal, zone).toLocalDate()) : 1;
                    if (e.endVal == null && e.duration != null) days = Math.max(1, icsDuration(e.duration).toDays());
                    days = Math.max(1, days);
                } else if (e.endVal != null) {
                    dur = Duration.between(start, when(e.endParams, e.endVal, zone));
                } else if (e.duration != null) {
                    dur = icsDuration(e.duration);
                }
                if (dur.isNegative()) dur = Duration.ZERO;
                long lowMs = fromMs - (allDay ? days * 86400000L + 3600000L : dur.toMillis());

                boolean repeats = e.rrule != null && e.recurId == null;
                List<ZonedDateTime> starts = repeats ? expand(e.rrule, start, zone, lowMs, toMs)
                        : Collections.singletonList(start);
                Set<Long> ex = new HashSet<>();
                for (String[] x : e.exdates) {
                    for (String v : x[1].split(",")) {
                        try { ex.add(when(x[0], v, zone).toInstant().toEpochMilli()); } catch (Exception ignored) { }
                    }
                }
                for (ZonedDateTime s : starts) {
                    long sm = s.toInstant().toEpochMilli();
                    if (repeats && (ex.contains(sm) || overridden.contains(e.uid + "|" + sm))) continue;
                    ZonedDateTime end = allDay ? s.plusDays(days) : s.plus(dur);
                    long em = end.toInstant().toEpochMilli();
                    if (sm >= toMs || (em <= fromMs && sm < fromMs)) continue;
                    out.put(new JSONObject()
                            .put("k", Integer.toHexString((e.uid + "|" + sm).hashCode()))
                            .put("t", e.title.isEmpty() ? "(No title)" : e.title)
                            .put("w", e.where)
                            .put("s", sm).put("e", em).put("a", allDay));
                }
            } catch (Exception ignored) {
                // One unusual event never stops the others from showing.
            }
        }
    }

    /** Start times of a repeating event between lowMs and toMs (in the TV's zone). */
    private static List<ZonedDateTime> expand(String rule, ZonedDateTime start, ZoneId zone, long lowMs, long toMs) {
        Map<String, String> r = new HashMap<>();
        for (String p : rule.split(";")) {
            int i = p.indexOf('=');
            if (i > 0) r.put(p.substring(0, i).toUpperCase(Locale.ROOT), p.substring(i + 1));
        }
        String freq = r.containsKey("FREQ") ? r.get("FREQ").toUpperCase(Locale.ROOT) : "";
        int interval = r.containsKey("INTERVAL") ? Math.max(1, Integer.parseInt(r.get("INTERVAL").trim())) : 1;
        int count = r.containsKey("COUNT") ? Integer.parseInt(r.get("COUNT").trim()) : -1;
        ZonedDateTime until = null;
        if (r.containsKey("UNTIL")) {
            String u = r.get("UNTIL").trim();
            until = when("", u, zone);
            if (u.length() == 8) until = until.plusDays(1).minusSeconds(1);   // a date: the whole day counts
        }
        List<String> byday = new ArrayList<>();
        if (r.containsKey("BYDAY")) for (String d : r.get("BYDAY").split(",")) byday.add(d.trim().toUpperCase(Locale.ROOT));
        List<Integer> bymd = new ArrayList<>();
        if (r.containsKey("BYMONTHDAY")) for (String d : r.get("BYMONTHDAY").split(",")) bymd.add(Integer.parseInt(d.trim()));

        ZoneId ez = start.getZone();
        LocalDate d0 = start.toLocalDate();
        LocalTime tod = start.toLocalTime();
        List<ZonedDateTime> out = new ArrayList<>();
        int n = 0;
        for (int k = 0; k < 20000; k++) {
            List<LocalDate> cands = new ArrayList<>();
            if (freq.equals("DAILY")) {
                LocalDate d = d0.plusDays((long) k * interval);
                if (byday.isEmpty() || byday.contains(DAYS[d.getDayOfWeek().getValue() - 1])) cands.add(d);
            } else if (freq.equals("WEEKLY")) {
                LocalDate week = d0.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks((long) k * interval);
                if (byday.isEmpty()) cands.add(week.plusDays(d0.getDayOfWeek().getValue() - 1));
                else for (String code : byday) {
                    int idx = dayIndex(code);
                    if (idx >= 0) cands.add(week.plusDays(idx));
                }
            } else if (freq.equals("MONTHLY")) {
                YearMonth ym = YearMonth.from(d0).plusMonths((long) k * interval);
                int len = ym.lengthOfMonth();
                if (!bymd.isEmpty()) {
                    for (int md : bymd) {
                        int day = md > 0 ? md : len + md + 1;
                        if (day >= 1 && day <= len) cands.add(ym.atDay(day));
                    }
                } else if (!byday.isEmpty()) {
                    for (String code : byday) {
                        int idx = dayIndex(code);
                        if (idx < 0) continue;
                        DayOfWeek dow = DayOfWeek.of(idx + 1);
                        String ord = code.substring(0, code.length() - 2);
                        if (ord.isEmpty()) {
                            for (LocalDate d = ym.atDay(1).with(TemporalAdjusters.nextOrSame(dow)); d.getMonthValue() == ym.getMonthValue(); d = d.plusWeeks(1)) cands.add(d);
                        } else {
                            LocalDate d = ym.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(Integer.parseInt(ord), dow));
                            if (YearMonth.from(d).equals(ym)) cands.add(d);
                        }
                    }
                } else if (d0.getDayOfMonth() <= len) {
                    cands.add(ym.atDay(d0.getDayOfMonth()));
                }
            } else if (freq.equals("YEARLY")) {
                try { cands.add(LocalDate.of(d0.getYear() + k * interval, d0.getMonth(), d0.getDayOfMonth())); }
                catch (Exception ignored) { }   // 29 February in other years
            } else {
                out.add(start.withZoneSameInstant(zone));
                return out;
            }
            Collections.sort(cands);
            boolean stop = false;
            for (LocalDate d : cands) {
                if (d.isBefore(d0)) continue;
                ZonedDateTime s = LocalDateTime.of(d, tod).atZone(ez);
                if (until != null && s.isAfter(until)) { stop = true; break; }
                n++;
                if (count > 0 && n > count) { stop = true; break; }
                long sm = s.toInstant().toEpochMilli();
                if (sm >= toMs) { stop = true; break; }
                if (sm >= lowMs) out.add(s.withZoneSameInstant(zone));
            }
            if (stop) break;
        }
        return out;
    }

    private static int dayIndex(String code) {
        if (code.length() < 2) return -1;
        String d = code.substring(code.length() - 2);
        for (int i = 0; i < DAYS.length; i++) if (DAYS[i].equals(d)) return i;
        return -1;
    }
}
