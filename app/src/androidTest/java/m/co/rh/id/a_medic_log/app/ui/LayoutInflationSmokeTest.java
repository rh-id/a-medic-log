package m.co.rh.id.a_medic_log.app.ui;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.LayoutInflater;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.MainActivity;

/**
 * Layout inflation smoke test for the runtime-only crash class unit tests
 * and lint cannot see: both past scan/lookup crashes (a custom View missing
 * the XML (Context, AttributeSet) constructor, a MaterialSwitch NPE inside
 * onMeasure) only fired during inflate + measure, never at compile time.
 * Every layout hosting custom or Material views gets a case here: inflate
 * with the activity theme (plain application-context inflation would trip
 * the MaterialComponents theme enforcement in TextInputLayout), then
 * measure + layout at a fixed phone size so onMeasure and onSizeChanged
 * actually run.
 */
@RunWith(AndroidJUnit4.class)
public class LayoutInflationSmokeTest {
    private static final int PHONE_WIDTH_PX = 1080;
    private static final int PHONE_HEIGHT_PX = 1920;

    private void inflateAndMeasure(int layoutResId) {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                LayoutInflater layoutInflater = activity.getLayoutInflater();
                View root = layoutInflater.inflate(layoutResId, null);
                root.measure(View.MeasureSpec.makeMeasureSpec(PHONE_WIDTH_PX, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(PHONE_HEIGHT_PX, View.MeasureSpec.EXACTLY));
                root.layout(0, 0, PHONE_WIDTH_PX, PHONE_HEIGHT_PX);
                assertNotNull(root);
                assertTrue(root.getMeasuredWidth() > 0);
                assertTrue(root.getMeasuredHeight() > 0);
            });
        }
    }

    @Test
    public void scanPageLayout_inflatesAndMeasures() {
        inflateAndMeasure(R.layout.page_scan_medicine_code);
    }

    @Test
    public void lookupMenuLayout_inflatesAndMeasures() {
        inflateAndMeasure(R.layout.menu_lookup);
    }
}
