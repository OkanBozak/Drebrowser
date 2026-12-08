package tr.com.drebrowser;
import java.util.*;
public final class TabStateTest {
    private static int count;
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);count++;System.out.println("PASS: "+name);}
    public static void main(String[] args){
        check(new TabState(null,0).urls.equals(List.of("about:blank")),"empty snapshot");
        check(new TabState(List.of(),99).selected==0,"empty selection");
        check(new TabState(List.of("https://example.com","http://example.org"),1).selected==1,"selected tab");
        check(new TabState(List.of("https://example.com"),-9).selected==0,"negative selection");
        check(new TabState(List.of("https://example.com"),9).selected==0,"selection clamped");
        check(new TabState(Collections.nCopies(40,"about:blank"),39).urls.size()==24,"tab cap");
        check(new TabState(Collections.nCopies(40,"about:blank"),39).selected==23,"cap selection");
        check(TabState.safeUrl("javascript:alert(1)").equals("about:blank"),"script scheme rejected");
        check(TabState.safeUrl("file:///etc/passwd").equals("about:blank"),"file scheme rejected");
        check(TabState.safeUrl("https://user:secret@example.org").equals("about:blank"),"credentials rejected");
        check(TabState.safeUrl("https://example.org/"+"x".repeat(2048)).equals("about:blank"),"oversize URL rejected");
        check(TabState.safeUrl(null).equals("about:blank"),"null URL");
        check(TabState.safeUrl("https://").equals("about:blank"),"malformed URL");
        check(TabState.safeUrl("https://example.org/path?q=a#b").equals("https://example.org/path?q=a#b"),"web URL preserved");
        check(TabState.compact(599)&&!TabState.compact(600),"responsive width boundary");
        ArrayList<String> src=new ArrayList<>(List.of("https://example.com"));TabState snapshot=new TabState(src,0);src.clear();check(snapshot.urls.size()==1,"snapshot independent");
        System.out.println("Android pure-Java tests: "+count+"/"+count+" passed");
    }
}
