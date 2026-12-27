package proplantuml.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import proplantuml.activity.Model;
import proplantuml.activity.Model.Node;
import proplantuml.core.Source;
import proplantuml.core.Source.Edit;
import static proplantuml.activity.Model.Kind.*;

/** Project-only associations and their source anchors. The PlantUML text remains separate. */
public record Presentation(List<Anchor> anchors, List<Link> links) {
    public static final Presentation EMPTY=new Presentation(List.of(),List.of());
    public static final int MAX_LINKS=1000;

    public record Anchor(int id,int offset,Model.Kind kind,String raw) {
        public Anchor{
            if(id<1 || offset < -1 || offset>Source.MAX_CHARS || kind!=ACTION && kind!=COMPONENT
                    || raw.isEmpty() || raw.length()>Source.MAX_COLUMN || raw.indexOf('\n')>=0 || raw.indexOf('\r')>=0)
                throw new IllegalArgumentException("Некорректная ссылка на объект");
        }
    }

    public record Link(int from,int to) {}

    public Presentation {
        anchors=List.copyOf(anchors);
        links=List.copyOf(links);
        var ids=new HashSet<Integer>();
        var positions=new HashSet<Integer>();
        for(var anchor:anchors){
            if(!ids.add(anchor.id()) || anchor.offset()>=0 && !positions.add(anchor.offset()))
                throw new IllegalArgumentException("Повторная ссылка на объект");
        }
        var referenced=new HashSet<Integer>();
        for(var link:links){
            var from=anchors.stream().filter(a->a.id()==link.from()).findFirst().orElseThrow(Presentation::invalidLink);
            var to=anchors.stream().filter(a->a.id()==link.to()).findFirst().orElseThrow(Presentation::invalidLink);
            if(from.kind()==to.kind())throw invalidLink();
            referenced.add(from.id());referenced.add(to.id());
        }
        if(links.size()>MAX_LINKS || new HashSet<>(links).size()!=links.size() || !referenced.equals(ids))
            throw invalidLink();
    }

    private static IllegalArgumentException invalidLink(){
        return new IllegalArgumentException("Некорректная ассоциация проекта");
    }

    public boolean isEmpty(){return links.isEmpty();}

    public Presentation associate(Model model,Node from,Node to){
        boolean mixed=from.kind()==ACTION && to.kind()==COMPONENT || to.kind()==ACTION && from.kind()==COMPONENT;
        if(!mixed || model.profile()!=Model.Profile.ACTIVITY
                || model.all().stream().noneMatch(node->node==from) || model.all().stream().noneMatch(node->node==to))
            throw invalidLink();
        var all=new ArrayList<>(anchors);
        var link=new Link(anchor(all,model,from),anchor(all,model,to));
        if(links.contains(link))return this;
        var next=new ArrayList<>(links);
        next.add(link);
        return new Presentation(all,next);
    }

    private static int anchor(List<Anchor> anchors,Model model,Node node){
        var line=model.line(node.line());
        for(var anchor:anchors)
            if(anchor.offset()==line.offset() && anchor.kind()==node.kind() && anchor.raw().equals(line.raw()))
                return anchor.id();
        int id=Math.addExact(anchors.stream().mapToInt(Anchor::id).max().orElse(0),1);
        anchors.add(new Anchor(id,line.offset(),node.kind(),line.raw()));
        return id;
    }

    public Presentation without(Link link){
        var remaining=links.stream().filter(item->!item.equals(link)).toList();
        return new Presentation(anchors.stream().filter(a->remaining.stream()
                .anyMatch(item->item.from()==a.id() || item.to()==a.id())).toList(),remaining);
    }

    public Presentation rebind(Model model,int id,Node target){
        var old=anchors.stream().filter(a->a.id()==id).findFirst().orElseThrow(Presentation::invalidLink);
        if(endpoint(model,id)!=null || target.kind()!=old.kind() ||
                model.all().stream().noneMatch(n->n==target))throw invalidLink();
        var remaining=new ArrayList<>(anchors);
        remaining.remove(old);
        var line=model.line(target.line());
        int nextId=remaining.stream().filter(a->a.offset()==line.offset() && a.kind()==target.kind()
                && a.raw().equals(line.raw())).mapToInt(Anchor::id).findFirst().orElse(-1);
        if(nextId<0){nextId=id;remaining.add(new Anchor(id,line.offset(),target.kind(),line.raw()));}
        int replacement=nextId;
        var rebound=links.stream().map(link->new Link(
                link.from()==id?replacement:link.from(),link.to()==id?replacement:link.to())).distinct().toList();
        return new Presentation(remaining,rebound);
    }

