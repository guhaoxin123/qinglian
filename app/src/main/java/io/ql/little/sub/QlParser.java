package io.ql.little.sub;

import java.util.ArrayList;
import java.util.List;

/**
 * ql 显式包装解码和通用 URI 切分；使用本类拆分并不表示内容属于 ql 格式。
 *
 * <p>链接必须有明确的空白或引用边界；不猜测无分隔符拼接的链接，
 * 也不把参数中的 URL 当作新节点。只切分并交给协议解析器，不联网。</p>
 */
public final class QlParser {

    /** 支持的链接前缀，最长优先（ssr:// 必须先于 ss:// 判断）。 */
    private static final String[] SCHEMES = {
            "vmess://", "vless://", "trojan://", "hysteria2://", "hy2://",
            "tuic://", "socks5://", "socks://", "ssr://", "ss://", "https://", "http://"
    };

    /** 可选的 ql 自描述前缀，正文可以是明文混合，也可以再包一层 base64。 */
    private static final String WRAP = "ql://";
    private static final String WRAP_BARE = "ql:";

    private QlParser() {
    }

    /** 是否带 ql:// 或 ql: 前缀。 */
    public static boolean hasWrapper(String text) {
        String t = text == null ? "" : text.trim();
        return startsWith(t, WRAP) || startsWith(t, WRAP_BARE);
    }

    /** 去掉 ql 前缀；正文若是整段 base64 再解一层；其它情况原样返回。 */
    public static String unwrap(String text) {
        String t = text == null ? "" : text.trim();
        if (!hasWrapper(t)) return t;
        t = startsWith(t, WRAP) ? t.substring(WRAP.length()).trim()
                : t.substring(WRAP_BARE.length()).trim();
        if (!split(t).isEmpty()) return t;
        if (B64.looksLike(t)) {
            String decoded = B64.decodeUtf8(t).trim();
            if (!split(decoded).isEmpty()) return decoded;
        }
        return t;
    }

    /** Explicit, lossless format conversion: never serializes or edits individual URIs. */
    public static String wrap(String raw) {
        String text = SubParser.unwrapBase64(raw);
        int format = SubParser.detect(text);
        if (format != SubParser.FMT_URI && format != SubParser.FMT_QL)
            throw new IllegalArgumentException("只能转换有有效节点的 URI / ql 订阅");
        List<Node> before = SubParser.parseNodes(text, format);
        if (before.isEmpty()) throw new IllegalArgumentException("订阅没有可解析的节点");
        String wrapped = format == SubParser.FMT_QL ? text : WRAP + "\n" + text;
        List<Node> after = parse(wrapped);
        if (before.size() != after.size()) throw new IllegalArgumentException("转换会改变节点，已取消");
        for (int i = 0; i < before.size(); i++)
            if (!before.get(i).toYaml().equals(after.get(i).toYaml()))
                throw new IllegalArgumentException("转换会改变节点参数，已取消");
        return wrapped;
    }

    /**
     * Split only at explicit presentation boundaries. A scheme in a URI parameter,
     * path, credential or fragment is data, never another node. Delimiter-free
     * concatenation is deliberately not guessed: it is inherently ambiguous.
     */
    public static List<String> split(String text) {
        List<String> out = new ArrayList<String>();
        if (text == null) return out;
        String t = text; // Never reinterpret literal escapes inside credentials or paths.
        for (int i = 0; i < t.length(); i++) {
            String scheme = schemeAt(t, i);
            if (scheme == null || !boundary(t, i) || commentAt(t, i)) continue;
            char close = i == 0 ? 0 : closing(t.charAt(i - 1));
            int end = i + scheme.length();
            for (; end < t.length(); end++) {
                char c = t.charAt(end);
                if (Character.isWhitespace(c) || (close != 0 && c == close)) break;
            }
            // Do not strip punctuation from unquoted URI data (e.g. a fragment,
            // WS path or password). Presentation separators need whitespace.
            if (end > i + scheme.length() + 2) out.add(t.substring(i, end));
            i = end;
        }
        return out;
    }

    private static char closing(char c) {
        if (c == '\"' || c == '\'' || c == '`') return c;
        if (c == '(') return ')';
        if (c == '{') return '}';
        if (c == '<') return '>';
        // Square brackets are legal IPv6 authority data, not URI delimiters.
        return 0;
    }

    private static boolean boundary(String text, int at) {
        if (at == 0) return true;
        char c = text.charAt(at - 1);
        // ',', ';' and '|' can legally be URI data and are not safe boundaries
        // without whitespace. The usual ', URI' / '; URI' / '| URI' forms work.
        return Character.isWhitespace(c) || c == '\"' || c == '\'' || c == '`'
                || c == '(' || c == '[' || c == '{' || c == '<';
    }

    private static boolean commentAt(String text, int at) {
        int line = text.lastIndexOf('\n', at - 1) + 1;
        String prefix = text.substring(line, at).trim();
        return prefix.startsWith("#") || prefix.startsWith(";") || prefix.startsWith("//");
    }


    /** 这些链接里真正能解析成节点的条数（识别用，不做任何持久化）。 */
    public static int count(List<String> links) {
        if (links == null) return 0;
        int ok = 0;
        for (int i = 0; i < links.size(); i++) {
            if (parseOne(links.get(i)) != null) ok++;
        }
        return ok;
    }

    /** 解析全部节点；单条失败不影响其它（与单行 URI 列表行为一致）。 */
    public static List<Node> parse(String text) {
        List<Node> out = new ArrayList<Node>();
        List<String> links = split(unwrap(text));
        for (int i = 0; i < links.size(); i++) {
            Node n = parseOne(links.get(i));
            if (n != null) out.add(n);
        }
        return out;
    }

    private static Node parseOne(String link) {
        try {
            return V2rayUriParser.parseOne(link);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String schemeAt(String t, int i) {
        for (int k = 0; k < SCHEMES.length; k++) {
            String s = SCHEMES[k];
            if (i + s.length() <= t.length() && t.regionMatches(true, i, s, 0, s.length())) {
                return s;
            }
        }
        return null;
    }

    private static boolean startsWith(String text, String prefix) {
        return text.regionMatches(true, 0, prefix, 0, prefix.length());
    }
}
