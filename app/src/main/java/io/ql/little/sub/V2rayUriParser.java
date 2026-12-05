package io.ql.little.sub;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Node-only URI importer. Unknown or ambiguous options never become usable defaults. */
public final class V2rayUriParser {
    private V2rayUriParser() {}

    public static boolean looksLike(String line) {
        if (line == null) return false;
        String t = line.trim().toLowerCase(Locale.ROOT);
        for (String s : new String[]{"vmess", "vless", "trojan", "ss", "ssr", "hysteria2", "hy2", "tuic", "socks5", "socks"})
            if (t.startsWith(s + "://")) return true;
        return false;
    }

    public static List<Node> parse(String text) {
        List<Node> out = new ArrayList<Node>();
        for (String link : QlParser.split(text)) {
            try { Node n = parseOne(link); if (n != null) out.add(n); }
            catch (RuntimeException ignored) { /* One malformed node does not corrupt its neighbours. */ }
        }
        return out;
    }

    public static Node parseOne(String uri) {
        if (uri == null) return null;
        String t = uri.trim();
        int p = t.indexOf("://");
        if (p < 0) return null;
        String scheme = t.substring(0, p).toLowerCase(Locale.ROOT), body = t.substring(p + 3);
        if (scheme.equals("vmess")) return vmess(body);
        if (scheme.equals("vless") || scheme.equals("trojan")) return transportUri(body, scheme);
        if (scheme.equals("ss")) return shadowsocks(body);
        if (scheme.equals("hysteria2") || scheme.equals("hy2")) return hysteria2(body);
        if (scheme.equals("tuic")) return tuic(body);
        if (scheme.equals("socks5") || scheme.equals("socks")) return socks(body, "socks5", false);
        if ((scheme.equals("http") || scheme.equals("https")) && userInfoEnd(body) >= 0)
            return socks(body, "http", scheme.equals("https"));
        return null;
    }

