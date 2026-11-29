package m.co.rh.id.a_medic_log.app.ui.page;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.provider.StatefulViewProvider;
import m.co.rh.id.a_medic_log.app.provider.command.PrnProfileMedicines;
import m.co.rh.id.a_medic_log.app.provider.command.QueryPrnMedicinesCmd;
import m.co.rh.id.a_medic_log.app.rx.RxDisposer;
import m.co.rh.id.a_medic_log.app.rx.RxUtils;
import m.co.rh.id.a_medic_log.base.entity.Medicine;
import m.co.rh.id.a_medic_log.base.entity.Profile;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulViewDialog;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

/**
 * Routed picker of the home PRN quick-log's "log other medicine" row:
 * lists ALL medicines grouped by profile (not only the derived PRN ones).
 * Pops with a {@link Result} carrying the picked medicine and its profile
 * name; the caller then opens the same confirm dialog a directly tapped
 * quick-log row opens. Pops without a result on cancel.
 */
public class PrnQuickLogPickerSVDialog extends StatefulViewDialog<Activity>
        implements RequireComponent<Provider>, View.OnClickListener {

    private static final String TAG = PrnQuickLogPickerSVDialog.class.getName();

    private ArrayList<PrnProfileMedicines> mPrnGroups;

    private transient Provider mSvProvider;
    private transient RxDisposer mRxDisposer;
    private transient ILogger mLogger;
    private transient ProviderValue<QueryPrnMedicinesCmd> mQueryPrnMedicinesCmd;
    // View related
    private transient LinearLayout mContainerPickerRows;

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(StatefulViewProvider.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mLogger = mSvProvider.get(ILogger.class);
        mQueryPrnMedicinesCmd = mSvProvider.lazyGet(QueryPrnMedicinesCmd.class);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater()
                .inflate(R.layout.dialog_prn_quick_log_picker, container, false);
        mContainerPickerRows = rootLayout.findViewById(R.id.container_picker_rows);
        MaterialButton cancelButton = rootLayout.findViewById(R.id.button_cancel);
        cancelButton.setOnClickListener(this);
        if (mPrnGroups != null) {
            // render the cached list right away on a config-change rebuild,
            // the load() below re-verifies it with fresh data
            renderList(mPrnGroups);
        }
        mRxDisposer
                .add("PrnQuickLogPickerSVDialog_load",
                        mQueryPrnMedicinesCmd.get().queryAllMedicines()
                                .observeOn(AndroidSchedulers.mainThread())
                                .subscribe(this::renderList,
                                        throwable -> RxUtils.logError(mLogger, TAG, throwable)));
        return rootLayout;
    }

    @Override
    protected Dialog createDialog(Activity activity) {
        Dialog dialog = super.createDialog(activity);
        Window window = dialog.getWindow();
        if (window != null) {
            // a plain Dialog window wraps its content, the stacked picker
            // rows alone leave it too narrow: widen to a consistent 90% of
            // the screen width, capped at 560dp on large screens (height
            // stays wrap_content, the ScrollView already handles overflow)
            DisplayMetrics metrics = new DisplayMetrics();
            activity.getWindowManager().getDefaultDisplay().getMetrics(metrics);
            int maxWidthPx = (int) TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 560,
                    activity.getResources().getDisplayMetrics());
            int widthPx = Math.min((int) (metrics.widthPixels * 0.90), maxWidthPx);
            window.setLayout(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }

    private void renderList(List<PrnProfileMedicines> groups) {
        if (mSvProvider == null || mContainerPickerRows == null) {
            return;
        }
        // defensive copy so the snapshot's serialized field is always a plain serializable ArrayList
        mPrnGroups = groups == null ? new ArrayList<>() : new ArrayList<>(groups);
        mContainerPickerRows.removeAllViews();
        for (PrnProfileMedicines group : mPrnGroups) {
            mContainerPickerRows.addView(createHeaderRow(group.getProfile()));
            for (Medicine medicine : group.getMedicines()) {
                mContainerPickerRows.addView(createMedicineRow(group.getProfile(), medicine));
            }
        }
    }

    private View createHeaderRow(Profile profile) {
        Context context = mContainerPickerRows.getContext();
        View rowView = LayoutInflater.from(context)
                .inflate(R.layout.item_prn_profile_header, mContainerPickerRows, false);
        MaterialTextView textName = rowView.findViewById(R.id.text_prn_profile_name);
        textName.setText(profile.name);
        return rowView;
    }

    private View createMedicineRow(Profile profile, Medicine medicine) {
        Context context = mContainerPickerRows.getContext();
        // the picker variant wraps long user-entered names in full instead
        // of ellipsizing, the home card keeps its compact single-line row
        View rowView = LayoutInflater.from(context)
                .inflate(R.layout.item_prn_picker_medicine, mContainerPickerRows, false);
        MaterialTextView textName = rowView.findViewById(R.id.text_prn_medicine_name);
        MaterialTextView textProfile = rowView.findViewById(R.id.text_prn_medicine_profile);
        textName.setText(medicine.name);
        textProfile.setText(profile.name);
        rowView.setOnClickListener(view -> getNavigator()
                .pop(Result.with(medicine, profile.name)));
        return rowView;
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_cancel) {
            getNavigator().pop();
        }
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        mContainerPickerRows = null;
        mPrnGroups = null;
    }

    public static class Result implements Serializable {
        public static Result of(NavRoute navRoute) {
            if (navRoute != null) {
                Serializable serializable = navRoute.getRouteResult();
                if (serializable instanceof Result) {
                    return (Result) serializable;
                }
            }
            return null;
        }

        static Result with(Medicine medicine, String profileName) {
            Result result = new Result();
            result.medicine = medicine;
            result.profileName = profileName;
            return result;
        }

        private Medicine medicine;
        private String profileName;

        public Medicine getMedicine() {
            return medicine;
        }

        public String getProfileName() {
            return profileName;
        }
    }
}
