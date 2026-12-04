package io.ql.little.core;
import com.sun.jna.*;
import com.sun.jna.ptr.IntByReference;
/** Exact Leaf 0.14.2 C ABI. Rust bool is one byte, runtime id is uint16_t. */
public final class LeafBridge {
 public interface Api extends Library {
  int leaf_run_with_config_string(short id,String config);
  byte leaf_shutdown(short id);
  int leaf_test_config(String path);
  int leaf_get_last_active(short id,String tag,IntByReference timestamp);
 }
 private LeafBridge(){}
 public static Api load(String nativeDirectory){
  System.setProperty("jna.boot.library.path",nativeDirectory);System.setProperty("jna.nosys","true");System.setProperty("jna.nounpack","true");
  return Native.load(nativeDirectory+"/libleaf.so",Api.class);
 }
 public static boolean ready(Api api,short id){int code=api.leaf_get_last_active(id,"proxy",new IntByReference());return code==0||code==9;}
}
