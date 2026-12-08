package tr.com.drebrowser;
import android.app.*;
import android.widget.*;
import android.content.*;
import org.json.*;
import org.mozilla.geckoview.*;

/** Experimental single manually configured, authorized browser proxy. Not an anonymity guarantee. */
final class ProxyManager {
    private final Activity activity;
    private final android.content.SharedPreferences prefs;
    private final Runnable changed;
    private WebExtension extension;
    private WebExtension.Port port;
    private boolean ready,closed,applied,pending;
    private String lastError="", measuredIp="";
    private boolean measuring;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private long measurementId=0;
    private JSONObject configuration=new JSONObject();
    private long revision=0;
    ProxyManager(Activity activity,WebExtensionController controller,Runnable changed){
        this.activity=activity;this.changed=changed;
        prefs=activity.getSharedPreferences("dre-proxy",Context.MODE_PRIVATE);
        // Never silently enable a proxy when the app starts.
        controller.ensureBuiltIn("resource://android/assets/dre-proxy/","proxy@drebrowser.local").accept(ext->{
            if(closed)return;extension=ext;
            ext.setMessageDelegate(new WebExtension.MessageDelegate(){
                @Override public void onConnect(WebExtension.Port p){
                    if(closed)return;port=p;ready=false;applied=false;pending=false;lastError="";
                    p.setDelegate(new WebExtension.PortDelegate(){
                        @Override public void onPortMessage(Object message,WebExtension.Port source){
                            if(closed||source!=port||!(message instanceof JSONObject))return;
                            JSONObject m=(JSONObject)message;
                            if("ready".equals(m.optString("type"))){ready=true;send();}
                            else if("measurement".equals(m.optString("type"))&&measuring&&m.optLong("revision",-1)==measurementId){receiveMeasurement(m);}
                            else if("ack".equals(m.optString("type"))&&m.optLong("revision",-1)==revision){pending=false;applied=m.optBoolean("active");lastError=m.optString("error","");changed.run();}
                        }
                        @Override public void onDisconnect(WebExtension.Port source){if(source==port){port=null;ready=false;applied=false;pending=false;measuring=false;measuredIp="";lastError="Bağlantı bileşeni kesildi";changed.run();}}
                    });
                    changed.run();
                }
            },"dre_proxy");
        },error->{if(!closed){ready=false;changed.run();}});
    }
    String status(){return !lastError.isEmpty()?lastError:pending?"Proxy ayarı bekleniyor":measuring?"Tarayıcı IP ölçülüyor":applied?(measuredIp.isEmpty()?"Proxy seçildi (doğrulanmadı)":"Ölçülen tarayıcı IP: "+measuredIp):ready?"Normal ağ":"Proxy hazır değil";}
    void requestMeasurement(){
        if(!ready||pending||measuring){Toast.makeText(activity,"Bağlantı hazır değil veya işlem sürüyor",Toast.LENGTH_SHORT).show();return;}
        new AlertDialog.Builder(activity).setTitle("Tarayıcı IP kontrolü").setMessage("ipify hizmetine tarayıcı motorundan bir HTTPS isteği gönderilir. Hizmet çıkış IP adresinizi görebilir. Bu ölçüm tüm sekmelerin veya DNS/WebRTC trafiğinin aynı IP üzerinden geçtiğini kanıtlamaz.").setPositiveButton("Ölç",(d,n)->measure()).setNegativeButton("İptal",null).show();
    }
    private void measure(){
        if(closed||!ready||pending||port==null)return;
        try{
            JSONObject m=new JSONObject();m.put("type","measure");m.put("revision",++revision);measurementId=revision;
            measuring=true;measuredIp="";long id=measurementId;port.postMessage(m);changed.run();
            handler.postDelayed(()->{if(!closed&&measuring&&measurementId==id){measuring=false;changed.run();Toast.makeText(activity,"IP ölçümünde zaman aşımı",Toast.LENGTH_SHORT).show();}},15000);
        }catch(Exception e){measuring=false;changed.run();}
    }
    private void receiveMeasurement(JSONObject m){
        measuring=false;String ip=m.optString("ip","");
        if(ip.length()>45||!ip.matches("[0-9a-fA-F:.]+")||(!ip.contains(".")&&!ip.contains(":"))){changed.run();Toast.makeText(activity,"IP ölçümü başarısız",Toast.LENGTH_SHORT).show();return;}
        measuredIp=ip;JSONArray old=history(),next=new JSONArray();
        try{JSONObject entry=new JSONObject();entry.put("ip",ip);entry.put("time",System.currentTimeMillis());entry.put("proxySelected",applied);next.put(entry);
            for(int i=0;i<old.length()&&next.length()<1000;i++)next.put(old.get(i));
            prefs.edit().putString("measurements",next.toString()).apply();}catch(Exception ignored){}
        changed.run();new AlertDialog.Builder(activity).setTitle("Ölçülen tarayıcı IP").setMessage(ip+"\n\nBu sonuç tek bir tarayıcı motoru isteğinin ölçümüdür. Ağ izolasyonu doğrulanmış değildir.").setPositiveButton("Tamam",null).show();
    }
    private JSONArray history(){try{return new JSONArray(prefs.getString("measurements","[]"));}catch(Exception e){return new JSONArray();}}
    private void showHistory(){
        JSONArray list=history();String[] rows=new String[list.length()];long now=System.currentTimeMillis();
        for(int i=0;i<rows.length;i++){JSONObject e=list.optJSONObject(i);if(e==null){rows[i]="Geçersiz kayıt";continue;}
            long time=e.optLong("time",0),remaining=Math.max(0,7L*86400000L-Math.max(0,now-time));
            rows[i]=e.optString("ip")+" · "+new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm",java.util.Locale.getDefault()).format(new java.util.Date(time))+" · "+(remaining==0?"7 gün doldu":((remaining+86399999L)/86400000L)+" gün kaldı");
        }
        new AlertDialog.Builder(activity).setTitle("IP ölçüm geçmişi (7 gün takip)").setItems(rows,null).setNeutralButton("Temizle",(d,n)->prefs.edit().remove("measurements").apply()).setNegativeButton("Kapat",null).show();
    }
    private void send(){
        if(port==null||!ready)return;
        measuring=false;measuredIp="";
        try{JSONObject m=new JSONObject(configuration.toString());m.put("revision",++revision);pending=true;lastError="";port.postMessage(m);}catch(Exception ex){applied=false;pending=false;lastError="Proxy ayarı gönderilemedi";}
        changed.run();
    }
    void close(){closed=true;handler.removeCallbacksAndMessages(null);if(port!=null){try{port.disconnect();}catch(Exception ignored){}}if(extension!=null)extension.setMessageDelegate(null,"dre_proxy");}
    void menu(){
        new AlertDialog.Builder(activity).setTitle("Proxy bağlantıları").setItems(new String[]{"Kayıtlı bağlantılar","Yeni bağlantı ekle / düzenle","Proxy devre dışı bırak","Tarayıcı IP ölç","IP ölçüm geçmişi"},(d,i)->{if(i==0)showSaved();else if(i==1)edit();else if(i==2){configuration=new JSONObject();applied=false;send();}else if(i==3)requestMeasurement();else showHistory();}).setNegativeButton("Kapat",null).show();
    }
    private JSONArray saved(){try{return new JSONArray(prefs.getString("profiles","[]"));}catch(Exception e){return new JSONArray();}}
    private void saveProfile(JSONObject c){JSONArray old=saved(),next=new JSONArray();for(int i=0;i<old.length();i++){JSONObject item=old.optJSONObject(i);if(item!=null&&!item.toString().equals(c.toString())&&next.length()<99)next.put(item);}next.put(c);prefs.edit().putString("profiles",next.toString()).apply();}
    private void showSaved(){JSONArray list=saved();if(list.length()==0){Toast.makeText(activity,"Henüz bağlantı kaydı yok",Toast.LENGTH_SHORT).show();return;}String[] labels=new String[list.length()];for(int i=0;i<labels.length;i++){JSONObject c=list.optJSONObject(i);labels[i]=c==null?"Geçersiz kayıt":c.optString("type")+" · "+c.optString("host")+":"+c.optInt("port");}
        new AlertDialog.Builder(activity).setTitle("Kayıtlı bağlantılar").setItems(labels,(d,i)->{JSONObject c=list.optJSONObject(i);if(c==null)return;new AlertDialog.Builder(activity).setTitle(labels[i]).setMessage("Bu bağlantı tüm sekmeler için geçerli olacaktır.").setPositiveButton("Bağlan",(x,y)->{if(!ready){Toast.makeText(activity,"Proxy hazır değil",Toast.LENGTH_SHORT).show();return;}configuration=c;applied=false;send();}).setNeutralButton("Sil",(x,y)->{list.remove(i);prefs.edit().putString("profiles",list.toString()).apply();}).setNegativeButton("İptal",null).show();}).setNegativeButton("Kapat",null).show();
    }
    private void edit(){
        if(!ready){Toast.makeText(activity,"Proxy bileşeni hazır değil",Toast.LENGTH_LONG).show();return;}
        LinearLayout box=new LinearLayout(activity);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(32,8,32,8);
        Spinner type=new Spinner(activity);type.setAdapter(new ArrayAdapter<String>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"HTTP CONNECT","SOCKS5"}));type.setSelection(prefs.getInt("type",0));box.addView(type);
        EditText host=new EditText(activity);host.setSingleLine();host.setHint("Yetkili proxy sunucusu");host.setText(prefs.getString("host",""));box.addView(host);
        EditText portNumber=new EditText(activity);portNumber.setSingleLine();portNumber.setInputType(2);portNumber.setHint("Port");portNumber.setText(prefs.getString("port",""));box.addView(portNumber);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Manuel proxy (deneysel)").setMessage("Yalnızca size ait veya kullanım izniniz olan bağlantıyı girin. Tüm tarayıcı sekmelerini etkiler. IP değişimi ve sızıntı koruması henüz doğrulanmadı; hassas oturumlarda kullanmayın.").setView(box)
            .setPositiveButton("Uygula",null).setNeutralButton("Devre dışı bırak",(d,i)->{configuration=new JSONObject();applied=false;send();}).setNegativeButton("İptal",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{
            try{
                String h=host.getText().toString().trim();int p=Integer.parseInt(portNumber.getText().toString().trim());
                if(h.length()>253||!h.matches("[A-Za-z0-9.-]+")||h.startsWith(".")||h.endsWith(".")||p<1||p>65535)throw new IllegalArgumentException();
                JSONObject c=new JSONObject();c.put("host",h);c.put("port",p);c.put("type",type.getSelectedItemPosition()==0?"http":"socks");configuration=c;saveProfile(c);
                prefs.edit().putString("host",h).putString("port",String.valueOf(p)).putInt("type",type.getSelectedItemPosition()).apply();
                applied=false;send();dialog.dismiss();Toast.makeText(activity,"Proxy ayarı gönderildi. Yeni sekmede çıkış IP adresini kontrol edin.",Toast.LENGTH_LONG).show();
            }catch(Exception ex){host.setError("Geçerli sunucu ve port girin");}
        }));dialog.show();
    }
}
