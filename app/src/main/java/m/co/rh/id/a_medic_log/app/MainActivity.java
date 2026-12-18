package m.co.rh.id.a_medic_log.app;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.WindowManager;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.color.DynamicColors;

import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.provider.RxProviderModule;
import m.co.rh.id.a_medic_log.app.provider.component.AppLockAuthHandler;
import m.co.rh.id.a_medic_log.app.provider.component.AppLockManager;
import m.co.rh.id.a_medic_log.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_medic_log.app.provider.component.AppSharedPreferences;
import m.co.rh.id.a_medic_log.app.provider.component.NotificationPermissionController;
import m.co.rh.id.a_medic_log.app.provider.component.NotificationPermissionGate;
import m.co.rh.id.a_medic_log.app.rx.RxDisposer;
import m.co.rh.id.a_medic_log.app.ui.component.LockDialog;
import m.co.rh.id.a_medic_log.base.BaseApplication;
import m.co.rh.id.aprovider.Provider;

public class MainActivity extends AppCompatActivity {

    private BehaviorSubject<Boolean> mRebuildUi;
    private Provider mActivityProvider;
    private AppNotificationHandler mAppNotificationHandler;
    private AppLockManager mAppLockManager;
    private AppLockAuthHandler mAuthHandler;
    private NotificationPermissionGate mNotificationPermissionGate;
    /**
     * Controller of the Android 13+ notification permission launch flow (the
     * in-app rationale dialog). Plain-new'd per activity: it holds
     * per-activity state (activity reference, resumed flag, session flag,
     * pending listener), so its lifetime is this activity's — everything it
     * resolves from the provider is application-scoped, and onHostDestroy
     * releases everything activity-bound before this activity dies.
     */
    private NotificationPermissionController mNotificationPermissionController;
    private LockDialog mLockDialog;
    private OnBackPressedCallback mLockBackCallback;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        mActivityProvider = Provider.createNestedProvider("ActivityProvider",
                BaseApplication.of(this).getProvider(), getApplicationContext()
                , new RxProviderModule());
        mAppNotificationHandler = mActivityProvider.get(AppNotificationHandler.class);
        mAppLockManager = mActivityProvider.get(AppLockManager.class);
        mAuthHandler = mActivityProvider.get(AppLockAuthHandler.class);
        mNotificationPermissionGate = mActivityProvider.get(NotificationPermissionGate.class);
        // plain new on purpose (see field Javadoc): per-activity state must
        // not live in a provider registry. The controller resolves every
        // long-term dependency lazily from this activity-scoped provider
        // itself (mirroring the gate's own constructor pattern).
        mNotificationPermissionController = new NotificationPermissionController(mActivityProvider);
        // apply Material You dynamic colors before super.onCreate installs
        // the theme; gated on both the user setting and device support
        if (mActivityProvider.get(AppSharedPreferences.class).isDynamicColorsEnabled()
                && DynamicColors.isDynamicColorAvailable()) {
            getTheme().applyStyle(R.style.Theme_Amediclog_Overlay_DynamicColors, true);
        }
        mRebuildUi = BehaviorSubject.create();
        // rebuild UI is expensive and error prone, avoid spam rebuild (especially due to day and night mode)
        mActivityProvider.get(RxDisposer.class)
                .add("rebuildUI", mRebuildUi.debounce(100, TimeUnit.MILLISECONDS)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(aBoolean -> {
                            if (aBoolean) {
                                // re-evaluate the gate at each rebuild event, the setting can change
                                // while the activity is alive
                                boolean dynamicColorsActive = mActivityProvider.get(AppSharedPreferences.class)
                                        .isDynamicColorsEnabled()
                                        && DynamicColors.isDynamicColorAvailable();
                                if (dynamicColorsActive) {
                                    // the activity handles uiMode config changes without recreation,
                                    // so re-apply the overlay to re-resolve its DayNight variant
                                    // (light/dark) for the new configuration before views rebuild
                                    getTheme().applyStyle(R.style.Theme_Amediclog_Overlay_DynamicColors, true);
                                    // the window background drawable was instantiated under the previous
                                    // configuration and is never re-created by applyStyle, so re-resolve
                                    // it explicitly
                                    TypedValue windowBackground = new TypedValue();
                                    getTheme().resolveAttribute(android.R.attr.windowBackground, windowBackground, true);
                                    if (windowBackground.type >= TypedValue.TYPE_FIRST_COLOR_INT
                                            && windowBackground.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                                        getWindow().setBackgroundDrawable(new ColorDrawable(windowBackground.data));
                                    } else if (windowBackground.resourceId != 0) {
                                        getWindow().setBackgroundDrawableResource(windowBackground.resourceId);
                                    }
                                } else {
                                    // Switching to night mode didn't update window background for some reason?
                                    // seemed to occur on android 8 and below
                                    getWindow().setBackgroundDrawableResource(R.color.daynight_white_black);
                                    getWindow().setStatusBarColor(ContextCompat.getColor(this, R.color.daynight_status_bar_color));
                                }
                                BaseApplication.of(this).getNavigator(this).reBuildAllRoute();
                                // reBuildAllRoute re-installs the activity content view while the
                                // activity is running; the new hierarchy misses the initial inset
                                // dispatch, so request one explicitly or content lays out under the
                                // transparent status bar on Android 15+ (enforced edge-to-edge)
                                getWindow().getDecorView().requestApplyInsets();
                                // the navigator re-created every route (incl. dialog routes) whose
                                // windows land above the lock window, re-stack the lock by showing
                                // it last again or app content would sit interactive above the lock
                                if (isLockRequired() && !mAuthHandler.isPresenting()) {
                                    mActivityProvider.get(Handler.class).post(this::showLockDialog);
                                }
                            }
                        })
                );
        getOnBackPressedDispatcher().addCallback(this,
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        BaseApplication.of(MainActivity.this)
                                .getNavigator(MainActivity.this).onBackPressed();
                    }
                });
        // registered after the navigator callback above, the LIFO dispatch order
        // lets this empty callback intercept (block) back presses while locked
        OnBackPressedCallback lockBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                // intentionally empty, back is blocked while the app is locked
            }
        };
        getOnBackPressedDispatcher().addCallback(this, lockBackCallback);
        mLockBackCallback = lockBackCallback;
        if (isLockRequired()) {
            // defer notification processing until the app is unlocked
            mAppLockManager.stashIntent(getIntent());
        } else {
            mAppNotificationHandler.processNotification(getIntent());
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // let the system show the app icon in recents instead of a content snapshot
            setRecentsScreenshotEnabled(false);
        }
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onPause() {
        // blank the app-switcher/recents snapshot so health data is not visible
        mNotificationPermissionController.onHostPause();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // locked resume still means lifecycle-resumed: the controller's
        // resumed flag is marked factually on EVERY resume; only the ask is
        // gated to the unlocked branch below per the lock-safety design —
        // exactly the pre-extraction flag semantics
        mNotificationPermissionController.markResumed();
        boolean appLockEnabled = mActivityProvider.get(AppSharedPreferences.class).isAppLockEnabled();
        if (!appLockEnabled) {
            // the feature is disabled, treat the manager as unlocked so stale
            // locked state can never linger
            mAppLockManager.unlock();
        }
        boolean lockRequired = isLockRequired();
        mLockBackCallback.setEnabled(lockRequired);
        if (lockRequired) {
            // fresh instances born while locked (notification tap, new
            // process) have not paused yet, so onPause's addFlags missed
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            // keep the recents snapshot blanked while locked, the authenticated
            // callback clears the flag once the app is unlocked
            if (!mAuthHandler.isPresenting()) {
                // post to the main handler so the lock dialog is shown after (and its
                // window stacks above) any dialog route the navigator re-shows in its
                // own onActivityResumed
                mActivityProvider.get(Handler.class).post(this::showLockDialog);
            }
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            // the Android 13+ notification permission ask (the in-app
            // rationale dialog) is only ever started when the lock is
            // settled: that dialog and the system permission dialog behind
            // it are their own windows and must never stack with (or race
            // behind) the LockDialog. The controller re-checks the lock at
            // deferred-run time as well.
            mNotificationPermissionController.onHostResume(this);
        }
    }

    private boolean isLockRequired() {
        return mActivityProvider.get(AppSharedPreferences.class).isAppLockEnabled()
                && mAppLockManager.isLocked();
    }

    /**
     * Unlock side effects of a successful authentication, invoked by the lock
     * dialog BEFORE it dismisses the lock window.
     */
    private void onUnlocked() {
        mAppLockManager.unlock();
        // process all notification taps that arrived while the app was locked
        Intent stashedIntent;
        while ((stashedIntent = mAppLockManager.consumeStashedIntent()) != null) {
            mAppNotificationHandler.processNotification(stashedIntent);
        }
        // the lock is going away, show the real content again
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        mLockBackCallback.setEnabled(false);
    }

    private void showLockDialog() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (mLockDialog == null) {
            // the dialog owns the presentation kick-off and the auth callbacks,
            // the activity only owns the unlock side effects above
            mLockDialog = new LockDialog(this, mAuthHandler, this::onUnlocked);
        }
        mLockDialog.show();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (isLockRequired()) {
            // defer notification processing until the app is unlocked
            mAppLockManager.stashIntent(intent);
        } else {
            mAppNotificationHandler.processNotification(intent);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // Q-only keyguard credential fallback result, consumed before the
        // navigator forward; the navigator ignores unknown request codes, so
        // the forward below stays intact
        if (requestCode == AppLockAuthHandler.REQUEST_CONFIRM_CREDENTIAL) {
            mAuthHandler.onCredentialResult(resultCode);
        }
        // this is required to let navigator handle onActivityResult
        BaseApplication.of(this).getNavigator(this).onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        // POST_NOTIFICATIONS result, consumed before the navigator forward;
        // persist-on-fire in the gate already set the "asked" flag when the
        // dialog fired, this persist is an idempotent backup, and the
        // navigator ignores unknown request codes, so the forward below
        // stays intact
        if (requestCode == NotificationPermissionGate.REQUEST_POST_NOTIFICATIONS) {
            mNotificationPermissionGate.onRequestPermissionsResult();
        }
        // this is required to let navigator handle onRequestPermissionsResult
        BaseApplication.of(this).getNavigator(this)
                .onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // using AppCompatDelegate.setDefaultNightMode trigger this method
        // but not triggering Application.onConfigurationChanged
        mRebuildUi.onNext(true);
    }

    @Override
    protected void onDestroy() {
        // dismiss before super.onDestroy tears the activity window down to avoid
        // leaking the lock dialog window
        if (mLockDialog != null) {
            mLockDialog.dismiss();
            mLockDialog = null;
        }
        // the navigator outlives the activity, a pending ask listener must
        // not keep this activity reachable; the controller also drops the
        // activity reference so a late deferred runnable finds nothing
        mNotificationPermissionController.onHostDestroy();
        super.onDestroy();
        mActivityProvider.dispose();
        mActivityProvider = null;
        mRebuildUi.onComplete();
        mRebuildUi = null;
    }
}