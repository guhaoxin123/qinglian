import java.nio.file.*;import java.security.*;
public final class VerifyInputs {
 public static void main(String[] args)throws Exception{Path root=Paths.get(args[0]);String[][] files={
  {"app/src/main/jniLibs/arm64-v8a/libleaf.so","f9e7d81d78d8092b4b9beac0b6f0c61c1fe866460a92a3c93a53500d4d900cb0"},
  {"app/src/main/jniLibs/arm64-v8a/libprotocol.so","87eef2954e445189f9ccbd19dfc760774fa62d5b5693773981270b9398627645"},
  {"app/src/main/jniLibs/arm64-v8a/libjnidispatch.so","abc26e994517bcaa3309acdb0a27373864086c7569c89d3087b8626fada9ef06"},
  {"third_party/jna-classes.jar","3b5492e8705f68f42aafba29d5909326ca7e6e17fce1063cba72be70131a4710"},
  {"third_party/snakeyaml-2.5.jar","e6682acf1ace77508ef13649cbf4f8d09d2cf5457bdb61d25ffb6ac0233d78dd"}
 };for(String[] f:files){byte[] d=MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(root.resolve(f[0])));StringBuilder h=new StringBuilder();for(byte b:d)h.append(String.format("%02x",b&255));if(!h.toString().equals(f[1]))throw new SecurityException("Dependency checksum mismatch: "+f[0]);}System.out.println("Verified "+files.length+" fixed binary inputs");}
}
