package ru.pulsar.jenkins.library.configuration;

import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.configuration.notification.TelegramNotificationOptions;
import ru.pulsar.jenkins.library.configuration.sonarqube.GenericIssueFormat;
import ru.pulsar.jenkins.library.utils.TestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static ru.pulsar.jenkins.library.configuration.BranchAnalysisConfiguration.AUTO;

class ConfigurationReaderTest {

  @BeforeEach
  void setUp() {
    TestUtils.setupMockedContext();
  }

  @Test
  void testCreateJobConfigurationObject() throws IOException {
    // given
    String config = IOUtils.resourceToString(
      "jobConfiguration.json",
      StandardCharsets.UTF_8,
      this.getClass().getClassLoader()
    );

    // when
    JobConfiguration jobConfiguration = ConfigurationReader.create(config);

    // then
    assertThat(jobConfiguration.getV8version()).isEqualTo("8.3.14.1944");
    assertThat(jobConfiguration.getEdtVersion()).isEqualTo("2021.3.4:x86_64");

    assertThat(jobConfiguration.getSonarQubeOptions().getSonarScannerToolName()).isEqualTo("sonar-scanner");
    assertThat(jobConfiguration.getSonarQubeOptions().getSonarQubeInstallation()).isEqualTo("qa");
    assertThat(jobConfiguration.getSonarQubeOptions().getUseSonarScannerFromPath()).isTrue();
    assertThat(jobConfiguration.getSonarQubeOptions().getBranchAnalysisConfiguration()).isEqualTo(AUTO);

    assertThat(jobConfiguration.getCoverageOptions().getDbgsPath()).isEqualTo("/opt/1cv8/current/dbgs");
    assertThat(jobConfiguration.getCoverageOptions().getCoverage41CPath()).isEqualTo("Coverage41C");

    assertThat(jobConfiguration.getSecrets())
      .hasFieldOrPropertyWithValue("storage", "1234")
      .hasFieldOrPropertyWithValue("storagePath", "UNKNOWN_ID")
      .hasFieldOrPropertyWithValue("telegramChatId", "UNKNOWN_ID")
      .hasFieldOrPropertyWithValue("telegramChatIdOtherBranches", "custom-other-telegram-chat")
    ;

    assertThat(jobConfiguration.getSyntaxCheckOptions().getCheckModes()).hasSize(4);

    ResultsTransformOptions resultsTransformOptions = jobConfiguration.getResultsTransformOptions();
    assertThat(resultsTransformOptions.getTransformer()).isEqualTo(ResultsTransformerType.STEBI);
    assertThat(resultsTransformOptions.getGenericIssueFormat()).isEqualTo(GenericIssueFormat.GENERIC_ISSUE);
    assertThat(resultsTransformOptions.getRemoveSupport()).isFalse();
    assertThat(resultsTransformOptions.getSupportLevel()).isZero();

    assertThat(jobConfiguration.getSmokeTestOptions().getVrunnerSettings()).contains("./tools/vrunner-smoke.json");
    assertThat(jobConfiguration.getSmokeTestOptions().isPublishToAllureReport()).isFalse();
    assertThat(jobConfiguration.getSmokeTestOptions().isPublishToJUnitReport()).isTrue();
    assertThat(jobConfiguration.getSmokeTestOptions().getCoverage()).isTrue();
    assertThat(jobConfiguration.getSmokeTestOptions().getDbgsPort()).isEqualTo(1555);

    assertThat(jobConfiguration.getYaxunitOptions().getDbgsPort()).isEqualTo(1550);

    assertThat(jobConfiguration.getInitInfoBaseOptions().getRunMigration()).isFalse();
    assertThat(jobConfiguration.getInitInfoBaseOptions().getArchiveInfobase().getOnAlways()).isTrue();
    assertThat(jobConfiguration.getInitInfoBaseOptions().getAdditionalInitializationSteps()).contains("vanessa --settings ./tools/vrunner.first.json");

    assertThat(jobConfiguration.getBddOptions().getEffectiveVrunnerSteps()).contains("vanessa --settings ./tools/vrunner.json");
    assertThat(jobConfiguration.getBddOptions().getCoverage()).isFalse();

    assertThat(jobConfiguration.getLogosConfig()).isEqualTo("logger.rootLogger=DEBUG");

    assertThat(jobConfiguration.getTimeoutOptions().getBdd()).isEqualTo(120);
    assertThat(jobConfiguration.getTimeoutOptions().getZipInfoBase()).isEqualTo(123);

    assertThat(jobConfiguration.getNotificationsOptions().getEmailNotificationOptions().getOnAlways()).isTrue();
    assertThat(jobConfiguration.getNotificationsOptions().getEmailNotificationOptions().getOnSuccess()).isFalse();
    assertThat(jobConfiguration.getNotificationsOptions().getEmailNotificationOptions().getAlwaysEmailOptions().getAttachLog()).isTrue();
    assertThat(jobConfiguration.getNotificationsOptions().getEmailNotificationOptions().getAlwaysEmailOptions().getRecipientProviders()).hasSize(2);
    assertThat(jobConfiguration.getNotificationsOptions().getEmailNotificationOptions().getAlwaysEmailOptions().getDirectRecipients()).hasSize(2);

    assertThat(jobConfiguration.getNotificationsOptions().getEmailNotificationOptions().getFailureEmailOptions().getDirectRecipients()).isEmpty();
    assertThat(jobConfiguration.getNotificationsOptions().getEmailNotificationOptions().getFailureEmailOptions().getRecipientProviders()).hasSize(1);

    TelegramNotificationOptions telegram = (TelegramNotificationOptions) jobConfiguration.getNotificationsOptions().getImNotificationOptions().get("telegram");
    assertThat(telegram.getOnAlways()).isFalse();
    assertThat(telegram.getOnFailure()).isTrue();
    assertThat(telegram.getUseHttpProxy()).isTrue();
    assertThat(telegram.getUseOtherBranchesChat()).isTrue();

    assertThat(jobConfiguration.getNotificationsOptions().getImNotificationOptions())
      .containsOnlyKeys("telegram", "discordWebhook", "discordBot");
  }

