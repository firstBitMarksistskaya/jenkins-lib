package ru.pulsar.jenkins.library.steps;

import hudson.FilePath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.configuration.ConfigurationReader;
import ru.pulsar.jenkins.library.configuration.JobConfiguration;
import ru.pulsar.jenkins.library.utils.FileUtils;
import ru.pulsar.jenkins.library.utils.TestUtils;

import java.io.File;

import static org.mockito.ArgumentMatchers.anyString;

class ResultsTransformerTest {

    private final IStepExecutor steps = TestUtils.getMockedStepExecutor();

    @BeforeEach
    void setUp() {
        TestUtils.setupMockedContext(steps);
    }

    @Test
    void sourcePathDoesNotDependOnControllerOsForEdtFormat() {
        verifyRequestedSourcePath("edt", "ws/src/cf/src");
    }

    @Test
    void sourcePathIsSrcDirForDesignerFormat() {
        verifyRequestedSourcePath("designer", "ws/src/cf");
    }

    private void verifyRequestedSourcePath(String sourceFormat, String expectedPath) {
        // given
        JobConfiguration config = ConfigurationReader.create("""
            {
              "srcDir": "src/cf",
              "sourceFormat": "%s",
              "stages": { "edtValidate": true }
            }
            """.formatted(sourceFormat));

        try (MockedStatic<FileUtils> fileUtils = Mockito.mockStatic(FileUtils.class)) {
            fileUtils.when(() -> FileUtils.getFilePath(anyString()))
                .thenReturn(new FilePath(new File("ws/any")));

            // when
            new ResultsTransformer(config).run();

            // then
            // путь вычисляется на контроллере, а используется на агенте, где может быть другая ОС
            fileUtils.verify(() -> FileUtils.getFilePath(expectedPath));
        }
    }
}
