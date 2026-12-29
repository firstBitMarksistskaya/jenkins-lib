package ru.pulsar.jenkins.library.steps;

import groovy.lang.Closure;
import hudson.FilePath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.configuration.ConfigurationReader;
import ru.pulsar.jenkins.library.utils.FileUtils;
import ru.pulsar.jenkins.library.utils.RepoUtils;
import ru.pulsar.jenkins.library.utils.TestUtils;
import ru.pulsar.jenkins.library.utils.VRunner;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetExtensionsTest {

    private static final String CONNECTION = " --ibconnection \"/F./build/ib-extension-storage\"";

    private final List<String> commands = new ArrayList<>();
    private IStepExecutor steps;
    private MockedStatic<FileUtils> fileUtils;
    private MockedStatic<VRunner> vrunner;

    @BeforeEach
    void setUp() {
        steps = TestUtils.getMockedStepExecutor();
        when(steps.withEnv(anyList(), any(Closure.class)))
                .thenAnswer(invocation -> ((Closure<?>) invocation.getArgument(1)).call());
        when(steps.withCredentials(anyList(), any(Closure.class))).thenAnswer(invocation -> {
            commands.add("credentials");
            Object result = ((Closure<?>) invocation.getArgument(1)).call();
            commands.add("/credentials");
            return result;
        });
        TestUtils.setupMockedContext(steps);

        fileUtils = Mockito.mockStatic(FileUtils.class);
        FilePath outDir = new FilePath(new File("build/tmp/get-extensions-test"));
        fileUtils.when(() -> FileUtils.getFilePath(anyString())).thenReturn(outDir);

        vrunner = Mockito.mockStatic(VRunner.class);
        vrunner.when(VRunner::getVRunnerPath).thenReturn("vrunner");
        vrunner.when(() -> VRunner.exec(anyString())).thenAnswer(invocation -> {
            commands.add(invocation.getArgument(0));
            return 0;
        });
    }

    @AfterEach
    void tearDown() {
        vrunner.close();
        fileUtils.close();
    }

    @Test
    void extensionIsLoadedFromStorageThroughTemporaryInfobase() {
        // when
        run("designer", storageExtension("\"storagePath\": \"ext-path\", \"storage\": \"ext-user\""));

        // then
        assertThat(commands).containsExactly(
                "vrunner init-dev" + CONNECTION,
                "vrunner compileext build/extension-stub mods" + CONNECTION,
                "credentials",
                "vrunner loadrepo --extension mods" + CONNECTION,
                "/credentials",
                "vrunner unloadext build/out/cfe/mods.cfe mods" + CONNECTION
        );
        verify(steps).usernamePassword("ext-user", "RUNNER_STORAGE_USER", "RUNNER_STORAGE_PWD");
        verify(steps).string("ext-path", "RUNNER_STORAGE_NAME");
        verify(steps).writeFile(eq("build/extension-stub/Configuration.xml"), contains("<Configuration "), eq("UTF-8"));
        verify(steps).writeFile(eq("build/extension-stub/Languages/Русский.xml"), contains("<Language "), eq("UTF-8"));

        InOrder order = inOrder(steps);
        order.verify(steps).deleteDir("build/ib-extension-storage");
        order.verify(steps).withCredentials(anyList(), any(Closure.class));
        order.verify(steps).deleteDir("build/ib-extension-storage");
        order.verify(steps).stash("extensions", "build/out/cfe/**", true);
    }

    @Test
    void mainStorageCredentialsAreUsedByDefault() {
        // given
        RepoUtils.computeRepoSlug("https://github.com/org/repo.git");

        // when
        run("designer", storageExtension("\"storagePath\": \"ext-path\""));

        // then
        verify(steps).usernamePassword("org_repo_STORAGE_USER", "RUNNER_STORAGE_USER", "RUNNER_STORAGE_PWD");
    }

    @Test
    void storagePathIsRequired() {
        // when
        run("designer", storageExtension("\"storage\": \"ext-user\""));

        // then
        verify(steps).error(contains("mods"));
        assertThat(commands).isEmpty();
    }

    @Test
    void convertedSourcesAreNotUnpackedWithoutSourceExtensions() {
        // when
        run("edt", storageExtension("\"storagePath\": \"ext-path\", \"storage\": \"ext-user\""));

        // then
        verify(steps, never()).unstash(anyString());
        verify(steps, never()).unzip(anyString(), anyString());
    }

    @Test
    void convertedSourcesAreUnpackedForSourceExtensions() {
        // when
        run("edt", "{\"name\": \"mods\", \"initMethod\": \"fromSource\", \"path\": \"src/cfe/mods\"}");

        // then
        verify(steps).unstash("cfe_src-zip");
        assertThat(commands).hasSize(1);
        assertThat(commands.get(0)).startsWith("vrunner compileexttocfe ");
    }

    private static String storageExtension(String credentials) {
        return "{\"name\": \"mods\", \"initMethod\": \"fromStorage\", " + credentials + "}";
    }

    private static void run(String sourceFormat, String extension) {
        String config = "{\"sourceFormat\": \"" + sourceFormat + "\","
                + "\"initInfobase\": {\"extensions\": [" + extension + "]}}";
        new GetExtensions(ConfigurationReader.create(config)).run();
    }
}
