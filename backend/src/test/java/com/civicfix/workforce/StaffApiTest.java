package com.civicfix.workforce;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import com.civicfix.ReportTestClient.Result;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class StaffApiTest {

    @Autowired
    ReportTestClient client;

    @Autowired
    JdbcClient jdbc;

    private long roads;
    private long water;
    private long citizen;
    private long admin;
    private long superAdmin;

    @BeforeEach
    void setUp() {
        roads = client.departmentOf(client.category("Pothole"));
        water = client.departmentOf(client.category("Water leak"));
        citizen = client.citizen();
        admin = client.staff("DEPT_ADMIN", roads);
        superAdmin = client.staff("SUPER_ADMIN", null);
    }

    @Test
    void aSuperAdminAppointsAdminsAndWorkersAndCanUndoIt() {
        assertThat(setRole(superAdmin, citizen, "DEPT_ADMIN", water).status()).isEqualTo(204);
        assertThat(role(citizen)).isEqualTo("DEPT_ADMIN");
        assertThat(setRole(superAdmin, citizen, "WORKER", roads).status()).isEqualTo(204);
        assertThat(role(citizen)).isEqualTo("WORKER");
        assertThat(setRole(superAdmin, citizen, "CITIZEN", null).status()).isEqualTo(204);
        assertThat(role(citizen)).isEqualTo("CITIZEN");
    }

    @Test
    void aDepartmentAdminManagesOnlyTheirOwnWorkers() {
        assertThat(setRole(admin, citizen, "WORKER", water).status()).isEqualTo(403);
        assertThat(setRole(admin, citizen, "DEPT_ADMIN", roads).status()).isEqualTo(403);
        assertThat(setRole(admin, citizen, "WORKER", roads).status()).isEqualTo(204);
        assertThat(setRole(admin, citizen, "CITIZEN", null).status()).isEqualTo(204);

        long elsewhere = client.staff("WORKER", water);
        long colleague = client.staff("DEPT_ADMIN", roads);
        assertThat(setRole(admin, elsewhere, "WORKER", roads).status()).isEqualTo(403);
        assertThat(setRole(admin, colleague, "CITIZEN", null).status()).isEqualTo(403);
        assertThat(role(elsewhere)).isEqualTo("WORKER");
    }

    @Test
    void nobodyMakesOrChangesASuperAdmin() {
        long second = client.staff("SUPER_ADMIN", null);
        assertThat(setRole(superAdmin, citizen, "SUPER_ADMIN", null).status()).isEqualTo(403);
        assertThat(setRole(superAdmin, second, "CITIZEN", null).status()).isEqualTo(403);
        assertThat(setRole(superAdmin, superAdmin, "CITIZEN", null).status()).isEqualTo(403);
    }

    @Test
    void citizensAndWorkersManageNobody() {
        long worker = client.staff("WORKER", roads);
        for (long person : new long[] {citizen, worker}) {
            assertThat(setRole(person, citizen, "WORKER", roads).status()).isEqualTo(403);
            assertThat(client.get(person, "/api/v1/admin/users").status()).isEqualTo(403);
            assertThat(client.get(person, "/api/v1/admin/departments").status()).isEqualTo(403);
        }
        assertThat(client.get(null, "/api/v1/admin/users").status()).isEqualTo(401);
    }

    @Test
    void theListNeverShowsCitizensAndStaysInsideTheDepartment() {
        long own = client.staff("WORKER", roads);
        long elsewhere = client.staff("WORKER", water);

        List<Integer> seen = client.get(admin, "/api/v1/admin/users").read("$[*].id");
        assertThat(seen).contains((int) own, (int) admin).doesNotContain((int) elsewhere, (int) citizen);
        List<Integer> all = client.get(superAdmin, "/api/v1/admin/users").read("$[*].id");
        assertThat(all).contains((int) own, (int) elsewhere).doesNotContain((int) citizen);
    }

    @Test
    void aWorkerWithTasksKeepsTheirRole() {
        long worker = client.staff("WORKER", roads);
        long issue = client.report(citizen, client.category("Pothole"), 40 + Math.random(), 10).issueId();
        jdbc.sql("insert into assignment (issue_id, worker_id, assigned_by) values (?, ?, ?)")
                .params(issue, worker, admin).update();

        assertThat(setRole(admin, worker, "CITIZEN", null).status()).isEqualTo(409);
        assertThat(role(worker)).isEqualTo("WORKER");
    }

    @Test
    void onlyASuperAdminDisablesAccountsAndFindsThemAgain() {
        assertThat(setEnabled(superAdmin, citizen, false).status()).isEqualTo(204);
        assertThat(client.get(superAdmin, "/api/v1/admin/users").<List<Boolean>>read("$[?(@.id == " + citizen + ")].enabled"))
                .containsExactly(false);
        assertThat(client.get(admin, "/api/v1/admin/users").<List<Integer>>read("$[*].id")).doesNotContain((int) citizen);
        assertThat(setEnabled(superAdmin, citizen, true).status()).isEqualTo(204);
        assertThat(jdbc.sql("select enabled from app_user where id = ?").param(citizen).query(Boolean.class).single()).isTrue();

        long worker = client.staff("WORKER", roads);
        for (long person : new long[] {citizen, worker, admin}) {
            assertThat(setEnabled(person, worker, false).status()).isEqualTo(403);
        }
        assertThat(setEnabled(superAdmin, superAdmin, false).status()).isEqualTo(403);
        assertThat(setEnabled(superAdmin, client.staff("SUPER_ADMIN", null), false).status()).isEqualTo(403);
    }

    private Result setEnabled(long by, long person, boolean enabled) {
        return client.post(by, "/api/v1/admin/users/enabled",
                "{\"email\":\"" + client.email(person) + "\",\"enabled\":" + enabled + "}");
    }

    @Test
    void mistakesAreExplained() {
        assertThat(post(superAdmin, "nobody@example.com", "WORKER", roads).<String>read("$.errors.email"))
                .contains("register first");
        assertThat(setRole(superAdmin, citizen, "WORKER", null).<String>read("$.errors.departmentId"))
                .isEqualTo("Choose a department.");
        assertThat(setRole(superAdmin, citizen, "WORKER", Long.MAX_VALUE).status()).isEqualTo(400);
        assertThat(setRole(superAdmin, citizen, "KING", null).status()).isEqualTo(400);
    }

    private Result setRole(long by, long person, String role, Long department) {
        return post(by, client.email(person).toUpperCase(), role, department);
    }

    private Result post(long by, String email, String role, Long department) {
        return client.post(by, "/api/v1/admin/users/role",
                "{\"email\":\"" + email + "\",\"role\":\"" + role + "\",\"departmentId\":" + department + "}");
    }

    private String role(long user) {
        return jdbc.sql("select role from app_user where id = ?").param(user).query(String.class).single();
    }
}
