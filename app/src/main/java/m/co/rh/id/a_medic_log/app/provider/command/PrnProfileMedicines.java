package m.co.rh.id.a_medic_log.app.provider.command;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import m.co.rh.id.a_medic_log.base.entity.Medicine;
import m.co.rh.id.a_medic_log.base.entity.Profile;

/**
 * The quick-log medicines of a single profile: the profile followed by the
 * medicine rows belonging to it. Computed by {@link QueryPrnMedicinesCmd}
 * and rendered as one group by the home quick-log card and its
 * "log other medicine" picker.
 */
public class PrnProfileMedicines implements Serializable {

    private final Profile mProfile;
    private final ArrayList<Medicine> mMedicines;

    public PrnProfileMedicines(Profile profile, List<Medicine> medicines) {
        mProfile = profile;
        mMedicines = new ArrayList<>(medicines);
    }

    public Profile getProfile() {
        return mProfile;
    }

    public List<Medicine> getMedicines() {
        return mMedicines;
    }
}
