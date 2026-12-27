package proplantuml.session;

import java.util.ArrayDeque;
import proplantuml.engine.Presentation;

/** Text and visual changes share one compact, bounded undo stack. */
public final class History {
    private record Change(int at,String oldText,String text,int caret,int after,Presentation previous,Presentation presentation) {
        int bytes(){
            return 64+2*(oldText.length()+text.length())+weight(previous)+weight(presentation);
        }
        private static int weight(Presentation value){
            return value.anchors().stream().mapToInt(a->40+2*a.raw().length()).sum()+24*value.links().size();
        }
        String replace(String current,boolean reverse){
            String expected=reverse?text:oldText;
            if(!current.startsWith(expected,at))throw new IllegalStateException("История устарела");
            return current.substring(0,at)+(reverse?oldText:text)+current.substring(at+expected.length());
        }
    }
    public record Result(String text,int caret,Presentation presentation) {}
    private final ArrayDeque<Change> past=new ArrayDeque<>(),future=new ArrayDeque<>();
    private int size;
    private long typed;
    public boolean undoable(){return !past.isEmpty();}
    public boolean redoable(){return !future.isEmpty();}
    public void clear(){past.clear();future.clear();size=0;typed=0;}
    public void boundary(){typed=0;}

    public void record(String from,String to,int caret,int after,boolean typing){
        record(from,to,caret,after,typing,Presentation.EMPTY,Presentation.EMPTY);
    }

    public void record(String from,String to,int caret,int after,boolean typing,Presentation previous,Presentation presentation){
        if(from.equals(to)&&previous.equals(presentation))return;
        while(!future.isEmpty())size-=future.pop().bytes();
        int at=0,m=from.length(),n=to.length();
        while(at<m && at<n && from.charAt(at)==to.charAt(at))at++;
        while(m>at && n>at && from.charAt(m-1)==to.charAt(n-1)){m--;n--;}
        Change c=new Change(at,from.substring(at,m),to.substring(at,n),caret,after,previous,presentation);
        long now=System.nanoTime();
        boolean add=typing && c.oldText.isEmpty() && c.text.length()==1 && !c.text.equals("\n");
        if(add && typed!=0 && now-typed<500_000_000L && !past.isEmpty()){
            Change prev=past.peek();
            if(prev.at+prev.text.length()==at && prev.oldText.isEmpty()){
                size-=past.pop().bytes();
                c=new Change(prev.at,"",prev.text+c.text,prev.caret,after,prev.previous,presentation);
            }
        }
        typed=add?now:0;
        past.push(c);size+=c.bytes();
        while(past.size()>200 || size>16*1024*1024)size-=past.removeLast().bytes();
    }

    public Result step(String text,boolean reverse){
        boundary();
        var src=reverse?past:future;
        var dst=reverse?future:past;
        if(src.isEmpty())return null;
        Change c=src.peek();
        String next=c.replace(text,reverse);
        dst.push(src.pop());
        return new Result(next,reverse?c.caret:c.after,reverse?c.previous:c.presentation);
    }
}
