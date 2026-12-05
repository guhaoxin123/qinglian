package io.ql.little.core;
import io.ql.little.sub.*;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import java.util.*;
/** Bounded safe YAML plus the original pure-Java URI parsers. */
public final class Importer {
 public static final int MAX_BYTES=2*1024*1024, MAX_NODES=5000;
 public static final class Result {
  public final List<Node> nodes=new ArrayList<>();public int invalid;public String format;
  public int supported(){return supported(false);}
   public int supported(boolean allowInsecure){int n=0;for(Node x:nodes)if(TunnelConfig.reason(x,allowInsecure).isEmpty())n++;return n;}
  public String summary(){return summary(false);}
   public String summary(boolean allowInsecure){return format+" · "+nodes.size()+" 个节点 · "+supported(allowInsecure)+" 个兼容"+(invalid>0?" · "+invalid+" 项无效/无法解析":"");}
 }
 private Importer(){}
 public static Result parse(String raw){
  if(raw==null||raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>MAX_BYTES)throw new IllegalArgumentException("订阅超过 2 MiB 上限");
  String text=SubParser.unwrapBase64(raw);if(text.startsWith("age-encryption.org/")||text.startsWith("-----BEGIN AGE"))throw new IllegalArgumentException("Little 不支持 Age 加密订阅");
  Result result=new Result();int fmt=SubParser.detect(text);
  if(fmt==SubParser.FMT_CLASH||text.startsWith("{")||text.startsWith("proxies:")){
   result.format="Clash 节点";LoaderOptions opt=new LoaderOptions();opt.setAllowDuplicateKeys(false);opt.setMaxAliasesForCollections(20);opt.setNestingDepthLimit(30);opt.setCodePointLimit(MAX_BYTES);
   Object doc;try{doc=new Yaml(new SafeConstructor(opt)).load(text);}catch(Exception e){throw new IllegalArgumentException("Clash YAML 无效或超出安全限制");}
   if(!(doc instanceof Map)||!(((Map<?,?>)doc).get("proxies") instanceof List))throw new IllegalArgumentException("未找到 proxies 节点列表；Little 不支持 proxy-providers");
   List<?> list=(List<?>)((Map<?,?>)doc).get("proxies");if(list.size()>MAX_NODES)throw new IllegalArgumentException("最多导入 5000 个节点");
   for(Object v:list){try{
    if(!(v instanceof Map))throw new IllegalArgumentException();Map<?,?> m=(Map<?,?>)v;int[] budget={2000};
    String name=Data.text(m,"name","未命名"),type=Data.text(m,"type","unknown");Node n=new Node(type,name,Data.text(m,"server",""),Data.integer(m.get("port"),0));
    for(Map.Entry<?,?> e:m.entrySet()){String k=String.valueOf(e.getKey());if(Arrays.asList("name","type","server","port").contains(k))continue;n.opts.put(k,safeValue(e.getValue(),0,budget));}result.nodes.add(n);
   }catch(Exception e){result.invalid++;}}
  }else if(fmt==SubParser.FMT_SURFBOARD){result.format="Surfboard";SurfboardParser.Result r=SurfboardParser.parseResult(text);result.nodes.addAll(r.nodes);result.invalid=r.invalid;}
  else{String source=QlParser.hasWrapper(text)?QlParser.unwrap(text):text;List<String> links=QlParser.split(source);if(links.size()>MAX_NODES)throw new IllegalArgumentException("最多导入 5000 个节点");result.format=QlParser.hasWrapper(text)?"ql 混合":"URI / Base64";
   for(String link:links){try{Node n=V2rayUriParser.parseOne(link);if(n==null)result.invalid++;else result.nodes.add(n);}catch(RuntimeException e){result.invalid++;}}
  }
  if(result.nodes.isEmpty())throw new IllegalArgumentException("未找到可解析节点；支持 Clash、Surfboard、URI、Base64、ql");
  if(result.nodes.size()>MAX_NODES)throw new IllegalArgumentException("最多导入 5000 个节点");
  return result;
 }
 private static Object safeValue(Object v,int depth,int[] budget){
  if(depth>12||--budget[0]<0)throw new IllegalArgumentException();if(v==null||v instanceof String||v instanceof Boolean||v instanceof Number)return v;
  if(v instanceof Map){Map<String,Object> m=new LinkedHashMap<>();for(Map.Entry<?,?> e:((Map<?,?>)v).entrySet()){if(!(e.getKey() instanceof String))throw new IllegalArgumentException();m.put((String)e.getKey(),safeValue(e.getValue(),depth+1,budget));}return m;}
  if(v instanceof List){List<Object> l=new ArrayList<>();for(Object x:(List<?>)v)l.add(safeValue(x,depth+1,budget));return l;}throw new IllegalArgumentException();
 }
}
