package io.ql.little.core;
import io.ql.little.sub.*;
import java.util.*;
/** Builds app-owned envelopes. The private extension is removed before Leaf sees it. */
public final class TunnelConfig {
 private TunnelConfig(){}
 public static String reason(Node n){return reason(n,false);}
 public static String reason(Node n,boolean allowInsecure){try{if(ProtocolConfig.uses(n))ProtocolConfig.build(n,allowInsecure);else LeafConfig.outbounds(n,allowInsecure);return "";}catch(RuntimeException e){return e.getMessage()==null?"节点参数格式错误":e.getMessage();}}
 public static Node local(int port,String password){Node n=new Node("ss","local authenticated bridge","127.0.0.1",port);n.put("cipher","chacha20-ietf-poly1305");n.put("password",password);return n;}
 public static String build(Node n,int fd,String dns,boolean bypass){return build(n,fd,dns,bypass,false);}
 public static String build(Node n,int fd,String dns,boolean bypass,boolean allowInsecure){Map<String,Object> c;if(!ProtocolConfig.uses(n))c=Json.parseObject(LeafConfig.build(n,fd,dns,bypass,allowInsecure));else{Map<String,Object> p=ProtocolConfig.build(n,allowInsecure);c=Json.parseObject(LeafConfig.build(local(1,"unstarted"),fd,dns,bypass));c.put("littleProtocol",p);}c.put("littleAllowInsecure",allowInsecure);return Data.json(c);}
 public static String build(Node n,int fd,String dns,boolean bypass,boolean insecure,Collection<String> excluded){Map<String,Object> c=Json.parseObject(build(n,fd,dns,bypass,insecure));c.put("littleExcluded",AppExclusions.fingerprint(excluded));return Data.json(c);}
 public static Map<String,Object> diagnosticInbound(int port,String secret){ProtocolConfig.need(port>0&&port<=65535&&secret!=null&&secret.matches("[0-9a-f]{64}"),"检测通道未就绪");return Data.obj("tag","diagnostic","protocol","socks","address","127.0.0.1","port",port,"settings",Data.obj("username","little","password",secret));}
 public static void routeDiagnostics(Map<String,Object> config){Map<String,Object> router=(Map<String,Object>)config.get("router");List<Object> rules=new ArrayList<>((List<?>)router.get("rules"));rules.add(0,Data.obj("target","proxy","inboundTag",Arrays.asList("diagnostic")));router.put("rules",rules);}
 public static boolean requestsInsecure(Node n){return n!=null&&(Boolean.TRUE.equals(n.opts.get("skip-cert-verify"))||Boolean.TRUE.equals(n.opts.get("disable-sni")));}
 public static void replaceBridge(Map<String,Object> config,int port,String password){ProtocolConfig.need(port>0&&port<=65535&&password.matches("[0-9a-f]{64}"),"协议桥接未就绪");List<Object> out=LeafConfig.outbounds(local(port,password));out.add(Data.obj("tag","direct","protocol","direct"));config.put("outbounds",out);config.remove("littleProtocol");}
}
