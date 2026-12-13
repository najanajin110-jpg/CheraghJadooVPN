package com.novashield.guardian2090;

import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.*;

public final class DnsGuardVpnService extends VpnService {
    private static final String CHANNEL="novashield_dns_guard";
    private static final int NOTIFICATION_ID=2092;
    private static final String ACTION_DNS_STATE="com.novashield.guardian2090.DNS_STATE";
    private ParcelFileDescriptor tunnel;
    private Thread worker;
    private volatile boolean running=false;

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c=new NotificationChannel(CHANNEL,"فایروال DNS NovaShield",NotificationManager.IMPORTANCE_LOW);
            c.setDescription("تونل محلی DNS برای مسدودسازی دامنه‌های انتخاب‌شده");
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        startForeground(NOTIFICATION_ID,buildNotification("محافظ DNS محلی فعال است"));
        if (!running) startTunnel();
        return START_NOT_STICKY;
    }

    private void reportState(boolean active,String detail) {
        Intent state=new Intent(ACTION_DNS_STATE);
        state.setPackage(getPackageName());
        state.putExtra("active",active);
        state.putExtra("detail",detail);
        sendBroadcast(state);
    }

    private Notification buildNotification(String text) {
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("NovaShield 2090").setContentText(text).setOngoing(true).build();
    }

    private void startTunnel() {
        try {
            Builder b=new Builder().setSession("NovaShield DNS Guard").setMtu(1500)
                .addAddress("10.77.0.1",32).addDnsServer("10.77.0.2").addRoute("10.77.0.2",32);
            if (Build.VERSION.SDK_INT>=29) b.setMetered(false);
            tunnel=b.establish();
            if (tunnel==null) throw new IllegalStateException("VPN tunnel could not be established");
            running=true;
            reportState(true,"محافظ DNS فعال است؛ تونل محلی برقرار شد. فقط DNSهای IPv4 روی UDP/53 و دامنه‌های فهرست‌شده را بررسی می‌کند.");
            worker=new Thread(this::packetLoop,"NovaShield-DNS");
            worker.start();
        } catch(Exception e) {
            running=false;
            reportState(false,"راه‌اندازی تونل DNS ناموفق بود؛ VPN یا تنظیمات شبکه را بررسی کن.");
            stopForeground(true);
            stopSelf();
        }
    }

    private void packetLoop() {
        byte[] packet=new byte[32767];
        try (FileInputStream in=new FileInputStream(tunnel.getFileDescriptor());
             FileOutputStream out=new FileOutputStream(tunnel.getFileDescriptor())) {
            while(running) {
                int n=in.read(packet);
                if(n<=0) continue;
                byte[] response=handle(packet,n);
                if(response!=null) out.write(response);
            }
        } catch(Exception ignored) {
        } finally {
            running=false;
            reportState(false,"تونل DNS متوقف شد یا ارتباط آن قطع شد.");
            stopSelf();
        }
    }

    private byte[] handle(byte[] p,int length) {
        try {
            if(length<28 || (p[0]>>4)!=4 || (p[9]&255)!=17) return null;
            int ihl=(p[0]&15)*4;
            if(ihl<20 || length<ihl+8+12) return null;
            int total=((p[2]&255)<<8)|(p[3]&255);
            if(total>length || total<ihl+8+12) return null;
            int srcPort=u16(p,ihl), dstPort=u16(p,ihl+2);
            if(dstPort!=53) return null;
            int udpLen=u16(p,ihl+4);
            if(udpLen<20 || ihl+udpLen>total) return null;
            int dnsStart=ihl+8, dnsLen=udpLen-8;
            byte[] query=Arrays.copyOfRange(p,dnsStart,dnsStart+dnsLen);
            String domain=readDomain(query);
            if(domain==null) return null;
            byte[] dnsResponse=isBlocked(domain)?makeNxDomain(query):forwardDns(query);
            if(dnsResponse==null) return null;
            return makeIpv4UdpResponse(p,srcPort,dnsResponse);
        } catch(Exception e) { return null; }
    }

    private String readDomain(byte[] dns) {
        if(dns.length<17 || (dns[2]&0x80)!=0 || u16(dns,4)<1) return null;
        StringBuilder s=new StringBuilder(); int i=12;
        while(i<dns.length) {
            int len=dns[i++]&255;
            if(len==0) break;
            if((len&0xC0)!=0 || len>63 || i+len>dns.length) return null;
            if(s.length()>0) s.append('.');
            for(int j=0;j<len;j++) {
                int c=dns[i++]&255;
                if(c<33 || c>126) return null;
                s.append((char)c);
            }
        }
        if(i+4>dns.length || s.length()==0) return null;
        return s.toString().toLowerCase(Locale.ROOT);
    }

    private boolean isBlocked(String domain) {
        Set<String> blocked=getSharedPreferences("novashield_dns",MODE_PRIVATE)
            .getStringSet("blocked_domains",Collections.emptySet());
        for(String d:blocked) if(domain.equals(d)||domain.endsWith("."+d)) return true;
        Set<String> threatDomains = ThreatIntel.getThreatDomains(this);
        for(String d:threatDomains) if(domain.equals(d)||domain.endsWith("."+d)) return true;
        return false;
    }

    private byte[] makeNxDomain(byte[] q) {
        try {
            int i=12;
            while(i<q.length) { int len=q[i++]&255; if(len==0) break; if((len&0xC0)!=0||i+len>q.length)return null; i+=len; }
            if(i+4>q.length)return null;
            i+=4;
            byte[] r=Arrays.copyOf(q,i);
            r[2]=(byte)((q[2]&1)|0x80);
            r[3]=(byte)((q[3]&0x70)|0x80|0x03);
            r[6]=0;r[7]=0;r[8]=0;r[9]=0;r[10]=0;r[11]=0;
            return r;
        } catch(Exception e){return null;}
    }

    private byte[] forwardDns(byte[] q) {
        for(String server:new String[]{"1.1.1.1","8.8.8.8"}) {
            DatagramSocket socket=null;
            try {
                socket=new DatagramSocket();
                protect(socket);
                socket.setSoTimeout(1800);
                byte[] buf=new byte[4096];
                socket.send(new DatagramPacket(q,q.length,InetAddress.getByName(server),53));
                DatagramPacket recv=new DatagramPacket(buf,buf.length);
                socket.receive(recv);
                return Arrays.copyOf(recv.getData(),recv.getLength());
            } catch(Exception ignored) {
            } finally { if(socket!=null) socket.close(); }
        }
        return null;
    }

    private byte[] makeIpv4UdpResponse(byte[] original,int originalSrcPort,byte[] dns) {
        int udpLen=8+dns.length, total=20+udpLen;
        byte[] r=new byte[total];
        r[0]=0x45; r[1]=0;
        put16(r,2,total); put16(r,4,0); put16(r,6,0x4000); r[8]=64; r[9]=17;
        System.arraycopy(original,16,r,12,4);
        System.arraycopy(original,12,r,16,4);
        put16(r,10,checksum(r,0,20));
        put16(r,20,53); put16(r,22,originalSrcPort); put16(r,24,udpLen); put16(r,26,0);
        System.arraycopy(dns,0,r,28,dns.length);
        return r;
    }

    private static int u16(byte[] b,int i){return ((b[i]&255)<<8)|(b[i+1]&255);}
    private static void put16(byte[] b,int i,int v){b[i]=(byte)(v>>8);b[i+1]=(byte)v;}
    private static int checksum(byte[] b,int off,int len) {
        long sum=0; for(int i=off;i<off+len;i+=2){int v=(b[i]&255)<<8;if(i+1<off+len)v|=b[i+1]&255;sum+=v;}
        while((sum>>16)!=0)sum=(sum&0xffff)+(sum>>16);
        return (int)(~sum)&0xffff;
    }

    @Override public void onRevoke(){stopTunnel();super.onRevoke();}
    private void stopTunnel() {
        boolean wasRunning=running;
        running=false;
        try{if(tunnel!=null)tunnel.close();}catch(Exception ignored){}
        tunnel=null;
        if(wasRunning) reportState(false,"محافظ DNS متوقف شد.");
        stopForeground(true);
    }
    @Override public void onDestroy(){stopTunnel();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return super.onBind(intent);}
}