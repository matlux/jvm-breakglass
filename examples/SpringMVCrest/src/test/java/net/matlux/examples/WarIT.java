package net.matlux.examples;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.apache.catalina.startup.Tomcat;
import org.junit.Test;
import static org.junit.Assert.*;

/** Deploys the built WAR, exercising its bundled runtime over real HTTP. */
public class WarIT {
    @Test(timeout = 60000)
    public void packagedWarServesRequests() throws Exception {
        System.setProperty("repl.port", "0");
        Tomcat tomcat = new Tomcat();
        Path base = Files.createTempDirectory(Path.of("target"), "tomcat-");
        Files.createDirectories(base.resolve("webapps"));
        tomcat.setBaseDir(base.toAbsolutePath().toString());
        tomcat.setPort(0);
        tomcat.getConnector().setProperty("address", "127.0.0.1");
        tomcat.addWebapp("/example", Path.of("target", "SpringMVCrest.war").toAbsolutePath().toString());
        try {
            tomcat.start();
            String root = "http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/example";
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            var mapper = new tools.jackson.databind.ObjectMapper();
            // Address intentionally swaps street/city in the original live-debugging demo.
            // Assert that existing response contract, including field names and sorting.
            var expected = mapper.readTree("""
                [{"firstname":"John","address":{"street":"Watford","city":"1 Croxley park","zipcode":"WT1"}},
                 {"firstname":"Mick","address":{"street":"NY","city":"1 Madison Square","zipcode":"SW2"}},
                 {"firstname":"Bob","address":{"street":"London","city":"1 Mayfair","zipcode":"SW1"}}]
                """);
            var all = get(client, root + "/rest/city/all");
            assertEquals(all.body(), 200, all.statusCode());
            assertTrue(all.headers().firstValue("content-type").orElse("").startsWith("application/json"));
            assertEquals(expected, mapper.readTree(all.body()));

            var filtered = get(client, root + "/rest/city/1%20mayfair");
            assertEquals(filtered.body(), 200, filtered.statusCode());
            assertEquals(mapper.createArrayNode().add(expected.get(2)), mapper.readTree(filtered.body()));
            for (String city : new String[]{"London", "no-such-city"}) {
                var empty = get(client, root + "/rest/city/" + city);
                assertEquals(200, empty.statusCode());
                assertEquals(mapper.createArrayNode(), mapper.readTree(empty.body()));
            }
            assertEquals(404, get(client, root + "/rest/missing").statusCode());
            var wrongMethod = client.send(HttpRequest.newBuilder(URI.create(root + "/rest/city/all"))
                .timeout(Duration.ofSeconds(15)).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
            assertEquals(405, wrongMethod.statusCode());
        } finally {
            try { tomcat.stop(); } finally { tomcat.destroy(); System.clearProperty("repl.port"); }
        }
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).GET().build(),
                           HttpResponse.BodyHandlers.ofString());
    }
}
