package tr.com.drebrowser;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.Bundle;
import android.net.Uri;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import org.mozilla.geckoview.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
    private static GeckoRuntime runtime;
    private ExtensionManager extensionManager;
    private ProxyManager proxyManager;
    private final ArrayList<Tab> tabs = new ArrayList<>();
    private Tab active;
    private GeckoView view;
    private LinearLayout root, tabBar, toolbar, navigation;
    private Button tabsButton;
    private boolean fullScreen, pageFullScreen, scrollCollapsed, ipBusy;
    private String publicIp;
    private int lastScrollY;
    private final java.util.concurrent.ExecutorService network = java.util.concurrent.Executors.newSingleThreadExecutor();
    private HorizontalScrollView tabScroll;
    private Boolean compactLayout;
    private boolean destroying;
    private EditText address;
    private Button back, forward;
    private TextView info;
    private ProgressBar progress;
    private android.content.SharedPreferences prefs;
    private final int bg=Color.rgb(17,24,39), fg=Color.WHITE, orange=Color.rgb(251,146,60);
    private static class Tab { final GeckoSession session=new GeckoSession(); String url="about:blank", title="Yeni sekme"; boolean pending=true; boolean back,forward; int progress; }
    @Override public void onCreate(Bundle state){
        super.onCreate(state); prefs=getSharedPreferences("dre",MODE_PRIVATE);
        if(runtime==null) runtime=GeckoRuntime.create(getApplicationContext());
        extensionManager=new ExtensionManager(this,runtime.getWebExtensionController());
        proxyManager=new ProxyManager(this,runtime.getWebExtensionController(),()->{if(!destroying){publicIp=null;updateInfo();}});
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(bg);
        if(android.os.Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(x.left,x.top,x.right,x.bottom);return i;});
        toolbar=new LinearLayout(this);toolbar.setOrientation(LinearLayout.VERTICAL);root.addView(toolbar);
        navigation=row();navigation.setPadding(dp(4),dp(3),dp(4),dp(3));
        back=button("‹",v->{if(active!=null&&active.back)active.session.goBack();});
        back.setContentDescription("Geri");navigation.addView(back,new LinearLayout.LayoutParams(dp(40),dp(48)));
        address=new EditText(this);address.setSingleLine();address.setTextColor(fg);address.setHintTextColor(0xFF9CA3AF);address.setHint("Adres veya arama");address.setTextSize(14);address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setImeOptions(EditorInfo.IME_ACTION_GO);address.setPadding(dp(12),0,dp(8),0);address.setBackground(pill(0xFF253044,20));address.setSelectAllOnFocus(true);
        navigation.addView(address,new LinearLayout.LayoutParams(0,dp(44),1));
        Button reload=button("↻",v->{if(address.hasFocus())navigate();else if(active!=null)active.session.reload();});reload.setContentDescription("Git veya yenile");navigation.addView(reload,new LinearLayout.LayoutParams(dp(42),dp(48)));
        tabsButton=button("1",v->showTabs());tabsButton.setContentDescription("Sekmeler");navigation.addView(tabsButton,new LinearLayout.LayoutParams(dp(42),dp(48)));
        Button more=button("⋮",v->menu());more.setContentDescription("Tarayıcı menüsü");navigation.addView(more,new LinearLayout.LayoutParams(dp(40),dp(48)));
        toolbar.addView(navigation);
        forward=button("İleri",v->{if(active!=null&&active.forward)active.session.goForward();});
        info=new TextView(this);info.setTextColor(orange);info.setTextSize(12);info.setPadding(dp(12),dp(4),dp(12),dp(7));info.setMinHeight(dp(32));info.setGravity(Gravity.CENTER_VERTICAL);info.setOnClickListener(v->checkIp());toolbar.addView(info);
        tabScroll=new HorizontalScrollView(this);tabScroll.setHorizontalScrollBarEnabled(false);tabBar=row();tabScroll.addView(tabBar);toolbar.addView(tabScroll);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateLayout(r-l-v.getPaddingLeft()-v.getPaddingRight()));
        updateLayout(getResources().getDisplayMetrics().widthPixels);
        address.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_GO){navigate();return true;}return false;});
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);toolbar.addView(progress,new LinearLayout.LayoutParams(-1,dp(2)));
        view=new GeckoView(this);root.addView(view,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);restoreTabs(state);
    }
    private void updateLayout(int widthPx){
        if(widthPx<=0)return;
        compactLayout=TabState.compact(Math.round(widthPx/getResources().getDisplayMetrics().density));
        updateChrome();
    }
    private android.graphics.drawable.GradientDrawable pill(int color,int radius){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private void updateChrome(){
        if(toolbar==null)return;
        toolbar.setVisibility(fullScreen||pageFullScreen?View.GONE:View.VISIBLE);
        info.setVisibility(scrollCollapsed?View.GONE:View.VISIBLE);
        tabScroll.setVisibility(Boolean.TRUE.equals(compactLayout)||scrollCollapsed?View.GONE:View.VISIBLE);
    }
    private void setFullscreen(boolean value){
        fullScreen=value;
        updateChrome();
        if(value)toast("Araç çubuğunu geri getirmek için geri tuşuna basın.");
    }
    private void showTabs(){
        String[] labels=new String[tabs.size()+1];
        for(int i=0;i<tabs.size();i++){Tab t=tabs.get(i);labels[i]=(t==active?"● ":"")+t.title;}
        labels[tabs.size()]="+ Yeni sekme";
        new AlertDialog.Builder(this).setTitle("Sekmeler · "+tabs.size()).setItems(labels,(d,i)->{
            if(i==tabs.size())newTab("about:blank");else if(i<tabs.size())select(tabs.get(i));
        }).setNeutralButton("Seçili sekmeyi kapat",(d,i)->{if(active!=null)close(active);}).setNegativeButton("Kapat",null).show();
    }
    private void updateInfo(){
        if(info==null)return;
        info.setText((publicIp==null?"IP kontrolü":("Ağ IP: "+publicIp))+"  ·  "+(proxyManager==null?"Normal ağ":proxyManager.status()));
        if(tabsButton!=null){tabsButton.setText(String.valueOf(tabs.size()));tabsButton.setContentDescription("Sekmeler: "+tabs.size());}
    }
    private void restoreTabs(Bundle state){
        TabState snapshot=new TabState(state==null?null:state.getStringArrayList("tabUrls"),state==null?0:state.getInt("selectedTab",0));
        for(String url:snapshot.urls){Tab t=createTab();t.url=url; if(!TabState.BLANK.equals(url))t.title=url;}
        select(tabs.get(snapshot.selected));
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        ArrayList<String> urls=new ArrayList<>();for(Tab t:tabs)urls.add(t.url);
        TabState snapshot=new TabState(urls,tabs.indexOf(active));
        out.putStringArrayList("tabUrls",new ArrayList<>(snapshot.urls));out.putInt("selectedTab",snapshot.selected);
    }
    private void checkIp(){
        if(ipBusy){toast("IP kontrolü devam ediyor");return;}
        new AlertDialog.Builder(this).setTitle("Genel ağ IP adresi").setMessage("ipify hizmeti telefonun mevcut ağ çıkış IP adresini görür. Sonuç tarayıcıya özel proxy ölçümü değildir; IP değiştirilmez.")
            .setPositiveButton("Kontrol et",(dialog,n)->measureIp())
            .setNeutralButton("VPN ayarları",(dialog,n)->openVpnSettings())
            .setNegativeButton("İptal",null).show();
    }
    private void openVpnSettings(){
        try{startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS));}catch(Exception e){toast("VPN ayarları açılamadı.");}
    }
    private void measureIp(){
        if(ipBusy||destroying)return;
        ipBusy=true;info.setText("Ağ IP kontrol ediliyor…");
        network.execute(()->{
            String result=null;
            javax.net.ssl.HttpsURLConnection connection=null;
            try{
                connection=(javax.net.ssl.HttpsURLConnection)new java.net.URL("https://api64.ipify.org/?format=json").openConnection();
                connection.setConnectTimeout(10000);connection.setReadTimeout(10000);connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);
                if(connection.getResponseCode()!=200)throw new java.io.IOException("HTTP error");
                try(java.io.InputStream input=connection.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                    byte[] buf=new byte[256];int n;while((n=input.read(buf))!=-1){if(out.size()+n>2048)throw new java.io.IOException("Oversize");out.write(buf,0,n);}
                    String ip=new JSONObject(out.toString("UTF-8")).getString("ip");
                    if(ip.length()<=45&&ip.matches("[0-9a-fA-F:.]+")&&(ip.contains(".")||ip.contains(":")))result=ip;
                }
            }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
            final String measured=result;
            runOnUiThread(()->{if(destroying)return;ipBusy=false;publicIp=measured;updateInfo();if(measured==null)toast("IP kontrolü başarısız");});
        });
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private Button button(String text,View.OnClickListener listener){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(40));b.setMinimumHeight(dp(40));b.setTextColor(fg);b.setTextSize(15);b.setBackground(pill(0xFF1D293B,14));b.setPadding(dp(6),0,dp(6),0);b.setOnClickListener(listener);return b;}
    private boolean web(String u){return u!=null&&u.matches("(?i)^https?://.*");}
    private void navigate(){try{String s=address.getText().toString().trim();if(s.isEmpty())return;String u;if(s.equals("about:blank"))u=s;else if(s.matches("(?i)^https?://.*"))u=s;else if(s.matches("(?i)^(localhost(:[0-9]+)?|[^\\s/:]+\\.[^\\s/:]+)([/?#].*)?$"))u="https://"+s;else if(s.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*"))throw new IllegalArgumentException("Desteklenmeyen adres");else u="https://www.google.com/search?q="+Uri.encode(s);if(web(u)){Uri parsed=Uri.parse(u);if(parsed.getHost()==null||parsed.getUserInfo()!=null)throw new IllegalArgumentException("Geçersiz adres");}active.session.loadUri(u);address.clearFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);}catch(Exception e){toast(e.getMessage());}}
    private Tab createTab(){Tab t=new Tab();tabs.add(t);
        t.session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
            @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){t.url=url==null?"about:blank":url;if(!destroying&&t==active&&!address.hasFocus())address.setText(t.url);if(!destroying&&tabs.contains(t)&&web(t.url))record("history",t.url);}
            @Override public void onCanGoBack(GeckoSession s,boolean can){t.back=can;if(!destroying&&t==active)back.setEnabled(can);}
            @Override public void onCanGoForward(GeckoSession s,boolean can){t.forward=can;if(!destroying&&t==active)forward.setEnabled(can);}
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri){toast("Yeni pencere desteği bu prototipte kapalı.");return GeckoResult.fromValue(null);}
        });
        t.session.setContentDelegate(new GeckoSession.ContentDelegate(){@Override public void onTitleChange(GeckoSession s,String title){if(destroying||!tabs.contains(t))return;t.title=title==null||title.isEmpty()?"Yeni sekme":title;renderTabs();}
            @Override public void onFullScreen(GeckoSession s,boolean enabled){if(!destroying&&t==active){pageFullScreen=enabled;updateChrome();}}
        });
        t.session.setScrollDelegate(new GeckoSession.ScrollDelegate(){
            @Override public void onScrollChanged(GeckoSession session,int x,int y){
                if(destroying||active!=t||address.hasFocus())return;
                int delta=y-lastScrollY;
                if(y<=dp(8)||delta<-dp(12)){if(scrollCollapsed){scrollCollapsed=false;updateChrome();}}
                else if(delta>dp(12)&&!scrollCollapsed){scrollCollapsed=true;updateChrome();}
                if(Math.abs(delta)>dp(12)||y<=dp(8))lastScrollY=y;
            }
        });
        t.session.setProgressDelegate(new GeckoSession.ProgressDelegate(){@Override public void onProgressChange(GeckoSession s,int value){t.progress=value;if(!destroying&&t==active)progress.setProgress(value);}});
        return t;
    }
    private void newTab(String url){if(tabs.size()>=TabState.MAX_TABS){toast("24 sekme açık. Yeni sekme için birini kapatın.");return;}Tab t=createTab();t.url=TabState.safeUrl(url);select(t);}
    private void select(Tab t){if(active!=t){if(active!=null){if(pageFullScreen)active.session.exitFullScreen();view.releaseSession();active.session.setActive(false);}pageFullScreen=false;scrollCollapsed=false;lastScrollY=0;active=t;if(!t.session.isOpen())t.session.open(runtime);view.setSession(t.session);t.session.setActive(true);if(t.pending){t.pending=false;t.session.loadUri(t.url);}}updateChrome();updateInfo();address.clearFocus();address.setText(t.url);back.setEnabled(t.back);forward.setEnabled(t.forward);progress.setProgress(t.progress);renderTabs();}
    private void close(Tab t){int i=tabs.indexOf(t);if(i<0)return;boolean wasActive=t==active;if(wasActive){view.releaseSession();active=null;}tabs.remove(t);if(t.session.isOpen())t.session.close();if(tabs.isEmpty())newTab("about:blank");else if(wasActive)select(tabs.get(Math.max(0,i-1)));else renderTabs();}
    private void renderTabs(){
        if(destroying)return;updateInfo();tabBar.removeAllViews();Button selectedButton=null;
        for(Tab t:tabs){String label=t.title.length()>18?t.title.substring(0,18)+"…":t.title;
            Button b=button(label,v->select(t));b.setContentDescription("Sekme: "+t.title);
            if(t==active){b.setTextColor(orange);selectedButton=b;}tabBar.addView(b,new LinearLayout.LayoutParams(-2,dp(40)));
            Button closeButton=button("×",v->close(t));closeButton.setContentDescription("Sekmeyi kapat: "+t.title);tabBar.addView(closeButton,new LinearLayout.LayoutParams(dp(40),dp(40)));
        }
        tabBar.addView(button("+",v->newTab("about:blank")));
        if(selectedButton!=null){final Button target=selectedButton;tabScroll.post(()->{if(!destroying&&target.getParent()==tabBar)tabScroll.smoothScrollTo(target.getLeft(),0);});}
    }
    private ArrayList<String> entries(String key){ArrayList<String> list=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString(key,"[]"));for(int i=0;i<a.length();i++)list.add(a.getString(i));}catch(JSONException ignored){}return list;}
    private void record(String key,String value){ArrayList<String> list=entries(key);list.remove(value);list.add(0,value);if(list.size()>200)list.subList(200,list.size()).clear();prefs.edit().putString(key,new JSONArray(list).toString()).apply();}
    private void showEntries(String key,String title){ArrayList<String> list=entries(key);new AlertDialog.Builder(this).setTitle(title).setItems(list.toArray(new String[0]),(d,n)->newTab(list.get(n))).setNeutralButton("Temizle",(d,n)->prefs.edit().remove(key).apply()).setNegativeButton("Kapat",null).show();}
    private void menu(){String[] options={"Yeni sekme","Sekmeler","İleri","IP kontrolü","Bağlantı ayarları","Eklentiler","Yer imi ekle","Yer imleri","Geçmiş","Tam ekran","Sürüm bilgisi"};
        new AlertDialog.Builder(this).setTitle("DreBrowser").setItems(options,(d,i)->{switch(i){
            case 0:newTab("about:blank");break;case 1:showTabs();break;case 2:if(active!=null&&active.forward)active.session.goForward();break;
            case 3:checkIp();break;case 4:settings();break;case 5:extensionManager.menu();break;
            case 6:if(active!=null&&web(active.url)){record("bookmarks",active.url);toast("Yer imi eklendi");}break;
            case 7:showEntries("bookmarks","Yer imleri");break;case 8:showEntries("history","Geçmiş");break;case 9:setFullscreen(true);break;
            case 10:new AlertDialog.Builder(this).setTitle("DreBrowser v1.0-rc5").setMessage("Deneysel tarayıcı. Kayıtlı manuel proxy bağlantıları, tarayıcı IP ölçümü, IP geçmişi ve imzalı ZIP/XPI desteği. Otomatik IP ataması, ücretsiz IP havuzları ve sızıntı koruması henüz yok.").setPositiveButton("Tamam",null).show();break;
        }}).show();
    }
    private void settings(){
        new AlertDialog.Builder(this).setTitle("Bağlantı ayarları").setItems(new String[]{"Manuel HTTP / SOCKS5 proxy","Android VPN ayarları","Genel ağ IP kontrolü","Tarayıcı çıkış IP kontrolü"},(d,i)->{
            if(i==0)proxyManager.menu();else if(i==1)openVpnSettings();else if(i==2)checkIp();else proxyManager.requestMeasurement();
        }).setNegativeButton("Kapat",null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==ExtensionManager.PICK_EXTENSION&&result==RESULT_OK&&data!=null&&extensionManager!=null)extensionManager.selectedFile(data.getData());
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onBackPressed(){if(pageFullScreen&&active!=null){active.session.exitFullScreen();pageFullScreen=false;updateChrome();}else if(fullScreen)setFullscreen(false);else if(scrollCollapsed){scrollCollapsed=false;updateChrome();}else if(active!=null&&active.back)active.session.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){destroying=true;network.shutdownNow();if(proxyManager!=null)proxyManager.close();if(extensionManager!=null)extensionManager.close();if(view!=null&&active!=null)view.releaseSession();active=null;ArrayList<Tab> closing=new ArrayList<>(tabs);tabs.clear();for(Tab t:closing)if(t.session.isOpen())t.session.close();super.onDestroy();}
}
