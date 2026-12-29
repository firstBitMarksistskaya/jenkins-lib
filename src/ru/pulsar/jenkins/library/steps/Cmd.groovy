package ru.pulsar.jenkins.library.steps

import ru.pulsar.jenkins.library.IStepExecutor
import ru.pulsar.jenkins.library.ioc.ContextRegistry
import ru.pulsar.jenkins.library.utils.LogosConfig

class Cmd implements Serializable {

    private String script;
    private boolean returnStatus
    private boolean returnStdout
    private String encoding = 'UTF-8'

    Cmd(String script, boolean returnStatus = false, boolean returnStdout = false) {
        this.script = script
        this.returnStatus = returnStatus
        this.returnStdout = returnStdout
    };

    def run() {
        IStepExecutor steps = ContextRegistry.getContext().getStepExecutor()

        if (returnStatus & returnStdout) {
            steps.error("returnStatus and returnStdout are not supported at the same time")
        }

        def env = steps.env()
        List<String> logosConfig = LogosConfig.toEnv(env[LogosConfig.BUILD_ENV_NAME] as String)
        if (logosConfig.isEmpty()) {
            return runScript(steps)
        }

        def returnValue
        steps.withEnv(logosConfig) {
            returnValue = runScript(steps)
        }

        return returnValue
    }

    private def runScript(IStepExecutor steps) {
        def returnValue

        if (steps.isUnix()) {
            returnValue = steps.sh("$script", returnStatus, returnStdout, encoding)
        } else {
            returnValue = steps.bat("chcp 65001 > nul \n$script", returnStatus, returnStdout, encoding)
        }
        
        return returnValue
    }
}
