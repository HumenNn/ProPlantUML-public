package proplantuml.storage;

import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;
import proplantuml.activity.Model;

/** Portable index. Page names are display labels, never paths to read. */
public final class Catalog {
    private static final String MAGIC="ProPlantUML-catalog-1";
    private static final Pattern ALIAS=Pattern.compile("[a-zA-Z_][a-zA-Z_0-9]{0,255}");
    public record Entry(String id,String label,String page){
        public Entry{
            if(!ALIAS.matcher(id).matches()||label.isBlank()||page.isBlank()||label.length()+page.length()>7500||
                (label+page).codePoints().anyMatch(c->Character.isISOControl(c)||c>=0x202a&&c<=0x202e||c>=0x2066&&c<=0x2069))
                throw new IllegalArgumentException("Некорректная запись справочника");
        }
        public String toString(){return "  "+id+"    ·    "+label+"    ·    "+page;}
    }
    public static List<Entry> index(Model m,String page){
        return m.all().stream().filter(Model.Node::endpoint).map(n->new Entry(n.a(),n.label(),page)).toList();
    }
    public static List<Entry> decode(String source){
        var lines=source.lines().iterator();
        if(!lines.hasNext()||!MAGIC.equals(lines.next()))throw new IllegalArgumentException("Неверный формат справочника");
        var entries=new LinkedHashSet<Entry>();
        while(lines.hasNext()){
            String[] parts=lines.next().split("\t",-1);
            if(parts.length!=3||entries.size()>=6000)throw new IllegalArgumentException("Проверьте строки справочника");
            entries.add(new Entry(parts[0],parts[1],parts[2]));
        }
        return List.copyOf(entries);
    }
    public static byte[] encode(List<Entry> entries)throws IOException{
        var out=new StringBuilder(MAGIC).append('\n');
        var unique=new LinkedHashSet<>(entries);
        if(unique.size()>6000)throw new IOException("Справочник превышает 6000 записей");
        for(var e:unique){
            out.append(e.id()).append('\t').append(e.label()).append('\t').append(e.page()).append('\n');
            if(out.length()>FilesLocal.LIMIT)throw new IOException("Справочник превышает 2 МиБ");
        }
        return new FilesLocal.Document("","\n",false,null).encode(out.toString());
    }
}
