package com.civicfix.workforce;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import com.civicfix.ReportTestClient.Result;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class CatalogApiTest {

    private static final String DEPARTMENTS = "/api/v1/admin/departments";
    private static final String CATEGORIES = "/api/v1/admin/categories";

    @Autowired
    ReportTestClient client;

    @Autowired
    JdbcClient jdbc;

    private final String name = "Test " + UUID.randomUUID().toString().substring(0, 8);
    private long superAdmin;

    @BeforeEach
    void setUp() {
        superAdmin = client.staff("SUPER_ADMIN", null);
    }

    /** Other tests count the departments and categories. */
    @AfterEach
    void cleanUp() {
        client.clearMap();
        jdbc.sql("""
                update civic_issue set category_id = (select min(id) from category),
                  department_id = (select min(id) from department)
                where category_id in (select id from category where name like 'Test %')
                """).update();
        jdbc.sql("delete from category where name like 'Test %'").update();
        jdbc.sql("delete from department where name like 'Test %'").update();
    }

    @Test
    void aSuperAdminAddsAndRenamesADepartment() {
        Result added = client.post(superAdmin, DEPARTMENTS, department(name));
        assertThat(added.status()).isEqualTo(201);
        int id = added.read("$.id");

        assertThat(client.put(superAdmin, DEPARTMENTS + "/" + id, department(name + " two")).status()).isEqualTo(200);
        assertThat(client.get(superAdmin, DEPARTMENTS).<List<String>>read("$[*].name")).contains(name + " two");
        // Its own name in different letters is fine, somebody else's is not.
        assertThat(client.put(superAdmin, DEPARTMENTS + "/" + id, department(name.toUpperCase())).status()).isEqualTo(200);
        assertThat(client.post(superAdmin, DEPARTMENTS, department("sanitation")).<String>read("$.errors.name"))
                .contains("already used");
        jdbc.sql("delete from department where id = ?").param(id).update();
    }

    @Test
    void aNewCategoryIsUsedByTheNextReport() {
        long sanitation = client.departmentOf(client.category("Uncollected"));
        int id = client.post(superAdmin, CATEGORIES, category(name, sanitation, 40, 10, "0.25")).read("$.id");
        assertThat(client.get(null, "/api/v1/categories").<List<String>>read("$[*].name")).contains(name);

        long issue = client.report(client.citizen(), id, 17.3, 78.3).issueId();
        assertThat(hoursAllowed(issue)).isEqualTo(10);

        long water = client.departmentOf(client.category("Water leak"));
        assertThat(client.put(superAdmin, CATEGORIES + "/" + id, category(name, water, 40, 99, "0.25")).status())
                .isEqualTo(200);
        assertThat(hoursAllowed(issue)).isEqualTo(10); // An existing issue keeps its deadline and department.
        assertThat(jdbc.sql("select department_id from civic_issue where id = ?").param(issue)
                .query(Long.class).single()).isEqualTo(sanitation);
        assertThat(client.get(superAdmin, CATEGORIES).<List<Integer>>read("$[?(@.id == " + id + ")].slaHours"))
                .containsExactly(99);
    }

    @ParameterizedTest
    @CsvSource({
        "duplicateRadiusM, 4, 10, 0.5", "duplicateRadiusM, 501, 10, 0.5", "slaHours, 20, 0, 0.5",
        "safetyWeight, 20, 10, 1.01", "safetyWeight, 20, 10, 0.123", "departmentId, 20, 10, 0.5"})
    void impossibleValuesAreExplained(String field, int radius, int hours, String safety) {
        long department = field.equals("departmentId") ? 999_999 : client.departmentOf(client.category("Pothole"));
        Result refused = client.post(superAdmin, CATEGORIES, category(name, department, radius, hours, safety));
        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.<String>read("$.errors." + field)).isNotBlank();
    }

    @Test
    void nobodyElseChangesTheCatalogue() {
        long roads = client.departmentOf(client.category("Pothole"));
        for (long person : new long[] {client.citizen(), client.staff("WORKER", roads), client.staff("DEPT_ADMIN", roads)}) {
            assertThat(client.post(person, DEPARTMENTS, department(name)).status()).isEqualTo(403);
            assertThat(client.put(person, DEPARTMENTS + "/" + roads, department(name)).status()).isEqualTo(403);
            assertThat(client.get(person, CATEGORIES).status()).isEqualTo(403);
            assertThat(client.post(person, CATEGORIES, category(name, roads, 20, 10, "0.5")).status()).isEqualTo(403);
            assertThat(client.put(person, CATEGORIES + "/1", category(name, roads, 20, 10, "0.5")).status()).isEqualTo(403);
        }
    }

    private int hoursAllowed(long issue) {
        return jdbc.sql("select round(extract(epoch from due_at - created_at) / 3600) from civic_issue where id = ?")
                .param(issue).query(Integer.class).single();
    }

    private static String department(String name) {
        return "{\"name\":\"" + name + "\"}";
    }

    private static String category(String name, long department, int radius, int hours, String safety) {
        return "{\"name\":\"%s\",\"departmentId\":%d,\"duplicateRadiusM\":%d,\"slaHours\":%d,\"safetyWeight\":%s}"
                .formatted(name, department, radius, hours, safety);
    }
}
