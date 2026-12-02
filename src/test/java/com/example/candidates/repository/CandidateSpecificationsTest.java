package com.example.candidates.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CandidateSpecificationsTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "java       | java",
        "100%       | 100\\%",
        "first_last | first\\_last",
        "a\\b       | a\\\\b",
    })
    void escapeLikeNeutralizesWildcards(String input, String expected) {
        assertThat(CandidateSpecifications.escapeLike(input)).isEqualTo(expected);
    }
}
