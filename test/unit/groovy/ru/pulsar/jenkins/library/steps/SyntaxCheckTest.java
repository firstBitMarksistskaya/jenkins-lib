package ru.pulsar.jenkins.library.steps;

import groovy.lang.Closure;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.configuration.ConfigurationReader;
import ru.pulsar.jenkins.library.utils.TestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SyntaxCheckTest {

    private static final String VRUNNER_SETTINGS = "./tools/vrunner.json";

    private IStepExecutor steps;

    @BeforeEach
    void setUp() {
        steps = TestUtils.getMockedStepExecutor();
        when(steps.withEnv(anyList(), any(Closure.class)))
                .thenAnswer(invocation -> {
                    Closure<?> body = invocation.getArgument(1);
                    return body.call();
                });
        when(steps.cmd(any(), eq(true))).thenReturn(0);
        TestUtils.setupMockedContext(steps);
    }

    @Test
    void runPassesCheckModesWhenVrunnerSettingsHaveNoMode() {
        setVrunnerSettings("{\"syntax-check\": {\"--groupbymetadata\": true}}");

        assertThat(runAndGetCommand()).contains(" --mode -Server");
    }

    @Test
    void runDoesNotPassCheckModesWhenVrunnerSettingsHaveMode() {
        setVrunnerSettings("{\"syntax-check\": {\"--mode\": [\"-ThinClient\"]}}");

        assertThat(runAndGetCommand()).contains("syntax-check").doesNotContain("--mode");
    }

    private void setVrunnerSettings(String content) {
        doReturn(true).when(steps).fileExists(VRUNNER_SETTINGS);
        doReturn(content).when(steps).readFile(VRUNNER_SETTINGS);
    }

    private String runAndGetCommand() {
        String config = "{"
                + "\"stages\": {\"syntaxCheck\": true},"
                + "\"syntaxCheck\": {\"checkModes\": [\"-Server\"]}"
                + "}";

        new SyntaxCheck(ConfigurationReader.create(config)).run();

        ArgumentCaptor<String> command = ArgumentCaptor.forClass(String.class);
        verify(steps).cmd(command.capture(), eq(true));
        return command.getValue();
    }
}
