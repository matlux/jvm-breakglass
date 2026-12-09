package net.matlux.examples;
import net.matlux.NreplServer;
import org.junit.Test;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.support.XmlWebApplicationContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.junit.Assert.*;

public class WebTest {
    @Test
    public void dispatcherHandlesRequestsWithCurrentSpring() throws Exception {
        System.setProperty("repl.port", "0");
        XmlWebApplicationContext context = new XmlWebApplicationContext();
        context.setServletContext(new MockServletContext("src/main/webapp", new org.springframework.core.io.FileSystemResourceLoader()));
        context.setConfigLocation("/WEB-INF/mvc-dispatcher-servlet.xml");
        try {
            context.refresh();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            var result = mvc.perform(get("/city/all")).andReturn();
            assertEquals(200, result.getResponse().getStatus());
            assertEquals("displayEmployeesByCity", result.getModelAndView().getViewName());
            assertEquals(3, ((java.util.List<?>) result.getModelAndView().getModel().get("empsRes")).size());
            assertEquals(404, mvc.perform(get("/missing")).andReturn().getResponse().getStatus());
        } finally {
            context.close();
            System.clearProperty("repl.port");
        }
        assertFalse(NreplServer.instance.isStarted());
    }
}
