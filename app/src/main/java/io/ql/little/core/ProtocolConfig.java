package io.ql.little.core;
import io.ql.little.sub.*;
import java.util.*;
import static io.ql.little.core.Data.obj;
/** Finite, typed mapping to the embedded protocol core. No remote core config. */
public final class ProtocolConfig {
 private ProtocolConfig(){}
 static void need(boolean v,String why){if(!v)throw new IllegalArgumentException(why);}
 static String str(Node n,String k,String def){if(!n.opts.containsKey(k))return def;Object v=n.opts.get(k);need(v instanceof String,"文本参数格式错误："+k);return (String)v;}
 static boolean flag(Node n,String k,boolean def){if(!n.opts.containsKey(k))return def;Object v=n.opts.get(k);need(v instanceof Boolean,"布尔参数格式错误："+k);return (Boolean)v;}
 static boolean one(String v,String... values){return Arrays.asList(values).contains(v);}
 static boolean host(String s){if(s==null||s.isEmpty()||s.length()>253||!s.matches("[A-Za-z0-9.:-]+"))return false;if(s.indexOf(':')<0)for(String label:s.split("\\.",-1))if(label.length()>63||!label.matches("[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?"))return false;try{java.net.URI u=new java.net.URI("tls://"+(s.indexOf(':')>=0?"["+s+"]":s));return u.getHost()!=null&&u.getPort()==-1;}catch(Exception e){return false;}}
 static boolean clean(String s){for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c<32||c==127||c=='�')return false;if(Character.isHighSurrogate(c)){if(i+1>=s.length()||!Character.isLowSurrogate(s.charAt(++i)))return false;}else if(Character.isLowSurrogate(c))return false;}return true;}
 static String path(Object p){need(p instanceof String,"传输路径格式错误");String s=(String)p;need(s.length()<=2048&&s.startsWith("/")&&!s.startsWith("//")&&!s.matches(".*[\\x00-\\x20\\x7f#].*"),"传输路径无效");try{java.net.URI u=new java.net.URI(s);need(u.getScheme()==null&&u.getRawAuthority()==null&&u.getFragment()==null&&u.getPath()!=null&&clean(u.getPath())&&!u.getPath().startsWith("//")&&s.indexOf('\\')<0,"传输路径无效");}catch(java.net.URISyntaxException e){throw new IllegalArgumentException("传输路径无效");}return s;}
 static Map<?,?> map(Object v){need(v instanceof Map,"传输参数格式错误");return (Map<?,?>)v;}
 static void keys(Map<?,?> m,String... allowed){for(Object k:m.keySet())need(k instanceof String&&one((String)k,allowed),"Little 不支持参数："+k);}
 static List<String> strings(Object o,boolean hosts){need(o instanceof List,"列表参数格式错误");List<?> a=(List<?>)o;need(a.size()<=8,"列表参数数量无效");List<String> b=new ArrayList<>();Set<String> seen=new HashSet<>();for(Object x:a){need(x instanceof String,"列表参数格式错误");String v=(String)x;need(!v.isEmpty()&&v.length()<=255&&clean(v)&&seen.add(v)&&(!hosts||host(v))&&v.matches("[\\x21-\\x7e]+"),"列表参数值无效");b.add(v);}return b;}
 public static boolean uses(Node n){if(n==null)return false;if(one(n.type,"tuic","hysteria2","hy2"))return true;if(!"vless".equals(n.type))return false;return (n.opts.containsKey("encryption")&&!"none".equals(n.opts.get("encryption")))||!Data.text(n.opts,"flow","").isEmpty()||!Data.text(n.opts,"client-fingerprint","").isEmpty()||one(Data.text(n.opts,"network","tcp"),"grpc","h2")||n.opts.containsKey("packet-encoding")||n.opts.containsKey("xudp");}
 public static Map<String,Object> build(Node n){return build(n,false);}
 public static Map<String,Object> build(Node n,boolean allowInsecure){
  need(n!=null,"未选择节点");need(host(n.server)&&n.port>0&&n.port<=65535,"节点地址或端口无效");need(n.name!=null&&n.name.length()<=200,"节点名称过长");
  need(!n.opts.containsKey("little-unsupported"),Data.text(n.opts,"little-unsupported","不支持的节点参数"));
  boolean skip=flag(n,"skip-cert-verify",false),disable=flag(n,"disable-sni",false);need((!skip&&!disable)||allowInsecure,"此节点要求跳过证书校验，请先在设置中明确允许");need(!disable||n.type.equals("tuic"),"disable-sni 仅支持 TUIC");need(flag(n,"udp",true),"Little 不支持显式 udp=false，请使用可转发 UDP/DNS 的节点");
  String type=n.type.equals("hy2")?"hysteria2":n.type;need(one(type,"vless","tuic","hysteria2"),"Little 不支持协议："+type);
  String sni=str(n,"sni",n.server),sn=str(n,"servername",sni);if(n.opts.containsKey("sni")&&n.opts.containsKey("servername"))need(sni.equals(sn),"SNI 参数互相冲突");need(host(sn)||(type.equals("tuic")&&disable&&sn.isEmpty()),"TLS SNI 无效");
  Map<String,Object> c=obj("Type",type,"Server",n.server,"Port",n.port,"SNI",sn,"AllowInsecure",allowInsecure,"SkipCertVerify",skip,"DisableSNI",disable);
  if(n.opts.containsKey("alpn"))c.put("ALPN",strings(n.opts.get("alpn"),false));
  if(type.equals("vless")){
   keys(n.opts,"uuid","encryption","flow","network","tls","servername","sni","alpn","udp","ws-opts","grpc-opts","h2-opts","client-fingerprint","skip-cert-verify","little-unsupported","packet-encoding","xudp");
   String uuid=str(n,"uuid",""),encryption=str(n,"encryption","none"),flow=str(n,"flow",""),network=str(n,"network","tcp"),fp=str(n,"client-fingerprint","");
   need(uuid.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"),"节点 UUID 无效");need(one(network,"tcp","ws","grpc","h2"),"Little 不支持传输："+network);boolean tls=flag(n,"tls",false);
   need(one(flow,"","xtls-rprx-vision")&&(flow.isEmpty()||(tls&&network.equals("tcp"))),"VLESS flow 或传输组合不支持");
   need(one(fp,"","none","chrome","firefox","safari","ios","android","edge","360","qq","random","randomized","chrome120","firefox120","safari16"),"TLS 指纹不支持");
   if(!tls){need(!skip,"跳过证书校验要求启用 TLS");need(!n.opts.containsKey("sni")&&!n.opts.containsKey("servername")&&!n.opts.containsKey("alpn")&&fp.isEmpty(),"TLS 参数要求启用 TLS");c.remove("SNI");}
   need(encryption.equals("none")||validEncryption(encryption),"VLESS 加密扩展格式不支持");
   if(n.opts.containsKey("packet-encoding"))need(str(n,"packet-encoding","").equals("xudp"),"扩展 VLESS 仅支持 XUDP");if(n.opts.containsKey("xudp"))need(flag(n,"xudp",true),"扩展 VLESS 不支持关闭 XUDP");
   c.putAll(obj("UUID",uuid,"Encryption",encryption,"Flow",flow,"Network",network,"TLS",tls,"ClientFingerprint",fp));
   if(n.opts.containsKey("ws-opts")){need(network.equals("ws"),"WebSocket 参数与传输不匹配");Map<?,?> w=map(n.opts.get("ws-opts"));keys(w,"path","headers");c.put("WSPath",path(w.containsKey("path")?w.get("path"):"/"));if(w.containsKey("headers")){Map<?,?> h=map(w.get("headers"));need(h.size()<=16,"WebSocket headers 过多");Map<String,String> out=new LinkedHashMap<>();Set<String> seen=new HashSet<>();for(Map.Entry<?,?> e:h.entrySet()){need(e.getKey() instanceof String&&e.getValue() instanceof String,"WebSocket header 格式错误");String k=(String)e.getKey(),v=(String)e.getValue();need(k.matches("[A-Za-z0-9!#$%&'*+.^_~-]+")&&v.length()<=2048&&clean(v)&&seen.add(k.toLowerCase(Locale.ROOT)),"WebSocket header 无效");need(!one(k.toLowerCase(Locale.ROOT),"connection","upgrade","sec-websocket-key","sec-websocket-version","sec-websocket-protocol","sec-websocket-extensions","content-length","transfer-encoding","proxy-connection","keep-alive","trailer","te"),"保留的 WebSocket header 不可覆盖");if(k.equalsIgnoreCase("Host")){need(LeafConfig.validAuthority(v),"WebSocket Host 无效");k="Host";}out.put(k,v);}c.put("WSHeaders",out);}}
   if(network.equals("ws")&&!c.containsKey("WSPath"))c.put("WSPath","/");
   if(network.equals("ws")){try{String query=new java.net.URI((String)c.get("WSPath")).getRawQuery();if(query!=null)for(String pair:query.split("&")){String k=java.net.URLDecoder.decode(pair.split("=",2)[0],"UTF-8");need(!k.equals("ed"),"Little 不支持 WebSocket early-data");}}catch(java.io.UnsupportedEncodingException|java.net.URISyntaxException e){throw new IllegalArgumentException("传输路径无效");}}
   if(n.opts.containsKey("grpc-opts")){need(network.equals("grpc"),"gRPC 参数与传输不匹配");Map<?,?> g=map(n.opts.get("grpc-opts"));keys(g,"grpc-service-name");Object v=g.get("grpc-service-name");need(v instanceof String&&((String)v).length()<=1024&&((String)v).matches("[A-Za-z0-9._~/-]*"),"gRPC 服务名无效");c.put("GRPCServiceName",v);}
   if(n.opts.containsKey("h2-opts")){need(network.equals("h2"),"H2 参数与传输不匹配");Map<?,?> h=map(n.opts.get("h2-opts"));keys(h,"path","host");if(h.containsKey("path")){String hp=path(h.get("path"));need(hp.indexOf('?')<0,"H2 路径不支持查询参数");c.put("H2Path",hp);}if(h.containsKey("host"))c.put("H2Host",strings(h.get("host"),true));}
   if(network.equals("h2")&&!c.containsKey("H2Host"))c.put("H2Host",Arrays.asList(sn));
  }else{
   need(flag(n,"tls",true),"QUIC 协议不能关闭 TLS");c.put("TLS",true);String password=str(n,"password","");need(!password.isEmpty()&&password.length()<=4096&&clean(password),"节点密码无效");c.put("Password",password);
   if(type.equals("tuic")){
    keys(n.opts,"uuid","password","sni","servername","alpn","udp","tls","skip-cert-verify","disable-sni","reduce-rtt","udp-relay-mode","congestion-controller","little-unsupported");
    String uuid=str(n,"uuid",""),relay=str(n,"udp-relay-mode","native"),cc=str(n,"congestion-controller","bbr");need(uuid.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"),"节点 UUID 无效");need(one(relay,"native","quic")&&one(cc,"bbr","cubic","new_reno"),"TUIC 参数不支持");c.putAll(obj("UUID",uuid,"UDPRelayMode",relay,"CongestionController",cc,"ReduceRTT",flag(n,"reduce-rtt",false)));
   }else{
    keys(n.opts,"password","sni","servername","alpn","udp","tls","skip-cert-verify","obfs","obfs-password","little-unsupported");String obfs=str(n,"obfs",""),pass=str(n,"obfs-password","");need(one(obfs,"","salamander")&&obfs.isEmpty()==pass.isEmpty()&&pass.length()<=4096&&clean(pass),"HY2 混淆参数不支持");c.putAll(obj("Obfs",obfs,"ObfsPassword",pass));
   }
  }
  if(c.containsKey("ALPN")){List<?> alpn=(List<?>)c.get("ALPN");if(alpn.isEmpty())c.remove("ALPN");else if(type.equals("hysteria2"))need(alpn.equals(Arrays.asList("h3")),"HY2 ALPN 必须是 h3");else if(type.equals("vless")){String network=str(n,"network","tcp");if(network.equals("ws"))need(alpn.equals(Arrays.asList("http/1.1")),"WebSocket ALPN 必须是 http/1.1");if(one(network,"grpc","h2"))need(alpn.equals(Arrays.asList("h2")),"gRPC / H2 ALPN 必须是 h2");}}
  need(Data.json(c).getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=32768,"节点配置过大");return c;
 }
 static boolean validEncryption(String s){String[] p=s.split("\\.",-1);if(p.length!=4||!p[0].equals("mlkem768x25519plus")||!one(p[1],"native","xorpub","random")||!one(p[2],"0rtt","1rtt")||!p[3].matches("[A-Za-z0-9_-]+"))return false;try{byte[] k=B64.decode(p[3]);return (k.length==32||k.length==1184)&&B64.encode(k).replace("=","").replace('+','-').replace('/','_').equals(p[3]);}catch(Exception e){return false;}}
}
