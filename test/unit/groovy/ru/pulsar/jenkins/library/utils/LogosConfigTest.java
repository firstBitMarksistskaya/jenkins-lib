package ru.pulsar.jenkins.library.utils;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LogosConfigTest {

    @Test
    void toEnv_returns_empty_list_when_config_is_null() {
        assertThat(LogosConfig.toEnv(null)).isEmpty();
    }

    @Test
    void toEnv_returns_empty_list_when_config_is_blank() {
        assertThat(LogosConfig.toEnv("")).isEmpty();
        assertThat(LogosConfig.toEnv("  ")).isEmpty();
    }

    @Test
    void toEnv_returns_variable_when_config_is_filled() {

        // given
        String logosConfig = "logger.rootLogger=DEBUG";

        // when
        // then
        assertThat(LogosConfig.toEnv(logosConfig))
                .containsExactly("LOGOS_CONFIG=logger.rootLogger=DEBUG");
    }
}
