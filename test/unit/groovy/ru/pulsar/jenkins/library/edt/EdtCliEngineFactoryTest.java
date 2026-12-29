package ru.pulsar.jenkins.library.edt;

import org.junit.jupiter.api.Test;
import ru.pulsar.jenkins.library.configuration.ConfigurationReader;
import ru.pulsar.jenkins.library.utils.TestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EdtCliEngineFactoryTest {

    @Test
    void emptyVersionUsesEdtCli() {
        for (String version : new String[]{null, "", "  "}) {
            assertThat(EdtCliEngineFactory.getEngine(version))
                    .as("версия '%s'", version)
                    .isInstanceOf(NativeEdtCliConverter.class);
        }
    }

    @Test
    void defaultConfigurationUsesEdtCli() {
        TestUtils.setupMockedContext();
        String version = ConfigurationReader.create().getEdtVersion();

        assertThat(EdtCliEngineFactory.getEngine(version)).isInstanceOf(NativeEdtCliConverter.class);
    }

    @Test
    void versionBefore2024UsesRing() {
        for (String version : new String[]{"2021.3.4:x86_64", "2023.3.6:x86_64", "2023.3", "2023"}) {
            assertThat(EdtCliEngineFactory.getEngine(version))
                    .as("версия '%s'", version)
                    .isInstanceOf(RingConverter.class);
        }
    }

    @Test
    void versionSince2024UsesEdtCli() {
        for (String version : new String[]{"2024.1.0:x86_64", "2024.2.6:x86_64", "2025.1.0:x86_64", "2024.1", "2024"}) {
            assertThat(EdtCliEngineFactory.getEngine(version))
                    .as("версия '%s'", version)
                    .isInstanceOf(NativeEdtCliConverter.class);
        }
    }

    @Test
    void incorrectVersionThrows() {
        for (String version : new String[]{"abc", "edt@2024.1.0", "x86_64"}) {
            assertThatThrownBy(() -> EdtCliEngineFactory.getEngine(version))
                    .as("версия '%s'", version)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Некорректный формат версии EDT: " + version);
        }
    }
}
