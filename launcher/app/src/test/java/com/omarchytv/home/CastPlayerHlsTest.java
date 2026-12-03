package com.omarchytv.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Internet live HLS streams must not be rejected by MIME or starved by the 2 s LAN screen-mirror buffer. */
public class CastPlayerHlsTest {
    @Test
    public void hlsMimeIsAllowedWhileDashStaysUnsupported() {
        assertFalse(CastPlayerActivity.isUnsupportedAdaptiveMime(null));
        assertFalse(CastPlayerActivity.isUnsupportedAdaptiveMime("application/vnd.apple.mpegurl"));
        assertFalse(CastPlayerActivity.isUnsupportedAdaptiveMime("application/x-mpegurl"));
        assertFalse(CastPlayerActivity.isUnsupportedAdaptiveMime("video/mp4"));
        assertTrue(CastPlayerActivity.isUnsupportedAdaptiveMime("application/dash+xml"));
    }

    @Test
    public void tightLiveTimeoutAppliesOnlyToLanScreenMirror() {
        assertTrue(CastPlayerActivity.isLanLiveTarget(true, "http", "192.168.1.40"));
        assertEquals(5_000, CastPlayerActivity.readTimeoutMsFor(true, "http", "192.168.1.40"));

        assertFalse(CastPlayerActivity.isLanLiveTarget(true, "https", "www.musicvideochannel.ai"));
        assertEquals(15_000, CastPlayerActivity.readTimeoutMsFor(true, "https", "www.musicvideochannel.ai"));
        assertFalse(CastPlayerActivity.isLanLiveTarget(false, "http", "192.168.1.40"));
        assertEquals(15_000, CastPlayerActivity.readTimeoutMsFor(false, "http", "192.168.1.40"));
    }
}
