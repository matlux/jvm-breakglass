package net.matlux.examples;
import clojure.lang.RT;
import clojure.lang.Symbol;
import net.matlux.NreplServer;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.junit.Test;
import static org.junit.Assert.*;

public class ConsoleTest {
    @Test(timeout = 30000)
    public void exampleExposesLiveObjectsAndStopsCleanly() {
        System.setProperty("repl.port", "0");
        ClassPathXmlApplicationContext context = new ClassPathXmlApplicationContext("spring/server-test.xml");
        NreplServer server = context.getBean("repl", NreplServer.class);
        try {
            assertTrue(server.isStarted());
            assertNotNull(server.getObj("department"));
            RT.var("clojure.core", "require").invoke(Symbol.intern("cl-java-introspector.client-example"));
            Object result = RT.var("cl-java-introspector.client-example", "remote-execute")
                .invoke("127.0.0.1", server.getPort(), "(.getName (.getObj net.matlux.NreplServer/instance \"department\"))".replace("\\\"", "\""));
            assertEquals(RT.readString("(\"The Art Department\")"), result);
        } finally {
            context.close(); System.clearProperty("repl.port");
        }
        assertFalse(server.isStarted());
    }
}
