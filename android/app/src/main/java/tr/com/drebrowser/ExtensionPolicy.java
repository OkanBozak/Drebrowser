package tr.com.drebrowser;

import java.net.URI;

/** Only explicit HTTPS XPI download URLs from Mozilla Add-ons are accepted. */
final class ExtensionPolicy {
    private ExtensionPolicy() {}
    static String signedDownload(String input) {
        if(input==null || input.length()>2048) throw new IllegalArgumentException("Geçersiz bağlantı");
        try {
            URI uri=new URI(input.trim());
            String host=uri.getHost(), path=uri.getRawPath();
            if(!"https".equalsIgnoreCase(uri.getScheme()) || host==null || !host.equalsIgnoreCase("addons.mozilla.org") || uri.getRawUserInfo()!=null || (uri.getPort()!=-1 && uri.getPort()!=443) || uri.getRawFragment()!=null || path==null || !path.matches("/firefox/downloads/file/[0-9]+/[A-Za-z0-9_.+-]+\\.xpi")) throw new IllegalArgumentException();
            return uri.toASCIIString();
        } catch(Exception ex) { throw new IllegalArgumentException("Mozilla Add-ons üzerindeki doğrudan HTTPS XPI indirme adresini girin."); }
    }
    static String summarize(String[] values) {
        if(values==null || values.length==0)return "Yok";
        StringBuilder out=new StringBuilder();
        for(String value:values){if(out.length()>0)out.append('\n');out.append(value==null?"Bilinmiyor":value);}
        return out.toString();
    }
}
