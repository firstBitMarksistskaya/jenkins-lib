package ru.pulsar.jenkins.library.steps;

import groovy.lang.Closure;
import hudson.FilePath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.configuration.ConfigurationReader;
import ru.pulsar.jenkins.library.configuration.JobConfiguration;
import ru.pulsar.jenkins.library.utils.EnvUtils;
import ru.pulsar.jenkins.library.utils.FileUtils;
import ru.pulsar.jenkins.library.utils.TestUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EdtXmxTest {

    private static final String RING = "2021.3.4:x86_64";
    private static final String EDT_CLI = "2024.1.0:x86_64";

    private IStepExecutor steps;
    private EnvUtils env;
    private List<String> activeEnv;
    /** Окружение, действовавшее при запуске каждой команды EDT. */
    private List<List<String>> commandsEnv;

    @BeforeEach
    void setUp() {
        steps = TestUtils.getMockedStepExecutor();
        env = new EnvUtils();
        activeEnv = List.of();
        commandsEnv = new ArrayList<>();

        when(steps.env()).thenReturn(env);
        when(steps.withEnv(anyList(), any(Closure.class))).thenAnswer(invocation -> {
            activeEnv = invocation.getArgument(0);
            try {
                return invocation.<Closure<?>>getArgument(1).call();
            } finally {
                activeEnv = List.of();
            }
        });
        when(steps.catchError(any(Closure.class)))
                .thenAnswer(invocation -> invocation.<Closure<?>>getArgument(0).call());
        when(steps.cmd(anyString())).thenAnswer(invocation -> commandsEnv.add(activeEnv));
        when(steps.ringCommand(anyString())).thenAnswer(invocation -> commandsEnv.add(activeEnv));

        TestUtils.setupMockedContext(steps);
    }

    @Test
    void xmxIsAppliedToAllCommands() {
        for (String version : new String[]{RING, EDT_CLI}) {
            commandsEnv.clear();

            runAllSteps(version, "8g");

            // выгрузка конфигурации и расширения, загрузка, валидация
            assertThat(commandsEnv)
                    .as("версия '%s'", version)
                    .hasSize(4)
                    .containsOnly(List.of("_JAVA_OPTIONS=-Xmx8g"));
        }
    }

    @Test
    void xmxIsAppendedToExistingJavaOptions() {
        env._JAVA_OPTIONS = "-Dfoo=bar -Xmx1g";

        runAllSteps(EDT_CLI, "4096m");

        assertThat(commandsEnv).hasSize(4).containsOnly(List.of("_JAVA_OPTIONS=-Dfoo=bar -Xmx1g -Xmx4096m"));
    }

    @Test
    void environmentIsNotChangedByDefault() {
        env._JAVA_OPTIONS = "-Xmx1g";

        for (String xmx : new String[]{"", "  "}) {
            commandsEnv.clear();

            runAllSteps(RING, xmx);

            assertThat(commandsEnv).hasSize(4).containsOnly(List.of());
        }
        verify(steps, never()).withEnv(anyList(), any(Closure.class));
    }

    @Test
    void incorrectXmxThrows() {
        for (String xmx : new String[]{"8", "0g", "8gb", "-Xmx8g", "8g -Dfoo=bar", "много"}) {
            assertThatThrownBy(() -> runAllSteps(EDT_CLI, xmx))
                    .as("значение '%s'", xmx)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("edtXmx: '" + xmx + "'");
        }
        assertThat(commandsEnv).isEmpty();
    }

    private void runAllSteps(String edtVersion, String xmx) {
        try (MockedStatic<FileUtils> fu = Mockito.mockStatic(FileUtils.class)) {
            fu.when(() -> FileUtils.getFilePath(anyString()))
                    .thenReturn(new FilePath(new File("build/edt-test")));

            new EdtToDesignerFormatTransformation(config(edtVersion, xmx, "edt")).run();
            new DesignerToEdtFormatTransformation(config(edtVersion, xmx, "designer")).run();
            new EdtValidate(config(edtVersion, xmx, "designer")).run();
        }
    }

    private static JobConfiguration config(String edtVersion, String xmx, String sourceFormat) {
        return ConfigurationReader.create("{"
                + "\"edtVersion\": \"" + edtVersion + "\","
                + "\"edtXmx\": \"" + xmx + "\","
                + "\"sourceFormat\": \"" + sourceFormat + "\","
                + "\"stages\": {\"edtValidate\": true},"
                + "\"initInfobase\": {\"extensions\": ["
                + "{\"name\": \"ext\", \"initMethod\": \"fromSource\", \"path\": \"src/cfe/ext\"}]}"
                + "}");
    }
}
