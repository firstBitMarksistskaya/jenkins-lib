package ru.pulsar.jenkins.library.steps

import ru.pulsar.jenkins.library.edt.EdtCliEngineFactory
import ru.pulsar.jenkins.library.IStepExecutor
import ru.pulsar.jenkins.library.configuration.JobConfiguration
import ru.pulsar.jenkins.library.ioc.ContextRegistry
import ru.pulsar.jenkins.library.utils.FileUtils
import ru.pulsar.jenkins.library.utils.Logger

class DesignerToEdtFormatTransformation implements Serializable {

    public static final String WORKSPACE = 'build/edt-workspace'
    public static final String WORKSPACE_ZIP = 'build/edt-workspace.zip'
    public static final String WORKSPACE_ZIP_STASH = 'edt-workspace-zip'

    private static final String SETTINGS_GLOB = '*.prefs'

    private final JobConfiguration config

    DesignerToEdtFormatTransformation(JobConfiguration config) {
        this.config = config
    }

    def run() {
        IStepExecutor steps = ContextRegistry.getContext().getStepExecutor()

        Logger.printLocation()

        if (!config.stageFlags.edtValidate) {
            Logger.println("EDT validate step is disabled. No transform is needed.")
            return
        }

        def env = steps.env()
        def settingsDir = config.edtSettingsDir ? FileUtils.getFilePath("$env.WORKSPACE/$config.edtSettingsDir") : null

        // проверяем до конвертации, чтобы не ждать ее окончания при ошибке в настройке
        if (settingsDir != null && (!settingsDir.isDirectory() || settingsDir.list(SETTINGS_GLOB).length == 0)) {
            steps.error("В каталоге $config.edtSettingsDir (настройка edtSettingsDir) не найдены файлы $SETTINGS_GLOB")
        }

        def engine = EdtCliEngineFactory.getEngine(config.edtVersion)
        engine.designerToEdtTransform(steps, config)

        if (settingsDir != null) {
            def projectName = FileUtils.getFilePath("$env.WORKSPACE/$config.srcDir").getName()
            def projectSettingsDir = FileUtils.getFilePath("$env.WORKSPACE/$WORKSPACE/$projectName/.settings")
            Logger.println("Копирование настроек проекта EDT из $config.edtSettingsDir в $projectSettingsDir")
            settingsDir.copyRecursiveTo(SETTINGS_GLOB, projectSettingsDir)
        }

        steps.zip(WORKSPACE, WORKSPACE_ZIP)
        steps.stash(WORKSPACE_ZIP_STASH, WORKSPACE_ZIP)
    }

}
