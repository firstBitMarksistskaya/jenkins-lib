package ru.pulsar.jenkins.library.steps;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CiSkipTest {

  private static final String TAG = "[CI SKIP]";
  private static final String TREE = "tree " + "a".repeat(40) + "\n";
  private static final String PARENT_1 = "b".repeat(40);
  private static final String PARENT_2 = "c".repeat(40);
  private static final String AUTHOR = "author Dev <dev@example.com> 1700000000 +0300\n"
    + "committer Dev <dev@example.com> 1700000000 +0300\n";

  @Test
  void tagIsFoundAnywhereInMessageIgnoringCase() {
    assertThat(CiSkip.hasTag(commit("Правка README [ci skip]"), TAG)).isTrue();
    assertThat(CiSkip.hasTag(commit("Правка README\n\nПодробности\n\n[CI Skip]"), TAG)).isTrue();
  }

  @Test
  void messageWithoutTagIsNotSkipped() {
    assertThat(CiSkip.hasTag(commit("Правка README, ci skip без скобок"), TAG)).isFalse();
    assertThat(CiSkip.hasTag("", TAG)).isFalse();
  }

  @Test
  void tagInHeadersIsIgnored() {
    String commit = TREE + "author [CI SKIP] <dev@example.com> 1700000000 +0300\n\nОбычный коммит\n";

    assertThat(CiSkip.hasTag(commit, TAG)).isFalse();
  }

  @Test
  void windowsCommandEchoIsIgnored() {
    String echo = "\r\nC:\\ws\\[ci skip]>chcp 65001  1>nul \r\n\r\nC:\\ws\\[ci skip]>git cat-file commit HEAD \r\n";

    assertThat(CiSkip.hasTag(echo + commit("Обычный коммит"), TAG)).isFalse();
    assertThat(CiSkip.hasTag(echo + commit("Коммит [ci skip]"), TAG)).isTrue();
  }

  @Test
  void pullRequestHeadIsFoundOnlyForMergeMadeByJenkins() {
    assertThat(CiSkip.findPullRequestHead(merge("Merge commit '" + PARENT_2 + "' into HEAD"))).isEqualTo(PARENT_1);
    assertThat(CiSkip.findPullRequestHead(merge("Merge branch 'main' into feature"))).isNull();
    assertThat(CiSkip.findPullRequestHead(commit("Обычный коммит"))).isNull();
  }

  private static String commit(String message) {
    return TREE + "parent " + PARENT_1 + "\n" + AUTHOR + "\n" + message + "\n";
  }

  private static String merge(String message) {
    return TREE + "parent " + PARENT_1 + "\nparent " + PARENT_2 + "\n" + AUTHOR + "\n" + message + "\n";
  }
}
