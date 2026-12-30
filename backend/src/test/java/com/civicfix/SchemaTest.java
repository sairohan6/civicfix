package com.civicfix;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class SchemaTest {

    @Autowired
    JdbcClient jdbc;

    @Test
    void migrationCreatesEveryTable() {
        assertThat(jdbc.sql("select table_name from information_schema.tables where table_schema = 'public'")
                .query(String.class).list())
                .contains("department", "app_user", "refresh_token", "category", "civic_issue", "report",
                        "assignment", "image", "status_history", "verification", "escalation", "notification");
    }

    @Test
    void postgisMeasuresDistanceWithLongitudeFirst() {
        // One degree of latitude is about 110.6 km. Swapped coordinates would give a different length.
        Double metres = jdbc.sql("""
                select ST_Distance(ST_MakePoint(78.4, 17.0)::geography, ST_MakePoint(78.4, 18.0)::geography)
                """).query(Double.class).single();
        assertThat(metres).isBetween(110_000.0, 111_000.0);
    }

    @Test
    void workerMustBelongToADepartment() {
        assertThatThrownBy(() -> jdbc.sql("""
                insert into app_user (email, password_hash, full_name, role)
                values ('worker-without-department@example.com', 'x', 'W', 'WORKER')
                """).update()).isInstanceOf(DataIntegrityViolationException.class);
    }
}
