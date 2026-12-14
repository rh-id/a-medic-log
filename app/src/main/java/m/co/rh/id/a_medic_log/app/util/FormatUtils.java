package m.co.rh.id.a_medic_log.app.util;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Generic one-line text formatting helpers (ISO date-time formatting)
 * shared across the app.
 */
public final class FormatUtils {

    private FormatUtils() {
    }

    /**
     * Format a date time as ISO date string, ex: 2026-09-02T08:05:00+0700
     *
     * @param date the date to format
     * @return ISO date string, or empty string when date is null
     */
    public static String formatIsoDateTime(Date date) {
        if (date == null) {
            return "";
        }
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.getDefault()).format(date);
    }
}
