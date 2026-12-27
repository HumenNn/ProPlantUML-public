package proplantuml.desktop;

import java.awt.*;
import proplantuml.core.Source;
import java.awt.datatransfer.DataFlavor;
import java.awt.geom.Rectangle2D;
import javax.swing.*;
import javax.swing.text.*;
import java.util.regex.*;
import static proplantuml.desktop.Painter.*;

final class CodePane extends JTextPane {
    interface Change { void accept(String value,int before,int after,Source.Edit edit); }
    private final Change listener;
    private static final Pattern TOKENS=Pattern.compile("(?m)^\\h*(?:'.*|/\\x27.*?\\x27/)|@(?:startuml|enduml)|\\b(?:if|then|else|endif|start|stop|while|is|endwhile|fork|again|end|participant|actor|database|queue|as|class|abstract|rectangle|interface|enum|package|component|usecase|object|node|cloud|note|allowmixing|artifact|boundary|control|entity|collections)\\b|--?>|\\.\\.>|[:;]");
    private Theme theme=Theme.LIGHT;
    private SimpleAttributeSet normal,keyword,punctuation,comment;
    void apply(Theme next) {
        theme=next;
        normal=style(theme.ink,false);
        keyword=style(theme.keyword,true);
        punctuation=style(theme.accent,true);
        comment=style(theme.comment,false);
        setBackground(theme.surface);setForeground(theme.ink);
        setCaretColor(theme.accent);setSelectionColor(theme.selection);setSelectedTextColor(theme.ink);
        highlight(content());gutter.repaint();
    }
    private boolean internal;
    private final Gutter gutter=new Gutter();

