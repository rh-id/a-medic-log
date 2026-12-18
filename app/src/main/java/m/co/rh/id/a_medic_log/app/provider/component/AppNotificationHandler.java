package m.co.rh.id.a_medic_log.app.provider.component;

import android.Manifest;
import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.RequiresPermission;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.io.File;
import java.io.Serializable;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import co.rh.id.lib.rx3_utils.subject.QueueSubject;
import io.reactivex.rxjava3.core.BackpressureStrategy;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.provider.command.NewMedicineIntakeCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateMedicineReminderCmd;
import m.co.rh.id.a_medic_log.app.util.MedicineReminderNotificationBuilder;
import m.co.rh.id.a_medic_log.app.workmanager.MedicineReminderSnoozeWorker;
import m.co.rh.id.a_medic_log.app.workmanager.Keys;
import m.co.rh.id.a_medic_log.app.workmanager.Tags;
import m.co.rh.id.a_medic_log.base.dao.MedicineDao;
import m.co.rh.id.a_medic_log.base.dao.MedicineReminderDao;
import m.co.rh.id.a_medic_log.base.dao.NoteDao;
import m.co.rh.id.a_medic_log.base.dao.ProfileDao;
import m.co.rh.id.a_medic_log.base.entity.AndroidNotification;
import m.co.rh.id.a_medic_log.base.entity.Medicine;
import m.co.rh.id.a_medic_log.base.entity.MedicineIntake;
import m.co.rh.id.a_medic_log.base.entity.MedicineReminder;
import m.co.rh.id.a_medic_log.base.entity.Note;
import m.co.rh.id.a_medic_log.base.entity.Profile;
import m.co.rh.id.a_medic_log.base.provider.FileHelper;
import m.co.rh.id.a_medic_log.base.repository.AndroidNotificationRepository;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

public class AppNotificationHandler {
    private static final String TAG = AppNotificationHandler.class.getName();
    private static final int MAX_NOTIFICATION_IMAGE_DIMENSION = 512;

    private final Context mAppContext;
    private final ProviderValue<ILogger> mLogger;
    private final ProviderValue<ExecutorService> mExecutorService;
    private final ProviderValue<AndroidNotificationRepository> mAndroidNotificationRepo;
    private final ProviderValue<MedicineDao> mMedicineDao;
    private final ProviderValue<MedicineReminderDao> mMedicineReminderDao;
    private final ProviderValue<NoteDao> mNoteDao;
    private final ProviderValue<ProfileDao> mProfileDao;
    private final ProviderValue<NewMedicineIntakeCmd> mNewMedicineIntakeCmd;
    private final ProviderValue<UpdateMedicineReminderCmd> mUpdateMedicineReminderCmd;
    private final ProviderValue<MedicineReminderEventHandler> mMedicineReminderEventHandler;
    private final ProviderValue<WorkManager> mWorkManager;
    private final ProviderValue<FileHelper> mFileHelper;
    private final MedicineReminderNotificationBuilder mNotificationBuilder;
    private final ReentrantLock mLock;
    // same payload, different consumers: plain tap navigates to
    // NoteDetailPage, disable-confirm tap pushes the confirm dialog
    private QueueSubject<MedicineReminder> mMedicineReminderSubject;
    private QueueSubject<MedicineReminder> mDisableReminderConfirmSubject;

