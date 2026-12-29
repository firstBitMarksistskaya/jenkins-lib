package ru.pulsar.jenkins.library.steps;

import groovy.lang.Closure;
import hudson.FilePath;
import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.MockedStatic;
import org.mockito.Mockito;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.configuration.ConfigurationReader;
import ru.pulsar.jenkins.library.configuration.InitInfoBaseOptions;
import ru.pulsar.jenkins.library.configuration.JobConfiguration;
import ru.pulsar.jenkins.library.utils.FileUtils;
import ru.pulsar.jenkins.library.utils.TestUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LoadExtensionsTest {

    private static final String CHECK_LOG = "build/load-extension.log";

    private IStepExecutor steps;

    @BeforeEach
    void setUp() {
        steps = TestUtils.getMockedStepExecutor();
        when(steps.isUnix()).thenReturn(true);
        when(steps.withEnv(anyList(), any(Closure.class)))
                .thenAnswer(invocation -> ((Closure<?>) invocation.getArgument(1)).call());
        when(steps.cmd(anyString(), anyBoolean())).thenReturn(0);
        TestUtils.setupMockedContext(steps);
    }

    @Test
    void commandIsNotChangedWithoutCheck() {
        // when
        load("", 0, "");

        // then
        verify(steps).cmd("vrunner run --command \"Путь=/ext.cfe;ЗавершитьРаботуСистемы;\" --execute "
                + "\\$runnerRoot/epf/ЗагрузитьРасширениеВРежимеПредприятия.epf --ibconnection \"/F./build/ib\"", false);
        verify(steps, never()).readFile(eq(CHECK_LOG), anyString());
        verify(steps, never()).error(anyString());
    }

    @Test
    void checkPassesWhenExtensionIsInstalled() {
        // when
        load("\"checkExtensions\": true,", 0, "Информация: Установлено расширение mods, версия 1.0");

        // then
        verify(steps).cmd("vrunner run --command \"Путь=/ext.cfe;ПроверитьПрименимость;ЗавершитьРаботуСистемы;\" --execute "
                + "\\$runnerRoot/epf/ЗагрузитьРасширениеВРежимеПредприятия.epf --ibconnection \"/F./build/ib\" --v8version 8.3"
                + " > \"" + CHECK_LOG + "\" 2>&1", true);
        verify(steps, never()).error(anyString());
    }

    @Test
    void checkFailsWhenExtensionIsNotApplicable() {
        // when
        load("\"checkExtensions\": true,", 0, "Ошибка: Расширение не удалось установить. Обнаружены ошибки применимости!");

        // then
        verify(steps).echo(contains("Обнаружены ошибки применимости"));
        verify(steps).error(contains("mods"));
    }

    @Test
    void checkFailsOnNonZeroStatus() {
        // when
        load("\"checkExtensions\": true,", 1, "Информация: Установлено расширение mods, версия 1.0");

        // then
        verify(steps).error(contains("mods"));
    }

    private void load(String option, int status, String output) {
        when(steps.cmd(anyString(), anyBoolean())).thenReturn(status);
        doReturn(output).when(steps).readFile(CHECK_LOG, "UTF-8");
        JobConfiguration config = ConfigurationReader.create(
                "{\"initInfobase\": {" + option + "\"extensions\": [{\"name\": \"mods\"}]}}");

        try (MockedStatic<FileUtils> fu = Mockito.mockStatic(FileUtils.class)) {
            FilePath path = Mockito.mock(FilePath.class);
            when(path.toString()).thenReturn("/ext.cfe");
            fu.when(() -> FileUtils.getFilePath(anyString())).thenReturn(path);
            new LoadExtensions(config, "initInfoBase").run();
        }
    }

    @Test
    void runYaxunit() throws IOException {

        try (MockedStatic<FileUtils> fu = Mockito.mockStatic(FileUtils.class)) {
            fu.when(() -> FileUtils.getFilePath(anyString()))
                    .thenReturn(new FilePath(new File("/")));

            // given
            // файл содержит 4 расширения для разных этапов
            String config = IOUtils.resourceToString(
                    "jobConfiguration.json",
                    StandardCharsets.UTF_8,
                    this.getClass().getClassLoader()
            );
            JobConfiguration jobConfiguration = ConfigurationReader.create(config);

            // when
            LoadExtensions loadExtensionsInit = new LoadExtensions(jobConfiguration, "initInfoBase");
            loadExtensionsInit.run();

            // then
            InitInfoBaseOptions.Extension[] extensions = loadExtensionsInit.getExtensionsFiltered();
            assertThat(extensions.length).isEqualTo(2);
            assertThat(extensions[0].getName()).isEqualTo("mods");
            assertThat(extensions[1].getName()).isEqualTo("mods2");

            // when
            LoadExtensions loadExtensionsWithStage = new LoadExtensions(jobConfiguration, "yaxunit");
            loadExtensionsWithStage.run();

            // then
            extensions = loadExtensionsWithStage.getExtensionsFiltered();
            assertThat(extensions.length).isEqualTo(1);
            assertThat(extensions[0].getName()).isEqualTo("YAXUnit");
        }
    }
}
