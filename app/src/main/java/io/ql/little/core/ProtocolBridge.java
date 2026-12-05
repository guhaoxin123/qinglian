package io.ql.little.core;
import com.sun.jna.*;
public final class ProtocolBridge {
 public interface Api extends Library {int little_protocol_start(String config,String password);void little_protocol_stop();int little_protocol_test(String config);}
 private ProtocolBridge(){}
 public static Api load(String directory){System.setProperty("jna.boot.library.path",directory);System.setProperty("jna.nosys","true");System.setProperty("jna.nounpack","true");return Native.load(directory+"/libprotocol.so",Api.class);}
}
