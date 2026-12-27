package proplantuml.confluence;

import java.util.Map;
import java.util.UUID;

/** The platform adapter supplies access checks against the real current page and space. */
public interface DiagramRepository {
    record Container(String installation,String page,String macro) {
        public Container{
            if(installation==null || installation.isBlank() || page==null || page.isBlank() || macro==null || macro.isBlank())
                throw new IllegalArgumentException("Missing authenticated container");
        }
    }

    record Key(Container container,UUID diagram){}
    record Version(Key key,int revision,int parent,DiagramContent content,Map<String,Preview> previews){
        public Version{previews=Map.copyOf(previews);}
    }

    record Preview(byte[] png){
        public Preview{png=png.clone();}
        @Override public byte[] png(){return png.clone();}
    }

    record Draft(UUID id,Version candidate){}
    interface Access {
        boolean canRead(String actor,Container container);
        boolean canEdit(String actor,Container container);
    }
    interface Renderer {
        Map<String,Preview> render(DiagramContent content) throws java.io.IOException;
    }

    Draft prepare(String actor,Key key,int expected,UUID request,DiagramContent content) throws java.io.IOException;
    Version publish(String actor,Container container,UUID draftId,String sheet);
    Version read(String actor,Key key,int revision);
    void cancel(String actor,Container container,UUID draftId);
}
