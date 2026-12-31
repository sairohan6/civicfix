package com.civicfix.verification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VoteCountTest {

    @ParameterizedTest(name = "{0} of {1}")
    @CsvSource({
        "0,0,false", "0,1,false", "1,1,true", "1,2,false", "2,2,true", "1,3,false", "2,3,true",
        "2,4,false", "3,4,true", "10,20,false", "11,20,true"
    })
    void aMajorityIsMoreThanHalf(int confirmed, int voters, boolean majority) {
        assertThat(new VoteCount(confirmed, voters, Instant.EPOCH).isMajority()).isEqualTo(majority);
    }
}