    public AppNotificationHandler(Provider provider) {
        mAppContext = provider.getContext().getApplicationContext();
        mLogger = provider.lazyGet(ILogger.class);
        mExecutorService = provider.lazyGet(ExecutorService.class);
        mAndroidNotificationRepo = provider.lazyGet(AndroidNotificationRepository.class);
        mMedicineDao = provider.lazyGet(MedicineDao.class);
        mMedicineReminderDao = provider.lazyGet(MedicineReminderDao.class);
        mNoteDao = provider.lazyGet(NoteDao.class);
        mProfileDao = provider.lazyGet(ProfileDao.class);
        mNewMedicineIntakeCmd = provider.lazyGet(NewMedicineIntakeCmd.class);
        mUpdateMedicineReminderCmd = provider.lazyGet(UpdateMedicineReminderCmd.class);
        mMedicineReminderEventHandler = provider.lazyGet(MedicineReminderEventHandler.class);
        mWorkManager = provider.lazyGet(WorkManager.class);
        mFileHelper = provider.lazyGet(FileHelper.class);
        mNotificationBuilder = new MedicineReminderNotificationBuilder(mAppContext);
        mLock = new ReentrantLock();
        mMedicineReminderSubject = new QueueSubject<>();
        mDisableReminderConfirmSubject = new QueueSubject<>();
    }
    @RequiresPermission("android.permission.POST_NOTIFICATIONS")
    public void postMedicineReminder(MedicineReminder medicineReminder) {
        mLock.lock();
        try {
            mNotificationBuilder.createMedicineReminderNotificationChannel();
            AndroidNotification androidNotification = mNotificationBuilder
                    .createAndroidNotification(medicineReminder);
            mAndroidNotificationRepo.get().insertNotification(androidNotification);
            Medicine medicine = mMedicineDao.get().findMedicineById(medicineReminder.medicineId);
            Note note = mNoteDao.get().findNoteById(medicine.noteId);
            Profile profile = mProfileDao.get().findProfileById(note.profileId);
            String title = mAppContext.getString(R.string.notification_title_medicine_reminder, profile.name, medicine.name);
            String content = medicineReminder.message;
            Bitmap imageBitmap = decodeMedicineImage(medicine.imageFileName);
            Notification notification = mNotificationBuilder
                    .buildMedicineReminderNotification(title, content, androidNotification.requestId,
                            imageBitmap);

            NotificationManagerCompat notificationManagerCompat = NotificationManagerCompat.from(mAppContext);
            notificationManagerCompat.notify(androidNotification.groupKey,
                    androidNotification.requestId,
                    notification);
        } catch (Exception e) {
            mLogger.get().d(TAG, "Failed to post medicine reminder: " + e.getMessage(), e);
        } finally {
            mLock.unlock();
        }
    }

