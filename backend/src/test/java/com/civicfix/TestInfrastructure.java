package com.civicfix;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
class TestInfrastructure {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        // Same image as in the compose files.
        return new PostgreSQLContainer(
                DockerImageName.parse("postgis/postgis:18-3.7").asCompatibleSubstituteFor("postgres"));
    }

    @Bean
    @Primary
    MutableClock testClock() {
        return new MutableClock();
    }
}
