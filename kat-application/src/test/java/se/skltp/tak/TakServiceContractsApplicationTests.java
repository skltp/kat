package se.skltp.tak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TakServiceContractsApplicationTests {

	@LocalServerPort
	int port;

	@Test
	void supportedServiceContractsUsesTakCache() throws Exception {
		HttpResponse<String> response = postSoap("GetSupportedServiceContracts", """
				<r:GetSupportedServiceContracts>
				  <r:serviceConsumerHsaId>sender-1</r:serviceConsumerHsaId>
				  <r:logicalAdress>receiver-1</r:logicalAdress>
				</r:GetSupportedServiceContracts>
				""");
		assertEquals(200, response.statusCode(), response.body());
		assertTrue(response.body().contains("namnrymd-1"), response.body());
		assertTrue(response.body().contains("namnrymd-2"), response.body());
	}

	@Test
	void logicalAddresseesUsesTakCache() throws Exception {
		HttpResponse<String> response = postSoap("GetLogicalAddresseesByServiceContract", """
				<r:GetLogicalAddresseesByServiceContract>
				  <r:serviceConsumerHsaId>sender-1</r:serviceConsumerHsaId>
				  <r:serviceContractNameSpace>
				    <t:ServiceContractNamespace>namnrymd-1</t:ServiceContractNamespace>
				  </r:serviceContractNameSpace>
				</r:GetLogicalAddresseesByServiceContract>
				""");
		assertEquals(200, response.statusCode(), response.body());
		assertTrue(response.body().contains("receiver-1"), response.body());
	}

	@Test
	void readinessReflectsInitializedCache() throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health/readiness"))
				.GET().build();
		try (HttpClient client = HttpClient.newHttpClient()) {
			HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
			assertEquals(200, response.statusCode(), response.body());
			assertTrue(response.body().contains("\"status\":\"UP\""), response.body());
		}
	}

	private HttpResponse<String> postSoap(String operation, String body) throws Exception {
		String envelope = """
				<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
				    xmlns:t="urn:riv:infrastructure:itintegration:registry:2"
				    xmlns:r="urn:riv:infrastructure:itintegration:registry:%sResponder:2">
				  <soap:Header><t:LogicalAddress>test</t:LogicalAddress></soap:Header>
				  <soap:Body>%s</soap:Body>
				</soap:Envelope>
				""".formatted(operation, body);
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/kat/ws/" + operation + "/v2"))
				.header("Content-Type", "text/xml; charset=UTF-8")
				.POST(HttpRequest.BodyPublishers.ofString(envelope)).build();
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request, HttpResponse.BodyHandlers.ofString());
		}
	}
}
