import io.ql.little.core.*;import java.io.*;import java.nio.file.*;
/** Explicit public GitHub smoke probe only. No installed app, node, VPN, permission or installer. */
public final class UpdatePublicProbe {
 public static void main(String[] args)throws Exception{if(args.length!=2||!args[0].equals("--public-github-download"))throw new IllegalArgumentException("Explicit public GitHub download flag and output directory required");
  UpdatePolicy.Release r=new UpdateRequest().latest();File dir=UpdateCache.directory(Paths.get(args[1]).toRealPath().toFile());
  try(UpdateCache.Download slot=UpdateCache.reserve(dir,r)){if(!slot.reuseOrRepair(r)){new UpdateRequest().download(r,slot.partial,null);UpdateCache.verifyBytes(slot.partial,r);slot.publish();}else UpdateCache.verifyBytes(slot.file,r);slot.ready();System.out.println("PUBLIC UPDATE TRANSPORT PASS version="+r.version+" bytes="+r.size+" sha256="+r.digest+" file="+slot.file.getName()+"; metadata, HTTPS and bytes only; NO package verification/installation/VPN");}
 }
}