  @Test
  void telegramUseHttpProxyDefaultsToFalse() {
    JobConfiguration defaults = ConfigurationReader.create();

    TelegramNotificationOptions telegram = (TelegramNotificationOptions) defaults.getNotificationsOptions().getImNotificationOptions().get("telegram");
    assertThat(telegram.getUseHttpProxy()).isFalse();
    assertThat(telegram.getUseOtherBranchesChat()).isFalse();
  }

  @Test
  void testV8AgentLabel() throws IOException {
    // given
    String config = IOUtils.resourceToString(
            "jobConfiguration.json",
            StandardCharsets.UTF_8,
            this.getClass().getClassLoader()
    );

    // when
    JobConfiguration jobConfiguration = ConfigurationReader.create(config);

    // then
    assertThat(jobConfiguration.v8AgentLabel()).isEqualTo("8.3.14.1944");
  }

  @Test
  void testEdtAgentLabel() throws IOException {
    // given
    String config = IOUtils.resourceToString(
            "jobConfiguration.json",
            StandardCharsets.UTF_8,
            this.getClass().getClassLoader()
    );

    // when
    JobConfiguration jobConfiguration = ConfigurationReader.create(config);

    // then
    assertThat(jobConfiguration.edtAgentLabel()).isEqualTo("edt@2021.3.4:x86_64");
  }

  @Test
  void testInfoBaseFromFiles() throws IOException {
    // given
    String config = IOUtils.resourceToString(
            "jobConfiguration.json",
            StandardCharsets.UTF_8,
            this.getClass().getClassLoader()
    );

    // when
    JobConfiguration jobConfiguration = ConfigurationReader.create(config);

    // then
    assertThat(jobConfiguration.infoBaseFromFiles()).isFalse();
  }

