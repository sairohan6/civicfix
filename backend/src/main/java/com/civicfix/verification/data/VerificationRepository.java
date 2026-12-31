package com.civicfix.verification.data;

import com.civicfix.verification.domain.Verification;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationRepository extends JpaRepository<Verification, Long> {

    List<Verification> findByIssueIdAndResolutionRound(Long issueId, int round);

    List<Verification> findByIssueIdAndConfirmedFalseOrderByCreatedAtDescIdDesc(Long issueId);
}
