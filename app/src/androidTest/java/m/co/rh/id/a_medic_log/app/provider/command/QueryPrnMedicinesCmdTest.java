package m.co.rh.id.a_medic_log.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Date;
import java.util.List;

import m.co.rh.id.a_medic_log.ExportImportTestProviderModule;
import m.co.rh.id.a_medic_log.app.provider.component.MedicineReminderEventHandler;
import m.co.rh.id.a_medic_log.base.AppDatabase;
import m.co.rh.id.a_medic_log.base.dao.MedicineDao;
import m.co.rh.id.a_medic_log.base.dao.MedicineIntakeDao;
import m.co.rh.id.a_medic_log.base.dao.MedicineReminderDao;
import m.co.rh.id.a_medic_log.base.dao.NoteDao;
import m.co.rh.id.a_medic_log.base.dao.ProfileDao;
import m.co.rh.id.a_medic_log.base.entity.Medicine;
import m.co.rh.id.a_medic_log.base.entity.MedicineIntake;
import m.co.rh.id.a_medic_log.base.entity.MedicineReminder;
import m.co.rh.id.a_medic_log.base.entity.Note;
import m.co.rh.id.a_medic_log.base.entity.Profile;
import m.co.rh.id.aprovider.Provider;

/**
 * Instrumented tests of the home PRN quick-log flow end to end against the
 * real (in-memory) database: the {@link QueryPrnMedicinesCmd} list
 * membership follows the enabled-reminder state, and an intake executed the
 * way {@link PrnQuickLogConfirmSVDialog} does (construct at confirm-tap,
 * bypassing valid()) is persisted with its confirm-tap timestamp and shows
 * up in the profile-scoped intake queries.
 */
@RunWith(AndroidJUnit4.class)
public class QueryPrnMedicinesCmdTest {

    private Provider mProvider;
    private AppDatabase mAppDatabase;
    private ProfileDao mProfileDao;
    private NoteDao mNoteDao;
    private MedicineDao mMedicineDao;
    private MedicineReminderDao mMedicineReminderDao;
    private MedicineIntakeDao mMedicineIntakeDao;
    private QueryPrnMedicinesCmd mQueryPrnMedicinesCmd;
    private NewMedicineIntakeCmd mNewMedicineIntakeCmd;

