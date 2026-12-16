package m.co.rh.id.a_medic_log.app.ui.page;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;

import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Function;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.constants.Routes;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteMedicineReminderCmd;
import m.co.rh.id.a_medic_log.app.provider.command.LookupDrugCodeCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewMedicineCmd;
import m.co.rh.id.a_medic_log.app.provider.command.QueryMedicineCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateMedicineCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateMedicineReminderCmd;
import m.co.rh.id.a_medic_log.app.provider.component.AppSharedPreferences;
import m.co.rh.id.a_medic_log.app.provider.component.DrugLookupService;
import m.co.rh.id.a_medic_log.app.provider.component.NotificationPermissionGate;
import m.co.rh.id.a_medic_log.app.provider.notifier.MedicineReminderChangeNotifier;
import m.co.rh.id.a_medic_log.app.ui.component.AppBarSV;
import m.co.rh.id.a_medic_log.app.ui.component.adapter.SuggestionAdapter;
import m.co.rh.id.a_medic_log.app.ui.component.medicine.reminder.MedicineReminderItemSV;
import m.co.rh.id.a_medic_log.app.ui.component.medicine.reminder.MedicineReminderRecyclerViewAdapter;
import m.co.rh.id.a_medic_log.app.rx.RxUtils;
import m.co.rh.id.a_medic_log.app.ui.page.common.CreateFileSVDialog;
import m.co.rh.id.a_medic_log.app.ui.page.common.ImageViewPage;
import m.co.rh.id.a_medic_log.app.util.SimpleTextWatcher;
import m.co.rh.id.a_medic_log.app.util.UiUtils;
import m.co.rh.id.a_medic_log.base.entity.MedicineReminder;
import m.co.rh.id.a_medic_log.base.provider.FileHelper;
import m.co.rh.id.a_medic_log.base.model.MedicineState;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.extension.dialog.ui.NavExtDialogConfig;
import m.co.rh.id.aprovider.Provider;

public class MedicineDetailPage extends BaseDetailPage implements Toolbar.OnMenuItemClickListener, MedicineReminderItemSV.OnEditClick, MedicineReminderItemSV.OnEnableSwitchClick, MedicineReminderItemSV.OnDeleteClick, View.OnClickListener {
    private static final String TAG = MedicineDetailPage.class.getName();
    private transient ExecutorService mExecutorService;
    private transient FileHelper mFileHelper;
    private transient MedicineReminderChangeNotifier mMedicineReminderChangeNotifier;
    private transient NewMedicineCmd mNewMedicineCmd;
    private transient QueryMedicineCmd mQueryMedicineCmd;
    private transient UpdateMedicineReminderCmd mUpdateMedicineReminderCmd;
    private transient DeleteMedicineReminderCmd mDeleteMedicineReminderCmd;
    private transient NotificationPermissionGate mNotificationPermissionGate;
    private transient LookupDrugCodeCmd mLookupDrugCodeCmd;
    private transient NavExtDialogConfig mNavExtDialogConfig;
    private transient String mProgressRoute;
    private transient AppSharedPreferences mAppSharedPreferences;
    private transient MedicineReminderRecyclerViewAdapter mMedicineReminderRecyclerViewAdapter;
    private transient Function<String, Single<LinkedHashSet<String>>> mSuggestionQuery;
    private transient ImageView mImageViewMedicineImage;
    private transient Button mButtonAddMedicineImage;
    private transient Button mButtonRemoveMedicineImage;
    private transient Button mButtonScanCode;
    private transient ArrayList<String> mSupersededImageFileNames;

    @NavInject
    private AppBarSV mAppBarSv;

    private MedicineState mMedicineState;

    private transient TextWatcher mNameTextWatcher;
    private transient TextWatcher mDescriptionTextWatcher;

    public MedicineDetailPage() {
        mAppBarSv = new AppBarSV(R.menu.page_medicine_detail);
    }

