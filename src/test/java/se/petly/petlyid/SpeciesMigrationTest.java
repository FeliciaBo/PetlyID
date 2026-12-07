package se.petly.petlyid;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V5 turns the old free-text species into the fixed choices. Runs the real migrations on
 * its own empty PostgreSQL (a second Testcontainers database, separate from the one the
 * other tests share): up to V4, insert old-style rows, then V5.
 */
class SpeciesMigrationTest {

    @Test
    void oldFreeTextIsMappedAndNothingTypedIsLost() {
        DriverManagerDataSource db = new DriverManagerDataSource(
                "jdbc:tc:postgresql:17:///species_migration?TC_DAEMON=true", "test", "test");
        Flyway.configure().dataSource(db).target("4").load().migrate();

        JdbcTemplate jdbc = new JdbcTemplate(db);
        insert(jdbc, "DOG00001", "Hund", null);
        insert(jdbc, "CAT00001", " cat ", "Ragdoll");
        insert(jdbc, "HRS00001", "Häst", null);
        insert(jdbc, "RBT00001", "kanin", null);
        insert(jdbc, "OTH00001", "Parrot", null);
        insert(jdbc, "OTH00002", "Parrot", "Macaw");
        insert(jdbc, "NONE0001", null, null);

        Flyway.configure().dataSource(db).load().migrate();

        assertThat(row(jdbc, "DOG00001")).containsEntry("species", "DOG");
        assertThat(row(jdbc, "CAT00001")).containsEntry("species", "CAT").containsEntry("breed", "Ragdoll");
        assertThat(row(jdbc, "HRS00001")).containsEntry("species", "HORSE");
        assertThat(row(jdbc, "RBT00001")).containsEntry("species", "RABBIT");
        // Unknown text becomes OTHER; the text moves to the empty breed field...
        assertThat(row(jdbc, "OTH00001")).containsEntry("species", "OTHER").containsEntry("breed", "Parrot");
        // ...but never overwrites a breed the owner already typed.
        assertThat(row(jdbc, "OTH00002")).containsEntry("species", "OTHER").containsEntry("breed", "Macaw");
        assertThat(row(jdbc, "NONE0001")).containsEntry("species", null);
    }

    private static void insert(JdbcTemplate jdbc, String code, String species, String breed) {
        jdbc.update("insert into pet (code, species, breed, created_at, updated_at) "
                + "values (?, ?, ?, current_timestamp, current_timestamp)", code, species, breed);
    }

    private static Map<String, Object> row(JdbcTemplate jdbc, String code) {
        return jdbc.queryForMap("select species, breed from pet where code = ?", code);
    }
}
