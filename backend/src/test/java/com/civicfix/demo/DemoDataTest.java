package com.civicfix.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

/** Has its own application and container, because the demo needs an empty database. */
@IntegrationTest
@TestPropertySource(properties = {"civicfix.demo.enabled=true", "civicfix.demo.password=only-for-this-test"})
class DemoDataTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    ReportTestClient client;

    @Autowired
    DemoData demo;

    @Test
    void thereIsAnAccountForEveryRoleAndAnIssueInEveryStatus() {
        assertThat(texts("select distinct role from app_user where email in "
                + "('citizen@civicfix.demo', 'worker@civicfix.demo', 'admin@civicfix.demo', 'super@civicfix.demo')")).hasSize(4);
        assertThat(texts("select distinct status from civic_issue")).hasSize(7);
        assertThat(texts("select distinct closure_reason from civic_issue where closure_reason is not null"))
                .containsExactlyInAnyOrder("CITIZEN_VERIFIED", "UNVERIFIED");
        assertThat(jdbc.sql("select count(*) from civic_issue where closed_at < resolved_at or resolved_at < created_at or closed_at > now()")
                .query(Long.class).single()).isZero();

        long citizen = person("citizen@civicfix.demo");
        assertThat(client.get(citizen, "/api/v1/reports/mine?size=50").<List<String>>read("$.items[*].status"))
                .contains("RESOLVED", "CLOSED", "REJECTED");
        assertThat(client.get(person("worker@civicfix.demo"), "/api/v1/worker/tasks").<List<Object>>read("$")).isNotEmpty();
        int photo = client.get(citizen, "/api/v1/reports/mine").read("$.items[0].photoIds[0]");
        assertThat(client.get(citizen, "/api/v1/images/" + photo).status()).isEqualTo(200);
    }

    @Test
    void itNeverTouchesADatabaseThatIsInUse() {
        long before = jdbc.sql("select count(*) from civic_issue").query(Long.class).single();
        demo.run(null);
        assertThat(jdbc.sql("select count(*) from civic_issue").query(Long.class).single()).isEqualTo(before);
    }

    private long person(String email) {
        return jdbc.sql("select id from app_user where email = ?").param(email).query(Long.class).single();
    }

    private List<String> texts(String sql) {
        return jdbc.sql(sql).query(String.class).list();
    }
}
