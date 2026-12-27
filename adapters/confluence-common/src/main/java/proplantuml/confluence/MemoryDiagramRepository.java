package proplantuml.confluence;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import proplantuml.engine.DiagramEngine;

/** Test implementation of page-scoped, immutable diagram revisions. */
public final class MemoryDiagramRepository implements DiagramRepository {
    private static final int MAX_DRAFTS=100;
    private static final int MAX_VERSIONS=300;
    private static final int MAX_PREVIEW_BYTES=12*1024*1024;
    private final Access access;
    private final Renderer renderer;
    private final DiagramEngine engine=new DiagramEngine();
    private final PublishedVersions published;
    private final Map<UUID,Pending> drafts=new HashMap<>();
    private final Map<Request,UUID> requests=new HashMap<>();
    private final Map<UUID,String> owners=new HashMap<>();
    private final Map<UUID,Version> commits=new HashMap<>();
    private int versions;

    private record Request(String actor,Key key,UUID id){}
    private record Pending(String actor,Request request,Draft draft){}
    public static final class Conflict extends IllegalStateException {}
    public static final class Missing extends IllegalArgumentException {}
    public static final class Forbidden extends SecurityException {}

    public MemoryDiagramRepository(Access access,Renderer renderer){
        this(access,renderer,PublishedVersions.inMemory());
    }

    public MemoryDiagramRepository(Access access,Renderer renderer,PublishedVersions published){
        this.access=access;
        this.renderer=renderer;
        this.published=published;
    }

    @Override public Draft prepare(String actor,Key key,int expected,UUID requestId,DiagramContent content)throws IOException{
        var request=new Request(actor,key,requestId);
        synchronized (this){
            edit(actor,key.container());
            var replay=replay(request,expected,content);
            if(replay!=null)return replay;
            if(published.head(key)!=expected)throw new Conflict();
            if(drafts.size()>=MAX_DRAFTS || versions>=MAX_VERSIONS)throw new IOException("Diagram repository is full");
        }

        content.validate(engine);
        var previews=renderer.render(content);
        if(previews==null || previews.size()!=content.sheets().size())throw new IOException("Missing preview");
        for(var sheet:content.sheets()){
            var preview=previews.get(sheet.id());
            if(preview==null || preview.png().length==0 || preview.png().length>MAX_PREVIEW_BYTES)
                throw new IOException("Invalid preview");
        }

        synchronized (this){
            edit(actor,key.container());
            var replay=replay(request,expected,content);
            if(replay!=null)return replay;
            if(published.head(key)!=expected)throw new Conflict();
            if(drafts.size()>=MAX_DRAFTS || versions>=MAX_VERSIONS)throw new IOException("Diagram repository is full");
            var version=new Version(key,expected+1,expected,content,previews);
            var draft=new Draft(UUID.randomUUID(),version);
            drafts.put(draft.id(),new Pending(actor,request,draft));
            requests.put(request,draft.id());
            return draft;
        }
    }

    private Draft replay(Request request,int expected,DiagramContent content){
        var id=requests.get(request);
        if(id==null)return null;
        var version=commits.get(id);
        if(version==null)version=drafts.get(id).draft.candidate();
        if(version.parent()!=expected || !version.content().equals(content))throw new Conflict();
        return new Draft(id,version);
    }

    // Only call after the adapter has checked the host page's committed macro reference.
    @Override public synchronized Version publish(String actor,Container container,UUID draftId,String sheet){
        edit(actor,container);
        var done=commits.get(draftId);
        if(done!=null){
            if(!actor.equals(owners.get(draftId)) || !done.key().container().equals(container))throw new Missing();
            if(!done.previews().containsKey(sheet))throw new Missing();
            return done;
        }
        var pending=drafts.get(draftId);
        if(pending==null || !pending.actor.equals(actor))throw new Missing();
        var version=pending.draft.candidate();
        if(!version.key().container().equals(container) || !version.previews().containsKey(sheet))throw new Missing();
        if(published.head(version.key())!=version.parent() || versions>=MAX_VERSIONS)throw new Conflict();
        published.append(version);
        commits.put(draftId,version);
        owners.put(draftId,actor);
        drafts.remove(draftId);
        versions++;
        return version;
    }

    @Override public synchronized Version read(String actor,Key key,int revision){
        if(!access.canRead(actor,key.container()))throw new Forbidden();
        var version=published.read(key,revision);
        if(version==null)throw new Missing();
        return version;
    }

    @Override public synchronized void cancel(String actor,Container container,UUID draftId){
        edit(actor,container);
        var pending=drafts.get(draftId);
        if(pending==null || !pending.actor.equals(actor) || !pending.draft.candidate().key().container().equals(container))
            throw new Missing();
        drafts.remove(draftId);
        requests.remove(pending.request);
    }

    private void edit(String actor,Container container){
        if(!access.canRead(actor,container) || !access.canEdit(actor,container))throw new Forbidden();
    }
}
