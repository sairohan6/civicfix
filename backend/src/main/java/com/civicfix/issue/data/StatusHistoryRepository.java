package com.civicfix.issue.data;

import com.civicfix.issue.domain.StatusHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StatusHistoryRepository extends JpaRepository<StatusHistory, Long> {

    List<StatusHistory> findByIssueIdOrderByCreatedAtAscIdAsc(Long issueId);
}
