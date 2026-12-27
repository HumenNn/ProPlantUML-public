package proplantuml.confluence;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import proplantuml.confluence.DiagramRepository.*;
import proplantuml.engine.Presentation;

/** Shared workflow invoked by the platform after resolving the user's macro and page access. */
public final class MacroWorkflow {
    public record Reference(Key key,int revision,String sheet) {
        public Reference{
            if(revision<1 || key==null || sheet==null || sheet.isBlank())throw new IllegalArgumentException("Invalid macro reference");
        }
    }

    private final DiagramRepository storage;
    public MacroWorkflow(DiagramRepository storage){this.storage=storage;}

    public static DiagramContent activityTemplate(String title){
        return new DiagramContent(1,title,List.of(new DiagramContent.Sheet("main","Activity",
                "@startuml\nstart\nstop\n@enduml\n",Presentation.EMPTY)));
    }

    public DiagramContent open(String identity,Reference reference){
        return storage.read(identity,reference.key,reference.revision).content();
    }

    public Preview image(String identity,Reference reference){
        var preview=storage.read(identity,reference.key,reference.revision).previews().get(reference.sheet);
        if(preview==null)throw new IllegalArgumentException("Unknown diagram sheet");
        return preview;
    }

    public Draft draft(String identity,Container owner,Reference base,UUID newId,UUID request,DiagramContent content)throws IOException{
        if(base!=null && !base.key.container().equals(owner))throw new SecurityException("Macro container changed");
        Key key=base==null?new Key(owner,newId):base.key;
        return storage.prepare(identity,key,base==null?0:base.revision,request,content);
    }

    public Draft copy(String identity,Reference from,Container destination,UUID newId,UUID request)throws IOException{
        return draft(identity,destination,null,newId,request,open(identity,from));
    }

    public Reference publish(String identity,Container owner,UUID draftId,String sheet){
        var version=storage.publish(identity,owner,draftId,sheet);
        return new Reference(version.key(),version.revision(),sheet);
    }

    public void cancel(String identity,Container owner,UUID draftId){storage.cancel(identity,owner,draftId);}
}
