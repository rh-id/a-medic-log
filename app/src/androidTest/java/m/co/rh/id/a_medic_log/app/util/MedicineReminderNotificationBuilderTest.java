package m.co.rh.id.a_medic_log.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Parcelable;

import androidx.core.app.NotificationCompat;
import androidx.core.os.BundleCompat;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class MedicineReminderNotificationBuilderTest {

    private Context mContext;
    private MedicineReminderNotificationBuilder mBuilder;

    @Before
    public void init() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mBuilder = new MedicineReminderNotificationBuilder(mContext);
    }

    @Test
    public void buildNotification_withLandscapeImage_setsBigPictureAndSquareLargeIcon() {
        Bitmap image = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
        String title = "Profile - Medicine";
        String content = "Take 1 tablet after meal";

        Notification notification = mBuilder.buildMedicineReminderNotification(
                title, content, 101, image);

        assertNotNull(notification.extras);
        String template = notification.extras.getString(Notification.EXTRA_TEMPLATE);
        assertNotNull(template);
        assertTrue(template.contains("BigPictureStyle"));

        Parcelable pictureExtra = BundleCompat.getParcelable(
                notification.extras, Notification.EXTRA_PICTURE, Parcelable.class);
        if (pictureExtra == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            pictureExtra = BundleCompat.getParcelable(
                    notification.extras, Notification.EXTRA_PICTURE_ICON, Parcelable.class);
        }
        assertNotNull(pictureExtra);
        assertNotNull(NotificationCompat.BigPictureStyle.getPictureIcon(notification.extras));

        CharSequence summaryText = notification.extras.getCharSequence(
                Notification.EXTRA_SUMMARY_TEXT);
        assertNotNull(summaryText);
        assertEquals(content, summaryText.toString());

        assertTrue(notification.extras.containsKey(Notification.EXTRA_LARGE_ICON_BIG));
        assertNull(BundleCompat.getParcelable(
                notification.extras, Notification.EXTRA_LARGE_ICON_BIG, Parcelable.class));

        Bitmap largeIconBitmap = extractLargeIconBitmap(mContext, notification);
        assertNotNull(largeIconBitmap);
        assertEquals(largeIconBitmap.getWidth(), largeIconBitmap.getHeight());
        assertTrue(largeIconBitmap.getWidth() > 0 && largeIconBitmap.getWidth() <= 128);
    }

    @Test
    public void buildNotification_withImmutableSquareImage_keepsSourceAndCapsLargeIcon() {
        Bitmap mutable = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Bitmap image = mutable.copy(Bitmap.Config.ARGB_8888, false);
        mutable.recycle();

        Notification notification = mBuilder.buildMedicineReminderNotification(
                "Profile - Medicine", "Take 1 tablet", 102, image);

        assertFalse(image.isRecycled());
        assertNotNull(NotificationCompat.BigPictureStyle.getPictureIcon(notification.extras));

        Bitmap largeIconBitmap = extractLargeIconBitmap(mContext, notification);
        assertNotNull(largeIconBitmap);
        // createSquareLargeIcon delivers an exact 128x128 bitmap, but on Android
        // 16 (API 36) Notification.Builder.build() runs
        // Notification.reduceImageSizes(), which Icon.scaleDownIfNecessary's any
        // large-icon bitmap exceeding the framework notification_right_icon_size
        // (48dp, e.g. 126px at 420dpi) down to exactly that cap, while API 24
        // delivers the 128x128 bitmap untouched. That platform pass is square
        // preserving and downstream of this builder, so assert the builder's
        // contract (square, capped) instead of exact pixel dimensions
        assertEquals(largeIconBitmap.getWidth(), largeIconBitmap.getHeight());
        assertTrue(largeIconBitmap.getWidth() > 0 && largeIconBitmap.getWidth() <= 128);
    }

    @Test
    public void buildNotification_withNullImage_omitsLargeIconAndBigPictureStyle() {
        Notification notification = mBuilder.buildMedicineReminderNotification(
                "Profile - Medicine", "Take 1 tablet", 103, null);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            assertNull(notification.getLargeIcon());
        }
        assertNull(extractLargeIconBitmap(mContext, notification));
        assertNull(notification.extras.getString(Notification.EXTRA_TEMPLATE));
    }

    @Test
    public void buildNotification_hidesContentFromDeviceLockscreen() {
        Notification notification = mBuilder.buildMedicineReminderNotification(
                "Profile - Medicine", "Take 1 tablet", 104, null);

        assertEquals(NotificationCompat.VISIBILITY_SECRET, notification.visibility);
    }

    /**
     * Extracts the collapsed large icon bitmap across API 21-36: API 23+ stores
     * an {@link Icon} on {@link Notification#getLargeIcon()}, while API 21-22
     * stores a {@link Bitmap} under {@link Notification#EXTRA_LARGE_ICON}.
     */
    private Bitmap extractLargeIconBitmap(Context context, Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Icon largeIcon = notification.getLargeIcon();
            if (largeIcon == null) {
                return null;
            }
            Drawable drawable = largeIcon.loadDrawable(context);
            if (drawable instanceof BitmapDrawable) {
                return ((BitmapDrawable) drawable).getBitmap();
            }
            return null;
        }
        return BundleCompat.getParcelable(
                notification.extras, Notification.EXTRA_LARGE_ICON, Bitmap.class);
    }
}
