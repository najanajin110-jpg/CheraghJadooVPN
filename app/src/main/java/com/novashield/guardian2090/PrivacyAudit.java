package com.novashield.guardian2090;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local permission inventory. Granted permissions are not evidence of malware. */
public final class PrivacyAudit {
    private static final int MAX_DETAIL_APPS = 100;
    private PrivacyAudit() {}
    private static String permissionLabel(String p) {
        if ("android.permission.CAMERA".equals(p)) return "Camera";
        if ("android.permission.RECORD_AUDIO".equals(p)) return "Microphone";
        if ("android.permission.ACCESS_FINE_LOCATION".equals(p)) return "Precise location";
        if ("android.permission.ACCESS_COARSE_LOCATION".equals(p)) return "Approximate location";
        if ("android.permission.READ_SMS".equals(p)) return "Read SMS";
        if ("android.permission.RECEIVE_SMS".equals(p)) return "Receive SMS";
        if ("android.permission.READ_CONTACTS".equals(p)) return "Contacts";
        if ("android.permission.READ_CALL_LOG".equals(p)) return "Call log";
        return "Sensitive permission";
    }
    public static JSONObject inspect(Context context) throws Exception {
        PackageManager pm=context.getPackageManager();
        int thirdParty=0,withSensitive=0,camera=0,microphone=0,location=0,sms=0,contacts=0,callLog=0,debuggable=0,multiSensitive=0;
        JSONArray appDetails=new JSONArray(); boolean detailsTruncated=false;
        String[] sensitive={"android.permission.CAMERA","android.permission.RECORD_AUDIO","android.permission.ACCESS_FINE_LOCATION","android.permission.ACCESS_COARSE_LOCATION","android.permission.READ_SMS","android.permission.RECEIVE_SMS","android.permission.READ_CONTACTS","android.permission.READ_CALL_LOG"};
        for(PackageInfo info:pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)){
            ApplicationInfo app=info.applicationInfo;
            if(app==null||(app.flags&ApplicationInfo.FLAG_SYSTEM)!=0)continue;
            thirdParty++; boolean isDebuggable=(app.flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0;if(isDebuggable)debuggable++;
            boolean hasCamera=false,hasMic=false,hasLocation=false,hasSms=false,hasContacts=false,hasCallLog=false;
            int grantedCount=0; JSONArray grantedPermissions=new JSONArray();
            if(info.requestedPermissions!=null&&info.requestedPermissionsFlags!=null){
                int count=Math.min(info.requestedPermissions.length,info.requestedPermissionsFlags.length);
                for(int i=0;i<count;i++){
                    if((info.requestedPermissionsFlags[i]&PackageInfo.REQUESTED_PERMISSION_GRANTED)==0)continue;
                    String permission=info.requestedPermissions[i];boolean recognized=false;
                    for(String candidate:sensitive)if(candidate.equals(permission)){recognized=true;break;}
                    if(!recognized)continue;
                    grantedCount++;grantedPermissions.put(permissionLabel(permission));
                    if("android.permission.CAMERA".equals(permission))hasCamera=true;
                    if("android.permission.RECORD_AUDIO".equals(permission))hasMic=true;
                    if("android.permission.ACCESS_FINE_LOCATION".equals(permission)||"android.permission.ACCESS_COARSE_LOCATION".equals(permission))hasLocation=true;
                    if("android.permission.READ_SMS".equals(permission)||"android.permission.RECEIVE_SMS".equals(permission))hasSms=true;
                    if("android.permission.READ_CONTACTS".equals(permission))hasContacts=true;
                    if("android.permission.READ_CALL_LOG".equals(permission))hasCallLog=true;
                }
            }
            if(grantedCount>0)withSensitive++;if(grantedCount>=3)multiSensitive++;
            if(hasCamera)camera++;if(hasMic)microphone++;if(hasLocation)location++;if(hasSms)sms++;if(hasContacts)contacts++;if(hasCallLog)callLog++;
            if(grantedCount>0||isDebuggable){
                if(appDetails.length()<MAX_DETAIL_APPS){
                    JSONObject detail=new JSONObject();CharSequence label;
                    try{label=app.loadLabel(pm);}catch(Exception ignored){label=info.packageName;}
                    detail.put("label",label==null?info.packageName:label.toString());
                    detail.put("packageName",info.packageName);detail.put("debuggable",isDebuggable);detail.put("permissions",grantedPermissions);appDetails.put(detail);
                }else detailsTruncated=true;
            }
        }
        int index=Math.min(35,withSensitive*2)+Math.min(25,multiSensitive*5)+Math.min(20,debuggable*5);
        index=Math.max(0,Math.min(100,index));
        JSONObject result=new JSONObject();
        result.put("thirdPartyApps",thirdParty);result.put("appsWithSensitivePermissions",withSensitive);
        result.put("cameraApps",camera);result.put("microphoneApps",microphone);result.put("locationApps",location);
        result.put("smsApps",sms);result.put("contactsApps",contacts);result.put("callLogApps",callLog);
        result.put("debuggableApps",debuggable);result.put("exposureIndex",index);result.put("checkedAt",System.currentTimeMillis());
        result.put("scope","visible_non_system_packages");result.put("apps",appDetails);
        result.put("detailsTruncated",detailsTruncated);result.put("detailsLimit",MAX_DETAIL_APPS);
        return result;
    }
}