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
    private final ArrayList<Tab> tabs = new ArrayList<>();
    private Tab active;
    private GeckoView view;
    private LinearLayout root, tabBar, navigation, navigationButtons, addressRow;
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
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(bg);
        if(android.os.Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(x.left,x.top,x.right,x.bottom);return i;});
        LinearLayout heading=row();TextView name=new TextView(this);name.setText("DreBrowser  ·  v1.0-rc1");name.setTextColor(orange);name.setTextSize(18);heading.addView(name,new LinearLayout.LayoutParams(0,dp(44),1));name.setGravity(Gravity.CENTER_VERTICAL);heading.addView(button("IP",v->checkIp()));heading.addView(button("⋮",v->menu()));root.addView(heading);
        info=new TextView(this);info.setText("Mevcut ağ bağlantısı — IP değiştirme etkin değil");info.setTextColor(orange);info.setTextSize(12);info.setPadding(dp(8),dp(3),dp(8),dp(3));root.addView(info);
        tabScroll=new HorizontalScrollView(this);tabScroll.setHorizontalScrollBarEnabled(false);tabBar=row();tabScroll.addView(tabBar);root.addView(tabScroll);
        navigation=row();navigationButtons=row();addressRow=row();back=button("←",v->{if(active!=null&&active.back)active.session.goBack();});forward=button("→",v->{if(active!=null&&active.forward)active.session.goForward();});navigationButtons.addView(back);navigationButtons.addView(forward);navigationButtons.addView(button("↻",v->{if(active!=null)active.session.reload();}));navigationButtons.addView(button("+",v->newTab("about:blank")));
        address=new EditText(this);address.setSingleLine();address.setTextColor(fg);address.setHint("Adres veya arama");address.setTextSize(14);address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setImeOptions(EditorInfo.IME_ACTION_GO);addressRow.addView(address,new LinearLayout.LayoutParams(0,dp(48),1));addressRow.addView(button("Git",v->navigate()));navigation.addView(navigationButtons);navigation.addView(addressRow);root.addView(navigation);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateLayout(r-l-v.getPaddingLeft()-v.getPaddingRight()));
        updateLayout(getResources().getDisplayMetrics().widthPixels);
        address.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_GO){navigate();return true;}return false;});
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);root.addView(progress,new LinearLayout.LayoutParams(-1,dp(3)));
        view=new GeckoView(this);root.addView(view,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);restoreTabs(state);
    }
    private void updateLayout(int widthPx){
        if(widthPx<=0)return;
        boolean small=TabState.compact(Math.round(widthPx/getResources().getDisplayMetrics().density));
        if(compactLayout!=null && compactLayout==small)return;
        compactLayout=small;
        navigation.setOrientation(small?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        navigationButtons.setLayoutParams(new LinearLayout.LayoutParams(small?-1:-2,-2));
        addressRow.setLayoutParams(small?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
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
    private void checkIp(){new AlertDialog.Builder(this).setTitle("Çıkış IP kontrolü").setMessage("Yeni sekmede ipify hizmeti açılır. Hizmet mevcut çıkış IP adresinizi görür. Bu işlem IP adresinizi değiştirmez.").setPositiveButton("IP göster",(d,n)->newTab("https://api64.ipify.org/?format=json")).setNegativeButton("İptal",null).show();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private Button button(String text,View.OnClickListener listener){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setMinWidth(dp(40));b.setMinimumWidth(dp(40));b.setPadding(dp(7),0,dp(7),0);b.setOnClickListener(listener);return b;}
    private boolean web(String u){return u!=null&&u.matches("(?i)^https?://.*");}
    private void navigate(){try{String s=address.getText().toString().trim();if(s.isEmpty())return;String u;if(s.equals("about:blank"))u=s;else if(s.matches("(?i)^https?://.*"))u=s;else if(s.matches("(?i)^(localhost(:[0-9]+)?|[^\\s/:]+\\.[^\\s/:]+)([/?#].*)?$"))u="https://"+s;else if(s.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*"))throw new IllegalArgumentException("Desteklenmeyen adres");else u="https://www.google.com/search?q="+Uri.encode(s);if(web(u)){Uri parsed=Uri.parse(u);if(parsed.getHost()==null||parsed.getUserInfo()!=null)throw new IllegalArgumentException("Geçersiz adres");}active.session.loadUri(u);address.clearFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);}catch(Exception e){toast(e.getMessage());}}
    private Tab createTab(){Tab t=new Tab();tabs.add(t);
        t.session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
            @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){t.url=url==null?"about:blank":url;if(!destroying&&t==active&&!address.hasFocus())address.setText(t.url);if(!destroying&&tabs.contains(t)&&web(t.url))record("history",t.url);}
            @Override public void onCanGoBack(GeckoSession s,boolean can){t.back=can;if(!destroying&&t==active)back.setEnabled(can);}
            @Override public void onCanGoForward(GeckoSession s,boolean can){t.forward=can;if(!destroying&&t==active)forward.setEnabled(can);}
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri){toast("Yeni pencere desteği bu prototipte kapalı.");return GeckoResult.fromValue(null);}
        });
        t.session.setContentDelegate(new GeckoSession.ContentDelegate(){@Override public void onTitleChange(GeckoSession s,String title){if(destroying||!tabs.contains(t))return;t.title=title==null||title.isEmpty()?"Yeni sekme":title;renderTabs();}});
        t.session.setProgressDelegate(new GeckoSession.ProgressDelegate(){@Override public void onProgressChange(GeckoSession s,int value){t.progress=value;if(!destroying&&t==active)progress.setProgress(value);}});
        return t;
    }
    private void newTab(String url){if(tabs.size()>=TabState.MAX_TABS){toast("24 sekme açık. Yeni sekme için birini kapatın.");return;}Tab t=createTab();t.url=TabState.safeUrl(url);select(t);}
    private void select(Tab t){if(active!=t){if(active!=null)view.releaseSession();active=t;if(!t.session.isOpen())t.session.open(runtime);view.setSession(t.session);if(t.pending){t.pending=false;t.session.loadUri(t.url);}}info.setText("Seçili sekme "+(tabs.indexOf(t)+1)+" / "+tabs.size()+" — normal ağ; proxy etkin değil");address.clearFocus();address.setText(t.url);back.setEnabled(t.back);forward.setEnabled(t.forward);progress.setProgress(t.progress);renderTabs();}
    private void close(Tab t){int i=tabs.indexOf(t);if(i<0)return;boolean wasActive=t==active;if(wasActive){view.releaseSession();active=null;}tabs.remove(t);if(t.session.isOpen())t.session.close();if(tabs.isEmpty())newTab("about:blank");else if(wasActive)select(tabs.get(Math.max(0,i-1)));else renderTabs();}
    private void renderTabs(){
        if(destroying)return;tabBar.removeAllViews();Button selectedButton=null;
        for(Tab t:tabs){String label=t.title.length()>18?t.title.substring(0,18)+"…":t.title;
            Button b=button(label,v->select(t));b.setContentDescription("Sekme: "+t.title);
            if(t==active){b.setTextColor(orange);selectedButton=b;}tabBar.addView(b);
            Button closeButton=button("×",v->close(t));closeButton.setContentDescription("Sekmeyi kapat: "+t.title);tabBar.addView(closeButton);
        }
        tabBar.addView(button("+",v->newTab("about:blank")));
        if(selectedButton!=null){final Button target=selectedButton;tabScroll.post(()->{if(!destroying&&target.getParent()==tabBar)tabScroll.smoothScrollTo(target.getLeft(),0);});}
    }
    private ArrayList<String> entries(String key){ArrayList<String> list=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString(key,"[]"));for(int i=0;i<a.length();i++)list.add(a.getString(i));}catch(JSONException ignored){}return list;}
    private void record(String key,String value){ArrayList<String> list=entries(key);list.remove(value);list.add(0,value);if(list.size()>200)list.subList(200,list.size()).clear();prefs.edit().putString(key,new JSONArray(list).toString()).apply();}
    private void showEntries(String key,String title){ArrayList<String> list=entries(key);new AlertDialog.Builder(this).setTitle(title).setItems(list.toArray(new String[0]),(d,n)->newTab(list.get(n))).setNeutralButton("Temizle",(d,n)->prefs.edit().remove(key).apply()).setNegativeButton("Kapat",null).show();}
    private void menu(){String[] options={"Yeni sekme","Yer imi ekle","Yer imleri","Geçmiş","Bağlantı ayarları","Eklentiler","Sürüm bilgisi"};new AlertDialog.Builder(this).setTitle("DreBrowser").setItems(options,(d,i)->{switch(i){case 0:newTab("about:blank");break;case 1:if(web(active.url)){record("bookmarks",active.url);toast("Yer imi eklendi");}break;case 2:showEntries("bookmarks","Yer imleri");break;case 3:showEntries("history","Geçmiş");break;case 4:settings();break;case 5:extensionManager.menu();break;case 6:toast("v1.0-rc1 — güvenlik testleri tamamlanmadı; IP motoru etkin değil");}}).show();}
    private void settings(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(20),dp(8),dp(20),dp(8));TextView title=new TextView(this);title.setText("Gelecek sürüm için hedef ayarlar. Şu anda ağ trafiğini değiştirmez.");l.addView(title);EditText days=new EditText(this);days.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);days.setHint("IP bekleme süresi (gün)");days.setText(String.valueOf(prefs.getInt("days",7)));l.addView(days);CheckBox unique=new CheckBox(this);unique.setText("Her sekmeye bağımsız IP");unique.setChecked(prefs.getBoolean("unique",true));l.addView(unique);CheckBox auto=new CheckBox(this);auto.setText("Otomatik IP değişimi");auto.setChecked(prefs.getBoolean("auto",false));l.addView(auto);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Bağlantı ayarları").setView(l).setPositiveButton("Kaydet",null).setNegativeButton("İptal",null).create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{try{int n=Integer.parseInt(days.getText().toString());if(n<1||n>365)throw new Exception();prefs.edit().putInt("days",n).putBoolean("unique",unique.isChecked()).putBoolean("auto",auto.isChecked()).apply();dialog.dismiss();toast("Hedef ayarlar kaydedildi");}catch(Exception ex){days.setError("1–365 gün girin");}}));dialog.show();}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onBackPressed(){if(active!=null&&active.back)active.session.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){destroying=true;if(extensionManager!=null)extensionManager.close();if(view!=null&&active!=null)view.releaseSession();active=null;ArrayList<Tab> closing=new ArrayList<>(tabs);tabs.clear();for(Tab t:closing)if(t.session.isOpen())t.session.close();super.onDestroy();}
}
