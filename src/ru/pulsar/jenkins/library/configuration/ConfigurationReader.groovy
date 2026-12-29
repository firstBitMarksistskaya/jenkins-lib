package ru.pulsar.jenkins.library.configuration

import com.cloudbees.groovy.cps.NonCPS
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.MapperFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import hudson.AbortException
import org.apache.commons.beanutils.BeanUtilsBean
import org.apache.commons.beanutils.ConvertUtilsBean
import ru.pulsar.jenkins.library.IStepExecutor
import ru.pulsar.jenkins.library.configuration.notification.IMNotificationOptions
import ru.pulsar.jenkins.library.configuration.notification.email.EmailExtConfiguration
import ru.pulsar.jenkins.library.ioc.ContextRegistry
import ru.pulsar.jenkins.library.utils.Logger

import static java.util.Collections.emptySet

class ConfigurationReader implements Serializable {

    private static ObjectMapper mapper
    private static BeanUtilsBean beanUtilsBean

    static {
        mapper = new ObjectMapper()
        mapper.configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES, true)

        beanUtilsBean = new BeanUtilsBean(new ConvertUtilsBean() {
            @Override
            @NonCPS
            Object convert(String value, Class clazz) {
                if (clazz.isEnum()) {
                    return Enum.valueOf(clazz, value)
                } else {
                    return super.convert(value, clazz)
                }
            }
        })
    }

    private static final String DEFAULT_CONFIGURATION_RESOURCE = 'globalConfiguration.json'
    private static final String CUSTOM_GLOBAL_CONFIG_DOWNLOAD_PATH = 'build/customGlobalConfig.json'

    static JobConfiguration create() {
        IStepExecutor steps = ContextRegistry.getContext().getStepExecutor()

        def globalConfig = steps.libraryResource DEFAULT_CONFIGURATION_RESOURCE

        def globalConfiguration = mapper.readValue(globalConfig, JobConfiguration.class)

        return globalConfiguration
    }

    static JobConfiguration create(String config) {
        def globalConfiguration = create()
        def jobConfiguration = mapper.readValue(config, JobConfiguration.class)

        String customGlobalConfig = jobConfiguration.customGlobalConfig?.trim()
        if (customGlobalConfig) {
            String customConfig = loadCustomGlobalConfig(customGlobalConfig)
            jobConfiguration = applyToCustomGlobalConfig(customGlobalConfig, customConfig, config)
        }

        return mergeConfigurations(globalConfiguration, jobConfiguration)
    }

    private static String loadCustomGlobalConfig(String source) {
        IStepExecutor steps = ContextRegistry.getContext().getStepExecutor()

        Logger.println("Загрузка пользовательского глобального конфига: $source")

        String path = source
        if (source ==~ /(?i)https?:\/\/.*/) {
            // Через файл, а не через тело ответа, чтобы кодировка не зависела от заголовков сервера.
            path = CUSTOM_GLOBAL_CONFIG_DOWNLOAD_PATH
            steps.httpRequest(source, path, 'NONE', false)
        }

        if (!steps.fileExists(path)) {
            throw new AbortException("Не найден пользовательский глобальный конфиг: $source")
        }

        return steps.readFile(path, 'UTF-8')
    }

    /**
     * Накладывает конфиг проекта на пользовательский глобальный конфиг.
     * Слияние выполняется до десериализации, чтобы значения по умолчанию из классов настроек
     * не затирали то, что задано в пользовательском конфиге и не указано в проекте.
     */
    @NonCPS
    private static JobConfiguration applyToCustomGlobalConfig(String source, String customConfig, String projectConfig) {
        JsonNode customNode
        try {
            customNode = mapper.readTree(customConfig)
            // Проверяем и типы значений, чтобы ошибка указывала на источник, а не на конфиг проекта.
            mapper.readValue(customConfig, JobConfiguration.class)
        } catch (JsonProcessingException e) {
            // Сообщение Jackson может содержать фрагмент конфига, поэтому в лог выводим только позицию.
            def location = e.location
            String position = location == null ? "" : " (строка ${location.lineNr}, позиция ${location.columnNr})"
            throw new AbortException("Некорректный пользовательский глобальный конфиг $source$position")
        }

        if (!(customNode instanceof ObjectNode)) {
            throw new AbortException("Некорректный пользовательский глобальный конфиг $source: ожидается объект JSON")
        }

        ObjectNode merged = (ObjectNode) customNode
        mergeJson(merged, (ObjectNode) mapper.readTree(projectConfig))
        return mapper.treeToValue(merged, JobConfiguration.class)
    }

    @NonCPS
    private static void mergeJson(ObjectNode base, ObjectNode toMerge) {
        toMerge.fields().each { entry ->
            JsonNode value = entry.value
            if (value.isNull()) {
                return
            }
            // Имена свойств в конфигурации не зависят от регистра.
            String key = base.fieldNames().find { it.equalsIgnoreCase(entry.key) } ?: entry.key
            JsonNode baseValue = base.get(key)
            if (baseValue instanceof ObjectNode && value instanceof ObjectNode) {
                mergeJson(baseValue, value)
            } else {
                base.set(key, value)
            }
        }
    }

    private static JobConfiguration mergeConfigurations(
        JobConfiguration baseConfiguration,
        JobConfiguration configurationToMerge
    ) {
        def nonMergeableSettings = Arrays.asList(
            "secrets",
            "stageFlags",
            "timeoutOptions",
            "initInfoBaseOptions",
            "extensions",
            "bddOptions",
            "sonarQubeOptions",
            "smokeTestOptions",
            "coverageOptions",
            "yaxunitOptions",
            "syntaxCheckOptions",
            "resultsTransformOptions",
            "archiveInfobase",
            "notificationsOptions",
            "emailNotificationOptions",
            "alwaysEmailOptions",
            "successEmailOptions",
            "failureEmailOptions",
            "unstableEmailOptions",
            "recipientProviders",
            "imNotificationOptions"
        ).toSet()

        mergeObjects(baseConfiguration, configurationToMerge, nonMergeableSettings)
        mergeInitInfoBaseOptions(baseConfiguration.initInfoBaseOptions, configurationToMerge.initInfoBaseOptions)
        mergeBddOptions(baseConfiguration.bddOptions, configurationToMerge.bddOptions)
        mergeSyntaxCheckOptions(baseConfiguration.syntaxCheckOptions, configurationToMerge.syntaxCheckOptions)
        mergeNotificationsOptions(baseConfiguration.notificationsOptions, configurationToMerge.notificationsOptions)

        return baseConfiguration
    }

    @NonCPS
    private static <T extends Object> void mergeObjects(T baseObject, T objectToMerge, Set<String> nonMergeableSettings) {
        if (baseObject instanceof Map || objectToMerge instanceof Map) {
            return
        }
        beanUtilsBean.describe(objectToMerge).entrySet().stream()
            .filter({ e -> e.getValue() != null })
            .filter({ e -> e.getKey() != "class" })
            .filter({ e -> e.getKey() != "metaClass" })
            .filter({ e -> !nonMergeableSettings.contains(e.getKey()) })
            .forEach { e ->
                beanUtilsBean.setProperty(baseObject, e.getKey(), e.getValue())
            }

        nonMergeableSettings.forEach({ key ->
            if (!baseObject.hasProperty(key)) {
                return
            }
            if (objectToMerge == null) {
                return
            }
            mergeObjects(
                baseObject[key],
                objectToMerge[key],
                nonMergeableSettings
            )
        })
    }

    @NonCPS
    private static void mergeInitInfoBaseOptions(InitInfoBaseOptions baseObject, InitInfoBaseOptions objectToMerge) {
        if (objectToMerge == null) {
            return
        }
        mergeInitInfoBaseAdditionalInitializationSteps(baseObject, objectToMerge)
        mergeInitInfoBaseExtensions(baseObject, objectToMerge)
    }

    @NonCPS
    private static void mergeInitInfoBaseAdditionalInitializationSteps(InitInfoBaseOptions baseObject, InitInfoBaseOptions objectToMerge) {
        if (objectToMerge.additionalInitializationSteps == null) {
            return
        }
        baseObject.additionalInitializationSteps = objectToMerge.additionalInitializationSteps.clone()
    }


    @NonCPS
    private static void mergeInitInfoBaseExtensions(InitInfoBaseOptions baseObject, InitInfoBaseOptions objectToMerge) {
        if (objectToMerge.extensions == null) {
            return
        }
        baseObject.extensions = objectToMerge.extensions.clone()
    }

    @NonCPS
    private static void mergeBddOptions(BddOptions baseObject, BddOptions objectToMerge) {
        if (objectToMerge == null || objectToMerge.vrunnerSteps == null) {
            return
        }
        baseObject.vrunnerSteps = objectToMerge.vrunnerSteps.clone()
    }

    @NonCPS
    private static void mergeSyntaxCheckOptions(SyntaxCheckOptions baseObject, SyntaxCheckOptions objectToMerge) {
        if (objectToMerge == null || objectToMerge.checkModes == null) {
            return
        }
        baseObject.checkModes = objectToMerge.checkModes.clone()
    }

    private static void mergeNotificationsOptions(NotificationsOptions baseObject, NotificationsOptions objectToMerge) {
        if (objectToMerge == null) {
            return
        }

        mergeImNotificationOptions(baseObject, objectToMerge)

        def emailNotificationOptionsBase = baseObject.emailNotificationOptions
        def emailNotificationOptionsToMerge = objectToMerge.emailNotificationOptions

        if (emailNotificationOptionsToMerge != null) {
            mergeEmailExtConfiguration(
                emailNotificationOptionsBase.successEmailOptions,
                emailNotificationOptionsToMerge.successEmailOptions
            )
            mergeEmailExtConfiguration(
                emailNotificationOptionsBase.failureEmailOptions,
                emailNotificationOptionsToMerge.failureEmailOptions
            )
            mergeEmailExtConfiguration(
                emailNotificationOptionsBase.unstableEmailOptions,
                emailNotificationOptionsToMerge.unstableEmailOptions
            )
            mergeEmailExtConfiguration(
                emailNotificationOptionsBase.alwaysEmailOptions,
                emailNotificationOptionsToMerge.alwaysEmailOptions
            )
        }
    }

    @NonCPS
    private static void mergeImNotificationOptions(NotificationsOptions baseObject, NotificationsOptions objectToMerge) {
        if (objectToMerge.imNotificationOptions == null || objectToMerge.imNotificationOptions.isEmpty()) {
            return
        }
        if (baseObject.imNotificationOptions == null) {
            baseObject.imNotificationOptions = [:]
        }
        objectToMerge.imNotificationOptions.each { key, opts ->
            IMNotificationOptions baseOpts = baseObject.imNotificationOptions[key]
            if (baseOpts == null) {
                baseObject.imNotificationOptions[key] = opts
            } else {
                mergeObjects(baseOpts, opts, emptySet())
            }
        }
    }

    @NonCPS
    private static void mergeEmailExtConfiguration(EmailExtConfiguration baseObject, EmailExtConfiguration objectToMerge) {
        if (objectToMerge != null && objectToMerge.recipientProviders != null) {
            baseObject.recipientProviders = objectToMerge.recipientProviders.clone()
        }

        if (objectToMerge != null && objectToMerge.directRecipients != null) {
            baseObject.directRecipients = objectToMerge.directRecipients.clone()
        }
    }
}