    @Before
    public void init() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mProvider = Provider.createProvider(context, new ExportImportTestProviderModule());
        // blocks until the async handler load finishes; its constructor
        // subscribes Rx flows onto this provider's executor, so it must
        // complete before dispose or the observeOn schedule gets rejected
        mProvider.get(MedicineReminderEventHandler.class);
        mAppDatabase = mProvider.get(AppDatabase.class);
        mProfileDao = mProvider.get(ProfileDao.class);
        mNoteDao = mProvider.get(NoteDao.class);
        mMedicineDao = mProvider.get(MedicineDao.class);
        mMedicineReminderDao = mProvider.get(MedicineReminderDao.class);
        mMedicineIntakeDao = mProvider.get(MedicineIntakeDao.class);
        mQueryPrnMedicinesCmd = mProvider.get(QueryPrnMedicinesCmd.class);
        mNewMedicineIntakeCmd = mProvider.get(NewMedicineIntakeCmd.class);
    }

    @After
    public void cleanup() {
        mAppDatabase.close();
        mProvider.dispose();
    }

    @Test
    public void prnMembership_followsEnabledReminderState() {
        Profile profile = insertProfile("Profile", "about");
        Note note = insertNote(profile.id, "note", new Date());
        Medicine prnMedicine = insertMedicine(note.id, "Prn Medicine", "when needed");
        Medicine scheduledMedicine = insertMedicine(note.id, "Scheduled Medicine", "daily");
        insertMedicineReminder(scheduledMedicine.id, true);

        // prn: only the medicine without any enabled reminder, scheduled one excluded
        List<PrnProfileMedicines> prnGroups = mQueryPrnMedicinesCmd
                .queryPrnMedicines().blockingGet();
        assertEquals(1, prnGroups.size());
        assertEquals(profile.id, prnGroups.get(0).getProfile().id);
        assertEquals(1, prnGroups.get(0).getMedicines().size());
        assertEquals(prnMedicine.id, prnGroups.get(0).getMedicines().get(0).id);

        // picker: all medicines regardless of the reminder state
        List<PrnProfileMedicines> allGroups = mQueryPrnMedicinesCmd
                .queryAllMedicines().blockingGet();
        assertEquals(1, allGroups.size());
        assertEquals(2, allGroups.get(0).getMedicines().size());
    }

    @Test
    public void disablingReminder_reincludesMedicine() {
        Profile profile = insertProfile("Profile", "about");
        Note note = insertNote(profile.id, "note", new Date());
        Medicine medicine = insertMedicine(note.id, "Medicine", "desc");
        MedicineReminder reminder = insertMedicineReminder(medicine.id, true);

        List<PrnProfileMedicines> enabledGroups = mQueryPrnMedicinesCmd
                .queryPrnMedicines().blockingGet();
        assertTrue(enabledGroups.isEmpty());

        // the user disables the reminder, the medicine becomes implicitly PRN again
        reminder.reminderEnabled = false;
        mMedicineReminderDao.update(reminder);

        List<PrnProfileMedicines> disabledGroups = mQueryPrnMedicinesCmd
                .queryPrnMedicines().blockingGet();
        assertEquals(1, disabledGroups.size());
        assertEquals(1, disabledGroups.get(0).getMedicines().size());
        assertEquals(medicine.id, disabledGroups.get(0).getMedicines().get(0).id);
    }

    @Test
    public void quickLogFlow_intakePersistedWithConfirmTapTimestamp() {
        Profile profile = insertProfile("Profile", "about");
        Note note = insertNote(profile.id, "note", new Date());
        Medicine medicine = insertMedicine(note.id, "Prn Medicine", "when needed");

        // the medicine is in the quick-log list before the flow
        List<PrnProfileMedicines> prnGroups = mQueryPrnMedicinesCmd
                .queryPrnMedicines().blockingGet();
        assertEquals(1, prnGroups.size());

        // execute the intake the way the confirm dialog does: construct
        // MedicineIntake INSIDE the confirm handler (takenDateTime stamped
        // by the entity constructor at this exact point), bypassing valid()
        Date confirmTapTime = new Date();
        MedicineIntake medicineIntake = new MedicineIntake();
        medicineIntake.medicineId = medicine.id;
        medicineIntake.description = medicine.description;
        MedicineIntake inserted = mNewMedicineIntakeCmd.execute(medicineIntake).blockingGet();
        long persistedId = inserted.id;

        // assert: the intake is persisted with the confirm-tap timestamp
        MedicineIntake persisted = mMedicineIntakeDao.findMedicineIntakeById(persistedId);
        assertNotNull(persisted);
        assertEquals(medicine.id, persisted.medicineId);
        assertEquals("when needed", persisted.description);
        long delta = Math.abs(persisted.takenDateTime.getTime() - confirmTapTime.getTime());
        assertTrue("takenDateTime must be the confirm-tap stamp, delta=" + delta,
                delta <= 5000);

        // assert: the intake appears in the profile-scoped repository queries
        long from = persisted.takenDateTime.getTime() - 60_000;
        long to = persisted.takenDateTime.getTime() + 60_000;
        List<MedicineIntake> profileIntakes = mMedicineIntakeDao
                .findMedicineIntakesByProfileIdAndTakenDateTimeBetween(profile.id, from, to);
        assertEquals(1, profileIntakes.size());
        assertEquals(persistedId, (long) profileIntakes.get(0).id);
        List<MedicineIntake> lastIntakes = mMedicineIntakeDao
                .findLastIntakesByProfileId(profile.id);
        assertEquals(1, lastIntakes.size());
        assertEquals(persistedId, (long) lastIntakes.get(0).id);
    }

    // ---------------------------------------------------------------- seed builders
    // duplicated per test module: the app and base test provider modules
    // cannot share fixtures

    private Profile insertProfile(String name, String about) {
        Profile profile = new Profile();
        profile.name = name;
        profile.about = about;
        profile.id = mProfileDao.insert(profile);
        return profile;
    }

    private Note insertNote(Long profileId, String content, Date entryDateTime) {
        Note note = new Note();
        note.profileId = profileId;
        note.content = content;
        note.entryDateTime = entryDateTime;
        note.id = mNoteDao.insert(note);
        return note;
    }

    private Medicine insertMedicine(Long noteId, String name, String description) {
        Medicine medicine = new Medicine();
        medicine.noteId = noteId;
        medicine.name = name;
        medicine.description = description;
        medicine.id = mMedicineDao.insert(medicine);
        return medicine;
    }

    private MedicineReminder insertMedicineReminder(Long medicineId, boolean enabled) {
        MedicineReminder medicineReminder = new MedicineReminder();
        medicineReminder.medicineId = medicineId;
        medicineReminder.reminderEnabled = enabled;
        medicineReminder.startDateTime = new Date();
        medicineReminder.message = "take it";
        medicineReminder.id = mMedicineReminderDao.insert(medicineReminder);
        return medicineReminder;
    }
}