    /** Percent decoding is exactly once; '+' is literal and invalid UTF-8 is rejected. */
    private static String dec(String text) {
        if (text == null) return null;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length();) {
            if (text.charAt(i) != '%') { out.append(text.charAt(i++)); continue; }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            while (i < text.length() && text.charAt(i) == '%') {
                if (i + 2 >= text.length()) throw new IllegalArgumentException("URI 转义格式错误");
                int hi = Character.digit(text.charAt(i + 1), 16), lo = Character.digit(text.charAt(i + 2), 16);
                if (hi < 0 || lo < 0) throw new IllegalArgumentException("URI 转义格式错误");
                bytes.write((hi << 4) | lo); i += 3;
            }
            try { out.append(StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes.toByteArray()))); }
            catch (CharacterCodingException e) { throw new IllegalArgumentException("URI UTF-8 格式错误"); }
        }
        return out.toString();
    }

    private static String takeName(String[] holder, String def) {
        int hash = holder[0].indexOf('#');
        if (hash < 0) return def;
        String name = dec(holder[0].substring(hash + 1));
        holder[0] = holder[0].substring(0, hash);
        return name.isEmpty() ? def : name;
    }

    private static Map<String, String> query(String text) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        int q = text.indexOf('?');
        if (q < 0) return out;
        for (String part : text.substring(q + 1).split("&", -1)) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            String key = dec(eq < 0 ? part : part.substring(0, eq));
            if (key.isEmpty() || out.containsKey(key)) throw new IllegalArgumentException("重复或无效的 URI 参数");
            out.put(key, dec(eq < 0 ? "" : part.substring(eq + 1)));
        }
        return out;
    }

    private static String stripQuery(String text) {
        int q = text.indexOf('?'); return q < 0 ? text : text.substring(0, q);
    }

    /** Userinfo belongs to the authority, not a URL in a query or a path. */
    private static int userInfoEnd(String text) {
        int end = text.length();
        for (char c : new char[]{'?', '/', '#'}) { int i = text.indexOf(c); if (i >= 0) end = Math.min(end, i); }
        int at = text.lastIndexOf('@', end - 1);
        if (at >= 0 && text.indexOf('@') != at) throw new IllegalArgumentException("节点认证格式错误");
        return at;
    }

    private static String[] splitHostPort(String text, int defaultPort) {
        String authority = stripQuery(text);
        int slash = authority.indexOf('/');
        if (slash >= 0) {
            if (!authority.substring(slash).equals("/")) throw new IllegalArgumentException("节点 URI 路径不支持");
            authority = authority.substring(0, slash);
        }
        String host = authority; int port = defaultPort;
        if (authority.startsWith("[")) {
            int close = authority.indexOf(']');
            if (close <= 1) throw new IllegalArgumentException("无效的节点地址");
            host = authority.substring(1, close);
            if (host.indexOf(':') < 0) throw new IllegalArgumentException("无效的 IPv6 地址");
            if (close + 1 < authority.length()) {
                if (authority.charAt(close + 1) != ':') throw new IllegalArgumentException("无效的节点地址");
                port = explicitPort(authority.substring(close + 2));
            }
        } else {
            int colon = authority.lastIndexOf(':');
            if (colon >= 0) {
                if (authority.indexOf(':') != colon) throw new IllegalArgumentException("IPv6 地址必须使用方括号");
                host = authority.substring(0, colon); port = explicitPort(authority.substring(colon + 1));
            }
        }
        if (host.isEmpty() || host.matches(".*[\\s\\[\\]@?#\\\\].*")) throw new IllegalArgumentException("无效的节点地址");
        return new String[]{host, String.valueOf(port)};
    }

    private static int explicitPort(String value) {
        if (value.isEmpty()) throw new IllegalArgumentException("节点端口为空");
        int port = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') throw new IllegalArgumentException("无效的节点端口");
            port = port * 10 + c - '0';
            if (port > 65535) throw new IllegalArgumentException("节点端口超出范围");
        }
        if (port == 0) throw new IllegalArgumentException("节点端口超出范围");
        return port;
    }

    /** Duplicate aliases are invalid even when their values happen to agree. */
    private static String alias(Map<String, String> m, String... keys) {
        String value = null; boolean found = false;
        for (String key : keys) if (m.containsKey(key)) {
            if (found) throw new IllegalArgumentException("重复的节点参数别名");
            value = m.get(key); found = true;
        }
        return value;
    }

    private static void put(Node n, String key, String value) { if (value != null) n.opts.put(key, value); }
    private static boolean flag(String v) {
        if (v == null) return false;
        if (v.equals("1") || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("yes")) return true;
        if (v.equals("0") || v.equalsIgnoreCase("false") || v.equalsIgnoreCase("no")) return false;
        throw new IllegalArgumentException("布尔参数格式错误");
    }
    private static void unsupported(Node n) { n.put("little-unsupported", "Little 不支持或无法保留声明的节点参数"); }
    private static void allowed(Node n, Map<String,String> q, String keys) {
        Set<String> allowed = new HashSet<String>(Arrays.asList(keys.split(",")));
        // Some exporters append an empty certificate-pin placeholder to every URI.
        // A nonempty pin must never be ignored or downgraded.
        for (String key : q.keySet()) if (!allowed.contains(key) && !(key.equals("pcs") && q.get(key).isEmpty())) unsupported(n);
    }
    private static final String INSECURE = "insecure,allowInsecure,allow_insecure,skip-cert-verify";
    private static void securityFlags(Node n, Map<String,String> q, boolean tuic) {
        String skip = alias(q, "insecure", "allowInsecure", "allow_insecure", "skip-cert-verify");
        n.put("skip-cert-verify", flag(skip));
        String disable = alias(q, "disable_sni", "disable-sni");
        if (disable != null) { n.put("disable-sni", flag(disable)); if (!tuic) unsupported(n); }
    }
    private static List<String> alpn(String text) {
        List<String> out = new ArrayList<String>();
        for (String item : text.split(",", -1)) {
            String t = item.trim(); if (t.isEmpty()) throw new IllegalArgumentException("ALPN 参数为空"); out.add(t);
        }
        return out;
    }

    private static void applyTransport(Node n, Map<String, String> q) {
        String common = "type,network,security,tls,sni,peer,servername,host,path,wspath,alpn,fp,client-fingerprint,headerType,quicSecurity,serviceName,service-name,grpc-service-name," + INSECURE;
        String quicSecurity = q.get("quicSecurity");
        if (quicSecurity != null && !quicSecurity.isEmpty() && !quicSecurity.equals("none")) unsupported(n);
        allowed(n, q, common + (n.type.equals("vless") ? ",flow,encryption,packetEncoding,packet-encoding,xudp" : ""));
        String net = alias(q, "type", "network"); if (net == null) net = "tcp";
        if (net.equals("http")) net = "h2";
        put(n, "network", net);
        String security = alias(q, "security", "tls");
        boolean tls = n.type.equals("trojan");
        if (security != null) {
            if (security.equals("tls") || security.equals("true") || security.equals("1")) tls = true;
            else if (security.equals("none") || security.equals("false") || security.equals("0")) tls = false;
            else { unsupported(n); tls = false; }
        }
        if (n.type.equals("trojan") && !tls) unsupported(n);
        n.put("tls", tls); securityFlags(n, q, false);
        String fp = alias(q, "fp", "client-fingerprint"); put(n, "client-fingerprint", fp);
        String sni = alias(q, "sni", "peer", "servername"), host = q.get("host");
        // 'host' is a transport authority, not an implicit TLS identity override.
        put(n, "servername", sni);
        if (q.containsKey("alpn")) n.put("alpn", alpn(q.get("alpn")));
        if (!tls && (sni != null || q.containsKey("alpn") || (fp != null && !fp.isEmpty()) || Boolean.TRUE.equals(n.opts.get("skip-cert-verify")))) unsupported(n);
        String header = q.get("headerType");
        if (header != null && !header.isEmpty() && !header.equals("none")) unsupported(n);
        String path = alias(q, "path", "wspath");
        String service = alias(q, "serviceName", "service-name", "grpc-service-name");
        if (service != null && service.isEmpty() && !net.equals("grpc")) service = null;
        if (net.equals("ws")) {
            if (service != null) unsupported(n);
            Map<String,Object> ws = new LinkedHashMap<String,Object>();
            ws.put("path", path == null ? "/" : path);
            if (host != null) ws.put("headers", Collections.<String,Object>singletonMap("Host", host));
            n.put("ws-opts", ws);
        } else if (net.equals("grpc")) {
            if (host != null || q.containsKey("wspath")) unsupported(n);
            if (service != null && path != null) throw new IllegalArgumentException("重复的 gRPC 服务名参数");
            String name = service == null ? path : service;
            if (name != null) n.put("grpc-opts", Collections.<String,Object>singletonMap("grpc-service-name", name));
        } else if (net.equals("h2")) {
            if (service != null || q.containsKey("wspath")) unsupported(n);
            Map<String,Object> h2 = new LinkedHashMap<String,Object>();
            if (path != null) h2.put("path", path);
            if (host != null) h2.put("host", Arrays.asList(host.split(",", -1)));
            if (!h2.isEmpty()) n.put("h2-opts", h2);
        } else if (path != null || host != null || service != null) unsupported(n);
        if (n.type.equals("vless")) {
            put(n, "flow", q.get("flow")); put(n, "encryption", q.get("encryption"));
            put(n, "packet-encoding", alias(q, "packetEncoding", "packet-encoding"));
            if (q.containsKey("xudp")) n.put("xudp", flag(q.get("xudp")));
        }
    }

    private static Node transportUri(String body, String type) {
        String[] h = {body}; String name = takeName(h, type); String rest = h[0];
        int at = userInfoEnd(rest); if (at < 1) return null;
        String[] hp = splitHostPort(rest.substring(at + 1), 443);
        Node n = new Node(type, name, hp[0], Integer.parseInt(hp[1]));
        put(n, type.equals("trojan") ? "password" : "uuid", dec(rest.substring(0, at)));
        if (type.equals("vmess")) { n.put("alterId", 0); n.put("cipher", "auto"); }
        n.put("udp", true); applyTransport(n, query(rest)); return n;
    }

    /** VMess JSON fields are typed; explicit null/objects must not become missing defaults. */
    private static String scalar(Map<String,Object> m, String key) {
        if (!m.containsKey(key)) return null;
        Object v = m.get(key);
        if (v instanceof String) return (String)v;
        if ((key.equals("port") || key.equals("v")) && v instanceof Number) return v.toString();
        if ((key.equals("tls") || key.equals("insecure") || key.equals("allowInsecure")) && (v instanceof Boolean || v instanceof Number)) return v.toString();
        throw new IllegalArgumentException("VMess 参数类型错误");
    }
    private static Node vmess(String body) {
        String[] h = {body}; String fragment = takeName(h, "");
        if (userInfoEnd(h[0]) >= 0) return transportUri(body, "vmess");
        Map<String,Object> m = Json.parseObject(B64.decodeUtf8(h[0]));
        String server = scalar(m, "add"); if (server == null || server.isEmpty()) return null;
        String rawPort = scalar(m, "port"); int port = rawPort == null ? 443 : explicitPort(rawPort);
        String ps = scalar(m, "ps"); Node n = new Node("vmess", !fragment.isEmpty() ? fragment : (ps == null ? "vmess" : ps), server, port);
        put(n, "uuid", scalar(m, "id"));
        n.opts.put("alterId", m.containsKey("aid") ? m.get("aid") : Integer.valueOf(0));
        String cipher = scalar(m, "scy"); put(n, "cipher", cipher == null ? "auto" : cipher); n.put("udp", true);
        Set<String> known = new HashSet<String>(Arrays.asList("v,ps,add,port,id,aid,scy,net,type,host,path,tls,sni,fp,alpn,allowInsecure,insecure".split(",")));
        for (String k : m.keySet()) if (!known.contains(k)) unsupported(n);
        if (m.containsKey("v")) scalar(m, "v");
        Map<String,String> q = new LinkedHashMap<String,String>();
        for (String[] pair : new String[][]{{"net","type"},{"host","host"},{"path","path"},{"tls","security"},{"sni","sni"},{"fp","fp"},{"alpn","alpn"},{"type","headerType"},{"allowInsecure","allowInsecure"},{"insecure","insecure"}}) {
            String value = scalar(m, pair[0]);
            // Empty optional VMess JSON fields are conventionally placeholders,
            // except security flags: an empty flag is malformed, not false.
            if (value != null && (!value.isEmpty() || pair[0].equals("allowInsecure") || pair[0].equals("insecure"))) q.put(pair[1], value);
        }
        applyTransport(n, q); return n;
    }

    private static Node shadowsocks(String body) {
        String[] h = {body}; String name = takeName(h, "ss"), rest = h[0], main = stripQuery(rest);
        String method = null, password = null, authority;
        // SIP002 base64 userinfo may contain '/'; scope the authority after '@'.
        int at = main.indexOf('@');
        if (at >= 0) {
            if (main.lastIndexOf('@') != at) throw new IllegalArgumentException("节点认证格式错误");
            String cred = dec(main.substring(0, at));
            if (cred.indexOf(':') < 0) cred = B64.decodeUtf8(cred);
            int c = cred.indexOf(':'); if (c < 1) return null;
            method = cred.substring(0, c); password = cred.substring(c + 1); authority = main.substring(at + 1);
        } else {
            String decoded = B64.decodeUtf8(main); int a = decoded.lastIndexOf('@'); if (a < 0) return null;
            String cred = decoded.substring(0, a); int c = cred.indexOf(':'); if (c < 1) return null;
            method = cred.substring(0, c); password = cred.substring(c + 1); authority = decoded.substring(a + 1);
        }
        String[] hp = splitHostPort(authority, 8388);
        Node n = new Node("ss", name, hp[0], Integer.parseInt(hp[1]));
        method = method.toLowerCase(Locale.ROOT);
        if (method.equals("chacha20-poly1305")) method = "chacha20-ietf-poly1305";
        put(n, "cipher", method); put(n, "password", password); n.put("udp", true);
        Map<String,String> q = query(rest); allowed(n, q, "plugin");
        if (q.containsKey("plugin")) { put(n, "plugin", q.get("plugin")); unsupported(n); }
        return n;
    }

    private static Node hysteria2(String body) {
        String[] h = {body}; String name = takeName(h, "hysteria2"), rest = h[0];
        Map<String,String> q = query(rest); int at = userInfoEnd(rest);
        String auth = alias(q, "auth", "password");
        if (at >= 0) { if (auth != null) throw new IllegalArgumentException("重复的 HY2 认证参数"); auth = dec(rest.substring(0, at)); }
        String[] hp = splitHostPort(rest.substring(at + 1), 443);
        Node n = new Node("hysteria2", name, hp[0], Integer.parseInt(hp[1]));
        allowed(n, q, "auth,password,sni,peer,servername,alpn,obfs,obfs-password," + INSECURE);
        put(n, "password", auth); put(n, "sni", alias(q, "sni", "peer", "servername"));
        securityFlags(n, q, false); put(n, "obfs", q.get("obfs")); put(n, "obfs-password", q.get("obfs-password"));
        if (q.containsKey("alpn")) n.put("alpn", alpn(q.get("alpn")));
        n.put("udp", true); return n;
    }

    private static Node tuic(String body) {
        String[] h = {body}; String name = takeName(h, "tuic"), rest = h[0];
        int at = userInfoEnd(rest); if (at < 1) return null;
        String cred = rest.substring(0, at); int colon = cred.indexOf(':'); if (colon < 1) return null;
        Map<String,String> q = query(rest); String[] hp = splitHostPort(rest.substring(at + 1), 443);
        Node n = new Node("tuic", name, hp[0], Integer.parseInt(hp[1]));
        put(n, "uuid", dec(cred.substring(0, colon))); put(n, "password", dec(cred.substring(colon + 1)));
        allowed(n, q, "sni,peer,servername,alpn,congestion_control,congestion-controller,udp_relay_mode,udp-relay-mode,reduce_rtt,reduce-rtt,disable_sni,disable-sni," + INSECURE);
        put(n, "sni", alias(q, "sni", "peer", "servername")); securityFlags(n, q, true);
        put(n, "congestion-controller", alias(q, "congestion_control", "congestion-controller"));
        put(n, "udp-relay-mode", alias(q, "udp_relay_mode", "udp-relay-mode"));
        String reduce = alias(q, "reduce_rtt", "reduce-rtt"); if (reduce != null) n.put("reduce-rtt", flag(reduce));
        if (q.containsKey("alpn")) n.put("alpn", alpn(q.get("alpn")));
        n.put("udp", true); return n;
    }

    private static Node socks(String body, String type, boolean tls) {
        String[] h = {body}; String name = takeName(h, type), rest = h[0];
        int at = userInfoEnd(rest); String cred = at < 0 ? "" : rest.substring(0, at);
        String[] hp = splitHostPort(rest.substring(at + 1), type.equals("http") ? (tls ? 443 : 80) : 1080);
        Node n = new Node(type, name, hp[0], Integer.parseInt(hp[1]));
        if (!query(rest).isEmpty()) unsupported(n);
        if (at >= 0) {
            int c = cred.indexOf(':'); if (c < 1) throw new IllegalArgumentException("SOCKS 认证格式无效");
            put(n, "username", dec(cred.substring(0, c))); put(n, "password", dec(cred.substring(c + 1)));
        }
        if (type.equals("socks5")) n.put("udp", true); else n.put("tls", tls);
        return n;
    }
}
