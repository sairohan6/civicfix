package com.civicfix.verification.domain;

import java.util.List;

/**
 * What a reporter sees when asked whether the problem is fixed.
 *
 * @param myAnswer null until this person has answered
 */
public record FixToJudge(
        int round, List<Long> afterPhotoIds, Boolean myAnswer, boolean mayAnswer, VoteCount votes) {}