    public Node endpoint(Model model,int id){
        var anchor=anchors.stream().filter(a->a.id()==id).findFirst().orElseThrow(Presentation::invalidLink);
        if(anchor.offset()<0)return null;
        for(var line:model.lines())
            if(line.offset()==anchor.offset() && line.raw().equals(anchor.raw()))
                return model.at(line.index()).filter(node->node.kind()==anchor.kind() && node.line()==line.index()).orElse(null);
        return null;
    }

    public Presentation rebase(Source source,String next,List<Edit> edits,boolean structural){
        if(isEmpty() || source.text().equals(next))return this;
        var ordered=edits.stream().sorted(java.util.Comparator.comparingInt(edit->edit.at().start())).toList();
        var updated=new ArrayList<Anchor>();
        var removed=new HashSet<Integer>();
        for(var anchor:anchors){
            var replacement=moveAnchor(anchor,source.text(),next,ordered,structural);
            if(replacement==null)removed.add(anchor.id());
            else if(replacement.offset()>=0 && updated.stream().anyMatch(a->a.offset()==replacement.offset())){
                updated.replaceAll(a->a.offset()==replacement.offset()?unresolved(a):a);
                updated.add(unresolved(replacement));
            }else updated.add(replacement);
        }
        var available=links.stream().filter(link->!removed.contains(link.from()) && !removed.contains(link.to())).toList();
        return new Presentation(updated.stream().filter(a->available.stream()
                .anyMatch(link->link.from()==a.id() || link.to()==a.id())).toList(),available);
    }

    private static Anchor moveAnchor(Anchor anchor,String before,String after,List<Edit> edits,boolean structural){
        if(anchor.offset()<0)return anchor;
        int offset=anchor.offset(), end=offset+anchor.raw().length(), shift=0;
        boolean touched=false, wholeLine=false;
        for(var edit:edits){
            var span=edit.at();
            if(span.start()>end)break;
            if(span.end()<offset || span.end()==offset && (span.start()<offset || edit.replacement().endsWith("\n"))){
                shift+=edit.replacement().length()-(span.end()-span.start());
                continue;
            }
            touched=true;
            wholeLine=span.start()<=offset && span.end()>end;
            if(span.start()<offset || span.end()>end || edit.replacement().contains("\n")){
                boolean moves=structural && edits.stream().anyMatch(part->part.replacement().lines()
                        .anyMatch(line->line.stripLeading().equals(anchor.raw().stripLeading())));
                int relocated=moves?uniqueMove(before,after,anchor.raw()):-1;
                if(!moves && structural && wholeLine && edit.replacement().isEmpty())return null;
                if(relocated<0)return unresolved(anchor);
                int newline=after.indexOf('\n',relocated);
                return new Anchor(anchor.id(),relocated,anchor.kind(),
                        after.substring(relocated,newline<0?after.length():newline));
            }
        }
        int mapped=offset+shift;
        if(mapped>=after.length() || mapped>0 && after.charAt(mapped-1)!='\n')return unresolved(anchor);
        int newline=after.indexOf('\n',mapped);
        String raw=after.substring(mapped,newline<0?after.length():newline);
        if(raw.isBlank() || raw.length()>Source.MAX_COLUMN || raw.contains("\r"))return unresolved(anchor);
        return new Anchor(anchor.id(),mapped,anchor.kind(),touched?raw:anchor.raw());
    }

    private static Anchor unresolved(Anchor anchor){
        return new Anchor(anchor.id(),-1,anchor.kind(),anchor.raw());
    }

    private static int uniqueMove(String before,String after,String raw){
        String key=raw.stripLeading();
        if(before.lines().filter(line->line.stripLeading().equals(key)).count()!=1)return -1;
        int found=-1, position=0;
        for(String line:after.split("\n",-1)){
            if(line.stripLeading().equals(key)){
                if(found>=0)return -1;
                found=position;
            }
            position+=line.length()+1;
        }
        return found;
    }
}
