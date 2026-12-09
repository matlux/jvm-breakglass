import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import net.matlux.NreplServer;

/** A consumer compiled solely against the installed library and its published POM. */
public class Consumer {
    public static void main(String[] args) throws Exception {
        Path jar = Path.of(NreplServer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (!Files.isSameFile(jar, Path.of(args[2]))) throw new AssertionError("Unexpected library: " + jar);
        for (String absent : new String[]{"org.springframework.context.ApplicationContext", "org.junit.Test"}) {
            try {
                Class.forName(absent);
                throw new AssertionError("Leaked provided/test dependency: " + absent);
            } catch (ClassNotFoundException expected) { }
        }
        NreplServer server = new NreplServer(0, true, false, true, true);
        server.put("consumer-value", "from-installed-jar");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop();
            if (server.isStarted()) throw new AssertionError("Listener did not stop");
            try { Files.writeString(Path.of(args[1]), "stopped"); }
            catch (Exception error) { throw new RuntimeException(error); }
        }));
        Files.writeString(Path.of(args[0]), Integer.toString(server.getPort()));
        new CountDownLatch(1).await();
    }
}
