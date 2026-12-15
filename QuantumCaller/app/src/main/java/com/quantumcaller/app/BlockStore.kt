package com.quantumcaller.app
import android.content.Context
object BlockStore {
 private const val P="qc"; private const val K="blocked"
 fun all(c:Context):Set<String> = c.getSharedPreferences(P,0).getStringSet(K, emptySet())?.toSet() ?: emptySet()
 fun add(c:Context,n:String){ val p=c.getSharedPreferences(P,0); val s=all(c).toMutableSet(); s.add(normalize(n)); p.edit().putStringSet(K,s).apply() }
 fun remove(c:Context,n:String){ val p=c.getSharedPreferences(P,0); val s=all(c).toMutableSet(); s.remove(normalize(n)); p.edit().putStringSet(K,s).apply() }
 fun enabled(c:Context)=c.getSharedPreferences(P,0).getBoolean("enabled",true)
 fun setEnabled(c:Context,v:Boolean){c.getSharedPreferences(P,0).edit().putBoolean("enabled",v).apply()}
 fun normalize(v:String)=v.filter{it.isDigit()}.map{if(it in '۰'..'۹') ('0'.code+it.code-'۰'.code).toChar() else it}.joinToString("").removePrefix("0098").removePrefix("98").removePrefix("0")
}