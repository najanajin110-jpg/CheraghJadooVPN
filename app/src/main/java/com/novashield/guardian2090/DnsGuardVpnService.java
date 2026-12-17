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
                .addAddress("10.77.0.1",32).addDnsServer("10.77.0.2").addRoute("10.77.0.2",32)
                .addAddress("fd77:77::1",128).addDnsServer("fd77:77::2").addRoute("fd77:77::2",128);
            if (Build.VERSION.SDK_INT>=29) b.setMetered(false);
            tunnel=b.establish();
            if (tunnel==null) throw new IllegalStateException("VPN tunnel could not be established");
            running=true;
            reportState(true,"محافظ DNS فعال است؛ تونل محلی برقرار شد. درخواست‌های DNS روی UDP/53 در IPv4 و IPv6 و دامنه‌های فهرست‌شده را بررسی می‌کند؛ ترافیک عادی و DNS رمزگذاری‌شده را نمی‌خواند.");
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
            if(length<1) return null;
            int version=(p[0]>>4)&15;
            if(version==4) return handleIpv4(p,length);
            if(version==6) return handleIpv6(p,length);
            return null;
        } catch(Exception e) { return null; }
    }

    private byte[] handleIpv4(byte[] p,int length) {
        if(length<28 || (p[9]&255)!=17) return null;
        int ihl=(p[0]&15)*4;
        if(ihl<20 || length<ihl+8+12) return null;
        int total=u16(p,2);
        if(total>length || total<ihl+8+12) return null;
        // Fragmented IPv4 datagrams are not reassembled by this minimal DNS tunnel.
        if((u16(p,6)&0x3fff)!=0) return null;
        int srcPort=u16(p,ihl), dstPort=u16(p,ihl+2);
        if(dstPort!=53) return null;
        int udpLen=u16(p,ihl+4);
        if(udpLen<20 || ihl+udpLen>total) return null;
        byte[] query=Arrays.copyOfRange(p,ihl+8,ihl+udpLen);
        String domain=readDomain(query);
        if(domain==null) return null;
        boolean blocked=isBlocked(domain);
        if(blocked) reportBlockedDomain(domain);
        byte[] dnsResponse=blocked?makeNxDomain(query):forwardDns(query);
        if(dnsResponse==null) return null;
        return makeIpv4UdpResponse(p,srcPort,dnsResponse);
    }

    // IPv6 DNS packets without extension headers; ordinary IPv6 traffic is not intercepted.
    private byte[] handleIpv6(byte[] p,int length) {
        if(length<48 || (p[6]&255)!=17) return null;
        int payloadLen=u16(p,4);
        if(payloadLen<20 || 40+payloadLen>length) return null;
        int srcPort=u16(p,40), dstPort=u16(p,42), udpLen=u16(p,44);
        if(dstPort!=53 || udpLen<20 || udpLen>payloadLen) return null;
        byte[] query=Arrays.copyOfRange(p,48,40+udpLen);
        String domain=readDomain(query);
        if(domain==null) return null;
        boolean blocked=isBlocked(domain);
        if(blocked) reportBlockedDomain(domain);
        byte[] dnsResponse=blocked?makeNxDomain(query):forwardDns(query);
        if(dnsResponse==null) return null;
        return makeIpv6UdpResponse(p,srcPort,dnsResponse);
    }

    private String readDomain(byte[] dns) {
        if(dns==null || dns.length<17 || dns.length>4096) return null;
        int flags=u16(dns,2);
        if((flags&0x8000)!=0 || (flags&0x7800)!=0 || u16(dns,4)!=1) return null;
        StringBuilder s=new StringBuilder(); int i=12;
        while(i<dns.length) {
            int len=dns[i++]&255;
            if(len==0) break;
            if((len&0xC0)!=0 || len>63 || i+len>dns.length) return null;
            if(s.length()>0) s.append('.');
            for(int j=0;j<len;j++) {
                int c=dns[i++]&255;
                if(c<33 || c>126 || c=='/' || c=='\\') return null;
                s.append((char)c);
            }
        }
        if(i+4>dns.length || s.length()==0 || u16(dns,i+2)!=1) return null;
        String domain=s.toString().toLowerCase(Locale.ROOT);
        if(domain.length()>253 || !domain.matches("(?i)(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)*[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")) return null;
        return domain;
    }

    private int dnsQuestionEnd(byte[] dns) {
        if(dns==null || dns.length<17) return -1;
        int i=12;
        while(i<dns.length) {
            int len=dns[i++]&255;
            if(len==0) break;
            if((len&0xC0)!=0 || len>63 || i+len>dns.length) return -1;
            i+=len;
        }
        return i+4<=dns.length?i+4:-1;
    }

    private boolean validDnsResponse(byte[] query, byte[] response) {
        if(query==null || response==null || response.length<17 || response.length>4096) return false;
        if(u16(query,0)!=u16(response,0)) return false;
        int qFlags=u16(query,2), rFlags=u16(response,2);
        if((rFlags&0x8000)==0 || (rFlags&0x7800)!=(qFlags&0x7800) || u16(response,4)!=1) return false;
        int qEnd=dnsQuestionEnd(query), rEnd=dnsQuestionEnd(response);
        if(qEnd<0 || rEnd<0 || qEnd-12!=rEnd-12) return false;
        for(int i=12;i<qEnd;i++) if(query[i]!=response[i]) return false;
        return true;
    }

    private void reportBlockedDomain(String domain) {
        if(domain==null || domain.isEmpty()) return;
        long now=System.currentTimeMillis();
        android.content.SharedPreferences prefs=getSharedPreferences("novashield_dns_events",MODE_PRIVATE);
        String key=domain.replaceAll("[^A-Za-z0-9]","_");
        long last=prefs.getLong(key,0L);
        if(now-last<6L*60L*60L*1000L) return;
        prefs.edit().putLong(key,now).apply();
        String reason="درخواست DNS برای دامنه‌ای در فهرست تهدید یا مسدودسازی محلی شناسایی و پیش از دریافت پاسخ مسدود شد.";
        try {
            android.content.SharedPreferences alerts=getSharedPreferences("novashield_alerts",MODE_PRIVATE);
            org.json.JSONArray old=new org.json.JSONArray(alerts.getString("items","[]"));
            org.json.JSONArray next=new org.json.JSONArray();
            org.json.JSONObject item=new org.json.JSONObject();
            item.put("id",now); item.put("package",""); item.put("app","محافظ DNS NovaShield");
            item.put("title","ارتباط دامنه مسدود شد"); item.put("reasons",reason);
            item.put("score",100); item.put("time",now); item.put("blockedDomain",domain);
            next.put(item);
            for(int i=0;i<old.length() && i<29;i++) next.put(old.getJSONObject(i));
            alerts.edit().putString("items",next.toString()).apply();
        } catch(Exception ignored) {}
        try {
            android.app.NotificationManager nm=(android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            if(nm==null) return;
            String channel="novashield_dns_threats";
            if(Build.VERSION.SDK_INT>=26) {
                android.app.NotificationChannel ch=new android.app.NotificationChannel(channel,"مسدودسازی تهدیدهای شبکه",android.app.NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("هشدار درباره دامنه‌هایی که محافظ DNS مسدود کرده است.");
                nm.createNotificationChannel(ch);
            }
            Intent open=new Intent(this,MainActivity.class).putExtra("open_security_alerts",true)
                .putExtra("alert_domain",domain).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            android.app.PendingIntent tap=android.app.PendingIntent.getActivity(this,(domain.hashCode()&0x7fffffff),open,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?android.app.PendingIntent.FLAG_IMMUTABLE:0));
            android.app.Notification.Builder n=Build.VERSION.SDK_INT>=26?new android.app.Notification.Builder(this,channel):new android.app.Notification.Builder(this);
            n.setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("NovaShield: ارتباط مشکوک مسدود شد")
                .setContentText(domain+" • برای مشاهده جزئیات لمس کن")
                .setStyle(new android.app.Notification.BigTextStyle().bigText("دامنه: "+domain+"\\n"+reason+"\\nبرنامهٔ مبدأ از بسته‌های DNS قابل تشخیص نیست."))
                .setContentIntent(tap).setAutoCancel(true);
            nm.notify(domain.hashCode(),n.build());
        } catch(Exception ignored) {}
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
                if (!protect(socket)) throw new IOException("VPN socket protection failed");
                socket.setSoTimeout(1800);
                byte[] buf=new byte[4096];
                socket.connect(InetAddress.getByName(server),53);
                socket.send(new DatagramPacket(q,q.length));
                DatagramPacket recv=new DatagramPacket(buf,buf.length);
                socket.receive(recv);
                byte[] response=Arrays.copyOf(recv.getData(),recv.getLength());
                if(validDnsResponse(q,response)) return response;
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

    private byte[] makeIpv6UdpResponse(byte[] original,int originalSrcPort,byte[] dns) {
        int udpLen=8+dns.length;
        byte[] r=new byte[40+udpLen];
        r[0]=0x60; r[1]=0; r[2]=0; r[3]=0;
        put16(r,4,udpLen); r[6]=17; r[7]=64;
        System.arraycopy(original,24,r,8,16);
        System.arraycopy(original,8,r,24,16);
        put16(r,40,53); put16(r,42,originalSrcPort); put16(r,44,udpLen); put16(r,46,0);
        System.arraycopy(dns,0,r,48,dns.length);
        put16(r,46,ipv6UdpChecksum(r,40,udpLen));
        return r;
    }

    private int ipv6UdpChecksum(byte[] packet,int udpOffset,int udpLen) {
        long sum=0;
        for(int i=8;i<40;i+=2) sum+=u16(packet,i);
        sum+=((udpLen>>>16)&0xffff)+(udpLen&0xffff)+17;
        for(int i=udpOffset;i<udpOffset+udpLen;i+=2) {
            int value=(packet[i]&255)<<8;
            if(i+1<udpOffset+udpLen) value|=packet[i+1]&255;
            sum+=value;
        }
        while((sum>>>16)!=0) sum=(sum&0xffff)+(sum>>>16);
        int result=(int)(~sum)&0xffff;
        return result==0?0xffff:result;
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