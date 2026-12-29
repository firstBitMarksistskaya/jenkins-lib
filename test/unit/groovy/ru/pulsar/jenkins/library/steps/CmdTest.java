package ru.pulsar.jenkins.library.steps;

import groovy.lang.Closure;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.pulsar.jenkins.library.IStepExecutor;
import ru.pulsar.jenkins.library.utils.EnvUtils;
import ru.pulsar.jenkins.library.utils.TestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CmdTest {

  private IStepExecutor steps = TestUtils.getMockedStepExecutor();

  @BeforeEach
  void setUp() {
    TestUtils.setupMockedContext(steps);
  }

  @Test
  void runOk() {
    // given
    final String script = "echo hello";
    Cmd cmd = new Cmd(script);

    when(steps.bat(anyString(), anyBoolean(), anyBoolean(), anyString())).thenReturn(0);
    when(steps.sh(anyString(), anyBoolean(), anyBoolean(), anyString())).thenReturn(0);

    // when
    Object run = cmd.run();

    // then
    verify(steps).isUnix();
    assertThat(steps).satisfiesAnyOf(
      steps -> verify(steps).bat(contains(script), eq(false), eq(false), anyString()),
      steps -> verify(steps).sh(contains(script), eq(false), eq(false), anyString())
    );

    assertThat(run).isEqualTo(0);
    verify(steps, never()).withEnv(anyList(), any(Closure.class));
  }

  @Test
  void logosConfigOfBuildIsApplied() {
    // given
    EnvUtils env = new EnvUtils();
    env.JENKINS_LIB_LOGOS_CONFIG = "logger.rootLogger=DEBUG";
    when(steps.env()).thenReturn(env);
    when(steps.withEnv(anyList(), any(Closure.class)))
      .thenAnswer(invocation -> invocation.<Closure<?>>getArgument(1).call());
    when(steps.bat(anyString(), anyBoolean(), anyBoolean(), anyString())).thenReturn(5);
    when(steps.sh(anyString(), anyBoolean(), anyBoolean(), anyString())).thenReturn(5);

    // when
    Object run = new Cmd("opm install -l", true).run();

    // then
    verify(steps).withEnv(eq(List.of("LOGOS_CONFIG=logger.rootLogger=DEBUG")), any(Closure.class));
    assertThat(run).isEqualTo(5);
  }

  @Test
  void runFailNoReturn() {
    // given
    final String script = "false";
    Cmd cmd = new Cmd(script);

    String thrownText = "failed";
    when(steps.bat(anyString(), anyBoolean(), anyBoolean(), anyString())).thenThrow(new Error(thrownText));
    when(steps.sh(anyString(), anyBoolean(), anyBoolean(), anyString())).thenThrow(new Error(thrownText));

    // when
    Throwable thrown = catchThrowable(cmd::run);
    assertThat(thrown).hasMessageContaining(thrownText);

    // then
    verify(steps).isUnix();
    assertThat(steps).satisfiesAnyOf(
      steps -> verify(steps).bat(contains(script), eq(false), eq(false), anyString()),
      steps -> verify(steps).sh(contains(script), eq(false), eq(false), anyString())
    );
  }

  @Test
  void runPassAndReturn() {
    // given
    final String script = "false";
    Cmd cmd = new Cmd(script, true);

    when(steps.bat(anyString(), anyBoolean(), anyBoolean(), anyString())).thenReturn(1);
    when(steps.sh(anyString(), anyBoolean(), anyBoolean(), anyString())).thenReturn(1);

    // when
    Object run = cmd.run();

    // then
    verify(steps).isUnix();
    assertThat(steps).satisfiesAnyOf(
      steps -> verify(steps).bat(contains(script), eq(true), eq(false), anyString()),
      steps -> verify(steps).sh(contains(script), eq(true), eq(false), anyString())
    );

    assertThat(run).isEqualTo(1);
  }
}