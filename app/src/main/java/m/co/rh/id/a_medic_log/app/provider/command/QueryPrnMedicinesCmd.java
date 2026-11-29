package m.co.rh.id.a_medic_log.app.provider.command;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_medic_log.base.dao.MedicineDao;
import m.co.rh.id.a_medic_log.base.dao.MedicineReminderDao;
import m.co.rh.id.a_medic_log.base.dao.ProfileDao;
import m.co.rh.id.a_medic_log.base.entity.Medicine;
import m.co.rh.id.a_medic_log.base.entity.MedicineReminder;
import m.co.rh.id.a_medic_log.base.entity.Profile;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

/**
 * Computes the home quick-log list: per profile, the profile's medicines
 * (via the note join) minus the medicines that have at least one ENABLED
 * reminder. PRN identity is implicit: a medicine with no enabled reminder
 * is "as needed", matching the PDF report which renders the localized
 * "As needed (PRN)" label exactly for such medicines — there is no isPrn
 * flag and no schema change.
 */
public class QueryPrnMedicinesCmd {

    protected ProviderValue<ExecutorService> mExecutorService;
    protected ProviderValue<ProfileDao> mProfileDao;
    protected ProviderValue<MedicineDao> mMedicineDao;
    protected ProviderValue<MedicineReminderDao> mMedicineReminderDao;

    public QueryPrnMedicinesCmd(Provider provider) {
        mExecutorService = provider.lazyGet(ExecutorService.class);
        mProfileDao = provider.lazyGet(ProfileDao.class);
        mMedicineDao = provider.lazyGet(MedicineDao.class);
        mMedicineReminderDao = provider.lazyGet(MedicineReminderDao.class);
    }

    /**
     * Per profile, only the implicitly-PRN medicines (no enabled reminder),
     * profiles without any PRN medicine are omitted.
     */
    public Single<List<PrnProfileMedicines>> queryPrnMedicines() {
        return Single.fromCallable(() -> load(true))
                .subscribeOn(Schedulers.from(mExecutorService.get()));
    }

    /**
     * Per profile, ALL of the profile's medicines for the
     * "log other medicine" picker, profiles without any medicine are omitted.
     */
    public Single<List<PrnProfileMedicines>> queryAllMedicines() {
        return Single.fromCallable(() -> load(false))
                .subscribeOn(Schedulers.from(mExecutorService.get()));
    }

    private List<PrnProfileMedicines> load(boolean prnOnly) {
        List<Profile> profiles = mProfileDao.get().findProfiles();
        Map<Long, List<Medicine>> medicinesByProfileId = new HashMap<>();
        Map<Long, List<MedicineReminder>> enabledRemindersByProfileId = new HashMap<>();
        if (profiles != null) {
            for (Profile profile : profiles) {
                if (profile == null || profile.id == null) {
                    continue;
                }
                medicinesByProfileId.put(profile.id,
                        mMedicineDao.get().findMedicinesByProfileId(profile.id));
                if (prnOnly) {
                    enabledRemindersByProfileId.put(profile.id,
                            mMedicineReminderDao.get()
                                    .findMedicineRemindersEnabledByProfileId(profile.id));
                }
            }
        }
        return compute(prnOnly, profiles, medicinesByProfileId, enabledRemindersByProfileId);
    }

    /**
     * Pure grouping core, no Android dependency (unit-tested): filters each
     * profile's medicines against its enabled reminders when {@code prnOnly}
     * is set and drops profiles without any remaining medicine.
     */
    public static List<PrnProfileMedicines> compute(boolean prnOnly,
                                                    List<Profile> profiles,
                                                    Map<Long, List<Medicine>> medicinesByProfileId,
                                                    Map<Long, List<MedicineReminder>> enabledRemindersByProfileId) {
        List<PrnProfileMedicines> groups = new ArrayList<>();
        if (profiles == null || medicinesByProfileId == null) {
            return groups;
        }
        for (Profile profile : profiles) {
            if (profile == null || profile.id == null) {
                continue;
            }
            List<Medicine> medicines = medicinesByProfileId.get(profile.id);
            if (medicines == null || medicines.isEmpty()) {
                continue;
            }
            Set<Long> enabledMedicineIds = new HashSet<>();
            if (enabledRemindersByProfileId != null) {
                List<MedicineReminder> enabledReminders =
                        enabledRemindersByProfileId.get(profile.id);
                if (enabledReminders != null) {
                    for (MedicineReminder reminder : enabledReminders) {
                        // re-check the flag defensively (the DAO query already
                        // scopes to enabled), mirroring
                        // PdfReportData.getScheduleText
                        if (reminder == null || reminder.medicineId == null
                                || reminder.reminderEnabled == null
                                || !reminder.reminderEnabled) {
                            continue;
                        }
                        enabledMedicineIds.add(reminder.medicineId);
                    }
                }
            }
            ArrayList<Medicine> groupMedicines = new ArrayList<>();
            for (Medicine medicine : medicines) {
                if (medicine == null || medicine.id == null || medicine.noteId == null) {
                    // the note join of findMedicinesByProfileId already
                    // excludes note-less medicines, the guard mirrors
                    // TodayCalculator.profileIdOf
                    continue;
                }
                if (prnOnly && enabledMedicineIds.contains(medicine.id)) {
                    continue;
                }
                groupMedicines.add(medicine);
            }
            if (groupMedicines.isEmpty()) {
                continue;
            }
            groups.add(new PrnProfileMedicines(profile, groupMedicines));
        }
        return groups;
    }
}
