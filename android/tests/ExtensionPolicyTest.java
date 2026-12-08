package tr.com.drebrowser;
public final class ExtensionPolicyTest {
    static int count=0;
    static void yes(boolean b){if(!b)throw new AssertionError("test "+(count+1));count++;}
    static void reject(String s){try{ExtensionPolicy.signedDownload(s);throw new AssertionError("accepted "+s);}catch(IllegalArgumentException expected){count++;}}
    public static void main(String[] args){
        String valid="https://addons.mozilla.org/firefox/downloads/file/123/example-1.0.xpi";
        yes(valid.equals(ExtensionPolicy.signedDownload(valid)));
        yes((valid+"?src=search").equals(ExtensionPolicy.signedDownload(valid+"?src=search")));
        reject(null);reject("");reject(valid.replace("https:","http:"));reject(valid.replace("addons.mozilla.org","addons.mozilla.org.example.com"));reject(valid.replace("addons.mozilla.org","user@addons.mozilla.org"));reject(valid.replace("addons.mozilla.org","addons.mozilla.org:8443"));reject(valid+"#fragment");reject(valid.replace("123/","123/../"));reject(valid.replace(".xpi",".zip"));reject("file:///tmp/addon.xpi");reject(valid.replace("example-1.0","%2e%2e"));
        yes("Yok".equals(ExtensionPolicy.summarize(new String[0])));yes("tabs\nstorage".equals(ExtensionPolicy.summarize(new String[]{"tabs","storage"})));
        System.out.println("ExtensionPolicy: "+count+" checks passed");
    }
}
