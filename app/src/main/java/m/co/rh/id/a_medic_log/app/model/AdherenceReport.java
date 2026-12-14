package m.co.rh.id.a_medic_log.app.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import m.co.rh.id.a_medic_log.app.util.AdherenceCalculator;

/**
 * Computed adherence report for a date range.
 * <p>
 * Expected doses come from the persistent medicine_dose_occurrence snapshot
 * table (immutable history: disabling or deleting a reminder later cannot
 * rewrite it). A dose counts as TAKEN when an intake of the same medicine is
 * logged within ±{@link AdherenceCalculator#WINDOW_MILLIS} (±3 hours, a common
 * ±2-3h protocol window in adherence literature; fixed constant, matching
 * Consumer reminder-app practice) of the occurrence's scheduled time, otherwise
 * MISSED. A taken dose is attributed to the OCCURRENCE's calendar day, so a
 * cross-midnight pair (23:00 dose taken at 01:00 the next day) still counts for
 * the scheduled day. Every intake inside the range that remained unconsumed
 * after matching counts as EXTRA and is attributed to the INTAKE's calendar
 * day; extras are visible in the report but never affect the percentages.
 */
public class AdherenceReport implements Serializable {
    public int rangeDays;
    public int totalTaken;
    public int totalMissed;
    public int totalExtra;
    public int adherencePercent;
    public List<DailyCount> daily = new ArrayList<>();
    public List<MedicineAdherence> perMedicine = new ArrayList<>();

    /**
     * True when the report contains no expected dose at all
     */
    public boolean isEmpty() {
        return totalTaken + totalMissed == 0;
    }

    /**
     * One calendar day. Serializable so a calendar view can survive a config
     * change by keeping the day cells produced by the SAME full-range
     * calculation (never a separate widened single-day query, which would
     * disagree on cross-midnight and EXTRA attribution).
     */
    public static class DailyCount implements Serializable {
        public Date date;
        public int taken;
        public int missed;
        public int extra;
        /**
         * Due doses of today whose ±3h matching window is still open and that
         * have no intake yet. Only populated in calendar/in-progress mode; the
         * legacy 7/30/PDF reports keep their taken/missed semantics untouched.
         */
        public int inProgress;
        /**
         * Per-dose detail rows of this day, emitted by the same matching pass
         * that produced the counts above.
         */
        public List<DayMedicineDetail> details = new ArrayList<>();

        /**
         * Primary day marker, derived (never stored). Mixed days are PARTIAL;
         * EXTRA intakes are a separate annotation and never drive the marker.
         */
        public DayMarker marker() {
            if (taken > 0 && missed > 0) {
                return DayMarker.PARTIAL;
            }
            if (taken > 0) {
                return DayMarker.TAKEN;
            }
            if (missed > 0) {
                return DayMarker.MISSED;
            }
            if (inProgress > 0) {
                return DayMarker.IN_PROGRESS;
            }
            return DayMarker.NONE;
        }

        public boolean hasData() {
            return taken > 0 || missed > 0 || extra > 0 || inProgress > 0;
        }

        public boolean hasExtra() {
            return extra > 0;
        }
    }

    public enum DayMarker {
        NONE, TAKEN, MISSED, PARTIAL, IN_PROGRESS
    }

    public enum DetailStatus {
        TAKEN, MISSED, EXTRA, IN_PROGRESS
    }

    /**
     * A single expected or extra dose as shown in the day-detail dialog.
     */
    public static class DayMedicineDetail implements Serializable {
        public long medicineId;
        public String medicineName;
        /**
         * Scheduled time of an expected dose; 0 for an EXTRA intake (no dose).
         */
        public long scheduledTimeMillis;
        /**
         * Time of the matching intake; for EXTRA this is the intake's own time,
         * null for a MISSED or still-IN_PROGRESS dose.
         */
        public Long takenTimeMillis;
        public DetailStatus status;
    }

    public static class MedicineAdherence {
        public long medicineId;
        public String medicineName;
        public String profileName;
        public int taken;
        public int missed;
        public int extra;
        public int adherencePercent;
    }
}
