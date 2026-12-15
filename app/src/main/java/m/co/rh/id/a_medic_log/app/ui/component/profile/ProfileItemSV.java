package m.co.rh.id.a_medic_log.app.ui.component.profile;

import android.app.Activity;
import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.RadioButton;
import android.widget.TextView;

import java.io.Serializable;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.constants.Routes;
import m.co.rh.id.a_medic_log.app.provider.StatefulViewProvider;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteProfileCmd;
import m.co.rh.id.a_medic_log.app.rx.RxDisposer;
import m.co.rh.id.a_medic_log.app.rx.RxUtils;
import m.co.rh.id.a_medic_log.app.ui.page.NotesPage;
import m.co.rh.id.a_medic_log.app.ui.page.ProfileDetailPage;
import m.co.rh.id.a_medic_log.app.util.DeleteScopeSummaryBuilder;
import m.co.rh.id.a_medic_log.app.util.UiUtils;
import m.co.rh.id.a_medic_log.base.entity.Profile;
import m.co.rh.id.a_medic_log.base.repository.ProfileRepository;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;

public class ProfileItemSV extends StatefulView<Activity> implements RequireComponent<Provider>, View.OnClickListener {
    private static final String TAG = ProfileItemSV.class.getName();
    @NavInject
    private transient INavigator mNavigator;
    private transient Provider mSvProvider;
    private transient RxDisposer mRxDisposer;
    private transient ProfileRepository mProfileRepository;
    private transient ExecutorService mExecutorService;
    private Profile mProfile;
    private transient BehaviorSubject<Profile> mProfileSubject;

    private ListMode mListMode;
    private boolean mIsSelected;
    private transient CompoundButton mSelectedUiButton;
    private transient OnItemSelectListener mOnItemSelectListener;

    public ProfileItemSV() {
    }

    public ProfileItemSV(ListMode listMode) {
        mListMode = listMode;
    }

    @Override
    public void provideComponent(Provider provider) {
        if (mSvProvider != null) {
            mSvProvider.dispose();
        }
        mSvProvider = provider.get(StatefulViewProvider.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mProfileRepository = mSvProvider.get(ProfileRepository.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        initProfileSubject();
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        ViewGroup rootLayout = (ViewGroup) activity.getLayoutInflater().inflate(
                R.layout.item_profile, container, false);
        rootLayout.setOnClickListener(this);
        RadioButton radioSelect = rootLayout.findViewById(R.id.radio_select);
        CheckBox checkBoxSelect = rootLayout.findViewById(R.id.checkbox_select);
        Button buttonEdit = rootLayout.findViewById(R.id.button_edit);
        Button buttonDelete = rootLayout.findViewById(R.id.button_delete);
        buttonEdit.setOnClickListener(this);
        buttonDelete.setOnClickListener(this);
        if (mListMode != null) {
            buttonEdit.setVisibility(View.GONE);
            buttonDelete.setVisibility(View.GONE);
            if (mListMode.mSelectMode == ListMode.MULTI_SELECT_MODE) {
                checkBoxSelect.setVisibility(View.VISIBLE);
                checkBoxSelect.setChecked(mIsSelected);
                mSelectedUiButton = checkBoxSelect;
            } else if (mListMode.mSelectMode == ListMode.SELECT_MODE) {
                radioSelect.setVisibility(View.VISIBLE);
                radioSelect.setChecked(mIsSelected);
                mSelectedUiButton = radioSelect;
            }
        } else {
            buttonEdit.setVisibility(View.VISIBLE);
            buttonDelete.setVisibility(View.VISIBLE);
        }
        TextView textName = rootLayout.findViewById(R.id.text_name);
        TextView textAbout = rootLayout.findViewById(R.id.text_about);
        mRxDisposer.add("createView_onChangeProfile",
                mProfileSubject.observeOn(AndroidSchedulers.mainThread())
                        .subscribe(profile -> {
                            textName.setText(profile.name);
                            if (profile.about == null || profile.about.isEmpty()) {
                                textAbout.setVisibility(View.GONE);
                            } else {
                                textAbout.setVisibility(View.VISIBLE);
                                textAbout.setText(profile.about);
                            }
                        }));
        return rootLayout;
    }

    private void initProfileSubject() {
        if (mProfileSubject == null) {
            if (mProfile != null) {
                mProfileSubject = BehaviorSubject.createDefault(mProfile);
            } else {
                mProfileSubject = BehaviorSubject.create();
            }
        } else {
            mProfileSubject.onNext(mProfile);
        }
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        if (mProfileSubject != null) {
            mProfileSubject.onComplete();
            mProfileSubject = null;
        }
        mProfile = null;
        mSelectedUiButton = null;
        mOnItemSelectListener = null;
    }

    public void setProfile(Profile profile) {
        mProfile = profile;
        initProfileSubject();
    }

    public Profile getProfile() {
        return mProfile;
    }

    public void setOnSelectListener(OnItemSelectListener onItemSelectListener) {
        mOnItemSelectListener = onItemSelectListener;
    }

    public void select() {
        mIsSelected = true;
        if (mSelectedUiButton != null) {
            mSelectedUiButton.setChecked(true);
        }
    }

    public void unSelect() {
        mIsSelected = false;
        if (mSelectedUiButton != null) {
            mSelectedUiButton.setChecked(false);
        }
    }

    public boolean isMultiSelectMode() {
        return mListMode != null && mListMode.mSelectMode == ListMode.MULTI_SELECT_MODE;
    }


    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.root_layout) {
            if (mListMode != null) {
                if (mListMode.mSelectMode == ListMode.MULTI_SELECT_MODE) {
                    mIsSelected = !mIsSelected;
                } else {
                    mIsSelected = true;
                }
                if (mSelectedUiButton != null) {
                    mSelectedUiButton.setChecked(mIsSelected);
                }
                if (mOnItemSelectListener != null) {
                    mOnItemSelectListener.onItemSelect(mProfile, mIsSelected);
                }
            } else {
                mNavigator.push(Routes.NOTES_PAGE,
                        NotesPage.Args.withProfileId(mProfile.id));
            }
        } else if (id == R.id.button_edit) {
            mNavigator.push(Routes.PROFILE_DETAIL_PAGE, ProfileDetailPage.Args.forUpdate(mProfile.clone()),
                    (navigator, navRoute, activity, currentView) -> {
                        ProfileDetailPage.Result result = ProfileDetailPage.Result.of(navRoute.getRouteResult());
                        if (result != null) {
                            setProfile(result.getProfile());
                        }
                    });
        } else if (id == R.id.button_delete) {
            Context context = mSvProvider.getContext();
            String title = context.getString(R.string.title_confirm);
            mRxDisposer
                    .add("ProfileItemSV.onClick_getProfileCounts",
                            Single.fromCallable(() -> mProfileRepository.queryProfileCounts(mProfile.id))
                                    .subscribeOn(Schedulers.from(mExecutorService))
                                    .observeOn(AndroidSchedulers.mainThread())
                                    .subscribe((profileScope, throwable) -> {
                                        String content;
                                        if (throwable == null) {
                                            content = buildDeleteMessage(context, profileScope);
                                        } else {
                                            // scope count failed, still show the terse confirm dialog
                                            RxUtils.logError(mSvProvider.get(ILogger.class), TAG,
                                                    context.getString(R.string.error_deleting_profile), throwable);
                                            content = context.getString(R.string.confirm_delete_profile, mProfile.name);
                                        }
                                        UiUtils.showConfirmDialog(mNavigator, title, content,
                                                this::deleteProfile);
                                    }));
        }
    }

