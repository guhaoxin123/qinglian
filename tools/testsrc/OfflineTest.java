import io.ql.little.core.*;
import io.ql.little.sub.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

/** Synthetic regression suite. Optional private fixtures emit aggregate counts only. */
public final class OfflineTest {
    static int checks;
    static final String UUID = "12345678-1234-1234-1234-123456789abc";
    static final String VL = "vless://" + UUID + "@example.org:443";
    static final String TUIC = "tuic://" + UUID + ":test@example.org:443";
    static final String HY2 = "hysteria2://test@example.org:443";
    static final String SS = "ss://YWVzLTEyOC1nY206dGVzdA@example.org:443#SS";
    static final String MLKEM = "mlkem768x25519plus.native.1rtt." + B64.encode(new byte[32]).replace("=", "").replace('+', '-').replace('/', '_');

    static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    static Node node(String uri) { return Importer.parse(uri).nodes.get(0); }
    static void good(String uri) {
        Node n = node(uri);
        check(TunnelConfig.reason(n).isEmpty(), "synthetic protocol should be supported: " + n.type);
        check(Json.parseObject(TunnelConfig.build(n, 5, "1.1.1.1", true)).containsKey("outbounds"), "config JSON");
    }
    static void bad(String uri) {
        Node n = node(uri);
        check(!TunnelConfig.reason(n).isEmpty(), "synthetic incompatible node must be rejected");
        boolean failed = false;
        try { TunnelConfig.build(n, 5, "1.1.1.1", true); } catch (IllegalArgumentException expected) { failed = true; }
        check(failed, "build must reject incompatible node");
    }
    static void invalid(String raw) {
        boolean failed = false;
        try { Importer.parse(raw); } catch (IllegalArgumentException expected) { failed = true; }
        check(failed, "synthetic malformed import must be rejected");
    }
    static void invalidUri(String uri) {
        boolean failed = false;
        try { failed = V2rayUriParser.parseOne(uri) == null; } catch (IllegalArgumentException expected) { failed = true; }
        check(failed, "synthetic malformed URI must be rejected before compatibility checks");
    }
    static Map<String,Object> vmess() {
        return Data.obj("v", "2", "ps", "V", "add", "example.org", "port", 443, "id", UUID, "aid", 0,
                "net", "ws", "path", "/ws", "tls", "tls", "scy", "auto");
    }
    static String vmUri(Map<String,Object> fields) { return "vmess://" + B64.encodeUtf8(Data.json(fields)); }
    static Map<?,?> map(Object value) { check(value instanceof Map, "synthetic config map"); return (Map<?,?>) value; }
    static void eq(Object actual, Object expected, String message) { check(Objects.equals(actual, expected), message); }

    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("--private")) { privateFixtures(Paths.get(args[1])); return; }
        localizationAndEncoding(); baseline(); uriSecurity(); transportOptions(); splitAndFormats(); surfboard(); protocolMappings();
        if (args.length > 0) writeSyntheticConfigs(Paths.get(args[0]));
        System.out.println("PASS " + checks + " offline assertions; no network/VPN/runtime used");
        if (args.length > 1) privateFixtures(Paths.get(args[1]));
    }

    static void localizationAndEncoding() {
        I18n.setLanguage("en"); eq(I18n.t("连接"),"Connect","English UI");
        eq(I18n.error("内核已退出（代码 -30）"),"Core exited (code -30)","English numeric core error");
        eq(I18n.error("Little 不支持协议：ssr"),"Unsupported protocol: ssr","English typed reason");
        eq(I18n.error("secret:test@somewhere"),"Invalid node configuration","unknown errors never echo secrets");
        String name="用户节点 English",url="https://example.org/profile?token=test";
        eq(I18n.t(name),name,"names unchanged");eq(I18n.t(url),url,"URLs unchanged");
        check(I18n.importSummary(Importer.parse(HY2),false).contains("1 nodes · 1 compatible"),"English count summary");
        I18n.setLanguage("zh");eq(I18n.error("节点密码无效"),"节点密码无效","Chinese errors");
        java.util.Locale before=java.util.Locale.getDefault();try{java.util.Locale.setDefault(java.util.Locale.ENGLISH);I18n.setLanguage("auto");eq(I18n.t("连接"),"Connect","system English");java.util.Locale.setDefault(java.util.Locale.SIMPLIFIED_CHINESE);eq(I18n.t("连接"),"连接","system Chinese");}finally{java.util.Locale.setDefault(before);I18n.setLanguage("zh");}
        for(String invalid:Arrays.asList("A","AA=","AB==","AA!==","YQ==extra","_w==")) { boolean failed=false;try{B64.decodeUtf8(invalid);}catch(IllegalArgumentException expected){failed=true;}check(failed,"strict base64/UTF8");}
        eq(B64.decodeUtf8("Y Q\r\n=="),"a","base64 layout whitespace");eq(B64.decodeUtf8("YQ"),"a","base64 unpadded");
        String uri="trojan://pass\\nword@example.org:443";eq(QlParser.split(uri).get(0),uri,"literal escaped characters retained");eq(node(uri).opts.get("password"),"pass\\nword","credential is not escape-expanded");
    }

    static void baseline() {
        good(SS); good("trojan://test@example.org:443?sni=example.org#T"); good("socks5://u:p@example.org:1080#S");
        String vm = vmUri(vmess()); good(vm);
        check(Importer.parse(B64.encodeUtf8(SS + "\n" + vm)).nodes.size() == 2, "base64 import");
        check(Importer.parse("ql://\n" + SS + "\n" + vm).nodes.size() == 2, "ql import");
        String yaml = "proxies:\n - {name: SS, type: ss, server: example.org, port: 443, cipher: aes-128-gcm, password: test}\n"
                + " - {name: HY, type: hysteria2, server: example.org, port: 443, password: test}\n";
        Importer.Result r = Importer.parse(yaml);
        check(r.nodes.size() == 2 && r.supported() == 2, "1.2 HY2 compatibility");
        bad(VL + "?security=reality&pbk=test"); good(VL + "?security=tls&flow=xtls-rprx-vision");
        good(VL + "?security=tls"); bad("trojan://test@example.org:443?type=grpc");
        bad("trojan://test@example.org:443?allowInsecure=1"); bad(SS.replace("#SS", "?plugin=unknown"));
        bad("trojan://test@example.org:443?fp=chrome"); bad("trojan://test@example.org:443?type=xhttp");
        invalid("proxies: !!java.lang.ProcessBuilder [evil]"); invalid("proxies: []\nproxies: []\n"); invalid("not a subscription");
        Node n = r.nodes.get(0); String key = LeafConfig.key(n); n.opts.put("password", "changed");
        check(!key.equals(LeafConfig.key(n)), "credentials part of identity"); n.opts.put("new-unknown-option", true);
        check(!TunnelConfig.reason(n).isEmpty(), "unknown fields fail closed");
        Map<String,Object> config = Json.parseObject(TunnelConfig.build(node(vm), 5, "1.1.1.1", true));
        eq(map(((List<?>)config.get("outbounds")).get(0)).get("protocol"), "chain", "default chain first");
        check(Data.json(config).contains("\"actors\":[\"tls\",\"ws\",\"endpoint\"]"), "TLS WS protocol order");
        good("vmess://" + UUID + "@example.org:443?tls=tls&type=ws&path=%2Fws");
        Map<String,Object> fields = vmess(); fields.put("aid", "bogus"); bad(vmUri(fields));
        fields = vmess(); fields.put("tls", "reality"); bad(vmUri(fields));
        bad("vmess://" + UUID + "@example.org:443?security=none&packetEncoding=xudp");
        bad("socks5://u:p@example.org:1080?tls=true"); bad(SS.replace("#SS", "?unknown=1"));
        bad("trojan://test@example.org:443?type=ws&host=%5Bbad"); bad("trojan://test@example.org:443?type=ws&path=%2F%2Fevil");
        Node malformed = node(vm); malformed.opts.put("tls", "yes"); check(!TunnelConfig.reason(malformed).isEmpty(), "typed boolean");
        malformed = node(vm); malformed.opts.put("alterId", 0.5); check(!TunnelConfig.reason(malformed).isEmpty(), "no integer truncation");
        malformed = node(vm); malformed.opts.put("ws-opts", "not-a-map"); check(!TunnelConfig.reason(malformed).isEmpty(), "no WS loss");
        invalid("proxies: &x [*x]"); invalid("proxies: []\nother: !!java.lang.ProcessBuilder [evil]");
        StringBuilder deeply = new StringBuilder(); for (int i = 0; i < 80; i++) deeply.append('['); deeply.append('0'); for (int i = 0; i < 80; i++) deeply.append(']');
        boolean failed = false; try { Json.parse(deeply.toString()); } catch (IllegalArgumentException expected) { failed = true; }
        check(failed, "JSON depth bounded");
        good("trojan://test@[2001:db8::1]:443?sni=example.org&type=ws&path=%2Fws");
        Node udp = node(SS); udp.opts.put("udp", false); check(!TunnelConfig.reason(udp).isEmpty(), "UDP disabled rejected");
        Node stls = node("socks5://u:p@example.org:1080"); stls.opts.put("tls", true); check(!TunnelConfig.reason(stls).isEmpty(), "SOCKS TLS rejected");
        String vlws = VL + "?encryption=none&security=tls&type=ws&host=example.org&path=%2Fvless&sni=example.org&flow=";
        good(VL + "?encryption=none&security=none&type=tcp"); good(vlws); good(VL + "?type=ws&security=none&path=%2Fvless");
        check(Data.json(LeafConfig.outbounds(node(vlws))).contains("\"actors\":[\"tls\",\"ws\",\"endpoint\"]"), "VLESS TLS/WS ordering");
        check(Data.json(LeafConfig.outbounds(node(VL))).contains("\"protocol\":\"vless\""), "standard VLESS stays in Leaf");
        for (String q : Arrays.asList("flow=xtls-rprx-vision", "security=reality&pbk=x", "encryption=mlkem768x25519plus", "encryption=", "packetEncoding=packetaddr", "type=xhttp", "fp=chrome", "security=tls&allowInsecure=1", "security=xtls", "flow=none")) bad(VL + "?" + q);
        invalid(VL + "?security=reality&security=tls"); good(VL + "?security=tls&%66low=xtls-rprx-vision");
        String vy = "proxies:\n - {name: VLESS, type: vless, server: example.org, port: 443, uuid: " + UUID + ", tls: true, encryption: none, flow: '', network: ws, ws-opts: {path: /vless, headers: {Host: example.org}}}\n";
        Importer.Result vr = Importer.parse(vy); check(vr.nodes.size() == 1 && vr.supported() == 1, "Clash standard VLESS");
        Node vn = node(VL); vn.opts.put("flow", true); check(!TunnelConfig.reason(vn).isEmpty(), "flow type fails closed");
        vn = node(VL); vn.opts.put("cipher", "auto"); check(!TunnelConfig.reason(vn).isEmpty(), "VLESS cannot ignore cipher");
        vn = node(VL); vn.opts.put("encryption", "bad"); check(!TunnelConfig.reason(vn).isEmpty(), "invalid VLESS encryption");
        good(HY2); good(TUIC); good(VL + "?encryption=" + MLKEM); good(VL + "?security=tls&fp=chrome");
        good(VL + "?security=tls&type=grpc&serviceName=svc"); good(VL + "?security=tls&type=h2&path=%2Fh2&host=example.org");
        good(VL + "?packetEncoding=xudp");
        String placeholders = "&pcs=&quicSecurity=none&serviceName=&headerType=none";
        good(vlws + placeholders); good(VL + "?security=tls&fp=chrome&encryption=" + MLKEM + placeholders);
        good(TUIC + "?pcs="); good(HY2 + "?pcs=");
        Node emptySni = node(TUIC + "?pcs=&sni=&disable_sni=1&allow_insecure=1&alpn=h3&congestion_control=bbr&udp_relay_mode=native");
        check(!TunnelConfig.reason(emptySni).isEmpty() && TunnelConfig.reason(emptySni, true).isEmpty(), "TUIC disabled empty SNI requires local opt-in");
        eq(ProtocolConfig.build(emptySni, true).get("SNI"), "", "disabled empty SNI preserved");
        bad(TUIC + "?sni="); bad(HY2 + "?sni=");
        bad(VL + "?security=tls&fp=chrome&sni=example.org."); bad(HY2 + "?sni=" + String.join("", Collections.nCopies(64,"a")) + ".org");
        emptySni.opts.put("sni", " "); check(!TunnelConfig.reason(emptySni, true).isEmpty(), "invalid nonempty SNI remains rejected");
        for (String uri : Arrays.asList(vlws + "&pcs=pin", TUIC + "?pcs=pin", HY2 + "?pcs=pin", vlws + "&quicSecurity=aes-128-gcm", vlws + "&serviceName=not-empty", vlws + "&pcs=%20")) bad(uri);
    }

    static void uriSecurity() {
        for (String base : Arrays.asList(VL + "?security=tls&", "trojan://test@example.org:443?", HY2 + "?", TUIC + "?")) {
            for (String flag : Arrays.asList("insecure", "allowInsecure", "allow_insecure", "skip-cert-verify")) {
                Node n = node(base + flag + "=1");
                eq(n.opts.get("skip-cert-verify"), true, "insecure flag retained");
                check(!TunnelConfig.reason(n).isEmpty() && TunnelConfig.reason(n, true).isEmpty(), "strict default and explicit opt-in");
                check(TunnelConfig.requestsInsecure(n), "insecure indicator");
                Map<String,Object> c = Json.parseObject(TunnelConfig.build(n, 5, "1.1.1.1", false, true));
                eq(c.get("littleAllowInsecure"), true, "opt-in in tunnel envelope");
                if (ProtocolConfig.uses(n)) eq(map(c.get("littleProtocol")).get("SkipCertVerify"), true, "bridge skip retained");
                else check(Data.json(c).contains("\"insecure\":true"), "Leaf insecure retained");
                n = node(base + flag + "=false"); check(TunnelConfig.reason(n).isEmpty(), "explicit false remains secure");
                invalidUri(base + flag + "="); invalidUri(base + flag + "=garbage");
            }
            invalidUri(base + "insecure=1&allowInsecure=garbage");
            invalidUri(base + "insecure=0&allowInsecure=1");
            invalidUri(base + "insecure=1&allowInsecure=1");
        }
        for (String flag : Arrays.asList("disable-sni", "disable_sni")) {
            Node n = node(TUIC + "?" + flag + "=true");
            eq(n.opts.get("disable-sni"), true, "TUIC disable SNI retained");
            check(!TunnelConfig.reason(n).isEmpty() && TunnelConfig.reason(n, true).isEmpty(), "TUIC disable SNI requires opt-in");
            eq(ProtocolConfig.build(n, true).get("DisableSNI"), true, "TUIC disable SNI in config");
            eq(ProtocolConfig.build(n, true).get("SkipCertVerify"), false, "disable SNI does not rewrite skip flag");
            invalidUri(TUIC + "?" + flag + "=");
        }
        invalidUri(TUIC + "?disable_sni=0&disable-sni=1");
        invalidUri(TUIC + "?congestion_control=bbr&congestion-controller=bbr");
        invalidUri(TUIC + "?udp_relay_mode=native&udp-relay-mode=quic");
        invalidUri(TUIC + "?reduce_rtt=0&reduce-rtt=1"); invalidUri(TUIC + "?reduce_rtt=");
        invalidUri(HY2 + "?auth=test"); invalidUri(HY2 + "?password=test");
        invalidUri("hysteria2://example.org:443?auth=test&password=test");
        invalidUri(VL + "?sni=example.org&peer=example.org");
        invalidUri(VL + "?security=tls&tls=tls");
        invalidUri(VL + "?type=ws&network=ws");
        invalidUri(VL + "?type=ws&path=%2Fa&wspath=%2Fb");
        invalidUri(VL + "?fp=chrome&client-fingerprint=chrome");
        invalidUri(VL + "?type=grpc&serviceName=a&path=b");
        invalidUri(VL + "?type=grpc&serviceName=a&grpc-service-name=b");
        invalidUri(VL + "?packetEncoding=xudp&packet-encoding=xudp");
        invalidUri(VL + "?insecure=1&%69nsecure=0");
        invalidUri(VL + "?sni=%FF"); invalidUri(VL + "?sni=%GG"); invalidUri(VL + "?sni=%");
        for (String p : Arrays.asList("0", "65536", "bogus", "", "1.5", "+443", "999999999999")) invalidUri("vless://" + UUID + "@example.org:" + p);
        invalidUri("vless://" + UUID + "@2001:db8::1:443");
        invalidUri(VL + "/ignored"); invalidUri("trojan://test@example.org:443/a?type=ws");
        bad(VL + "?type=ws&path="); bad(VL + "?sni=example.org"); bad(VL + "?alpn=h2");
        bad(VL + "?security=tls&sni="); invalidUri(VL + "?security=tls&alpn="); invalidUri(VL + "?security=tls&alpn=h2,");
        Node secure = node(HY2);
        Map<String,Object> c = ProtocolConfig.build(secure, true);
        eq(c.get("SkipCertVerify"), false, "global opt-in never disables a secure node's verification");
        eq(c.get("DisableSNI"), false, "global opt-in never suppresses secure node SNI");
        Importer.Result mixed = Importer.parse(HY2 + "\n" + TUIC + "?disable_sni=1\n" + VL + "?security=tls&insecure=1");
        eq(mixed.supported(), 1, "strict import support count"); eq(mixed.supported(true), 3, "opt-in import support count");
        check(mixed.summary().contains("1 个兼容") && mixed.summary(true).contains("3 个兼容"), "summary obeys opt-in");
        Map<String,Object> fields = vmess(); fields.put("allowInsecure", true); fields.put("insecure", "bogus"); invalidUri(vmUri(fields));
        for (String key : Arrays.asList("id", "net", "tls", "sni", "fp", "path", "host", "alpn", "scy")) {
            fields = vmess(); fields.put(key, Collections.singletonMap("invalid", "value")); invalidUri(vmUri(fields));
        }
        fields = vmess(); fields.put("port", 443.5); invalidUri(vmUri(fields));
        fields = vmess(); fields.put("port", null); invalidUri(vmUri(fields));
        fields = vmess(); fields.put("tls", ""); fields.put("sni", "example.org"); bad(vmUri(fields));
        fields = vmess(); fields.put("net", "tcp"); fields.put("path", "/ignored"); bad(vmUri(fields));
        fields = vmess(); fields.put("allowInsecure", ""); invalidUri(vmUri(fields));
    }

    static void transportOptions() {
        Node ws = node(VL + "?type=ws&security=tls&host=cdn.example.org&path=%2Fws%3Fredirect%3Dhttps%3A%2F%2Fexample.net%2Fa&sni=example.org&alpn=http%2F1.1");
        Map<?,?> opts = map(ws.opts.get("ws-opts"));
        eq(opts.get("path"), "/ws?redirect=https://example.net/a", "WS path exact once");
        eq(map(opts.get("headers")).get("Host"), "cdn.example.org", "WS Host retained separately");
        eq(ws.opts.get("servername"), "example.org", "SNI independently retained");
        check(TunnelConfig.reason(ws).isEmpty(), "nested WS URL supported");
        Node hostOnly = node(VL + "?type=ws&security=tls&host=cdn.example.org");
        check(!hostOnly.opts.containsKey("servername"), "WS Host never invents TLS identity");
        for (String uri : Arrays.asList(VL + "?path=%2Flost", VL + "?host=example.org", VL + "?serviceName=lost", VL + "?type=ws&serviceName=lost", VL + "?type=grpc&host=example.org", "trojan://test@example.org:443?path=%2Flost", "trojan://test@example.org:443?serviceName=lost", "trojan://test@example.org:443?type=tcp&host=example.org")) bad(uri);
        eq(node("trojan://p+a%2Bb%2540@example.org:443").opts.get("password"), "p+a+b%40", "URI plus and single percent decoding");
        eq(node("ss://aes-128-gcm:p%2Ba%2540@example.org:443").opts.get("password"), "p+a%40", "SS single percent decoding");
        eq(node("ss://" + B64.encodeUtf8("aes-128-gcm:p%2B+@") + "@example.org:443").opts.get("password"), "p%2B+@", "base64 SS password never URI decoded twice");
        good("SOCKS5://example.org:1080"); good("VLESS://" + UUID + "@[2001:db8::1]");
        Node n = node(TUIC + "?congestion_control=cubic&udp_relay_mode=quic&reduce_rtt=true&sni=example.net&alpn=h3");
        eq(n.opts.get("congestion-controller"), "cubic", "TUIC cc retained"); eq(n.opts.get("udp-relay-mode"), "quic", "TUIC relay retained"); eq(n.opts.get("reduce-rtt"), true, "TUIC RTT retained");
        n = node(HY2 + "?obfs=salamander&obfs-password=mask&sni=example.net&alpn=h3");
        eq(n.opts.get("obfs"), "salamander", "HY2 obfs retained"); eq(n.opts.get("obfs-password"), "mask", "HY2 obfs password retained");
        bad(HY2 + "?obfs-password=mask"); bad(TUIC + "?unknown=1"); bad(HY2 + "?unknown=1");
    }

    static void splitAndFormats() {
        for (String tail : Arrays.asList("?type=ws&path=/redirect?to=https://example.net/a", "?type=ws&path=/vless://nested", "#https://example.net/a", "?unknown=trojan://password@example.net:443")) {
            String uri = VL + tail;
            eq(QlParser.split(uri).size(), 1, "nested URL never splits"); eq(QlParser.split(uri).get(0), uri, "nested URL remains byte-for-byte");
        }
        eq(QlParser.split(VL + "?type=ws&path=/trailing;").get(0), VL + "?type=ws&path=/trailing;", "literal trailing punctuation preserved");
        eq(QlParser.split("\"" + VL + "\", \"" + HY2 + "\"").size(), 2, "quoted URI list");
        eq(QlParser.split(VL + "\n" + HY2 + "\t" + TUIC).size(), 3, "whitespace URI boundaries");
        eq(QlParser.split("# " + HY2 + "\n" + VL + "\n; " + TUIC).size(), 1, "comment URIs ignored");
        eq(QlParser.split(VL + HY2).size(), 1, "undelimited concatenation never guessed");
        invalid(VL + HY2);
        eq(QlParser.split("socks5://[2001:db8::1]").get(0), "socks5://[2001:db8::1]", "IPv6 closing bracket retained");
        String raw = VL + "?type=ws&path=/redirect?to=https://example.net/a\n" + HY2;
        String wrapped = QlParser.wrap(raw);
        eq(SubParser.detect(raw), SubParser.FMT_URI, "mixed protocols do not imply ql");
        eq(SubParser.detect(wrapped), SubParser.FMT_QL, "explicit wrapper has ql badge");
        eq(SubParser.detect("ql://" + B64.encodeUtf8(raw)), SubParser.FMT_QL, "ql base64 wrapper");
        eq(Importer.parse(wrapped).nodes.get(0).toYaml(), Importer.parse(raw).nodes.get(0).toYaml(), "ql wrapping parameter identity");
        eq(SubParser.detect(SubParser.unwrapBase64(B64.encodeUtf8(B64.encodeUtf8(raw)))), SubParser.FMT_URI, "two-layer base64 URI");
        String yaml = "proxies:\n - {name: H, type: hysteria2, server: example.org, port: 443, password: test}\n";
        eq(SubParser.detect(SubParser.unwrapBase64(B64.encodeUtf8(yaml))), SubParser.FMT_CLASH, "base64 Clash detection");
        eq(SubParser.parseNodes("\uFEFF" + VL, SubParser.FMT_URI).size(), 1, "BOM normalization consistent");
    }

    static SurfboardParser.Result surf(String line) { return SurfboardParser.parseResult("[Proxy]\n" + line + "\n"); }
    static void surfInvalid(String line) { SurfboardParser.Result r = surf(line); check(r.invalid == 1 && r.nodes.isEmpty(), "malformed Surfboard row rejected"); }
    static void surfBad(String line) { SurfboardParser.Result r = surf(line); check(r.nodes.size() == 1 && !TunnelConfig.reason(r.nodes.get(0), true).isEmpty(), "unsupported Surfboard row stays unusable"); }
    static void surfboard() {
        String prefix = "N = vless, example.org, 443, uuid=" + UUID;
        SurfboardParser.Result r = surf("\"Name=one, two\" = trojan, example.org, 443, password=\" p,a=ss \", sni=example.org, ws=true, ws-path=\"/a,b?x=y\", ws-headers=\"Host:cdn.example.org|X-Test:one,two\" # trailing comment");
        check(r.invalid == 0 && r.nodes.size() == 1, "Surfboard quoted name and CSV");
        Node n = r.nodes.get(0); eq(n.name, "Name=one, two", "quoted name retains equals and comma");
        eq(n.opts.get("password"), " p,a=ss ", "quoted password whitespace and commas retained");
        eq(map(n.opts.get("ws-opts")).get("path"), "/a,b?x=y", "quoted WS path retained");
        eq(map(map(n.opts.get("ws-opts")).get("headers")).get("X-Test"), "one,two", "quoted WS header comma");
        check(TunnelConfig.reason(n).isEmpty(), "quoted Surfboard node supported");
        n = surf("N = trojan, example.org, 443, password=\"a\\\"b\\\\c\"").nodes.get(0);
        eq(n.opts.get("password"), "a\"b\\c", "Surfboard quoted escapes");
        n = surf("N = trojan, example.org, 443, password=\"a # b ; c // d\"").nodes.get(0);
        eq(n.opts.get("password"), "a # b ; c // d", "quoted comments remain data");
        check(SurfboardParser.looksLike("[Proxy] # heading\n" + prefix), "section inline comment detection");
        check(SurfboardParser.parseResult("[General]\nN = invalid\n[Proxy]\nDirect = direct\nReject = reject\n" + prefix + "\n[Rule]\nOTHER=whatever").nodes.size() == 1, "node-only sections");
        for (String line : Arrays.asList("N = trojan, example.org, 443, password=\"unterminated", "N = trojan, example.org, 443, password=\"a\\qb\"", "N = trojan, example.org, 443, password=\"a\"suffix", "N = trojan, example.org, 443, password=pre\"a\"", prefix + ", uuid=" + UUID, prefix + ", username=" + UUID, prefix + ", ws=true, ws-path=/a, path=/b", prefix + ", sni=example.org, servername=example.org", prefix + ", skip-cert-verify=true, insecure=false", prefix + ", ws=true, network=ws", prefix + ", tls=", prefix + ", skip-cert-verify=", prefix + ", ws=true, ws-headers=\"Host:example.org|host:example.net\"", prefix + ", ws=true, ws-headers=\"Host:example.org\", ws-host=example.net", "N = ss, example.org, 443, encrypt-method=aes-128-gcm, method=aes-128-gcm, password=test", "N = hysteria2, example.org, 443, password=test, auth=test", "N = tuic, example.org, 443, uuid=" + UUID + ", password=test, disable-sni=true, disable_sni=false")) surfInvalid(line);
        for (String line : Arrays.asList(prefix + ", path=/lost", prefix + ", ws=false, ws-path=/lost", prefix + ", sni=example.org", prefix + ", tls=true, encryption=", prefix + ", tls=true, unknown=true", "N = trojan, example.org, 443, password=test, tls=false", "N = socks5, example.org, 1080, username=u, password=p, ws=true", "N = ss, example.org, 443, encrypt-method=aes-128-gcm, password=test, obfs=", "N = ss, example.org, 443, encrypt-method=aes-128-gcm, password=test, obfs-host=example.net", "N = hysteria2, example.org, 443, password=test, ws=true")) surfBad(line);
        n = surf(prefix + ", tls=true, flow=xtls-rprx-vision, client-fingerprint=chrome, skip-cert-verify=true").nodes.get(0);
        check(!TunnelConfig.reason(n).isEmpty() && TunnelConfig.reason(n, true).isEmpty(), "Surfboard opt-in preserves VLESS flow/fingerprint");
        eq(n.opts.get("flow"), "xtls-rprx-vision", "Surfboard flow retained");
        n = surf(prefix + ", tls=true, network=grpc, grpc-service-name=svc").nodes.get(0);
        eq(ProtocolConfig.build(n).get("GRPCServiceName"), "svc", "Surfboard gRPC retained");
        n = surf(prefix + ", tls=true, network=h2, h2-path=/h2, h2-host=\"example.org,example.net\"").nodes.get(0);
        eq(ProtocolConfig.build(n).get("H2Host"), Arrays.asList("example.org", "example.net"), "Surfboard H2 hosts retained");
        n = surf("N = tuic, example.org, 443, uuid=" + UUID + ", password=test, disable-sni=true, udp-relay-mode=quic, congestion-controller=cubic, reduce-rtt=true").nodes.get(0);
        check(!TunnelConfig.reason(n).isEmpty() && TunnelConfig.reason(n, true).isEmpty(), "Surfboard TUIC opt-in");
        eq(ProtocolConfig.build(n, true).get("ReduceRTT"), true, "Surfboard TUIC RTT retained");
        r = surf("A = trojan, example.org, 443, password=test, skip-cert-verify=bad\nB = hysteria2, example.org, 443, password=test");
        check(r.invalid == 1 && r.nodes.size() == 1, "malformed row does not poison neighbouring row");
    }

    static void protocolMappings() {
        Map<String,Object> p = ProtocolConfig.build(node(VL + "?encryption=" + MLKEM));
        eq(p.get("Encryption"), MLKEM, "MLKEM exact config"); eq(p.get("Type"), "vless", "VLESS protocol selected");
        check(!p.containsKey("SNI"), "plaintext VLESS does not invent SNI");
        p = ProtocolConfig.build(node(VL + "?security=tls&flow=xtls-rprx-vision&fp=chrome&sni=example.net"));
        eq(p.get("Flow"), "xtls-rprx-vision", "Vision config retained"); eq(p.get("ClientFingerprint"), "chrome", "fingerprint retained"); eq(p.get("SNI"), "example.net", "SNI config retained");
        p = ProtocolConfig.build(node(VL + "?security=tls&type=grpc&serviceName=svc&alpn=h2"));
        eq(p.get("Network"), "grpc", "gRPC network"); eq(p.get("GRPCServiceName"), "svc", "gRPC service"); eq(p.get("ALPN"), Arrays.asList("h2"), "gRPC ALPN");
        p = ProtocolConfig.build(node(VL + "?security=tls&type=h2&path=%2Fh2&host=example.org%2Cexample.net&alpn=h2"));
        eq(p.get("H2Path"), "/h2", "H2 path"); eq(p.get("H2Host"), Arrays.asList("example.org", "example.net"), "H2 host list");
        p = ProtocolConfig.build(node(TUIC + "?congestion_control=cubic&udp_relay_mode=quic&reduce_rtt=true"));
        eq(p.get("CongestionController"), "cubic", "TUIC config cc"); eq(p.get("UDPRelayMode"), "quic", "TUIC config UDP mode"); eq(p.get("ReduceRTT"), true, "TUIC config RTT");
        p = ProtocolConfig.build(node(HY2 + "?obfs=salamander&obfs-password=mask&alpn=h3"));
        eq(p.get("Obfs"), "salamander", "HY2 obfs config"); eq(p.get("ObfsPassword"), "mask", "HY2 obfs password config");
        for (String uri : Arrays.asList(VL + "?encryption=" + MLKEM, VL + "?security=tls&fp=chrome", TUIC, HY2)) {
            Node n = node(uri); String before = n.toYaml();
            Map<String,Object> envelope = Json.parseObject(TunnelConfig.build(n, 12345, "1.1.1.1", true));
            check(envelope.containsKey("littleProtocol"), "protocol envelope present"); eq(envelope.get("littleAllowInsecure"), false, "default envelope strict");
            TunnelConfig.replaceBridge(envelope, 12345, String.join("", Collections.nCopies(64, "a")));
            check(!envelope.containsKey("littleProtocol"), "private extension removed before Leaf");
            check(Data.json(envelope).contains("127.0.0.1"), "authenticated loopback bridge only");
            eq(n.toYaml(), before, "building config never mutates node");
        }
        bad(VL + "?security=tls&flow=xtls-rprx-vision&type=ws"); bad(VL + "?encryption=mlkem768x25519plus.native.1rtt.invalid");
        bad(VL + "?security=tls&type=grpc&alpn=http%2F1.1"); bad(HY2 + "?alpn=h2");
        Node n = node(VL); n.opts.put("ws-opts", Collections.singletonMap("path", "/ignored")); check(!TunnelConfig.reason(n).isEmpty(), "Clash mismatched ws options rejected");
        n = node(VL); n.opts.put("alpn", Arrays.asList("h2")); check(!TunnelConfig.reason(n).isEmpty(), "Clash plaintext ALPN rejected");
        n = node(HY2); n.opts.put("skip-cert-verify", "true"); check(!TunnelConfig.reason(n, true).isEmpty(), "opt-in does not waive typed flags");
    }

    static void writeSyntheticConfigs(Path dir) throws Exception {
        Files.createDirectories(dir); int i = 0;
        for (String uri : Arrays.asList(SS, vmUri(vmess()), "trojan://test@example.org:443", "socks5://u:p@example.org:1080", VL, VL + "?security=tls", VL + "?type=ws&path=%2Fvless", VL + "?type=ws&security=tls&path=%2Fvless")) {
            Files.write(dir.resolve("config-" + i++ + ".json"), LeafConfig.build(node(uri), -1, "1.1.1.1", true).getBytes(StandardCharsets.UTF_8));
        }
        Files.write(dir.resolve("config-tun-syntax.json"), LeafConfig.build(node(SS), 12345, "1.1.1.1", false).getBytes(StandardCharsets.UTF_8));
        Files.write(dir.resolve("config-leaf-insecure.json"), LeafConfig.build(node("trojan://test@example.org:443?insecure=1"), -1, "1.1.1.1", false, true).getBytes(StandardCharsets.UTF_8));
        i = 0;
        for (String uri : Arrays.asList(VL + "?encryption=" + MLKEM, VL + "?security=tls&flow=xtls-rprx-vision&fp=chrome", VL + "?security=tls&type=grpc&serviceName=svc", VL + "?security=tls&type=h2&path=%2Fh2", TUIC, HY2, TUIC + "?disable_sni=1", HY2 + "?insecure=1")) {
            Files.write(dir.resolve("protocol-" + i++ + ".json"), Data.json(ProtocolConfig.build(node(uri), true)).getBytes(StandardCharsets.UTF_8));
        }
    }

    /** No node values, exception text, raw content, URLs or paths are ever printed here. */
    static void privateFixtures(Path dir) throws Exception {
        for (int i = 1; i <= 5; i++) {
            Map<String,Integer> protocols = new TreeMap<String,Integer>(), strict = new TreeMap<String,Integer>(), optIn = new TreeMap<String,Integer>();
            try {
                Importer.Result result = Importer.parse(new String(Files.readAllBytes(dir.resolve("subscription-" + i + ".raw")), StandardCharsets.UTF_8));
                for (Node n : result.nodes) {
                    String protocol = Arrays.asList("ss", "vmess", "vless", "trojan", "socks5", "tuic", "hysteria2", "hy2").contains(n.type) ? n.type : "other";
                    increment(protocols, protocol.equals("hy2") ? "hysteria2" : protocol);
                    String a = TunnelConfig.reason(n), b = TunnelConfig.reason(n, true);
                    increment(strict, category(n, a, b)); increment(optIn, category(n, b, b));
                    String identity = LeafConfig.key(n);
                    if (b.isEmpty()) {
                        Map<String,Object> config = Json.parseObject(TunnelConfig.build(n, -1, "1.1.1.1", false, true));
                        check(config.containsKey("outbounds"), "private fixture config shape");
                    }
                    check(identity.equals(LeafConfig.key(n)), "private fixture node mutation");
                }
                if (result.invalid > 0) { strict.put("parse_invalid", result.invalid); optIn.put("parse_invalid", result.invalid); }
                check(result.supported() <= result.supported(true), "private fixture opt-in monotonicity");
            } catch (Exception error) {
                // Deliberately never print the exception: parsers/libraries can include secrets.
                increment(strict, "fixture_or_import_error"); increment(optIn, "fixture_or_import_error");
            }
            System.out.println(Data.json(Data.obj("fixture", i, "protocolCounts", protocols, "strictReasonCounts", strict, "optInReasonCounts", optIn)));
        }
    }
    static void increment(Map<String,Integer> counts, String key) { counts.put(key, counts.containsKey(key) ? counts.get(key) + 1 : 1); }
    static String category(Node n, String reason, String optedReason) {
        if (reason.isEmpty()) return "supported";
        if (optedReason.isEmpty()) return "insecure_opt_in_required";
        if (!Arrays.asList("ss", "vmess", "vless", "trojan", "socks5", "tuic", "hysteria2", "hy2").contains(n.type)) return "unsupported_protocol";
        if (n.opts.containsKey("little-unsupported") || n.opts.containsKey("reality-opts") || reason.contains("不支持参数")) return "unsupported_options";
        if (reason.contains("ALPN")) return "invalid_alpn";
        if (reason.contains("传输") || reason.contains("WebSocket") || reason.contains("gRPC") || reason.contains("H2")) return "invalid_transport";
        if (reason.contains("加密") || reason.contains("flow") || reason.contains("指纹")) return "unsupported_security";
        if (reason.contains("证书") || reason.contains("TLS") || reason.contains("SNI")) return "invalid_tls_options";
        if (reason.contains("UDP")) return "invalid_udp_options";
        return "invalid_node_parameters";
    }
}
