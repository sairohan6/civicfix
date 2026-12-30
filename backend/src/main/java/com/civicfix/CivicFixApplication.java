package com.civicfix;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CivicFixApplication {

    public static void main(String[] args) {
        // The JDBC driver sends the JVM's zone to PostgreSQL, which rejects legacy names such as the
        // "Asia/Calcutta" that Windows reports. All stored times are UTC anyway.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(CivicFixApplication.class, args);
    }
}
