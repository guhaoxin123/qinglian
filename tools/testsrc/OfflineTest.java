import io.ql.little.core.*;
import io.ql.little.sub.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public final class OfflineTest {
 static int checks;static final String UUID="12345678-1234-1234-1234-123456789abc";
 static void check(boolean b,String msg){checks++;if(!b)throw new AssertionError(msg);}
 static Node node(String uri){return Importer.parse(uri).nodes.get(0);}
 static void good(String uri){Node n=node(uri);check(LeafConfig.reason(n).isEmpty(),"should support "+n.type+": "+LeafConfig.reason(n));check(Json.parseObject(LeafConfig.build(n,5,"1.1.1.1",true)).containsKey("outbounds"),"config JSON");}
 static void bad(String uri){Node n=node(uri);check(!LeafConfig.reason(n).isEmpty(),"must reject incompatible URI");}
 static void invalid(String raw){try{Importer.parse(raw);throw new AssertionError("should reject invalid subscription");}catch(IllegalArgumentException expected){checks++;}}
 public static void main(String[] args)throws Exception{
  String ss="ss://YWVzLTEyOC1nY206dGVzdA@example.org:443#SS";
  good(ss);good("trojan://test@example.org:443?sni=example.org#T");good("socks5://u:p@example.org:1080#S");
  String vm=Data.json(Data.obj("v","2","ps","V","add","example.org","port",443,"id",UUID,"aid",0,"net","ws","path","/ws","tls","tls","scy","auto"));
  String vmUri="vmess://"+Base64.getEncoder().encodeToString(vm.getBytes(StandardCharsets.UTF_8));good(vmUri);
  check(Importer.parse(Base64.getEncoder().encodeToString((ss+"\n"+vmUri).getBytes(StandardCharsets.UTF_8))).nodes.size()==2,"base64 import");
  check(Importer.parse("ql://\n"+ss+"\n"+vmUri).nodes.size()==2,"ql import");
  String yaml="proxies:\n - {name: SS, type: ss, server: example.org, port: 443, cipher: aes-128-gcm, password: test}\n - {name: HY, type: hysteria2, server: example.org, port: 443, password: test}\n";
  Importer.Result r=Importer.parse(yaml);check(r.nodes.size()==2&&r.supported()==1,"mixed compatibility");
  bad("vless://"+UUID+"@example.org:443?security=reality&pbk=test");bad("vless://"+UUID+"@example.org:443?security=tls&flow=xtls-rprx-vision");bad("vless://"+UUID+"@example.org:443?security=tls");bad("trojan://test@example.org:443?type=grpc");bad("trojan://test@example.org:443?allowInsecure=1");bad("ss://YWVzLTEyOC1nY206dGVzdA@example.org:443?plugin=unknown");
  bad("trojan://test@example.org:443?fp=chrome");bad("trojan://test@example.org:443?type=xhttp");
  invalid("proxies: !!java.lang.ProcessBuilder [evil]");invalid("proxies: []\nproxies: []\n");invalid("not a subscription");
  Node n=r.nodes.get(0);String key=LeafConfig.key(n);n.opts.put("password","changed");check(!key.equals(LeafConfig.key(n)),"credentials part of identity");n.opts.put("new-unknown-option",true);check(!LeafConfig.reason(n).isEmpty(),"unknown fields fail closed");
  Node v=node(vmUri);Map<String,Object> config=Json.parseObject(LeafConfig.build(v,5,"1.1.1.1",true));List<?> out=(List<?>)config.get("outbounds");check(((Map<?,?>)out.get(0)).get("protocol").equals("chain"),"default chain first");
  check(Data.json(config).contains("\"actors\":[\"tls\",\"ws\",\"endpoint\"]"),"TLS WS protocol order");
  good("vmess://"+UUID+"@example.org:443?tls=tls&type=ws&path=%2Fws");
  bad("vmess://"+Base64.getEncoder().encodeToString(vm.replace("\"aid\":0","\"aid\":\"bogus\"").getBytes(StandardCharsets.UTF_8)));
  bad("vmess://"+Base64.getEncoder().encodeToString(vm.replace("\"tls\":\"tls\"","\"tls\":\"reality\"").getBytes(StandardCharsets.UTF_8)));
  bad("vmess://"+UUID+"@example.org:443?security=none&packetEncoding=xudp");
  bad("socks5://u:p@example.org:1080?tls=true");bad("ss://YWVzLTEyOC1nY206dGVzdA@example.org:443?unknown=1");
  bad("trojan://test@example.org:443?type=ws&host=%5Bbad");bad("trojan://test@example.org:443?type=ws&path=%2F%2Fevil");
  Node malformed=node(vmUri);malformed.opts.put("tls","yes");check(!LeafConfig.reason(malformed).isEmpty(),"boolean type validation");
  malformed=node(vmUri);malformed.opts.put("alterId",0.5);check(!LeafConfig.reason(malformed).isEmpty(),"no integer truncation");
  malformed=node(vmUri);malformed.opts.put("ws-opts","not-a-map");check(!LeafConfig.reason(malformed).isEmpty(),"no websocket options loss");
  invalid("proxies: &x [*x]");invalid("proxies: []\nother: !!java.lang.ProcessBuilder [evil]");
  StringBuilder deeply=new StringBuilder();for(int i=0;i<80;i++)deeply.append('[');deeply.append('0');for(int i=0;i<80;i++)deeply.append(']');try{Json.parse(deeply.toString());throw new AssertionError("depth");}catch(IllegalArgumentException ok){checks++;}
  good("trojan://test@[2001:db8::1]:443?sni=example.org&type=ws&path=%2Fws");
  if(args.length>0){Path dir=Paths.get(args[0]);Files.createDirectories(dir);int i=0;for(String uri:Arrays.asList(ss,vmUri,"trojan://test@example.org:443","socks5://u:p@example.org:1080"))Files.write(dir.resolve("config-"+(i++)+".json"),LeafConfig.build(node(uri),-1,"1.1.1.1",true).getBytes(StandardCharsets.UTF_8));}
  Node udp=node(ss);udp.opts.put("udp",false);check(!LeafConfig.reason(udp).isEmpty(),"explicit UDP disabled rejected");
  Node stls=node("socks5://u:p@example.org:1080");stls.opts.put("tls",true);check(!LeafConfig.reason(stls).isEmpty(),"SOCKS TLS cannot silently bypass encryption on UDP");
  if(args.length>0)Files.write(Paths.get(args[0]).resolve("config-tun-syntax.json"),LeafConfig.build(node(ss),12345,"1.1.1.1",false).getBytes(StandardCharsets.UTF_8));
  System.out.println("PASS "+checks+" offline assertions; no network/VPN used");
 }
}
