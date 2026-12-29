import ru.pulsar.jenkins.library.configuration.JobConfiguration
import ru.pulsar.jenkins.library.ioc.ContextRegistry
import ru.pulsar.jenkins.library.steps.CiSkip

boolean call(JobConfiguration config) {
    ContextRegistry.registerDefaultContext(this)

    return new CiSkip(config).run()
}
