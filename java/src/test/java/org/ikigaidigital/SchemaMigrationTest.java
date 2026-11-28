package org.ikigaidigital;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** The names are compared case-sensitively: the README's camelCase must survive in the database. */
@SpringBootTest
@ActiveProfiles("test")
class SchemaMigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Test
    void theOnlyTablesAreTheTwoFromTheReadmeAndFlywaysHistory() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class);

        assertThat(tables).containsExactlyInAnyOrder("timeDeposits", "withdrawals", "flyway_schema_history");
    }

    @Test
    void timeDepositsHasTheReadmeColumnsAllRequired() {
        assertThat(columnsOf("timeDeposits")).containsExactly(
                "id INTEGER required identity BY DEFAULT",
                "planType CHARACTER VARYING(50) required",
                "days INTEGER required",
                "balance NUMERIC(19,2) required");
    }

    @Test
    void withdrawalsHasTheReadmeColumnsAllRequired() {
        assertThat(columnsOf("withdrawals")).containsExactly(
                "id INTEGER required identity BY DEFAULT",
                "timeDepositId INTEGER required",
                "amount NUMERIC(19,2) required",
                "date DATE required");
    }

    @Test
    void idIsThePrimaryKeyOfBothTables() throws SQLException {
        assertThat(metadata((db) -> db.getPrimaryKeys(null, "public", "timeDeposits"), "COLUMN_NAME"))
                .containsExactly("id");
        assertThat(metadata((db) -> db.getPrimaryKeys(null, "public", "withdrawals"), "COLUMN_NAME"))
                .containsExactly("id");
    }

    @Test
    void everyWithdrawalReferencesATimeDeposit() throws SQLException {
        assertThat(metadata((db) -> db.getImportedKeys(null, "public", "withdrawals"),
                "FKCOLUMN_NAME", "PKTABLE_NAME", "PKCOLUMN_NAME"))
                .containsExactly("timeDepositId timeDeposits id");
    }

    @Test
    void withdrawalsAreIndexedByTimeDepositId() throws SQLException {
        // matched by name because H2 also creates an index of its own for the foreign key
        assertThat(metadata((db) -> db.getIndexInfo(null, "public", "withdrawals", false, false),
                "INDEX_NAME", "COLUMN_NAME", "NON_UNIQUE"))
                .filteredOn(row -> row.startsWith("withdrawals_timeDepositId_idx "))
                // one column, and not unique: a deposit can have many withdrawals
                .containsExactly("withdrawals_timeDepositId_idx timeDepositId TRUE");
    }

    private List<String> columnsOf(String table) {
        return jdbcTemplate.query("""
                        SELECT column_name, data_type, character_maximum_length, numeric_precision, numeric_scale,
                               is_nullable, is_identity, identity_generation
                        FROM information_schema.columns
                        WHERE table_schema = 'public' AND table_name = ?
                        ORDER BY ordinal_position""",
                (row, index) -> {
                    // H2 in this mode reports type names in lower case; only names must match the case exactly
                    String type = row.getString("data_type").toUpperCase(Locale.ROOT);
                    if (type.equals("CHARACTER VARYING")) {
                        type += "(" + row.getInt("character_maximum_length") + ")";
                    } else if (type.equals("NUMERIC")) {
                        type += "(" + row.getInt("numeric_precision") + "," + row.getInt("numeric_scale") + ")";
                    }
                    return row.getString("column_name") + " " + type
                            + (row.getString("is_nullable").equals("NO") ? " required" : " optional")
                            + (row.getString("is_identity").equals("YES")
                                    ? " identity " + row.getString("identity_generation") : "");
                },
                table);
    }

    private interface MetadataQuery {
        ResultSet run(DatabaseMetaData metadata) throws SQLException;
    }

    private List<String> metadata(MetadataQuery query, String... columns) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             ResultSet rows = query.run(connection.getMetaData())) {
            List<String> result = new ArrayList<>();
            while (rows.next()) {
                List<String> values = new ArrayList<>();
                for (String column : columns) {
                    values.add(rows.getString(column));
                }
                result.add(String.join(" ", values));
            }
            return result;
        }
    }
}
