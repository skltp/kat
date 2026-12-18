package se.skltp.tak.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static se.skltp.tak.mock.ws.utils.VagvalSchemasTestUtil.AN_HOUR_AGO;
import static se.skltp.tak.mock.ws.utils.VagvalSchemasTestUtil.IN_ONE_HOUR;
import static se.skltp.tak.mock.ws.utils.VagvalSchemasTestUtil.createAuthorization;
import static se.skltp.tak.mock.ws.utils.VagvalSchemasTestUtil.createFilterInfo;
import static se.skltp.tak.mock.ws.utils.VagvalSchemasTestUtil.createRouting;
import static se.skltp.tak.mock.ws.utils.VagvalSchemasTestUtil.getRelativeDate;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.rivta.infrastructure.itintegration.registry.getlogicaladdresseesbyservicecontractresponder.v2.LogicalAddresseeRecordType;
import se.skltp.tak.config.KatProperties;
import se.skltp.tak.vagvalsinfo.wsdl.v2.AnropsBehorighetsInfoType;
import se.skltp.takcache.BehorigheterCache;
import se.skltp.takcache.TakCache;
import se.skltp.takcache.VagvalCache;

@ExtendWith(MockitoExtension.class)
class StandardAuthorizationExpansionTest {
  private static final String CONTRACT = "urn:test:contract:1";
  private static final String OTHER_CONTRACT = "urn:test:other:1";
  private static final String CONSUMER = "consumer";

  @Mock TakCache takCache;
  @Mock BehorigheterCache authorizationCache;
  @Mock VagvalCache routingCache;

  private KatProperties properties;
  private TakCacheServiceImpl service;

  @BeforeEach
  void setUp() {
    properties = new KatProperties();
    service = new TakCacheServiceImpl(takCache, properties);
  }

