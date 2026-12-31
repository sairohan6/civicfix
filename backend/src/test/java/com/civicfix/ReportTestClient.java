package com.civicfix;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Sends reports through the real API and reads what the database holds afterwards. */
@TestComponent
public class ReportTestClient {

    public record Result(int status, String body) {
        public <T> T read(String path) {
            return JsonPath.read(body, path);
        }

        public long issueId() {
            return ((Number) read("$.issueId")).longValue();
        }

        public List<Long> candidateIds() {
            return this.<List<Number>>read("$.candidates[*].id").stream().map(Number::longValue).toList();
        }
    }

    private final MockMvc mvc;
    private final JdbcClient jdbc;

    ReportTestClient(MockMvc mvc, JdbcClient jdbc) {
        this.mvc = mvc;
        this.jdbc = jdbc;
    }

    public Result report(long userId, long categoryId, double lat, double lng) {
        return send(userId, categoryId, lat, lng, null, List.of());
    }

    public Result reportHavingSeen(long userId, long categoryId, double lat, double lng, List<Long> seen) {
        return send(userId, categoryId, lat, lng, null, seen);
    }

    public Result join(long userId, long categoryId, double lat, double lng, long issueId) {
        return send(userId, categoryId, lat, lng, issueId, List.of());
    }

    private Result send(long userId, long categoryId, double lat, double lng, Long join, List<Long> seen) {
        var request = multipart("/api/v1/reports")
                .file(new MockMultipartFile("photos", "a.jpg", "image/jpeg", TestPhotos.jpeg()));
        request.header("Idempotency-Key", UUID.randomUUID())
                .param("categoryId", "" + categoryId).param("description", "Something here needs fixing")
                .param("latitude", "" + lat).param("longitude", "" + lng);
        if (join != null) {
            request.param("joinIssueId", "" + join);
        }
        seen.forEach(id -> request.param("seenIssueIds", "" + id));
        request.with(jwt().jwt(j -> j.subject("" + userId)));
        try {
            var response = mvc.perform(request).andReturn().getResponse();
            return new Result(response.getStatus(), response.getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public Result get(Long userId, String path) {
        var request = MockMvcRequestBuilders.get(path.replace("#", "{hash}"), path.contains("#") ? new Object[] {"#"} : new Object[0]);
        if (userId != null) {
            request.with(jwt().jwt(j -> j.subject("" + userId)));
        }
        try {
            var response = mvc.perform(request).andReturn().getResponse();
            return new Result(response.getStatus(), response.getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public Result post(long userId, String path, String json) {
        var request = MockMvcRequestBuilders.post(path).contentType("application/json").content(json)
                .with(jwt().jwt(j -> j.subject("" + userId)));
        try {
            var response = mvc.perform(request).andReturn().getResponse();
            return new Result(response.getStatus(), response.getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public Result put(long userId, String path, String json) {
        try {
            var response = mvc.perform(MockMvcRequestBuilders.put(path).contentType("application/json").content(json)
                    .with(jwt().jwt(j -> j.subject("" + userId)))).andReturn().getResponse();
            return new Result(response.getStatus(), response.getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** A multipart form with this many photos and pairs of field names and values. */
    public Result form(long userId, String path, int photos, Object... fields) {
        var request = multipart(path);
        for (int i = 0; i < photos; i++) {
            request.file(new MockMultipartFile("photos", "a.jpg", "image/jpeg", TestPhotos.jpeg()));
        }
        for (int i = 0; i < fields.length; i += 2) {
            request.param(fields[i].toString(), fields[i + 1].toString());
        }
        request.with(jwt().jwt(j -> j.subject("" + userId)));
        try {
            var response = mvc.perform(request).andReturn().getResponse();
            return new Result(response.getStatus(), response.getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Null department for a super admin. */
    public long staff(String role, Long departmentId) {
        long id = citizen();
        jdbc.sql("update app_user set role = ?, department_id = ?, full_name = ? where id = ?")
                .params(java.util.Arrays.asList(role, departmentId, role + " " + id, id)).update();
        return id;
    }

    public long departmentOf(long categoryId) {
        return jdbc.sql("select department_id from category where id = ?").param(categoryId)
                .query(Long.class).single();
    }

    public String email(long userId) {
        return jdbc.sql("select email from app_user where id = ?").param(userId).query(String.class).single();
    }

    public long citizen() {
        return jdbc.sql("""
                insert into app_user (email, password_hash, full_name, role)
                values (?, 'x', 'Private Name', 'CITIZEN') returning id
                """).param(UUID.randomUUID() + "@example.com").query(Long.class).single();
    }

    public long category(String prefix) {
        return jdbc.sql("select id from category where name like ? || '%'").param(prefix).query(Long.class).single();
    }

    /** Takes every existing issue out of the way, so a test starts with an empty map. */
    public void clearMap() {
        jdbc.sql("update civic_issue set status = 'REJECTED', closure_reason = null, merged_into_id = null, priority_score = 0").update();
    }

    public void setStatus(long issueId, String status, String closureReason, Long mergedInto) {
        jdbc.sql("update civic_issue set status = ?, closure_reason = ?, merged_into_id = ? where id = ?")
                .params(java.util.Arrays.asList(status, closureReason, mergedInto, issueId)).update();
    }

    public long openIssues() {
        return jdbc.sql("select count(*) from civic_issue where status = 'REPORTED'").query(Long.class).single();
    }

    public long reports() {
        return jdbc.sql("select count(*) from report").query(Long.class).single();
    }
}
