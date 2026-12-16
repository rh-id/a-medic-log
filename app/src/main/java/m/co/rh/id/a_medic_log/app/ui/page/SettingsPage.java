package m.co.rh.id.a_medic_log.app.ui.page;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.util.ArrayList;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.ui.component.AppBarSV;
import m.co.rh.id.a_medic_log.app.ui.component.settings.LicensesMenuSV;
import m.co.rh.id.a_medic_log.app.ui.component.settings.LogMenuSV;
import m.co.rh.id.a_medic_log.app.ui.component.settings.LookupMenuSV;
import m.co.rh.id.a_medic_log.app.ui.component.settings.NotificationMenuSV;
import m.co.rh.id.a_medic_log.app.ui.component.settings.SecurityMenuSV;
import m.co.rh.id.a_medic_log.app.ui.component.settings.ThemeMenuSV;
import m.co.rh.id.a_medic_log.app.ui.component.settings.VersionMenuSV;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavOnActivityResult;
import m.co.rh.id.anavigator.component.NavOnRequestPermissionResult;

@SuppressWarnings({"rawtypes", "unchecked"})
public class SettingsPage extends StatefulView<Activity> implements
        NavOnActivityResult<Activity>, NavOnRequestPermissionResult<Activity> {

    @NavInject
    private AppBarSV mAppBarSV;
    @NavInject
    private ArrayList<StatefulView> mStatefulViews;

    public SettingsPage() {
        mAppBarSV = new AppBarSV();
        mStatefulViews = new ArrayList<>();
        ThemeMenuSV themeMenuSV = new ThemeMenuSV();
        mStatefulViews.add(themeMenuSV);
        SecurityMenuSV securityMenuSV = new SecurityMenuSV();
        mStatefulViews.add(securityMenuSV);
        NotificationMenuSV notificationMenuSV = new NotificationMenuSV();
        mStatefulViews.add(notificationMenuSV);
        LookupMenuSV lookupMenuSV = new LookupMenuSV();
        mStatefulViews.add(lookupMenuSV);
        LogMenuSV logMenuSV = new LogMenuSV();
        mStatefulViews.add(logMenuSV);
        LicensesMenuSV licensesMenuSV = new LicensesMenuSV();
        mStatefulViews.add(licensesMenuSV);
        VersionMenuSV versionMenuSV = new VersionMenuSV();
        mStatefulViews.add(versionMenuSV);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View view = activity.getLayoutInflater().inflate(R.layout.page_settings, container, false);
        mAppBarSV.setTitle(activity.getString(R.string.title_settings));
        ViewGroup containerAppBar = view.findViewById(R.id.container_app_bar);
        containerAppBar.addView(mAppBarSV.buildView(activity, container));
        ViewGroup content = view.findViewById(R.id.content);
        for (StatefulView statefulView : mStatefulViews) {
            LinearLayout.LayoutParams lparams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            content.addView(statefulView.buildView(activity, content), lparams);
        }
        return view;
    }

    /**
     * The navigator routes activity results to the StatefulView on top of the
     * route stack (this page), forward them to the child menu StatefulViews
     * that launched an external flow (e.g. SecurityMenuSV opening the system
     * security settings)
     */
    @Override
    public void onActivityResult(View currentView, Activity activity, INavigator navigator,
                                 int requestCode, int resultCode, Intent data) {
        if (mStatefulViews != null) {
            for (StatefulView statefulView : mStatefulViews) {
                if (statefulView instanceof NavOnActivityResult) {
                    ((NavOnActivityResult) statefulView)
                            .onActivityResult(currentView, activity, navigator,
                                    requestCode, resultCode, data);
                }
            }
        }
    }

    /**
     * The navigator routes permission results to the StatefulView on top of
     * the route stack (this page), forward them to the child menu
     * StatefulViews that launched a runtime permission request (e.g.
     * NotificationMenuSV asking for POST_NOTIFICATIONS in place)
     */
    @Override
    public void onRequestPermissionsResult(View currentView, Activity activity,
                                           INavigator navigator, int requestCode,
                                           String[] permissions, int[] grantResults) {
        if (mStatefulViews != null) {
            for (StatefulView statefulView : mStatefulViews) {
                if (statefulView instanceof NavOnRequestPermissionResult) {
                    ((NavOnRequestPermissionResult) statefulView)
                            .onRequestPermissionsResult(currentView, activity, navigator,
                                    requestCode, permissions, grantResults);
                }
            }
        }
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        mAppBarSV.dispose(activity);
        mAppBarSV = null;
        if (mStatefulViews != null && !mStatefulViews.isEmpty()) {
            for (StatefulView statefulView : mStatefulViews) {
                statefulView.dispose(activity);
            }
            mStatefulViews.clear();
            mStatefulViews = null;
        }
    }
}
