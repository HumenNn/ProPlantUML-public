package proplantuml.confluence;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import proplantuml.engine.Presentation;

/** JSON body for custom content. No binary Java object serialization or paths. */
public final class ContentCodec {
    private static final int LIMIT=4*1024*1024;
    private static final ObjectMapper JSON=new ObjectMapper(JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder().maxStringLength(DiagramContent.MAX_BYTES)
                    .maxNestingDepth(12).maxNumberLength(20).build())
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES);

    private record Body(int schemaVersion,String title,List<Sheet> sheets){}
    private record Sheet(String id,String name,String source,List<Presentation.Anchor> anchors,List<Presentation.Link> links){}

    public byte[] encode(DiagramContent content)throws IOException{
        var sheets=content.sheets().stream().map(p->new Sheet(p.id(),p.name(),p.source(),
                p.presentation().anchors(),p.presentation().links())).toList();
        byte[] bytes=JSON.writeValueAsBytes(new Body(content.schemaVersion(),content.title(),sheets));
        checkLength(bytes);
        return bytes;
    }

    public DiagramContent decode(byte[] bytes)throws IOException{
        checkLength(bytes);
        try{
            var body=JSON.readValue(bytes,Body.class);
            var sheets=body.sheets().stream().map(p->new DiagramContent.Sheet(p.id(),p.name(),p.source(),
                    new Presentation(p.anchors(),p.links()))).toList();
            return new DiagramContent(body.schemaVersion(),body.title(),sheets);
        }catch(IllegalArgumentException|NullPointerException ex){
            throw new IOException("Invalid custom content body",ex);
        }
    }

    private static void checkLength(byte[] bytes)throws IOException{
        if(bytes.length>LIMIT)throw new IOException("Custom content body exceeds size limit");
    }
}
