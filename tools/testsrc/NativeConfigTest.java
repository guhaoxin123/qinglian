import io.ql.little.core.*;
import java.nio.file.*;
/** Only native parser/absent-runtime queries; never leaf_run or VpnService. */
public final class NativeConfigTest {
 public static void main(String[] args)throws Exception{
  LeafBridge.Api api=LeafBridge.load(args[0]);int count=0;
  try(java.util.stream.Stream<Path> paths=Files.list(Paths.get(args[1]))){for(Path p:(Iterable<Path>)paths::iterator){if(!p.toString().endsWith(".json"))continue;int code=api.leaf_test_config(p.toString());if(code!=0)throw new AssertionError("native parser code="+code+" for "+p.getFileName());count++;}}
  if(api.leaf_shutdown((short)32000)!=0)throw new AssertionError("unknown runtime should not stop");
  if(LeafBridge.ready(api,(short)32000))throw new AssertionError("unknown runtime should not be ready");
  System.out.println("PASS native load + "+count+" config parses + byte bool/uint16 ABI; NO VPN, NO runtime start");
 }
}
