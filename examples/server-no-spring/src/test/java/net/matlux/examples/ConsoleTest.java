package net.matlux.examples;
import clojure.lang.RT;
import clojure.lang.Symbol;
import net.matlux.NreplServer;
import net.matlux.testserver.SimpleServerExample;
import org.junit.Test;
import static org.junit.Assert.*;

public class ConsoleTest {
    @Test(timeout = 30000)
    public void exampleExposesLiveObjectsAndStopsCleanly() {
        NreplServer server = SimpleServerExample.start(0);
        try {
            assertTrue(server.isStarted());
            assertNotNull(server.getObj("department"));
            RT.var("clojure.core", "require").invoke(Symbol.intern("cl-java-introspector.client-example"));
            Object result = RT.var("cl-java-introspector.client-example", "remote-execute")
                .invoke("127.0.0.1", server.getPort(), "(.getName (.getObj net.matlux.NreplServer/instance \"department\"))".replace("\\\"", "\""));
            assertEquals(RT.readString("(\"The Art Department\")"), result);
            assertThrows(ClassNotFoundException.class, () -> Class.forName("org.springframework.context.ApplicationContext"));
        } finally {
            server.stop();
        }
        assertFalse(server.isStarted());
    }
}
