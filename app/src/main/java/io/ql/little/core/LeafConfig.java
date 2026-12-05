package io.ql.little.core;
import io.ql.little.sub.*;
import java.util.*;
import static io.ql.little.core.Data.obj;
/** Explicit, fail-closed compatibility layer; no remote native config is executed. */
public final class LeafConfig {
 public static final String SUPPORT="SS（AEAD）、VMess（alterId=0）、VLESS（标准 / Vision / MLKEM）、Trojan、SOCKS5、TUIC、HY2；TCP / TLS / WebSocket，扩展 VLESS 支持 gRPC / H2。\n不支持 Reality / XHTTP、WireGuard / SSR、SS 插件 / SS2022。Clash 和 Surfboard 仅导入节点，不导入规则或代理组。";
 private LeafConfig(){}
 static String s(Node n,String k,String d){return ProtocolConfig.str(n,k,d);}
 static boolean yes(Node n,String k){return ProtocolConfig.flag(n,k,false);}
 public static String reason(Node n){try{outbounds(n);return "";}catch(RuntimeException e){return e.getMessage()==null?"节点参数格式错误":e.getMessage();}}
 private static void require(boolean ok,String msg){if(!ok)throw new IllegalArgumentException(msg);}
 public static List<Object> outbounds(Node n){return outbounds(n,false);}
 public static List<Object> outbounds(Node n,boolean allowInsecure){
  require(n!=null,"未选择节点");require(n.server!=null&&!n.server.trim().isEmpty()&&n.server.length()<254&&!n.server.matches(".*[\\s/@?#\\\\].*"),"节点地址无效");
  require(n.port>0&&n.port<65536,"节点端口无效");
   require(validHost(n.server),"节点地址格式无效");
  String type=n.type==null?"":n.type.toLowerCase(Locale.ROOT), net=s(n,"network","tcp");
  require(Arrays.asList("ss","vmess","vless","trojan","socks5").contains(type),"Little 不支持协议："+type);
  require(net.equals("tcp")||net.equals("ws"),"Little 不支持传输："+net);
  require(!n.opts.containsKey("flow")||(n.opts.get("flow") instanceof String&&s(n,"flow","").isEmpty()),"Little 不支持 VLESS flow / Vision");
   require(!n.opts.containsKey("encryption")||(type.equals("vless")&&"none".equals(n.opts.get("encryption"))),"VLESS 仅支持 encryption=none");
   if(type.equals("vless"))for(String k:Arrays.asList("cipher","alterId","password","username"))require(!n.opts.containsKey(k),"VLESS 不支持参数："+k);
  require(!n.opts.containsKey("reality-opts"),"Little 暂不支持 Reality");
  require(!n.opts.containsKey("little-unsupported"),s(n,"little-unsupported","不支持的节点参数"));
  require(s(n,"plugin","").isEmpty(),"Little 不支持 SS 插件");
  for(String k:Arrays.asList("smux","multiplex","grpc-opts","h2-opts","http-opts","xhttp-opts","tcp-opts","packet-encoding","dialer-proxy","fingerprint","certificate","private-key"))
   require(!n.opts.containsKey(k),"Little 不支持参数："+k);
  require(s(n,"client-fingerprint","").isEmpty(),"Little 不支持自定义 TLS 指纹");
  require(!yes(n,"skip-cert-verify")||allowInsecure,"此节点要求跳过证书校验，请先在设置中明确允许");
  for(String k:n.opts.keySet()) require(Arrays.asList("uuid","alterId","cipher","password","username","network","tls","servername","sni","alpn","udp","ws-opts","skip-cert-verify","client-fingerprint","little-unsupported","flow","encryption").contains(k),"Little 不支持参数："+k);
  for(String field:Arrays.asList("tls","udp","skip-cert-verify"))if(n.opts.containsKey(field))require(n.opts.get(field) instanceof Boolean,"布尔参数格式错误："+field);
  require(n.name!=null&&n.name.length()<=200,"节点名称过长");
   require(!n.opts.containsKey("udp")||yes(n,"udp"),"Little 不支持显式 udp=false，请使用可转发 UDP/DNS 的节点");
  for(String field:Arrays.asList("uuid","cipher","password","username","network","servername","sni","client-fingerprint","flow","encryption"))if(n.opts.containsKey(field)){String value=s(n,field,"");require(value.length()<=4096&&ProtocolConfig.clean(value),"文本参数格式错误："+field);}
   if(n.opts.containsKey("sni")&&n.opts.containsKey("servername"))require(s(n,"sni","").equals(s(n,"servername","")),"SNI 参数互相冲突");
   require(net.equals("ws")||!n.opts.containsKey("ws-opts"),"WebSocket 参数与传输不匹配");
   if(!type.equals("vmess"))require(!n.opts.containsKey("alterId"),"Little 不支持参数：alterId");
   if(!type.equals("vmess")&&!type.equals("vless"))require(!n.opts.containsKey("uuid")&&!n.opts.containsKey("flow")&&!n.opts.containsKey("encryption"),"节点参数与协议不匹配");
   if(!type.equals("socks5"))require(!n.opts.containsKey("username"),"节点参数与协议不匹配");
   if(!type.equals("vmess")&&!type.equals("ss"))require(!n.opts.containsKey("cipher"),"节点参数与协议不匹配");
   if(type.equals("vmess"))require(!n.opts.containsKey("password"),"节点参数与协议不匹配");
   Map<String,Object> base=obj("address",n.server,"port",n.port);
  String proto=type.equals("ss")?"shadowsocks":type.equals("socks5")?"socks":type;
  if(type.equals("ss")){
   String method=s(n,"cipher","");require(Arrays.asList("aes-128-gcm","aes-256-gcm","chacha20-ietf-poly1305").contains(method),"Little 不支持此 SS 加密方式");
   require(!s(n,"password","").isEmpty(),"节点缺少密码");base.put("method",method);base.put("password",s(n,"password",""));
   require(!yes(n,"tls")&&net.equals("tcp"),"Little 的 SS 不支持额外传输层");
  }else if(type.equals("trojan")){require(!s(n,"password","").isEmpty(),"节点缺少密码");base.put("password",s(n,"password",""));}
  else if(type.equals("vmess")||type.equals("vless")){
   String id=s(n,"uuid","");require(id.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"),"节点 UUID 无效");base.put("uuid",id);
   if(type.equals("vmess")){require((!n.opts.containsKey("alterId")||Data.integer(n.opts.get("alterId"),-1)==0),"Little 仅支持 VMess AEAD（alterId=0）");String cipher=s(n,"cipher","auto");require(Arrays.asList("auto","aes-128-gcm","chacha20-poly1305").contains(cipher),"Little 不支持此 VMess 加密方式");base.put("security",cipher.equals("auto")?"aes-128-gcm":cipher);}
  }else{require(s(n,"username","").getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=255&&s(n,"password","").getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=255,"SOCKS5 认证信息过长");require(s(n,"username","").isEmpty()==s(n,"password","").isEmpty(),"SOCKS5 用户名和密码需同时填写");base.put("username",s(n,"username",""));base.put("password",s(n,"password",""));require(net.equals("tcp")&&!yes(n,"tls"),"SOCKS5 仅支持原生 TCP/UDP；不支持 TLS/WS 链");}
  List<Object> out=new ArrayList<>();List<String> actors=new ArrayList<>();
  if(type.equals("trojan")&&n.opts.containsKey("tls"))require(yes(n,"tls"),"Trojan 不能关闭 TLS");boolean tls=type.equals("trojan")||yes(n,"tls");require(tls||(!n.opts.containsKey("alpn")&&!n.opts.containsKey("sni")&&!n.opts.containsKey("servername")),"TLS 参数要求启用 TLS");require(tls||!yes(n,"skip-cert-verify"),"跳过证书校验要求启用 TLS");
  if(tls){String sn=s(n,"servername",s(n,"sni",n.server));require(validHost(sn),"TLS SNI 无效");Map<String,Object> opt=obj("serverName",sn,"insecure",allowInsecure&&yes(n,"skip-cert-verify"));
   Object a=n.opts.get("alpn");if(n.opts.containsKey("alpn")){List<String> alpn=ProtocolConfig.strings(a,false);if(net.equals("ws"))require(alpn.equals(Arrays.asList("http/1.1")),"WebSocket ALPN 必须是 http/1.1");opt.put("alpn",alpn);}actors.add("tls");out.add(obj("tag","tls","protocol","tls","settings",opt));}
  if(net.equals("ws")){
   Object raw=n.opts.get("ws-opts");require(raw==null||raw instanceof Map,"WebSocket 参数格式错误");Map<?,?> ws=raw instanceof Map?(Map<?,?>)raw:Collections.emptyMap();
   for(Object k:ws.keySet())require(k.equals("path")||k.equals("headers"),"Little 不支持 WebSocket 参数："+k);
   String p=ProtocolConfig.path(ws.containsKey("path")?ws.get("path"):"/");require(p.length()<=2048&&!p.matches(".*[\\x00-\\x20\\x7f].*")&&!p.contains("#"),"WebSocket 路径无效");require(p.startsWith("/")&&!p.startsWith("//")&&!p.contains("\r")&&!p.contains("\n"),"WebSocket 路径无效");
   Map<String,Object> headers=new LinkedHashMap<>();Set<String> seenHeaders=new HashSet<>();Object h=ws.get("headers");if(h!=null){require(h instanceof Map&&((Map<?,?>)h).size()<=16,"WebSocket headers 无效");for(Map.Entry<?,?> e:((Map<?,?>)h).entrySet()){
    require(e.getKey() instanceof String&&e.getValue() instanceof String,"WebSocket header 格式错误");String key=(String)e.getKey(),value=(String)e.getValue();require(value.length()<=2048&&ProtocolConfig.clean(value)&&seenHeaders.add(key.toLowerCase(Locale.ROOT)),"WebSocket header 无效");require(!Arrays.asList("connection","upgrade","sec-websocket-key","sec-websocket-version","sec-websocket-protocol","sec-websocket-extensions","content-length","transfer-encoding","proxy-connection","keep-alive","trailer","te").contains(key.toLowerCase(Locale.ROOT)),"保留的 WebSocket header 不可覆盖");require(key.matches("[A-Za-z0-9!#$%&'*+.^_~-]+")&&!value.contains("\r")&&!value.contains("\n"),"WebSocket header 无效");
    if(key.equalsIgnoreCase("Host")){key="Host";require(validAuthority(value),"WebSocket Host 无效");}headers.put(key,value);
   }}else if(n.server.indexOf(':')>=0)headers.put("Host","["+n.server+"]");
   actors.add("ws");out.add(obj("tag","ws","protocol","ws","settings",obj("path",p,"headers",headers)));
  }
  if(actors.isEmpty()){out.add(0,obj("tag","proxy","protocol",proto,"settings",base));}
  else{actors.add("endpoint");out.add(obj("tag","endpoint","protocol",proto,"settings",base));out.add(0,obj("tag","proxy","protocol","chain","settings",obj("actors",actors)));}
  return out;
 }
 private static boolean validHost(String value){if(value==null||value.isEmpty()||value.length()>253||!value.matches("[A-Za-z0-9.:-]+"))return false;try{String authority=value.indexOf(':')>=0?"["+value+"]":value;java.net.URI u=new java.net.URI("ws://"+authority);return u.getHost()!=null&&u.getRawUserInfo()==null&&u.getPort()==-1;}catch(Exception e){return false;}}
 static boolean validAuthority(String value){if(value==null||value.isEmpty()||value.length()>300||!value.matches("[A-Za-z0-9.\\[\\]:-]+"))return false;try{java.net.URI u=new java.net.URI("ws://"+value);return u.getHost()!=null&&u.getRawUserInfo()==null&&(u.getPort()==-1||(u.getPort()>0&&u.getPort()<=65535))&&u.getRawPath().isEmpty();}catch(Exception e){return false;}}
 public static String build(Node n,int fd,String dns,boolean bypass){return build(n,fd,dns,bypass,false);}
 public static String build(Node n,int fd,String dns,boolean bypass,boolean allowInsecure){
  require(dns!=null&&dns.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}"),"DNS 必须是 IPv4 地址");for(String p:dns.split("\\."))require(Integer.parseInt(p)<=255,"DNS 地址无效");
  List<Object> outs=outbounds(n,allowInsecure);outs.add(obj("tag","direct","protocol","direct"));
  List<Object> ins=new ArrayList<>();if(fd>=0)ins.add(obj("tag","tun","protocol","tun","settings",obj("fd",fd,"auto",false,"mtu",1500,"tun2socks","smoltcp")));
  List<Object> rules=new ArrayList<>();if(bypass)rules.add(obj("target","direct","ip",Arrays.asList("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16","127.0.0.0/8","169.254.0.0/16")));
  return Data.json(obj("log",obj("level","none","output","console"),"dns",obj("servers",Arrays.asList(dns)),"inbounds",ins,"outbounds",outs,"router",obj("domainResolve",false,"rules",rules)));
 }
 public static String key(Node n){return Data.sha(Data.json(obj("type",n.type,"name",n.name,"server",n.server,"port",n.port,"opts",n.opts)));}
}