    /**
     * Decodes the medicine image (preferring the full image and falling back to
     * its thumbnail) bounded to {@link #MAX_NOTIFICATION_IMAGE_DIMENSION} px on
     * the longest edge so BigPictureStyle stays sharp without exceeding Binder
     * IPC limits. Fails soft to null on missing or unreadable files.
     */
    private Bitmap decodeMedicineImage(String imageFileName) {
        if (imageFileName == null || imageFileName.isEmpty()) {
            return null;
        }
        try {
            File imageFile = mFileHelper.get().getMedicineImage(imageFileName);
            if (imageFile == null || !imageFile.exists()) {
                imageFile = mFileHelper.get().getMedicineImageThumbnail(imageFileName);
                if (imageFile == null || !imageFile.exists()) {
                    return null;
                }
            }
            String filePath = imageFile.getAbsolutePath();
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(filePath, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) {
                return null;
            }
            int inSampleSize = 1;
            int halfLongestEdge = Math.max(options.outWidth, options.outHeight) / 2;
            while ((halfLongestEdge / inSampleSize) >= MAX_NOTIFICATION_IMAGE_DIMENSION) {
                inSampleSize *= 2;
            }
            options.inJustDecodeBounds = false;
            options.inSampleSize = inSampleSize;
            Bitmap bitmap = BitmapFactory.decodeFile(filePath, options);
            if (bitmap == null) {
                return null;
            }
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            int longestEdge = Math.max(width, height);
            if (longestEdge > MAX_NOTIFICATION_IMAGE_DIMENSION) {
                double scale = (double) MAX_NOTIFICATION_IMAGE_DIMENSION / longestEdge;
                int targetWidth = Math.max(1, (int) Math.round(width * scale));
                int targetHeight = Math.max(1, (int) Math.round(height * scale));
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true);
                if (scaled != bitmap) {
                    bitmap.recycle();
                }
                bitmap = scaled;
            }
            return bitmap;
        } catch (Exception e) {
            mLogger.get().d(TAG, "Failed to decode medicine image: " + e.getMessage(), e);
            return null;
        }
    }

    public void removeNotification(Intent intent) {
        Serializable serializable = intent.getSerializableExtra(MedicineReminderNotificationBuilder.KEY_INT_REQUEST_ID);
        if (serializable instanceof Integer) {
            mExecutorService.get().execute(() ->
            {
                mLock.lock();
                try {
                    mAndroidNotificationRepo.get().deleteNotificationByRequestId((Integer) serializable);
                } catch (Exception e) {
                    mLogger.get().d(TAG, "Failed to post delete notification: " + e.getMessage(), e);
                } finally {
                    mLock.unlock();
                }
            });
        }
    }

    public void cancelNotificationSync(MedicineReminder medicineReminder) {
        mLock.lock();
        try {
            AndroidNotification androidNotification = mAndroidNotificationRepo.get().findByGroupTagAndRefId(MedicineReminderNotificationBuilder.GROUP_KEY_MEDICINE_REMINDER, medicineReminder.id);
            if (androidNotification != null) {
                cancelNotificationSync(androidNotification);
            }
        } catch (Exception e) {
            mLogger.get().d(TAG, "Failed to cancel notification: " + e.getMessage(), e);
        } finally {
            mLock.unlock();
        }
    }

    /** Cancels and deletes an already-looked-up {@link AndroidNotification} row. The caller must hold {@link #mLock}. */
    private void cancelNotificationSync(AndroidNotification androidNotification) {
        NotificationManagerCompat notificationManagerCompat = NotificationManagerCompat.from(mAppContext);
        notificationManagerCompat.cancel(androidNotification.groupKey,
                androidNotification.requestId);
        mAndroidNotificationRepo.get().deleteNotification(androidNotification);
    }

    public void takeMedicine(Intent intent) {
        Serializable serializable = intent.getSerializableExtra(MedicineReminderNotificationBuilder.KEY_INT_REQUEST_ID);
        if (serializable instanceof Integer) {
            mExecutorService.get().execute(() -> {
                mLock.lock();
                try {
                    AndroidNotification androidNotification =
                            mAndroidNotificationRepo.get().findByRequestId((int) serializable);
                    if (androidNotification != null && androidNotification.groupKey.equals(MedicineReminderNotificationBuilder.GROUP_KEY_MEDICINE_REMINDER)) {
                        MedicineReminder medicineReminder = mMedicineReminderDao.get().findMedicineReminderById(androidNotification.refId);
                        MedicineIntake medicineIntake = new MedicineIntake();
                        medicineIntake.medicineId = medicineReminder.medicineId;
                        medicineIntake.description = medicineReminder.message;
                        mNewMedicineIntakeCmd.get().execute(medicineIntake);
                        cancelNotificationSync(medicineReminder);
                    }
                } catch (Exception e) {
                    mLogger.get().d(TAG, "Failed to take medicine: " + e.getMessage(), e);
                } finally {
                    mLock.unlock();
                }
            });
        }
    }

    public void snoozeMedicineReminder(Intent intent) {
        Serializable serializable = intent.getSerializableExtra(MedicineReminderNotificationBuilder.KEY_INT_REQUEST_ID);
        if (serializable instanceof Integer) {
            mExecutorService.get().execute(() -> {
                mLock.lock();
                try {
                    AndroidNotification androidNotification =
                            mAndroidNotificationRepo.get().findByRequestId((int) serializable);
                    if (androidNotification != null && androidNotification.groupKey.equals(MedicineReminderNotificationBuilder.GROUP_KEY_MEDICINE_REMINDER)) {
                        MedicineReminder medicineReminder = mMedicineReminderDao.get().findMedicineReminderById(androidNotification.refId);
                        cancelNotificationSync(medicineReminder);
                        OneTimeWorkRequest snoozeWorkRequest = new OneTimeWorkRequest.Builder(MedicineReminderSnoozeWorker.class)
                                .setInitialDelay(15, TimeUnit.MINUTES)
                                .setInputData(new Data.Builder().putLong(Keys.LONG_MEDICINE_REMINDER_ID, medicineReminder.id).build())
                                .build();
                        mWorkManager.get().enqueueUniqueWork(Tags.SNOOZE_TAG + medicineReminder.id, ExistingWorkPolicy.REPLACE, snoozeWorkRequest);
                    }
                } catch (Exception e) {
                    mLogger.get().d(TAG, "Failed to snooze medicine reminder: " + e.getMessage(), e);
                } finally {
                    mLock.unlock();
                }
            });
        }
    }

    public void disableMedicineReminder(Intent intent) {
        Serializable serializable = intent.getSerializableExtra(MedicineReminderNotificationBuilder.KEY_INT_REQUEST_ID);
        if (serializable instanceof Integer) {
            mExecutorService.get().execute(() -> {
                mLock.lock();
                try {
                    AndroidNotification androidNotification =
                            mAndroidNotificationRepo.get().findByRequestId((int) serializable);
                    if (androidNotification != null && androidNotification.groupKey.equals(MedicineReminderNotificationBuilder.GROUP_KEY_MEDICINE_REMINDER)) {
                        MedicineReminder medicineReminder = mMedicineReminderDao.get().findMedicineReminderById(androidNotification.refId);
                        medicineReminder.reminderEnabled = false;
                        medicineReminder = mUpdateMedicineReminderCmd.get().execute(medicineReminder).blockingGet();
                        cancelNotificationSync(medicineReminder);
                        mMedicineReminderEventHandler.get()
                                .cancelMedicineReminderNotificationWork(Collections.singletonList(medicineReminder));
                        mWorkManager.get().cancelUniqueWork(Tags.SNOOZE_TAG + medicineReminder.id);
                    }
                } catch (Exception e) {
                    mLogger.get().d(TAG, "Failed to disable medicine reminder: " + e.getMessage(), e);
                } finally {
                    mLock.unlock();
                }
            });
        }
    }

    /** Defer path of the disable receiver while locked (no data mutation
     * without auth): posts a follow-up carrying the ORIGINAL requestId plus
     * {@link MedicineReminderNotificationBuilder#KEY_BOOL_DISABLE_CONFIRM}.
     * No row is inserted; the original reminder row stays the source of truth. */
    public void postDisableReminderConfirmNotification(Intent intent) {
        Serializable serializable = intent.getSerializableExtra(MedicineReminderNotificationBuilder.KEY_INT_REQUEST_ID);
        if (serializable instanceof Integer) {
            mExecutorService.get().execute(() -> {
                mLock.lock();
                try {
                    AndroidNotification androidNotification =
                            mAndroidNotificationRepo.get().findByRequestId((int) serializable);
                    if (androidNotification != null && androidNotification.groupKey.equals(MedicineReminderNotificationBuilder.GROUP_KEY_MEDICINE_REMINDER)) {
                        MedicineReminder medicineReminder = mMedicineReminderDao.get().findMedicineReminderById(androidNotification.refId);
                        if (medicineReminder == null) {
                            // reminder deleted since the disable tap: orphaned
                            // row, nothing left to confirm
                            cancelNotificationSync(androidNotification);
                            return;
                        }
                        if (ContextCompat.checkSelfPermission(mAppContext, Manifest.permission.POST_NOTIFICATIONS)
                                != PackageManager.PERMISSION_GRANTED) {
                            // notifications revoked: follow-up cannot be shown,
                            // clean up the orphaned row
                            cancelNotificationSync(androidNotification);
                            return;
                        }
                        Medicine medicine = mMedicineDao.get().findMedicineById(medicineReminder.medicineId);
                        mNotificationBuilder.createMedicineReminderNotificationChannel();
                        String title = mAppContext.getString(R.string.notification_title_disable_reminder);
                        String content = mAppContext.getString(R.string.notification_text_disable_reminder, medicine.name);
                        Notification notification = mNotificationBuilder
                                .buildDisableConfirmNotification(title, content, (int) serializable);
                        NotificationManagerCompat notificationManagerCompat = NotificationManagerCompat.from(mAppContext);
                        notificationManagerCompat.notify(
                                MedicineReminderNotificationBuilder.disableConfirmNotificationId((int) serializable),
                                notification);
                    }
                } catch (Exception e) {
                    mLogger.get().d(TAG, "Failed to post disable reminder confirm notification: " + e.getMessage(), e);
                } finally {
                    mLock.unlock();
                }
            });
        }
    }

    /** Reminder-id keyed variant of {@link #disableMedicineReminder(Intent)}
     * for the confirm-dialog side: the follow-up row was already consumed by
     * {@link #processNotification(Intent)}, so only the reminder state is
     * persisted and its alarm/snooze work cancelled. */
    public void disableMedicineReminderById(long medicineReminderId) {
        mExecutorService.get().execute(() -> {
            mLock.lock();
            try {
                MedicineReminder medicineReminder = mMedicineReminderDao.get().findMedicineReminderById(medicineReminderId);
                if (medicineReminder == null) {
                    // the reminder was deleted while the confirm dialog was open
                    return;
                }
                medicineReminder.reminderEnabled = false;
                medicineReminder = mUpdateMedicineReminderCmd.get().execute(medicineReminder).blockingGet();
                mMedicineReminderEventHandler.get()
                        .cancelMedicineReminderNotificationWork(Collections.singletonList(medicineReminder));
                mWorkManager.get().cancelUniqueWork(Tags.SNOOZE_TAG + medicineReminder.id);
            } catch (Exception e) {
                mLogger.get().d(TAG, "Failed to disable medicine reminder by id: " + e.getMessage(), e);
            } finally {
                mLock.unlock();
            }
        });
    }

    public void processNotification(Intent intent) {
        Serializable serializable = intent.getSerializableExtra(MedicineReminderNotificationBuilder.KEY_INT_REQUEST_ID);
        if (serializable instanceof Integer) {
            // the confirm follow-up reuses the reminder's requestId plus the
            // marker: its tap must not take the plain navigation branch
            boolean disableConfirm = intent.getBooleanExtra(
                    MedicineReminderNotificationBuilder.KEY_BOOL_DISABLE_CONFIRM, false);
            mExecutorService.get().execute(() -> {
                mLock.lock();
                try {
                    AndroidNotification androidNotification =
                            mAndroidNotificationRepo.get().findByRequestId((int) serializable);
                    if (androidNotification != null && androidNotification.groupKey.equals(MedicineReminderNotificationBuilder.GROUP_KEY_MEDICINE_REMINDER)) {
                        if (disableConfirm) {
                            handleDisableConfirmTap(androidNotification);
                        } else {
                            MedicineReminder medicineReminder = mMedicineReminderDao.get().findMedicineReminderById(androidNotification.refId);
                            mMedicineReminderSubject.onNext(medicineReminder);
                            cancelNotificationSync(medicineReminder);
                        }
                    }
                } catch (Exception e) {
                    mLogger.get().d(TAG, "Failed to process notification: " + e.getMessage(), e);
                } finally {
                    mLock.unlock();
                }
            });
        }
    }

    /** Confirm branch of {@link #processNotification(Intent)}: emits the
     * reminder on {@link #mDisableReminderConfirmSubject} for HomePage to
     * push the dialog. A deleted reminder is never emitted, it is cleaned up
     * instead (onNext(null) would NPE the subscriber). */
    private void handleDisableConfirmTap(AndroidNotification androidNotification) {
        MedicineReminder medicineReminder = mMedicineReminderDao.get().findMedicineReminderById(androidNotification.refId);
        if (medicineReminder == null) {
            cancelNotificationSync(androidNotification);
            return;
        }
        // the follow-up was auto-cancelled by the tap itself; this consumes
        // the ORIGINAL reminder notification's row
        cancelNotificationSync(androidNotification);
        mDisableReminderConfirmSubject.onNext(medicineReminder);
    }

    public Flowable<MedicineReminder> getMedicineReminderFlow() {
        return Flowable.fromObservable(mMedicineReminderSubject, BackpressureStrategy.BUFFER)
                .subscribeOn(Schedulers.from(mExecutorService.get()));
    }

    public Flowable<MedicineReminder> getDisableReminderConfirmFlow() {
        return Flowable.fromObservable(mDisableReminderConfirmSubject, BackpressureStrategy.BUFFER)
                .subscribeOn(Schedulers.from(mExecutorService.get()));
    }
}
