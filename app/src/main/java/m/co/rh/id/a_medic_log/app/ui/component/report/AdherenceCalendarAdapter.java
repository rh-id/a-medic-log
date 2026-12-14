package m.co.rh.id.a_medic_log.app.ui.component.report;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textview.MaterialTextView;

import java.text.DateFormat;
import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.provider.command.AdherenceReport;

/**
 * Backs a 7-column GridLayoutManager with one full-span weekday header plus
 * 7 day columns per month. The span lookup lives in the owning view and calls
 * {@link #isFullSpan(int)} so the header stays full-width.
 */
public class AdherenceCalendarAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    static final int TYPE_HEADER = 0;
    static final int TYPE_DAY = 1;

    private final List<Object> mItems = new ArrayList<>();
    private OnDayClickListener mDayClickListener;

    interface OnDayClickListener {
        void onDayClick(AdherenceReport.DailyCount day);
    }

    void setListener(OnDayClickListener dayClickListener) {
        mDayClickListener = dayClickListener;
    }

    @Override
    public int getItemViewType(int position) {
        Object item = mItems.get(position);
        if (item instanceof HeaderItem) {
            return TYPE_HEADER;
        }
        return TYPE_DAY;
    }

    boolean isFullSpan(int position) {
        return getItemViewType(position) == TYPE_HEADER;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = viewType == TYPE_HEADER
                ? R.layout.item_adherence_weekday_header : R.layout.item_adherence_day;
        View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        return viewType == TYPE_HEADER ? new HeaderViewHolder(view) : new DayViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = mItems.get(position);
        if (holder instanceof HeaderViewHolder) {
            ((HeaderViewHolder) holder).bind((HeaderItem) item);
        } else if (holder instanceof DayViewHolder) {
            ((DayViewHolder) holder).bind((DayItem) item);
        }
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    void setMonth(int year, int month, List<AdherenceReport.DailyCount> days) {
        mItems.clear();
        mItems.add(new HeaderItem(weekdayLabels()));
        Map<Long, AdherenceReport.DailyCount> byDay = byDay(days);
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.YEAR, year);
        calendar.set(Calendar.MONTH, month);
        calendar.set(Calendar.DAY_OF_MONTH, 1);
        int offset = dayOffsetFromWeekStart(calendar);
        for (int i = 0; i < offset; i++) {
            mItems.add(new DayItem(null, 0));
        }
        int daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH);
        for (int dayOfMonth = 1; dayOfMonth <= daysInMonth; dayOfMonth++) {
            calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            setStartOfDay(calendar);
            AdherenceReport.DailyCount day = byDay.get(calendar.getTimeInMillis());
            mItems.add(new DayItem(day, dayOfMonth));
        }
        // pad the last week so every month occupies a whole number of week rows
        int trailing = (7 - ((offset + daysInMonth) % 7)) % 7;
        for (int i = 0; i < trailing; i++) {
            mItems.add(new DayItem(null, 0));
        }
        notifyDataSetChanged();
    }

    private static Map<Long, AdherenceReport.DailyCount> byDay(
            List<AdherenceReport.DailyCount> days) {
        Map<Long, AdherenceReport.DailyCount> map = new HashMap<>();
        if (days != null) {
            for (AdherenceReport.DailyCount day : days) {
                if (day != null && day.date != null) {
                    Calendar calendar = Calendar.getInstance();
                    calendar.setTime(day.date);
                    setStartOfDay(calendar);
                    map.put(calendar.getTimeInMillis(), day);
                }
            }
        }
        return map;
    }

    private static void setStartOfDay(Calendar calendar) {
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
    }

    private static String[] weekdayLabels() {
        Calendar calendar = Calendar.getInstance();
        int firstDayOfWeek = calendar.getFirstDayOfWeek();
        String[] weekdays = new DateFormatSymbols(Locale.getDefault()).getShortWeekdays();
        String[] labels = new String[7];
        for (int i = 0; i < 7; i++) {
            int dayOfWeek = ((firstDayOfWeek - Calendar.SUNDAY) + i) % 7 + Calendar.SUNDAY;
            labels[i] = weekdays[dayOfWeek];
        }
        return labels;
    }

    /**
     * 0-based column index of a date within a week that starts on the locale's
     * first day of week (so Sunday-first locales start their grid on Sunday).
     */
    static int dayOffsetFromWeekStart(Calendar calendar) {
        int firstDayOfWeek = calendar.getFirstDayOfWeek();
        return (calendar.get(Calendar.DAY_OF_WEEK) - firstDayOfWeek + 7) % 7;
    }

    private static class HeaderItem {
        final String[] labels;

        HeaderItem(String[] labels) {
            this.labels = labels;
        }
    }

    private static class DayItem {
        final AdherenceReport.DailyCount day;
        /**
         * Day-of-month shown for in-month cells; 0 for the leading/trailing
         * week pads, which render fully blank. Days of the reported range have
         * a non-null {@link #day}; in-month days outside the range (e.g.
         * future days of the current month) render a neutral numbered cell.
         */
        final int dayNumber;

        DayItem(AdherenceReport.DailyCount day, int dayNumber) {
            this.day = day;
            this.dayNumber = dayNumber;
        }
    }

    private static class HeaderViewHolder extends RecyclerView.ViewHolder {
        private final MaterialTextView[] mWeekdayViews = new MaterialTextView[7];

        HeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            mWeekdayViews[0] = itemView.findViewById(R.id.text_weekday_0);
            mWeekdayViews[1] = itemView.findViewById(R.id.text_weekday_1);
            mWeekdayViews[2] = itemView.findViewById(R.id.text_weekday_2);
            mWeekdayViews[3] = itemView.findViewById(R.id.text_weekday_3);
            mWeekdayViews[4] = itemView.findViewById(R.id.text_weekday_4);
            mWeekdayViews[5] = itemView.findViewById(R.id.text_weekday_5);
            mWeekdayViews[6] = itemView.findViewById(R.id.text_weekday_6);
        }

        void bind(HeaderItem item) {
            for (int i = 0; i < 7; i++) {
                mWeekdayViews[i].setText(item.labels[i]);
            }
        }
    }

    private class DayViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {
        private final View mCell;
        private final MaterialTextView mTextDay;
        private final MaterialTextView mTextCue;
        private AdherenceReport.DailyCount mDay;

        DayViewHolder(@NonNull View itemView) {
            super(itemView);
            mCell = itemView;
            mTextDay = itemView.findViewById(R.id.text_day_number);
            mTextCue = itemView.findViewById(R.id.text_day_cue);
            mCell.setOnClickListener(this);
        }

        void bind(DayItem item) {
            mDay = item.day;
            if (item.dayNumber == 0) {
                // leading/trailing week pad: fully blank, not focusable
                mCell.setBackgroundColor(Color.TRANSPARENT);
                mTextDay.setText("");
                mTextCue.setText("");
                mCell.setContentDescription(null);
                mCell.setClickable(false);
                return;
            }
            AdherenceReport.DayMarker marker = mDay == null
                    ? AdherenceReport.DayMarker.NONE : mDay.marker();
            boolean hasData = mDay != null;
            mCell.setClickable(hasData);
            mCell.setBackgroundColor(colorFor(mCell.getContext(), marker));
            mTextDay.setText(String.valueOf(item.dayNumber));
            boolean darkFill = marker != AdherenceReport.DayMarker.NONE;
            mTextDay.setTextColor(darkFill ? Color.WHITE : primaryTextColor(mCell.getContext()));
            if (hasData) {
                StringBuilder cue = new StringBuilder(cueFor(marker));
                if (mDay.hasExtra()) {
                    cue.append('+');
                }
                mTextCue.setText(cue.toString());
                mTextCue.setTextColor(darkFill ? Color.WHITE : primaryTextColor(mCell.getContext()));
                Context context = mCell.getContext();
                String dateLabel = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
                        .format(mDay.date);
                int partial = marker == AdherenceReport.DayMarker.PARTIAL ? 1 : 0;
                String description = context.getString(R.string.adherence_day_description_format,
                        dateLabel, mDay.taken, mDay.missed, partial, mDay.extra);
                if (mDay.inProgress > 0) {
                    description = description + ", " + context.getString(
                            R.string.adherence_day_in_progress_suffix, mDay.inProgress);
                }
                mCell.setContentDescription(description);
            } else {
                // in-month day without report data (e.g. a future day):
                // neutral numbered cell, no cue, nothing to open
                mTextCue.setText("");
                mCell.setContentDescription(null);
            }
        }

        @Override
        public void onClick(View view) {
            if (mDay != null && mDayClickListener != null) {
                mDayClickListener.onDayClick(mDay);
            }
        }
    }

    static int colorFor(Context context, AdherenceReport.DayMarker marker) {
        switch (marker) {
            case TAKEN:
                return ContextCompat.getColor(context, R.color.adherence_taken);
            case MISSED:
                return ContextCompat.getColor(context, R.color.adherence_missed);
            case PARTIAL:
                return ContextCompat.getColor(context, R.color.adherence_partial);
            case IN_PROGRESS:
                return ContextCompat.getColor(context, R.color.adherence_neutral);
            case NONE:
            default:
                return ContextCompat.getColor(context, R.color.adherence_cell_empty);
        }
    }

    static String cueFor(AdherenceReport.DayMarker marker) {
        switch (marker) {
            case TAKEN:
                return "\u2713";
            case MISSED:
                return "\u2717";
            case PARTIAL:
            case IN_PROGRESS:
                return "\u25D0";
            case NONE:
            default:
                return "";
        }
    }

    private static int primaryTextColor(Context context) {
        TypedValue typedValue = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.textColorPrimary, typedValue, true)) {
            return ContextCompat.getColor(context, typedValue.resourceId);
        }
        return Color.DKGRAY;
    }
}
