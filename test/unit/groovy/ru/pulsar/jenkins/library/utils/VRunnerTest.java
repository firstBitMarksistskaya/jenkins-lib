package ru.pulsar.jenkins.library.utils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.pulsar.jenkins.library.IStepExecutor;

import java.nio.file.NoSuchFileException;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

class VRunnerTest {

    @BeforeEach
    void setUp() {
        TestUtils.setupMockedContext();
    }

    @Test
    void readExitStatusFromFile_success() {

        // given
        String resource = Objects.requireNonNull(getClass()
                        .getClassLoader()
                        .getResource("exitStatus0"))
                        .getPath();

        // when
        Integer exitStatus = VRunner.readExitStatusFromFile(resource);
        // then
        assertThat(exitStatus).isEqualTo(0);

    }

    @Test
    void readExitStatusFromFile_failure() {

        // given
        String resource = Objects.requireNonNull(getClass()
                        .getClassLoader()
                        .getResource("exitStatus1"))
                        .getPath();

        // when
        Integer exitStatus = VRunner.readExitStatusFromFile(resource);
        // then
        assertThat(exitStatus).isEqualTo(1);

    }

    @Test
    void readExitStatusFromFile_does_not_exist() {

        // given
        String resource = "exitStatusDoesNotExist";

        // when
        Integer exitStatus = VRunner.readExitStatusFromFile(resource);
        // then
        assertThat(exitStatus).isEqualTo(1);

    }

    @Test
    void appendV8Version_appends_parameter() {

        // given
        String command = "vrunner xunit --ibconnection \"/F./build/ib\"";

        // when
        String result = VRunner.appendV8Version(command, "8.3.21.1644");

        // then
        assertThat(result).isEqualTo("vrunner xunit --ibconnection \"/F./build/ib\" --v8version 8.3.21.1644");
    }

    @Test
    void appendV8Version_returns_command_when_v8version_is_null() {

        // given
        String command = "vrunner xunit";

        // when
        String result = VRunner.appendV8Version(command, null);

        // then
        assertThat(result).isEqualTo(command);
    }

    @Test
    void appendV8Version_returns_command_when_v8version_is_blank() {

        // given
        String command = "vrunner xunit";

        // when
        String result = VRunner.appendV8Version(command, "  ");

        // then
        assertThat(result).isEqualTo(command);
    }

    @Test
    void appendV8Version_does_not_duplicate_parameter() {

        // given
        String command = "vrunner xunit --v8version 8.3.21.1644";

        // when
        String result = VRunner.appendV8Version(command, "8.3.25.1299");

        // then
        assertThat(result).isEqualTo(command);
    }

    @Test
    void configContainsCommandSetting_finds_setting_of_command_or_default() {
        assertThat(hasSyntaxCheckMode("{\"syntax-check\": {\"--mode\": [\"-Server\"]}}")).isTrue();
        assertThat(hasSyntaxCheckMode("{\"default\": {\"--mode\": \"-Server\"}}")).isTrue();
    }

    @Test
    void configContainsCommandSetting_ignores_other_commands_and_settings() {
        assertThat(hasSyntaxCheckMode("{\"session\": {\"--mode\": \"kill\"}}")).isFalse();
        assertThat(hasSyntaxCheckMode("{\"syntax-check\": {\"--groupbymetadata\": true}}")).isFalse();
        assertThat(hasSyntaxCheckMode("{}")).isFalse();
    }

    @Test
    void configContainsCommandSetting_supports_file_with_bom() {
        assertThat(hasSyntaxCheckMode("\uFEFF{\"syntax-check\": {\"--mode\": [\"-Server\"]}}")).isTrue();
    }

    @Test
    void configContainsCommandSetting_returns_false_when_file_does_not_exist() {
        assertThat(VRunner.configContainsCommandSetting("doesNotExist.json", "syntax-check", "--mode")).isFalse();
    }

    private static boolean hasSyntaxCheckMode(String content) {
        IStepExecutor steps = TestUtils.getMockedStepExecutor();
        TestUtils.setupMockedContext(steps);
        doReturn(true).when(steps).fileExists("vrunner.json");
        doReturn(content).when(steps).readFile("vrunner.json");
        return VRunner.configContainsCommandSetting("vrunner.json", "syntax-check", "--mode");
    }

    @Test
    void readExitStatusFromFile_does_not_exist_uses_provided_fallback() {

        // given
        String resource = "exitStatusDoesNotExist";

        // when
        Integer exitStatus = VRunner.readExitStatusFromFile(resource, 0);
        // then
        assertThat(exitStatus).isEqualTo(0);

    }

    @Test
    void readExitStatusFromFile_jenkins_wrapped_no_such_file_uses_provided_fallback() {

        // given
        String resource = "build/migration-exit-status.log";
        IStepExecutor steps = TestUtils.getMockedStepExecutor();
        TestUtils.setupMockedContext(steps);
        doThrow(new RuntimeException("read failed", new NoSuchFileException(resource)))
                .when(steps).readFile(resource);

        // when
        Integer exitStatus = VRunner.readExitStatusFromFile(resource, 0);

        // then
        assertThat(exitStatus).isEqualTo(0);
    }
}
