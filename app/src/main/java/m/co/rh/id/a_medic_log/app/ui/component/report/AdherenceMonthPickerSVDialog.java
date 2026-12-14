package m.co.rh.id.a_medic_log.app.ui.component.report;

import android.app.Activity;
import android.app.Dialog;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.GridLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;

import java.io.Serializable;
import java.util.Locale;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulViewDialog;
import m.co.rh.id.anavigator.component.RequireNavRoute;

/**
 * Lightweight month picker (year + 12 months) for the adherence calendar.
 * Pops a {@link Result} with the chosen year and 0-based month.
 */
public class AdherenceMonthPickerSVDialog extends StatefulViewDialog<Activity>
        implements RequireNavRoute, View.OnClickListener {

    private transient NavRoute mNavRoute;
    private transient int mYear;
    private transient MaterialTextView mTextYear;
    private transient GridLayout mGridMonths;

    @Override
    public void provideNavRoute(NavRoute navRoute) {
        mNavRoute = navRoute;
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View root = activity.getLayoutInflater()
                .inflate(R.layout.dialog_adherence_month_picker, container, false);
        Args args = Args.of(mNavRoute);
        mYear = args == null ? 1970 : args.year;
        mTextYear = root.findViewById(R.id.text_year);
        mGridMonths = root.findViewById(R.id.grid_months);
        updateYear(activity);
        root.findViewById(R.id.button_previous_year).setOnClickListener(this);
        root.findViewById(R.id.button_next_year).setOnClickListener(this);
        root.findViewById(R.id.button_cancel).setOnClickListener(this);
        return root;
    }

    /**
     * Same dialog-width treatment as PrnQuickLogPickerSVDialog and
     * AdherenceDayDetailSVDialog: 90% of the screen width capped at 560dp.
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

    private void updateYear(Activity activity) {
        mTextYear.setText(String.valueOf(mYear));
        mGridMonths.removeAllViews();
        String[] months = new java.text.DateFormatSymbols(Locale.getDefault()).getShortMonths();
        for (int month = 0; month < 12; month++) {
            MaterialButton button = new MaterialButton(activity);
            button.setAllCaps(false);
            button.setText(months[month].isEmpty() ? String.valueOf(month + 1) : months[month]);
            final int selectedMonth = month;
            button.setOnClickListener(view -> getNavigator().pop(Result.with(mYear, selectedMonth)));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = GridLayout.LayoutParams.WRAP_CONTENT;
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            params.setMargins(4, 4, 4, 4);
            button.setLayoutParams(params);
            mGridMonths.addView(button);
        }
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_previous_year) {
            mYear--;
            updateYear((Activity) view.getContext());
        } else if (id == R.id.button_next_year) {
            mYear++;
            updateYear((Activity) view.getContext());
        } else if (id == R.id.button_cancel) {
            getNavigator().pop();
        }
    }

    public static class Args implements Serializable {
        public static Args with(int year, int month) {
            Args args = new Args();
            args.year = year;
            args.month = month;
            return args;
        }

        public static Args of(NavRoute navRoute) {
            if (navRoute != null && navRoute.getRouteArgs() instanceof Args) {
                return (Args) navRoute.getRouteArgs();
            }
            return null;
        }

        private int year;
        private int month;
    }

    public static class Result implements Serializable {
        public static Result of(NavRoute navRoute) {
            if (navRoute != null && navRoute.getRouteResult() instanceof Result) {
                return (Result) navRoute.getRouteResult();
            }
            return null;
        }

        static Result with(int year, int month) {
            Result result = new Result();
            result.year = year;
            result.month = month;
            return result;
        }

        private int year;
        private int month;

        public int getYear() {
            return year;
        }

        public int getMonth() {
            return month;
        }
    }
}
