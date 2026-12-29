import hudson.model.Label
import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.jvnet.hudson.test.JenkinsRule

class createInfobaseTest {

    @Rule
    public JenkinsRule rule = new JenkinsRule()

    @Before
    void configureGlobalGitLibraries() {
        RuleBootstrapper.setup(rule)
    }

    @Test
    void "createInfobase should copy read-only template and make the copy writable"() {
        def pipeline = '''
        node('agent') {
            writeFile file: 'template dir/Эталон.1CD', text: 'template', encoding: 'UTF-8'
            if (isUnix()) {
                sh "chmod a-w 'template dir/Эталон.1CD'"
            } else {
                bat 'attrib +R "template dir\\\\*.1CD"'
            }
            writeFile file: 'jobConfiguration.json', encoding: 'UTF-8',
                text: '{"initInfobase": {"templateDBPath": "template dir/Эталон.1CD"}}'

            createInfobase jobConfiguration()

            echo "copied=[${readFile('build/ib/1Cv8.1CD')}]"
            writeFile file: 'build/ib/1Cv8.1CD', text: 'changed'
            echo "rewritten=[${readFile('build/ib/1Cv8.1CD')}]"
        }
    '''.stripIndent()

        rule.createSlave(Label.get('agent'))
        final CpsFlowDefinition flow = new CpsFlowDefinition(pipeline, true)
        final WorkflowJob workflowJob = rule.createProject(WorkflowJob, 'project-create-infobase')
        workflowJob.definition = flow

        def build = rule.buildAndAssertSuccess(workflowJob)
        rule.assertLogContains('copied=[template]', build)
        rule.assertLogContains('rewritten=[changed]', build)
    }
}
