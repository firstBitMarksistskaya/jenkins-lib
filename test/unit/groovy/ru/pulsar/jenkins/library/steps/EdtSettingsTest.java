package ru.pulsar.jenkins.library.steps;

import hudson.FilePath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.configuration.ConfigurationReader;
import ru.pulsar.jenkins.library.configuration.JobConfiguration;
import ru.pulsar.jenkins.library.utils.EnvUtils;
import ru.pulsar.jenkins.library.utils.TestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EdtSettingsTest {

    private static final String PREFS = "ManagedEnvironments.prefs";

    private final IStepExecutor steps = TestUtils.getMockedStepExecutor();

    @TempDir
    Path workspace;

    private Path edtWorkspace;
    private Path projectSettings;

    @BeforeEach
    void setUp() {
        EnvUtils env = new EnvUtils();
        env.WORKSPACE = workspace.toString();
        when(steps.env()).thenReturn(env);
        when(steps.error(anyString())).thenAnswer(invocation -> {
            throw new IllegalStateException(invocation.<String>getArgument(0));
        });
        TestUtils.setupMockedContext(steps);

        edtWorkspace = workspace.resolve(DesignerToEdtFormatTransformation.WORKSPACE);
        projectSettings = edtWorkspace.resolve("cf/.settings");
    }

    @Test
    void settingsAreCopiedToProjectBeforeZip() throws IOException {
        // given
        Path settings = Files.createDirectories(workspace.resolve("tools/edt"));
        Files.writeString(settings.resolve(PREFS), "SERVER=true");
        Files.writeString(settings.resolve("README.md"), "");

        // импорт создает проект со своими настройками
        when(steps.cmd(anyString())).thenAnswer(invocation -> {
            Files.createDirectories(projectSettings);
            Files.writeString(projectSettings.resolve(PREFS), "SERVER=false");
            Files.writeString(projectSettings.resolve("org.eclipse.core.resources.prefs"), "");
            return null;
        });

        AtomicBoolean copiedBeforeZip = new AtomicBoolean();
        when(steps.zip(anyString(), anyString())).thenAnswer(invocation -> {
            copiedBeforeZip.set("SERVER=true".equals(Files.readString(projectSettings.resolve(PREFS))));
            return null;
        });

        // when
        new DesignerToEdtFormatTransformation(config("tools/edt")).run();

        // then
        assertThat(copiedBeforeZip).isTrue();
        assertThat(projectSettings.resolve("org.eclipse.core.resources.prefs")).exists();
        assertThat(projectSettings.resolve("README.md")).doesNotExist();
    }

    @Test
    void missingSettingsStopTransformationBeforeImport() throws IOException {
        // каталога нет
        assertThatThrownBy(() -> new DesignerToEdtFormatTransformation(config("tools/edt")).run())
            .hasMessageContaining("tools/edt");

        // каталог есть, но файлов настроек в нем нет
        Files.createDirectories(workspace.resolve("tools/edt"));
        assertThatThrownBy(() -> new DesignerToEdtFormatTransformation(config("tools/edt")).run())
            .hasMessageContaining("tools/edt");

        verify(steps, never()).cmd(anyString());
    }

    @Test
    void transformationWithoutSettingsCopiesNothing() {
        new DesignerToEdtFormatTransformation(config("")).run();

        verify(steps).cmd(anyString());
        verify(steps).zip(DesignerToEdtFormatTransformation.WORKSPACE, DesignerToEdtFormatTransformation.WORKSPACE_ZIP);
        assertThat(projectSettings).doesNotExist();
    }

    @Test
    void validationReimportsProjectWithSettings() throws IOException {
        // when
        String command = validate(config("tools/edt"));

        // then
        ArgumentCaptor<FilePath> deletedDir = ArgumentCaptor.forClass(FilePath.class);
        InOrder inOrder = inOrder(steps);
        inOrder.verify(steps).deleteDir(deletedDir.capture());
        inOrder.verify(steps).unzip(DesignerToEdtFormatTransformation.WORKSPACE, DesignerToEdtFormatTransformation.WORKSPACE_ZIP);
        inOrder.verify(steps).deleteDir(deletedDir.capture());
        inOrder.verify(steps).cmd(anyString());
        assertThat(deletedDir.getAllValues())
            .extracting(dir -> Path.of(dir.getRemote()))
            .containsExactly(edtWorkspace, edtWorkspace.resolve(".metadata"));

        String projectDir = new FilePath(edtWorkspace.resolve("cf").toFile()).getRemote();
        assertThat(command.replace('\\', '/'))
            .contains("--project-list \"" + projectDir.replace('\\', '/') + "\"")
            .doesNotContain("--project-name-list");
    }

    @Test
    void validationWithoutSettingsUsesImportedProject() throws IOException {
        // when
        String command = validate(config(""));

        // then
        verify(steps, never()).deleteDir(any(FilePath.class));
        assertThat(command).endsWith("--project-name-list cf");
    }

    private String validate(JobConfiguration config) throws IOException {
        Files.createDirectories(edtWorkspace.resolve(".metadata"));
        Files.writeString(edtWorkspace.resolve(".metadata/.log"), "");
        when(steps.catchError(any())).thenAnswer(invocation ->
            invocation.<groovy.lang.Closure<?>>getArgument(0).call());

        new EdtValidate(config).run();

        ArgumentCaptor<String> command = ArgumentCaptor.forClass(String.class);
        verify(steps).cmd(command.capture());
        return command.getValue();
    }

    private static JobConfiguration config(String edtSettingsDir) {
        return ConfigurationReader.create(
            "{ \"edtVersion\": \"2024.2.4\", \"srcDir\": \"src/cf\", \"stages\": { \"edtValidate\": true },"
                + " \"edtSettingsDir\": \"" + edtSettingsDir + "\" }"
        );
    }
}
