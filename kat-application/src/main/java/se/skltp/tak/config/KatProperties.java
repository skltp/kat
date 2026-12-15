package se.skltp.tak.config;

import jakarta.annotation.PostConstruct;
import java.util.HashSet;
import java.util.Set;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@NoArgsConstructor
@ConfigurationProperties(prefix = "kat")
public class KatProperties {

  /**
   * The service path where GetSupportedServiceContracts V2 should be published.
   */
  private String getsupportedservicecontractsV2Path="";

  /**
   * The service path where GetLogicalAddresseesByServiceContract V2 should be published.
   */
  private String getlogicaladdresseesbyservicecontractV2Path="";

  private StandardAuthorization standardAuthorization = new StandardAuthorization();

  @PostConstruct
  void validateStandardAuthorization() {
    if (!standardAuthorization.includeContracts.isEmpty() && !standardAuthorization.excludeContracts.isEmpty()) {
      throw new IllegalStateException("Standard authorization include-contracts and exclude-contracts cannot both be set");
    }
    if (standardAuthorization.includeAll && !standardAuthorization.includeContracts.isEmpty()) {
      throw new IllegalStateException("Standard authorization include-contracts requires include-all=false");
    }
    if (!standardAuthorization.includeAll && !standardAuthorization.excludeContracts.isEmpty()) {
      throw new IllegalStateException("Standard authorization exclude-contracts requires include-all=true");
    }
  }

  @Data
  public static class StandardAuthorization {
    private boolean includeAll = false;
    private Set<String> includeContracts = new HashSet<>();
    private Set<String> excludeContracts = new HashSet<>();

    public boolean isEnabledFor(String serviceContract) {
      return includeAll ? !excludeContracts.contains(serviceContract) : includeContracts.contains(serviceContract);
    }
  }

}
