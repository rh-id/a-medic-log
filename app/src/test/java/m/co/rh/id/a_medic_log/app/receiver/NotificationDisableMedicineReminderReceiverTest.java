package m.co.rh.id.a_medic_log.app.receiver;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NotificationDisableMedicineReminderReceiverTest {

    @Test
    public void lockEnabledAndLocked_defers() {
        assertTrue(NotificationDisableMedicineReminderReceiver
                .shouldDeferForLock(true, true));
    }

    @Test
    public void lockEnabledButUnlocked_doesNotDefer() {
        assertFalse(NotificationDisableMedicineReminderReceiver
                .shouldDeferForLock(true, false));
    }

    @Test
    public void lockDisabled_doesNotDeferEvenWhenLockFlagLingering() {
        assertFalse(NotificationDisableMedicineReminderReceiver
                .shouldDeferForLock(false, true));
        assertFalse(NotificationDisableMedicineReminderReceiver
                .shouldDeferForLock(false, false));
    }
}
