package pt.rotadiaria.app;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Portable, offline serializers. The caller opens the destination, selects UTF-8 and closes it. */
public final class TripExport {
    private TripExport() { }

    private static SimpleDateFormat utc() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f;
    }

    private static String money(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',');
    }

    private static String distanceKm(double meters) {
        if (Double.isInfinite(meters) || Double.isNaN(meters)) return "";
        return BigDecimal.valueOf(meters).movePointLeft(3)
                .setScale(3, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    /** CSV intended for spreadsheets; literal text, including embedded CR/LF, is kept in one field. */
    private static String literal(String value) {
        if (value == null || value.isEmpty()) return "\"\"";
        boolean unsafe = false;
        for (int i = 0; i < value.length();) {
            int c = value.codePointAt(i);
            if (c == '\t' || c == '\r' || c == '\n') unsafe = true;
            if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)
                    && !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT) {
                // Some spreadsheet locales also recognize full-width formula initiators.
                unsafe |= "=+-@＝＋－＠".indexOf(c) >= 0;
                break;
            }
            i += Character.charCount(c);
        }
        return "\"" + (unsafe ? "'" : "") + value.replace("\"", "\"\"") + "\"";
    }

    private static String timestamp(SimpleDateFormat f, long millis) {
        return f.format(new Date(millis));
    }

    /** Log of trips, not a financial or tax statement. Decimal comma, no digit grouping, CRLF. */
    public static void csv(Writer out, List<DriveStore.Trip> trips) throws IOException {
        SimpleDateFormat f = utc();
        out.write("ID da viagem;ID do turno;Início (UTC);Fim (UTC);Plataforma;Viagem paga;Receita (EUR);Custos (EUR);Distância (km);Origem da distância;Notas\r\n");
        for (DriveStore.Trip t : trips) {
            out.write(t.id + ";" + t.shiftId + ";" + timestamp(f, t.start) + ";"
                    + (t.end > 0 ? timestamp(f, t.end) : "") + ";" + literal(t.platform) + ";"
                    + (t.paid ? "Sim" : "Não") + ";" + money(t.revenueCents) + ";"
                    + money(t.costsCents) + ";" + distanceKm(t.meters) + ";" + (t.distanceManual ? "Manual" : "GPS") + ";" + literal(t.note) + "\r\n");
        }
    }

    public static void shiftsCsv(Writer out, List<DriveStore.Shift> shifts) throws IOException {
        SimpleDateFormat f = utc();
        out.write("ID do turno;Início (UTC);Fim (UTC)\r\n");
        for (DriveStore.Shift s : shifts) {
            out.write(s.id + ";" + timestamp(f, s.start) + ";" + (s.end > 0 ? timestamp(f, s.end) : "") + "\r\n");
        }
    }

    private static String xml(String value) {
        if (value == null) return "";
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < value.length();) {
            int c = value.codePointAt(i);
            i += Character.charCount(c);
            switch (c) {
                case '&': safe.append("&amp;"); break;
                case '<': safe.append("&lt;"); break;
                case '>': safe.append("&gt;"); break;
                case '\r': safe.append("&#13;"); break;
                default:
                    if (c == '\t' || c == '\n' || (c >= 32 && c <= 0xD7FF)
                            || (c >= 0xE000 && c <= 0xFFFD) || (c >= 0x10000 && c <= 0x10FFFF)) {
                        safe.appendCodePoint(c);
                    } else safe.append('\uFFFD'); // XML 1.0 disallows control characters and lone surrogates.
            }
        }
        return safe.toString();
    }

    private static boolean coordinate(double n, double limit) {
        return n >= -limit && n <= limit; // NaN and both infinities are excluded.
    }

    private static String decimal(double v) {
        return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString(); // xs:decimal (never 1.0E-6).
    }

    /** GPX 1.1 uses WGS84 and UTC. No fabricated locations, elevation or connectors across GPS gaps. */
    public static void gpx(Writer out, DriveStore.Trip trip, List<DriveStore.Point> points) throws IOException {
        SimpleDateFormat f = utc();
        out.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<gpx xmlns=\"http://www.topografix.com/GPX/1/1\" version=\"1.1\" creator=\"Rota Diária\">\n"
                + "  <trk>\n    <name>Viagem " + trip.id + "</name>\n");
        if (trip.note != null && !trip.note.isEmpty()) out.write("    <desc>" + xml(trip.note) + "</desc>\n");
        boolean open = false;
        for (DriveStore.Point p : points) {
            if (!coordinate(p.lat, 90) || !coordinate(p.lon, 180)) {
                if (open) { out.write("    </trkseg>\n"); open = false; }
                continue;
            }
            if (open && p.incrementalMeters == 0) { out.write("    </trkseg>\n"); open = false; }
            if (!open) { out.write("    <trkseg>\n"); open = true; }
            out.write("      <trkpt lat=\"" + decimal(p.lat) + "\" lon=\"" + decimal(p.lon == 180 ? -180 : p.lon)
                    + "\"><time>" + timestamp(f, p.time) + "</time></trkpt>\n");
        }
        if (open) out.write("    </trkseg>\n");
        out.write("  </trk>\n</gpx>\n");
    }
}
