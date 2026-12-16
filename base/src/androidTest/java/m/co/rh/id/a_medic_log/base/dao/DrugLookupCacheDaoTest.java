package m.co.rh.id.a_medic_log.base.dao;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import androidx.room.Room;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Date;

import m.co.rh.id.a_medic_log.base.AppDatabase;
import m.co.rh.id.a_medic_log.base.entity.DrugLookupCache;
import m.co.rh.id.a_medic_log.base.room.DbMigration;
import m.co.rh.id.a_medic_log.base.room.converter.LinkedHashSetConverter;

@RunWith(AndroidJUnit4.class)
public class DrugLookupCacheDaoTest {
    private static final String TEST_DB = DrugLookupCacheDaoTest.class.getName()
            + "-migration-test";

    @Rule
    public MigrationTestHelper helper;

    private AppDatabase mAppDatabase;

    @SuppressWarnings("deprecation")
    public DrugLookupCacheDaoTest() {
        helper = new MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),
                AppDatabase.class.getCanonicalName(),
                new FrameworkSQLiteOpenHelperFactory());
    }

    @Before
    public void init() {
        mAppDatabase = createAppDb();
    }

    @After
    public void cleanup() {
        deleteAppDb();
    }

    private AppDatabase createAppDb() {
        return Room.databaseBuilder(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                AppDatabase.class,
                TEST_DB)
                .addMigrations(DbMigration.getAll())
                .addTypeConverter(new LinkedHashSetConverter(null))
                .build();
    }

    private void deleteAppDb() {
        InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(TEST_DB);
    }

    private DrugLookupCache insertCacheEntry(String ndc11, String name,
                                             long lastLookedUpAtMillis) {
        DrugLookupCache drugLookupCache = new DrugLookupCache();
        drugLookupCache.ndc11 = ndc11;
        drugLookupCache.name = name;
        drugLookupCache.strength = "500 MG";
        drugLookupCache.lastLookedUpDateTime = new Date(lastLookedUpAtMillis);
        mAppDatabase.drugLookupCacheDao().upsert(drugLookupCache);
        return drugLookupCache;
    }

    @Test
    public void upsert_insertsAndReplacesByNdc11() {
        DrugLookupCacheDao drugLookupCacheDao = mAppDatabase.drugLookupCacheDao();

        DrugLookupCache inserted = insertCacheEntry("00093714698",
                "amoxicillin 500 MG Oral Capsule", 1000);
        DrugLookupCache found = drugLookupCacheDao.findByNdc11("00093714698");
        assertNotNull(found);
        assertEquals(inserted.ndc11, found.ndc11);
        assertEquals(inserted.name, found.name);
        assertEquals(inserted.strength, found.strength);
        assertEquals(inserted.lastLookedUpDateTime, found.lastLookedUpDateTime);

        // a second upsert with the same package code replaces the first row
        insertCacheEntry("00093714698", "amoxicillin 500 MG Oral Capsule (updated)", 2000);
        DrugLookupCache replaced = drugLookupCacheDao.findByNdc11("00093714698");
        assertNotNull(replaced);
        assertEquals("amoxicillin 500 MG Oral Capsule (updated)", replaced.name);
        assertEquals(2000, replaced.lastLookedUpDateTime.getTime());
    }

    @Test
    public void findByNdc11_nullAndUnknownInput() {
        DrugLookupCacheDao drugLookupCacheDao = mAppDatabase.drugLookupCacheDao();

        // unknown package code returns null
        assertNull(drugLookupCacheDao.findByNdc11("99999999999"));
    }

    @Test
    public void deleteOlderThan_removesOnlyEntriesPurgedBeforeCutoff() {
        DrugLookupCacheDao drugLookupCacheDao = mAppDatabase.drugLookupCacheDao();

        insertCacheEntry("00093714698", "amoxicillin 500 MG Oral Capsule", 1000);
        insertCacheEntry("00937014698", "azithromycin 250 MG Oral Tablet", 2000);
        insertCacheEntry("00937146908", "azithromycin 500 MG Oral Tablet", 3000);

        // entries looked up before the cutoff are purged, newer entries stay
        drugLookupCacheDao.deleteOlderThan(2000);

        assertNull(drugLookupCacheDao.findByNdc11("00093714698"));
        DrugLookupCache newer = drugLookupCacheDao.findByNdc11("00937014698");
        assertNotNull(newer);
        assertEquals(2000, newer.lastLookedUpDateTime.getTime());
        DrugLookupCache newest = drugLookupCacheDao.findByNdc11("00937146908");
        assertNotNull(newest);
        assertEquals(3000, newest.lastLookedUpDateTime.getTime());
    }
}
