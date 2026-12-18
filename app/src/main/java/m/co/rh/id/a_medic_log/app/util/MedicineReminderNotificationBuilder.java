package m.co.rh.id.a_medic_log.app.util;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;

import androidx.annotation.RequiresPermission;
import androidx.core.app.NotificationCompat;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.MainActivity;
import m.co.rh.id.a_medic_log.app.receiver.NotificationDeleteReceiver;
import m.co.rh.id.a_medic_log.app.receiver.NotificationDisableMedicineReminderReceiver;
import m.co.rh.id.a_medic_log.app.receiver.NotificationSnoozeMedicineReminderReceiver;
import m.co.rh.id.a_medic_log.app.receiver.NotificationTakeMedicineReceiver;
import m.co.rh.id.a_medic_log.base.entity.AndroidNotification;
import m.co.rh.id.a_medic_log.base.entity.MedicineReminder;

public class MedicineReminderNotificationBuilder {

    public static final String GROUP_KEY_MEDICINE_REMINDER = "GROUP_KEY_MEDICINE_REMINDER";
    public static final String KEY_INT_REQUEST_ID = "KEY_INT_REQUEST_ID";
    /** Marker extra on the disable-confirm follow-up's content intent: routes
     * its tap into processNotification's confirm branch instead of the plain
     * reminder navigation. */
    public static final String KEY_BOOL_DISABLE_CONFIRM = "KEY_BOOL_DISABLE_CONFIRM";
    private static final String CHANNEL_ID_MEDICINE_REMINDER = "CHANNEL_ID_MEDICINE_REMINDER";
    private static final int LARGE_ICON_MAX_SIZE = 128;
    /** Offset so the follow-up's notification id (and PendingIntent request
     * code) never collides with a reminder notification's requestId, a
     * persistent counter starting at 0. */
    public static final int DISABLE_CONFIRM_NOTIFICATION_ID_OFFSET = 1_000_000;

    private final Context mAppContext;

    public MedicineReminderNotificationBuilder(Context appContext) {
        mAppContext = appContext;
    }

    public AndroidNotification createAndroidNotification(MedicineReminder medicineReminder) {
        AndroidNotification androidNotification = new AndroidNotification();
        androidNotification.groupKey = GROUP_KEY_MEDICINE_REMINDER;
        androidNotification.refId = medicineReminder.id;
        return androidNotification;
    }

