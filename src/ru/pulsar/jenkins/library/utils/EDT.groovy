package ru.pulsar.jenkins.library.utils

import ru.pulsar.jenkins.library.IStepExecutor
import ru.pulsar.jenkins.library.configuration.JobConfiguration

final class EDT {

    static String ringModule(JobConfiguration config) {
        return config.edtAgentLabel()
    }

    /**
     * Выполняет команды EDT с ограничением размера кучи JVM из параметра edtXmx.
     * Используется _JAVA_OPTIONS: JVM читает ее сама, и она приоритетнее -Xmx из параметров запуска JVM.
     * Если параметр не заполнен, окружение не меняется.
     */
    static def withXmx(IStepExecutor steps, JobConfiguration config, Closure body) {
        String xmx = config.edtXmx?.trim()
        if (!xmx) {
            return body()
        }

        if (!(xmx ==~ /[1-9]\d*[kKmMgG]/)) {
            throw new IllegalArgumentException(
                "Некорректное значение параметра edtXmx: '${xmx}'. Ожидается число с суффиксом k, m или g, например, 8g или 4096m"
            )
        }

        // Из нескольких -Xmx действует последний, поэтому свое значение добавляем в конец
        String currentOptions = steps.env()._JAVA_OPTIONS ?: ""
        String javaOptions = "$currentOptions -Xmx$xmx".trim()

        return steps.withEnv(["_JAVA_OPTIONS=$javaOptions".toString()], body)
    }

}