  @Test
  void testBddVrunnerStepsUsesVrunnerSettingsByDefault() {
    // given - конфигурация без явного указания vrunnerSteps, но с кастомным vrunnerSettings
    String config =
            """
            { 
              "bdd": {
                "vrunnerSettings": "./custom/vrunner.json" 
              } 
            }
            """;

    // when
    JobConfiguration jobConfiguration = ConfigurationReader.create(config);

    // then - vrunnerSteps должен быть null (не задан явно)
    assertThat(jobConfiguration.getBddOptions().getVrunnerSteps()).isNull();

    // effectiveVrunnerSteps должен использовать значение из vrunnerSettings
    String[] steps = jobConfiguration.getBddOptions().getEffectiveVrunnerSteps();
    String vrunnerSettings = jobConfiguration.getBddOptions().getVrunnerSettings();

    assertThat(vrunnerSettings).isEqualTo("./custom/vrunner.json");
    assertThat(steps).hasSize(1);
    assertThat(steps[0]).isEqualTo("vanessa --settings ./custom/vrunner.json");
  }

  @Test
  void testBddVrunnerStepsExplicitValueOverridesDefault() throws IOException {
    // given - конфигурация с явным указанием vrunnerSteps
    String config = "{ \"bdd\": { \"vrunnerSettings\": \"./custom/vrunner.json\", \"vrunnerSteps\": [\"vanessa --settings ./explicit.json\"] } }";

    // when
    JobConfiguration jobConfiguration = ConfigurationReader.create(config);

    // then - явно заданный vrunnerSteps не должен использовать vrunnerSettings
    assertThat(jobConfiguration.getBddOptions().getVrunnerSteps()).hasSize(1);
    assertThat(jobConfiguration.getBddOptions().getVrunnerSteps()[0])
        .isEqualTo("vanessa --settings ./explicit.json");
  }

  @Test
  void customGlobalConfigIsAppliedBetweenLibraryAndProjectConfigs() {
    mockCustomGlobalConfig("""
      {
        "v8version": "8.3.20.1000",
        "defaultBranch": "develop",
        "stages": { "bdd": true, "smoke": true },
        "timeout": { "bdd": 30 },
        "syntaxCheck": { "checkModes": ["-Server", "-ThinClient"] },
        "notifications": { "telegram": { "onAlways": false, "onFailure": true } }
      }
      """);

    JobConfiguration jobConfiguration = ConfigurationReader.create("""
      {
        "customGlobalConfig": "ci/global.json",
        "V8Version": "8.3.25.1000",
        "defaultBranch": null,
        "stages": { "smoke": false },
        "syntaxCheck": { "checkModes": ["-WebClient"] },
        "notifications": { "telegram": { "onSuccess": true } }
      }
      """);

    // проект важнее пользовательского конфига, регистр имён не важен
    assertThat(jobConfiguration.getV8version()).isEqualTo("8.3.25.1000");
    assertThat(jobConfiguration.getStageFlags().getSmoke()).isFalse();
    assertThat(jobConfiguration.getSyntaxCheckOptions().getCheckModes()).containsExactly("-WebClient");

    // пользовательский конфиг важнее встроенного
    assertThat(jobConfiguration.getDefaultBranch()).isEqualTo("develop");
    assertThat(jobConfiguration.getStageFlags().getBdd()).isTrue();
    assertThat(jobConfiguration.getTimeoutOptions().getBdd()).isEqualTo(30);

    TelegramNotificationOptions telegram = (TelegramNotificationOptions) jobConfiguration.getNotificationsOptions().getImNotificationOptions().get("telegram");
    assertThat(telegram.getOnAlways()).isFalse();
    assertThat(telegram.getOnFailure()).isTrue();
    assertThat(telegram.getOnSuccess()).isTrue();

    // остальное берётся из встроенного
    assertThat(jobConfiguration.getSrcDir()).isEqualTo("src/cf");
    assertThat(jobConfiguration.getTimeoutOptions().getSmoke()).isEqualTo(240);
  }