    /**
     * @return the delete confirmation message enriched with the cascade scope,
     * or the terse message when the profile owns no cascaded records
     */
    private String buildDeleteMessage(Context context, ProfileRepository.ProfileCounts profileCounts) {
        Resources resources = context.getResources();
        String notes = resources.getQuantityString(R.plurals.profile_count_notes,
                profileCounts.noteCount, profileCounts.noteCount);
        String medicines = resources.getQuantityString(R.plurals.profile_count_medicines,
                profileCounts.medicineCount, profileCounts.medicineCount);
        String reminders = resources.getQuantityString(R.plurals.profile_count_reminders,
                profileCounts.reminderCount, profileCounts.reminderCount);
        String attachments = resources.getQuantityString(R.plurals.profile_count_attachments,
                profileCounts.attachmentCount, profileCounts.attachmentCount);
        String intakes = resources.getQuantityString(R.plurals.profile_count_intakes,
                profileCounts.intakeCount, profileCounts.intakeCount);
        String scope = DeleteScopeSummaryBuilder.buildScopeSummary(
                new DeleteScopeSummaryBuilder.Category(profileCounts.noteCount, notes),
                new DeleteScopeSummaryBuilder.Category(profileCounts.medicineCount, medicines),
                new DeleteScopeSummaryBuilder.Category(profileCounts.reminderCount, reminders),
                new DeleteScopeSummaryBuilder.Category(profileCounts.attachmentCount, attachments),
                new DeleteScopeSummaryBuilder.Category(profileCounts.intakeCount, intakes));
        if (scope == null) {
            return context.getString(R.string.confirm_delete_profile, mProfile.name);
        }
        return context.getString(R.string.confirm_delete_profile_scope, mProfile.name, scope);
    }

    private void deleteProfile() {
        Context context = mSvProvider.getContext();
        String errorMessage = context.getString(R.string.error_deleting_profile);
        mRxDisposer
                .add("ProfileItemSV.deleteProfile_deleteProfileCmd",
                        mSvProvider.get(DeleteProfileCmd.class)
                                .execute(mProfile)
                                .observeOn(AndroidSchedulers.mainThread())
                                .subscribe((profile, throwable) -> {
                                    if (throwable != null) {
                                        RxUtils.logError(mSvProvider.get(ILogger.class), TAG, errorMessage, throwable);
                                    } else {
                                        mSvProvider.get(ILogger.class)
                                                .i(TAG, context.getString(R.string.success_deleting_profile, profile.name));
                                    }
                                }));
    }

    /**
     * Interface to handle if this profile is selected or not event
     */
    public interface OnItemSelectListener {
        void onItemSelect(Profile profile, boolean selected);
    }

    public static class ListMode implements Serializable {
        public static ListMode selectMode() {
            ListMode listMode = new ListMode();
            listMode.mSelectMode = SELECT_MODE;
            return listMode;
        }

        public static ListMode multiSelectMode() {
            ListMode listMode = new ListMode();
            listMode.mSelectMode = MULTI_SELECT_MODE;
            return listMode;
        }

        /**
         * Selection with radio button or only one selection
         */
        private static final byte SELECT_MODE = 0;

        /**
         * Selection with checkbox or multiple selection
         */
        private static final byte MULTI_SELECT_MODE = 1;

        private byte mSelectMode;

        private ListMode() {
        }

        public int getSelectMode() {
            return mSelectMode;
        }
    }
}
