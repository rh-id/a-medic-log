package m.co.rh.id.a_medic_log.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import m.co.rh.id.a_medic_log.app.model.AdherenceReport;
import m.co.rh.id.a_medic_log.app.util.AdherenceCalculator;
import m.co.rh.id.a_medic_log.base.entity.Medicine;
import m.co.rh.id.a_medic_log.base.entity.MedicineDoseOccurrence;
import m.co.rh.id.a_medic_log.base.entity.MedicineIntake;
import m.co.rh.id.a_medic_log.base.entity.MedicineReminder;
import m.co.rh.id.a_medic_log.base.entity.Profile;

/**
 * Unit tests of the {@link QueryPrnMedicinesCmd} grouping core plus the
 * cmd-level adherence contract of a quick-logged PRN intake: the intake
 * surfaces as EXTRA without changing the percentage, and a reminder added
 * later on the same medicine flips that same-day intake from EXTRA to
 * TAKEN (expected: the intake now matches the newly expected dose).
 */
public class QueryPrnMedicinesCmdTest {

    // 2026-09-07 is a Monday, used as the anchor for the fixed test ranges
    private static final int YEAR = 2026;
    private static final int MONTH = Calendar.SEPTEMBER;

    private static Date date(int dayOfMonth, int hourOfDay, int minute) {
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(YEAR, MONTH, dayOfMonth, hourOfDay, minute, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTime();
    }

    private static Medicine medicine(long medicineId, Long noteId, String name) {
        Medicine medicine = new Medicine();
        medicine.id = medicineId;
        medicine.noteId = noteId;
        medicine.name = name;
        return medicine;
    }

    private static MedicineReminder reminder(long reminderId, long medicineId, boolean enabled) {
        MedicineReminder medicineReminder = new MedicineReminder();
        medicineReminder.id = reminderId;
        medicineReminder.medicineId = medicineId;
        medicineReminder.reminderEnabled = enabled;
        return medicineReminder;
    }

    private static Profile profile(long profileId, String name) {
        Profile profile = new Profile();
        profile.id = profileId;
        profile.name = name;
        return profile;
    }

    private static MedicineDoseOccurrence occurrence(long reminderId, long medicineId,
                                                     Date scheduledDateTime) {
        MedicineDoseOccurrence doseOccurrence = new MedicineDoseOccurrence();
        doseOccurrence.reminderId = reminderId;
        doseOccurrence.medicineId = medicineId;
        doseOccurrence.scheduledDateTime = scheduledDateTime;
        return doseOccurrence;
    }

    private static MedicineIntake intake(long medicineId, Date takenDateTime) {
        MedicineIntake medicineIntake = new MedicineIntake();
        medicineIntake.medicineId = medicineId;
        medicineIntake.takenDateTime = takenDateTime;
        return medicineIntake;
    }

    @Test
    public void compute_includesMedicinesWithoutEnabledReminder() {
        Profile profile = profile(1L, "profile A");
        Medicine prnMedicine = medicine(1L, 1L, "prn medicine");
        Map<Long, List<Medicine>> medicines = new HashMap<>();
        medicines.put(1L, Collections.singletonList(prnMedicine));

        List<PrnProfileMedicines> groups = QueryPrnMedicinesCmd.compute(true,
                Collections.singletonList(profile), medicines, new HashMap<>());

        assertEquals(1, groups.size());
        assertEquals(profile, groups.get(0).getProfile());
        assertEquals(1, groups.get(0).getMedicines().size());
        assertEquals(prnMedicine, groups.get(0).getMedicines().get(0));
    }

    @Test
    public void compute_excludesMedicinesWithEnabledReminder() {
        Profile profile = profile(1L, "profile A");
        Medicine scheduledMedicine = medicine(1L, 1L, "scheduled medicine");
        Medicine prnMedicine = medicine(2L, 1L, "prn medicine");
        Map<Long, List<Medicine>> medicines = new HashMap<>();
        medicines.put(1L, Arrays.asList(scheduledMedicine, prnMedicine));
        Map<Long, List<MedicineReminder>> enabledReminders = new HashMap<>();
        enabledReminders.put(1L, Collections.singletonList(reminder(10L, 1L, true)));

        List<PrnProfileMedicines> groups = QueryPrnMedicinesCmd.compute(true,
                Collections.singletonList(profile), medicines, enabledReminders);

        // one medicine with at least one ENABLED reminder is out, the
        // reminder-less one stays
        assertEquals(1, groups.size());
        assertEquals(1, groups.get(0).getMedicines().size());
        assertEquals(2L, (long) groups.get(0).getMedicines().get(0).id);
    }

    @Test
    public void compute_disabledReminderAloneDoesNotExclude() {
        Profile profile = profile(1L, "profile A");
        Medicine medicine = medicine(1L, 1L, "medicine");
        Map<Long, List<Medicine>> medicines = new HashMap<>();
        medicines.put(1L, Collections.singletonList(medicine));
        Map<Long, List<MedicineReminder>> enabledReminders = new HashMap<>();
        // a DISABLED reminder must not count: only enabled ones make a
        // medicine scheduled
        enabledReminders.put(1L, Collections.singletonList(reminder(10L, 1L, false)));

        List<PrnProfileMedicines> groups = QueryPrnMedicinesCmd.compute(true,
                Collections.singletonList(profile), medicines, enabledReminders);

        assertEquals(1, groups.size());
        assertEquals(1, groups.get(0).getMedicines().size());
    }

    @Test
    public void compute_skipsMedicinesWithoutNote() {
        Profile profile = profile(1L, "profile A");
        Medicine notelessMedicine = medicine(1L, null, "noteless medicine");
        Medicine normalMedicine = medicine(2L, 1L, "normal medicine");
        Map<Long, List<Medicine>> medicines = new HashMap<>();
        medicines.put(1L, Arrays.asList(notelessMedicine, normalMedicine));

        List<PrnProfileMedicines> groups = QueryPrnMedicinesCmd.compute(true,
                Collections.singletonList(profile), medicines, null);

        // the note join of the real query already excludes note-less
        // medicines, the guard is the same defensive skip TodayCalculator uses
        assertEquals(1, groups.size());
        assertEquals(1, groups.get(0).getMedicines().size());
        assertEquals(2L, (long) groups.get(0).getMedicines().get(0).id);
    }

    @Test
    public void compute_nullAndEmptyInputsProduceNoGroups() {
        assertTrue(QueryPrnMedicinesCmd.compute(true, null, null, null).isEmpty());
        assertTrue(QueryPrnMedicinesCmd.compute(true, Collections.emptyList(),
                new HashMap<>(), null).isEmpty());
        // profile without medicines is dropped
        Map<Long, List<Medicine>> medicines = new HashMap<>();
        medicines.put(1L, Collections.emptyList());
        assertTrue(QueryPrnMedicinesCmd.compute(true,
                Collections.singletonList(profile(1L, "profile A")), medicines, null).isEmpty());
    }

    @Test
    public void compute_allModeKeepsScheduledMedicines() {
        Profile profile = profile(1L, "profile A");
        Medicine scheduledMedicine = medicine(1L, 1L, "scheduled medicine");
        Medicine prnMedicine = medicine(2L, 1L, "prn medicine");
        Map<Long, List<Medicine>> medicines = new HashMap<>();
        medicines.put(1L, Arrays.asList(scheduledMedicine, prnMedicine));
        Map<Long, List<MedicineReminder>> enabledReminders = new HashMap<>();
        enabledReminders.put(1L, Collections.singletonList(reminder(10L, 1L, true)));

        // the "log other medicine" picker lists ALL medicines regardless of
        // the reminder state
        List<PrnProfileMedicines> groups = QueryPrnMedicinesCmd.compute(false,
                Collections.singletonList(profile), medicines, enabledReminders);

        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).getMedicines().size());
    }

    /**
     * Cmd-level adherence contract of a quick-log: the quick-logged intake
     * on the reminder-less medicine (the compute() output) is EXTRA in the
     * adherence report and leaves the scheduled medicine's percentage
     * untouched — the calculator itself is unchanged.
     */
    @Test
    public void quickLoggedIntake_isExtra_adherencePercentUnchanged() {
        // profile A owns the scheduled medicine 1 and the PRN medicine 2
        // (both from compute(), medicine 2 has no enabled reminder)
        Profile profile = profile(1L, "profile A");
        Map<Long, Medicine> medicineMap = new HashMap<>();
        medicineMap.put(1L, medicine(1L, 1L, "scheduled medicine"));
        medicineMap.put(2L, medicine(2L, 1L, "prn medicine"));
        Map<Long, List<Medicine>> medicines = new HashMap<>();
        medicines.put(1L, Arrays.asList(medicineMap.get(1L), medicineMap.get(2L)));
        List<PrnProfileMedicines> groups = QueryPrnMedicinesCmd.compute(true,
                Collections.singletonList(profile), medicines, new HashMap<>());
        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).getMedicines().size());

        // one scheduled dose taken, then the PRN medicine quick-logged once
        Date now = date(13, 12, 0);
        List<MedicineDoseOccurrence> occurrences = Collections.singletonList(
                occurrence(10L, 1L, date(7, 8, 0)));
        List<MedicineIntake> intakes = Arrays.asList(
                intake(1L, date(7, 8, 10)),
                intake(2L, date(8, 15, 0)));

        AdherenceReport report = AdherenceCalculator.calculate(1L, 7, now,
                occurrences, intakes, medicineMap, profile);

        assertEquals(1, report.totalTaken);
        assertEquals(0, report.totalMissed);
        // the quick-logged intake is extra, informational only
        assertEquals(1, report.totalExtra);
        assertEquals(100, report.adherencePercent);
    }

    /**
     * A reminder added LATER to a previously reminder-less medicine: the
     * same-day quick-logged intake now sits within the new dose's window and
     * flips from EXTRA to TAKEN. That flip is acceptable and expected — the
     * dose became expected on that day the moment the reminder went live.
     */
    @Test
    public void reminderAddedLater_sameDayExtraFlipsToTaken() {
        Profile profile = profile(1L, "profile A");
        Medicine prnMedicine = medicine(1L, 1L, "prn medicine");
        Map<Long, List<Medicine>> medicines = new HashMap<>();
        medicines.put(1L, Collections.singletonList(prnMedicine));
        // before: no enabled reminder, the medicine is quick-logged
        List<PrnProfileMedicines> groupsBefore = QueryPrnMedicinesCmd.compute(true,
                Collections.singletonList(profile), medicines, new HashMap<>());
        assertEquals(1, groupsBefore.size());

        // the user quick-logs at 08:05 on Sep 7
        List<MedicineIntake> intakes = Collections.singletonList(
                intake(1L, date(7, 8, 5)));

        Date now = date(7, 12, 0);
        AdherenceReport before = AdherenceCalculator.calculate(1L, 7, now,
                Collections.emptyList(), intakes, mapOf(prnMedicine), profile);
        assertEquals(1, before.totalExtra);
        assertEquals(0, before.totalTaken);
        assertEquals(0, before.adherencePercent);

        // after: a reminder is enabled (its occurrence lands on the same day
        // at 08:00), the medicine is no longer in the quick-log list
        Map<Long, List<MedicineReminder>> enabledReminders = new HashMap<>();
        enabledReminders.put(1L, Collections.singletonList(reminder(10L, 1L, true)));
        List<PrnProfileMedicines> groupsAfter = QueryPrnMedicinesCmd.compute(true,
                Collections.singletonList(profile), medicines, enabledReminders);
        assertTrue(groupsAfter.isEmpty());

        AdherenceReport after = AdherenceCalculator.calculate(1L, 7, now,
                Collections.singletonList(occurrence(10L, 1L, date(7, 8, 0))),
                intakes, mapOf(prnMedicine), profile);
        // the same intake is consumed by the newly expected dose: EXTRA -> TAKEN
        assertEquals(0, after.totalExtra);
        assertEquals(1, after.totalTaken);
        assertEquals(100, after.adherencePercent);
    }

    private static Map<Long, Medicine> mapOf(Medicine medicine) {
        Map<Long, Medicine> medicineMap = new HashMap<>();
        medicineMap.put(medicine.id, medicine);
        return medicineMap;
    }
}
