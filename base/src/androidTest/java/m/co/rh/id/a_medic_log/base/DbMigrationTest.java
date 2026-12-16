package m.co.rh.id.a_medic_log.base;

import androidx.room.Room;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;

import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import m.co.rh.id.a_medic_log.base.room.DbMigration;
import m.co.rh.id.a_medic_log.base.room.converter.LinkedHashSetConverter;

@RunWith(AndroidJUnit4.class)
public class DbMigrationTest {
    private static final String TEST_DB = DbMigrationTest.class.getName()
            + "-migration-test";

    @Rule
    public MigrationTestHelper helper;

    @SuppressWarnings("deprecation")
    public DbMigrationTest() {
        helper = new MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),
                AppDatabase.class.getCanonicalName(),
                new FrameworkSQLiteOpenHelperFactory());
    }

    @Test
    public void migrateAll() throws IOException {
        // Create earliest version of the database.
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 1);
        db.close();

        // Open latest version of the database. Room will validate the schema
        // once all migrations execute.
        AppDatabase appDb = Room.databaseBuilder(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                AppDatabase.class,
                TEST_DB)
                .addMigrations(DbMigration.getAll())
                .addTypeConverter(new LinkedHashSetConverter(null))
                .build();
        appDb.getOpenHelper().getWritableDatabase();
        appDb.close();
    }

    @Test
    public void migrate5To6() throws IOException {
        // Create version 5 of the database with a medicine and a reminder row.
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 5);
        db.execSQL("INSERT INTO `medicine` (`note_id`, `name`, `description`, " +
                "`created_date_time`, `updated_date_time`) " +
                "VALUES (NULL, 'test medicine', NULL, 1000, 1000)");
        db.execSQL("INSERT INTO `medicine_reminder` (`medicine_id`, `start_date_time`, " +
                "`reminder_enabled`, `message`, `reminder_days`, " +
                "`created_date_time`, `updated_date_time`) " +
                "VALUES (1, 1000, 1, 'test message', '[]', 2000, 2000)");
        db.close();

        // Run the 5 to 6 migration, Room validates the resulting schema.
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(TEST_DB, 6, true,
                DbMigration.MIGRATION_5_6);
        // pre-existing reminders are treated as if they were enabled at creation
        Cursor cursor = migrated.query("SELECT `last_enabled_date_time`, `last_disabled_date_time` " +
                "FROM `medicine_reminder` WHERE `id` = 1");
        assertTrue(cursor.moveToFirst());
        assertEquals(2000, cursor.getLong(0));
        assertTrue(cursor.isNull(1));
        cursor.close();
        // the unique composite index makes occurrence generation idempotent
        migrated.execSQL("INSERT INTO `medicine_dose_occurrence` (`reminder_id`, `medicine_id`, " +
                "`scheduled_date_time`, `created_date_time`) VALUES (1, 1, 5000, 5000)");
        try {
            migrated.execSQL("INSERT INTO `medicine_dose_occurrence` (`reminder_id`, `medicine_id`, " +
                    "`scheduled_date_time`, `created_date_time`) VALUES (1, 1, 5000, 5000)");
            fail("expected unique constraint violation on (reminder_id, scheduled_date_time)");
        } catch (SQLiteConstraintException e) {
            // expected, the same expected dose cannot be recorded twice
        }
        migrated.close();
    }

    @Test
    public void migrate6To7() throws IOException {
        // Create version 6 of the database with a medicine row.
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 6);
        db.execSQL("INSERT INTO `medicine` (`note_id`, `name`, `description`, " +
                "`created_date_time`, `updated_date_time`) " +
                "VALUES (NULL, 'test medicine', NULL, 1000, 1000)");
        db.close();

        // Run the 6 to 7 migration, Room validates the resulting schema.
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(TEST_DB, 7, true,
                DbMigration.MIGRATION_6_7);
        // the new image_file_name column exists and holds NULL for pre-existing rows
        Cursor cursor = migrated.query("SELECT `image_file_name` FROM `medicine` WHERE `id` = 1");
        assertTrue(cursor.moveToFirst());
        assertTrue(cursor.isNull(0));
        cursor.close();
        // an image reference can be written through the new column
        migrated.execSQL("INSERT INTO `medicine` (`note_id`, `name`, `description`, " +
                "`image_file_name`, `created_date_time`, `updated_date_time`) " +
                "VALUES (NULL, 'image medicine', NULL, 'image.jpg', 2000, 2000)");
        Cursor imageCursor = migrated.query("SELECT `image_file_name` FROM `medicine` WHERE `id` = 2");
        assertTrue(imageCursor.moveToFirst());
        assertEquals("image.jpg", imageCursor.getString(0));
        imageCursor.close();
        migrated.close();
    }

    @Test
    public void migrate7To8() throws IOException {
        // Create version 7 of the database.
        SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 7);
        db.close();

        // Run the 7 to 8 migration, Room validates the resulting schema.
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(TEST_DB, 8, true,
                DbMigration.MIGRATION_7_8);
        // a lookup result can be written through the new table and read back
        migrated.execSQL("INSERT INTO `drug_lookup_cache` (`ndc11`, `name`, `strength`, " +
                "`last_looked_up_date_time`) VALUES ('00093714698', " +
                "'amoxicillin 500 MG Oral Capsule', '500 MG', 3000)");
        Cursor cursor = migrated.query("SELECT `name`, `strength`, `last_looked_up_date_time` " +
                "FROM `drug_lookup_cache` WHERE `ndc11` = '00093714698'");
        assertTrue(cursor.moveToFirst());
        assertEquals("amoxicillin 500 MG Oral Capsule", cursor.getString(0));
        assertEquals("500 MG", cursor.getString(1));
        assertEquals(3000, cursor.getLong(2));
        cursor.close();
        migrated.close();
    }
}