  @Test
  void classDefaultsDoNotOverrideCustomGlobalConfig() {
    mockCustomGlobalConfig("""
      {
        "initInfobase": { "runMigration": false },
        "yaxunit": { "publishToJUnitReport": false, "coverage": true, "dbgsPort": 1600 },
        "syntaxCheck": { "groupErrorsByMetadata": false }
      }
      """);

    // в проекте заданы другие поля тех же разделов
    JobConfiguration jobConfiguration = ConfigurationReader.create("""
      {
        "customGlobalConfig": "ci/global.json",
        "initInfobase": { "initMethod": "fromSource" },
        "yaxunit": { "configPath": "./custom.json" },
        "syntaxCheck": { "exceptionFile": "./custom.txt" }
      }
      """);

    assertThat(jobConfiguration.getInitInfoBaseOptions().getInitMethod()).isEqualTo(InitInfoBaseMethod.FROM_SOURCE);
    assertThat(jobConfiguration.getInitInfoBaseOptions().getRunMigration()).isFalse();
    assertThat(jobConfiguration.getYaxunitOptions().getConfigPath()).isEqualTo("./custom.json");
    assertThat(jobConfiguration.getYaxunitOptions().isPublishToJUnitReport()).isFalse();
    assertThat(jobConfiguration.getYaxunitOptions().getCoverage()).isTrue();
    assertThat(jobConfiguration.getYaxunitOptions().getDbgsPort()).isEqualTo(1600);
    assertThat(jobConfiguration.getSyntaxCheckOptions().isGroupErrorsByMetadata()).isFalse();
  }

  @Test
  void nestedCustomGlobalConfigIsNotLoaded() {
    IStepExecutor steps = mockCustomGlobalConfig("{ \"customGlobalConfig\": \"ci/other.json\" }");

    JobConfiguration jobConfiguration = ConfigurationReader.create("{ \"customGlobalConfig\": \"ci/global.json\" }");

    assertThat(jobConfiguration.getCustomGlobalConfig()).isEqualTo("ci/global.json");
    verify(steps, times(1)).readFile(anyString(), anyString());
  }

  @Test
  void customGlobalConfigIsDownloadedByUrl() {
    IStepExecutor steps = mockCustomGlobalConfig("build/customGlobalConfig.json", "{ \"defaultBranch\": \"develop\" }");

    JobConfiguration jobConfiguration = ConfigurationReader.create("{ \"customGlobalConfig\": \"https://example.com/global.json\" }");

    verify(steps).httpRequest("https://example.com/global.json", "build/customGlobalConfig.json", "NONE", false);
    assertThat(jobConfiguration.getDefaultBranch()).isEqualTo("develop");
  }

  @Test
  void emptyCustomGlobalConfigIsIgnored() {
    IStepExecutor steps = TestUtils.getMockedStepExecutor();
    TestUtils.setupMockedContext(steps);

    ConfigurationReader.create("{ \"customGlobalConfig\": \" \" }");

    verify(steps, never()).readFile(anyString(), anyString());
    verify(steps, never()).httpRequest(anyString(), anyString(), anyString(), anyBoolean());
  }

  @Test
  void missingCustomGlobalConfigFails() {
    assertThatThrownBy(() -> ConfigurationReader.create("{ \"customGlobalConfig\": \"ci/missing.json\" }"))
      .hasMessageContaining("Не найден пользовательский глобальный конфиг: ci/missing.json");
  }

  @Test
  void invalidCustomGlobalConfigFailsWithoutLeakingContent() {
    for (String content : new String[]{
      "{ \"v8version\": \"topSecret\", oops",
      "{ \"timeout\": { \"bdd\": \"topSecret\" } }",
      "[\"topSecret\"]",
      "\"topSecret\"",
      "null",
      ""
    }) {
      mockCustomGlobalConfig(content);

      assertThatThrownBy(() -> ConfigurationReader.create("{ \"customGlobalConfig\": \"ci/global.json\" }"))
        .as(content)
        .hasMessageContaining("Некорректный пользовательский глобальный конфиг ci/global.json")
        .hasMessageNotContaining("topSecret")
        .hasNoCause();
    }
  }

  private static IStepExecutor mockCustomGlobalConfig(String content) {
    return mockCustomGlobalConfig("ci/global.json", content);
  }

  private static IStepExecutor mockCustomGlobalConfig(String path, String content) {
    IStepExecutor steps = TestUtils.getMockedStepExecutor();
    doReturn(true).when(steps).fileExists(path);
    doReturn(content).when(steps).readFile(path, "UTF-8");
    TestUtils.setupMockedContext(steps);
    return steps;
  }

}



