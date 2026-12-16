package m.co.rh.id.a_medic_log.base.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.room.TypeConverters;

import java.io.Serializable;
import java.util.Date;

import m.co.rh.id.a_medic_log.base.room.converter.Converter;

/**
 * Cache of an online drug-name lookup result for a US medicine package code
 * (NDC-11). The lookup itself is opt-in and online (NLM RxNorm), the cache
 * avoids re-downloading the same package code.
 */
@Entity(tableName = "drug_lookup_cache")
public class DrugLookupCache implements Serializable, Cloneable {
    @NonNull
    @PrimaryKey
    @ColumnInfo(name = "ndc11")
    public String ndc11;

    /**
     * RxNorm concept name, e.g. "amoxicillin 500 MG Oral Capsule"
     */
    @ColumnInfo(name = "name")
    public String name;

    /**
     * best-effort strength parsed from the concept name for display only,
     * e.g. "500 MG", nullable
     */
    @ColumnInfo(name = "strength")
    public String strength;

    @TypeConverters({Converter.class})
    @ColumnInfo(name = "last_looked_up_date_time")
    public Date lastLookedUpDateTime;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        DrugLookupCache cache = (DrugLookupCache) o;

        if (ndc11 != null ? !ndc11.equals(cache.ndc11) : cache.ndc11 != null) return false;
        if (name != null ? !name.equals(cache.name) : cache.name != null) return false;
        if (strength != null ? !strength.equals(cache.strength) : cache.strength != null)
            return false;
        return lastLookedUpDateTime != null ? lastLookedUpDateTime.equals(cache.lastLookedUpDateTime) : cache.lastLookedUpDateTime == null;
    }

    @Override
    public int hashCode() {
        int result = ndc11 != null ? ndc11.hashCode() : 0;
        result = 31 * result + (name != null ? name.hashCode() : 0);
        result = 31 * result + (strength != null ? strength.hashCode() : 0);
        return result;
    }

    @Override
    public DrugLookupCache clone() {
        try {
            return (DrugLookupCache) super.clone();
        } catch (CloneNotSupportedException e) {
            return null;
        }
    }
}
