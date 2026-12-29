package ru.pulsar.jenkins.library.steps

import ru.pulsar.jenkins.library.edt.EdtCliEngineFactory
import ru.pulsar.jenkins.library.IStepExecutor
import ru.pulsar.jenkins.library.configuration.JobConfiguration
import ru.pulsar.jenkins.library.configuration.SourceFormat
import ru.pulsar.jenkins.library.ioc.ContextRegistry
import ru.pulsar.jenkins.library.utils.FileUtils
import ru.pulsar.jenkins.library.utils.Logger

class EdtValidate implements Serializable {

    public static final String RESULT_STASH = 'edt-validate'
    public static final String RESULT_FILE = 'build/out/edt-validate/edt-validate.out'

    private final JobConfiguration config

    EdtValidate(JobConfiguration config) {
        this.config = config
    }

    def run() {
        IStepExecutor steps = ContextRegistry.getContext().getStepExecutor()

        Logger.printLocation()

        if (!config.stageFlags.edtValidate) {
            Logger.println("EDT validate step is disabled")
            return
        }

        def env = steps.env()

        String projectList

        if (config.sourceFormat == SourceFormat.DESIGNER) {
            def workspaceDir = "$env.WORKSPACE/$DesignerToEdtFormatTransformation.WORKSPACE"

            if (config.edtSettingsDir) {
                // проект будет импортирован с диска, файлов прошлой сборки там быть не должно
                steps.deleteDir(FileUtils.getFilePath(workspaceDir))
            }

            steps.unstash(DesignerToEdtFormatTransformation.WORKSPACE_ZIP_STASH)
            steps.unzip(DesignerToEdtFormatTransformation.WORKSPACE, DesignerToEdtFormatTransformation.WORKSPACE_ZIP)

            def srcDir = config.srcDir
            def configurationRoot = FileUtils.getFilePath("$env.WORKSPACE/$srcDir")

            def projectName = configurationRoot.getName()

            if (config.edtSettingsDir) {
                // Настройки скопированы в проект после его импорта, и сохраненная рабочая область о них не знает.
                // Без .metadata EDT импортирует проект из каталога заново и прочитает .settings с диска.
                steps.deleteDir(FileUtils.getFilePath("$workspaceDir/.metadata"))

                def projectDir = FileUtils.getFilePath("$workspaceDir/$projectName")
                projectList = "--project-list \"$projectDir\""
            } else {
                projectList = "--project-name-list $projectName"
            }
        } else {
            def srcDir = config.srcDir
            def projectDir = FileUtils.getFilePath("$env.WORKSPACE/$srcDir")
            projectList = "--project-list \"$projectDir\""
        }

        Logger.println("Выполнение валидации EDT")

        def engine = EdtCliEngineFactory.getEngine(config.edtVersion)

        engine.edtValidate(steps, config, projectList)

        steps.stash(RESULT_STASH, RESULT_FILE)

        // Архивируем все результаты в отдельном архиве и отправляем в артефакты.
        def resultDir = FileUtils.getFilePath("$RESULT_FILE").getParent()
        
        String resultLogFrom = FileUtils.getFilePath("$env.WORKSPACE/$DesignerToEdtFormatTransformation.WORKSPACE/.metadata/.log")
        String resultLogTo = FileUtils.getFilePath("$env.WORKSPACE/$resultDir/.log")
        FileUtils.loadFile(resultLogFrom, env, resultLogTo) // копируем лог в папку, которая будет архивироваться
        
        String archivePath = "edt-validate.zip"
        Boolean archiveArtifacts = true
        steps.zip("$resultDir", archivePath, '', archiveArtifacts)
    }
}
