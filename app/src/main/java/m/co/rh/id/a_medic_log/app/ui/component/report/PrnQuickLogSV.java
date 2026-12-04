package m.co.rh.id.a_medic_log.app.ui.component.report;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.google.android.material.textview.MaterialTextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.constants.Routes;
import m.co.rh.id.a_medic_log.app.provider.StatefulViewProvider;
import m.co.rh.id.a_medic_log.app.provider.command.PrnProfileMedicines;
import m.co.rh.id.a_medic_log.app.provider.command.QueryPrnMedicinesCmd;
import m.co.rh.id.a_medic_log.app.provider.notifier.MedicineChangeNotifier;
import m.co.rh.id.a_medic_log.app.provider.notifier.MedicineIntakeChangeNotifier;
import m.co.rh.id.a_medic_log.app.provider.notifier.MedicineReminderChangeNotifier;
import m.co.rh.id.a_medic_log.app.provider.notifier.NoteChangeNotifier;
import m.co.rh.id.a_medic_log.app.provider.notifier.ProfileChangeNotifier;
import m.co.rh.id.a_medic_log.app.rx.RxDisposer;
import m.co.rh.id.a_medic_log.app.rx.RxUtils;
import m.co.rh.id.a_medic_log.app.ui.page.PrnQuickLogConfirmSVDialog;
import m.co.rh.id.a_medic_log.app.ui.page.PrnQuickLogPickerSVDialog;
import m.co.rh.id.a_medic_log.base.entity.Medicine;
import m.co.rh.id.a_medic_log.base.entity.Profile;
import m.co.rh.id.a_medic_log.base.provider.FileHelper;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.anavigator.component.RequireNavigator;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

/**
 * Home card that quick-logs PRN medicines: per profile, the medicines
 * without any enabled reminder (the implicitly-PRN medicines, the same
 * rule the PDF report uses to render "As needed (PRN)"). Tapping a medicine
 * opens the routed confirm dialog that logs an intake right away; the
 * trailing row opens a picker listing ALL medicines for anything that is
 * not part of the derived list. The whole card is GONE when the derived
 * list is empty.
 */
public class PrnQuickLogSV extends StatefulView<Activity> implements RequireNavigator, RequireComponent<Provider> {
    private static final String TAG = PrnQuickLogSV.class.getName();
    private static final int MAX_COLLAPSED_ROWS = 4;

    private boolean mExpanded;
    private ArrayList<PrnProfileMedicines> mPrnGroups;
    // component
    private transient INavigator mNavigator;
    private transient Provider mSvProvider;
    private transient ExecutorService mExecutorService;
    private transient RxDisposer mRxDisposer;
    private transient ILogger mLogger;
    private transient ProviderValue<QueryPrnMedicinesCmd> mQueryPrnMedicinesCmd;
    private transient MedicineIntakeChangeNotifier mMedicineIntakeChangeNotifier;
    private transient MedicineReminderChangeNotifier mMedicineReminderChangeNotifier;
    private transient MedicineChangeNotifier mMedicineChangeNotifier;
    private transient ProfileChangeNotifier mProfileChangeNotifier;
    private transient NoteChangeNotifier mNoteChangeNotifier;
    private transient FileHelper mFileHelper;
    // View related
    private transient ViewGroup mHomeContent;
    private transient View mCardView;
    private transient LinearLayout mContainerPrnRows;
    private transient MaterialTextView mTextPrnToggle;
    private transient LinearLayout mContainerPrnLogOther;
    private transient List<View> mRowViews;

