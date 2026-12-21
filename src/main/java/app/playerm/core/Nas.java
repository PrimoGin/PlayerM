package app.playerm.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * A NAS reached by SMB, FTP or WebDAV, at a home address and/or a Tailscale address.
 * The home address is tried first; when it does not answer quickly the Tailscale one is used.
 */
public class Nas implements java.io.Serializable {

    public static final String SMB = "smb", FTP = "ftp", DAV = "webdav";

    public String id = "", name = "", type = SMB, lan = "", ts = "", path = "", user = "", pass = "";
    public int port;            // 0 = default for the type
    public boolean https;       // WebDAV only
    public boolean qb;          // qBittorrent Web UI on the same NAS
    public int qbPort = 8080;
    public String qbUser = "", qbPass = "";

    /** Host chosen by {@link #host()} and when, plus which route. */
    private transient String chosen;
    private transient long chosenAt;
    private transient boolean viaTs;

    public int port() {
        if (port > 0) return port;
        switch (type) {
            case FTP: return 21;
            case DAV: return https ? 443 : 80;
            default: return 445;
        }
    }

    public String typeLabel() {
        return SMB.equals(type) ? "SMB" : FTP.equals(type) ? "FTP" : "WebDAV";
    }

    // ------------------------------------------------------------------ route: home network or Tailscale

    private static boolean reachable(String host, int port, int ms) {
        if (host == null || host.trim().isEmpty()) return false;
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host.trim(), port), ms);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** The address to use now (blocking, call off the UI thread). Cached for two minutes. */
    public synchronized String host() throws java.io.IOException {
        if (chosen != null && System.currentTimeMillis() - chosenAt < 120_000) return chosen;
        int p = port();
        if (reachable(lan, p, 1500)) { chosen = lan.trim(); viaTs = false; }
        else if (reachable(ts, p, 6000)) { chosen = ts.trim(); viaTs = true; }
        else {
            chosen = null;
            throw new java.io.IOException(ts.trim().isEmpty()
                    ? "Không vào được " + name + " (" + lan + "). Máy tính có đang dùng mạng nhà không?"
                    : "Không vào được " + name + " qua wifi nhà lẫn Tailscale. Kiểm tra Tailscale trên máy tính đã bật chưa.");
        }
        chosenAt = System.currentTimeMillis();
        return chosen;
    }

    /** Forget the route (network changed or a call failed). */
    public synchronized void resetRoute() { chosen = null; }

    public synchronized String route() {
        if (chosen == null) return "";
        return viaTs ? "qua Tailscale" : "qua wifi nhà";
    }

    // ------------------------------------------------------------------ storage

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id); o.put("name", name); o.put("type", type); o.put("lan", lan); o.put("ts", ts);
            o.put("path", path); o.put("user", user); o.put("pass", Secret.enc(pass)); o.put("port", port); o.put("https", https);
            o.put("qb", qb); o.put("qbPort", qbPort); o.put("qbUser", qbUser); o.put("qbPass", Secret.enc(qbPass));
        } catch (Exception ignored) { }
        return o;
    }

    static Nas fromJson(JSONObject o) {
        Nas n = new Nas();
        n.id = o.optString("id"); n.name = o.optString("name"); n.type = o.optString("type", SMB);
        n.lan = o.optString("lan"); n.ts = o.optString("ts"); n.path = o.optString("path");
        n.user = o.optString("user"); n.pass = Secret.dec(o.optString("pass")); n.port = o.optInt("port");
        n.https = o.optBoolean("https"); n.qb = o.optBoolean("qb"); n.qbPort = o.optInt("qbPort", 8080);
        n.qbUser = o.optString("qbUser"); n.qbPass = Secret.dec(o.optString("qbPass"));
        return n;
    }

    private static final List<Nas> CACHE = new ArrayList<>();
    private static boolean loaded;

    /** Thay SharedPreferences của Android: lưu ở &lt;thư mục dữ liệu PlayerM&gt;\\nas.json. */
    static Path storeFile() {
        // PlayerM đặt playerm.data = thư mục dữ liệu (LOCALAPPDATA hoặc data cạnh PlayerM.exe khi portable)
        String data = System.getProperty("playerm.data");
        if (data != null && !data.isEmpty()) return Paths.get(data, "nas.json");
        String base = System.getenv("LOCALAPPDATA");
        if (base == null || base.isEmpty()) base = System.getProperty("user.home");
        return Paths.get(base, "PlayerM", "nas.json");
    }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            Path f = storeFile();
            if (!Files.exists(f)) return;
            JSONArray a = new JSONArray(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
            boolean plain = false;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String p = o.optString("pass"), q = o.optString("qbPass");
                if ((!p.isEmpty() && !p.startsWith("enc1:")) || (!q.isEmpty() && !q.startsWith("enc1:"))) plain = true;
                CACHE.add(fromJson(o));
            }
            if (plain) write();      // mật khẩu lưu bản cũ: mã hoá lại ngay
        } catch (Exception ignored) { }
    }

    /** Same objects every time, so the chosen route is shared across screens. */
    public static synchronized List<Nas> all() {
        load();
        return new ArrayList<>(CACHE);
    }

    public static synchronized Nas get(String id) {
        for (Nas n : all()) if (n.id.equals(id)) return n;
        return null;
    }

    public static synchronized void save(Nas n) {
        load();
        if (n.id.isEmpty()) n.id = Long.toString(System.currentTimeMillis(), 36);
        boolean found = false;
        for (int i = 0; i < CACHE.size(); i++) {
            if (CACHE.get(i).id.equals(n.id)) { CACHE.set(i, n); found = true; }
        }
        if (!found) CACHE.add(n);
        write();
        NasFs.forget(n.id);
    }

    public static synchronized void remove(String id) {
        load();
        CACHE.removeIf(n -> n.id.equals(id));
        write();
        NasFs.forget(id);
    }

    private static void write() {
        JSONArray a = new JSONArray();
        for (Nas n : CACHE) a.put(n.toJson());
        try {
            Path f = storeFile();
            Files.createDirectories(f.getParent());
            Files.write(f, a.toString().getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException ignored) { }
    }

    /** The first NAS with qBittorrent turned on, or null. */
    public static Nas withQb() {
        for (Nas n : all()) if (n.qb) return n;
        return null;
    }
}