    @Override
    protected void onProvideComponent(Provider provider) {
        boolean isUpdate = isUpdate();
        mExecutorService = provider.get(ExecutorService.class);
        mFileHelper = mSvProvider.get(FileHelper.class);
        mMedicineReminderChangeNotifier = mSvProvider.get(MedicineReminderChangeNotifier.class);
        if (isUpdate) {
            mNewMedicineCmd = mSvProvider.get(UpdateMedicineCmd.class);
        } else {
            mNewMedicineCmd = mSvProvider.get(NewMedicineCmd.class);
        }
        mQueryMedicineCmd = mSvProvider.get(QueryMedicineCmd.class);
        mUpdateMedicineReminderCmd = mSvProvider.get(UpdateMedicineReminderCmd.class);
        mDeleteMedicineReminderCmd = mSvProvider.get(DeleteMedicineReminderCmd.class);
        mNotificationPermissionGate = mSvProvider.get(NotificationPermissionGate.class);
        mLookupDrugCodeCmd = mSvProvider.get(LookupDrugCodeCmd.class);
        mNavExtDialogConfig = mSvProvider.get(NavExtDialogConfig.class);
        mProgressRoute = mNavExtDialogConfig.route_progressDialog();
        mAppSharedPreferences = mSvProvider.get(AppSharedPreferences.class);
        if (mSupersededImageFileNames == null) {
            mSupersededImageFileNames = new ArrayList<>();
        }
        if (isUpdate) {
            mAppBarSv.setTitle(mNavigator.getActivity()
                    .getString(R.string.title_update_medicine));
        } else {
            mAppBarSv.setTitle(mNavigator.getActivity()
                    .getString(R.string.title_add_medicine));
        }
        mAppBarSv.setMenuItemListener(this);
        if (mMedicineState == null) {
            mMedicineState = getMedicineState();
            if (!isUpdate && shouldSave()) {
                mMedicineState.setNoteId(getNoteId());
            }
        }
        initTextWatcher();
        mMedicineReminderRecyclerViewAdapter = new MedicineReminderRecyclerViewAdapter(mMedicineState,
                this, this, this, mNavigator, this);
        mSuggestionQuery = s ->
                mQueryMedicineCmd.searchMedicineName(s);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.page_medicine_detail, container, false);
        rootLayout.post(rootLayout::clearFocus);
        ViewGroup containerAppBar = rootLayout.findViewById(R.id.container_app_bar);
        containerAppBar.addView(mAppBarSv.buildView(activity, container));
        AutoCompleteTextView inputName = rootLayout.findViewById(R.id.input_text_name);
        inputName.addTextChangedListener(mNameTextWatcher);
        inputName.setThreshold(1);
        inputName.setAdapter(new SuggestionAdapter
                (activity, android.R.layout.select_dialog_item, mSuggestionQuery));
        EditText inputDescription = rootLayout.findViewById(R.id.input_text_description);
        inputDescription.addTextChangedListener(mDescriptionTextWatcher);
        ImageView medicineImage = rootLayout.findViewById(R.id.image_medicine_image);
        medicineImage.setOnClickListener(this);
        Button addMedicineImageButton = rootLayout.findViewById(R.id.button_add_medicine_image);
        addMedicineImageButton.setOnClickListener(this);
        Button removeMedicineImageButton = rootLayout.findViewById(R.id.button_remove_medicine_image);
        removeMedicineImageButton.setOnClickListener(this);
        mImageViewMedicineImage = medicineImage;
        mButtonAddMedicineImage = addMedicineImageButton;
        mButtonRemoveMedicineImage = removeMedicineImageButton;
        Button scanCodeButton = rootLayout.findViewById(R.id.button_scan_code);
        // the scanner serves the create flow only
        if (!isUpdate()) {
            scanCodeButton.setVisibility(View.VISIBLE);
        }
        scanCodeButton.setOnClickListener(this);
        mButtonScanCode = scanCodeButton;
        Button addMedicineReminderButton = rootLayout.findViewById(R.id.button_add_medicine_reminder);
        addMedicineReminderButton.setOnClickListener(this);
        RecyclerView medicineReminderRecyclerView = rootLayout.findViewById(R.id.recyclerView_medicine_reminder);
        medicineReminderRecyclerView.addItemDecoration(new DividerItemDecoration(activity, DividerItemDecoration.VERTICAL));
        medicineReminderRecyclerView.setAdapter(mMedicineReminderRecyclerViewAdapter);
        mRxDisposer.add("MedicineDetailPage.createView_onMedicineChanged",
                mMedicineState.getMedicineFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(medicine -> {
                            inputName.setText(medicine.name);
                            inputDescription.setText(medicine.description);
                            renderMedicineImage(medicine.imageFileName);
                        }));
        mRxDisposer.add("MedicineDetailPage.createView_onInputNameValidated",
                mNewMedicineCmd.getNameValid()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(s -> {
                            if (s != null && !s.isEmpty()) {
                                inputName.setError(s);
                            } else {
                                inputName.setError(null);
                            }
                        }));
        mRxDisposer.add("MedicineDetailPage.createView_onMedicineReminderListChanged",
                mMedicineState.getMedicineReminderListFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(medicineReminders -> mMedicineReminderRecyclerViewAdapter.notifyItemRefreshed()));
        mRxDisposer.add("MedicineDetailPage.createView_onMedicineReminderAdded",
                mMedicineReminderChangeNotifier.getAddedMedicineReminder()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(medicineReminder -> {
                            if (isUpdate() && shouldSave()) {
                                mMedicineState.addMedicineReminder(medicineReminder);
                            }
                        }));
        mRxDisposer.add("MedicineDetailPage.createView_onMedicineReminderUpdated",
                mMedicineReminderChangeNotifier.getUpdatedMedicineReminder()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(updateMedicineReminderEvent -> {
                            if (isUpdate() && shouldSave()) {
                                mMedicineState.updateMedicineReminder(updateMedicineReminderEvent.getAfter());
                            }
                        }));
        mRxDisposer.add("MedicineDetailPage.createView_onMedicineReminderDeleted",
                mMedicineReminderChangeNotifier.getDeletedMedicineReminder()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(medicineReminder -> {
                            if (isUpdate() && shouldSave()) {
                                mMedicineState.deleteMedicineReminder(medicineReminder);
                            }
                        }));
        return rootLayout;
    }

    @Override
    protected void onPageDispose(Activity activity) {
        if (mAppBarSv != null) {
            mAppBarSv.dispose(activity);
            mAppBarSv = null;
        }
        if (mMedicineReminderRecyclerViewAdapter != null) {
            mMedicineReminderRecyclerViewAdapter.dispose(activity);
            mMedicineReminderRecyclerViewAdapter = null;
        }
        mImageViewMedicineImage = null;
        mButtonAddMedicineImage = null;
        mButtonRemoveMedicineImage = null;
        mButtonScanCode = null;
        mLookupDrugCodeCmd = null;
        mNavExtDialogConfig = null;
        mProgressRoute = null;
        mSupersededImageFileNames = null;
        mNameTextWatcher = null;
        mDescriptionTextWatcher = null;
        mSuggestionQuery = null;
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_save) {
            if (shouldSave()) {
                boolean isUpdate = isUpdate();
                Context context = mSvProvider.getContext();
                if (mNewMedicineCmd.valid(mMedicineState)) {
                    String successMessage;
                    if (isUpdate) {
                        successMessage = context.getString(R.string.success_updating_medicine);
                    } else {
                        successMessage = context.getString(R.string.success_adding_medicine);
                    }
                    RxUtils.executeAndLog(mRxDisposer, "MedicineDetailPage.onMenuItemClick_saveNewMedicine",
                            mNewMedicineCmd.execute(mMedicineState), mLogger, TAG, successMessage,
                            medicineState -> {
                                // the save committed, the DB row no longer
                                // references the replaced image files
                                deleteSupersededImageFiles();
                                mNavigator.pop(Result.with(mMedicineState));
                            });
                } else {
                    String error = mNewMedicineCmd.getValidationError();
                    mLogger.i(TAG, error);
                }
            } else {
                mNavigator.pop(Result.with(mMedicineState));
            }
            return true;
        }
        return false;
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_add_medicine_reminder) {
            MedicineReminderDetailPage.Args args;
            if (isUpdate()) {
                args = MedicineReminderDetailPage.Args.save(mMedicineState.getMedicineId());
            } else {
                args = MedicineReminderDetailPage.Args.dontSave();
            }
            mNavigator.push(Routes.MEDICINE_REMINDER_DETAIL_PAGE, args,
                    (navigator, navRoute, activity, currentView) -> {
                        MedicineReminderDetailPage.Result result = MedicineReminderDetailPage.Result.of(navRoute);
                        if (result != null) {
                            addNewMedicineReminder(result.getMedicineReminder());
                        }
                    });
        } else if (id == R.id.button_add_medicine_image) {
            mNavigator.push(Routes.COMMON_CREATE_FILE_DIALOG,
                    (navigator, navRoute, activity, currentView) -> {
                        CreateFileSVDialog.Result result = CreateFileSVDialog.Result.of(navRoute);
                        if (result != null) {
                            addMedicineImage(result.getFile());
                        }
                    });
        } else if (id == R.id.button_remove_medicine_image) {
            Context context = mSvProvider.getContext();
            UiUtils.showConfirmDialog(mNavigator, context.getString(R.string.title_confirm),
                    context.getString(R.string.confirm_remove_medicine_image),
                    this::confirmRemoveMedicineImage);
        } else if (id == R.id.image_medicine_image) {
            String imageFileName = mMedicineState.getMedicine().imageFileName;
            if (imageFileName != null && !imageFileName.isEmpty()) {
                mNavigator.push(Routes.COMMON_IMAGEVIEW,
                        ImageViewPage.Args.withFile(mFileHelper.getMedicineImage(imageFileName)));
            }
        } else if (id == R.id.button_scan_code) {
            handleScanBarcodeClick();
        }
    }

    private void handleScanBarcodeClick() {
        if (!mAppSharedPreferences.isOnlineLookupEnabled()) {
            // the lookup is opt-in: explain what it does, the settings page
            // owns the switch
            Context context = mSvProvider.getContext();
            UiUtils.showConfirmDialog(mNavigator,
                    context.getString(R.string.scan_lookup_gate_title),
                    context.getString(R.string.scan_lookup_gate_message),
                    () -> mNavigator.push(Routes.SETTINGS_PAGE));
            return;
        }
        // the pop callback is serialized with the route stack while the scan
        // page shows, so it only captures this StatefulView
        mNavigator.push(Routes.SCAN_MEDICINE_CODE_PAGE,
                (navigator, navRoute, activity, currentView) -> {
                    ScanMedicineCodePage.Result result = ScanMedicineCodePage.Result.of(navRoute);
                    if (result != null) {
                        lookupDrugCode(result.getCode());
                    }
                });
    }

    private void lookupDrugCode(String code) {
        Activity activity = mNavigator.getActivity();
        mNavigator.push(mProgressRoute, mNavExtDialogConfig.args_progressDialog(
                activity.getString(R.string.title_drug_lookup),
                activity.getString(R.string.lookup_progress)));
        mRxDisposer.add("MedicineDetailPage.lookupDrugCode",
                mLookupDrugCodeCmd.execute(code)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe((lookupResult, throwable) -> {
                            popProgressDialog();
                            if (throwable != null) {
                                RxUtils.logError(mLogger, TAG, throwable);
                                return;
                            }
                            onDrugLookedUp(lookupResult);
                        }));
    }

    private void onDrugLookedUp(DrugLookupService.LookupResult lookupResult) {
        if (lookupResult.isFound()) {
            // prefill the form, the user's normal edit-then-save flow stays
            // the confirm step
            String name = lookupResult.getName();
            mMedicineState.setMedicineName(name);
            String description = name;
            String strength = lookupResult.getStrength();
            if (strength != null && !description.contains(strength)) {
                description = description + " " + strength;
            }
            mMedicineState.setMedicineDescription(description);
            // the setters mutate the current Medicine silently, an explicit
            // emit is needed for the form fields bound to getMedicineFlow()
            // to pick the prefill up; re-fired TextWatchers write identical
            // values back, no loop
            mMedicineState.updateMedicine(mMedicineState.getMedicine());
            return;
        }
        Context context = mSvProvider.getContext();
        String message;
        switch (lookupResult.getKind()) {
            case OFFLINE:
                message = context.getString(R.string.lookup_error_offline);
                break;
            case UNKNOWN:
                message = context.getString(R.string.lookup_error_unknown);
                break;
            case UNMAPPABLE:
                message = context.getString(R.string.lookup_error_unmappable);
                break;
            case DISABLED:
            case ERROR:
            default:
                message = context.getString(R.string.lookup_error_error);
                break;
        }
        mNavigator.push(mNavExtDialogConfig.route_messageDialog(),
                mNavExtDialogConfig.args_messageDialog(
                        context.getString(R.string.title_confirm), message));
    }

    /**
     * Pops the progress dialog only when it is still the current route, so a
     * late completion never pops an unrelated route (e.g. after the lookup
     * was abandoned by leaving the page)
     */
    private void popProgressDialog() {
        NavRoute currentRoute = mNavigator.getCurrentRoute();
        if (currentRoute != null
                && mProgressRoute.equals(currentRoute.getRouteName())) {
            mNavigator.pop();
        }
    }

    private void addMedicineImage(File file) {
        // the replaced image's name is captured before the async copy so the
        // old files can be deleted once the medicine save commits
        String oldFileName = mMedicineState.getMedicine().imageFileName;
        mRxDisposer.add("MedicineDetailPage.addMedicineImage",
                Single.fromCallable(() -> {
                    String fileName = UUID.randomUUID().toString() + ".jpg";
                    Future<File> imageFile = mExecutorService.submit(() ->
                            mFileHelper.createMedicineImage(Uri.fromFile(file), fileName));
                    Future<File> thumbnailFile = mExecutorService.submit(() ->
                            mFileHelper.createMedicineImageThumbnail(Uri.fromFile(file), fileName));
                    thumbnailFile.get();
                    imageFile.get();
                    return fileName;
                }).subscribeOn(Schedulers.from(mExecutorService))
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe((fileName, throwable) -> {
                    if (throwable != null) {
                        RxUtils.logError(mLogger, TAG, throwable);
                    } else {
                        recordSupersededImageFileName(oldFileName);
                        mMedicineState.getMedicine().imageFileName = fileName;
                        renderMedicineImage(fileName);
                    }
                }));
    }

    private void confirmRemoveMedicineImage() {
        String oldFileName = mMedicineState.getMedicine().imageFileName;
        mMedicineState.getMedicine().imageFileName = null;
        renderMedicineImage(null);
        recordSupersededImageFileName(oldFileName);
    }

    private void recordSupersededImageFileName(String oldFileName) {
        if (mSupersededImageFileNames == null
                || oldFileName == null || oldFileName.isEmpty()) {
            return;
        }
        if (!mSupersededImageFileNames.contains(oldFileName)) {
            mSupersededImageFileNames.add(oldFileName);
        }
    }

    /**
     * Pair-deletes the superseded image files after the medicine save committed.
     * Deleting them earlier would leave the DB row (still referencing the old
     * name until save) pointing at missing files when the page is abandoned
     * without saving; a superseded list never committed is left for the
     * startup orphan sweep.
     */
    private void deleteSupersededImageFiles() {
        if (mSupersededImageFileNames == null || mSupersededImageFileNames.isEmpty()) {
            return;
        }
        ArrayList<String> supersededImageFileNames = new ArrayList<>(mSupersededImageFileNames);
        mSupersededImageFileNames.clear();
        mExecutorService.execute(() -> {
            for (String fileName : supersededImageFileNames) {
                mFileHelper.deleteMedicineImage(fileName);
            }
        });
    }

    private void renderMedicineImage(String imageFileName) {
        if (mImageViewMedicineImage == null) {
            return;
        }
        if (imageFileName != null && !imageFileName.isEmpty()) {
            mImageViewMedicineImage.setImageURI(
                    Uri.fromFile(mFileHelper.getMedicineImageThumbnail(imageFileName)));
            mImageViewMedicineImage.setVisibility(View.VISIBLE);
            mButtonRemoveMedicineImage.setVisibility(View.VISIBLE);
            mButtonAddMedicineImage.setText(R.string.menu_change_medicine_image);
        } else {
            mImageViewMedicineImage.setImageDrawable(null);
            mImageViewMedicineImage.setVisibility(View.GONE);
            mButtonRemoveMedicineImage.setVisibility(View.GONE);
            mButtonAddMedicineImage.setText(R.string.menu_add_medicine_image);
        }
    }

    private void addNewMedicineReminder(MedicineReminder medicineReminder) {
        if (!isUpdate()) {
            mMedicineReminderRecyclerViewAdapter.notifyItemAdded(medicineReminder);
        }
    }

    @Override
    public void onEnableSwitchClick(MedicineReminder medicineReminder) {
        // fire-and-forget contextual permission ask: this is the flow that
        // actually enables reminders (this page is the only place with an
        // enable switch), the switch has already flipped in the item, so
        // enabled here means it WAS off (newly enabled). The update command
        // below proceeds whatever the user answers in the system dialog.
        mNotificationPermissionGate.maybeRequestOnReminderEnabled(mNavigator.getActivity(), medicineReminder);
        // save only if this is update medicine AND save flag enabled
        if (isUpdate() && shouldSave()) {
            Context context = mSvProvider.getContext();
            if (mUpdateMedicineReminderCmd.valid(medicineReminder)) {
                String successMessage = context.getString(R.string.success_updating_medicine_reminder);
                RxUtils.executeAndLog(mRxDisposer, "MedicineDetailPage.onEnableSwitchClick_saveMedicineReminder",
                        mUpdateMedicineReminderCmd.execute(medicineReminder), mLogger, TAG, successMessage);
            } else {
                String error = mUpdateMedicineReminderCmd.getValidationError();
                mLogger.i(TAG, error);
            }
        } else {
            mMedicineReminderRecyclerViewAdapter.notifyItemUpdated(medicineReminder);
        }
    }

    @Override
    public void onEditClick(MedicineReminder medicineReminder) {
        MedicineReminderDetailPage.Args args;
        if (isUpdate() && shouldSave()) {
            args = MedicineReminderDetailPage.Args.forUpdate(medicineReminder.clone());
        } else {
            args = MedicineReminderDetailPage.Args.forEdit(medicineReminder.clone());
        }
        mNavigator.push(Routes.MEDICINE_REMINDER_DETAIL_PAGE,
                args,
                (navigator, navRoute, activity, currentView) -> {
                    MedicineReminderDetailPage.Result result = MedicineReminderDetailPage.Result.of(navRoute);
                    if (result != null) {
                        updateMedicineReminder(result.getMedicineReminder());
                    }
                });
    }

    private void updateMedicineReminder(MedicineReminder medicineReminder) {
        if (!isUpdate()) {
            mMedicineReminderRecyclerViewAdapter.notifyItemUpdated(medicineReminder);
        }
    }

    @Override
    public void onDeleteClick(MedicineReminder medicineReminder) {
        if (isUpdate() && shouldSave()) {
            Context context = mSvProvider.getContext();
            String title = context.getString(R.string.title_confirm);
            String content = context.getString(R.string.confirm_delete_medicine_reminder, medicineReminder.message);
            UiUtils.showConfirmDialog(mNavigator, title, content,
                    () -> confirmDeleteMedicineReminder(medicineReminder));
        } else {
            mMedicineReminderRecyclerViewAdapter.notifyItemDeleted(medicineReminder);
        }
    }

    private void confirmDeleteMedicineReminder(MedicineReminder medicineReminder) {
        Context context = mSvProvider.getContext();
        String successMessage = context.getString(R.string.success_deleting_medicine_reminder);
        RxUtils.executeAndLog(mRxDisposer, "MedicineDetailPage.confirmDeleteMedicineReminder_deleteMedicineReminderCmd",
                mDeleteMedicineReminderCmd.execute(medicineReminder), mLogger, TAG, successMessage);
    }

    private MedicineState getMedicineState() {
        Args args = Args.of(mNavRoute);
        if (args != null && args.mMedicineState != null) {
            return args.mMedicineState;
        }
        return new MedicineState();
    }

    private Long getNoteId() {
        Args args = Args.of(mNavRoute);
        if (args != null) {
            return args.mNoteId;
        }
        return null;
    }


    private boolean isUpdate() {
        Args args = Args.of(mNavRoute);
        if (args != null) {
            return args.isUpdate();
        }
        return false;
    }

    private boolean shouldSave() {
        Args args = Args.of(mNavRoute);
        if (args != null) {
            return args.shouldSave();
        }
        return true;
    }

    private void initTextWatcher() {
        if (mNameTextWatcher == null) {
            mNameTextWatcher = new SimpleTextWatcher() {
                @Override
                public void afterTextChanged(Editable editable) {
                    String name = editable.toString();
                    mMedicineState.setMedicineName(name);
                    mNewMedicineCmd.valid(mMedicineState);
                }
            };
        }
        if (mDescriptionTextWatcher == null) {
            mDescriptionTextWatcher = new SimpleTextWatcher() {
                @Override
                public void afterTextChanged(Editable editable) {
                    String desc = editable.toString();
                    mMedicineState.setMedicineDescription(desc);
                }
            };
        }
    }

    public static class Result implements Serializable {
        static Result with(MedicineState medicineState) {
            Result result = new Result();
            result.mMedicineState = medicineState;
            return result;
        }

        public static Result of(NavRoute navRoute) {
            if (navRoute != null) {
                return of(navRoute.getRouteResult());
            }
            return null;
        }

        static Result of(Serializable serializable) {
            if (serializable instanceof Result) {
                return (Result) serializable;
            }
            return null;
        }

        private MedicineState mMedicineState;

        public MedicineState getMedicineState() {
            return mMedicineState;
        }
    }

    public static class Args implements Serializable {
        public static Args dontSave() {
            Args args = new Args();
            args.mShouldSave = false;
            return args;
        }

        public static Args save(long noteId) {
            Args args = new Args();
            args.mShouldSave = true;
            args.mNoteId = noteId;
            return args;
        }

        public static Args forUpdate(MedicineState medicineState) {
            Args args = new Args();
            args.mMedicineState = medicineState;
            return args;
        }

        public static Args forEdit(MedicineState medicineState) {
            Args args = new Args();
            args.mMedicineState = medicineState;
            args.mShouldSave = false;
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

        private MedicineState mMedicineState;
        private boolean mShouldSave = true;
        private Long mNoteId;

        private boolean isUpdate() {
            return mMedicineState != null;
        }

        private boolean shouldSave() {
            return mShouldSave;
        }
    }
}
