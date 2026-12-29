import hudson.model.Result
import org.apache.commons.io.IOUtils
import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.jvnet.hudson.test.JenkinsRule

import java.nio.charset.StandardCharsets

class jobConfigurationTest {

    @Rule
    public JenkinsRule rule = new JenkinsRule()

    @Before
    void configureGlobalGitLibraries() {
        RuleBootstrapper.setup(rule)
    }

    @Test
    void "jobConfiguration should not fail without file"() {

        def pipeline = """
        pipeline {
            agent any
            stages {
                stage('test') {
                    steps {
                        echo jobConfiguration().toString()
                    }
                }
            }
        } 
    """.stripIndent()
        final CpsFlowDefinition flow = new CpsFlowDefinition(pipeline, true)
        final WorkflowJob workflowJob = rule.createProject(WorkflowJob, 'project')
        workflowJob.definition = flow

        rule.buildAndAssertSuccess(workflowJob)
    }

    @Test
    void "jobConfiguration should merge configurations"() {

        def file = IOUtils.resourceToString(
            'jobConfiguration.json',
            StandardCharsets.UTF_8,
            this.getClass().getClassLoader()
        )

        def writeFile = """
            writeFile text: \"\"\"$file\"\"\", file: 'jobConfiguration.json'
        """

        def pipeline = """
        pipeline {
            agent any
            stages {
                stage('test') {
                    steps {
                        $writeFile
                        echo jobConfiguration().toString()
                    }
                }
            }
        } 
    """.stripIndent()
        final CpsFlowDefinition flow = new CpsFlowDefinition(pipeline, true)
        final WorkflowJob workflowJob = rule.createProject(WorkflowJob, 'project')
        workflowJob.definition = flow

        def run = rule.buildAndAssertSuccess(workflowJob)
        rule.assertLogContains("v8version='8.3.12.1500'", run)
        rule.assertLogContains("sonarScannerToolName='sonar-scanner'", run)
        rule.assertLogContains("initMethod=FROM_SOURCE", run)
        rule.assertLogContains("dbgsPath=C:\\Program files\\1cv8\\8.3.12.1500\\bin\\dbgs.exe", run)
        rule.assertLogContains("coverage41CPath=C:\\coverage\\Coverage41C.exe", run)
    }

    @Test
    void "jobConfiguration should apply custom global config from file"() {
        def run = rule.buildAndAssertSuccess(createCustomGlobalConfigJob(
            'ci/global.json',
            "writeFile text: '$CUSTOM_GLOBAL_CONFIG', file: 'ci/global.json', encoding: 'UTF-8'"
        ))

        assertCustomGlobalConfigApplied(run)
    }

    @Test
    void "jobConfiguration should apply custom global config from url"() {
        def file = new File(rule.jenkins.rootDir, 'userContent/global.json')
        file.parentFile.mkdirs()
        file.setText(CUSTOM_GLOBAL_CONFIG, 'UTF-8')

        def run = rule.buildAndAssertSuccess(createCustomGlobalConfigJob("${rule.getURL()}userContent/global.json"))

        assertCustomGlobalConfigApplied(run)
    }

    @Test
    void "jobConfiguration should fail when custom global config is unavailable"() {
        def run = rule.buildAndAssertStatus(Result.FAILURE, createCustomGlobalConfigJob('ci/missing.json'))
        rule.assertLogContains('ci/missing.json', run)
        rule.assertLogNotContains('JobConfiguration{', run)
    }

    @Test
    void "jobConfiguration should fail when custom global config url is unavailable"() {
        def run = rule.buildAndAssertStatus(
            Result.FAILURE,
            createCustomGlobalConfigJob("${rule.getURL()}userContent/missing.json")
        )
        rule.assertLogContains('404', run)
        rule.assertLogNotContains('JobConfiguration{', run)
    }

    @Test
    void "jobConfiguration should not print invalid custom global config"() {
        def run = rule.buildAndAssertStatus(Result.FAILURE, createCustomGlobalConfigJob(
            'ci/global.json',
            """writeFile text: '{"v8version": "topSecret", oops', file: 'ci/global.json'"""
        ))
        rule.assertLogContains('ci/global.json', run)
        rule.assertLogNotContains('topSecret', run)
    }

    private static final String CUSTOM_GLOBAL_CONFIG =
        '{"defaultBranch": "ветка", "srcDir": "fromCustom"}'

    private WorkflowJob createCustomGlobalConfigJob(String source, String prepare = '') {
        def pipeline = """
        node {
            $prepare
            writeFile text: '{"customGlobalConfig": "$source", "srcDir": "fromProject"}', file: 'jobConfiguration.json'
            def config = jobConfiguration()
            echo config.toString()
            echo "nonAscii=\${config.defaultBranch == 'ветка'}"
        }
    """.stripIndent()
        final WorkflowJob workflowJob = rule.createProject(WorkflowJob, 'project')
        workflowJob.definition = new CpsFlowDefinition(pipeline, true)
        return workflowJob
    }

    private void assertCustomGlobalConfigApplied(run) {
        rule.assertLogContains("srcDir='fromProject'", run)
        rule.assertLogContains("nonAscii=true", run)
        rule.assertLogContains("v8version='8.3'", run)
    }
}
