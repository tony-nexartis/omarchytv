package com.omarchytv.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.omarchytv.home.link.LinkStore;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Opt-in built-in channel client for The AI Music Video Channel (musicvideochannel.ai).
 *
 * No static HLS playlist URL or shared secret is shipped in this app: on play, OmarchyTV calls
 * {@code POST /api/omarchy/v1/session} with the TV's existing random LinkStore id and receives a
 * short-lived, IP-bound HLS session URL played natively in {@link CastPlayerActivity}.
 */
final class MusicVideoChannel {

    static final String DEFAULT_ORIGIN = "https://www.musicvideochannel.ai";
    static final String SESSION_PATH = "/api/omarchy/v1/session";
    static final String CHANNEL_NAME = "The AI Music Video Channel";
    private static final int TIMEOUT_MS = 8_000;

    static final class Session {
        final String mode;
        final String streamUrl;
        final String channelName;
        final String webFallbackUrl;

        Session(String mode, String streamUrl, String channelName, String webFallbackUrl) {
            this.mode = mode;
            this.streamUrl = streamUrl;
            this.channelName = channelName;
            this.webFallbackUrl = webFallbackUrl;
        }
    }

    private MusicVideoChannel() {
    }

    /** Accepts an optional https:// origin override (for dev testing); otherwise uses production. */
    static String resolveOrigin(String override) {
        if (override == null) return DEFAULT_ORIGIN;
        String s = override.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (s.startsWith("https://") && s.length() > 8 && !s.contains(" ") && !s.contains("\n")) {
            return s;
        }
        return DEFAULT_ORIGIN;
    }

    static String sessionUrl(String originOverride) {
        return resolveOrigin(originOverride) + SESSION_PATH;
    }

    static Session parseSession(String jsonBody) throws IOException {
        try {
            JSONObject j = new JSONObject(jsonBody);
            String mode = j.optString("mode", "hls");
            String streamUrl = j.optString("streamUrl", "").trim();
            String webFallback = j.optString("webFallbackUrl", "").trim();
            JSONObject ch = j.optJSONObject("channel");
            String name = ch != null ? ch.optString("name", CHANNEL_NAME).trim() : CHANNEL_NAME;
            if (name.isEmpty()) name = CHANNEL_NAME;
            if ("webapp".equals(mode)) {
                if (!webFallback.startsWith("https://")) throw new IOException("invalid web fallback");
                return new Session("webapp", "", name, webFallback);
            }
            if (!streamUrl.startsWith("https://")) throw new IOException("invalid stream url");
            return new Session("hls", streamUrl, name, webFallback);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("invalid session response", e);
        }
    }

    static String appVersion(Context ctx) {
        try {
            String v = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
            return v == null ? "" : v;
        } catch (Exception ignored) {
            return "";
        }
    }

    static Session fetchSession(Context ctx, String originOverride) throws IOException {
        String tvId = new LinkStore(new File(ctx.getFilesDir(), "link.json")).tvId();
        return postSession(sessionUrl(originOverride), tvId, appVersion(ctx));
    }

    static Session postSession(String endpointUrl, String tvId, String appVersion) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpointUrl).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setInstanceFollowRedirects(false);
        conn.setDoOutput(true);
        conn.setRequestProperty("User-Agent", "OmarchyTV");
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Accept", "application/json");
        try {
            JSONObject payload = new JSONObject()
                    .put("tvId", tvId)
                    .put("platform", "android-tv")
                    .put("appVersion", appVersion == null ? "" : appVersion);
            byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(bytes);
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String body = readUtf8(in, 64 * 1024);
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            return parseSession(body);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("session request failed", e);
        } finally {
            conn.disconnect();
        }
    }

    private static String readUtf8(InputStream in, int maxBytes) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        try {
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > maxBytes) throw new IOException("response too large");
                out.write(buf, 0, n);
            }
        } finally {
            in.close();
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /** Launches live playback from an Application context (e.g. POST /v1/open from omarchy-link). */
    static void openLiveFromApp(Context appCtx, String from) {
        LauncherConfig cfg = LauncherConfig.get(appCtx);
        final String origin = cfg.pluginMusicVideoChannelOrigin;
        new Thread(() -> {
            try {
                Session s = fetchSession(appCtx, origin);
                if ("webapp".equals(s.mode) && !s.webFallbackUrl.isEmpty()) {
                    Intent w = new Intent(appCtx, WebAppActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            .putExtra("url", s.webFallbackUrl)
                            .putExtra("name", s.channelName);
                    appCtx.startActivity(w);
                    return;
                }
                Intent i = new Intent(appCtx, CastPlayerActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(CastRouter.EXTRA_ID, "mvc-" + System.currentTimeMillis())
                        .putExtra(CastRouter.EXTRA_KIND, "video")
                        .putExtra(CastRouter.EXTRA_URL, s.streamUrl)
                        .putExtra(CastRouter.EXTRA_TITLE, s.channelName)
                        .putExtra(CastRouter.EXTRA_FROM, from)
                        .putExtra(CastRouter.EXTRA_LIVE, true)
                        .putExtra(CastPlayerActivity.EXTRA_SESSION_BOOTSTRAP, "mvc")
                        .putExtra(CastPlayerActivity.EXTRA_SESSION_ORIGIN, origin);
                appCtx.startActivity(i);
            } catch (Exception ignored) {
            }
        }, "mvc-session-app").start();
    }

    /** Bootstraps a fresh IP-bound HLS session off the UI thread and starts native playback. */
    static void openLive(Activity act, String from) {
        LauncherConfig cfg = LauncherConfig.get(act);
        final String origin = cfg.pluginMusicVideoChannelOrigin;
        Toast.makeText(act, "Connecting to " + CHANNEL_NAME + "…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                Session s = fetchSession(act.getApplicationContext(), origin);
                act.runOnUiThread(() -> {
                    if (act.isFinishing()) return;
                    if ("webapp".equals(s.mode) && !s.webFallbackUrl.isEmpty()) {
                        WebAppActivity.openUrl(act, s.channelName, s.webFallbackUrl);
                        return;
                    }
                    Intent i = new Intent(act, CastPlayerActivity.class)
                            .putExtra(CastRouter.EXTRA_ID, "mvc-" + System.currentTimeMillis())
                            .putExtra(CastRouter.EXTRA_KIND, "video")
                            .putExtra(CastRouter.EXTRA_URL, s.streamUrl)
                            .putExtra(CastRouter.EXTRA_TITLE, s.channelName)
                            .putExtra(CastRouter.EXTRA_FROM, from)
                            .putExtra(CastRouter.EXTRA_LIVE, true)
                            .putExtra(CastPlayerActivity.EXTRA_SESSION_BOOTSTRAP, "mvc")
                            .putExtra(CastPlayerActivity.EXTRA_SESSION_ORIGIN, origin);
                    act.startActivity(i);
                });
            } catch (Exception e) {
                act.runOnUiThread(() -> {
                    if (!act.isFinishing()) {
                        Toast.makeText(act, CHANNEL_NAME + ": " + (e.getMessage() != null ? e.getMessage() : "unavailable"), Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "mvc-session").start();
    }
}
