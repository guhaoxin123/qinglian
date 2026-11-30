package io.ghx.vpn.core;
import io.ghx.vpn.sub.Json;
import java.net.InetAddress;
import java.net.URI;
import java.util.*;

/** Typed overrides: absent != false/zero/empty. No Android, JNI or YAML interpolation. */
public final class ConfigOverrides {
    public static final int BOOL=1, PORT=2, TEXT=3, LIST=4, MAP=5, CHOICE=6;
    public static final int MAX_TEXT=32768, MAX_ITEMS=256;
    public static final class Field {
        public final String key,zh,en,hint,hintEn; public final int type; public final String[] choices;
        Field(String k,String z,String e,int t,String h,String he,String... c){key=k;zh=z;en=e;type=t;hint=h;hintEn=he;choices=c;}
        public boolean dns(){return key.startsWith("dns.")||key.startsWith("clash-for-android.");}
        public boolean sensitive(){return key.equals("secret")||key.equals("authentication");}
    }
    private static Field f(String k,String z,String e,int t,String h,String he,String... c){return new Field(k,z,e,t,h,he,c);}
    public static final Field[] FIELDS={
        f("port","HTTP 端口","HTTP port",PORT,"0 = 关闭；1024–65535","0 = disabled; 1024–65535"),
        f("socks-port","Socks 端口","Socks port",PORT,"0 = 关闭；1024–65535","0 = disabled; 1024–65535"),
        f("redir-port","Redirect 端口","Redirect port",PORT,"透明转发需系统权限，本应用不设置转发规则","Transparent routing needs system privileges; this app does not configure forwarding"),
        f("tproxy-port","TProxy 端口","TProxy port",PORT,"无 root Android 不支持透明转发，启用可能导致载入失败","Unrooted Android cannot provide transparent routing; enabling may prevent loading"),
        f("mixed-port","混合端口","Mixed port",PORT,"HTTP / SOCKS 共用；0 = 关闭；默认 7890","Shared HTTP/SOCKS; 0 = disabled; default 7890"),
        f("authentication","认证","Authentication",LIST,"每行 用户名:密码；空列表清除。启用后暂停应用内出口检测 / 测速","One user:password per line; empty clears. Auth disables in-app egress checks / speed tests"),
        f("allow-lan","允许来自局域网的连接","Allow LAN connections",BOOL,"允许同网络设备连接代理；默认关闭","Allow LAN devices to use proxy; off by default"),
        f("ipv6","IPv6","IPv6",BOOL,"仅控制内核出站 IPv6；Android VPN 仍只接管 IPv4，并阻止 IPv6 绕过","Core outbound IPv6 only; Android VPN remains IPv4-only and blocks IPv6 bypass"),
        f("bind-address","监听地址","Bind address",TEXT,"* 或 IP；空值用内核默认。非回环绑定可能使应用内检测不可用","* or IP; empty uses core default. Non-loopback binding may disable in-app checks"),
        f("external-controller","External Controller","External Controller",TEXT,"IP:端口；空值关闭。默认随机本地端口和密钥；远程监听请先设 Secret","IP:port; empty disables. Default random loopback port and secret; set Secret before remote access"),
        f("external-controller-tls","External Controller TLS","External Controller TLS",TEXT,"IP:端口；原配置须含 tls.certificate 和 tls.private-key；同时需要 HTTP 控制接口","IP:port; source needs tls.certificate and tls.private-key plus an HTTP controller"),
        f("external-controller-cors.allow-origins","External Controller Allow Origins","External Controller Allow Origins",LIST,"每行一个 http(s) Origin；可用 *；空列表禁止跨域","One http(s) origin per line; * supported; empty denies CORS"),
        f("external-controller-cors.allow-private-network","External Controller Allow Private Network","External Controller Allow Private Network",BOOL,"浏览器跨域访问私网控制接口；不是代理局域网开关","Browser private-network controller access; not the proxy LAN switch"),
        f("secret","Secret","Secret",TEXT,"不修改时随机生成。远程 / 跨域访问至少 8 个 ASCII 字符；首尾不能有空格","Generated when unchanged. Remote/CORS requires 8+ ASCII characters; no leading/trailing spaces"),
        f("mode","模式","Mode",CHOICE,"不修改沿用仪表盘模式；覆写优先。全局仍使用当前节点","Unchanged follows dashboard; override takes precedence. Global keeps selected node","direct","global","rule"),
        f("log-level","日志级别","Log level",CHOICE,"内核日志详细程度","Core logging verbosity","silent","error","warning","info","debug"),
        f("hosts","Hosts","Hosts",MAP,"每行 域名 = IP / 域名；或 JSON 对象。空对象清除","One domain = IP / domain per line, or JSON object. Empty clears"),
        f("dns.enable","策略","Strategy",CHOICE,"不修改 / 强制启用 / 使用内置 DNS；内置模式接管其它 DNS 项","Unchanged / force enable / built-in DNS; built-in takes over other DNS settings","true","false"),
        f("dns.prefer-h3","H3 优先","Prefer H3",BOOL,"优先使用 HTTP/3 连接 DoH","Prefer HTTP/3 for DoH"),
        f("dns.listen","监听","Listen",TEXT,"IP:端口；空值关闭外部监听，不关闭 TUN DNS","IP:port; empty disables external listener, not TUN DNS"),
        f("clash-for-android.append-system-dns","追加系统 DNS","Append system DNS",BOOL,"追加非 VPN 网络的系统 DNS；内置模式由内核决定","Append system DNS from non-VPN networks; built-in mode decides this itself"),
        f("dns.ipv6","IPv6","IPv6",BOOL,"允许 AAAA 应答，不代表 Android VPN 支持 IPv6","Allow AAAA answers; does not add Android VPN IPv6 support"),
        f("dns.use-hosts","使用 Hosts","Use hosts",BOOL,"使用配置中的 Hosts","Use configured hosts"),
        f("dns.enhanced-mode","增强模式","Enhanced mode",CHOICE,"普通 / FakeIP / 映射","Normal / FakeIP / mapping","normal","fake-ip","redir-host"),
        f("dns.nameserver","Name Server","Name Server",LIST,"每行一个 DNS IP 或 URI，例如 https://dns.alidns.com/dns-query","One DNS IP or URI per line, e.g. https://dns.alidns.com/dns-query"),
        f("dns.fallback","Fallback Name Server","Fallback Name Server",LIST,"每行一个后备 DNS IP 或 URI；空列表清除","One fallback DNS IP or URI per line; empty clears"),
        f("dns.default-nameserver","Default Name Server","Default Name Server",LIST,"解析 DNS 域名；服务器必须为 IP（可用加密 DNS）","Bootstrap resolvers must use literal IPs; encrypted DNS supported"),
        f("dns.fake-ip-filter","FakeIP 过滤器","FakeIP filter",LIST,"每行一个域名、通配符或规则","One domain, wildcard or rule per line"),
        f("dns.fake-ip-filter-mode","FakeIP 过滤器模式","FakeIP filter mode",CHOICE,"黑名单 / 白名单 / 规则","Blacklist / whitelist / rule","blacklist","whitelist","rule"),
        f("dns.fallback-filter.geoip","GeoIP Fallback","GeoIP Fallback",BOOL,"需要 GeoIP 数据；缺失可能载入失败","Needs GeoIP data; missing data may prevent loading"),
        f("dns.fallback-filter.geoip-code","GeoIP Fallback 区域代码","GeoIP Fallback country code",TEXT,"两位国家 / 地区代码，如 CN","Two-letter region code, e.g. CN"),
        f("dns.fallback-filter.domain","域名 Fallback","Domain fallback",LIST,"每行一个域名或通配符","One domain or wildcard per line"),
        f("dns.fallback-filter.ipcidr","IPCIDR Fallback","IPCIDR fallback",LIST,"每行一个 IP/前缀，如 240.0.0.0/4","One IP/prefix per line, e.g. 240.0.0.0/4"),
        f("dns.nameserver-policy","Name Server 策略","Name Server policy",MAP,"每行 域名 = DNS；多个 DNS 可写 JSON 数组，或使用完整 JSON 对象","One domain = DNS per line; multiple servers as JSON array, or use a JSON object")
    };
    private final Map<String,String> values;
    public ConfigOverrides(Map<String,String> input){values=new LinkedHashMap<String,String>();for(Map.Entry<String,String> e:input.entrySet()){Field f=field(e.getKey());if(e.getValue()!=null){parse(f,e.getValue());values.put(f.key,e.getValue());}}validateTogether();}
    public static ConfigOverrides empty(){return new ConfigOverrides(Collections.<String,String>emptyMap());}
    public static Field field(String k){for(Field f:FIELDS)if(f.key.equals(k))return f;throw bad("未知覆写 / Unknown override");}
    public String raw(String k){return values.get(k);} public boolean has(String k){return values.containsKey(k);} public int size(){return values.size();}
    public Map<String,String> stored(){return new LinkedHashMap<String,String>(values);}
    public ConfigOverrides with(String k,String v){Map<String,String> n=stored();if(v==null)n.remove(k);else n.put(k,v);return new ConfigOverrides(n);}
    public Object value(String k){String v=values.get(k);return v==null?null:parse(field(k),v);}
    public int integer(String k,int d){Object v=value(k);return v==null?d:((Number)v).intValue();}
    public boolean bool(String k,boolean d){Object v=value(k);return v==null?d:Boolean.TRUE.equals(v);}
    public String text(String k,String d){Object v=value(k);return v==null?d:(String)v;}
    public String mode(String d){return text("mode",d);}
    public boolean localProbeAllowed(){Object a=value("authentication");String b=text("bind-address","*");return integer("mixed-port",7890)>0&&(a==null||((List<?>)a).isEmpty())&&(b.isEmpty()||b.equals("*")||b.equals("0.0.0.0")||b.equals("127.0.0.1"));}
    public boolean exposesController(){String a=text("external-controller",""),b=text("external-controller-tls","");Object o=value("external-controller-cors.allow-origins");return (!a.isEmpty()&&!loopback(a))||(!b.isEmpty()&&!loopback(b))||(o!=null&&!((List<?>)o).isEmpty())||bool("external-controller-cors.allow-private-network",false);}
    private void validateTogether(){
        if(exposesController()&&text("secret","").trim().length()<8)throw bad("先设至少 8 位 Secret，再开放远程 / 跨域接口 / Set an 8+ character Secret before remote/CORS access");
        if(!text("external-controller-tls","").isEmpty()&&has("external-controller")&&text("external-controller","").isEmpty())throw bad("TLS 还需要 HTTP 控制接口 / TLS also requires HTTP controller");
        Set<Integer> ports=new HashSet<Integer>();
        for(String k:new String[]{"port","socks-port","redir-port","tproxy-port","mixed-port"}){int p=integer(k,k.equals("mixed-port")?7890:0);if(p>0&&!ports.add(p))throw bad("代理端口不能重复 / Duplicate proxy port");}
        for(String k:new String[]{"dns.listen","external-controller","external-controller-tls"}){if(k.equals("dns.listen")&&has("dns.enable")&&!bool("dns.enable",true))continue;String a=text(k,k.equals("dns.listen")?"127.0.0.1:1053":"");if(!a.isEmpty()&&!ports.add(endpointPort(a)))throw bad("监听端口冲突 / Listener port conflict");}
    }
    /** Avoid deterministic collision between the random internal controller and pending listeners. */
    public boolean reservedPort(int p){
        for(String k:new String[]{"port","socks-port","redir-port","tproxy-port","mixed-port"})if(integer(k,k.equals("mixed-port")?7890:0)==p)return true;
        for(String k:new String[]{"dns.listen","external-controller","external-controller-tls"}){String a=text(k,k.equals("dns.listen")?"127.0.0.1:1053":"");if(!a.isEmpty()&&endpointPort(a)==p)return true;}
        return false;
    }
    /** Mode uses app selector rules, never an unrelated GLOBAL group. */
    public Map<String,Object> coreMap(){Map<String,Object> r=new LinkedHashMap<String,Object>();boolean builtin=has("dns.enable")&&!bool("dns.enable",true);for(Field f:FIELDS)if(has(f.key)&&!f.key.equals("mode")&&(!builtin||!f.dns()||f.key.equals("dns.enable")))putPath(r,f.key,value(f.key));if(has("allow-lan")&&!has("bind-address"))r.put("bind-address",bool("allow-lan",false)?"*":"127.0.0.1");return r;}
    @SuppressWarnings("unchecked") private static void putPath(Map<String,Object> r,String p,Object v){String[] s=p.split("\\.");for(int i=0;i<s.length-1;i++){Object c=r.get(s[i]);if(c==null){c=new LinkedHashMap<String,Object>();r.put(s[i],c);}r=(Map<String,Object>)c;}r.put(s[s.length-1],v);}
    @SuppressWarnings("unchecked") public Map<String,Object> sessionMap(TrafficStats.Endpoint internal){Map<String,Object> r=internal.overrides(Collections.<String,Object>emptyMap()),o=coreMap();Map<String,Object> c=(Map<String,Object>)o.remove("external-controller-cors");r.putAll(o);if(c!=null)((Map<String,Object>)r.get("external-controller-cors")).putAll(c);return r;}
    public TrafficStats.Endpoint statistics(TrafficStats.Endpoint internal){String a=text("external-controller",internal.address),s=text("secret",internal.authorization().substring(7));if(a.isEmpty()||s.isEmpty())return null;String h=endpointHost(a);if(!h.equals("127.0.0.1")&&!h.equals("0.0.0.0"))return null;return new TrafficStats.Endpoint(endpointPort(a),s);}
    public static Object parse(Field f,String raw){
        if(raw==null||raw.length()>MAX_TEXT)throw bad("输入过长 / Input too long");String s=raw.trim();
        if(f.type==PORT){if(!s.matches("[0-9]{1,5}"))throw bad("端口需为 0 或 1024–65535 / Port: 0 or 1024–65535");int p=Integer.parseInt(s);if(p!=0&&(p<1024||p>65535))throw bad("端口需为 0 或 1024–65535 / Port: 0 or 1024–65535");return Integer.valueOf(p);}
        if(f.type==BOOL||(f.type==CHOICE&&f.key.equals("dns.enable"))){if(!s.equals("true")&&!s.equals("false"))throw bad("无效布尔值 / Invalid boolean");return Boolean.valueOf(s);}
        if(f.type==CHOICE){for(String c:f.choices)if(c.equals(s))return s;throw bad("无效选项 / Invalid choice");}
        if(f.type==LIST){List<String> l=parseList(s);for(String v:l)validateListItem(f.key,v);if((f.key.equals("dns.nameserver")||f.key.equals("dns.default-nameserver"))&&l.isEmpty())throw bad("DNS 列表不可为空；用“不修改”恢复 / DNS list cannot be empty; use Unchanged");return l;}
        if(f.type==MAP)return parseMap(f.key,s);
        if(f.key.equals("secret")){if(!raw.equals(raw.trim())||!raw.matches("[\\x20-\\x7e]{0,256}"))throw bad("Secret 需为最多 256 个 ASCII 可见字符 / Secret: up to 256 printable ASCII characters");return raw;}
        single(s);
        if(f.key.equals("bind-address")){if(!s.isEmpty()&&!s.equals("*")&&!ip(unbracket(s)))throw bad("请输入 * 或 IP / Enter * or IP");}
        else if(f.key.equals("dns.listen")||f.key.startsWith("external-controller")){if(!s.isEmpty())endpointPort(s);}
        else if(f.key.endsWith("geoip-code")){if(!s.matches("[a-zA-Z]{2}"))throw bad("需为两位区域代码 / Use two-letter region code");s=s.toUpperCase(Locale.ROOT);}
        return s;
    }
    private static void single(String s){for(int i=0;i<s.length();i++)if(Character.isISOControl(s.charAt(i)))throw bad("不允许控制字符 / Control characters not allowed");}
    private static List<String> parseList(String s){List<String> l=new ArrayList<String>();if(s.startsWith("[")){Object o=Json.parse(s);if(!(o instanceof List))throw bad("需要列表 / Expected list");for(Object v:(List<?>)o){if(!(v instanceof String))throw bad("列表只允许字符串 / Strings only");l.add((String)v);}}else for(String line:s.split("\\r?\\n")){String v=line.trim();if(!v.isEmpty())l.add(v);}if(l.size()>MAX_ITEMS)throw bad("最多 256 项 / At most 256 items");for(String v:l){single(v);if(v.trim().isEmpty())throw bad("列表不能有空项 / Empty list item");}return l;}
    private static Map<String,Object> parseMap(String key,String s){
        Map<String,Object> m=new LinkedHashMap<String,Object>();
        if(s.startsWith("{")){Object o=Json.parse(s);if(!(o instanceof Map))throw bad("需要对象 / Expected object");for(Map.Entry<?,?> e:((Map<?,?>)o).entrySet())m.put((String)e.getKey(),e.getValue());}
        else for(String line:s.split("\\r?\\n")){if(line.trim().isEmpty())continue;int n=line.indexOf('=');if(n<1)throw bad("每行使用 键 = 值 / Use key = value per line");String k=line.substring(0,n).trim(),v=line.substring(n+1).trim();if(m.containsKey(k))throw bad("键不能重复 / Duplicate key");m.put(k,v.startsWith("[")?parseList(v):v);}
        if(m.size()>MAX_ITEMS)throw bad("最多 256 项 / At most 256 items");
        for(Map.Entry<String,Object> e:m.entrySet()){single(e.getKey());if(e.getKey().trim().isEmpty())throw bad("键不可为空 / Empty key");Object v=e.getValue();List<?> l=v instanceof List?(List<?>)v:Collections.singletonList(v);if(l.isEmpty()||l.size()>MAX_ITEMS)throw bad("无效映射列表 / Invalid mapping list");for(Object item:l){if(!(item instanceof String)||((String)item).trim().isEmpty())throw bad("映射值需为字符串 / String values required");String val=(String)item;single(val);if(key.equals("dns.nameserver-policy"))dnsServer(val,false);else if(val.matches(".*\\s+.*"))throw bad("Hosts 值不可含空格 / Hosts value cannot contain spaces");}}
        return m;
    }
    private static void validateListItem(String k,String v){
        if(k.equals("authentication")){int n=v.indexOf(':');if(n<1||n==v.length()-1)throw bad("格式为 用户名:密码 / Use user:password");}
        else if(k.endsWith("allow-origins")&&!v.equals("*")){try{URI u=new URI(v);if(!("http".equals(u.getScheme())||"https".equals(u.getScheme()))||u.getHost()==null||u.getRawUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null||!(u.getRawPath()==null||u.getRawPath().isEmpty())||u.getPort()==0||u.getPort()>65535)throw new Exception();}catch(Exception e){throw bad("Origin 只能含协议、主机和端口 / Origin: scheme, host and port only");}}
        else if(k.equals("dns.nameserver")||k.equals("dns.fallback")||k.equals("dns.default-nameserver"))dnsServer(v,k.equals("dns.default-nameserver"));
        else if(k.endsWith(".ipcidr")){int n=v.lastIndexOf('/');if(n<1||!ip(v.substring(0,n)))throw bad("无效 CIDR / Invalid CIDR");try{int p=Integer.parseInt(v.substring(n+1));if(p<0||p>(v.substring(0,n).contains(":")?128:32))throw new Exception();}catch(Exception e){throw bad("无效 CIDR 前缀 / Invalid CIDR prefix");}}
    }
    private static void dnsServer(String v,boolean bootstrap){
        if(v.matches(".*\\s+.*"))throw bad("DNS 地址不可含空格 / DNS address cannot contain spaces");String b=v.split("#",2)[0];
        if(b.equals("system")||b.equals("system://")||b.equals("dhcp://system")){if(bootstrap)throw bad("默认 DNS 必须使用 IP / Bootstrap DNS requires IP");return;}
        if(ip(b))return;
        try{URI u=new URI(b.contains("://")?b:"udp://"+b);String sc=u.getScheme(),h=u.getHost();if(h==null||u.getUserInfo()!=null||!(sc.equals("udp")||sc.equals("tcp")||sc.equals("tls")||sc.equals("https")||sc.equals("http")||sc.equals("quic")||sc.equals("h3")||sc.equals("dhcp"))||u.getPort()==0||u.getPort()>65535||(bootstrap&&!ip(unbracket(h))))throw new Exception();}catch(Exception e){throw bad("无效 DNS 地址；默认 DNS 需为 IP / Invalid DNS; bootstrap requires IP");}
    }
    private static String unbracket(String s){return s.startsWith("[")&&s.endsWith("]")?s.substring(1,s.length()-1):s;}
    private static boolean ip(String s){if(s.matches("[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+")){for(String p:s.split("\\."))try{if(p.length()>3||Integer.parseInt(p)>255)return false;}catch(Exception e){return false;}return true;}if(!s.contains(":")||!s.matches("[0-9a-fA-F:.]+"))return false;try{return InetAddress.getByName(s) instanceof java.net.Inet6Address;}catch(Exception e){return false;} /* numeric-only */}
    public static String endpointHost(String v){int n=v.lastIndexOf(':');return n<0?"":unbracket(v.substring(0,n));}
    public static int endpointPort(String v){int n=v.lastIndexOf(':');if(n<1)throw bad("格式为 IP:端口；IPv6 使用 [IP]:端口 / Use IP:port; [IPv6]:port");String h=v.substring(0,n),p=v.substring(n+1);if(!ip(unbracket(h))||(h.contains(":")&&!h.startsWith("["))||!p.matches("[0-9]{1,5}"))throw bad("无效监听地址 / Invalid listener address");int port=Integer.parseInt(p);if(port<1024||port>65535)throw bad("监听端口需在 1024–65535 / Listener port: 1024–65535");return port;}
    private static boolean loopback(String a){String h=endpointHost(a);return h.equals("127.0.0.1")||h.equals("::1");}
    private static IllegalArgumentException bad(String s){return new IllegalArgumentException(s);}
    public static String json(Object v){if(v==null)return "null";if(v instanceof Boolean||v instanceof Number)return v.toString();if(v instanceof Map){StringBuilder b=new StringBuilder("{");for(Map.Entry<?,?> e:((Map<?,?>)v).entrySet()){if(b.length()>1)b.append(',');b.append(json(e.getKey().toString())).append(':').append(json(e.getValue()));}return b.append('}').toString();}if(v instanceof List){StringBuilder b=new StringBuilder("[");for(Object x:(List<?>)v){if(b.length()>1)b.append(',');b.append(json(x));}return b.append(']').toString();}String s=v.toString();StringBuilder b=new StringBuilder("\"");for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='"'||c=='\\')b.append('\\').append(c);else if(c<32||c=='\u2028'||c=='\u2029')b.append(String.format(Locale.ROOT,"\\u%04x",(int)c));else b.append(c);}return b.append('"').toString();}
}
