package proplantuml.storage;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;

import java.util.*;
import proplantuml.core.Source;

/** Plain text container. No paths, nested archives, external references or object deserialization. */
public final class Pages {
    private static final String MAGIC="ProPlantUML-pages-1\n";
    private static final String PROJECT_MAGIC="ProPlantUML-pages-2\n";
    public static byte[] encode(List<String> pages)throws IOException{
        return encodePages(pages,MAGIC);
    }

    public static byte[] encodeDiagrams(List<DiagramFile.LanguageDocument> diagrams)throws IOException{
        if(diagrams.stream().noneMatch(d->d.project() || !d.presentation().isEmpty()))
            return encode(diagrams.stream().map(d->d.document().text()).toList());
        var pages=new ArrayList<String>();
        for(var d:diagrams){
            var original=d.document().text();
            var normalized=new FilesLocal.Document(original,"\n",false,null);
            pages.add(new String(DiagramFile.encode(normalized,original,d.presentation()),StandardCharsets.UTF_8));
        }
        return encodePages(pages,PROJECT_MAGIC);
    }

    public static List<DiagramFile.LanguageDocument> openDiagrams(Path path)throws IOException{
        var doc=FilesLocal.open(path,true);
        boolean hasProjects=doc.text().startsWith(PROJECT_MAGIC);
        var diagrams=new ArrayList<DiagramFile.LanguageDocument>();
        for(String page:decodePages(doc.text(),hasProjects?PROJECT_MAGIC:MAGIC)){
            var local=new FilesLocal.Document(page,"\n",false,null);
            diagrams.add(hasProjects?DiagramFile.decode(local):
                    new DiagramFile.LanguageDocument(local,proplantuml.engine.Presentation.EMPTY,false));
        }
        return List.copyOf(diagrams);
    }

    static boolean hasProjectEnvelope(String text){return text.startsWith(PROJECT_MAGIC);}

    private static byte[] encodePages(List<String> pages,String magic)throws IOException{
        var out=new StringBuilder(magic);
        for(String page:pages){
            if(out.length()+page.length()>FilesLocal.LIMIT)throw new IOException("Проект превышает 2 МиБ");
            out.append(page.length()).append('\n').append(page).append('\n');
        }
        String text=out.toString();
        if(magic.equals(MAGIC) && !Source.fits(text,1,0,0))throw new IOException("Суммарный лимит проекта — 20 000 строк");
        return new FilesLocal.Document(text,"\n",false,null).encode(text);
    }
    public static List<String> decode(String source)throws IOException{
        return decodePages(source,MAGIC);
    }

    private static List<String> decodePages(String source,String magic)throws IOException{
        if(!source.startsWith(magic))throw new IOException("Неизвестный формат проекта");
        var pages=new ArrayList<String>();int start=magic.length();
        while(start<source.length()){
            int pos=source.indexOf('\n',start);
            if(pos<0||pos-start>7||!source.substring(start,pos).matches("[0-9]+")||pages.size()==6)
                throw new IOException("Неверная граница страницы");
            int end=pos+1+Integer.parseInt(source.substring(start,pos));
            if(end>=source.length()||source.charAt(end)!='\n')throw new IOException("Неполная страница");
            String page=source.substring(pos+1,end);
            if(magic.equals(MAGIC) && !Source.fits(page,1,0,0))throw new IOException("Превышены ограничения страницы");
            pages.add(page);start=end+1;
        }
        if(pages.isEmpty())throw new IOException("Проект пуст");
        return List.copyOf(pages);
    }
}
