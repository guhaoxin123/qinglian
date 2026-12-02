import android.content.*;
import android.net.*;
import android.os.*;
import io.ghx.vpn.core.*;
import io.ghx.vpn.svc.TunnelService;

/** Real backend/guard code linked only to JVM counter doubles, never an Android device service. */
public final class AuditProtocolBackend {
 static int checks;
 interface Action{void run()throws Exception;}
 static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
 static void reject(Action action,String name)throws Exception{boolean fail=false;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){fail=true;}check(fail,name);}
 static ProtocolProfile profile(){ProtocolProfile p=new ProtocolProfile();p.server="vpn.example.invalid";p.identity="audit@example.invalid";p.psk="synthetic-only";return p;}
 static Context fresh(int api){Build.VERSION.SDK_INT=api;SystemClock.now+=200000;ProtocolGuard.cancelIkev2();TunnelService.running=false;TunnelService.starting=false;return new Context();}
 static void noCalls(Context c,String name){check(c.vpn.provisioned==0&&c.vpn.startedModern==0&&c.vpn.startedLegacy==0&&c.vpn.stopped==0,name);}
 public static void main(String[] args)throws Exception{
  for(int api:new int[]{24,29}){
   final Context c=fresh(api);check(!Ikev2Backend.supported(c),"old API unavailable");check(!ProtocolGuard.platformActive(c),"old API does not read platform");
   reject(()->Ikev2Backend.build(profile()),"old API builder blocked");long token=ProtocolGuard.claim(c,"ikev2");
   reject(()->Ikev2Backend.provision(c,profile(),token),"old API provisioning blocked");ProtocolGuard.release("ikev2",token);noCalls(c,"old API zero platform mutations");check(c.vpn.read==0,"old API no platform state API");
  }
  for(int api:new int[]{30,32,33,35}){
   final Context c=fresh(api);check(Ikev2Backend.supported(c),"supported API feature");
   Ikev2Backend.status(c);check(!ProtocolGuard.busy(c),"initial idle");Ikev2Backend.build(profile());noCalls(c,"reading and building never connects");
   reject(()->Ikev2Backend.provision(c,profile(),0),"provision needs lease");reject(()->Ikev2Backend.start(c,0),"start needs lease");noCalls(c,"unauthorized zero calls");
   long proxy=ProtocolGuard.claim(c,"proxy");check(proxy!=0,"proxy claims");check(ProtocolGuard.claim(c,"ikev2")==0,"consent gap mutually exclusive");
   reject(()->Ikev2Backend.provision(c,profile(),proxy),"wrong token owner");ProtocolGuard.release("proxy",proxy);
   long cancelled=ProtocolGuard.claim(c,"ikev2");ProtocolGuard.release("ikev2",cancelled);reject(()->Ikev2Backend.start(c,cancelled),"cancelled consent cannot start");noCalls(c,"cancel does not reach manager");
   long expired=ProtocolGuard.claim(c,"ikev2");SystemClock.now+=120000;reject(()->Ikev2Backend.start(c,expired),"expired consent cannot start");noCalls(c,"expired does not reach manager");
   long token=ProtocolGuard.claim(c,"ikev2");Intent consent=Ikev2Backend.provision(c,profile(),token);check(consent==c.vpn.consent&&c.vpn.provisioned==1,"provision returns explicit consent");
   check(c.vpn.startedModern==0&&c.vpn.startedLegacy==0&&!c.getSharedPreferences("protocol-state",0).getBoolean("ikeRequested",false),"provision alone never starts");
   check(ProtocolGuard.claim(c,"proxy")==0,"provisioned pending request holds guard");Ikev2Backend.start(c,token);
   check((api>=33?c.vpn.startedModern:c.vpn.startedLegacy)==1,"version-specific start dispatched to fake only");
   check(!ProtocolGuard.owns("ikev2",token)&&ProtocolGuard.platformActive(c),"accepted start tracked after lease release");
   check(ProtocolGuard.claim(c,"proxy")==0,"publication delay blocks competing proxy");reject(()->Ikev2Backend.start(c,token),"stale token never starts twice");
   if(api>=33){c.vpn.state=new VpnProfileState(VpnProfileState.STATE_CONNECTED);check(ProtocolGuard.platformActive(c),"connected recognized");c.vpn.state=new VpnProfileState(VpnProfileState.STATE_CONNECTING);check(ProtocolGuard.platformActive(c),"connecting recognized");}
   Ikev2Backend.stop(c);check(c.vpn.stopped==1&&!c.getSharedPreferences("protocol-state",0).getBoolean("ikeRequested",true),"explicit stop clears request");
   c.vpn.state=null;check(!ProtocolGuard.platformActive(c),"stopped and absent idle");
  }
  {
   final Context c=fresh(35);c.pm.ipsec=false;check(!Ikev2Backend.supported(c),"missing feature");long token=ProtocolGuard.claim(c,"ikev2");reject(()->Ikev2Backend.provision(c,profile(),token),"feature absence before provisioning");ProtocolGuard.release("ikev2",token);noCalls(c,"unsupported zero calls");
  }
  {
   final Context c=fresh(35);long token=ProtocolGuard.claim(c,"ikev2");c.vpn.failProvision=true;reject(()->Ikev2Backend.provision(c,profile(),token),"provision failure");check(c.vpn.startedModern==0,"failed provision never starts");ProtocolGuard.release("ikev2",token);check(!ProtocolGuard.busy(c),"caller cancellation releases failure");
  }
  for(int api:new int[]{30,35}){
   final Context c=fresh(api);long token=ProtocolGuard.claim(c,"ikev2");c.vpn.failStart=true;String message="";try{Ikev2Backend.start(c,token);}catch(IllegalStateException e){message=e.getMessage();}
   check(!message.isEmpty()&&!message.contains("synthetic-secret"),"start failure sanitized");check(!c.getSharedPreferences("protocol-state",0).getBoolean("ikeRequested",false),"start failure clears flag");check(!ProtocolGuard.busy(c),"start failure releases lease");
  }
  {
   final Context c=fresh(35);long token=ProtocolGuard.claim(c,"ikev2");c.getSharedPreferences("protocol-state",0).fail=true;reject(()->Ikev2Backend.start(c,token),"disk failure prevents start");noCalls(c,"persist-before-start fails closed");check(!ProtocolGuard.owns("ikev2",token),"disk failure releases lease");
  }
  {
   final Context c=fresh(35);ProtocolGuard.platformRequested(c,true);c.vpn.failStop=true;reject(()->Ikev2Backend.stop(c),"stop exception");check(ProtocolGuard.platformActive(c),"failed stop retains request flag");
  }
  for(boolean starting:new boolean[]{false,true}){
   final Context c=fresh(35);TunnelService.starting=starting;TunnelService.running=!starting;
   check(ProtocolGuard.claim(c,"ikev2")==0,"proxy active or starting blocks IKE");reject(()->Ikev2Backend.stop(c),"IKE stop never stops proxy");noCalls(c,"proxy protected");
  }
  {
   final Context c=fresh(35);long token=ProtocolGuard.claim(c,"ikev2");TunnelService.running=true;reject(()->Ikev2Backend.start(c,token),"proxy appeared during consent");noCalls(c,"concurrent proxy prevents platform start");
  }
  {
   final Context c=fresh(35);long token=ProtocolGuard.claim(c,"proxy");check(ProtocolGuard.holdProxy(c,token),"service can hold matching request");SystemClock.now+=200000;check(ProtocolGuard.claim(c,"ikev2")==0,"held service lease not expired");ProtocolGuard.release("proxy",token);
   token=ProtocolGuard.claim(c,"proxy");c.vpn.state=new VpnProfileState(VpnProfileState.STATE_CONNECTED);check(!ProtocolGuard.holdProxy(c,token),"platform appeared before service creation");ProtocolGuard.release("proxy",token);
  }
  {
   final Context c=fresh(35);long token=ProtocolGuard.claim(c,"ikev2");Ikev2Backend.stop(c);check(!ProtocolGuard.owns("ikev2",token),"explicit stop cancels pending consent");reject(()->Ikev2Backend.start(c,token),"late allowed result after stop rejected");check(c.vpn.startedModern==0,"stop-cancel never starts");
  }
  {
   final Context c=fresh(35);ProtocolGuard.platformRequested(c,true);check(ProtocolGuard.platformActive(c),"null state publication grace");
   c.getSharedPreferences("protocol-state",0).edit().putLong("requestedAt",System.currentTimeMillis()-60000).commit();check(!ProtocolGuard.platformActive(c),"old null state released");
   c.vpn.state=new VpnProfileState(VpnProfileState.STATE_DISCONNECTED);check(!ProtocolGuard.platformActive(c),"old disconnected released");
   ProtocolGuard.platformRequested(c,true);check(ProtocolGuard.platformActive(c),"recent disconnected protected");
   c.vpn.state=new VpnProfileState(VpnProfileState.STATE_FAILED);check(!ProtocolGuard.platformActive(c),"failed state lets user retry");
   c.vpn.state=new VpnProfileState(999);check(ProtocolGuard.platformActive(c),"unknown state conservative");
   c.vpn.failRead=true;check(ProtocolGuard.platformActive(c),"state API exception falls back flag");ProtocolGuard.platformRequested(c,false);check(!ProtocolGuard.platformActive(c),"state exception without request idle");
   c.vpn=null;check(!ProtocolGuard.platformActive(c),"unavailable manager without request");ProtocolGuard.platformRequested(c,true);check(ProtocolGuard.platformActive(c),"unavailable manager preserves request");
  }
  {
   final Context c=fresh(30);ProtocolGuard.platformRequested(c,true);c.getSharedPreferences("protocol-state",0).edit().putLong("requestedAt",1).commit();check(ProtocolGuard.platformActive(c),"API30 conservatively retains old request");check(c.vpn.read==0,"API30 never calls API33 state getter");Ikev2Backend.stop(c);check(!ProtocolGuard.platformActive(c),"API30 explicit stop clears fallback");
  }
  {
   final Context c=fresh(35);long token=ProtocolGuard.claim(c,"ikev2");c.vpn.consent=null;check(Ikev2Backend.provision(c,profile(),token)==null,"already-authorized provision");check(c.vpn.startedModern==0,"null consent still needs explicit start");ProtocolGuard.release("ikev2",token);
   ProtocolProfile old=profile();old.type=ProtocolProfile.IKE_EAP;old.username="synthetic-user";old.password="synthetic-password";ProtocolProfile changed=profile();changed.type=old.type;changed.username=old.username;changed.caPem="changed CA";changed.keepUnchangedSecrets(old);check(changed.password.isEmpty(),"CA change never inherits password");
  }
  fresh(35);System.out.println("AuditProtocolBackend: "+checks+" offline backend/guard checks passed with JVM-only counter doubles; no Android services, network, native code or VPN");
 }
}
