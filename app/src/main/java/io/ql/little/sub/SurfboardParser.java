package io.ql.little.sub;

import java.util.*;

/** Node-only Surfboard/Surge INI parser; never executes general, rules or groups. */
public final class SurfboardParser {
    private SurfboardParser() {}
    public static final class Result {
        public final List<Node> nodes = new ArrayList<Node>();
        public int invalid;
    }
    public static boolean looksLike(String text) {
        if (text == null) return false;
        for (String raw : text.split("\\r?\\n"))
            if (stripComment(raw).trim().equalsIgnoreCase("[Proxy]")) return true;
        return false;
    }
    public static List<Node> parse(String text) { return parseResult(text).nodes; }

    public static Result parseResult(String text) {
        Result out = new Result(); boolean section = false; int count = 0;
        if (text == null) return out;
        for (String raw : text.split("\\r?\\n")) {
            String line = stripComment(raw).trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("[")) { section = line.equalsIgnoreCase("[Proxy]"); continue; }
            if (!section) continue;
            if (++count > 5000) throw new IllegalArgumentException("最多导入 5000 个节点");
            try {
                int eq = unquoted(line, '=');
                if (eq < 1) throw new IllegalArgumentException();
                String name = scalar(line.substring(0, eq));
                if (name.isEmpty()) throw new IllegalArgumentException();
                List<String> fields = csv(line.substring(eq + 1));
                String type = scalar(fields.get(0)).toLowerCase(Locale.ROOT);
                if (fields.size() == 1 && (type.equals("direct") || type.equals("reject"))) continue;
                if (fields.size() < 3) throw new IllegalArgumentException();
                String host = scalar(fields.get(1));
                if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
                String portText = scalar(fields.get(2));
                if (!portText.matches("[0-9]{1,5}")) throw new IllegalArgumentException();
                int port = Integer.parseInt(portText);
                if (host.isEmpty() || port < 1 || port > 65535) throw new IllegalArgumentException();
                if (type.equals("shadowsocks")) type = "ss";
                if (type.equals("hy2")) type = "hysteria2";
                if (type.equals("socks")) type = "socks5";
                Node n = new Node(type, name, host, port);
                Map<String,String> opts = new LinkedHashMap<String,String>();
                for (int i = 3; i < fields.size(); i++) {
                    String field = fields.get(i); int e = unquoted(field, '=');
                    if (e < 1) throw new IllegalArgumentException();
                    String k = field.substring(0, e).trim().toLowerCase(Locale.ROOT);
                    if (!k.matches("[a-z][a-z0-9_-]*") || opts.containsKey(k)) throw new IllegalArgumentException();
                    opts.put(k, scalar(field.substring(e + 1)));
                }
                apply(n, opts); out.nodes.add(n);
            } catch (RuntimeException error) { out.invalid++; }
        }
        return out;
    }

    private static String alias(Map<String,String> m, String... keys) {
        String value = null; boolean found = false;
        for (String k : keys) if (m.containsKey(k)) {
            if (found) throw new IllegalArgumentException("重复的节点参数别名");
            found = true; value = m.get(k);
        }
        return value;
    }
    private static boolean bool(String value) {
        if (value == null) return false;
        if (value.equals("1") || value.equalsIgnoreCase("true")) return true;
        if (value.equals("0") || value.equalsIgnoreCase("false")) return false;
        throw new IllegalArgumentException("布尔参数格式错误");
    }
    private static void put(Node n, String key, String value) { if (value != null) n.opts.put(key, value); }
    private static void unsupported(Node n) { n.put("little-unsupported", "Little 不支持或无法保留声明的 Surfboard 参数"); }
    private static List<String> alpn(String text) {
        List<String> result = new ArrayList<String>();
        for (String item : text.split(",", -1)) {
            String value = item.trim(); if (value.isEmpty()) throw new IllegalArgumentException("ALPN 参数为空");
            result.add(value);
        }
        return result;
    }

    private static void apply(Node n, Map<String,String> m) {
        boolean transport = n.type.equals("vmess") || n.type.equals("vless") || n.type.equals("trojan");
        boolean quic = n.type.equals("tuic") || n.type.equals("hysteria2");
        String common = "udp-relay";
        if (transport || quic) common += ",tls,sni,servername,skip-cert-verify,insecure,allowinsecure,allow_insecure,alpn";
        if (transport) common += ",ws,ws-path,path,ws-headers,ws-host,network,transport,client-fingerprint,fp,grpc-service-name,service-name,h2-host,h2-path";
        String specific = n.type.equals("ss") ? "encrypt-method,method,cipher,password,obfs,obfs-host"
                : n.type.equals("vmess") ? "username,uuid,alterid,aid,encrypt-method,cipher"
                : n.type.equals("vless") ? "username,uuid,flow,encryption,packet-encoding,xudp"
                : n.type.equals("tuic") ? "username,uuid,password,congestion-controller,congestion_control,udp-relay-mode,udp_relay_mode,disable-sni,disable_sni,reduce-rtt,reduce_rtt"
                : n.type.equals("hysteria2") ? "password,auth,obfs,obfs-password"
                : "username,password";
        Set<String> allowed = new HashSet<String>(Arrays.asList((common + "," + specific).split(",")));
        for (String k : m.keySet()) if (!allowed.contains(k)) unsupported(n);
        n.put("udp", !m.containsKey("udp-relay") || bool(m.get("udp-relay")));
        // Parse declared flags even on an incompatible protocol so malformed
        // flags cannot get short-circuited or disappear during conversion.
        if (m.containsKey("tls")) n.put("tls", bool(m.get("tls")));
        String insecure = alias(m, "skip-cert-verify", "insecure", "allowinsecure", "allow_insecure");
        if (insecure != null) n.put("skip-cert-verify", bool(insecure));
        put(n, "sni", alias(m, "sni", "servername"));
        if (m.containsKey("alpn")) n.put("alpn", alpn(m.get("alpn")));
        boolean tls = n.type.equals("trojan") || quic || Boolean.TRUE.equals(n.opts.get("tls"));
        if ((n.type.equals("trojan") || quic) && Boolean.FALSE.equals(n.opts.get("tls"))) unsupported(n);
        if (!tls && (n.opts.containsKey("sni") || n.opts.containsKey("alpn") || Boolean.TRUE.equals(n.opts.get("skip-cert-verify")))) unsupported(n);

        if (transport) {
            String network = alias(m, "network", "transport"), wsFlag = m.get("ws");
            if (network != null && wsFlag != null) throw new IllegalArgumentException("重复的传输参数");
            if (network == null) network = wsFlag == null ? "tcp" : (bool(wsFlag) ? "ws" : "tcp");
            if (network.equals("http")) network = "h2";
            put(n, "network", network);
            put(n, "client-fingerprint", alias(m, "client-fingerprint", "fp"));
            if (!tls && n.opts.containsKey("client-fingerprint") && !"".equals(n.opts.get("client-fingerprint"))) unsupported(n);
            String path = alias(m, "ws-path", "path"), service = alias(m, "grpc-service-name", "service-name");
            if (network.equals("ws")) {
                if (service != null || m.containsKey("h2-path") || m.containsKey("h2-host")) unsupported(n);
                Map<String,Object> ws = new LinkedHashMap<String,Object>(), headers = new LinkedHashMap<String,Object>();
                ws.put("path", path == null ? "/" : path);
                if (m.containsKey("ws-headers")) {
                    for (String part : m.get("ws-headers").split("\\|", -1)) {
                        int colon = part.indexOf(':'); if (colon <= 0) throw new IllegalArgumentException();
                        String k = part.substring(0, colon).trim(), v = part.substring(colon + 1).trim();
                        for (String old : headers.keySet()) if (old.equalsIgnoreCase(k)) throw new IllegalArgumentException();
                        headers.put(k, v);
                    }
                }
                if (m.containsKey("ws-host")) {
                    for (String old : headers.keySet()) if (old.equalsIgnoreCase("Host")) throw new IllegalArgumentException();
                    headers.put("Host", m.get("ws-host"));
                }
                if (!headers.isEmpty()) ws.put("headers", headers);
                n.put("ws-opts", ws);
            } else if (network.equals("grpc")) {
                if (path != null || m.containsKey("ws-headers") || m.containsKey("ws-host") || m.containsKey("h2-path") || m.containsKey("h2-host")) unsupported(n);
                if (service != null) n.put("grpc-opts", Collections.<String,Object>singletonMap("grpc-service-name", service));
            } else if (network.equals("h2")) {
                if (service != null || m.containsKey("ws-path") || m.containsKey("ws-headers") || m.containsKey("ws-host")) unsupported(n);
                String h2Path = alias(m, "h2-path", "path");
                Map<String,Object> h2 = new LinkedHashMap<String,Object>();
                if (h2Path != null) h2.put("path", h2Path);
                if (m.containsKey("h2-host")) h2.put("host", Arrays.asList(m.get("h2-host").split(",", -1)));
                if (!h2.isEmpty()) n.put("h2-opts", h2);
            } else if (path != null || service != null || m.containsKey("ws-headers") || m.containsKey("ws-host") || m.containsKey("h2-path") || m.containsKey("h2-host")) unsupported(n);
        }
        if (n.type.equals("vmess") || n.type.equals("vless") || n.type.equals("tuic")) {
            put(n, "uuid", alias(m, "username", "uuid"));
            if (n.type.equals("vmess")) {
                String aid = alias(m, "alterid", "aid"), cipher = alias(m, "encrypt-method", "cipher");
                n.opts.put("alterId", aid == null ? Integer.valueOf(0) : Integer.valueOf(aid));
                put(n, "cipher", cipher == null ? "auto" : cipher);
            } else if (n.type.equals("vless")) {
                put(n, "encryption", m.get("encryption")); put(n, "flow", m.get("flow"));
                put(n, "packet-encoding", m.get("packet-encoding"));
                if (m.containsKey("xudp")) n.put("xudp", bool(m.get("xudp")));
            }
        } else put(n, "username", m.get("username"));
        put(n, "password", n.type.equals("hysteria2") ? alias(m, "password", "auth") : m.get("password"));
        if (n.type.equals("ss")) {
            put(n, "cipher", alias(m, "encrypt-method", "method", "cipher"));
            if (m.containsKey("obfs") && !m.get("obfs").equals("none")) { put(n, "plugin", m.get("obfs")); unsupported(n); }
            if (m.containsKey("obfs-host")) { n.put("plugin-opts", Collections.singletonMap("host", m.get("obfs-host"))); unsupported(n); }
        } else if (n.type.equals("hysteria2")) {
            put(n, "obfs", m.get("obfs")); put(n, "obfs-password", m.get("obfs-password"));
        } else if (n.type.equals("tuic")) {
            put(n, "udp-relay-mode", alias(m, "udp-relay-mode", "udp_relay_mode"));
            put(n, "congestion-controller", alias(m, "congestion-controller", "congestion_control"));
            String disable = alias(m, "disable-sni", "disable_sni"), reduce = alias(m, "reduce-rtt", "reduce_rtt");
            if (disable != null) n.put("disable-sni", bool(disable));
            if (reduce != null) n.put("reduce-rtt", bool(reduce));
        }
    }

    /** Tokenize without removing quotes; only scalar() may unquote a complete value. */
    private static List<String> csv(String text) {
        List<String> result = new ArrayList<String>(); char quote = 0; boolean escape = false; int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (escape) { if (c != '\\' && c != '\"' && c != '\'') throw new IllegalArgumentException(); escape = false; }
            else if (quote != 0) { if (c == '\\') escape = true; else if (c == quote) quote = 0; }
            else if (c == '\"' || c == '\'') quote = c;
            else if (c == ',') { result.add(text.substring(start, i).trim()); start = i + 1; }
        }
        if (quote != 0 || escape) throw new IllegalArgumentException();
        result.add(text.substring(start).trim()); return result;
    }
    private static String scalar(String raw) {
        String text = raw.trim(); if (text.isEmpty()) return text;
        char quote = text.charAt(0);
        if (quote != '\"' && quote != '\'') {
            if (text.indexOf('\"') >= 0 || text.indexOf('\'') >= 0) throw new IllegalArgumentException();
            return text;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == quote) { if (i != text.length() - 1) throw new IllegalArgumentException(); return out.toString(); }
            if (c == '\\') {
                if (++i == text.length()) throw new IllegalArgumentException(); c = text.charAt(i);
                if (c != '\\' && c != '\"' && c != '\'') throw new IllegalArgumentException();
            }
            out.append(c);
        }
        throw new IllegalArgumentException();
    }
    private static int unquoted(String text, char wanted) {
        char quote = 0; boolean escape = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (escape) escape = false;
            else if (quote != 0) { if (c == '\\') escape = true; else if (c == quote) quote = 0; }
            else if (c == '\"' || c == '\'') quote = c;
            else if (c == wanted) return i;
        }
        return -1;
    }
    private static String stripComment(String raw) {
        if (raw.startsWith("\uFEFF")) raw = raw.substring(1);
        char quote = 0; boolean escape = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (escape) escape = false;
            else if (quote != 0) { if (c == '\\') escape = true; else if (c == quote) quote = 0; }
            else if (c == '\"' || c == '\'') quote = c;
            else if ((i == 0 || Character.isWhitespace(raw.charAt(i - 1))) && (c == '#' || c == ';' || (c == '/' && i + 1 < raw.length() && raw.charAt(i + 1) == '/'))) return raw.substring(0, i);
        }
        return raw;
    }
}
