package m.co.rh.id.a_medic_log.app.ui.page;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;

import java.io.Serializable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textview.MaterialTextView;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.provider.StatefulViewProvider;
import m.co.rh.id.a_medic_log.app.provider.command.NewMedicineIntakeCmd;
import m.co.rh.id.a_medic_log.app.rx.RxDisposer;
import m.co.rh.id.a_medic_log.app.rx.RxUtils;
import m.co.rh.id.a_medic_log.app.util.SimpleTextWatcher;
import m.co.rh.id.a_medic_log.base.entity.Medicine;
import m.co.rh.id.a_medic_log.base.entity.MedicineIntake;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulViewDialog;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.anavigator.component.RequireNavRoute;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

/**
 * Routed confirm dialog of the home PRN quick-log: shows the medicine and
 * the profile it logs for and an editable description prefilled from the
 * medicine's description (trimmed, falling back to the medicine name), so
 * the dialog shows exactly what will be saved. Confirm (Log) constructs the
 * {@link MedicineIntake} INSIDE the handler — takenDateTime is therefore
 * stamped at confirm-tap time, not at dialog-open time, and valid() is
 * bypassed exactly like the notification path
 * {@link m.co.rh.id.a_medic_log.app.provider.component.AppNotificationHandler#takeMedicine}.
 * That construction is also the double-tap guard: without the dialog
 * nothing is ever logged.
 */
public class PrnQuickLogConfirmSVDialog extends StatefulViewDialog<Activity>
        implements RequireNavRoute, RequireComponent<Provider>, View.OnClickListener {

    private static final String TAG = PrnQuickLogConfirmSVDialog.class.getName();

    private transient NavRoute mNavRoute;
    private String mDescription;

    private transient Provider mSvProvider;
    private transient ILogger mLogger;
    private transient RxDisposer mRxDisposer;
    private transient ProviderValue<NewMedicineIntakeCmd> mNewMedicineIntakeCmd;
    private transient TextWatcher mDescriptionTextWatcher;
    // View related
    private transient MaterialButton mLogButton;

    @Override
    public void provideNavRoute(NavRoute navRoute) {
        mNavRoute = navRoute;
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(StatefulViewProvider.class);
        mLogger = mSvProvider.get(ILogger.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mNewMedicineIntakeCmd = mSvProvider.lazyGet(NewMedicineIntakeCmd.class);
        if (mDescriptionTextWatcher == null) {
            mDescriptionTextWatcher = new SimpleTextWatcher() {
                @Override
                public void afterTextChanged(Editable editable) {
                    mDescription = editable.toString();
                }
            };
        }
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater()
                .inflate(R.layout.dialog_prn_quick_log_confirm, container, false);
        Args args = Args.of(mNavRoute);
        Medicine medicine = args == null ? null : args.medicine;
        String profileName = args == null ? null : args.profileName;
        MaterialTextView textTitle = rootLayout.findViewById(R.id.text_title);
        textTitle.setText(activity.getString(R.string.home_prn_confirm_title,
                medicine == null ? "" : medicine.name));
        MaterialTextView textProfile = rootLayout.findViewById(R.id.text_profile);
        textProfile.setText(activity.getString(R.string.home_prn_confirm_profile_format,
                profileName));
        TextInputEditText inputDescription =
                rootLayout.findViewById(R.id.input_text_description);
        if (mDescription == null) {
            // first open: prefill from the medicine's description (trimmed),
            // falling back to the medicine name
            String prefill = medicine == null ? null : medicine.description;
            if (prefill == null || prefill.trim().isEmpty()) {
                prefill = medicine == null ? "" : medicine.name;
            } else {
                prefill = prefill.trim();
            }
            inputDescription.setText(prefill);
            mDescription = prefill;
        } else {
            // process-death restore: the typed text survived in
            // mDescription, put it back into the rebuilt input untouched
            inputDescription.setText(mDescription);
        }
        inputDescription.addTextChangedListener(mDescriptionTextWatcher);
        mLogButton = rootLayout.findViewById(R.id.button_log);
        mLogButton.setOnClickListener(this);
        MaterialButton cancelButton = rootLayout.findViewById(R.id.button_cancel);
        cancelButton.setOnClickListener(this);
        return rootLayout;
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_log) {
            logMedicineIntake();
        } else if (id == R.id.button_cancel) {
            getNavigator().pop();
        }
    }

    private void logMedicineIntake() {
        Args args = Args.of(mNavRoute);
        Medicine medicine = args == null ? null : args.medicine;
        if (medicine == null || medicine.id == null) {
            return;
        }
        // disable before enqueuing so a rapid second tap cannot enqueue a
        // duplicate insert; re-enabled on the error path so the user can retry
        mLogButton.setEnabled(false);
        // an emptied input still saves a description, mirroring the prefill
        // fallback in createView
        String description = mDescription == null ? null : mDescription.trim();
        if (description == null || description.isEmpty()) {
            description = medicine.name;
        }
        // constructed HERE so takenDateTime is stamped at confirm-tap time
        // (the entity constructor), matching the notification path;
        // NewMedicineIntakeCmd.valid() is intentionally not called
        MedicineIntake medicineIntake = new MedicineIntake();
        medicineIntake.medicineId = medicine.id;
        medicineIntake.description = description;
        Context context = mSvProvider.getContext();
        String successMessage = context.getString(R.string.success_adding_medicine_intake);
        // same shape as RxUtils.executeAndLog, with the Log button
        // re-enabled on the error path so the user can retry
        mRxDisposer.add("PrnQuickLogConfirmSVDialog_logMedicineIntake",
                mNewMedicineIntakeCmd.get().execute(medicineIntake)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe((medicineIntake1, throwable) -> {
                            if (throwable != null) {
                                mLogButton.setEnabled(true);
                                RxUtils.logError(mLogger, TAG, throwable);
                                return;
                            }
                            mLogger.i(TAG, successMessage);
                            getNavigator().pop();
                        }));
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        mDescriptionTextWatcher = null;
        mLogButton = null;
    }

    public static class Args implements Serializable {
        public static Args with(Medicine medicine, String profileName) {
            Args args = new Args();
            args.medicine = medicine;
            args.profileName = profileName;
            return args;
        }

        static Args of(NavRoute navRoute) {
            if (navRoute != null) {
                return of(navRoute.getRouteArgs());
            }
            return null;
        }

        static Args of(Serializable serializable) {
            if (serializable instanceof Args) {
                return (Args) serializable;
            }
            return null;
        }

        private Medicine medicine;
        private String profileName;
    }
}