    @RequiresPermission("android.permission.POST_NOTIFICATIONS")
    public void createMedicineReminderNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence name = mAppContext.getString(R.string.notification_channel_name_medicine_reminder);
            String description = mAppContext.getString(R.string.notification_channel_description_medicine_reminder);
            int importance = NotificationManager.IMPORTANCE_DEFAULT;
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID_MEDICINE_REMINDER,
                    name, importance);
            channel.setDescription(description);

            NotificationManager notificationManager = mAppContext.getSystemService(NotificationManager.class);
            notificationManager.createNotificationChannel(channel);
        }
    }

    /**
     * Builds the medicine reminder notification. When imageBitmap is non-null,
     * attaches a 1:1 square center-cropped large icon for the collapsed state
     * and a BigPictureStyle for the expanded state; when null, falls back to
     * the icon-only look.
     */
    public Notification buildMedicineReminderNotification(String title, String content, int requestId,
                                                          Bitmap imageBitmap) {
        int intentFlag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            intentFlag = PendingIntent.FLAG_IMMUTABLE;
        }
        Intent receiverIntent = new Intent(mAppContext, MainActivity.class);
        receiverIntent.putExtra(KEY_INT_REQUEST_ID, requestId);
        PendingIntent pendingIntent = PendingIntent.getActivity(mAppContext, requestId, receiverIntent,
                intentFlag);
        Intent deleteIntent = new Intent(mAppContext, NotificationDeleteReceiver.class);
        deleteIntent.putExtra(KEY_INT_REQUEST_ID, requestId);
        PendingIntent deletePendingIntent = PendingIntent.getBroadcast(mAppContext, requestId, deleteIntent,
                intentFlag);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(mAppContext, CHANNEL_ID_MEDICINE_REMINDER)
                .setSmallIcon(R.drawable.ic_notification)
                .setColorized(true)
                .setColor(mAppContext.getResources().getColor(R.color.indigo_500))
                .setContentTitle(title)
                .setContentText(content)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setDeleteIntent(deletePendingIntent)
                .setGroup(GROUP_KEY_MEDICINE_REMINDER)
                .setAutoCancel(false)
                // product decision: medicine content stays hidden on the
                // lockscreen/AOD for all users, regardless of app lock
                .setVisibility(NotificationCompat.VISIBILITY_SECRET);
        if (imageBitmap != null) {
            builder.setLargeIcon(createSquareLargeIcon(imageBitmap));
            NotificationCompat.BigPictureStyle bigPictureStyle = new NotificationCompat.BigPictureStyle()
                    .bigPicture(imageBitmap)
                    .bigLargeIcon((Bitmap) null)
                    .setBigContentTitle(title);
            if (content != null && !content.isEmpty()) {
                bigPictureStyle.setSummaryText(content);
            }
            builder.setStyle(bigPictureStyle);
        }
        Intent intentTakeMedicine = new Intent(mAppContext, NotificationTakeMedicineReceiver.class);
        intentTakeMedicine.putExtra(KEY_INT_REQUEST_ID, requestId);
        PendingIntent pendingIntentTakeMedicine = PendingIntent.getBroadcast(mAppContext, requestId, intentTakeMedicine,
                intentFlag);
        builder.addAction(R.drawable.ic_check_black, mAppContext.getString(R.string.take_medicine), pendingIntentTakeMedicine);
        Intent intentDisableMedicineReminder = new Intent(mAppContext, NotificationDisableMedicineReminderReceiver.class);
        intentDisableMedicineReminder.putExtra(KEY_INT_REQUEST_ID, requestId);
        PendingIntent pendingIntentDisableMedicineReminder = PendingIntent.getBroadcast(mAppContext, requestId, intentDisableMedicineReminder,
                intentFlag);
        builder.addAction(R.drawable.ic_timer_off_black, mAppContext.getString(R.string.disable_reminder), pendingIntentDisableMedicineReminder);
        Intent intentSnoozeMedicineReminder = new Intent(mAppContext, NotificationSnoozeMedicineReminderReceiver.class);
        intentSnoozeMedicineReminder.putExtra(KEY_INT_REQUEST_ID, requestId);
        PendingIntent pendingIntentSnooze = PendingIntent.getBroadcast(mAppContext, requestId, intentSnoozeMedicineReminder,
                intentFlag);
        builder.addAction(R.drawable.ic_snooze_black, mAppContext.getString(R.string.snooze), pendingIntentSnooze);
        return builder.build();
    }

    /** Follow-up notification shown when Disable is tapped while the app lock
     * is engaged; auto-cancels on tap. Its content intent carries the
     * ORIGINAL requestId plus {@link #KEY_BOOL_DISABLE_CONFIRM} so the tap
     * lands in processNotification's confirm branch once unlocked. */
    public Notification buildDisableConfirmNotification(String title, String content, int requestId) {
        int intentFlag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            intentFlag = PendingIntent.FLAG_IMMUTABLE;
        }
        int confirmNotificationId = disableConfirmNotificationId(requestId);
        Intent intent = new Intent(mAppContext, MainActivity.class);
        intent.putExtra(KEY_INT_REQUEST_ID, requestId);
        intent.putExtra(KEY_BOOL_DISABLE_CONFIRM, true);
        // distinct request code or PendingIntent.getActivity would match the
        // reminder's own content intent (extras are not in Intent.filterEquals)
        PendingIntent pendingIntent = PendingIntent.getActivity(mAppContext, confirmNotificationId,
                intent, intentFlag);
        return new NotificationCompat.Builder(mAppContext, CHANNEL_ID_MEDICINE_REMINDER)
                .setSmallIcon(R.drawable.ic_notification)
                .setColorized(true)
                .setColor(mAppContext.getResources().getColor(R.color.indigo_500))
                .setContentTitle(title)
                .setContentText(content)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                // same product decision as the reminder notification above, the
                // medicine name must not show on the device lockscreen/AOD
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .build();
    }

    /** Notification id (and content-intent request code) of the follow-up for
     * a reminder with the given requestId; every post/cancel site must use
     * this so ids never drift apart. */
    public static int disableConfirmNotificationId(int requestId) {
        return requestId + DISABLE_CONFIRM_NOTIFICATION_ID_OFFSET;
    }

    /**
     * Center-crops the source image into a 1:1 square and caps it at
     * {@link #LARGE_ICON_MAX_SIZE} px so collapsed notifications display a
     * square thumbnail instead of a misaligned wide crop.
     */
    private Bitmap createSquareLargeIcon(Bitmap source) {
        int size = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - size) / 2;
        int y = (source.getHeight() - size) / 2;
        Bitmap cropped = Bitmap.createBitmap(source, x, y, size, size);
        if (size > LARGE_ICON_MAX_SIZE) {
            Bitmap scaled = Bitmap.createScaledBitmap(
                    cropped, LARGE_ICON_MAX_SIZE, LARGE_ICON_MAX_SIZE, true);
            if (scaled != cropped && cropped != source) {
                cropped.recycle();
            }
            return scaled;
        }
        return cropped;
    }
}
