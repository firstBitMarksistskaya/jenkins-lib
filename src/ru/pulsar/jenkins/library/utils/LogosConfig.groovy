package ru.pulsar.jenkins.library.utils

class LogosConfig {

    static final String ENV_NAME = "LOGOS_CONFIG"

    // Переменная среды сборки, в которой настройка из jobConfiguration.json передается на все стадии
    static final String BUILD_ENV_NAME = "JENKINS_LIB_LOGOS_CONFIG"

    /**
     * Переменные среды с настройками logos для передачи в withEnv.
     * Если настройка не заполнена, возвращается пустой список,
     * чтобы не затирать значение LOGOS_CONFIG, уже заданное в окружении.
     */
    static List<String> toEnv(String logosConfig) {
        if (logosConfig == null || logosConfig.trim().isEmpty()) {
            return []
        }
        return [ENV_NAME + "=" + logosConfig]
    }
}
