import io.ghx.vpn.sub.*;
import java.util.*;
/** Synthetic regressions for the additional 2.3 URI / JSON audit. */
public final class AuditParserMore {
 static int checks,failures;
 static final String ID="12345678-1234-1234-1234-123456789abc";
 static void check(boolean ok,String name){checks++;if(!ok){failures++;System.out.println("FAIL "+name);}}
 static Node node(String uri){try{return V2rayUriParser.parseOne(uri);}catch(RuntimeException e){return null;}}
 static String vm(String port){return "vmess://"+B64.encodeUtf8("{\"add\":\"host.invalid\",\"id\":\""+ID+"\",\"port\":"+port+"}");}
 public static void main(String[] args){
  for(String bad:new String[]{"0","65536","4294967739","-1","443.5","\"443x\"","\"\"","null","true"})check(node(vm(bad))==null,"VMess rejects explicit invalid port "+bad);
  Node plain=node("vmess://"+ID+"@host.invalid:8443/?type=ws#plain");check(plain!=null&&plain.port==8443&&ID.equals(plain.opts.get("uuid")),"plain VMess authority retained");
  Node label=node(vm("8443")+"#A%2BB");check(label!=null&&"A+B".equals(label.name),"VMess fragment excluded from base64 and honored");
  for(String scheme:new String[]{"tuic","socks5","trojan","vless","hy2","vmess"}){
   String cred=scheme.equals("tuic")?ID+":pass":scheme.equals("socks5")?"user:pass":ID;
   Node n=node(scheme+"://"+cred+"@host.invalid:8443/?sni=mail@other.invalid");
   check(n!=null&&"host.invalid".equals(n.server)&&n.port==8443,scheme+" query @ cannot replace endpoint");
   n=node(scheme+"://"+cred+"@host.invalid:8443/path@other.invalid?sni=peer.invalid");
   check(n!=null&&"host.invalid".equals(n.server)&&n.port==8443,scheme+" path @ cannot replace endpoint");
  }
  Node socks=node("socks5://host.invalid:1081#noauth");check(socks!=null&&socks.port==1081&&!socks.opts.containsKey("username"),"unauthenticated SOCKS supported");
  Node encoded=node("socks5://user%3Aname:p%3Ass@host.invalid:1080");check(encoded!=null&&"user:name".equals(encoded.opts.get("username"))&&"p:ss".equals(encoded.opts.get("password")),"encoded credential delimiter is data");
  for(String json:new String[]{"{\"add\":\"host.invalid\",\"id\":\""+ID+"\",\"port\":443", "{\"add\":\"host.invalid\",\"id\":\""+ID+"\",\"port\":443}garbage"})check(node("vmess://"+B64.encodeUtf8(json))==null,"damaged VMess JSON rejected");
  for(String bad:new String[]{"{", "[1,]", "{\"a\" 1}", "{\"a\":truex}", "{\"a\":\"broken}", "{\"a\":\"\\q\"}", "01", "1e", "[1]x"}){
   boolean rejected=false;try{Json.parse(bad);}catch(IllegalArgumentException expected){rejected=true;}check(rejected,"strict JSON rejects "+bad);
  }
  String nested="0";for(int i=0;i<100;i++)nested="["+nested+"]";boolean limited=false;try{Json.parse(nested);}catch(IllegalArgumentException expected){limited=true;}check(limited,"bounded JSON nesting");
  check(Json.parseObject("{\"a\":[true,false,null,1.5,\"x\\u4e2d\"]}").get("a") instanceof List,"valid JSON remains supported");
  for(String port:new String[]{"1","65535","443.0","4.43e2","\"8443\""}){Node valid=node(vm(port));check(valid!=null&&valid.port>=1&&valid.port<=65535,"valid VMess numeric port "+port);}
   Node defaultVm=node("vmess://"+B64.encodeUtf8("{\"add\":\"host.invalid\",\"id\":\""+ID+"\"}"));check(defaultVm!=null&&defaultVm.port==443,"omitted VMess port defaults to 443");
   for(String scheme:new String[]{"socks5","socks","http","https"}){Node n=node(scheme+"://user:pass@host.invalid");int expected=scheme.equals("http")?80:scheme.equals("https")?443:1080;check(n!=null&&n.port==expected,"protocol default "+scheme);}
   Node tuic=node("tuic://"+ID+":p%3Ass%2Bword@host.invalid:8443");check(tuic!=null&&ID.equals(tuic.opts.get("uuid"))&&"p:ss+word".equals(tuic.opts.get("password")),"TUIC full UUID and decoded password retained");
   for(String cred:new String[]{"aes-128-gcm:password",B64.encodeUtf8("aes-128-gcm:p?x"),B64.encodeUtf8("aes-128-gcm:密码?")}){
    Node n=node("ss://"+cred+"@host.invalid:8389/path@other.invalid?plugin=obfs-local%3Bobfs%3Dhttp");check(n!=null&&"host.invalid".equals(n.server)&&n.port==8389,"SS path @ does not replace authority, including Base64 slash");
   }
   for(String bad:new String[]{"{\"a\":1,\"a\":2}","\"\\u１２３４\"","{\"x\":1,}","[truefalse]","+1","1.","--1"}){boolean rejected=false;try{Json.parse(bad);}catch(IllegalArgumentException expected){rejected=true;}check(rejected,"strict JSON additional edge "+bad);}
   System.out.println("AuditParserMore: "+checks+" checks, "+failures+" failures");if(failures!=0)throw new AssertionError("parser regressions "+failures);
 }
}
