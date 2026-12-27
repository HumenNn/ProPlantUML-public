package proplantuml.confluence;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import proplantuml.activity.Model;
import proplantuml.core.Source;
import proplantuml.engine.DiagramEngine;
import proplantuml.engine.DocumentMode;
import proplantuml.engine.Presentation;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Body of the app's custom content. Revisions and ownership are assigned by the host. */
public record DiagramContent(int schemaVersion,String title,List<Sheet> sheets) {
    public static final String TYPE="proplantuml.diagram";
    public static final int MAX_BYTES=2*1024*1024;

    public record Sheet(String id,String name,String source,Presentation presentation){
        public Sheet {
            if(id==null || !id.matches("[A-Za-z0-9_-]{1,64}"))throw invalid();
            requireText(name,160);
            if(source==null || source.length()>Source.MAX_CHARS || source.indexOf('\r')>=0 ||
                    !UTF_8.newEncoder().canEncode(source))throw invalid();
            Objects.requireNonNull(presentation);
        }
    }

    public DiagramContent{
        if(schemaVersion!=1)throw new IllegalArgumentException("Unsupported diagram schema version");
        requireText(title,160);
        sheets=List.copyOf(sheets);
        if(sheets.isEmpty() || sheets.size()>6)throw invalid();
        int remaining=MAX_BYTES;
        var ids=new HashSet<String>();
        for(var sheet:sheets){
            if(!ids.add(sheet.id()))throw invalid();
            remaining-=sheet.source().getBytes(UTF_8).length;
            for(var anchor:sheet.presentation().anchors())remaining-=anchor.raw().getBytes(UTF_8).length+32;
            remaining-=sheet.presentation().links().size()*24;
            if(remaining<0)throw invalid();
        }
    }

    public void validate(DiagramEngine engine){
        for(var sheet:sheets){
            Model model=engine.analyze(new Source(0,sheet.source()),DocumentMode.PROJECT).model();
            for(var link:sheet.presentation().links()){
                requireEndpoint(model,sheet.presentation(),link.from());
                requireEndpoint(model,sheet.presentation(),link.to());
            }
        }
    }

    private static void requireEndpoint(Model model,Presentation data,int id){
        boolean unresolved=data.anchors().stream().anyMatch(a->a.id()==id && a.offset()==-1);
        if(!unresolved && data.endpoint(model,id)==null)throw invalid();
    }

    private static void requireText(String value,int limit){
        if(value==null || value.isBlank() || value.length()>limit || value.chars().anyMatch(Character::isISOControl)
                || !UTF_8.newEncoder().canEncode(value))throw invalid();
    }

    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Invalid ProPlantUML diagram");}
}
