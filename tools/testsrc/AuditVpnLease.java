import io.ghx.vpn.core.VpnLease;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
public final class AuditVpnLease {
 static int checks;static void check(boolean ok,String n){checks++;if(!ok)throw new AssertionError(n);}
 public static void main(String[] args)throws Exception {
  VpnLease g=new VpnLease();check(!g.busy(0),"initial idle");check(g.claim("ikev2",0,100,true)==0,"external active blocks");
  check(g.claim("",0,100,false)==0&&g.claim("ikev2",0,0,false)==0,"invalid requests refused");
  long first=g.claim("proxy",10,100,false);check(first!=0,"request claimed");check(g.claim("ikev2",11,100,false)==0,"mutual exclusion while consent pending");
  check(!g.owns("ikev2",first,11)&&!g.owns("proxy",0,11),"owner and token checked");
  g.release("ikev2",first);check(g.busy(11),"wrong owner release harmless");g.release("proxy",first+1);check(g.busy(11),"wrong token release harmless");
  check(g.owns("proxy",first,109),"lease before deadline");check(!g.owns("proxy",first,110),"deadline expires");
  long second=g.claim("ikev2",110,100,false);check(second!=0&&first!=second,"fresh generation");g.release("proxy",first);check(g.owns("ikev2",second,111),"late cancellation cannot release successor");
  g.cancel("proxy");check(g.busy(111),"cancel only matching owner");g.cancel("ikev2");check(!g.busy(111),"explicit IKE cancel");
  long service=g.claim("proxy",200,20,false);check(g.hold("proxy",service,210),"service takes ownership");check(g.owns("proxy",service,1000000000),"service lease retained until cleanup");
  check(g.claim("ikev2",1000000001,100,false)==0,"active proxy blocks platform");g.release("proxy",service);check(!g.busy(1000000002),"service cleanup releases");
  long expired=g.claim("proxy",1000000010,10,false);check(!g.hold("proxy",expired,1000000020),"late service cannot acquire expired request");
  for(int round=0;round<100;round++){
   final VpnLease gate=new VpnLease();final CountDownLatch go=new CountDownLatch(1);final AtomicInteger wins=new AtomicInteger();
   Runnable claim=new Runnable(){public void run(){try{go.await();if(gate.claim(Thread.currentThread().getName(),0,100,false)!=0)wins.incrementAndGet();}catch(InterruptedException e){throw new AssertionError(e);}}};
   Thread a=new Thread(claim,"proxy"),b=new Thread(claim,"ikev2");a.start();b.start();go.countDown();a.join(3000);b.join(3000);check(!a.isAlive()&&!b.isAlive(),"bounded arbitration");check(wins.get()==1,"one simultaneous winner");
  }
  System.out.println("AuditVpnLease: "+checks+" synthetic arbitration checks passed; no Android, network, native code or VPN");
 }
}
