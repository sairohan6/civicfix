package com.civicfix.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.civicfix.IntegrationTest;
import com.civicfix.MutableClock;
import com.civicfix.TestPhotos;
import com.civicfix.media.domain.ImageService;
import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

@IntegrationTest
class ReportApiTest {

    private static final Path UPLOADS = Path.of("target/test-uploads", System.getProperty("test.process", "1"));
    private static final String DESCRIPTION = "Deep pothole near the main gate";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    @Autowired
    ImageService images;

    private final AtomicInteger places = new AtomicInteger();
    private long asha;
    private long ravi;
    private long pothole;

    @BeforeEach
    void setUp() {
        // Other tests' issues must not count as nearby.
        jdbc.sql("update civic_issue set status = 'REJECTED', closure_reason = null, merged_into_id = null").update();
        places.set(0);
        asha = createCitizen();
        ravi = createCitizen();
        pothole = jdbc.sql("select id from category where name like 'Pothole%'").query(Long.class).single();
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    @Test
    void categoriesArePublic() throws Exception {
        var response = mvc.perform(get("/api/v1/categories")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.<List<String>>json(response, "$[*].name")).contains("Pothole or damaged road").isSorted();
    }

    @Test
    void submittingCreatesTheIssueItsHistoryAndTheReport() throws Exception {
        var response = submit(asha, form(UUID.randomUUID()).param("gpsAccuracyM", "12.5"));

        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
        int issueId = json(response, "$.issueId");
        var issue = jdbc.sql("""
                select i.status, i.department_id = c.department_id as right_department,
                       extract(epoch from i.due_at - i.created_at) / 3600 = c.sla_hours as right_due_date,
                       ST_X(i.location::geometry) as x, ST_Y(i.location::geometry) as y
                from civic_issue i join category c on c.id = i.category_id where i.id = ?
                """).param(issueId).query().singleRow();
        assertThat(issue).containsEntry("status", "REPORTED").containsEntry("right_department", true)
                .containsEntry("right_due_date", true).containsEntry("x", 78.4867).containsEntry("y", 17.385);
        assertThat(jdbc.sql("select from_status, to_status, actor_id from status_history where issue_id = ?")
                .param(issueId).query().singleRow())
                .containsEntry("from_status", null).containsEntry("to_status", "REPORTED")
                .containsEntry("actor_id", asha);
        assertThat(jdbc.sql("select gps_accuracy_m from report where issue_id = ?")
                .param(issueId).query(Float.class).single()).isEqualTo(12.5f);
    }

    @Test
    void myReportsShowsOnlyMineNewestFirst() throws Exception {
        submit(asha, form(UUID.randomUUID()));
        clock.advance(Duration.ofMinutes(5));
        submit(asha, form(UUID.randomUUID(), "The second and newer problem", 2));
        submit(ravi, form(UUID.randomUUID()));

        var response = as(asha, "/api/v1/reports/mine");

        assertThat(this.<List<String>>json(response, "$.items[*].description"))
                .containsExactly("The second and newer problem", DESCRIPTION);
        assertThat(this.<List<Integer>>json(response, "$.items[0].photoIds")).hasSize(2);
        assertThat(this.<String>json(response, "$.items[0].status")).isEqualTo("REPORTED");
        assertThat(this.<String>json(response, "$.items[0].category")).isEqualTo("Pothole or damaged road");
        assertThat(this.<Integer>json(response, "$.totalItems")).isEqualTo(2);
    }

    @Test
    void myReportsPagesAndRefusesUnknownSortFields() throws Exception {
        for (int i = 0; i < 3; i++) {
            submit(asha, form(UUID.randomUUID()));
        }
        var second = as(asha, "/api/v1/reports/mine?page=1&size=2");

        assertThat(this.<List<Object>>json(second, "$.items")).hasSize(1);
        assertThat(this.<Integer>json(second, "$.totalPages")).isEqualTo(2);
        assertThat(this.<Integer>json(as(asha, "/api/v1/reports/mine?size=5000"), "$.size")).isEqualTo(100);
        assertThat(as(asha, "/api/v1/reports/mine?sort=reporterId").getStatus()).isEqualTo(400);
    }

    @Test
    void photoIsServedOnlyToItsUploader() throws Exception {
        submit(asha, form(UUID.randomUUID()));
        int photoId = json(as(asha, "/api/v1/reports/mine"), "$.items[0].photoIds[0]");

        var own = as(asha, "/api/v1/images/" + photoId);
        assertThat(own.getStatus()).isEqualTo(200);
        assertThat(own.getContentType()).isEqualTo("image/jpeg");
        assertThat(own.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(TestPhotos.decode(own.getContentAsByteArray()).getWidth()).isEqualTo(40);

        assertThat(as(ravi, "/api/v1/images/" + photoId).getStatus()).isEqualTo(404);
        assertThat(jdbc.sql("select is_public from image where id = ?").param(photoId)
                .query(Boolean.class).single()).isFalse();
    }

    @Test
    void signedOutVisitorsAreRefused() throws Exception {
        assertThat(mvc.perform(form(UUID.randomUUID())).andReturn().getResponse().getStatus()).isEqualTo(401);
        for (String path : List.of("/api/v1/reports/mine", "/api/v1/images/1")) {
            assertThat(mvc.perform(get(path)).andReturn().getResponse().getStatus()).isEqualTo(401);
        }
    }

    @Test
    void repeatingAKeyReturnsTheFirstReport() throws Exception {
        UUID key = UUID.randomUUID();
        var first = submit(asha, form(key));
        var second = submit(asha, form(key));

        assertThat(second.getStatus()).isEqualTo(201);
        assertThat(second.getContentAsString()).isEqualTo(first.getContentAsString());
        assertThat(reportCount(asha)).isEqualTo(1);
        // Keys belong to a user: someone else's equal key is a different report.
        assertThat(submit(ravi, form(key)).getContentAsString()).isNotEqualTo(first.getContentAsString());
    }

    @Test
    void simultaneousRepeatsOfOneKeyCreateOneReportAndOneIssue() throws Exception {
        UUID key = UUID.randomUUID();
        long issuesBefore = issueCount();
        int threads = 6;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<String> bodies = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await();
                    var response = submit(asha, samePlace(key));
                    return response.getStatus() + response.getContentAsString();
                }));
            }
            for (var future : futures) {
                bodies.add(future.get());
            }
        }

        assertThat(bodies.stream().distinct()).singleElement().asString().startsWith("201");
        assertThat(reportCount(asha)).isEqualTo(1);
        assertThat(issueCount()).isEqualTo(issuesBefore + 1);
    }

    @Test
    void invalidInputIsReportedByFieldAndStoresNothing() throws Exception {
        long issuesBefore = issueCount();
        var empty = submit(asha, multipart("/api/v1/reports").header("Idempotency-Key", UUID.randomUUID()));
        assertThat(empty.getStatus()).isEqualTo(400);
        assertThat(this.<java.util.Map<String, String>>json(empty, "$.errors"))
                .containsOnlyKeys("categoryId", "description", "latitude", "longitude", "photos");

        assertFieldError(form(UUID.randomUUID(), "\uD83D\uDEA7".repeat(5), 1), "description"); // 5 characters, not 10
        assertFieldError(form(UUID.randomUUID(), DESCRIPTION, 4), "photos");
        assertFieldError(form(UUID.randomUUID(), DESCRIPTION, 0)
                .file(new MockMultipartFile("photos", "a.jpg", "image/jpeg", "not a photo".getBytes())), "photos");
        assertFieldError(custom("999999", "17.385", "78.4867"), "categoryId");
        assertFieldError(custom("abc", "17.385", "78.4867"), "categoryId");
        assertFieldError(custom("" + pothole, "91", "78.4867"), "latitude");
        assertFieldError(custom("" + pothole, "NaN", "78.4867"), "latitude");
        assertFieldError(custom("" + pothole, "17.385", "-181"), "longitude");

        assertThat(submit(asha, withFields(multipart("/api/v1/reports"), DESCRIPTION, 1)).getStatus())
                .as("missing idempotency key").isEqualTo(400);
        assertThat(issueCount()).isEqualTo(issuesBefore);
    }

    @Test
    void submissionsPerHourAreLimited() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(submit(asha, form(UUID.randomUUID())).getStatus()).isEqualTo(201);
        }
        assertThat(submit(asha, form(UUID.randomUUID())).getStatus()).isEqualTo(429);
        assertThat(submit(ravi, form(UUID.randomUUID())).getStatus()).isEqualTo(201);

        clock.advance(Duration.ofMinutes(61));
        assertThat(submit(asha, form(UUID.randomUUID())).getStatus()).isEqualTo(201);
    }

    @Test
    void cleanupDeletesOnlyOldFilesThatNoRowUses() throws Exception {
        submit(asha, form(UUID.randomUUID()));
        String used = jdbc.sql("select storage_key from image where uploaded_by = ?").param(asha)
                .query(String.class).single();
        String orphan = images.store(List.of(TestPhotos.jpeg())).getFirst();
        Path unrelated = Files.writeString(UPLOADS.resolve("notes.txt"), "keep me");

        images.deleteOrphans();
        assertThat(UPLOADS.resolve(orphan)).as("too new to delete").exists();

        clock.advance(Duration.ofDays(2));
        images.deleteOrphans();
        assertThat(UPLOADS.resolve(orphan)).doesNotExist();
        assertThat(UPLOADS.resolve(used)).exists();
        assertThat(unrelated).exists();
    }

    private void assertFieldError(MockMultipartHttpServletRequestBuilder request, String field) throws Exception {
        var response = submit(asha, request);
        assertThat(response.getStatus()).as(field).isEqualTo(400);
        assertThat(this.<java.util.Map<String, String>>json(response, "$.errors")).containsOnlyKeys(field);
    }

    /** A true repeat: the same key and the same place. */
    private MockMultipartHttpServletRequestBuilder samePlace(UUID key) {
        return custom(String.valueOf(pothole), "17.385", "78.4867", key);
    }

    private MockMultipartHttpServletRequestBuilder form(UUID key) {
        return form(key, DESCRIPTION, 1);
    }

    private MockMultipartHttpServletRequestBuilder form(UUID key, String description, int photos) {
        var request = multipart("/api/v1/reports");
        request.header("Idempotency-Key", key);
        return withFields(request, description, photos);
    }

    private MockMultipartHttpServletRequestBuilder withFields(
            MockMultipartHttpServletRequestBuilder request, String description, int photos) {
        request.param("categoryId", String.valueOf(pothole)).param("description", description)
                .param("latitude", String.valueOf(17.385 + places.getAndIncrement() * 0.01))
                .param("longitude", "78.4867");
        for (int i = 0; i < photos; i++) {
            request.file(photo());
        }
        return request;
    }

    private MockMultipartHttpServletRequestBuilder custom(String categoryId, String latitude, String longitude) {
        return custom(categoryId, latitude, longitude, UUID.randomUUID());
    }

    private MockMultipartHttpServletRequestBuilder custom(
            String categoryId, String latitude, String longitude, UUID key) {
        var request = multipart("/api/v1/reports").file(photo());
        request.header("Idempotency-Key", key)
                .param("categoryId", categoryId).param("description", DESCRIPTION)
                .param("latitude", latitude).param("longitude", longitude);
        return request;
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("photos", "photo.jpg", "image/jpeg", TestPhotos.jpeg());
    }

    private MockHttpServletResponse submit(long userId, org.springframework.test.web.servlet.RequestBuilder request)
            throws Exception {
        var builder = (MockMultipartHttpServletRequestBuilder) request;
        builder.with(jwt().jwt(j -> j.subject(String.valueOf(userId))));
        return mvc.perform(builder).andReturn().getResponse();
    }

    private MockHttpServletResponse as(long userId, String path) throws Exception {
        return mvc.perform(get(path).with(jwt().jwt(j -> j.subject(String.valueOf(userId)))))
                .andReturn().getResponse();
    }

    private long createCitizen() {
        return jdbc.sql("""
                insert into app_user (email, password_hash, full_name, role)
                values (?, 'x', 'Test citizen', 'CITIZEN') returning id
                """).param(UUID.randomUUID() + "@example.com").query(Long.class).single();
    }

    private long reportCount(long userId) {
        return jdbc.sql("select count(*) from report where reporter_id = ?").param(userId).query(Long.class).single();
    }

    private long issueCount() {
        return jdbc.sql("select count(*) from civic_issue").query(Long.class).single();
    }

    private <T> T json(MockHttpServletResponse response, String path) throws Exception {
        return JsonPath.read(response.getContentAsString(), path);
    }
}
