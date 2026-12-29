package ru.pulsar.jenkins.library.edt;

import hudson.FilePath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.configuration.ConfigurationReader;
import ru.pulsar.jenkins.library.configuration.JobConfiguration;
import ru.pulsar.jenkins.library.steps.DesignerToEdtFormatTransformation;
import ru.pulsar.jenkins.library.utils.FileUtils;
import ru.pulsar.jenkins.library.utils.TestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RingConverterTest {

    private final IStepExecutor steps = TestUtils.getMockedStepExecutor();

    @BeforeEach
    void setUp() {
        TestUtils.setupMockedContext(steps);
    }

    @Test
    void designerToEdtTransformKeepsSources() {
        // given
        JobConfiguration config = ConfigurationReader.create(
            "{ \"edtVersion\": \"2023.3.4\", \"srcDir\": \"src/cf\" }"
        );
        String workspaceDir = FileUtils.getFilePath("ws/" + DesignerToEdtFormatTransformation.WORKSPACE).getRemote();
        String configurationRoot = FileUtils.getFilePath("ws/src/cf").getRemote();

        // when
        new RingConverter().designerToEdtTransform(steps, config);

        // then
        ArgumentCaptor<FilePath> deletedDir = ArgumentCaptor.forClass(FilePath.class);
        ArgumentCaptor<String> command = ArgumentCaptor.forClass(String.class);

        InOrder inOrder = Mockito.inOrder(steps);
        // каталог с исходниками - источник импорта, до конвертации удаляется только рабочая область EDT
        inOrder.verify(steps).deleteDir(deletedDir.capture());
        inOrder.verify(steps).ringCommand(command.capture());
        verify(steps).deleteDir(any(FilePath.class));
        verify(steps, never()).deleteDir(anyString());

        assertThat(deletedDir.getValue().getRemote()).isEqualTo(workspaceDir);
        assertThat(command.getValue())
            .contains("workspace import")
            .contains("--configuration-files \"" + configurationRoot + "\"")
            .contains("--project-name \"cf\"")
            .contains("--workspace-location \"" + workspaceDir + "\"");
    }
}
