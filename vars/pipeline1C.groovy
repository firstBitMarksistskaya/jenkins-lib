/* groovylint-disable NestedBlockDepth */
import groovy.transform.Field
import hudson.AbortException
import ru.pulsar.jenkins.library.configuration.JobConfiguration
import ru.pulsar.jenkins.library.configuration.SourceFormat
import ru.pulsar.jenkins.library.utils.RepoUtils

import java.util.concurrent.TimeUnit

@Field
JobConfiguration config

@Field
String agent1C

@Field
String agentEdt

@Field
// Флаг, указывающий на успешность инициализации информационной базы
Boolean isInfobaseInitialized = true

@Field
final String INFOBASE_STATE_STASH = 'infobase-state'

@Field
final String INFOBASE_STATE_FILE = 'build/infobase-initialized.txt'

void call() {

    //noinspection GroovyAssignabilityCheck
    pipeline {
        agent none

        options {
            buildDiscarder(logRotator(numToKeepStr: '30'))
            timestamps()
            // Без сохраненных stash перезапуск со стадии не получит ИБ и результаты предыдущих стадий
            preserveStashes(buildCount: 1)
        }

        stages {

            stage('pre-stage') {
                agent {
                    label 'agent'
                }
                options {
                    timeout(time: 1, unit: TimeUnit.HOURS)
                }

                steps {
                    script {
                        initState(env.GIT_URL as String)
                    }
                }
            }

            stage('Подготовка') {
                when {
                    expression { restoreStateIfNeeded(false) }
                }
                parallel {
                    stage('Подготовка 1С базы') {
                        when {
                            beforeAgent true
                            expression { config.stageFlags.needInfoBase() }
                        }

                        stages {
                            stage('Трансформация из формата EDT') {
                                agent {
                                    label agentEdt
                                }
                                when {
                                    beforeAgent true
                                    expression { config.stageFlags.needInfoBase() && config.infoBaseFromFiles() && config.sourceFormat == SourceFormat.EDT }
                                }
                                steps {
                                    timeout(time: config.timeoutOptions.edtToDesignerFormatTransformation, unit: TimeUnit.MINUTES) {
                                        edtToDesignerFormatTransformation config
                                    }
                                }
                            }

                            stage('Подготовка ИБ') {
                                agent {
                                    label agent1C
                                }

                                stages {
                                    stage('Сборка расширений из исходников') {
                                        when {
                                            expression { config.needLoadExtensions() }
                                        }
                                        steps {
                                            restoreDebugOverridesIfNeeded()
                                            timeout(time: config.timeoutOptions.getBinaries, unit: TimeUnit.MINUTES) {
                                                createDir('build/out/cfe')
                                                // Соберем или загрузим cfe из исходников и положим их в папку build/out/cfe
                                                getExtensions config
                                            }
                                        }
                                    }
                                    stage('Создание ИБ') {
                                        steps {
                                            timeout(time: config.timeoutOptions.createInfoBase, unit: TimeUnit.MINUTES) {
                                                createDir('build/out/')
                                                    createInfobase config
                                            }
                                        }
                                    }

                                    stage('Загрузка конфигурации') {
                                        steps {
                                            timeout(time: config.timeoutOptions.loadConfiguration, unit: TimeUnit.MINUTES) {
                                                script {
                                                    if (config.infoBaseFromFiles()) {
                                                        // Создание базы загрузкой из файлов
                                                        initFromFiles config
                                                    } else {
                                                        // Создание базы загрузкой конфигурации из хранилища
                                                        initFromStorage config
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    stage('Загрузка расширений в конфигурацию') {
                                        when {
                                            beforeAgent true
                                            expression { config.needLoadExtensions() }
                                        }
                                        steps {
                                            timeout(time: config.timeoutOptions.loadExtensions, unit: TimeUnit.MINUTES) {
                                                loadExtensions config, 'initInfoBase'
                                            }
                                        }
                                    }

                                    stage('Инициализация ИБ') {
                                        when {
                                            beforeAgent true
                                            expression { config.stageFlags.initSteps }
                                        }
                                        steps {
                                            timeout(time: config.timeoutOptions.initInfoBase, unit: TimeUnit.MINUTES) {
                                                // Инициализация и первичная миграция
                                                script {
                                                    isInfobaseInitialized = initInfobase config
                                                    writeFile file: INFOBASE_STATE_FILE, text: isInfobaseInitialized.toString()
                                                    stash name: INFOBASE_STATE_STASH, includes: INFOBASE_STATE_FILE
                                                }
                                            }
                                        }
                                    }


                                    stage('Архивация ИБ') {
                                        steps {
                                            timeout(time: config.timeoutOptions.zipInfoBase, unit: TimeUnit.MINUTES) {
                                                printLocation()

                                                zipInfobase config, 'initInfoBase'
                                            }
                                        }
                                    }
                                }
                            }
                        }

                    }

                    stage('Трансформация в формат EDT') {
                        agent {
                            label agentEdt
                        }
                        when {
                            beforeAgent true
                            expression { config.sourceFormat == SourceFormat.DESIGNER && config.stageFlags.edtValidate }
                        }
                        steps {
                            timeout(time: config.timeoutOptions.designerToEdtFormatTransformation, unit: TimeUnit.MINUTES) {
                                designerToEdtFormatTransformation config
                            }
                        }
                    }
                }
            }

            stage('Проверка качества') {
                when {
                    expression { restoreStateIfNeeded() }
                }
                parallel {
                    stage('EDT контроль') {
                        when {
                            beforeAgent true
                            expression { config.stageFlags.edtValidate }
                        }
                        stages {
                            stage('Валидация EDT') {
                                agent {
                                    label agentEdt
                                }
                                steps {
                                    timeout(time: config.timeoutOptions.edtValidate, unit: TimeUnit.MINUTES) {
                                        edtValidate config
                                    }
                                }
                            }

                            stage('Трансформация результатов') {
                                agent {
                                    label 'oscript'
                                }
                                steps {
                                    timeout(time: config.timeoutOptions.resultTransformation, unit: TimeUnit.MINUTES) {
                                        transform config
                                    }
                                }
                            }
                        }
                    }

                    stage('BDD сценарии') {
                        agent {
                            label agent1C
                        }
                        when {
                            beforeAgent true
                            expression { config.stageFlags.bdd && isInfobaseInitialized }
                        }
                        stages {
                            stage('Распаковка ИБ') {
                                steps {
                                    restoreDebugOverridesIfNeeded()
                                    unzipInfobase()
                                }
                            }

                            stage('Загрузка расширений в конфигурацию') {
                                when {
                                    beforeAgent true
                                    expression { config.needLoadExtensions('bdd') }
                                }
                                steps {
                                    timeout(time: config.timeoutOptions.loadExtensions, unit: TimeUnit.MINUTES) {
                                        loadExtensions config, 'bdd'
                                    }
                                }
                            }

                            stage('Выполнение BDD сценариев') {
                                steps {
                                    timeout(time: config.timeoutOptions.bdd, unit: TimeUnit.MINUTES) {
                                        bdd config
                                    }
                                }
                            }

                            stage('Архивация ИБ') {
                                steps {
                                    timeout(time: config.timeoutOptions.zipInfoBase, unit: TimeUnit.MINUTES) {
                                        printLocation()

                                        zipInfobase config, 'bdd'
                                    }
                                }
                            }
                        }
                    }

                    stage('Синтаксический контроль') {
                        agent {
                            label agent1C
                        }
                        when {
                            beforeAgent true
                            expression { config.stageFlags.syntaxCheck }
                        }
                        stages {
                            stage('Распаковка ИБ') {
                                steps {
                                    restoreDebugOverridesIfNeeded()
                                    unzipInfobase()
                                }
                            }

                            stage('Выполнение синтаксического контроля') {
                                steps {
                                    timeout(time: config.timeoutOptions.syntaxCheck, unit: TimeUnit.MINUTES) {
                                        syntaxCheck config
                                    }
                                }
                            }
                        }
                    }

                    stage('Дымовые тесты') {
                        agent {
                            label agent1C
                        }
                        when {
                            beforeAgent true
                            expression { config.stageFlags.smoke && isInfobaseInitialized }
                        }
                        stages {
                            stage('Распаковка ИБ') {
                                steps {
                                    restoreDebugOverridesIfNeeded()
                                    unzipInfobase()
                                }
                            }

                            stage('Загрузка расширений в конфигурацию') {
                                when {
                                    beforeAgent true
                                    expression { config.needLoadExtensions('smoke') }
                                }
                                steps {
                                    timeout(time: config.timeoutOptions.loadExtensions, unit: TimeUnit.MINUTES) {
                                        loadExtensions config, 'smoke'
                                    }
                                }
                            }

                            stage('Выполнение дымовых тестов') {
                                steps {
                                    timeout(time: config.timeoutOptions.smoke, unit: TimeUnit.MINUTES) {
                                        smoke config
                                    }
                                }
                            }
                        }
                    }

                    stage('YAXUnit тесты') {
                        agent {
                            label agent1C
                        }
                        when {
                            beforeAgent true
                            expression { config.stageFlags.yaxunit && isInfobaseInitialized }
                        }
                        stages {
                            stage('Распаковка ИБ') {
                                steps {
                                    restoreDebugOverridesIfNeeded()
                                    unzipInfobase()
                                }
                            }

                            stage('Загрузка расширений в конфигурацию') {
                                when {
                                    beforeAgent true
                                    expression { config.needLoadExtensions('yaxunit') }
                                }
                                steps {
                                    timeout(time: config.timeoutOptions.loadExtensions, unit: TimeUnit.MINUTES) {
                                        loadExtensions config, 'yaxunit'
                                    }
                                }
                            }

                            stage('Выполнение YAXUnit тестов') {
                                steps {
                                    timeout(time: config.timeoutOptions.yaxunit, unit: TimeUnit.MINUTES) {
                                        yaxunit config
                                    }
                                }
                            }
                        }
                    }
                }
            }

            stage('SonarQube') {
                agent {
                    label 'sonar'
                }
                when {
                    beforeAgent true
                    expression { restoreStateIfNeeded() && config.stageFlags.sonarqube }
                }
                steps {
                    restoreDebugOverridesIfNeeded()
                    timeout(time: config.timeoutOptions.sonarqube, unit: TimeUnit.MINUTES) {
                        sonarScanner config
                    }
                }
            }
        }

        post('post-stage') {
            always {
                node('agent') {
                    saveResults config
                    sendNotifications(config)
                }
            }
        }
    }

}

private void initState(String gitUrl) {
    applyDebugOverridesIfNeeded()
    config = jobConfiguration() as JobConfiguration
    agent1C = config.v8AgentLabel()
    agentEdt = config.edtAgentLabel()
    RepoUtils.computeRepoSlug(gitUrl)
}

/**
 * При перезапуске сборки с конкретной стадии pre-stage не выполняется, поэтому состояние читается заново.
 * Вызывать только из when стадий верхнего уровня: они вычисляются последовательно, до запуска параллельных веток.
 *
 * @param infobaseIsReady ИБ подготовлена в исходной сборке, нужно восстановить результат ее инициализации
 */
private boolean restoreStateIfNeeded(boolean infobaseIsReady = true) {
    if (config != null) {
        return true
    }

    echo 'Сборка перезапущена со стадии, повторное чтение конфигурации'
    node('agent') {
        def scmVars = checkout scm
        initState(scmVars.GIT_URL as String)

        if (infobaseIsReady && config.stageFlags.initSteps) {
            restoreInfobaseState()
        }
    }

    return true
}

private void restoreInfobaseState() {
    try {
        unstash INFOBASE_STATE_STASH
    } catch (AbortException ignored) {
        echo 'Сведения об инициализации ИБ в исходной сборке отсутствуют'
        return
    }
    isInfobaseInitialized = readFile(INFOBASE_STATE_FILE).trim() == 'true'
    if (!isInfobaseInitialized) {
        unstable('Инициализация ИБ не выполнена в исходной сборке')
    }
}
