import io.ghx.vpn.core.*;
import io.ghx.vpn.sub.Json;
import java.util.*;

/** Pure synthetic tests: no Android lifecycle, JNI, sockets or VPN. */
public class AuditOverrides {
    static int n;
    static void check(boolean v,String name){if(!v)throw new AssertionError(name);n++;}
    static void bad(String k,String v){try{ConfigOverrides.empty().with(k,v);throw new AssertionError("Accepted "+k);}catch(IllegalArgumentException expected){n++;}}
    static Map<?,?> object(Object v){return (Map<?,?>)v;}
    public static void main(String[] args){
        ConfigOverrides e=ConfigOverrides.empty();
        check(ConfigOverrides.FIELDS.length==34,"all screenshot fields");
        check(e.size()==0&&e.coreMap().isEmpty(),"unchanged has no user overrides");
        check(e.localProbeAllowed(),"default probe remains compatible");
        ConfigOverrides v=e.with("mixed-port","0").with("allow-lan","false").with("secret","");
        check(v.integer("mixed-port",9)==0&&!v.localProbeAllowed(),"disabled mixed port never direct fallback");
        check(v.has("allow-lan")&&!v.bool("allow-lan",true),"false is explicit");
        check(v.has("secret")&&v.text("secret","fallback").isEmpty(),"empty differs from unchanged");
        check(v.with("secret",null).text("secret","fallback").equals("fallback"),"restore unchanged removes key");
        Map<String,String> copy=v.stored();copy.put("mixed-port","9999");check(v.integer("mixed-port",1)==0,"immutable snapshot");
        for(String invalid:new String[]{"-1","65536","1023","abc","7890\nsecret: hi"})bad("mixed-port",invalid);
        bad("port","7890");bad("dns.listen","127.0.0.1:7890");bad("port","1053");
        check(e.with("port","65535").integer("port",0)==65535,"upper port boundary");
        for(String invalid:new String[]{"yes","1",""})bad("allow-lan",invalid);
        bad("secret","test\r\nHeader: x");bad("secret","中文");
        bad("external-controller","example.invalid:9090");bad("external-controller","[::1]:80");
        bad("external-controller","::1:9090");bad("bind-address","host.invalid");
        check(e.with("external-controller","[::1]:9090").statistics(new TrafficStats.Endpoint(50000,"abc"))==null,"IPv6-only controller not queried by IPv4 stats");
        bad("external-controller","0.0.0.0:9090");bad("external-controller-cors.allow-origins","*");
        bad("external-controller-cors.allow-private-network","true");
        ConfigOverrides remote=e.with("secret","unit-test-secret").with("external-controller","0.0.0.0:9090")
            .with("external-controller-cors.allow-origins","https://example.invalid:8443").with("external-controller-cors.allow-private-network","true");
        check(remote.exposesController(),"explicit secret protects remote/CORS");
        TrafficStats.Endpoint local=new TrafficStats.Endpoint(50000,"0123456789abcdef0123456789abcdef");
        Map<String,Object> session=remote.sessionMap(local);
        check(session.get("external-controller").equals("0.0.0.0:9090"),"controller user override wins");
        check(object(session.get("external-controller-cors")).get("allow-private-network").equals(true),"nested CORS merge");
        check(remote.statistics(local).address.equals("127.0.0.1:9090"),"stats always loopback even with wildcard server");
        check(remote.statistics(local).authorization().equals("Bearer unit-test-secret"),"custom ASCII secret matches");
        check(remote.with("external-controller","192.0.2.1:9090").statistics(local)==null,"no stats on remote IP");
        check(e.with("external-controller","").statistics(local)==null,"disabled controller disables connection count");
        check(e.with("secret","").statistics(local)==null,"no unauthenticated stats request");
        check(!e.with("authentication","a:b").localProbeAllowed(),"auth blocks probes");
        check(e.with("authentication","").localProbeAllowed(),"explicit auth clear enables probes");
        check(!e.with("bind-address","192.0.2.10").localProbeAllowed(),"non-loopback bind blocks probes");
        check(object(e.with("allow-lan","true").coreMap()).get("bind-address").equals("*"),"LAN implies matching bind");
        bad("authentication","user");bad("authentication","user:");
        bad("dns.nameserver","");bad("dns.default-nameserver","https://dns.example.invalid/dns-query");
        check(((List<?>)e.with("dns.nameserver","223.5.5.5\nhttps://dns.example.invalid/dns-query#h3=true").value("dns.nameserver")).size()==2,"DNS multiline");
        check(((List<?>)e.with("dns.default-nameserver","https://1.1.1.1/dns-query").value("dns.default-nameserver")).size()==1,"encrypted bootstrap IP");
        bad("dns.nameserver","http://user:pass@example.invalid");bad("dns.nameserver","https://example.invalid:0/dns-query");
        bad("dns.fallback-filter.ipcidr","240.0.0.0/33");bad("dns.fallback-filter.ipcidr","2001:db8::/129");
        check(e.with("dns.fallback-filter.geoip-code","cn").text("dns.fallback-filter.geoip-code","").equals("CN"),"region normalized");
        bad("dns.fallback-filter.geoip-code","CHN");bad("mode","invalid");
        ConfigOverrides builtin=e.with("dns.nameserver","1.1.1.1").with("dns.enable","false");
        check(object(builtin.coreMap().get("dns")).size()==1,"built-in DNS excludes ineffective subordinate overrides");
        check(builtin.has("dns.nameserver"),"built-in keeps editor values");
        check(e.with("dns.enhanced-mode","fake-ip").value("dns.enhanced-mode").equals("fake-ip"),"DNS enum");
        ConfigOverrides maps=e.with("hosts","a.test = 192.0.2.1\nb.test = [\"192.0.2.2\",\"2001:db8::2\"]")
            .with("dns.nameserver-policy","+.example.invalid = [\"1.1.1.1\",\"https://dns.example.invalid/dns-query\"]");
        check(object(maps.value("hosts")).size()==2,"Hosts map and arrays");
        check(object(object(maps.coreMap().get("dns")).get("nameserver-policy")).size()==1,"nested policy");
        bad("hosts","a = 1\na = 2");bad("hosts","{\"x\":true}");bad("dns.nameserver-policy","x = invalid space");
        Map<String,Object> json=new LinkedHashMap<String,Object>();json.put("quoted\"key",Arrays.asList("line\nnext","back\\slash","中文","\u2028",false,0));
        check(Json.parse(ConfigOverrides.json(json)).equals(Json.parse(ConfigOverrides.json(Json.parse(ConfigOverrides.json(json))))),"escaped JSON round-trip");
        Map<String,Object> reset=e.sessionMap(local);
        check(reset.get("external-controller").equals(local.address)&&!reset.containsKey("authentication")&&!reset.containsKey("dns"),"reset replaces not merges previous override");
        check(object(reset.get("external-controller-cors")).get("allow-origins").equals(Collections.emptyList()),"reset controller remains private");
        String base="hosts:\n  old.test: 192.0.2.9\nproxies: []\nrules: []\n";
        check(new ConfigBuilder().base(base).overrides(e.with("hosts","")).build().indexOf("old.test")<0,"explicit Hosts replace does not merge source");
        check(new ConfigBuilder().base(base).build().contains("old.test"),"unchanged Hosts retained");
        String global=new ConfigBuilder().base(base).overrides(e.with("mode","global")).build();
        check(global.contains("mode: rule")&&global.contains("MATCH,节点选择"),"global keeps app selection group");
        check(new ConfigBuilder().base(base).overrides(e.with("mode","direct")).build().contains("MATCH,DIRECT"),"direct override");
        try{new ConfigBuilder().base(base).overrides(e.with("external-controller-tls","127.0.0.1:9443")).build();throw new AssertionError("TLS without certificate");}catch(IllegalArgumentException expected){n++;}
        bad("secret"," padded");bad("secret","padded ");
        check(e.reservedPort(7890)&&e.reservedPort(1053)&&!e.reservedPort(50000),"random controller avoids default listeners");
        check(e.with("port","50000").reservedPort(50000),"random controller avoids user listeners");
        check(e.with("dns.enable","false").with("port","1053").integer("port",0)==1053,"built-in DNS ignores app listener port");
        for(String tls:new String[]{"tls: {}\n","tls:\n  certificate: cert.pem\n","tls:\n  certificate: ''\n  private-key: key.pem\n","tls:\n  certificate: |\n  private-key: key.pem\n"}){
            try{new ConfigBuilder().base(tls+base).overrides(e.with("external-controller-tls","127.0.0.1:9443")).build();throw new AssertionError("Incomplete TLS accepted");}catch(IllegalArgumentException expected){n++;}
        }
        for(String tls:new String[]{"tls:\n  certificate: cert.pem\n  private-key: key.pem\n","tls: {certificate: 'cert.pem', private-key: 'key.pem'}\n","tls:\n  certificate: |\n    SYNTHETIC CERT\n  private-key: |\n    SYNTHETIC KEY\n"})
            check(new ConfigBuilder().base(tls+base).overrides(e.with("external-controller-tls","127.0.0.1:9443")).build().contains(tls.trim()),"TLS credentials structurally present, no real cert used");
        for(ConfigOverrides.Field f:ConfigOverrides.FIELDS){check(!f.zh.isEmpty()&&!f.en.isEmpty()&&!f.hint.isEmpty()&&!f.hintEn.isEmpty(),"field labels "+f.key);}
        System.out.println("AuditOverrides: "+n+" pure synthetic checks passed");
    }
}
