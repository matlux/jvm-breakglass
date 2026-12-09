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
            var response = client.send(HttpRequest.newBuilder(URI.create(root + "/city/all"))
                .timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(response.body(), 200, response.statusCode());
            assertTrue(response.body().contains("Employees living in all"));
            var escaped = client.send(HttpRequest.newBuilder(URI.create(root + "/city/%3Cscript%3E"))
                .timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, escaped.statusCode());
            assertTrue(escaped.body(), escaped.body().contains("&lt;script&gt;"));
            assertFalse(escaped.body().contains("<script>"));
        } finally {
            try { tomcat.stop(); } finally { tomcat.destroy(); System.clearProperty("repl.port"); }
        }
    }
}
