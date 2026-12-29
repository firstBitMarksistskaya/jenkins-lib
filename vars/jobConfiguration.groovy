import ru.pulsar.jenkins.library.configuration.ConfigurationReader
import ru.pulsar.jenkins.library.configuration.JobConfiguration
import ru.pulsar.jenkins.library.ioc.ContextRegistry
import ru.pulsar.jenkins.library.utils.LogosConfig

JobConfiguration call(String path = "jobConfiguration.json") {
    ContextRegistry.registerDefaultContext(this)

    JobConfiguration jobConfiguration
    if (fileExists(path)) {
        def config = readFile(path)
        jobConfiguration = ConfigurationReader.create(config)
    } else {
        jobConfiguration = ConfigurationReader.create()
    }

    // Переменная среды сборки видна на всех стадиях и агентах, ее значение применяет шаг cmd.
    // Сразу в LOGOS_CONFIG не пишем: значение, заданное на агенте, важнее переменной среды сборки.
    if (jobConfiguration.logosConfig?.trim()) {
        env[LogosConfig.BUILD_ENV_NAME] = jobConfiguration.logosConfig
    }

    return ContextRegistry.registerJobConfiguration(jobConfiguration)
}
