package android.net;
public final class VpnProfileState {
 public static final int STATE_DISCONNECTED=0,STATE_CONNECTING=1,STATE_CONNECTED=2,STATE_FAILED=3;
 private final int state;public VpnProfileState(int s){state=s;}public int getState(){return state;}
}
