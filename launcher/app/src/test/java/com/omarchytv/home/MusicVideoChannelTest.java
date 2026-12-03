package com.omarchytv.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;

/** Opt-in Music Video Channel plugin defaults off and validates https:// session responses. */
public class MusicVideoChannelTest {
    @Test
    public void offByDefaultUnlessSaved() throws Exception {
        assertFalse(new LauncherConfig(null, new JSONObject(), 0L).pluginMusicVideoChannel);
        assertFalse(new LauncherConfig(null, new JSONObject().put("plugins", new JSONObject()), 0L).pluginMusicVideoChannel);
        assertFalse(new LauncherConfig(null, new JSONObject().put("plugins", new JSONObject().put("musicVideoChannel", false)), 0L).pluginMusicVideoChannel);
        assertTrue(new LauncherConfig(null, new JSONObject().put("plugins", new JSONObject().put("musicVideoChannel", true)), 0L).pluginMusicVideoChannel);
    }

    @Test
    public void originOverrideRequiresHttps() {
        assertEquals(MusicVideoChannel.DEFAULT_ORIGIN, MusicVideoChannel.resolveOrigin(null));
        assertEquals(MusicVideoChannel.DEFAULT_ORIGIN, MusicVideoChannel.resolveOrigin(""));
        assertEquals(MusicVideoChannel.DEFAULT_ORIGIN, MusicVideoChannel.resolveOrigin("http://dev.musicvideochannel.ai"));
        assertEquals("https://dev.musicvideochannel.ai", MusicVideoChannel.resolveOrigin("https://dev.musicvideochannel.ai/"));
        assertEquals("https://dev.musicvideochannel.ai/api/omarchy/v1/session",
                MusicVideoChannel.sessionUrl("https://dev.musicvideochannel.ai/"));
    }

    @Test
    public void parseSessionValidatesHttpsStreamUrl() throws Exception {
        String ok = "{\"mode\":\"hls\",\"channel\":{\"name\":\"The AI Music Video Channel\"},"
                + "\"streamUrl\":\"https://dev.musicvideochannel.ai/api/hls/partner/omarchytv/playlist.m3u8?sid=abc.def\","
                + "\"webFallbackUrl\":\"https://dev.musicvideochannel.ai/channel\"}";
        MusicVideoChannel.Session s = MusicVideoChannel.parseSession(ok);
        assertEquals("hls", s.mode);
        assertEquals("The AI Music Video Channel", s.channelName);
        assertTrue(s.streamUrl.startsWith("https://"));

        try {
            MusicVideoChannel.parseSession("{\"mode\":\"hls\",\"streamUrl\":\"http://insecure.example/a.m3u8\"}");
            fail("expected IOException for non-https streamUrl");
        } catch (IOException expected) {
            // expected
        }
    }
}
