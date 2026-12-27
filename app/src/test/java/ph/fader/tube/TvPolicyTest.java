package ph.fader.tube;

import static org.junit.Assert.*;
import org.junit.Test;

public class TvPolicyTest {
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
