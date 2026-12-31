package com.civicfix.issue.domain;

import static com.civicfix.issue.domain.IssueStatus.ASSIGNED;
import static com.civicfix.issue.domain.IssueStatus.IN_PROGRESS;
import static com.civicfix.issue.domain.IssueStatus.REJECTED;
import static com.civicfix.issue.domain.IssueStatus.REPORTED;
import static com.civicfix.issue.domain.IssueStatus.RESOLVED;
import static com.civicfix.issue.domain.IssueStatus.UNDER_REVIEW;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Every action in every status. The expected table is written out here, separately from the code. */
class IssueActionTest {

    private static final Map<IssueAction, Set<IssueStatus>> ALLOWED = Map.of(
            IssueAction.REVIEW, Set.of(REPORTED, UNDER_REVIEW, REJECTED),
            IssueAction.REJECT, Set.of(UNDER_REVIEW),
            IssueAction.ASSIGN, Set.of(UNDER_REVIEW, ASSIGNED, IN_PROGRESS),
            IssueAction.TRANSFER, Set.of(REPORTED, UNDER_REVIEW, ASSIGNED, IN_PROGRESS),
            IssueAction.MERGE, Set.of(REPORTED, UNDER_REVIEW, ASSIGNED, IN_PROGRESS),
            IssueAction.START, Set.of(ASSIGNED),
            IssueAction.RESOLVE, Set.of(IN_PROGRESS),
            IssueAction.VERIFY, Set.of(RESOLVED),
            IssueAction.DISPUTE, Set.of(RESOLVED),
            IssueAction.EXPIRE, Set.of(RESOLVED));

    @ParameterizedTest(name = "{0} from {1}")
    @MethodSource("everyCombination")
    void onlyListedTransitionsAreAllowed(IssueAction action, IssueStatus status) {
        boolean expected = ALLOWED.get(action).contains(status);
        assertThat(action.allowedFrom(status)).isEqualTo(expected);
        assertThat(IssueAction.allowedFor(action.actor(), status).contains(action)).isEqualTo(expected);
    }

    @Test
    void eachActionLeadsToOneStatus() {
        assertThat(IssueAction.REVIEW.to()).isEqualTo(UNDER_REVIEW);
        assertThat(IssueAction.REJECT.to()).isEqualTo(REJECTED);
        assertThat(IssueAction.ASSIGN.to()).isEqualTo(ASSIGNED);
        assertThat(IssueAction.TRANSFER.to()).isEqualTo(UNDER_REVIEW);
        assertThat(IssueAction.MERGE.to()).isEqualTo(IssueStatus.CLOSED);
        assertThat(IssueAction.START.to()).isEqualTo(IN_PROGRESS);
        assertThat(IssueAction.RESOLVE.to()).isEqualTo(RESOLVED);
        assertThat(IssueAction.VERIFY.to()).isEqualTo(IssueStatus.CLOSED);
        assertThat(IssueAction.DISPUTE.to()).isEqualTo(UNDER_REVIEW);
        assertThat(IssueAction.EXPIRE.to()).isEqualTo(IssueStatus.CLOSED);
    }

    static Stream<Arguments> everyCombination() {
        return Arrays.stream(IssueAction.values())
                .flatMap(a -> Arrays.stream(IssueStatus.values()).map(s -> Arguments.of(a, s)));
    }
}
