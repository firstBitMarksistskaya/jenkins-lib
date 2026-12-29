import hudson.EnvVars
import hudson.model.Label
import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.jvnet.hudson.test.JenkinsRule

class logosConfigTest {

    @Rule
    public JenkinsRule rule = new JenkinsRule()

    @Before
    void configureGlobalGitLibraries() {
        RuleBootstrapper.setup(rule)
    }

    @Test
    void "empty logosConfig should keep LOGOS_CONFIG from environment"() {
        assertEffectiveLogosConfig('', 'fromEnvironment')
    }

    @Test
    void "filled logosConfig should override LOGOS_CONFIG from environment"() {
        assertEffectiveLogosConfig('fromJobConfiguration', 'fromJobConfiguration')
    }

    private void assertEffectiveLogosConfig(String logosConfig, String expected) {
        def pipeline = """
        import ru.pulsar.jenkins.library.utils.LogosConfig

        node {
            withEnv(['LOGOS_CONFIG=fromEnvironment']) {
                withEnv(LogosConfig.toEnv('$logosConfig')) {
                    if (isUnix()) {
                        cmd('echo "effective=[\$LOGOS_CONFIG]"')
                    } else {
                        cmd('echo effective=[%LOGOS_CONFIG%]')
                    }
                }
            }
        }
    """.stripIndent()
        final CpsFlowDefinition flow = new CpsFlowDefinition(pipeline, true)
        final WorkflowJob workflowJob = rule.createProject(WorkflowJob, 'project')
        workflowJob.definition = flow

        rule.assertLogContains("effective=[$expected]", rule.buildAndAssertSuccess(workflowJob))
    }

    @Test
    void "logosConfig should affect commands on all agents"() {
        assertLogosConfigOnAgents('fromJobConfiguration', 'fromJobConfiguration')
    }

    @Test
    void "empty logosConfig should keep LOGOS_CONFIG of agent"() {
        assertLogosConfigOnAgents('', 'fromAgent')
    }

    private void assertLogosConfigOnAgents(String logosConfig, String expected) {
        ['first', 'second'].each { label ->
            rule.createSlave(Label.get(label), new EnvVars('LOGOS_CONFIG', 'fromAgent'))
        }

        def pipeline = """
        def printLogosConfig(String place) {
            if (isUnix()) {
                cmd('echo "' + place + '=[\$LOGOS_CONFIG]"')
            } else {
                cmd('echo ' + place + '=[%LOGOS_CONFIG%]')
            }
        }

        node('first') {
            writeFile text: '{"logosConfig": "$logosConfig"}', file: 'jobConfiguration.json'
            jobConfiguration()
            printLogosConfig('first')
        }
        node('second') {
            printLogosConfig('second')
        }
    """.stripIndent()
        final CpsFlowDefinition flow = new CpsFlowDefinition(pipeline, true)
        final WorkflowJob workflowJob = rule.createProject(WorkflowJob, 'project')
        workflowJob.definition = flow

        def run = rule.buildAndAssertSuccess(workflowJob)
        rule.assertLogContains("first=[$expected]", run)
        rule.assertLogContains("second=[$expected]", run)
    }
}
