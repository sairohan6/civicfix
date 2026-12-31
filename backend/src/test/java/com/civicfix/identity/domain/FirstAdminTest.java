package com.civicfix.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.civicfix.IntegrationTest;
import com.civicfix.ReportTestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class FirstAdminTest {

    @Autowired
    FirstAdmin firstAdmin;

    @Autowired
    ReportTestClient client;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void noSuperAdminYet() {
        jdbc.sql("update app_user set role = 'CITIZEN' where role = 'SUPER_ADMIN'").update();
    }

    @Test
    void promotesTheNamedAccountAndOnlyTheFirst() {
        long owner = client.citizen();
        long other = client.citizen();

        assertThat(firstAdmin.promote(" " + client.email(owner).toUpperCase() + " ")).isTrue();
        assertThat(firstAdmin.promote(client.email(other))).isFalse();

        assertThat(role(owner)).isEqualTo("SUPER_ADMIN");
        assertThat(role(other)).isEqualTo("CITIZEN");
    }

    @Test
    void createsNoAccountAndDoesNothingWhenEmpty() {
        long accounts = accounts();
        assertThat(firstAdmin.promote("")).isFalse();
        assertThat(firstAdmin.promote("nobody@example.com")).isFalse();
        assertThat(accounts()).isEqualTo(accounts);
    }

    @Test
    void aDisabledAccountIsNotPromoted() {
        long gone = client.citizen();
        jdbc.sql("update app_user set enabled = false where id = ?").param(gone).update();
        assertThat(firstAdmin.promote(client.email(gone))).isFalse();
    }

    private String role(long user) {
        return jdbc.sql("select role from app_user where id = ?").param(user).query(String.class).single();
    }

    private long accounts() {
        return jdbc.sql("select count(*) from app_user").query(Long.class).single();
    }
}