  static Stream<Arguments> expansionModes() {
    return Stream.of(
        Arguments.of("disabled for all", false, Set.of(), Set.of(), false),
        Arguments.of("included contract", false, Set.of(CONTRACT), Set.of(), true),
        Arguments.of("contract not included", false, Set.of(OTHER_CONTRACT), Set.of(), false),
        Arguments.of("enabled for all", true, Set.of(), Set.of(), true),
        Arguments.of("excluded contract", true, Set.of(), Set.of(CONTRACT), false),
        Arguments.of("another contract excluded", true, Set.of(), Set.of(OTHER_CONTRACT), true));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("expansionModes")
  void expansionFollowsConfiguration(String scenario, boolean includeAll, Set<String> included,
      Set<String> excluded, boolean expanded) {
    properties.getStandardAuthorization().setIncludeAll(includeAll);
    properties.getStandardAuthorization().setIncludeContracts(included);
    properties.getStandardAuthorization().setExcludeContracts(excluded);
    stubAuthorizations(createAuthorization(CONSUMER, CONTRACT, "*"));
    if (expanded) {
      when(takCache.getVagvalCache()).thenReturn(routingCache);
      when(routingCache.getVirtualiseringsInfos()).thenReturn(List.of(
          createRouting("address", "profile", CONTRACT, "receiver")));
    }

    assertEquals(expanded ? Set.of("receiver") : Set.of("*"), addresses(CONTRACT, CONSUMER));
    if (!expanded) {
      verify(takCache, never()).getVagvalCache();
    }
  }

  @Test
  void expansionUsesValidContractRoutingsAndDoesNotRequireOtherAuthorizations() {
    properties.getStandardAuthorization().setIncludeAll(true);
    stubAuthorizations(createAuthorization(CONSUMER, CONTRACT, "*"));
    when(takCache.getVagvalCache()).thenReturn(routingCache);
    when(routingCache.getVirtualiseringsInfos()).thenReturn(List.of(
        createRouting("address", "profile", CONTRACT, "receiver-1"),
        createRouting("address", "profile", CONTRACT, "receiver-2"),
        createRouting("address", "profile", CONTRACT, "receiver-1"),
        createRouting("address", "profile", OTHER_CONTRACT, "wrong-contract"),
        createRouting("address", "profile", CONTRACT, "expired", getRelativeDate(AN_HOUR_AGO), getRelativeDate(AN_HOUR_AGO)),
        createRouting("address", "profile", CONTRACT, "future", getRelativeDate(IN_ONE_HOUR), getRelativeDate(IN_ONE_HOUR))));

    List<LogicalAddresseeRecordType> result = service.getLogicalAddressesByServiceContractAndConsumer(CONTRACT, CONSUMER);
    assertEquals(2, result.size());
    assertEquals(Set.of("receiver-1", "receiver-2"),
        result.stream().map(LogicalAddresseeRecordType::getLogicalAddress).collect(Collectors.toSet()));
    assertTrue(result.stream().allMatch(record -> record.getFilter().isEmpty()));
  }

  @Test
  void expansionReplacesMatchingAuthorizationWithoutFilterButRetainsOtherAddresses() {
    properties.getStandardAuthorization().setIncludeAll(true);
    AnropsBehorighetsInfoType replaced = createAuthorization(CONSUMER, CONTRACT, "replaced");
    replaced.getFilterInfo().add(createFilterInfo("domain", "category"));
    AnropsBehorighetsInfoType retained = createAuthorization(CONSUMER, CONTRACT, "retained");
    retained.getFilterInfo().add(createFilterInfo("domain", "category"));
    stubAuthorizations(createAuthorization(CONSUMER, CONTRACT, "*"), replaced, retained);
    when(takCache.getVagvalCache()).thenReturn(routingCache);
    when(routingCache.getVirtualiseringsInfos()).thenReturn(List.of(
        createRouting("address", "profile", CONTRACT, "replaced")));

    List<LogicalAddresseeRecordType> result = service.getLogicalAddressesByServiceContractAndConsumer(CONTRACT, CONSUMER);
    assertEquals(2, result.size());
    var replacedRecord = result.stream().filter(record -> record.getLogicalAddress().equals("replaced")).findFirst().orElseThrow();
    var retainedRecord = result.stream().filter(record -> record.getLogicalAddress().equals("retained")).findFirst().orElseThrow();
    assertTrue(replacedRecord.getFilter().isEmpty());
    assertEquals("domain", retainedRecord.getFilter().get(0).getServiceDomain());
  }

  @Test
  void expansionWithNoMatchingRoutingRemovesWildcard() {
    properties.getStandardAuthorization().setIncludeAll(true);
    stubAuthorizations(createAuthorization(CONSUMER, CONTRACT, "*"));
    when(takCache.getVagvalCache()).thenReturn(routingCache);
    when(routingCache.getVirtualiseringsInfos()).thenReturn(List.of(
        createRouting("address", "profile", OTHER_CONTRACT, "receiver")));

    assertTrue(addresses(CONTRACT, CONSUMER).isEmpty());
  }

  @Test
  void expansionWithEmptyRoutingCacheKeepsExplicitAuthorization() {
    properties.getStandardAuthorization().setIncludeAll(true);
    stubAuthorizations(
        createAuthorization(CONSUMER, CONTRACT, "*"),
        createAuthorization(CONSUMER, CONTRACT, "explicit"));
    when(takCache.getVagvalCache()).thenReturn(routingCache);
    when(routingCache.getVirtualiseringsInfos()).thenReturn(List.of());

    assertEquals(Set.of("explicit"), addresses(CONTRACT, CONSUMER));
  }

  @Test
  void expansionRequiresExactContractMatch() {
    properties.getStandardAuthorization().setIncludeContracts(Set.of(CONTRACT));
    stubAuthorizations(
        createAuthorization(CONSUMER, CONTRACT, "*"),
        createAuthorization(CONSUMER, CONTRACT.toUpperCase(), "*"));
    when(takCache.getVagvalCache()).thenReturn(routingCache);
    when(routingCache.getVirtualiseringsInfos()).thenReturn(List.of(
        createRouting("address", "profile", CONTRACT, "matching"),
        createRouting("address", "profile", CONTRACT.toUpperCase(), "different-case")));

    assertEquals(Set.of("matching"), addresses(CONTRACT, CONSUMER));
    assertEquals(Set.of("*"), addresses(CONTRACT.toUpperCase(), CONSUMER));
  }

  @Test
  void validWildcardTriggersExpansionAlongsideExpiredWildcard() {
    properties.getStandardAuthorization().setIncludeAll(true);
    stubAuthorizations(
        createAuthorization(CONSUMER, CONTRACT, "*", getRelativeDate(AN_HOUR_AGO), getRelativeDate(AN_HOUR_AGO)),
        createAuthorization(CONSUMER, CONTRACT, "*"),
        createAuthorization(CONSUMER, CONTRACT, "*", getRelativeDate(IN_ONE_HOUR), getRelativeDate(IN_ONE_HOUR)));
    when(takCache.getVagvalCache()).thenReturn(routingCache);
    when(routingCache.getVirtualiseringsInfos()).thenReturn(List.of(
        createRouting("address", "profile", CONTRACT, "receiver")));

    assertEquals(Set.of("receiver"), addresses(CONTRACT, CONSUMER));
  }

  @Test
  void enabledExpansionWithoutWildcardDoesNotReadRoutingCache() {
    properties.getStandardAuthorization().setIncludeAll(true);
    stubAuthorizations(createAuthorization(CONSUMER, CONTRACT, "receiver"));

    assertEquals(Set.of("receiver"), addresses(CONTRACT, CONSUMER));
    verify(takCache, never()).getVagvalCache();
  }

  @Test
  void futureOrWrongContractWildcardDoesNotTriggerExpansion() {
    properties.getStandardAuthorization().setIncludeAll(true);
    stubAuthorizations(
        createAuthorization(CONSUMER, CONTRACT, "*", getRelativeDate(IN_ONE_HOUR), getRelativeDate(IN_ONE_HOUR)),
        createAuthorization(CONSUMER, OTHER_CONTRACT, "*"),
        createAuthorization(CONSUMER, CONTRACT, "receiver"));

    assertEquals(Set.of("receiver"), addresses(CONTRACT, CONSUMER));
    verify(takCache, never()).getVagvalCache();
  }

  @Test
  void disabledExpansionPreservesWildcardAndItsFilters() {
    AnropsBehorighetsInfoType authorization = createAuthorization(CONSUMER, CONTRACT, "*");
    authorization.getFilterInfo().add(createFilterInfo("domain", "category"));
    stubAuthorizations(authorization);

    List<LogicalAddresseeRecordType> result = service.getLogicalAddressesByServiceContractAndConsumer(CONTRACT, CONSUMER);
    assertEquals(1, result.size());
    assertEquals("*", result.get(0).getLogicalAddress());
    assertFalse(result.get(0).getFilter().isEmpty());
    assertEquals("domain", result.get(0).getFilter().get(0).getServiceDomain());
    verify(takCache, never()).getVagvalCache();
  }

  private void stubAuthorizations(AnropsBehorighetsInfoType... authorizations) {
    when(takCache.getBehorigeterCache()).thenReturn(authorizationCache);
    when(authorizationCache.getAnropsBehorighetsInfos()).thenReturn(List.of(authorizations));
  }

  private Set<String> addresses(String contract, String consumer) {
    return service.getLogicalAddressesByServiceContractAndConsumer(contract, consumer).stream()
        .map(LogicalAddresseeRecordType::getLogicalAddress).collect(Collectors.toSet());
  }
}
