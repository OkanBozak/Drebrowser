package tr.com.drebrowser;
import android.content.ContentResolver;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Retains original signed bytes. Never extracts arbitrary archive paths. */
final class ExtensionArchive {
    private static final long MAX=32L*1024*1024;
    private static void copy(InputStream source, File target) throws IOException {
        try(InputStream in=source;OutputStream out=new FileOutputStream(target)){
            if(in==null)throw new IOException("Dosya okunamadı");
            byte[] buf=new byte[8192];long total=0;int n;
            while((n=in.read(buf))!=-1){total+=n;if(total>MAX||Thread.currentThread().isInterrupted())throw new IOException("Dosya 32 MB sınırını aşıyor");out.write(buf,0,n);}
        }
    }
    static File prepare(ContentResolver resolver,Uri uri,File cache) throws IOException {
        File raw=File.createTempFile("dre-addon-",".xpi",cache),nested=null;
        boolean keep=false;
        try {
            copy(resolver.openInputStream(uri),raw);
            try(ZipFile zip=new ZipFile(raw)){
                if(zip.size()>10000)throw new IOException("Çok fazla arşiv girdisi");
                ZipEntry manifest=zip.getEntry("manifest.json");
                if(manifest!=null&&!manifest.isDirectory()){keep=true;return raw;}
                ZipEntry candidate=null;Enumeration<? extends ZipEntry> entries=zip.entries();
                while(entries.hasMoreElements()){
                    ZipEntry e=entries.nextElement();
                    if(!e.isDirectory()&&e.getName().toLowerCase(Locale.ROOT).endsWith(".xpi")){
                        if(candidate!=null)throw new IOException("ZIP içinde yalnızca bir XPI bulunmalı");candidate=e;
                    }
                }
                if(candidate==null)throw new IOException("manifest.json veya imzalı XPI bulunamadı");
                nested=File.createTempFile("dre-addon-inner-",".xpi",cache);
                copy(zip.getInputStream(candidate),nested);
                try(ZipFile inner=new ZipFile(nested)){
                    ZipEntry m=inner.getEntry("manifest.json");
                    if(inner.size()>10000||m==null||m.isDirectory())throw new IOException("XPI manifesti eksik");
                }
                File result=nested;nested=null;return result;
            }
        }finally{if(!keep)raw.delete();if(nested!=null)nested.delete();}
    }
}
