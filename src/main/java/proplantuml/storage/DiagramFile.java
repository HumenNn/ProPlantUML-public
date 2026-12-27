package proplantuml.storage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.nio.file.Path;
import proplantuml.core.Source;
import proplantuml.activity.Model.Kind;
import proplantuml.engine.Presentation;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Text container with an explicit version. It stores one original and separate associations. */
public final class DiagramFile {
    private static final String MAGIC="ProPlantUML-diagram-2";
    private static final String FAMILY="ProPlantUML-diagram-";

    private DiagramFile(){}

    public static boolean isProject(String text){return text.startsWith(FAMILY);}

    public static LanguageDocument open(Path path) throws IOException {
        return decode(FilesLocal.open(path,true));
    }

    public record LanguageDocument(FilesLocal.Document document, Presentation presentation, boolean project){}

    public static FilesLocal.Document save(Path target,FilesLocal.Document format,String text,
                                           Presentation presentation,boolean structured,String expected) throws IOException{
        if(!structured && !presentation.isEmpty())throw new IOException("Ассоциации требуют файла проекта диаграммы");
        byte[] data=structured?encode(format,text,presentation):format.encode(text);
        FilesLocal.save(target,data,expected);
        return new FilesLocal.Document(text,format.separator(),format.bom(),FilesLocal.hash(data));
    }

    public static byte[] encode(FilesLocal.Document document,String text,Presentation presentation) throws IOException{
        var output=new StringBuilder(MAGIC).append('\n');
        output.append(presentation.anchors().size()).append(' ').append(presentation.links().size()).append('\n');
        for(var anchor:presentation.anchors()){
            output.append(anchor.id()).append(' ').append(anchor.offset()).append(' ').append(anchor.kind()).append(' ')
                  .append(Base64.getEncoder().encodeToString(anchor.raw().getBytes(UTF_8))).append('\n');
        }
        for(var link:presentation.links())
            output.append(link.from()).append(' ').append(link.to()).append('\n');
        output.append(text);
        return document.encode(output.toString());
    }

    public static LanguageDocument decode(FilesLocal.Document document) throws IOException{
        String text=document.text();
        if(!isProject(text))return new LanguageDocument(document,Presentation.EMPTY,false);
        try{
            var input=new Rows(text);
            if(!input.next().equals(MAGIC))throw new IOException("Эта версия файла диаграммы не поддерживается");
            var sizes=input.next().split(" ");
            int anchors=Integer.parseInt(sizes[0]), links=Integer.parseInt(sizes[1]);
            if(sizes.length!=2 || anchors<0 || links<0 || links>Presentation.MAX_LINKS || anchors>links*2)
                throw new IllegalArgumentException();
            var objects=new ArrayList<Presentation.Anchor>();
            for(int i=0;i<anchors;i++){
                var fields=input.next().split(" ",4);
                objects.add(new Presentation.Anchor(Integer.parseInt(fields[0]),Integer.parseInt(fields[1]),
                        Kind.valueOf(fields[2]),UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(Base64.getDecoder().decode(fields[3]))).toString()));
            }
            var records=new ArrayList<Presentation.Link>();
            for(int i=0;i<links;i++){
                var fields=input.next().split(" ");
                if(fields.length!=2)throw new IllegalArgumentException();
                records.add(new Presentation.Link(Integer.parseInt(fields[0]),Integer.parseInt(fields[1])));
            }
            String source=text.substring(input.offset);
            if(!Source.fits(source,1,0,0))throw new IOException("Исходник превышает лимит строк или длины строки");
            for(var object:objects){
                int pos=object.offset();
                if(pos<0)continue;
                int end=pos+object.raw().length();
                if(pos>0 && (pos>=source.length() || source.charAt(pos-1)!='\n')
                        || !source.startsWith(object.raw(),pos) || end<source.length() && source.charAt(end)!='\n')
                    throw new IllegalArgumentException();
            }
            return new LanguageDocument(new FilesLocal.Document(source,document.separator(),document.bom(),document.digest()),
                    new Presentation(objects,records),true);
        }catch(IllegalArgumentException|IndexOutOfBoundsException error){
            throw new IOException("Повреждены данные проекта диаграммы",error);
        }
    }

    private static final class Rows{
        private final String text;
        private int offset;
        Rows(String text){this.text=text;}
        String next(){
            int end=text.indexOf('\n',offset);
            if(end<0)throw new IllegalArgumentException();
            String row=text.substring(offset,end);
            offset=end+1;
            return row;
        }
    }
}
