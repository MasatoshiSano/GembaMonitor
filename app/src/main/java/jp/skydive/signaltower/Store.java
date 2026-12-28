package jp.skydive.signaltower;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.RectF;
import org.json.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    static final class Machine {
        String id=UUID.randomUUID().toString(), name="";
        RectF area = new RectF();
        final String[] colors;
        final RectF[] lamps;
        final ArrayList<float[]>[] off, on;
        final Detector.Temporal[] timers;
        final int[] latestLamps;
        boolean previewSamples=true;
        int current=-1;
        long currentSince;
        final Map<Integer,Rule> rules=new HashMap<>();
        Machine(){this(Detector.COLORS);}
        Machine(String[] colors){
            Detector.countStates(colors.length);this.colors=colors.clone();
            lamps=new RectF[colors.length];off=refs(colors.length);on=refs(colors.length);
            timers=new Detector.Temporal[colors.length];latestLamps=new int[colors.length];Arrays.fill(latestLamps,Detector.UNKNOWN);
            for(int i=0;i<colors.length;i++){lamps[i]=new RectF();timers[i]=new Detector.Temporal();}
        }
        @SuppressWarnings("unchecked") private static ArrayList<float[]>[] refs(int count){
            ArrayList<float[]>[] result=new ArrayList[count];
            for(int i=0;i<count;i++)result[i]=new ArrayList<>();
            return result;
        }
        int lampCount(){return colors.length;}
        String lampLabel(int index){return Detector.lampLabel(colors,index);}
        String label(int state){return Detector.label(state,colors);}
        void reset(){for(Detector.Temporal timer:timers)timer.reset();Arrays.fill(latestLamps,Detector.UNKNOWN);current=-1;currentSince=0;}
    }
    static final class Rule { String recipients="", subject="", body=""; }
    static final class PeopleZone {
        String id=UUID.randomUUID().toString(), name="";
        String machineId="";
        final RectF area=new RectF();
        final PeopleCounter.Temporal timer=new PeopleCounter.Temporal();
        int current=PeopleCounter.UNKNOWN;
        long currentSince;
        void reset(){timer.reset();current=PeopleCounter.UNKNOWN;currentSince=0;}
    }
    static final class Entry {String id; long time; int state; Entry(String i,long t,int s){id=i;time=t;state=s;}}
    final ArrayList<Machine> machines=new ArrayList<>();
    final ArrayList<PeopleZone> peopleZones=new ArrayList<>();
    final RecipientDirectory recipientDirectory=new RecipientDirectory();
    private final Context context;
    // Rectangles in memory match the current preview; on disk retain the legacy landscape basis.
    private int displayRotation=DisplayRotation.LEGACY_LANDSCAPE;
    static void rotateRect(RectF r,int from,int to){
        if(r.isEmpty()||from==to)return;
        float[] v=DisplayRotation.rect(new float[]{r.left,r.top,r.right,r.bottom},from,to);
        r.set(v[0],v[1],v[2],v[3]);
    }
    static void rotateMachine(Machine m,int from,int to){
        rotateRect(m.area,from,to);for(RectF lamp:m.lamps)rotateRect(lamp,from,to);
    }
    synchronized void setDisplayRotation(int next){
        if(next==displayRotation)return;
        for(Machine m:machines)rotateMachine(m,displayRotation,next);
        for(PeopleZone zone:peopleZones)rotateRect(zone.area,displayRotation,next);
        displayRotation=next;
    }
    Store(Context c){super(c,"signals.db",null,1);context=c;load();}
    @Override public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE history (id TEXT NOT NULL, time INTEGER NOT NULL,state INTEGER NOT NULL)");}
    @Override public void onOpen(SQLiteDatabase db){super.onOpen(db);if(!db.isReadOnly())db.execSQL("CREATE INDEX IF NOT EXISTS history_machine_time ON history(id,time)");}
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
    synchronized void heartbeat(long time){context.getSharedPreferences("settings",0).edit().putLong("heartbeat",time).apply();}
    synchronized void recoverInterrupted(){
        long heartbeat=context.getSharedPreferences("settings",0).getLong("heartbeat",0);
        for(Machine m:machines){ArrayList<Entry> entries=history(m.id,1);if(!entries.isEmpty()&&entries.get(0).state>=0){
            Entry previous=entries.get(0);long end=Math.min(System.currentTimeMillis(),Math.max(previous.time,heartbeat));record(m,-1,end);
        }}
        for(PeopleZone zone:peopleZones){ArrayList<Entry> entries=history(zone.id,1);if(!entries.isEmpty()&&entries.get(0).state>=0){
            Entry previous=entries.get(0);long end=Math.min(System.currentTimeMillis(),Math.max(previous.time,heartbeat));record(zone,-1,end);
        }}
    }
    synchronized void delete(Machine m){
        machines.remove(m);
        for(PeopleZone zone:peopleZones)if(m.id.equals(zone.machineId))zone.machineId="";
        save();
        getWritableDatabase().delete("history","id=?",new String[]{m.id});
    }
    synchronized void record(Machine m,int state,long time){getWritableDatabase().execSQL("INSERT INTO history VALUES (?,?,?)",new Object[]{m.id,time,state});}
    synchronized void record(PeopleZone zone,int count,long time){getWritableDatabase().execSQL("INSERT INTO history VALUES (?,?,?)",new Object[]{zone.id,time,count});}
    synchronized void delete(PeopleZone zone){peopleZones.remove(zone);save();getWritableDatabase().delete("history","id=?",new String[]{zone.id});}
    synchronized Machine machineById(String id){for(Machine machine:machines)if(machine.id.equals(id))return machine;return null;}
    synchronized ArrayList<Entry> history(String id,int limit){
        ArrayList<Entry> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,time,state FROM history WHERE id=? ORDER BY rowid DESC LIMIT ?",new String[]{id,String.valueOf(limit)})){
            while(c.moveToNext())out.add(new Entry(c.getString(0),c.getLong(1),c.getInt(2)));
        }
        return out;
    }
    /** Selected dates plus the preceding state for an accurate left timeline boundary. */
    synchronized ArrayList<Entry> historyBetween(String id,long start,long end){
        ArrayList<Entry> out=new ArrayList<>();
        String[] arguments={id,String.valueOf(start),String.valueOf(end)};
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,time,state FROM history WHERE id=? AND time>=? AND time<? ORDER BY time DESC,rowid DESC",arguments)){
            while(c.moveToNext())out.add(new Entry(c.getString(0),c.getLong(1),c.getInt(2)));
        }
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,time,state FROM history WHERE id=? AND time<? ORDER BY time DESC,rowid DESC LIMIT 1",new String[]{id,String.valueOf(start)})){
            if(c.moveToFirst())out.add(new Entry(c.getString(0),c.getLong(1),c.getInt(2)));
        }
        return out;
    }
    private JSONArray rect(RectF r)throws JSONException{
        float[] v=DisplayRotation.rect(new float[]{r.left,r.top,r.right,r.bottom},displayRotation,DisplayRotation.LEGACY_LANDSCAPE);
        return new JSONArray().put(v[0]).put(v[1]).put(v[2]).put(v[3]);
    }
    private static RectF rect(JSONArray a)throws JSONException{return new RectF((float)a.getDouble(0),(float)a.getDouble(1),(float)a.getDouble(2),(float)a.getDouble(3));}
    synchronized void save(){
        try{
            JSONArray all=new JSONArray();
            for(Machine m:machines){
                JSONObject o=new JSONObject().put("id",m.id).put("name",m.name).put("area",rect(m.area)).put("previewSamples",m.previewSamples);
                JSONArray lamps=new JSONArray();
                for(int i=0;i<m.lampCount();i++){
                    JSONArray a=new JSONArray(),b=new JSONArray();
                    for(float[] x:m.off[i])a.put(new JSONArray().put(x[0]).put(x[1]).put(x[2]));
                    for(float[] x:m.on[i])b.put(new JSONArray().put(x[0]).put(x[1]).put(x[2]));
                    lamps.put(new JSONObject().put("color",m.colors[i]).put("rect",rect(m.lamps[i])).put("off",a).put("on",b));
                }
                JSONArray rules=new JSONArray();
                for(Map.Entry<Integer,Rule> e:m.rules.entrySet()){Rule r=e.getValue();rules.put(new JSONObject().put("state",e.getKey()).put("to",r.recipients).put("subject",r.subject).put("body",r.body));}
                all.put(o.put("lamps",lamps).put("rules",rules));
            }
            JSONArray recipients=new JSONArray();for(String address:recipientDirectory.addresses())recipients.put(address);
            JSONArray zones=new JSONArray();for(PeopleZone zone:peopleZones)zones.put(new JSONObject().put("id",zone.id).put("name",zone.name).put("area",rect(zone.area)).put("machineId",zone.machineId));
            context.getSharedPreferences("settings",0).edit().putString("machines",all.toString()).putString("notificationRecipients",recipients.toString()).putString("peopleZones",zones.toString()).apply();
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    private void load(){
        try{
            JSONArray all=new JSONArray(context.getSharedPreferences("settings",0).getString("machines","[]"));
            for(int n=0;n<all.length();n++){
                JSONObject o=all.getJSONObject(n); JSONArray lamps=o.getJSONArray("lamps");
                String[] colors=new String[lamps.length()];for(int i=0;i<colors.length;i++)colors[i]=lamps.getJSONObject(i).optString("color",Detector.COLORS[i%3]);
                Machine m=new Machine(colors);m.id=o.getString("id");m.name=o.getString("name");m.area=rect(o.getJSONArray("area"));m.previewSamples=o.optBoolean("previewSamples",false);
                for(int i=0;i<m.lampCount();i++){JSONObject l=lamps.getJSONObject(i);m.lamps[i]=rect(l.getJSONArray("rect"));loadRefs(l.getJSONArray("off"),m.off[i]);loadRefs(l.getJSONArray("on"),m.on[i]);}
                JSONArray rules=o.optJSONArray("rules");
                if(rules!=null)for(int i=0;i<rules.length();i++){JSONObject r=rules.getJSONObject(i);Rule v=new Rule();v.recipients=r.getString("to");v.subject=r.getString("subject");v.body=r.getString("body");m.rules.put(r.getInt("state"),v);}
                machines.add(m);
            }
        }catch(JSONException e){android.util.Log.e("SignalTower","Settings parsing failed");}
        android.content.SharedPreferences prefs=context.getSharedPreferences("settings",0);
        try{
            JSONArray zones=new JSONArray(prefs.getString("peopleZones","[]"));
            for(int i=0;i<zones.length();i++){JSONObject item=zones.getJSONObject(i);PeopleZone zone=new PeopleZone();zone.id=item.getString("id");zone.name=item.getString("name");zone.area.set(rect(item.getJSONArray("area")));String linked=item.optString("machineId","");if(machineById(linked)!=null)zone.machineId=linked;if(!zone.area.isEmpty())peopleZones.add(zone);}
        }catch(JSONException e){android.util.Log.e("SignalTower","People zones parsing failed");}
        if(prefs.contains("notificationRecipients")){
            try{JSONArray entries=new JSONArray(prefs.getString("notificationRecipients","[]"));for(int i=0;i<entries.length();i++)recipientDirectory.learnLegacy(entries.getString(i));}
            catch(JSONException e){android.util.Log.e("SignalTower","Recipient directory parsing failed");}
        }else{
            for(Machine machine:machines)for(Rule rule:machine.rules.values())recipientDirectory.learnLegacy(rule.recipients);
            JSONArray recipients=new JSONArray();for(String address:recipientDirectory.addresses())recipients.put(address);
            prefs.edit().putString("notificationRecipients",recipients.toString()).apply();
        }
    }
    private static void loadRefs(JSONArray a,List<float[]> out)throws JSONException{
        for(int i=0;i<a.length();i++){JSONArray v=a.getJSONArray(i);out.add(new float[]{(float)v.getDouble(0),(float)v.getDouble(1),(float)v.getDouble(2)});}
    }
}
