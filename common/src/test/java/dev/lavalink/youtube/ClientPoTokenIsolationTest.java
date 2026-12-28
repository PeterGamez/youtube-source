package dev.lavalink.youtube;

import com.sedmelluq.discord.lavaplayer.tools.io.HttpClientTools;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterface;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterfaceManager;
import dev.lavalink.youtube.clients.ClientConfig;
import dev.lavalink.youtube.clients.MWeb;
import dev.lavalink.youtube.clients.WebEmbedded;
import dev.lavalink.youtube.clients.skeleton.Client;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

public class ClientPoTokenIsolationTest {

    private static final class StubPoTokenSource extends YoutubeAudioSourceManager {
        private final String visitorData;

        private StubPoTokenSource(String visitorData) {
            this.visitorData = visitorData;
        }

        @Override
        public RemotePoToken.Result generatePoToken(HttpInterface httpInterface,
                                                    String contentBinding) {
            return new RemotePoToken.Result("pot-" + contentBinding, "vd-" + contentBinding);
        }

        @Override
        public String getVisitorData() {
            return visitorData;
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void mWebIsolatesPoTokenPerHttpInterface() throws IOException {
        MWeb client = new MWeb();
        StubPoTokenSource source = new StubPoTokenSource(null);
        HttpInterfaceManager managerA = HttpClientTools.createCookielessThreadLocalManager();
        HttpInterfaceManager managerB = HttpClientTools.createCookielessThreadLocalManager();

        try (HttpInterface ifaceA = managerA.getInterface();
             HttpInterface ifaceB = managerB.getInterface()) {
            client.preparePlayback(source, ifaceA, "videoA");
            client.preparePlayback(source, ifaceB, "videoB");

            Assertions.assertEquals("pot-videoA", client.getPoToken(ifaceA));
            Assertions.assertEquals("pot-videoB", client.getPoToken(ifaceB));

            ClientConfig configA = client.getBaseClientConfig(ifaceA);
            ClientConfig configB = client.getBaseClientConfig(ifaceB);
            Map<String, Object> sidA = (Map<String, Object>) configA.getRoot().get("serviceIntegrityDimensions");
            Map<String, Object> sidB = (Map<String, Object>) configB.getRoot().get("serviceIntegrityDimensions");

            Assertions.assertEquals("pot-videoA", sidA.get("poToken"));
            Assertions.assertEquals("pot-videoB", sidB.get("poToken"));
        } finally {
            managerA.close();
            managerB.close();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void webEmbeddedIsolatesPoTokenAndVisitorDataPerHttpInterface() throws IOException {
        WebEmbedded client = new WebEmbedded();
        StubPoTokenSource sourceA = new StubPoTokenSource("visitorA");
        StubPoTokenSource sourceB = new StubPoTokenSource("visitorB");
        HttpInterfaceManager managerA = HttpClientTools.createCookielessThreadLocalManager();
        HttpInterfaceManager managerB = HttpClientTools.createCookielessThreadLocalManager();

        try (HttpInterface ifaceA = managerA.getInterface();
             HttpInterface ifaceB = managerB.getInterface()) {
            client.preparePlayback(sourceA, ifaceA, "v1");
            client.preparePlayback(sourceB, ifaceB, "v2");

            Assertions.assertEquals("pot-visitorA", client.getPoToken(ifaceA));
            Assertions.assertEquals("pot-visitorB", client.getPoToken(ifaceB));
            Assertions.assertEquals("vd-visitorA", ifaceA.getContext().getAttribute(Client.VISITOR_DATA_CONTEXT_ATTRIBUTE));
            Assertions.assertEquals("vd-visitorB", ifaceB.getContext().getAttribute(Client.VISITOR_DATA_CONTEXT_ATTRIBUTE));

            ClientConfig configA = client.getBaseClientConfig(ifaceA);
            ClientConfig configB = client.getBaseClientConfig(ifaceB);
            Map<String, Object> sidA = (Map<String, Object>) configA.getRoot().get("serviceIntegrityDimensions");
            Map<String, Object> sidB = (Map<String, Object>) configB.getRoot().get("serviceIntegrityDimensions");

            Assertions.assertEquals("pot-visitorA", sidA.get("poToken"));
            Assertions.assertEquals("pot-visitorB", sidB.get("poToken"));
        } finally {
            managerA.close();
            managerB.close();
        }
    }
}
