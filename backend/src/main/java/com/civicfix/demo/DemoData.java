package com.civicfix.demo;

import com.civicfix.demo.DemoPictures.Scene;
import com.civicfix.issue.domain.PriorityService;
import com.civicfix.media.domain.ImageService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Invented issues around Hyderabad and one account for each role, to try the app on your own computer.
 * Off unless DEMO_DATA=true. It only ever fills an empty database, and there is no default password.
 *
 * <p>It writes rows directly, because the services rightly refuse to create a past.
 */
@Component
@ConditionalOnProperty(name = "civicfix.demo.enabled", havingValue = "true")
class DemoData implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoData.class);

    private record Kind(long id, long department, int slaHours, Scene scene, List<String> descriptions) {}

    private record Person(long id, long department) {}

    private static final Map<String, Scene> SCENES = Map.of(
            "Pothole or damaged road", Scene.POTHOLE, "Fallen tree or branch", Scene.TREE,
            "Broken street light", Scene.LIGHT, "Exposed or damaged wiring", Scene.WIRE,
            "Uncollected garbage", Scene.GARBAGE, "Water leak", Scene.LEAK, "Blocked drain or sewage", Scene.DRAIN);

    private static final Map<Scene, List<String>> TEXTS = Map.of(
            Scene.POTHOLE, List.of("Deep pothole in the left lane. Two-wheelers swerve around it.",
                    "The road surface has broken open near the bus stop.", "Large hole that fills with water when it rains."),
            Scene.TREE, List.of("A big branch fell on the footpath after the storm.", "A tree is lying across half of the road."),
            Scene.LIGHT, List.of("The street light has been off for a week. The lane is very dark.",
                    "Three lights in a row are not working.", "The light flickers and goes out after a few minutes."),
            Scene.WIRE, List.of("A cable hangs low over the footpath.", "The cover of the junction box is missing and wires are visible."),
            Scene.GARBAGE, List.of("The bin is overflowing and bags are lying on the road.",
                    "Garbage has not been collected for five days.", "Waste is dumped on the empty plot and smells bad."),
            Scene.LEAK, List.of("Water is leaking from the main pipe and runs along the road.",
                    "Clean water has been leaking here since morning."),
            Scene.DRAIN, List.of("The drain is blocked and dirty water stands on the road.",
                    "Sewage comes up from the manhole when it rains."));

    /** Busy places, as latitude and longitude. */
    private static final double[][] PLACES = {
        {17.3616, 78.4747}, {17.3850, 78.4867}, {17.4126, 78.4482}, {17.4399, 78.4983}, {17.4435, 78.3772},
        {17.4948, 78.3996}, {17.4062, 78.5519}, {17.3457, 78.5522}, {17.4239, 78.4738}, {17.4483, 78.3915},
        {17.3984, 78.5583}, {17.3713, 78.5030}, {17.4569, 78.5012}, {17.4156, 78.4347}, {17.3910, 78.4400}};

    private final JdbcClient jdbc;
    private final ImageService images;
    private final PriorityService priorities;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final String password;
    private final Random random = new Random(7);

    DemoData(
            JdbcClient jdbc,
            ImageService images,
            PriorityService priorities,
            PasswordEncoder passwords,
            TransactionTemplate transaction,
            Clock clock,
            @Value("${civicfix.demo.password}") String password) {
        this.jdbc = jdbc;
        this.images = images;
        this.priorities = priorities;
        this.passwords = passwords;
        this.transaction = transaction;
        this.clock = clock;
        this.password = password;
        if (password.length() < 8) {
            throw new IllegalArgumentException("DEMO_DATA needs a DEMO_PASSWORD of at least 8 characters");
        }
    }

    @Override
    public void run(ApplicationArguments args) {
        if (jdbc.sql("select exists (select 1 from app_user) or exists (select 1 from civic_issue)")
                .query(Boolean.class).single()) {
            log.info("Demo data skipped, because the database is not empty");
            return;
        }
        transaction.executeWithoutResult(tx -> fill());
        priorities.recalculateOpen();
        log.info("Demo data created. Sign in as citizen, worker, admin or super @civicfix.demo with DEMO_PASSWORD");
    }

    private void fill() {
        String hash = passwords.encode(password);
        String nobody = passwords.encode(UUID.randomUUID().toString());
        List<Kind> kinds = jdbc.sql("select id, name, department_id, sla_hours from category order by id")
                .query((row, n) -> new Kind(row.getLong(1), row.getLong(3), row.getInt(4),
                        SCENES.get(row.getString(2)), TEXTS.get(SCENES.get(row.getString(2))))).list();
        long roads = kinds.getFirst().department();

        user("super@civicfix.demo", "Demo Super Admin", "SUPER_ADMIN", null, hash);
        long demoCitizen = user("citizen@civicfix.demo", "Demo Citizen", "CITIZEN", null, hash);
        Map<Long, Person> admins = new HashMap<>();
        Map<Long, List<Person>> workers = new HashMap<>();
        for (long department : kinds.stream().map(Kind::department).distinct().toList()) {
            boolean main = department == roads;
            admins.put(department, new Person(user(main ? "admin@civicfix.demo" : "admin" + department + "@civicfix.demo",
                    main ? "Demo Admin" : "Admin " + department, "DEPT_ADMIN", department, main ? hash : nobody), department));
            List<Person> team = new ArrayList<>();
            team.add(new Person(user(main ? "worker@civicfix.demo" : "worker" + department + "@civicfix.demo",
                    main ? "Demo Worker" : "Worker " + department, "WORKER", department, main ? hash : nobody), department));
            team.add(new Person(user("worker" + department + "b@civicfix.demo", "Worker " + department + " B",
                    "WORKER", department, nobody), department));
            workers.put(department, team);
        }
        List<Long> citizens = new ArrayList<>(List.of(demoCitizen));
        for (int i = 1; i <= 14; i++) {
            citizens.add(user("neighbour" + i + "@civicfix.demo", "Neighbour " + i, "CITIZEN", null, nobody));
        }

        // The demo citizen reported the first of each outcome, and the demo worker has the first tasks.
        String[] outcomes = {"RESOLVED", "REPORTED", "UNDER_REVIEW", "ASSIGNED", "IN_PROGRESS", "VERIFIED", "UNVERIFIED",
            "REJECTED", "REOPENED"};
        List<Kind> ofRoads = kinds.stream().filter(kind -> kind.department() == roads).toList();
        int number = 0;
        for (String outcome : outcomes) {
            create(outcome, ofRoads.get(number % ofRoads.size()), number++, citizens, admins, workers, true);
        }
        for (int i = 0; i < 81; i++) {
            String outcome = i % 9 < 6 ? "VERIFIED" : i % 9 == 6 ? "UNVERIFIED" : outcomes[(i / 9 + i) % outcomes.length];
            create(outcome, kinds.get(i % kinds.size()), number++, citizens, admins, workers, false);
        }
    }

    private void create(String outcome, Kind kind, int number, List<Long> citizens, Map<Long, Person> admins,
            Map<Long, List<Person>> workers, boolean forDemoUsers) {
        boolean closed = outcome.endsWith("VERIFIED");
        double daysAgo = closed ? 8 + random.nextDouble() * 70
                : Math.max(6, kind.slaHours() * (0.1 + random.nextDouble() * 1.3)) / 24;
        Instant created = clock.instant().minus(minutes(daysAgo * 24 * 60));
        double[] place = PLACES[number % PLACES.length];
        double lat = place[0] + (random.nextDouble() - 0.5) * 0.02;
        double lng = place[1] + (random.nextDouble() - 0.5) * 0.02;
        long admin = admins.get(kind.department()).id();
        long worker = workers.get(kind.department()).get(forDemoUsers ? 0 : random.nextInt(2)).id();
        double repairHours = kind.slaHours() * (0.3 + random.nextDouble() * 0.9);
        Instant resolved = closed ? created.plus(minutes(repairHours * 60)) : clock.instant().minus(minutes(90));
        Instant finished = outcome.equals("VERIFIED") ? resolved.plus(minutes(600 + random.nextInt(2000)))
                : resolved.plus(Duration.ofDays(7));
        if (finished.isAfter(clock.instant())) {
            finished = clock.instant().minus(minutes(30));
        }

        boolean repaired = closed || outcome.equals("RESOLVED");
        String status = closed ? "CLOSED" : outcome.equals("REOPENED") ? "UNDER_REVIEW" : outcome;
        String reason = outcome.equals("VERIFIED") ? "CITIZEN_VERIFIED" : closed ? "UNVERIFIED" : null;
        boolean reopened = outcome.equals("REOPENED");
        long issue = jdbc.sql("""
                insert into civic_issue (category_id, department_id, location, status, closure_reason, severity,
                  resolution_round, reopen_count, due_at, resolved_at, closed_at, created_at)
                values (?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?, ?, ?, ?, ?, ?, ?, ?, ?) returning id
                """)
                .params(Arrays.asList(kind.id(), kind.department(), lng, lat, status, reason,
                        status.equals("REPORTED") ? 2 : 1 + random.nextInt(4), repaired || reopened ? 1 : 0, reopened ? 1 : 0,
                        at(created.plus(Duration.ofHours(kind.slaHours()))), repaired ? at(resolved) : null,
                        closed ? at(finished) : null, at(created)))
                .query(Long.class).single();

        List<Long> reporters = new ArrayList<>();
        reporters.add(forDemoUsers ? citizens.getFirst() : citizens.get(1 + random.nextInt(citizens.size() - 1)));
        for (int i = random.nextInt(4); i > 0; i--) {
            long another = citizens.get(1 + random.nextInt(citizens.size() - 1));
            if (!reporters.contains(another)) {
                reporters.add(another);
            }
        }
        boolean approved = !outcome.equals("REPORTED") && !outcome.equals("REJECTED");
        for (int i = 0; i < reporters.size(); i++) {
            Instant when = created.plus(minutes(i * 37));
            long report = jdbc.sql("""
                    insert into report (issue_id, reporter_id, description, location, gps_accuracy_m, idempotency_key, created_at)
                    values (?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, 12, ?, ?) returning id
                    """)
                    .params(Arrays.asList(issue, reporters.get(i), kind.descriptions().get(i % kind.descriptions().size()),
                            lng, lat, UUID.randomUUID(), at(when)))
                    .query(Long.class).single();
            if (i < 2) {
                photo(issue, report, reporters.get(i), "REPORT", null, approved, kind.scene(), false, number * 10L + i, when);
            }
        }

        step(issue, null, "REPORTED", reporters.getFirst(), null, created);
        if (outcome.equals("REPORTED")) {
            return;
        }
        Instant reviewed = created.plus(minutes(60));
        step(issue, "REPORTED", "UNDER_REVIEW", admin, null, reviewed);
        if (outcome.equals("UNDER_REVIEW")) {
            return;
        }
        if (outcome.equals("REJECTED")) {
            step(issue, "UNDER_REVIEW", "REJECTED", admin, "This is inside a private compound, which the city does not maintain.",
                    reviewed.plus(minutes(10)));
            return;
        }
        Instant assigned = reviewed.plus(minutes(20));
        step(issue, "UNDER_REVIEW", "ASSIGNED", admin, null, assigned);
        jdbc.sql("insert into assignment (issue_id, worker_id, assigned_by, assigned_at, ended_at) values (?, ?, ?, ?, ?)")
                .params(Arrays.asList(issue, worker, admin, at(assigned), repaired || reopened ? at(resolved) : null)).update();
        if (outcome.equals("ASSIGNED")) {
            return;
        }
        step(issue, "ASSIGNED", "IN_PROGRESS", worker, null, assigned.plus(minutes(30)));
        if (outcome.equals("IN_PROGRESS")) {
            return;
        }
        step(issue, "IN_PROGRESS", "RESOLVED", worker, null, resolved);
        photo(issue, null, worker, "AFTER", 1, true, kind.scene(), !reopened, number * 10L, resolved);
        if (outcome.equals("VERIFIED")) {
            for (long person : reporters.subList(0, reporters.size() / 2 + 1)) {
                vote(issue, person, true, null, finished);
            }
            step(issue, "RESOLVED", "CLOSED", reporters.getFirst(), null, finished);
        } else if (closed) {
            step(issue, "RESOLVED", "CLOSED", null, "Not enough people confirmed the repair in time.", finished);
        } else if (reopened) {
            Instant disputed = resolved.plus(minutes(40));
            vote(issue, reporters.getFirst(), false, "I went to look. The problem is still there.", disputed);
            photo(issue, null, reporters.getFirst(), "DISPUTE", 1, false, kind.scene(), false, number * 10L + 5, disputed);
            step(issue, "RESOLVED", "UNDER_REVIEW", reporters.getFirst(),
                    "A reporter says it is not fixed. The issue is open again.", disputed);
        }
    }

    private long user(String email, String name, String role, Long department, String hash) {
        return jdbc.sql("""
                insert into app_user (email, password_hash, full_name, role, department_id, created_at)
                values (?, ?, ?, ?, ?, ?) returning id
                """).params(Arrays.asList(email, hash, name, role, department, at(clock.instant())))
                .query(Long.class).single();
    }

    private void step(long issue, String from, String to, Long actor, String note, Instant when) {
        jdbc.sql("insert into status_history (issue_id, from_status, to_status, actor_id, note, created_at) values (?, ?, ?, ?, ?, ?)")
                .params(Arrays.asList(issue, from, to, actor, note, at(when))).update();
    }

    private void vote(long issue, long person, boolean confirmed, String comment, Instant when) {
        jdbc.sql("""
                insert into verification (issue_id, citizen_id, resolution_round, confirmed, comment, created_at)
                values (?, ?, 1, ?, ?, ?)
                """).params(Arrays.asList(issue, person, confirmed, comment, at(when))).update();
    }

    private void photo(long issue, Long report, long by, String kind, Integer round, boolean approved,
            Scene scene, boolean repaired, long seed, Instant when) {
        String key = images.store(List.of(DemoPictures.draw(scene, repaired, seed))).getFirst();
        jdbc.sql("""
                insert into image (issue_id, report_id, uploaded_by, kind, storage_key, is_public, resolution_round, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """).params(Arrays.asList(issue, report, by, kind, key, approved, round, at(when))).update();
    }

    private static Duration minutes(double minutes) {
        return Duration.ofSeconds(Math.round(minutes * 60));
    }

    private static java.time.OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
