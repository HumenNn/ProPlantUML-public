package proplantuml.confluence;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import proplantuml.engine.Presentation;
import proplantuml.confluence.DiagramRepository.*;
import static proplantuml.confluence.MemoryDiagramRepository.*;

public final class RepositoryChecks {
    public static void main(String[] args)throws Exception{
        var page=new Container("local","Synthetic page","macro-a");
        var other=new Container("local","Restricted copy","macro-a");
        var key=new Key(page,UUID.randomUUID());
        boolean[] reader={true};
        Access rights=new Access(){
            public boolean canRead(String user,Container container){return container.equals(page) && (user.equals("author") || user.equals("reader")&&reader[0]);}
            public boolean canEdit(String user,Container container){return container.equals(page) && user.equals("author");}
        };
        var store=new MemoryDiagramRepository(rights,content->{
            if(content.title().equals("render failure"))throw new IOException("Synthetic failure");
            return Map.of("main",new Preview(new byte[]{1,2,3}));
        });
        var codec=new ContentCodec();
        var third=content("Тест 🧩");
        var roundTrip=codec.decode(codec.encode(third));
        check(roundTrip.equals(third),"Custom content JSON round trip");
        String raw=new String(codec.encode(third),java.nio.charset.StandardCharsets.UTF_8);
        try {
            codec.decode(raw.replace("\"schemaVersion\":1","\"schemaVersion\":2").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            throw new AssertionError("Future schema accepted");
        }catch(IOException expected){}
        var request=UUID.randomUUID();
        var draft=store.prepare("author",key,0,request,content("First"));
        check(store.prepare("author",key,0,request,content("First")).id().equals(draft.id()),"Idempotent draft");
        try{store.read("reader",key,1);throw new AssertionError("Reader saw a draft");}catch(Missing expected){}
        try{store.publish("author",other,draft.id(),"main");throw new AssertionError("Wrong container");}catch(Forbidden expected){}
        var race=store.prepare("author",key,0,UUID.randomUUID(),content("Racing draft"));
        store.publish("author",page,draft.id(),"main");
        check(store.publish("author",page,draft.id(),"main").revision()==1,"Repeated callback");
        try{store.publish("author",page,race.id(),"main");throw new AssertionError("Lost update");}catch(Conflict expected){}
        store.cancel("author",page,race.id());
        var next=store.prepare("author",key,1,UUID.randomUUID(),content("Second"));
        store.publish("author",page,next.id(),"main");
        try{store.prepare("author",key,2,UUID.randomUUID(),content("render failure"));throw new AssertionError("Published failed render");}catch(IOException expected){}
        check(store.read("reader",key,1).content().title().equals("First"),"Page rollback must show original image");
        check(store.read("reader",key,2).content().title().equals("Second"),"Current view");
        try{store.read("reader",key,3);throw new AssertionError("Incomplete revision visible");}catch(Missing expected){}
        reader[0]=false;
        try{store.read("reader",key,1);throw new AssertionError("Cached history bypassed access");}catch(Forbidden expected){}
        var real=new MemoryDiagramRepository(rights,new ProjectRenderer());
        var macros=new MacroWorkflow(real);
        var original=macros.draft("author",page,null,UUID.randomUUID(),UUID.randomUUID(),MacroWorkflow.activityTemplate("Empty activity"));
        var shown=macros.publish("author",page,original.id(),"main");
        byte[] image=macros.image("author",shown).png();
        check(image.length>100 && image[1]=='P' && image[2]=='N' && image[3]=='G',"Headless project PNG");
        var copy=macros.copy("author",shown,page,UUID.randomUUID(),UUID.randomUUID());
        var copied=macros.publish("author",page,copy.id(),"main");
        check(!copied.key().equals(shown.key()) && macros.open("author",copied).equals(macros.open("author",shown)),
                "Independent copy");
        var replace=macros.draft("author",page,shown,null,UUID.randomUUID(),content("Cancelled"));
        macros.cancel("author",page,replace.id());
        check(macros.open("author",shown).title().equals("Empty activity"),"Cancel leaves published macro intact");
        var pair=new DiagramContent(1,"Two sheets",List.of(
                new DiagramContent.Sheet("main","Request","@startuml\nstart\n:Request;\nstop\n@enduml\n",Presentation.EMPTY),
                new DiagramContent.Sheet("response","Response","@startuml\nstart\n:Response;\nstop\n@enduml\n",Presentation.EMPTY)));
        var multi=macros.draft("author",page,null,UUID.randomUUID(),UUID.randomUUID(),pair);
        try{macros.publish("author",page,multi.id(),"missing");throw new AssertionError("Invalid macro sheet accepted");}
        catch(Missing expected){}
        try{real.read("author",multi.candidate().key(),1);throw new AssertionError("Invalid macro published");}
        catch(Missing expected){}
        var response=macros.publish("author",page,multi.id(),"response");
        check(macros.open("author",response).sheets().size()==2,"Multiple sheets");
        check(!java.util.Arrays.equals(macros.image("author",response).png(),macros.image("author",
                new MacroWorkflow.Reference(response.key(),response.revision(),"main")).png()),"Macro used the wrong sheet");
        System.out.println("OK: Confluence model, private drafts, immutable revisions, concurrent saves and access revocation");
    }

    private static DiagramContent content(String title){
        return new DiagramContent(1,title,List.of(new DiagramContent.Sheet("main","Main",
                "@startuml\nstart\n:Request;\nstop\n@enduml\n",Presentation.EMPTY)));
    }
    private static void check(boolean valid,String message){if(!valid)throw new AssertionError(message);}
}
