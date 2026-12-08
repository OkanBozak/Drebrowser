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
    private boolean ready,closed,applied;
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
                    if(closed)return;port=p;ready=false;applied=false;
                    p.setDelegate(new WebExtension.PortDelegate(){
                        @Override public void onPortMessage(Object message,WebExtension.Port source){
                            if(closed||source!=port||!(message instanceof JSONObject))return;
                            JSONObject m=(JSONObject)message;
                            if("ready".equals(m.optString("type"))){ready=true;send();}
                            else if("ack".equals(m.optString("type"))&&m.optLong("revision",-1)==revision){applied=m.optBoolean("active");changed.run();}
                        }
                        @Override public void onDisconnect(WebExtension.Port source){if(source==port){port=null;ready=false;applied=false;changed.run();}}
                    });
                    changed.run();
                }
            },"dre_proxy");
        },error->{if(!closed){ready=false;changed.run();}});
    }
    String status(){return applied?"Proxy seçildi (doğrulanmadı)":ready?"Normal ağ":"Proxy hazır değil";}
    private void send(){
        if(port==null||!ready)return;
        try{JSONObject m=new JSONObject(configuration.toString());m.put("revision",++revision);port.postMessage(m);}catch(Exception ex){applied=false;}
        changed.run();
    }
    void close(){closed=true;if(extension!=null)extension.setMessageDelegate(null,"dre_proxy");}
    void menu(){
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
                JSONObject c=new JSONObject();c.put("host",h);c.put("port",p);c.put("type",type.getSelectedItemPosition()==0?"http":"socks");configuration=c;
                prefs.edit().putString("host",h).putString("port",String.valueOf(p)).putInt("type",type.getSelectedItemPosition()).apply();
                applied=false;send();dialog.dismiss();Toast.makeText(activity,"Proxy ayarı gönderildi. Yeni sekmede çıkış IP adresini kontrol edin.",Toast.LENGTH_LONG).show();
            }catch(Exception ex){host.setError("Geçerli sunucu ve port girin");}
        }));dialog.show();
    }
}
