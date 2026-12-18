package m.co.rh.id.a_medic_log.app.ui.page;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import m.co.rh.id.a_medic_log.base.entity.MedicineReminder;

/** Pure JVM tests for {@link HomePage#shouldRepostCancelledReminder(boolean,
 * MedicineReminder)}; the boolean is the areNotificationsEnabled() state
 * (see the seam's Javadoc for why a raw POST_NOTIFICATIONS check would be
 * dead below API 33). */
public class HomePageTest {

    private static MedicineReminder reminder(Boolean reminderEnabled) {
        MedicineReminder medicineReminder = new MedicineReminder();
        medicineReminder.reminderEnabled = reminderEnabled;
        return medicineReminder;
    }

    @Test
    public void notificationsEnabled_enabledReminder_reposts() {
        assertTrue(HomePage.shouldRepostCancelledReminder(true, reminder(true)));
    }

    @Test
    public void notificationsDisabled_enabledReminder_skips() {
        assertFalse(HomePage.shouldRepostCancelledReminder(false, reminder(true)));
    }

    @Test
    public void notificationsEnabled_disabledReminder_skips() {
        // re-posting would resurrect a dismissed alert
        assertFalse(HomePage.shouldRepostCancelledReminder(true, reminder(false)));
    }

    @Test
    public void notificationsDisabled_disabledReminder_skips() {
        assertFalse(HomePage.shouldRepostCancelledReminder(false, reminder(false)));
    }

    @Test
    public void notificationsEnabled_nullReminder_skips() {
        // a reminder gone from the flow entirely must not NPE the callback
        assertFalse(HomePage.shouldRepostCancelledReminder(true, null));
    }

    @Test
    public void notificationsEnabled_nullEnabledFlag_treatedAsEnabled() {
        // only an explicit FALSE counts as disabled
        assertTrue(HomePage.shouldRepostCancelledReminder(true, reminder(null)));
    }
}
