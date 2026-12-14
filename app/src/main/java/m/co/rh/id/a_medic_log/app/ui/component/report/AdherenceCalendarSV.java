package m.co.rh.id.a_medic_log.app.ui.component.report;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.constants.Routes;
import m.co.rh.id.a_medic_log.app.provider.command.AdherenceReport;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.aprovider.Provider;

/**
 * Month grid over the serializable day cells. The cells are pushed in from
 * AdherenceReportSV, which calculates [7, 30, 365] in a single fetch so month
 * navigation stays instant; the calendar never queries a day on its own, so a
 * tap-to-detail and the grid marker cannot disagree on cross-midnight or
 * EXTRA doses.
 */
public class AdherenceCalendarSV extends StatefulView<Activity> {
    private static final int SPAN_COUNT = 7;

    private int mYear;
    private int mMonth;
    private List<AdherenceReport.DailyCount> mDays;
    private int mScrollPosition;

    private transient INavigator mNavigator;
    private transient Provider mSvProvider;
    private transient AdherenceCalendarAdapter mAdapter;
    private transient RecyclerView mRecyclerView;
    private transient GridLayoutManager mLayoutManager;
    private transient MaterialButton mButtonPeriodLabel;

    public AdherenceCalendarSV() {
        Calendar calendar = Calendar.getInstance();
        mYear = calendar.get(Calendar.YEAR);
        mMonth = calendar.get(Calendar.MONTH);
        mDays = new ArrayList<>();
    }

    /**
     * Initialized by the owning AdherenceReportSV once its own navigator and
     * view-scope provider have been injected. Nested StatefulViews are not
     * auto-injected by the navigator, so the wiring is explicit.
     */
    public void init(INavigator navigator, Provider svProvider) {
        mNavigator = navigator;
        mSvProvider = svProvider;
        mAdapter = new AdherenceCalendarAdapter();
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View root = activity.getLayoutInflater()
                .inflate(R.layout.view_adherence_calendar, container, false);
        mButtonPeriodLabel = root.findViewById(R.id.button_period_label);
        mButtonPeriodLabel.setOnClickListener(view -> showMonthPicker());
        root.findViewById(R.id.button_previous).setOnClickListener(view -> navigatePeriod(-1));
        root.findViewById(R.id.button_next).setOnClickListener(view -> navigatePeriod(1));
        root.findViewById(R.id.button_today).setOnClickListener(view -> goToToday());

        mRecyclerView = root.findViewById(R.id.calendar_recycler_view);
        mLayoutManager = new GridLayoutManager(activity, SPAN_COUNT);
        mLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return mAdapter.isFullSpan(position) ? SPAN_COUNT : 1;
            }
        });
        mRecyclerView.setLayoutManager(mLayoutManager);
        mRecyclerView.setAdapter(mAdapter);
        mAdapter.setListener(this::onDayClick);
        mRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE && mLayoutManager != null) {
                    mScrollPosition = mLayoutManager.findFirstVisibleItemPosition();
                }
            }
        });
        refresh(false);
        if (mScrollPosition > 0) {
            final int position = mScrollPosition;
            mRecyclerView.post(() -> mLayoutManager.scrollToPosition(position));
        }
        return root;
    }

    /**
     * Called by AdherenceReportSV with the 365-day calendar report.
     */
    public void setDays(List<AdherenceReport.DailyCount> days) {
        mDays = days == null ? new ArrayList<>() : new ArrayList<>(days);
        refresh(false);
    }

    private void refresh(boolean resetScroll) {
        if (mAdapter == null || mSvProvider == null || mButtonPeriodLabel == null) {
            return;
        }
        Context context = mSvProvider.getContext();
        mAdapter.setMonth(mYear, mMonth, mDays);
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.YEAR, mYear);
        calendar.set(Calendar.MONTH, mMonth);
        calendar.set(Calendar.DAY_OF_MONTH, 1);
        SimpleDateFormat format = new SimpleDateFormat(
                context.getString(R.string.adherence_month_year_format), Locale.getDefault());
        mButtonPeriodLabel.setText(format.format(calendar.getTime()));
        if (resetScroll) {
            mScrollPosition = 0;
            if (mRecyclerView != null) {
                mRecyclerView.scrollToPosition(0);
            }
        }
    }

    private void navigatePeriod(int delta) {
        mMonth += delta;
        while (mMonth < 0) {
            mMonth += 12;
            mYear--;
        }
        while (mMonth > 11) {
            mMonth -= 12;
            mYear++;
        }
        refresh(true);
    }

    private void goToToday() {
        Calendar calendar = Calendar.getInstance();
        mYear = calendar.get(Calendar.YEAR);
        mMonth = calendar.get(Calendar.MONTH);
        refresh(true);
    }

    private void showMonthPicker() {
        if (mNavigator == null) {
            return;
        }
        mNavigator.push(Routes.ADHERENCE_MONTH_PICKER_DIALOG,
                AdherenceMonthPickerSVDialog.Args.with(mYear, mMonth),
                (navigator, navRoute, activity, currentView) -> {
                    AdherenceMonthPickerSVDialog.Result result =
                            AdherenceMonthPickerSVDialog.Result.of(navRoute);
                    if (result == null) {
                        return;
                    }
                    mYear = result.getYear();
                    mMonth = result.getMonth();
                    refresh(true);
                });
    }

    private void onDayClick(AdherenceReport.DailyCount day) {
        if (mNavigator == null || day == null || day.date == null) {
            return;
        }
        mNavigator.push(Routes.ADHERENCE_DAY_DETAIL_DIALOG,
                AdherenceDayDetailSVDialog.Args.with(
                        new Date(day.date.getTime()), new ArrayList<>(day.details)));
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        // the owning AdherenceReportSV owns (and disposes) the shared view provider
        mSvProvider = null;
        mNavigator = null;
        mAdapter = null;
        mRecyclerView = null;
        mLayoutManager = null;
        mButtonPeriodLabel = null;
    }
}
