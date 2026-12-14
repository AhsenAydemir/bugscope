package com.bugscope.integration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Uygulamanin tum parcalari (Spring context) hatasiz ayaga kalkiyor mu? */
class BugscopeApplicationIT extends IntegrationTestBase {

    @Test
    void uygulamaAyagaKalkarVeDemoVerilerYuklenir() {
        assertThat(userRepository.findByUsername("admin")).isPresent();
        assertThat(userRepository.findByUsername("developer")).isPresent();
        assertThat(userRepository.findByUsername("tester")).isPresent();
        assertThat(bugRepository.count()).isGreaterThanOrEqualTo(4);
    }
}
