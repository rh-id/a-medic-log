package m.co.rh.id.a_medic_log.app.ui.component.report;

import android.app.Activity;
import android.app.Dialog;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import androidx.core.content.ContextCompat;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.provider.command.AdherenceReport;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulViewDialog;
import m.co.rh.id.anavigator.component.RequireNavRoute;

/**
 * Read-only detail of one calendar day. The rows come from the same full-range
 * calculation that produced the day's marker (carried in {@link Args}), so a
 * cross-midnight take or an EXTRA intake is explained exactly as the heatmap
 * classified it.
 */
public class AdherenceDayDetailSVDialog extends StatefulViewDialog<Activity>
        implements RequireNavRoute, View.OnClickListener {

    private transient NavRoute mNavRoute;

    @Override
    public void provideNavRoute(NavRoute navRoute) {
        mNavRoute = navRoute;
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater()
                .inflate(R.layout.dialog_adherence_day_detail, container, false);
        Args args = Args.of(mNavRoute);
        Date day = args == null ? new Date() : args.day;
        List<AdherenceReport.DayMedicineDetail> details = args == null
                ? new ArrayList<>() : args.details;

        MaterialTextView textTitle = rootLayout.findViewById(R.id.text_title);
        SimpleDateFormat dateFormat = new SimpleDateFormat(
                activity.getString(R.string.adherence_date_format), Locale.getDefault());
        textTitle.setText(dateFormat.format(day));

        LinearLayout containerDetails = rootLayout.findViewById(R.id.container_details);
        java.text.DateFormat timeFormat = DateFormat.getTimeFormat(activity);
        if (details == null || details.isEmpty()) {
            rootLayout.findViewById(R.id.text_no_details).setVisibility(View.VISIBLE);
        } else {
            for (AdherenceReport.DayMedicineDetail detail : details) {
                containerDetails.addView(createRow(activity, timeFormat, containerDetails, detail));
            }
            capScrollHeight(activity, rootLayout.findViewById(R.id.scroll_details),
                    containerDetails.getChildCount());
        }
        MaterialButton okButton = rootLayout.findViewById(R.id.button_ok);
        okButton.setOnClickListener(this);
        return rootLayout;
    }

    /**
     * Keep the OK button reachable on small screens: when a day is row-dense
     * (e.g. many medicines with several doses each), fix the scroll area to
     * about six visible rows instead of letting the dialog grow past the
     * window and push the button off-screen. Short days keep wrap_content.
     */
    private static void capScrollHeight(Activity activity, ScrollView scrollDetails, int rows) {
        if (scrollDetails == null || rows <= 6) {
            return;
        }
        int maxHeightPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                6 * 52f, activity.getResources().getDisplayMetrics());
        ViewGroup.LayoutParams layoutParams = scrollDetails.getLayoutParams();
        layoutParams.height = maxHeightPx;
        scrollDetails.setLayoutParams(layoutParams);
    }

    private View createRow(Activity activity, java.text.DateFormat timeFormat,
                           ViewGroup parent, AdherenceReport.DayMedicineDetail detail) {
        View row = activity.getLayoutInflater()
                .inflate(R.layout.item_adherence_day_detail, parent, false);
        AdherenceReport.DetailStatus status = detail.status == null
                ? AdherenceReport.DetailStatus.MISSED : detail.status;
        MaterialTextView icon = row.findViewById(R.id.text_status_icon);
        MaterialTextView label = row.findViewById(R.id.text_status_label);
        icon.setText(statusIcon(status));
        label.setText(statusLabel(activity, status));
        int color = ContextCompat.getColor(activity, statusColor(status));
        icon.setTextColor(color);
        label.setTextColor(color);

        MaterialTextView medicine = row.findViewById(R.id.text_medicine_name);
        medicine.setText(detail.medicineName);
        MaterialTextView time = row.findViewById(R.id.text_detail_time);
        time.setText(formatTime(activity, timeFormat, detail));
        return row;
    }

    private String formatTime(Activity activity, java.text.DateFormat timeFormat,
                              AdherenceReport.DayMedicineDetail detail) {
        if (detail.status == AdherenceReport.DetailStatus.EXTRA) {
            return activity.getString(R.string.adherence_detail_taken_at,
                    timeFormat.format(new Date(detail.takenTimeMillis == null
                            ? detail.scheduledTimeMillis : detail.takenTimeMillis)));
        }
        String scheduled = activity.getString(R.string.adherence_detail_scheduled,
                timeFormat.format(new Date(detail.scheduledTimeMillis)));
        if (detail.takenTimeMillis != null) {
            return scheduled + " · " + activity.getString(R.string.adherence_detail_taken_at,
                    timeFormat.format(new Date(detail.takenTimeMillis)));
        }
        return scheduled;
    }

    private static String statusIcon(AdherenceReport.DetailStatus status) {
        switch (status) {
            case TAKEN:
                return "\u2713"; // check
            case MISSED:
                return "\u2717"; // cross
            case EXTRA:
                return "+";
            case IN_PROGRESS:
            default:
                return "\u25D0"; // half-dot
        }
    }

    private static int statusLabel(Activity activity, AdherenceReport.DetailStatus status) {
        switch (status) {
            case TAKEN:
                return R.string.adherence_taken;
            case MISSED:
                return R.string.adherence_missed;
            case EXTRA:
                return R.string.adherence_extra;
            case IN_PROGRESS:
            default:
                return R.string.adherence_in_progress;
        }
    }

    private static int statusColor(AdherenceReport.DetailStatus status) {
        switch (status) {
            case TAKEN:
                return R.color.adherence_taken;
            case MISSED:
                return R.color.adherence_missed;
            case EXTRA:
                return R.color.adherence_extra;
            case IN_PROGRESS:
            default:
                return R.color.adherence_neutral;
        }
    }

    /**
     * A plain Dialog window wraps its content and collapses to a sliver:
     * widen to a consistent 90% of the screen width, capped at 560dp on large
     * screens (height stays wrap_content, the ScrollView already handles
     * overflow) — same treatment as PrnQuickLogPickerSVDialog.
     */
    @Override
    protected Dialog createDialog(Activity activity) {
        Dialog dialog = super.createDialog(activity);
        Window window = dialog.getWindow();
        if (window != null) {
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

    @Override
    public void onClick(View view) {
        if (view.getId() == R.id.button_ok) {
            getNavigator().pop();
        }
    }

    /**
     * Serializable because a dialog is rebuilt by the navigator on a config
     * change. Carries the day and the detail rows of the single full-range
     * calculation, never a fresh widened query.
     */
    public static class Args implements Serializable {
        public static Args with(Date day, List<AdherenceReport.DayMedicineDetail> details) {
            Args args = new Args();
            args.day = day;
            args.details = new ArrayList<>(details);
            return args;
        }

        public static Args of(NavRoute navRoute) {
            if (navRoute != null) {
                return of(navRoute.getRouteArgs());
            }
            return null;
        }

        public static Args of(Serializable serializable) {
            if (serializable instanceof Args) {
                return (Args) serializable;
            }
            return null;
        }

        private Date day;
        private List<AdherenceReport.DayMedicineDetail> details;
    }
}
