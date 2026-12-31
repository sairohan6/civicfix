package com.civicfix.issue.domain;

import static com.civicfix.issue.domain.IssueStatus.ASSIGNED;
import static com.civicfix.issue.domain.IssueStatus.IN_PROGRESS;
import static com.civicfix.issue.domain.IssueStatus.REJECTED;
import static com.civicfix.issue.domain.IssueStatus.REPORTED;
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
            IssueAction.ASSIGN, Set.of(UNDER_REVIEW, ASSIGNED),
            IssueAction.MERGE, Set.of(REPORTED, UNDER_REVIEW, ASSIGNED, IN_PROGRESS));

    @ParameterizedTest(name = "{0} from {1}")
    @MethodSource("everyCombination")
    void onlyListedTransitionsAreAllowed(IssueAction action, IssueStatus status) {
        boolean expected = ALLOWED.get(action).contains(status);
        assertThat(action.allowedFrom(status)).isEqualTo(expected);
        assertThat(IssueAction.allowedIn(status).contains(action)).isEqualTo(expected);
    }

    @Test
    void eachActionLeadsToOneStatus() {
        assertThat(IssueAction.REVIEW.to()).isEqualTo(UNDER_REVIEW);
        assertThat(IssueAction.REJECT.to()).isEqualTo(REJECTED);
        assertThat(IssueAction.ASSIGN.to()).isEqualTo(ASSIGNED);
        assertThat(IssueAction.MERGE.to()).isEqualTo(IssueStatus.CLOSED);
    }

    static Stream<Arguments> everyCombination() {
        return Arrays.stream(IssueAction.values())
                .flatMap(a -> Arrays.stream(IssueStatus.values()).map(s -> Arguments.of(a, s)));
    }
}