    CodePane(Change listener){
        this.listener=listener;
        setFont(new Font(Font.MONOSPACED,Font.PLAIN,14));apply(Theme.LIGHT);
        setMargin(new Insets(16,12,16,24));
        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES,true);
        ((AbstractDocument)getDocument()).setDocumentFilter(new DocumentFilter(){
            public void insertString(FilterBypass f,int off,String str,AttributeSet a)throws BadLocationException{
                replace(f,off,0,str,a);
            }
            public void remove(FilterBypass f,int off,int len)throws BadLocationException{
                replace(f,off,len,"",null);
            }
            public void replace(FilterBypass f,int off,int len,String str,AttributeSet attr)throws BadLocationException{
                String value=str==null?"":str.replace("\r\n","\n").replace('\r','\n');
                if(!internal){
                    var root=f.getDocument().getDefaultRootElement();
                    int first=root.getElementIndex(off),last=root.getElementIndex(off+len);
                    int prefix=off-root.getElement(first).getStartOffset();
                    int suffix=root.getElement(last).getEndOffset()-1-(off+len);
                    if(value.length()>Source.MAX_CHARS-(f.getDocument().getLength()-len)
                            || !Source.fits(value,root.getElementCount()-(last-first),prefix,suffix)){
                        Toolkit.getDefaultToolkit().beep();
                        firePropertyChange("inputLimit",false,true);
                        return;
                    }
                }
                int caret=getCaretPosition();
                String expected=internal?"":f.getDocument().getText(off,len);
                f.replace(off,len,value,normal);
                if(!internal)listener.accept(content(),caret,off+value.length(),
                        new Source.Edit(new Source.Span(off,off+len),expected,value));
                gutter.repaint();
            }
        });
        addCaretListener(e->gutter.repaint());
        setDragEnabled(false);
        setDropTarget(null);
    }
    public void paste(){
        try{
            Object data=Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            if(data instanceof String s)replaceSelection(s);
        }catch(Exception ignored){Toolkit.getDefaultToolkit().beep();}
    }
    private static SimpleAttributeSet style(Color color,boolean bold){
        var a=new SimpleAttributeSet();
        StyleConstants.setForeground(a,color);StyleConstants.setBold(a,bold);return a;
    }
    public boolean getScrollableTracksViewportWidth(){
        return getParent()==null || getUI().getPreferredSize(this).width<=getParent().getWidth();
    }
    JScrollPane scroll(){
        var view=new JScrollPane(this);view.setRowHeaderView(gutter);view.setBorder(null);
        view.getVerticalScrollBar().setUnitIncrement(32);return view;
    }
    String content(){
        try{return getDocument().getText(0,getDocument().getLength());}
        catch(BadLocationException e){throw new AssertionError(e);}
    }
    private Object errorMark;
    void clearError(){
        if(errorMark!=null)getHighlighter().removeHighlight(errorMark);
        errorMark=null;
    }

    void markError(int row){
        clearError();
        var root=getDocument().getDefaultRootElement();
        if(row<0||row>=root.getElementCount())return;
        var line=root.getElement(row);
        int end=Math.min(line.getEndOffset(),getDocument().getLength());
        try{
            Color c=theme.warning;
            errorMark=getHighlighter().addHighlight(line.getStartOffset(),end,
                    new DefaultHighlighter.DefaultHighlightPainter(new Color(c.getRed(),c.getGreen(),c.getBlue(),65)));
        }catch(BadLocationException ignored){clearError();}
    }

    int row(){return getDocument().getDefaultRootElement().getElementIndex(getCaretPosition());}
    int offset(int line){
        Element root=getDocument().getDefaultRootElement();
        return root.getElement(Math.clamp(line,0,root.getElementCount()-1)).getStartOffset();
    }
    void showRow(int line){
        int pos=offset(line);setCaretPosition(pos);
        try{
            Rectangle2D rect=modelToView2D(pos);
            if(rect!=null)scrollRectToVisible(rect.getBounds());
        }catch(BadLocationException ignored){}
        gutter.repaint();
    }
    void update(String text,int caret){
        internal=true;
        try{
            String old=content();int a=0,b=old.length(),c=text.length();
            while(a<b && a<c && old.charAt(a)==text.charAt(a))a++;
            while(b>a && c>a && old.charAt(b-1)==text.charAt(c-1)){b--;c--;}
            ((AbstractDocument)getDocument()).replace(a,b-a,text.substring(a,c),normal);
            setCaretPosition(Math.clamp(caret,0,text.length()));
        }catch(BadLocationException e){throw new AssertionError(e);}
        finally{internal=false;gutter.revalidate();gutter.repaint();}
    }
    void highlight(String text){
        var doc=getStyledDocument();
        doc.setCharacterAttributes(0,text.length(),normal,true);
        if(text.length()>100000)return;
        var matcher=TOKENS.matcher(text);
        int limit=5000;
        while(matcher.find() && --limit>=0){
            String token=matcher.group().stripLeading();
            AttributeSet attrs=token.startsWith("'")||token.startsWith("/'")?comment:
                token.length()==1 || token.endsWith(">")?punctuation:keyword;
            doc.setCharacterAttributes(matcher.start(),matcher.end()-matcher.start(),attrs,true);
        }
    }
    private class Gutter extends JComponent {
        public Dimension getPreferredSize(){return new Dimension(52,CodePane.this.getPreferredSize().height);}
        protected void paintComponent(Graphics g){
            g.setColor(theme.surface);g.fillRect(0,0,getWidth(),getHeight());
            g.setColor(theme.border);g.drawLine(getWidth()-1,0,getWidth()-1,getHeight());
            var root=getDocument().getDefaultRootElement();
            Rectangle clip=g.getClipBounds();
            int first=root.getElementIndex(viewToModel2D(new Point(0,clip.y)));
            g.setFont(CodePane.this.getFont().deriveFont(12f));
            for(int i=first;i<root.getElementCount();i++){
                try{
                    Rectangle2D r=modelToView2D(root.getElement(i).getStartOffset());
                    if(r==null||r.getY()>clip.getMaxY())break;
                    boolean active=i==row();
                    if(active){
                        g.setColor(theme.label);g.fillRect(0,(int)r.getY(),getWidth()-1,(int)r.getHeight());
                    }
                    g.setColor(active?theme.accent:theme.muted);
                    String number=""+(i+1);
                    g.drawString(number,42-g.getFontMetrics().stringWidth(number),(int)r.getY()+14);
                }catch(BadLocationException e){break;}
            }
        }
    }
}