    @Override
    public void provideNavigator(INavigator navigator) {
        mNavigator = navigator;
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(StatefulViewProvider.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mLogger = mSvProvider.get(ILogger.class);
        mQueryPrnMedicinesCmd = mSvProvider.lazyGet(QueryPrnMedicinesCmd.class);
        mMedicineIntakeChangeNotifier = mSvProvider.get(MedicineIntakeChangeNotifier.class);
        mMedicineReminderChangeNotifier = mSvProvider.get(MedicineReminderChangeNotifier.class);
        mMedicineChangeNotifier = mSvProvider.get(MedicineChangeNotifier.class);
        mProfileChangeNotifier = mSvProvider.get(ProfileChangeNotifier.class);
        mNoteChangeNotifier = mSvProvider.get(NoteChangeNotifier.class);
        mFileHelper = mSvProvider.get(FileHelper.class);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater()
                .inflate(R.layout.view_prn_quick_log, container, false);
        mHomeContent = container.findViewById(R.id.container_home_content);
        mCardView = rootLayout;
        mContainerPrnRows = rootLayout.findViewById(R.id.container_prn_rows);
        mTextPrnToggle = rootLayout.findViewById(R.id.text_prn_toggle);
        mContainerPrnLogOther = rootLayout.findViewById(R.id.container_prn_log_other);
        mRowViews = new ArrayList<>();
        mTextPrnToggle.setOnClickListener(view -> {
            if (mHomeContent != null) {
                TransitionManager.beginDelayedTransition(mHomeContent, new AutoTransition().setDuration(250));
            }
            mExpanded = !mExpanded;
            applyExpansionDelta();
        });
        // the "log other" row is always visible while the card is visible,
        // independent of the expansion state: inflate it once here, outside
        // the capped dynamic rows
        mContainerPrnLogOther.addView(createLogOtherRow());
        mRxDisposer
                .add("createView_onMedicineIntakeChanged",
                        mMedicineIntakeChangeNotifier.getAnyChanged()
                                .debounce(700, TimeUnit.MILLISECONDS)
                                .observeOn(Schedulers.from(mExecutorService))
                                .subscribe(medicineIntake -> load()));
        mRxDisposer
                .add("createView_onMedicineReminderChanged",
                        mMedicineReminderChangeNotifier.getAnyChanged()
                                .debounce(700, TimeUnit.MILLISECONDS)
                                .observeOn(Schedulers.from(mExecutorService))
                                .subscribe(medicineReminder -> load()));
        mRxDisposer
                .add("createView_onMedicineChanged",
                        mMedicineChangeNotifier.getAnyChanged()
                                .debounce(700, TimeUnit.MILLISECONDS)
                                .observeOn(Schedulers.from(mExecutorService))
                                .subscribe(medicineState -> load()));
        mRxDisposer
                .add("createView_onProfileChanged",
                        mProfileChangeNotifier.getAnyChanged()
                                .debounce(700, TimeUnit.MILLISECONDS)
                                .observeOn(Schedulers.from(mExecutorService))
                                .subscribe(profileState -> load()));
        // medicines created inside an unsaved note are persisted by the note
        // save itself (NoteRepository.insertNote inserts them via the DAO,
        // firing no medicine notifier), so the note streams must also drive
        // the reload — note deletion cascades its medicines the same way
        mRxDisposer
                .add("createView_onNoteChanged",
                        mNoteChangeNotifier.getAnyChanged()
                                .debounce(700, TimeUnit.MILLISECONDS)
                                .observeOn(Schedulers.from(mExecutorService))
                                .subscribe(noteState -> load()));
        if (mPrnGroups != null) {
            // a config-change rebuild re-runs only createView on the same
            // component instance (provideComponent does not re-run), and a
            // process-death restore hands the serialized mPrnGroups back
            // with the views always rebuilt fresh either way: render the
            // cached list right away so the rebuilt card does not sit empty
            // until the load() below re-verifies it with fresh data
            renderList(mPrnGroups);
        }
        load();
        return rootLayout;
    }

    private void load() {
        mRxDisposer
                .add("PrnQuickLogSV_load",
                        mQueryPrnMedicinesCmd.get().queryPrnMedicines()
                                .observeOn(AndroidSchedulers.mainThread())
                                .subscribe(this::renderList,
                                        throwable -> RxUtils.logError(mLogger, TAG, throwable)));
    }

    private void renderList(List<PrnProfileMedicines> groups) {
        if (mSvProvider == null || mCardView == null || mContainerPrnRows == null
                || mTextPrnToggle == null) {
            return;
        }
        // defensive copy so the snapshot's serialized field is always a plain serializable ArrayList
        mPrnGroups = groups == null ? new ArrayList<>() : new ArrayList<>(groups);
        if (mPrnGroups.isEmpty()) {
            mCardView.setVisibility(View.GONE);
            return;
        }
        mCardView.setVisibility(View.VISIBLE);
        mContainerPrnRows.removeAllViews();
        mRowViews.clear();
        int totalMedicines = countTotalMedicines(mPrnGroups);
        int maxRows = mExpanded ? totalMedicines : MAX_COLLAPSED_ROWS;
        int medicineIndex = 0;
        for (PrnProfileMedicines group : mPrnGroups) {
            if (medicineIndex >= maxRows) {
                break;
            }
            // headers do not count towards the cap: a group is only shown
            // when at least one of its medicine rows fits, so no empty
            // headers appear in the collapsed state
            View headerView = createHeaderRow(group.getProfile());
            mContainerPrnRows.addView(headerView);
            mRowViews.add(headerView);
            for (Medicine medicine : group.getMedicines()) {
                if (medicineIndex >= maxRows) {
                    break;
                }
                View rowView = createMedicineRow(group.getProfile(), medicine);
                mContainerPrnRows.addView(rowView);
                mRowViews.add(rowView);
                medicineIndex++;
            }
        }
        updateToggleFooter();
    }

    /**
     * Toggles the expanded/collapsed state by only adding or removing the
     * rows beyond {@link #MAX_COLLAPSED_ROWS}, leaving the existing rows
     * untouched (headers do not count towards the cap).
     */
    private void applyExpansionDelta() {
        if (mSvProvider == null || mContainerPrnRows == null || mTextPrnToggle == null) {
            return;
        }
        if (mPrnGroups == null || countTotalMedicines(mPrnGroups) <= MAX_COLLAPSED_ROWS) {
            updateToggleFooter();
            return;
        }
        if (mExpanded) {
            int medicineIndex = 0;
            for (PrnProfileMedicines group : mPrnGroups) {
                // the header is already attached when the group's first
                // medicine sits inside the collapsed cap
                boolean headerAttached = medicineIndex < MAX_COLLAPSED_ROWS;
                for (Medicine medicine : group.getMedicines()) {
                    if (medicineIndex >= MAX_COLLAPSED_ROWS) {
                        if (!headerAttached) {
                            View headerView = createHeaderRow(group.getProfile());
                            mContainerPrnRows.addView(headerView);
                            mRowViews.add(headerView);
                            headerAttached = true;
                        }
                        View rowView = createMedicineRow(group.getProfile(), medicine);
                        mContainerPrnRows.addView(rowView);
                        mRowViews.add(rowView);
                    }
                    medicineIndex++;
                }
            }
        } else {
            int keepViews = countViewsInsideCap();
            for (int i = mRowViews.size() - 1; i >= keepViews; i--) {
                mContainerPrnRows.removeView(mRowViews.get(i));
            }
            mRowViews.subList(keepViews, mRowViews.size()).clear();
        }
        updateToggleFooter();
    }

    /**
     * Number of attached views (headers + medicine rows) covering the first
     * {@link #MAX_COLLAPSED_ROWS} medicine rows: the collapsed cut stops
     * mid-group and never keeps a header without one of its medicines
     */
    private int countViewsInsideCap() {
        int keepViews = 0;
        int medicines = 0;
        for (PrnProfileMedicines group : mPrnGroups) {
            if (medicines >= MAX_COLLAPSED_ROWS) {
                break;
            }
            keepViews++; // the group's header
            for (Medicine medicine : group.getMedicines()) {
                keepViews++;
                medicines++;
                if (medicines >= MAX_COLLAPSED_ROWS) {
                    return keepViews;
                }
            }
        }
        return keepViews;
    }

    private static int countTotalMedicines(List<PrnProfileMedicines> groups) {
        int total = 0;
        if (groups != null) {
            for (PrnProfileMedicines group : groups) {
                total += group.getMedicines().size();
            }
        }
        return total;
    }

    private void updateToggleFooter() {
        if (mPrnGroups == null || mContainerPrnRows == null || mTextPrnToggle == null) {
            return;
        }
        int totalMedicines = countTotalMedicines(mPrnGroups);
        boolean toggleVisible = totalMedicines > MAX_COLLAPSED_ROWS;
        mTextPrnToggle.setVisibility(toggleVisible ? View.VISIBLE : View.GONE);
        if (toggleVisible) {
            if (mExpanded) {
                // reuses the Today card's string, the text is identical
                mTextPrnToggle.setText(R.string.today_show_less);
            } else {
                Context context = mContainerPrnRows.getContext();
                mTextPrnToggle.setText(context.getString(R.string.home_prn_more_medicines,
                        totalMedicines - MAX_COLLAPSED_ROWS));
            }
        }
    }

    private View createHeaderRow(Profile profile) {
        Context context = mContainerPrnRows.getContext();
        View rowView = LayoutInflater.from(context)
                .inflate(R.layout.item_prn_profile_header, mContainerPrnRows, false);
        MaterialTextView textName = rowView.findViewById(R.id.text_prn_profile_name);
        textName.setText(profile.name);
        return rowView;
    }

    private View createMedicineRow(Profile profile, Medicine medicine) {
        Context context = mContainerPrnRows.getContext();
        View rowView = LayoutInflater.from(context)
                .inflate(R.layout.item_prn_medicine, mContainerPrnRows, false);
        MaterialTextView textName = rowView.findViewById(R.id.text_prn_medicine_name);
        MaterialTextView textProfile = rowView.findViewById(R.id.text_prn_medicine_profile);
        ImageView medicineImage = rowView.findViewById(R.id.image_prn_medicine_image);
        textName.setText(medicine.name);
        textProfile.setText(profile.name);
        String imageFileName = medicine.imageFileName;
        if (imageFileName != null && !imageFileName.isEmpty()) {
            medicineImage.setImageURI(Uri.fromFile(
                    mFileHelper.getMedicineImageThumbnail(imageFileName)));
            medicineImage.setVisibility(View.VISIBLE);
        } else {
            // recycled rows must not show the previous image
            medicineImage.setImageDrawable(null);
            medicineImage.setVisibility(View.GONE);
        }
        rowView.setOnClickListener(view -> mNavigator.push(Routes.PRN_QUICK_LOG_CONFIRM_DIALOG,
                PrnQuickLogConfirmSVDialog.Args.with(medicine, profile.name)));
        return rowView;
    }

    private View createLogOtherRow() {
        Context context = mContainerPrnLogOther.getContext();
        View rowView = LayoutInflater.from(context)
                .inflate(R.layout.item_prn_log_other, mContainerPrnLogOther, false);
        rowView.setOnClickListener(view -> mNavigator.push(Routes.PRN_QUICK_LOG_PICKER_DIALOG,
                (navigator, navRoute, activity, currentView) -> {
                    PrnQuickLogPickerSVDialog.Result result =
                            PrnQuickLogPickerSVDialog.Result.of(navRoute);
                    if (result == null) {
                        return;
                    }
                    // the same confirm dialog a directly tapped quick-log
                    // row opens, the picker only chooses the medicine
                    mNavigator.push(Routes.PRN_QUICK_LOG_CONFIRM_DIALOG,
                            PrnQuickLogConfirmSVDialog.Args.with(
                                    result.getMedicine(), result.getProfileName()));
                }));
        return rowView;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        mCardView = null;
        mContainerPrnRows = null;
        mTextPrnToggle = null;
        mContainerPrnLogOther = null;
        if (mRowViews != null) {
            mRowViews.clear();
            mRowViews = null;
        }
        mHomeContent = null;
        mPrnGroups = null;
    }
}
