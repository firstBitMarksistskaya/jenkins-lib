package ru.pulsar.jenkins.library.steps

import ru.pulsar.jenkins.library.IStepExecutor
import ru.pulsar.jenkins.library.configuration.JobConfiguration
import ru.pulsar.jenkins.library.configuration.SourceFormat
import ru.pulsar.jenkins.library.configuration.InitExtensionMethod
import ru.pulsar.jenkins.library.configuration.InitInfoBaseOptions.Extension
import ru.pulsar.jenkins.library.ioc.ContextRegistry
import ru.pulsar.jenkins.library.utils.Logger
import ru.pulsar.jenkins.library.utils.RepoUtils
import ru.pulsar.jenkins.library.utils.VRunner
import hudson.FilePath
import ru.pulsar.jenkins.library.utils.FileUtils

import static ru.pulsar.jenkins.library.configuration.Secrets.UNKNOWN_ID

class GetExtensions implements Serializable {

    public static final String EXTENSIONS_STASH = 'extensions'
    public static final String EXTENSIONS_OUT_DIR = 'build/out/cfe'

    private static final String STORAGE_IB_DIR = 'build/ib-extension-storage'
    private static final String EXTENSION_STUB_DIR = 'build/extension-stub'

    private final JobConfiguration config

    GetExtensions(JobConfiguration config) {
        this.config = config
    }

    def run() {
        IStepExecutor steps = ContextRegistry.getContext().getStepExecutor()

        Logger.printLocation()

        def env = steps.env()

        steps.installLocalDependencies()

        String vrunnerPath = initVRunnerPath()

        Logger.println("Сборка расширений")

        String sourceDirName = ""
        if (config.sourceFormat == SourceFormat.EDT) {
            sourceDirName = "$env.WORKSPACE/$EdtToDesignerFormatTransformation.EXTENSION_DIR"
        } else {
            sourceDirName = "$env.WORKSPACE"
        }
        extractConvertedExtensions(sourceDirName, steps)

        String pathToExtensionDir = "$env.WORKSPACE/${EXTENSIONS_OUT_DIR}/"
        FilePath localPathToExtensionDir = FileUtils.getFilePath(pathToExtensionDir)
        localPathToExtensionDir.mkdirs()

        config.initInfoBaseOptions.extensions.each {
            if (it.initMethod == InitExtensionMethod.SOURCE) {
                Logger.println("Сборка расширения ${it.name} из исходников")
                String srcDir = getSrcDir(it, sourceDirName)
                buildExtension(it, srcDir, vrunnerPath, steps)
            } else if (it.initMethod == InitExtensionMethod.FILE){
                Logger.println("Загрузка расширения ${it.name} из ${it.path}")
                String pathToExtension = "$pathToExtensionDir/${it.name}.cfe"
                FileUtils.loadFile(it.path, env, pathToExtension)
            } else if (it.initMethod == InitExtensionMethod.STORAGE) {
                Logger.println("Загрузка расширения ${it.name} из хранилища")
                loadExtensionFromStorage(it, vrunnerPath, steps)
            } else {
                Logger.println("Неизвестный метод инициализации расширения ${it.name}")
            }
        }

        steps.stash(EXTENSIONS_STASH, "$EXTENSIONS_OUT_DIR/**", true)

    }

    private void buildExtension(Extension extension, String srcDir, String vrunnerPath, IStepExecutor steps) {

        def compileExtCommand = "$vrunnerPath compileexttocfe --src ${srcDir} --out $EXTENSIONS_OUT_DIR/${extension.name}.cfe"
        List<String> logosConfig = ["LOGOS_CONFIG=$config.logosConfig"]
        steps.withEnv(logosConfig) {
            VRunner.exec(compileExtCommand)
        }
    }

    private void loadExtensionFromStorage(Extension extension, String vrunnerPath, IStepExecutor steps) {

        if (!extension.storagePath) {
            steps.error("Для расширения ${extension.name} не задан storagePath - идентификатор credentials с адресом хранилища")
            return
        }

        String storageCredentials = extension.storage
        if (!storageCredentials) {
            storageCredentials = config.secrets.storage == UNKNOWN_ID
                ? RepoUtils.getRepoSlug() + "_STORAGE_USER"
                : config.secrets.storage
        }

        // Рабочей ИБ на этом этапе еще нет, поэтому расширение получаем через отдельную пустую базу.
        String connection = "--ibconnection \"/F./$STORAGE_IB_DIR\""
        steps.deleteDir(STORAGE_IB_DIR)

        // Конфигуратор обновляет из хранилища расширение, которое уже есть в базе, поэтому сначала создаем пустое (как в gitsync).
        steps.createDir("$EXTENSION_STUB_DIR/Languages")
        steps.writeFile("$EXTENSION_STUB_DIR/Configuration.xml", steps.libraryResource('extension-stub/Configuration.xml'), 'UTF-8')
        steps.writeFile("$EXTENSION_STUB_DIR/Languages/Русский.xml", steps.libraryResource('extension-stub/Language.xml'), 'UTF-8')

        List<String> logosConfig = ["LOGOS_CONFIG=$config.logosConfig"]
        steps.withEnv(logosConfig) {
            VRunner.exec("$vrunnerPath init-dev $connection")
            VRunner.exec("$vrunnerPath compileext $EXTENSION_STUB_DIR ${extension.name} $connection")

            steps.withCredentials([
                steps.usernamePassword(storageCredentials, 'RUNNER_STORAGE_USER', 'RUNNER_STORAGE_PWD'),
                steps.string(extension.storagePath, 'RUNNER_STORAGE_NAME')
            ]) {
                VRunner.exec("$vrunnerPath loadrepo --extension ${extension.name} $connection")
            }

            VRunner.exec("$vrunnerPath unloadext $EXTENSIONS_OUT_DIR/${extension.name}.cfe ${extension.name} $connection")
        }

        steps.deleteDir(STORAGE_IB_DIR)
    }

    private String initVRunnerPath() {
        return VRunner.getVRunnerPath()
    }

    private String getSrcDir(Extension extension, String sourceDirName) {
        if (config.sourceFormat == SourceFormat.EDT) {
            return "${sourceDirName}/${extension.name}"
        } else {
            return "${sourceDirName}/${extension.path}"
        }
    }

    private void extractConvertedExtensions(String sourceDirName, IStepExecutor steps) {
        if (config.sourceFormat == SourceFormat.EDT && config.hasSourceExtensions()) {
            // unstash and unzip the edt to designer format transformation
            steps.unstash(EdtToDesignerFormatTransformation.EXTENSION_ZIP_STASH)
            steps.unzip(sourceDirName, EdtToDesignerFormatTransformation.EXTENSION_ZIP)
        }
    }
}
