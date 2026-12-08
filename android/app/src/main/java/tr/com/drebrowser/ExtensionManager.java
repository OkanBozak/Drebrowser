package tr.com.drebrowser;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;
import org.mozilla.geckoview.*;
import java.util.List;

/** Experimental GeckoView UI. Mozilla verifies XPI signatures; no signature bypass. */
final class ExtensionManager {
    private final Activity activity;
    private final WebExtensionController controller;
    private boolean closed, busy, installing;
    static final int PICK_EXTENSION=712;
    private final java.util.concurrent.ExecutorService io=java.util.concurrent.Executors.newSingleThreadExecutor();
    private AlertDialog permissionDialog;
    ExtensionManager(Activity activity,WebExtensionController controller){
        this.activity=activity;this.controller=controller;
        controller.setPromptDelegate(new WebExtensionController.PromptDelegate(){
            @Override public GeckoResult<WebExtension.PermissionPromptResponse> onInstallPromptRequest(WebExtension extension,String[] permissions,String[] origins,String[] data){
                GeckoResult<WebExtension.PermissionPromptResponse> result=new GeckoResult<>();
                if(!alive() || !installing || permissionDialog!=null){result.complete(response(false));return result;}
                final boolean[] resolved={false};
                java.util.function.Consumer<Boolean> answer=allow->{if(!resolved[0]){resolved[0]=true;result.complete(response(allow));}};
                permissionDialog=new AlertDialog.Builder(activity).setTitle("Eklenti izinleri")
                    .setMessage(name(extension)+"\n\nİzinler:\n"+ExtensionPolicy.summarize(permissions)+"\n\nSiteler:\n"+ExtensionPolicy.summarize(origins)+"\n\nVeri toplama:\n"+ExtensionPolicy.summarize(data)+"\n\nYalnızca güvendiğiniz eklentileri yükleyin. Özel mod ve isteğe bağlı teknik veri izni verilmez.")
                    .setPositiveButton("Onayla",(d,w)->answer.accept(true))
                    .setNegativeButton("Reddet",(d,w)->answer.accept(false))
                    .setOnCancelListener(d->answer.accept(false)).create();
                permissionDialog.setOnDismissListener(d->{answer.accept(false);permissionDialog=null;});
                permissionDialog.show();return result;
            }
            @Override public GeckoResult<AllowOrDeny> onOptionalPrompt(WebExtension ext,String[] p,String[] o,String[] d){return GeckoResult.fromValue(AllowOrDeny.DENY);}
            @Override public GeckoResult<AllowOrDeny> onUpdatePrompt(WebExtension ext,String[] p,String[] o,String[] d){return GeckoResult.fromValue(AllowOrDeny.DENY);}
        });
    }
    private static WebExtension.PermissionPromptResponse response(boolean allow){return new WebExtension.PermissionPromptResponse(allow,false,false);}
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    private void message(String text){if(alive())Toast.makeText(activity,text,Toast.LENGTH_LONG).show();}
    private static String name(WebExtension e){return e.metaData!=null&&e.metaData.name!=null?e.metaData.name:e.id;}
    void close(){closed=true;io.shutdownNow();if(permissionDialog!=null)permissionDialog.dismiss();}
    void menu(){if(!alive())return;if(busy){message("İşlem devam ediyor");return;}
        new AlertDialog.Builder(activity).setTitle("Eklentiler (deneysel)").setItems(new String[]{"Yüklü eklentiler","Mozilla XPI bağlantısından yükle","ZIP / XPI dosyasından yükle"},(d,i)->{if(i==0)list();else if(i==1)askUrl();else pickFile();}).setNegativeButton("Kapat",null).show();
    }
    private void pickFile(){
        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        try{activity.startActivityForResult(intent,PICK_EXTENSION);}catch(Exception e){message("Dosya seçici açılamadı");}
    }
    void selectedFile(android.net.Uri uri){
        if(uri==null||busy||!alive())return;busy=true;
        io.execute(()->{
            java.io.File file=null;
            try{
                file=ExtensionArchive.prepare(activity.getContentResolver(),uri,activity.getCacheDir());
                final java.io.File pkg=file;
                activity.runOnUiThread(()->{
                    if(!alive()){pkg.delete();return;}
                    installing=true;
                    try{controller.install(pkg.toURI().toString()).accept(
                        value->{pkg.delete();busy=false;installing=false;message("Eklenti yüklendi");},
                        error->{pkg.delete();busy=false;installing=false;message("Kurulum başarısız: "+error.getClass().getSimpleName()+". İmzalı ve uyumlu Firefox XPI paketi kullanın.");});}
                    catch(Exception error){pkg.delete();busy=false;installing=false;message("Eklenti yüklenemedi");}
                });
            }catch(Exception error){if(file!=null)file.delete();activity.runOnUiThread(()->{busy=false;installing=false;message("Geçersiz ZIP/XPI: "+error.getMessage());});}
        });
    }
    private void askUrl(){EditText input=new EditText(activity);input.setSingleLine(true);input.setHint("https://addons.mozilla.org/firefox/downloads/file/…");
        AlertDialog d=new AlertDialog.Builder(activity).setTitle("İmzalı XPI yükle").setMessage("Mozilla Add-ons doğrudan XPI indirme adresini yapıştırın. İmza ve manifest GeckoView tarafından kontrol edilir.").setView(input).setPositiveButton("Yükle",null).setNegativeButton("İptal",null).create();
        d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String url;try{url=ExtensionPolicy.signedDownload(input.getText().toString());}catch(IllegalArgumentException e){input.setError(e.getMessage());return;}d.dismiss();busy=true;installing=true;watch(controller.install(url),"Eklenti yüklendi");}));d.show();
    }
    private void list(){busy=true;controller.list().accept(items->{busy=false;if(!alive())return;showList(items);},error->{busy=false;message("Eklentiler okunamadı");});}
    private void showList(List<WebExtension> items){if(items!=null){items=new java.util.ArrayList<>(items);items.removeIf(e->"proxy@drebrowser.local".equals(e.id));}showUserList(items);}
    private void showUserList(List<WebExtension> items){if(items==null||items.isEmpty()){message("Yüklü eklenti yok");return;}
        String[] labels=new String[items.size()];for(int i=0;i<labels.length;i++){WebExtension e=items.get(i);labels[i]=name(e)+(e.metaData==null?"":" · "+e.metaData.version+(e.metaData.enabled?" · Açık":" · Kapalı"));}
        new AlertDialog.Builder(activity).setTitle("Yüklü eklentiler").setItems(labels,(d,i)->details(items.get(i))).setNegativeButton("Kapat",null).show();
    }
    private void details(WebExtension e){if(e.metaData==null){message("Eklenti bilgisi kullanılamıyor");return;}boolean enabled=e.metaData.enabled;
        new AlertDialog.Builder(activity).setTitle(name(e)).setItems(new String[]{enabled?"Devre dışı bırak":"Etkinleştir","Kaldır"},(d,i)->{if(i==0){busy=true;watch(enabled?controller.disable(e,WebExtensionController.EnableSource.USER):controller.enable(e,WebExtensionController.EnableSource.USER),"Eklenti durumu güncellendi");}else new AlertDialog.Builder(activity).setTitle("Eklenti kaldırılsın mı?").setMessage(name(e)).setPositiveButton("Kaldır",(x,w)->{busy=true;watch(controller.uninstall(e),"Eklenti kaldırıldı");}).setNegativeButton("İptal",null).show();}).setNegativeButton("Kapat",null).show();
    }
    private <T> void watch(GeckoResult<T> result,String success){result.accept(value->{busy=false;installing=false;message(success);},error->{busy=false;installing=false;message("Eklenti işlemi tamamlanamadı: "+error.getClass().getSimpleName());});}
}
