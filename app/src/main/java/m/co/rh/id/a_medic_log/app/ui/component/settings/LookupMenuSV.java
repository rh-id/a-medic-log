package m.co.rh.id.a_medic_log.app.ui.component.settings;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;

import com.google.android.material.switchmaterial.SwitchMaterial;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.provider.component.AppSharedPreferences;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.aprovider.Provider;

/**
 * Settings row for the opt-in online drug-name lookup: while enabled, the
 * barcode scan on the medicine form matches scanned package codes against
 * the NLM RxNorm service (US medicines). Default OFF, requests are only sent
 * while the scan flow runs.
 */
public class LookupMenuSV extends StatefulView<Activity> implements CompoundButton.OnCheckedChangeListener {

    @NavInject
    private transient Provider mProvider;

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View view = activity.getLayoutInflater().inflate(R.layout.menu_lookup, container, false);
        SwitchMaterial switchOnlineLookup = view.findViewById(R.id.switch_online_lookup);
        // apply current value before attaching the listener so initialization
        // does not write back to the shared preferences
        switchOnlineLookup.setChecked(mProvider.get(AppSharedPreferences.class)
                .isOnlineLookupEnabled());
        switchOnlineLookup.setOnCheckedChangeListener(this);
        return view;
    }

    @Override
    public void onCheckedChanged(CompoundButton compoundButton, boolean isChecked) {
        int id = compoundButton.getId();
        if (id == R.id.switch_online_lookup) {
            mProvider.get(AppSharedPreferences.class).setOnlineLookupEnabled(isChecked);
        }
    }
}
