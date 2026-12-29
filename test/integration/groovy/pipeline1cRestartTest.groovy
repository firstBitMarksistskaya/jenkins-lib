import hudson.model.Result
import hudson.plugins.git.GitSCM
import org.jenkinsci.plugins.pipeline.modeldefinition.actions.RestartDeclarativePipelineAction
import org.jenkinsci.plugins.workflow.cps.CpsScmFlowDefinition
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.jenkinsci.plugins.workflow.job.WorkflowRun
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.jvnet.hudson.test.JenkinsRule

/**
 * Перезапуск выполняется штатным действием Jenkins "Restart from Stage".
 * Вместо vanessa-runner в репозитории лежит заглушка, которая пишет в лог имя вызванной команды.
 */
class pipeline1cRestartTest {

    @Rule
    public JenkinsRule rule = new JenkinsRule()

    @Rule
    public TemporaryFolder repo = new TemporaryFolder()

    @Before
    void setUp() {
        RuleBootstrapper.setup(rule)
        GitSCM.ALLOW_LOCAL_CHECKOUT = true
    }

    @After
    void tearDown() {
        GitSCM.ALLOW_LOCAL_CHECKOUT = false
    }

    @Test
    void "restart from quality stage should restore configuration and stashes"() {
        WorkflowJob job = createJob('init-ok')
        WorkflowRun original = rule.buildAndAssertSuccess(job)
        rule.assertLogContains('fake-vrunner init-dev', original)

        WorkflowRun restarted = restart(original, 'Проверка качества')

        rule.assertBuildStatusSuccess(restarted)
        rule.assertLogContains('fake-vrunner run-bdd', restarted)
        rule.assertLogNotContains('fake-vrunner init-dev', restarted)
        assertConfigurationWasReadOnce(restarted)

        // stash должны пережить и повторный перезапуск
        WorkflowRun restartedAgain = restart(restarted, 'Проверка качества')
        rule.assertBuildStatusSuccess(restartedAgain)
        rule.assertLogContains('fake-vrunner run-bdd', restartedAgain)
    }

    @Test
    void "restart from quality stage should remember failed infobase initialization"() {
        WorkflowJob job = createJob('init-broken')
        WorkflowRun original = rule.buildAndAssertStatus(Result.UNSTABLE, job)

        WorkflowRun restarted = restart(original, 'Проверка качества')

        rule.assertBuildStatus(Result.UNSTABLE, restarted)
        rule.assertLogNotContains('fake-vrunner run-bdd', restarted)
    }

    @Test
    void "restart from preparation and sonarqube stages should restore configuration"() {
        WorkflowJob job = createJob('init-ok')
        WorkflowRun original = rule.buildAndAssertSuccess(job)

        WorkflowRun fromPreparation = restart(original, 'Подготовка')
        rule.assertBuildStatusSuccess(fromPreparation)
        rule.assertLogContains('fake-vrunner init-dev', fromPreparation)
        rule.assertLogContains('fake-vrunner run-bdd', fromPreparation)
        assertConfigurationWasReadOnce(fromPreparation)

        WorkflowRun fromSonar = restart(fromPreparation, 'SonarQube')
        rule.assertBuildStatusSuccess(fromSonar)
        rule.assertLogNotContains('fake-vrunner', fromSonar)
        assertConfigurationWasReadOnce(fromSonar)
    }

    private WorkflowRun restart(WorkflowRun run, String stageName) {
        run.getAction(RestartDeclarativePipelineAction).run(stageName)
        rule.waitUntilNoActivityUpTo(120000)

        WorkflowRun restarted = run.parent.lastBuild
        assert restarted.number == run.number + 1
        return restarted
    }

    private static void assertConfigurationWasReadOnce(WorkflowRun run) {
        assert JenkinsRule.getLog(run).count('Debug overrides: profile key is unavailable, skip') +
            JenkinsRule.getLog(run).count('Debug overrides: resolved profile key') == 1
    }

    private WorkflowJob createJob(String initStep) {
        rule.createSlave('agent-1c', 'agent 8.3', null)

        writeRepoFile('Jenkinsfile', 'pipeline1C()\n')
        writeRepoFile('jobConfiguration.json', """{
            "stages": {"initSteps": true, "bdd": true},
            "initInfobase": {
                "initMethod": "fromSource",
                "runMigration": false,
                "additionalInitializationSteps": ["${initStep}"]
            },
            "bdd": {"vrunnerSteps": ["run-bdd"]}
        }""")
        writeRepoFile('oscript_modules/bin/vrunner', '''\
            #!/bin/sh
            echo "fake-vrunner $1"
            case "$1" in
                init-dev) mkdir -p build/ib && echo ib > build/ib/1Cv8.1CD ;;
                init-broken) exit 1 ;;
            esac
            '''.stripIndent())
        writeRepoFile('vrunner.bat', '''\
            @echo off
            echo fake-vrunner %1
            if "%1"=="init-dev" (
                if not exist build\\ib mkdir build\\ib
                echo ib> build\\ib\\1Cv8.1CD
            )
            if "%1"=="init-broken" exit /b 1
            exit /b 0
            '''.stripIndent().replace('\n', '\r\n'))

        git('init', '-b', 'main')
        git('config', 'core.autocrlf', 'false')
        git('add', '.')
        git('update-index', '--chmod=+x', 'oscript_modules/bin/vrunner')
        git('-c', 'user.name=test', '-c', 'user.email=test@example.com', '-c', 'commit.gpgsign=false', 'commit', '-m', 'init')

        WorkflowJob job = rule.createProject(WorkflowJob, 'restart')
        GitSCM scm = new GitSCM(GitSCM.createRepoList(repo.root.toURI().toString(), null),
            [new hudson.plugins.git.BranchSpec('main')], null, null, [])
        job.definition = new CpsScmFlowDefinition(scm, 'Jenkinsfile')
        return job
    }

    private void writeRepoFile(String path, String text) {
        File file = new File(repo.root, path)
        file.parentFile.mkdirs()
        file.setText(text, 'UTF-8')
    }

    private void git(String... args) {
        Process process = new ProcessBuilder(['git'] + args.toList()).directory(repo.root).redirectErrorStream(true).start()
        String output = process.inputStream.text
        assert process.waitFor() == 0: output
    }
}
