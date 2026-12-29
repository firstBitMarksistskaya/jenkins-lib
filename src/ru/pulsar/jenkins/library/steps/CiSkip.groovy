package ru.pulsar.jenkins.library.steps

import com.cloudbees.groovy.cps.NonCPS
import hudson.AbortException
import ru.pulsar.jenkins.library.IStepExecutor
import ru.pulsar.jenkins.library.configuration.JobConfiguration
import ru.pulsar.jenkins.library.ioc.ContextRegistry
import ru.pulsar.jenkins.library.utils.Logger

/**
 * Определяет, нужно ли пропустить сборку из-за тега в сообщении последнего коммита.
 */
class CiSkip implements Serializable {

    private static final String USER_CAUSE = 'hudson.model.Cause$UserIdCause'

    private final JobConfiguration config

    CiSkip(JobConfiguration config) {
        this.config = config
    }

    boolean run() {
        String tag = config.ciSkipTag?.trim()
        if (!tag) {
            return false
        }

        Logger.printLocation()

        IStepExecutor steps = ContextRegistry.getContext().getStepExecutor()

        if (steps.currentBuild().getBuildCauses(USER_CAUSE)) {
            Logger.println("Сборка запущена пользователем, тег $tag в сообщении коммита не проверяется")
            return false
        }

        String commit
        try {
            commit = readCommit('HEAD')
            String pullRequestHead = findPullRequestHead(commit)
            if (pullRequestHead) {
                commit = readCommit(pullRequestHead)
            }
        } catch (AbortException e) {
            Logger.println("Не удалось прочитать сообщение коммита, сборка не пропускается: ${e.message}")
            return false
        }

        if (!hasTag(commit, tag)) {
            return false
        }

        Logger.println("Сборка пропущена: сообщение последнего коммита содержит тег $tag")
        return true
    }

    // В команде нет символов % и ^, которые cmd.exe обрабатывает по-своему
    private static String readCommit(String revision) {
        return new Cmd("git cat-file commit $revision", false, true).run()
    }

    /**
     * Для pull request Jenkins может собирать не сам коммит, а результат его слияния с целевой веткой.
     * Такой коммит создает git-плагин: первый родитель - коммит pull request, второй - целевая ветка,
     * в сообщении указан хеш второго родителя. По хешу он отличается от слияния, сделанного разработчиком.
     *
     * @return хеш коммита pull request или null, если это обычный коммит
     */
    @NonCPS
    static String findPullRequestHead(String commit) {
        List<String> parents = headers(commit).findAll { it.startsWith('parent ') }.collect { it.substring(7).trim() }
        if (parents.size() == 2 && message(commit).startsWith("Merge commit '${parents[1]}'")) {
            return parents[0]
        }
        return null
    }

    @NonCPS
    static boolean hasTag(String commit, String tag) {
        return message(commit).toLowerCase().contains(tag.toLowerCase())
    }

    @NonCPS
    private static List<String> headers(String commit) {
        return commitLines(commit).takeWhile { !it.isEmpty() }
    }

    @NonCPS
    private static String message(String commit) {
        return commitLines(commit).dropWhile { !it.isEmpty() }.join('\n').trim()
    }

    // На Windows перед выводом git идет эхо команд, поэтому объект коммита начинается со строки tree
    @NonCPS
    private static List<String> commitLines(String commit) {
        return commit.readLines().dropWhile { !(it ==~ /tree [0-9a-f]{40,64}/) }
    }
}
