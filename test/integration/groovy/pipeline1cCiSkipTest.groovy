import hudson.model.Cause
import hudson.model.Label
import hudson.model.Result
import hudson.plugins.git.BranchSpec
import hudson.plugins.git.GitSCM
import org.jenkinsci.plugins.workflow.cps.CpsScmFlowDefinition
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.jenkinsci.plugins.workflow.job.WorkflowRun
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.jvnet.hudson.test.JenkinsRule

class pipeline1cCiSkipTest {

    private static final String SKIPPED = 'Сборка пропущена: сообщение последнего коммита содержит тег'

    @Rule
    public JenkinsRule rule = new JenkinsRule()

    @Rule
    public TemporaryFolder repo = new TemporaryFolder()

    @Before
    void setUp() {
        RuleBootstrapper.setup(rule)
        GitSCM.ALLOW_LOCAL_CHECKOUT = true
        rule.createSlave(Label.get('agent'))
        git('init', '-b', 'main')
    }

    @After
    void tearDown() {
        GitSCM.ALLOW_LOCAL_CHECKOUT = false
    }

    @Test
    void "build should be skipped by tag in commit message"() {
        commitFiles('{"ciSkipTag": "[CI SKIP]"}', 'Правка README [ci skip]')

        WorkflowRun build = rule.buildAndAssertStatus(Result.NOT_BUILT, createJob())

        rule.assertLogContains(SKIPPED, build)
        // Агента занимает только pre-stage
        assert JenkinsRule.getLog(build).count('[Pipeline] node') == 1
        rule.assertLogNotContains('Email notifications are disabled', build)
    }

    @Test
    void "build started by user should not be skipped"() {
        commitFiles('{"ciSkipTag": "[CI SKIP]"}', 'Правка README [ci skip]')

        def build = createJob().scheduleBuild2(0, new hudson.model.CauseAction(new Cause.UserIdCause()))

        rule.assertLogContains('Email notifications are disabled', rule.assertBuildStatusSuccess(build))
    }

    @Test
    void "tag should be ignored by default"() {
        commitFiles('{}', 'Правка README [ci skip]')

        rule.assertLogNotContains(SKIPPED, rule.buildAndAssertSuccess(createJob()))
    }

    @Test
    void "tag should be read from pull request commit when target branch is merged by jenkins"() {
        commitFiles('{"ciSkipTag": "[CI SKIP]"}', 'Начальный коммит')
        git('checkout', '-b', 'feature')
        commit('Правка в pull request [ci skip]')
        git('checkout', 'main')
        commit('Изменение в целевой ветке')
        String target = git('rev-parse', 'HEAD').trim()
        // Те же действия выполняет git-плагин (MergeWithGitSCMExtension)
        git('checkout', '--detach', 'feature')
        git('merge', target)
        git('branch', '-f', 'main', 'HEAD')

        rule.assertLogContains(SKIPPED, rule.buildAndAssertStatus(Result.NOT_BUILT, createJob()))
    }

    private WorkflowJob createJob() {
        WorkflowJob job = rule.createProject(WorkflowJob, 'ci-skip')
        GitSCM scm = new GitSCM(GitSCM.createRepoList(repo.root.toURI().toString(), null),
            [new BranchSpec('main')], null, null, [])
        job.definition = new CpsScmFlowDefinition(scm, 'Jenkinsfile')
        return job
    }

    private void commitFiles(String configuration, String message) {
        new File(repo.root, 'Jenkinsfile').setText('pipeline1C()\n', 'UTF-8')
        new File(repo.root, 'jobConfiguration.json').setText(configuration, 'UTF-8')
        git('add', '.')
        commit(message)
    }

    private void commit(String message) {
        File messageFile = new File(repo.root, '.git/test-message')
        messageFile.setText(message, 'UTF-8')
        git('commit', '--allow-empty', '-F', messageFile.absolutePath)
    }

    private String git(String... args) {
        List<String> command = ['git', '-c', 'user.name=test', '-c', 'user.email=test@example.com',
                                '-c', 'commit.gpgsign=false'] + args.toList()
        Process process = new ProcessBuilder(command).directory(repo.root).redirectErrorStream(true).start()
        String output = process.inputStream.text
        assert process.waitFor() == 0: output
        return output
    }
}
