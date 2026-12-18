package se.skltp.tak.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class KatPropertiesTest {
  private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
      .withUserConfiguration(PropertiesConfig.class);

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(KatProperties.class)
  static class PropertiesConfig {
  }

  @Test
  void defaultsToDisabled() {
    contextRunner.run(context -> {
      assertThat(context).hasNotFailed();
      assertThat(context.getBean(KatProperties.class).getStandardAuthorization().isEnabledFor("contract")).isFalse();
    });
  }

  @Test
  void bindsIncludedContracts() {
    contextRunner.withPropertyValues(
        "kat.standard-authorization.include-contracts=urn:test:one,urn:test:two")
        .run(context -> {
          assertThat(context).hasNotFailed();
          var settings = context.getBean(KatProperties.class).getStandardAuthorization();
          assertThat(settings.isEnabledFor("urn:test:one")).isTrue();
          assertThat(settings.isEnabledFor("urn:test:two")).isTrue();
          assertThat(settings.isEnabledFor("urn:test:other")).isFalse();
        });
  }

  @Test
  void bindsIndexedIncludeList() {
    contextRunner.withPropertyValues(
        "kat.standard-authorization.include-contracts[0]=urn:test:one",
        "kat.standard-authorization.include-contracts[1]=urn:test:two")
        .run(context -> {
          assertThat(context).hasNotFailed();
          assertThat(context.getBean(KatProperties.class).getStandardAuthorization().getIncludeContracts())
              .containsExactlyInAnyOrder("urn:test:one", "urn:test:two");
        });
  }

  @Test
  void bindsHelmIncludeEnvironmentVariable() {
    contextRunner.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
        new SystemEnvironmentPropertySource("test-systemEnvironment", Map.of(
            "KAT_STANDARDAUTHORIZATION_INCLUDEALL", "false",
            "KAT_STANDARDAUTHORIZATION_INCLUDECONTRACTS", "urn:test:one,urn:test:two"))))
        .run(context -> {
          assertThat(context).hasNotFailed();
          var settings = context.getBean(KatProperties.class).getStandardAuthorization();
          assertThat(settings.isEnabledFor("urn:test:one")).isTrue();
          assertThat(settings.isEnabledFor("urn:test:two")).isTrue();
          assertThat(settings.isEnabledFor("urn:test:other")).isFalse();
        });
  }

  @Test
  void bindsHelmEnvironmentVariables() {
    contextRunner.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
        new SystemEnvironmentPropertySource("test-systemEnvironment", Map.of(
            "KAT_STANDARDAUTHORIZATION_INCLUDEALL", "true",
            "KAT_STANDARDAUTHORIZATION_EXCLUDECONTRACTS", "urn:test:one,urn:test:two"))))
        .run(context -> {
          assertThat(context).hasNotFailed();
          var settings = context.getBean(KatProperties.class).getStandardAuthorization();
          assertThat(settings.isEnabledFor("urn:test:one")).isFalse();
          assertThat(settings.isEnabledFor("urn:test:two")).isFalse();
          assertThat(settings.isEnabledFor("urn:test:other")).isTrue();
        });
  }

  @Test
  void rejectsBothListsAtStartup() {
    contextRunner.withPropertyValues(
        "kat.standard-authorization.include-contracts=urn:test:one",
        "kat.standard-authorization.exclude-contracts=urn:test:two")
        .run(context -> assertThat(context.getStartupFailure())
            .hasRootCauseMessage("Standard authorization include-contracts and exclude-contracts cannot both be set"));
    contextRunner.withPropertyValues(
        "kat.standard-authorization.include-all=true",
        "kat.standard-authorization.include-contracts=urn:test:one",
        "kat.standard-authorization.exclude-contracts=urn:test:one")
        .run(context -> assertThat(context.getStartupFailure())
            .hasRootCauseMessage("Standard authorization include-contracts and exclude-contracts cannot both be set"));
  }

  @Test
  void rejectsListsForWrongModeAtStartup() {
    contextRunner.withPropertyValues(
        "kat.standard-authorization.include-all=true",
        "kat.standard-authorization.include-contracts=urn:test:one")
        .run(context -> assertThat(context.getStartupFailure())
            .hasRootCauseMessage("Standard authorization include-contracts requires include-all=false"));
    contextRunner.withPropertyValues("kat.standard-authorization.exclude-contracts=urn:test:one")
        .run(context -> assertThat(context.getStartupFailure())
            .hasRootCauseMessage("Standard authorization exclude-contracts requires include-all=true"));
  }
}
