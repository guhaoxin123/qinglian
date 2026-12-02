package io.ghx.vpn.core;

/** Pure in-process start arbitration; no storage, sockets or VPN operations. */
public final class VpnLease {
    private String owner="";
    private long token,sequence,expires;
    private void expire(long now){if(!owner.isEmpty()&&expires!=Long.MAX_VALUE&&now>=expires){owner="";token=0;}}
    public synchronized long claim(String who,long now,long ttl,boolean blocked){
        expire(now);
        if(blocked||!owner.isEmpty()||who==null||who.isEmpty()||ttl<=0)return 0;
        owner=who;token=++sequence;if(token==0)token=++sequence;
        expires=now>Long.MAX_VALUE-ttl?Long.MAX_VALUE:now+ttl;
        return token;
    }
    public synchronized boolean owns(String who,long id,long now){expire(now);return id!=0&&id==token&&owner.equals(who);}
    public synchronized boolean hold(String who,long id,long now){if(!owns(who,id,now))return false;expires=Long.MAX_VALUE;return true;}
    public synchronized boolean busy(long now){expire(now);return !owner.isEmpty();}
    public synchronized void cancel(String who){if(owner.equals(who)){owner="";token=0;}}
    public synchronized void release(String who,long id){if(id!=0&&id==token&&owner.equals(who)){owner="";token=0;}}
}
