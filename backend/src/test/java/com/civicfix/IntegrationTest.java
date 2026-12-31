package com.civicfix;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/** Whole application against real PostGIS. One shared context, so the container starts once. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
    "civicfix.auth.jwt-secret=" + IntegrationTest.JWT_SECRET,
    "civicfix.media.directory=target/test-uploads/${test.process:1}",
    "civicfix.escalation.cron=-", // tests run this job themselves
    "civicfix.remember.slower-than=1h" // tests want the numbers of this moment
})
@AutoConfigureMockMvc
@Import({TestInfrastructure.class, ReportTestClient.class, IssueJourney.class})
public @interface IntegrationTest {

    String JWT_SECRET = "test-only-secret-test-only-secret-0123";
}
