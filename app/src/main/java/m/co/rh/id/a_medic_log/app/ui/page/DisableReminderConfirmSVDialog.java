package m.co.rh.id.a_medic_log.app.ui.page;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import java.io.Serializable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.provider.StatefulViewProvider;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulViewDialog;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.anavigator.component.RequireNavRoute;
import m.co.rh.id.aprovider.Provider;

/** Confirm dialog of the disable-confirm-after-unlock flow: a Disable tap
 * while locked defers here via a follow-up notification, so the mutation
 * happens only after the user sees what is disabled. Cancel pops without a
 * result; HomePage then re-posts the reminder. */
public class DisableReminderConfirmSVDialog extends StatefulViewDialog<Activity>
        implements RequireNavRoute, RequireComponent<Provider>, View.OnClickListener {

    private transient NavRoute mNavRoute;

    private transient Provider mSvProvider;

    @Override
    public void provideNavRoute(NavRoute navRoute) {
        mNavRoute = navRoute;
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(StatefulViewProvider.class);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater()
                .inflate(R.layout.dialog_disable_reminder_confirm, container, false);
        Args args = Args.of(mNavRoute);
        String medicineName = args == null ? null : args.getMedicineName();
        // fixed generic title: a formatted name inside it wrapped and was
        // clipped; must read complete when the name line below is hidden
        MaterialTextView textTitle = rootLayout.findViewById(R.id.text_title);
        textTitle.setText(R.string.confirm_disable_reminder_generic);
        MaterialTextView textMedicineName =
                rootLayout.findViewById(R.id.text_medicine_name);
        if (medicineName == null || medicineName.trim().isEmpty()) {
            // name lost (process death, cascade delete): hide the line, the
            // generic title above is a complete question on its own
            textMedicineName.setVisibility(View.GONE);
        } else {
            textMedicineName.setText(medicineName);
        }
        MaterialButton confirmButton = rootLayout.findViewById(R.id.button_confirm);
        confirmButton.setOnClickListener(this);
        MaterialButton cancelButton = rootLayout.findViewById(R.id.button_cancel);
        cancelButton.setOnClickListener(this);
        return rootLayout;
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_confirm) {
            getNavigator().pop(Result.withConfirmed());
        } else if (id == R.id.button_cancel) {
            getNavigator().pop();
        }
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
    }

    public static class Args implements Serializable {
        public static Args with(String medicineName) {
            Args args = new Args();
            args.medicineName = medicineName;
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

        private String medicineName;

        public String getMedicineName() {
            return medicineName;
        }
    }

    public static class Result implements Serializable {
        static Result withConfirmed() {
            Result result = new Result();
            result.confirmed = true;
            return result;
        }

        public static Result of(NavRoute navRoute) {
            if (navRoute != null) {
                Serializable serializable = navRoute.getRouteResult();
                if (serializable instanceof Result) {
                    return (Result) serializable;
                }
            }
            return null;
        }

        private boolean confirmed;

        public boolean isConfirmed() {
            return confirmed;
        }
    }
}
