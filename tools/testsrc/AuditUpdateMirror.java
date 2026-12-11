import io.ghx.vpn.core.UpdatePolicy;
import java.net.URI;
import java.util.Arrays;

/** Policy-only audit of the mirror transport: no socket, no file, no install. */
public final class AuditUpdateMirror {
    static int checks;
    static void ok(boolean value, String what) { checks++; if (!value) throw new AssertionError(what); }
    static boolean reject(Runnable r) { try { r.run(); return false; } catch (RuntimeException e) { return true; } }
    public static void main(String[] args) {
        String canonical = UpdatePolicy.REPO + "/releases/download/v2.7/qinglian_2.7.apk";
        ok(UpdatePolicy.MIRRORS.length == 2, "two mirrors");
        ok(UpdatePolicy.MIRROR_1.startsWith("https://") && UpdatePolicy.MIRROR_1.endsWith("/"), "mirror 1 is an https prefix");
        ok(UpdatePolicy.MIRROR_2.startsWith("https://") && UpdatePolicy.MIRROR_2.endsWith("/"), "mirror 2 is an https prefix");
        ok(UpdatePolicy.MIRROR_API.startsWith("https://"), "metadata mirror is https");
        String[] sources = UpdatePolicy.assetSources(canonical);
        ok(sources.length == 3, "direct + two mirrors");
        ok(sources[0].equals(canonical), "direct GitHub first");
        ok(sources[1].equals(UpdatePolicy.MIRROR_1 + canonical), "mirror 1 keeps the canonical path");
        ok(sources[2].equals(UpdatePolicy.MIRROR_2 + canonical), "mirror 2 keeps the canonical path");
        ok(reject(() -> UpdatePolicy.assetSources("https://evil.invalid/x.apk")), "foreign canonical rejected");
        ok(reject(() -> UpdatePolicy.assetSources("http://github.com/guhaoxin123/qinglian/releases/download/v2.7/x.apk")), "plaintext canonical rejected");
        ok(UpdatePolicy.assetUrl(canonical, canonical), "canonical accepted");
        ok(UpdatePolicy.assetUrl(UpdatePolicy.MIRROR_1 + canonical, canonical), "mirror 1 accepted");
        ok(UpdatePolicy.assetUrl(UpdatePolicy.MIRROR_2 + canonical, canonical), "mirror 2 accepted");
        for (String bad : new String[]{canonical + "?x=1", canonical + "#f",
                "http://" + UpdatePolicy.MIRROR_1.substring(8) + canonical,
                "https://ghfast.top.evil.invalid/" + canonical,
                UpdatePolicy.MIRROR_1 + UpdatePolicy.REPO + "/releases/download/v2.6/qinglian_2.6.apk"})
            ok(!UpdatePolicy.assetUrl(bad, canonical), "not a source: " + bad);
        String[] apis = UpdatePolicy.apiSources();
        ok(apis.length == 2 && apis[0].equals(UpdatePolicy.API), "GitHub API first");
        ok(apis[1].equals(UpdatePolicy.MIRROR_API + UpdatePolicy.API), "metadata mirror is a prefix proxy");
        ok(UpdatePolicy.apiUrl(UpdatePolicy.API), "direct API accepted");
        ok(UpdatePolicy.apiUrl(apis[1]), "mirrored API accepted");
        ok(!UpdatePolicy.apiUrl(UpdatePolicy.API + "/latest"), "suffix abuse rejected");
        ok(!UpdatePolicy.apiUrl("https://evil.invalid/" + UpdatePolicy.API), "foreign API rejected");
        ok(!UpdatePolicy.apiUrl(UpdatePolicy.MIRROR_API.replace("https://", "http://") + UpdatePolicy.API), "plaintext API mirror rejected");
        ok(!UpdatePolicy.downloadHost(UpdatePolicy.MIRROR_1 + canonical), "a mirror prefix is never a trusted host by itself");
        for (String host : new String[]{"github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"})
            ok(UpdatePolicy.downloadHost("https://" + host + "/p"), "allowed host " + host);
        for (String bad : new String[]{"https://github.com.evil.invalid/p", "https://github.com@evil.invalid/p",
                "https://u@github.com/p", "https://github.com:444/p", "https://github.com/p#f", "http://github.com/p"})
            ok(!UpdatePolicy.downloadHost(bad), "rejected origin " + bad);
        ok(UpdatePolicy.downloadHost(canonical) && UpdatePolicy.assetUrl(canonical, canonical), "release asset canonical form");
        URI mirror = URI.create(UpdatePolicy.MIRROR_1 + canonical);
        ok("https".equals(mirror.getScheme()) && mirror.getUserInfo() == null && mirror.getPort() == -1, "mirror URL shape");
        System.out.println("AuditUpdateMirror: " + checks + " checks passed; policy only, no socket, no install, no VPN");
    }
}
