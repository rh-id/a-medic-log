package m.co.rh.id.a_medic_log.base.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import m.co.rh.id.a_medic_log.base.entity.DrugLookupCache;

@Dao
public abstract class DrugLookupCacheDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract long upsert(DrugLookupCache drugLookupCache);

    @Query("SELECT * FROM drug_lookup_cache WHERE ndc11 = :ndc11")
    public abstract DrugLookupCache findByNdc11(String ndc11);

    @Query("DELETE FROM drug_lookup_cache WHERE last_looked_up_date_time < :cutoffDateTime")
    public abstract void deleteOlderThan(long cutoffDateTime);
}
