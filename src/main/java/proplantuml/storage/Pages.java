package proplantuml.storage;

import java.io.IOException;

import java.util.*;
import proplantuml.core.Source;

/** Plain text container. No paths, nested archives, external references or object deserialization. */
public final class Pages {
    private static final String MAGIC="ProPlantUML-pages-1\n";
    public static byte[] encode(List<String> pages)throws IOException{
        var out=new StringBuilder(MAGIC);
        for(String page:pages){
            if(out.length()+page.length()>FilesLocal.LIMIT)throw new IOException("Проект превышает 2 МиБ");
            out.append(page.length()).append('\n').append(page).append('\n');
        }
        String text=out.toString();
        if(!Source.fits(text,1,0,0))throw new IOException("Суммарный лимит проекта — 20 000 строк");
        return new FilesLocal.Document(text,"\n",false,null).encode(text);
    }
    public static List<String> decode(String source)throws IOException{
        if(!source.startsWith(MAGIC))throw new IOException("Неизвестный формат проекта");
        var pages=new ArrayList<String>();int start=MAGIC.length();
        while(start<source.length()){
            int pos=source.indexOf('\n',start);
            if(pos<0||pos-start>7||!source.substring(start,pos).matches("[0-9]+")||pages.size()==6)
                throw new IOException("Неверная граница страницы");
            int end=pos+1+Integer.parseInt(source.substring(start,pos));
            if(end>=source.length()||source.charAt(end)!='\n')throw new IOException("Неполная страница");
            String page=source.substring(pos+1,end);
            if(!Source.fits(page,1,0,0))throw new IOException("Превышены ограничения страницы");
            pages.add(page);start=end+1;
        }
        if(pages.isEmpty())throw new IOException("Проект пуст");
        return List.copyOf(pages);
    }
}
