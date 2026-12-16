# KAT 

KAT är producent för tjäntekontrakten:
 - urn:riv:infrastructure:itintegration:registry:GetSupportedServiceContractsResponder:2
 - urn:riv:infrastructure:itintegration:registry:GetLogicalAddresseesByServiceContractResponder:2
 
KAT hämtar behörighetsinformation från TAKen och håller detta i en intern cache, till detta används projektet:
https://github.com/skltp/takcache
Cachen uppdateras vid uppstart samt vid anrop till resetCache REST tjänsten, se konfigurering nedan. 
Cachen används sedan för att ge svar på ovan nämnda tjänstekontrakt.

För `GetLogicalAddresseesByServiceContract` kan en giltig standardbehörighet med
logisk adress `*` lösas ut till giltiga logiska adresser från virtualiseringar
för samma tjänstekontrakt. Funktionen är avstängd som standard, vilket innebär
att `*` returneras oförändrad. När funktionen är på ersätts `*` med adresserna;
en virtualisering ersätter en eventuell behörighetspost för samma adress utan filter.

Styr funktionen med `kat.standard-authorization.include-all` (standard `false`).
Med `false` aktiverar `kat.standard-authorization.include-contracts` funktionen
för angivna kontrakt. Med `true` kan `kat.standard-authorization.exclude-contracts`
undanta kontrakt. Listorna är kommaseparerade kontraktsnamnrymder; endast listan
som motsvarar det valda läget får anges. Motstridig konfiguration stoppar uppstarten.

Exempel: lös bara ut standardbehörighet för elektronisk remiss, ProcessRequest
version 1 och 2:

```properties
kat.standard-authorization.include-all=false
kat.standard-authorization.include-contracts=urn:riv:clinicalprocess:activity:request:ProcessRequestResponder:2,urn:riv:clinicalprocess:activity:request:ProcessRequestResponder:1
```

Ett alternativ är att lösa ut alla kontrakt utom ProcessNotification, som
`GetLogicalAddresseesByServiceContract` ursprungligen var avsett för:

```properties
kat.standard-authorization.include-all=true
kat.standard-authorization.exclude-contracts=urn:riv:itintegration:engagementindex:ProcessNotificationResponder:1
```

Exemplen är alternativa konfigurationer och ska inte kombineras.

Projektet består av tre delar:
- kat-application
Springboot applikation. som är själva producentapplikationen
- kat-tak-mock
Springboot applikation. En mocktjänst av TAK services, används vi lokala tester av kat-application.
- kat-soapui-test
Ett soapui projekt som används för att köra tester mot kat-application.

## Bygga projektet

Projektet kräver JDK 25. Använd samma JDK för Maven och projektet i IntelliJ.
Den här grenen använder takcache `3.1.0-SNAPSHOT` med Spring Framework 7.
Bygg och installera först takcache-grenen `feature/spring-framework-7` lokalt med
`mvn clean install`, eller använd ett Maven-repository där motsvarande snapshot finns.
Bygg från projektroten med `mvn clean install`. Lomboks annoteringsprocessor är
konfigurerad i Maven och måste även vara aktiverad vid bygge direkt i IntelliJ.
    
### Köra lokala tester:
 - Starta kat-tak-mock som springbootapplikation.
 - Starta kat-application som springbootapplikation
 - Använd soapui och kat-soapui-test projektet för att göra anrop mot kat-application
 
## Konfigureringar

### kat-application
Se application.properties i kat-application projektet för aktuella default inställningar.
```sh
# Application listening port 
server.port=8080

# Basepath to webservices
cxf.path=/kat/ws

# KAT - subpaths to webservices
kat.getsupportedservicecontracts-v2-path=/GetSupportedServiceContracts/v2
kat.getlogicaladdresseesbyservicecontract-v2-path=/GetLogicalAddresseesByServiceContract/v2

# KAT - Path to REST resetcache service
kat.resetcache.path=/kat/resetcache

# Configurations for TakCache
takcache.use.behorighet.cache=true
takcache.use.vagval.cache=false
takcache.persistent.file.name=
takcache.endpoint.address=http://localhost:8882/takmockservice
takcache.header.user.agent=SKLTP VP/3.1
```

### kat-tak-mock
Se application.properties i kat-tak-mock projektet för aktuella default inställningar.
```sh
# Path to mocked services 
tak.mock.localWsHost=http://localhost:8882/takmockservice
```
