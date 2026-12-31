package com.civicfix.issue.data;

import com.civicfix.issue.domain.Escalation;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EscalationRepository extends JpaRepository<Escalation, Long> {

    /** Returns 1 if this is the first time, and 0 if it was already recorded, by anyone. */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into escalation (issue_id, round, level, reason, created_at)
            values (:issueId, :round, :level, :reason, :now)
            on conflict (issue_id, round, level, reason) do nothing
            """)
    int insertIfNew(long issueId, int round, int level, String reason, Instant now);

    List<Escalation> findByIssueIdOrderByCreatedAtAscIdAsc(Long issueId);

    /** Only escalations about the current deadline. Earlier ones are history. */
    @Query("""
            select e.issueId as issueId, max(e.level) as level from Escalation e
            join CivicIssue i on i.id = e.issueId and i.reopenCount = e.round
            where e.issueId in :issueIds group by e.issueId
            """)
    List<LevelRow> findCurrentLevels(Collection<Long> issueIds);

    interface LevelRow {
        Long getIssueId();
        Integer getLevel();
    }
}
