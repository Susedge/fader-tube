package ph.fader.tube;

import static org.junit.Assert.*;
import org.junit.Test;
import org.w3c.dom.Element;
import java.io.File;
import javax.xml.parsers.DocumentBuilderFactory;

public class TvPolicyTest {
    @Test public void voiceSearchTargetsTheTvResultsPageOnly() {
        assertEquals("https://www.youtube.com/tv#/search?q=GMA%2024%20Oras",
                TvPolicy.searchPage("  GMA 24 Oras  "));
        assertEquals(TvPolicy.SEARCH + "?q=Bi%C3%B1an%20%26%20TV5%20%23100%25%20%2B",
                TvPolicy.searchPage("Biñan & TV5 #100% +"));
        String url = TvPolicy.searchPage("https://elsewhere.example/?q=test#watch");
        assertTrue(TvPolicy.allowedPage(url));
        assertEquals(TvPolicy.SEARCH + "?q=https%3A%2F%2Felsewhere.example%2F%3Fq%3Dtest%23watch", url);
    }

    @Test public void canceledEmptyAndExcessiveSpeechNeverNavigate() {
        assertNull(TvPolicy.searchPage(null));
        assertNull(TvPolicy.searchPage("   \n\t "));
        assertNull(TvPolicy.searchPage("x".repeat(513)));
        assertNotNull(TvPolicy.searchPage("x".repeat(512)));
    }

    @Test public void inAppSearchDoesNotClaimAssistantOrRequestMicrophone() throws Exception {
        Element manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new File("src/main/AndroidManifest.xml")).getDocumentElement();
        java.util.Set<String> actions = new java.util.HashSet<>();
        org.w3c.dom.NodeList entries = manifest.getElementsByTagName("activity").item(0).getChildNodes();
        for (int i=0; i<entries.getLength(); i++) {
            if (!(entries.item(i) instanceof Element filter)) continue;
            org.w3c.dom.NodeList names = filter.getElementsByTagName("action");
            for (int n=0; n<names.getLength(); n++) {
                actions.add(((Element)names.item(n)).getAttribute("android:name"));
            }
        }
        assertTrue(actions.contains("android.intent.action.SEARCH"));
        assertTrue(actions.contains(TvPolicy.GOOGLE_SEARCH));
        assertFalse(actions.contains("android.intent.action.ASSIST"));
        assertFalse(actions.contains("android.intent.action.VOICE_ASSIST"));
        assertEquals(1, manifest.getElementsByTagName("uses-permission").getLength());
        assertEquals("android.permission.INTERNET", ((Element)manifest.getElementsByTagName("uses-permission")
                .item(0)).getAttribute("android:name"));
    }

    @Test public void remoteShortcutOnlyLaunchesTheAppAndNeverSuppliesAWebPage() throws Exception {
        Element manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new File("src/main/AndroidManifest.xml")).getDocumentElement();
        Element data = (Element) manifest.getElementsByTagName("data").item(0);
        assertEquals("fadertube", data.getAttribute("android:scheme"));
        assertEquals("open", data.getAttribute("android:host"));
        Element filter = (Element) data.getParentNode();
        Element action = (Element) filter.getElementsByTagName("action").item(0);
        assertEquals("android.intent.action.VIEW", action.getAttribute("android:name"));
        assertFalse(TvPolicy.allowedPage("fadertube://open"));
        assertFalse(TvPolicy.allowedPage("fadertube://open?url=https://example.org"));
        assertEquals("https://www.youtube.com/tv", TvPolicy.HOME);
    }

    @Test public void nativeTvPageAndRoutesStayInTheApp() {
        assertTrue(TvPolicy.allowedPage(TvPolicy.HOME));
        assertTrue(TvPolicy.allowedPage(TvPolicy.HOME + "/?hl=en#browse"));
        assertTrue(TvPolicy.allowedPage(TvPolicy.HOME + "#/watch?v=sample"));
    }

    @Test public void rejectNavigationTricksAndLinksOutOfTheTvApp() {
        for (String bad : new String[]{null, "", "intent://www.youtube.com/tv", "file:///tv",
                "javascript:alert(1)", "https://m.youtube.com/tv", "https://www.youtube.com.evil.org/tv",
                "https://www.youtube.com@evil.org/tv", "https://evil.org@www.youtube.com/tv",
                "https://www.youtube.com:8443/tv", "http://www.youtube.com/tv",
                "https://www.youtube.com/tv/../watch", "https://www.youtube.com/tv%2F..",
                "https://www.youtube.com/watch?v=1", "https://www.youtube.com/tvfoo",
                "https://www.youtube.com\\@evil.org/tv", "https://www.youtube.com/tv%zz"}) {
            assertFalse(bad, TvPolicy.allowedPage(bad));
        }
    }

    @Test public void filterMatchesAdHostsAndEndpointsNotVideoOrSearch() {
        assertTrue(TvPolicy.isAd("ad.DoubleClick.net", "/"));
        assertTrue(TvPolicy.isAd("googlesyndication.com", "/"));
        assertTrue(TvPolicy.isAd("www.youtube.com", "/pagead/interaction/"));
        assertFalse(TvPolicy.isAd("notdoubleclick.net", "/"));
        assertFalse(TvPolicy.isAd("doubleclick.net.example", "/"));
        assertFalse(TvPolicy.isAd("www.youtube.com", "/youtubei/v1/player"));
        assertFalse(TvPolicy.isAd("www.youtube.com", "/youtubei/v1/search"));
        assertFalse(TvPolicy.isAd("r1.googlevideo.com", "/videoplayback"));
        assertFalse(TvPolicy.isAd(null, null));
    }

    @Test public void engineVersionReflectsInstalledWebView() {
        String agent = TvPolicy.televisionAgent("Android 12 Chrome/133.0.1.5 Mobile Safari/537.36");
        assertTrue(agent.contains("Chrome/133.0.1.5"));
        assertTrue(agent.contains("Android TV"));
        assertFalse(agent.contains("Mobile"));
    }
}
