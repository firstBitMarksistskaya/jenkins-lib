import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.jvnet.hudson.test.JenkinsRule

class edtXmxTest {

    @Rule
    public JenkinsRule rule = new JenkinsRule()

    @Before
    void configureGlobalGitLibraries() {
        RuleBootstrapper.setup(rule)
    }

    @Test
    void "edtXmx should extend _JAVA_OPTIONS only for EDT commands"() {
        def pipeline = '''
        import ru.pulsar.jenkins.library.ioc.ContextRegistry
        import ru.pulsar.jenkins.library.utils.EDT

        node {
            def config = jobConfiguration()
            config.edtXmx = '256m'
            def steps = ContextRegistry.getContext().getStepExecutor()

            withEnv(['_JAVA_OPTIONS=-Dfoo=bar']) {
                EDT.withXmx(steps, config) {
                    echo "inside: [${env._JAVA_OPTIONS}]"
                }
                echo "outside: [${env._JAVA_OPTIONS}]"
            }
        }
    '''.stripIndent()
        final CpsFlowDefinition flow = new CpsFlowDefinition(pipeline, false)
        final WorkflowJob workflowJob = rule.createProject(WorkflowJob, 'project')
        workflowJob.definition = flow

        def run = rule.buildAndAssertSuccess(workflowJob)
        rule.assertLogContains('inside: [-Dfoo=bar -Xmx256m]', run)
        rule.assertLogContains('outside: [-Dfoo=bar]', run)
    }
}
