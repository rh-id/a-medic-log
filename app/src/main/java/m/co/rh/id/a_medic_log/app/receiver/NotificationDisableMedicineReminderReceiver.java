package m.co.rh.id.a_medic_log.app.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import m.co.rh.id.a_medic_log.app.provider.component.AppLockManager;
import m.co.rh.id.a_medic_log.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_medic_log.app.provider.component.AppSharedPreferences;
import m.co.rh.id.a_medic_log.base.BaseApplication;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;

public class NotificationDisableMedicineReminderReceiver extends BroadcastReceiver {
    private static final String TAG = NotificationDisableMedicineReminderReceiver.class.getName();

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Provider provider = BaseApplication.of(context).getProvider();
            AppNotificationHandler appNotificationHandler = provider.get(AppNotificationHandler.class);
            AppLockManager appLockManager = provider.get(AppLockManager.class);
            AppSharedPreferences appSharedPreferences = provider.get(AppSharedPreferences.class);
            if (shouldDeferForLock(appSharedPreferences.isAppLockEnabled(), appLockManager.isLocked())) {
                // locked: no data mutation without auth; defer via a follow-up
                // notification (receiver startActivity() is blocked on API 31+)
                appNotificationHandler.postDisableReminderConfirmNotification(intent);
            } else {
                appNotificationHandler.disableMedicineReminder(intent);
            }
        } catch (Exception e) {
            ILogger logger = BaseApplication.of(context).getProvider().get(ILogger.class);
            logger.e(TAG, "Failed to handle disable medicine reminder action", e);
        }
    }

    /** The disable may only run when app lock is off OR the process is
     * unlocked. Lock state is per-process and the app is born locked, so
     * gating on isLocked() alone is never correct. */
    static boolean shouldDeferForLock(boolean isAppLockEnabled, boolean isLocked) {
        return isAppLockEnabled && isLocked;
    }
}
