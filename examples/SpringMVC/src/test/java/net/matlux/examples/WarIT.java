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
        tomcat.addWebapp("/example", Path.of("target", "SpringMVC.war").toAbsolutePath().toString());
        try {
            tomcat.start();
            String root = "http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/example";
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            var all = get(client, root + "/city/all");
            assertEquals(all.body(), 200, all.statusCode());
            assertTrue(all.headers().firstValue("content-type").orElse("").startsWith("text/html"));
            assertTrue(all.body(), all.body().contains("Report: Employees living in all"));
            assertTrue(all.body(), all.body().contains("List : [Tom Cruise, Mick Jagger, Rich Hickey]"));
            var index = get(client, root + "/city");
            assertEquals(index.body(), 200, index.statusCode());
            assertTrue(index.body().contains("List of All Employees:"));
            assertTrue(index.body().contains("[Tom Cruise, Mick Jagger, Rich Hickey]"));

            // The demo deliberately swaps street/city getters; filtering uses that existing value.
            var filtered = get(client, root + "/city/1%20mayfair");
            assertEquals(filtered.body(), 200, filtered.statusCode());
            assertTrue(filtered.body().contains("Employees living in 1 mayfair"));
            assertTrue(filtered.body().contains("List : [Mick Jagger]"));
            assertFalse(filtered.body().contains("Tom Cruise"));
            assertFalse(filtered.body().contains("Rich Hickey"));
            for (String city : new String[]{"London", "no-such-city"}) {
                var empty = get(client, root + "/city/" + city);
                assertEquals(200, empty.statusCode());
                assertTrue(empty.body(), empty.body().contains("List : []"));
            }
            var escaped = get(client, root + "/city/%3Cscript%3E");
            assertEquals(200, escaped.statusCode());
            assertTrue(escaped.body(), escaped.body().contains("&lt;script&gt;"));
            assertFalse(escaped.body().contains("<script>"));
            assertEquals(404, get(client, root + "/missing").statusCode());
            var wrongMethod = client.send(HttpRequest.newBuilder(URI.create(root + "/city/all"))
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
