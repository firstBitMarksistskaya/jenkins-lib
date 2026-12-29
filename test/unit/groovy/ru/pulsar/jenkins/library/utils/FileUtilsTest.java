package ru.pulsar.jenkins.library.utils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.pulsar.jenkins.library.IStepExecutor;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FileUtilsTest {

    private final IStepExecutor steps = TestUtils.getMockedStepExecutor();

    @BeforeEach
    void setUp() {
        TestUtils.setupMockedContext(steps);
    }

    @Test
    void testGetLocalPath() {
        // given
        var env = new EnvUtils();
        when(steps.env()).thenReturn(env);
        var filePath = FileUtils.getFilePath(env.WORKSPACE + "/src/cf");

        // when
        String localPath = FileUtils.getLocalPath(filePath);

        // then
        assertThat(localPath).isEqualTo("src/cf");
    }

    @Test
    void loadFileCopiesLocalFileWithShellCommandOnUnix(@TempDir Path tempDir) {
        // given
        when(steps.isUnix()).thenReturn(true);
        String target = tempDir.resolve("ib/1Cv8.1CD").toString();
        String source = "/data/it's base/1Cv8.1CD";
        // FilePath приводит разделители к виду, принятому в ОС, где запущен тест
        String expectedSource = FileUtils.getFilePath(source).getRemote().replace("'", "'\\''");

        // when
        FileUtils.loadFile(source, new EnvUtils(), target);

        // then
        verify(steps).cmd("cp -f '" + expectedSource + "' '" + target + "' && chmod u+w '" + target + "'");
        assertThat(tempDir.resolve("ib")).isDirectory();
    }

    @Test
    void loadFileCopiesLocalFileWithBatchCommandOnWindows(@TempDir Path tempDir) {
        // given
        when(steps.isUnix()).thenReturn(false);
        String target = tempDir.resolve("ib/1Cv8.1CD").toString();
        String expectedTarget = target.replace('/', '\\');

        // when
        FileUtils.loadFile("e:/1C/100% base/1Cv8.1CD", new EnvUtils(), target);

        // then
        verify(steps).cmd("copy /Y \"e:\\1C\\100%% base\\1Cv8.1CD\" \"" + expectedTarget + "\""
                + " && attrib -R \"" + expectedTarget + "\"");
    }
}
