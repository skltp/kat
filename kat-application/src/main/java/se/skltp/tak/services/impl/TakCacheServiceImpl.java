package se.skltp.tak.services.impl;

import lombok.Synchronized;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import se.rivta.infrastructure.itintegration.registry.getlogicaladdresseesbyservicecontractresponder.v2.FilterType;
import se.rivta.infrastructure.itintegration.registry.getlogicaladdresseesbyservicecontractresponder.v2.LogicalAddresseeRecordType;
import se.skltp.tak.config.KatProperties;
import se.skltp.tak.services.TakCacheService;
import se.skltp.tak.vagvalsinfo.wsdl.v2.AnropsBehorighetsInfoType;
import se.skltp.tak.vagvalsinfo.wsdl.v2.FilterInfoType;
import se.skltp.tak.vagvalsinfo.wsdl.v2.VirtualiseringsInfoType;
import se.skltp.takcache.TakCache;
import se.skltp.takcache.TakCacheLog;
import se.skltp.takcache.util.XmlGregorianCalendarUtil;

import javax.xml.datatype.DatatypeConstants;
import javax.xml.datatype.XMLGregorianCalendar;
import java.util.*;

@Slf4j
@Service
public class TakCacheServiceImpl implements TakCacheService {

  private final TakCache takCache;
  private final KatProperties katProperties;
  private TakCacheLog takCacheLog;

  @Autowired
  public TakCacheServiceImpl(TakCache takCache, KatProperties katProperties) {
    this.takCache = takCache;
    this.katProperties = katProperties;
  }

  @Override
  @Synchronized
  public TakCacheLog refresh(){
    takCacheLog = takCache.refresh();
    log.info("Initial result of takCache.refresh. \nSuccessful: {}\nNumberBehorigheter: {}\nNumberVagval: {}",
        takCacheLog.isRefreshSuccessful(),
        takCacheLog.getNumberBehorigheter(),
        takCacheLog.getNumberVagval());
    return takCacheLog;
  }


  @Override
  @Synchronized
  public Set<String> getAllSupportedNamespacesByLogicalAddressAndConsumer(String logicalAddress, String consumerId) {
    final Set<String> namespaces = new HashSet<>();

    for (final AnropsBehorighetsInfoType authInfo : geAnropsBehorigheter()) {
      if (authInfo.getReceiverId().equalsIgnoreCase(logicalAddress) && isConsumerIdMatchingOrNull(authInfo, consumerId)) {
        namespaces.add(authInfo.getTjansteKontrakt());
      }
    }
    return namespaces;
  }

  @Override
  @Synchronized
  public List<LogicalAddresseeRecordType> getLogicalAddressesByServiceContractAndConsumer(String serviceContractNS, String consumerId){

    Map<String, LogicalAddresseeRecordType> uniqueLogicalAddresses = new HashMap<>();
    geAnropsBehorigheter().forEach(behorighetsInfoType -> {
      if (behorighetsInfoType.getTjansteKontrakt().equals(serviceContractNS) && behorighetsInfoType.getSenderId().equals(consumerId)) {
        uniqueLogicalAddresses.put(behorighetsInfoType.getReceiverId(), buildLogicalAddresseeRecordType(behorighetsInfoType));
      }
    });

    if (uniqueLogicalAddresses.containsKey("*") && katProperties.getStandardAuthorization().isEnabledFor(serviceContractNS)) {
      uniqueLogicalAddresses.remove("*");
      takCache.getVagvalCache().getVirtualiseringsInfos().stream()
              .filter(vit -> vit.getTjansteKontrakt().equals(serviceContractNS))
              .filter(this::isValidAccordingToTime)
              .forEach(vit -> uniqueLogicalAddresses.put(vit.getReceiverId(), buildLogicalAddresseeRecordType(vit.getReceiverId())));
    }

    return new ArrayList<>(uniqueLogicalAddresses.values());
  }

  private LogicalAddresseeRecordType buildLogicalAddresseeRecordType(AnropsBehorighetsInfoType behorighetsInfoType) {
    var lart = buildLogicalAddresseeRecordType(behorighetsInfoType.getReceiverId());
    addFilterToResponse(behorighetsInfoType, lart);
    return lart;
  }

  private LogicalAddresseeRecordType buildLogicalAddresseeRecordType(String receiverId) {
    var lart = new LogicalAddresseeRecordType();
    lart.setLogicalAddress(receiverId);
    return lart;
  }

  @Override
  public boolean isInitialized() {
    return takCacheLog != null && takCacheLog.getRefreshStatus() != TakCacheLog.RefreshStatus.REFRESH_FAILED;
  }

  @Override
  public TakCacheLog getLastRefreshLog() {
    return takCacheLog;
  }

  public List<AnropsBehorighetsInfoType> geAnropsBehorigheter() {
  return takCache.getBehorigeterCache().getAnropsBehorighetsInfos().stream()
      .filter(this::isValidAccordingToTime)
      .toList();
}

  private void addFilterToResponse(AnropsBehorighetsInfoType authInfo,
      LogicalAddresseeRecordType logicalAddressee) {

    if(authInfo == null || authInfo.getFilterInfo() == null){
      return;
    }

    for (FilterInfoType filterInfoType : authInfo.getFilterInfo()) {
      FilterType filter = new FilterType();
      filter.setServiceDomain(filterInfoType.getServiceDomain());
      filter.getCategorization().addAll(filterInfoType.getCategorization());
      logicalAddressee.getFilter().add(filter);
    }
  }


  private boolean isConsumerIdMatchingOrNull(AnropsBehorighetsInfoType authInfo, String consumerHsaId){
    // Intentionally case-insensitive to align with supported-namespace lookup behavior.
    return consumerHsaId==null || authInfo.getSenderId().equalsIgnoreCase(consumerHsaId);
  }

  private boolean isValidAccordingToTime(AnropsBehorighetsInfoType authInfo) {
    XMLGregorianCalendar requestTime = XmlGregorianCalendarUtil.getNowAsXMLGregorianCalendar();
    return requestTime.compare(authInfo.getFromTidpunkt()) != DatatypeConstants.LESSER
        && requestTime.compare(authInfo.getTomTidpunkt()) != DatatypeConstants.GREATER;
  }
  private boolean isValidAccordingToTime(VirtualiseringsInfoType virtualiseringsInfoType) {
    XMLGregorianCalendar requestTime = XmlGregorianCalendarUtil.getNowAsXMLGregorianCalendar();
    return requestTime.compare(virtualiseringsInfoType.getFromTidpunkt()) != DatatypeConstants.LESSER
            && requestTime.compare(virtualiseringsInfoType.getTomTidpunkt()) != DatatypeConstants.GREATER;
  }

}
