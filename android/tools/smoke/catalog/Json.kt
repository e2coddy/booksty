package org.json
class JSONObject(s:String="") { fun optJSONArray(key:String):JSONArray?=error("stub");fun optJSONObject(key:String):JSONObject?=error("stub");fun optString(key:String):String=error("stub");fun isNull(key:String):Boolean=error("stub");fun optInt(key:String,fallback:Int=0):Int=error("stub") }
class JSONArray { fun length():Int=error("stub");fun optString(i:Int):String=error("stub");fun optJSONObject(i:Int):JSONObject?=error("stub") }
