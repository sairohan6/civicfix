package com.civicfix.issue.data;

import com.civicfix.issue.domain.CivicIssue;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CivicIssueRepository extends JpaRepository<CivicIssue, Long> {

    @Query("select i from CivicIssue i join fetch i.category where i.id in :ids")
    List<CivicIssue> findWithCategory(Collection<Long> ids);
}
